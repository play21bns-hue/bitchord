package com.music.bitchord.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import com.music.bitchord.data.stems.StemKind
import com.music.bitchord.data.stems.WavInfo
import com.music.bitchord.data.stems.classifyStemFile
import com.music.bitchord.data.stems.clampSample
import com.music.bitchord.data.stems.isStemAudioFile
import com.music.bitchord.data.stems.mixInto
import com.music.bitchord.data.stems.parseWavHeader
import com.music.bitchord.data.stems.stemGain
import com.music.bitchord.ui.player.StemTrackUi
import com.music.bitchord.ui.player.StemsError
import com.music.bitchord.ui.player.StemsHost
import com.music.bitchord.ui.player.StemsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

/**
 * The stems player behind the practice block: the separated tracks of
 * one song, decoded chunk by chunk, summed sample by sample at each
 * track's gain into one AudioTrack. Mixing in PCM is what makes the
 * sync exact and the volumes exact — six players started together
 * drift; one sum cannot.
 *
 * The set comes from the storage picker (the Demucs folder for the
 * song, or loose files), its permission is persisted, and the last
 * set with its volumes is remembered. Nothing loads at app start:
 * the remembered set is read back the first time the block shows.
 */
class StemsPlayer(context: Context) : StemsHost {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Set by MainActivity, which owns the activity-result launchers. */
    var folderPicker: (() -> Unit)? = null
    var filesPicker: (() -> Unit)? = null

    /** Asked when the stems start sounding, so the song player pauses. */
    var onPlaybackStarted: (() -> Unit)? = null

    override val state = MutableStateFlow(StemsUiState())
    override val active = MutableStateFlow(false)

    /** One loaded stem: where it lives, what it is, how loud it sits. */
    private class LoadedTrack(
        val uri: Uri,
        val fileName: String,
        val kind: StemKind,
        val label: String,
        val sampleRate: Int,
        val durationMs: Long,
        val wavInfo: WavInfo?,
        @Volatile var volume: Float,
        @Volatile var muted: Boolean,
    ) {
        val id: String get() = uri.toString()
    }

    private val lock = Any()
    private var tracks: List<LoadedTrack> = emptyList()
    private var setName: String? = null
    private var outputRate = 44_100
    private var durationFrames = 0L
    private var restored = false

    // Engine state, touched under [lock] except the volatiles the
    // mixer thread and the position polls read.
    private var audioTrack: AudioTrack? = null
    private var sources: List<StemSource> = emptyList()
    private var mixerThread: Thread? = null
    @Volatile private var playing = false
    @Volatile private var engineRunning = false
    @Volatile private var seekRequestFrames = -1L
    @Volatile private var baseFrames = 0L
    @Volatile private var headBase = 0L
    @Volatile private var startFrame = 0L
    private var focusRequest: AudioFocusRequest? = null

    // ---- Loading ----------------------------------------------------

    override fun ensureRestored() {
        synchronized(lock) {
            if (restored) return
            restored = true
        }
        val mode = prefs.getString(KEY_MODE, null) ?: return
        scope.launch {
            when (mode) {
                MODE_TREE -> prefs.getString(KEY_TREE_URI, null)?.let {
                    loadTree(Uri.parse(it), restoring = true)
                }
                MODE_FILES -> {
                    val uris = prefs.getString(KEY_FILE_URIS, null)
                        ?.split('\n')?.filter { it.isNotBlank() }
                        ?.map { Uri.parse(it) }
                        .orEmpty()
                    if (uris.isNotEmpty()) loadFiles(uris, restoring = true)
                }
            }
        }
    }

    override fun pickFolder() {
        folderPicker?.invoke()
    }

    override fun pickFiles() {
        filesPicker?.invoke()
    }

    /** The folder picker came back with the tree the reader chose. */
    fun onFolderPicked(uri: Uri) {
        persistPermission(uri)
        scope.launch { loadTree(uri, restoring = false) }
    }

    /** The file picker came back with the stems the reader chose. */
    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        uris.forEach { persistPermission(it) }
        scope.launch { loadFiles(uris, restoring = false) }
    }

    private fun persistPermission(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private data class FoundFile(val uri: Uri, val name: String, val parentName: String)

    /**
     * Reads a picked folder. The Demucs layout is
     * separated/<model>/<song>/vocals.wav…, and the reader may pick
     * any level of it, so the tree is walked a few levels and the
     * folder holding the most recognisable stems wins.
     */
    private fun loadTree(treeUri: Uri, restoring: Boolean) {
        publishLoading()
        try {
            val found = mutableListOf<FoundFile>()
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            walkTree(treeUri, rootId, displayName(treeUri, rootId) ?: "", 0, found)
            val audio = found.filter { isStemAudioFile(it.name) }
            if (audio.isEmpty()) {
                publishError(StemsError.NO_AUDIO)
                return
            }
            val best = audio.groupBy { it.parentName }
                .values
                .maxByOrNull { group ->
                    group.count { classifyStemFile(it.name) != StemKind.UNKNOWN } * 2 +
                        group.size
                }
                ?: audio
            val name = best.firstOrNull()?.parentName?.ifBlank { null }
            installSet(best.map { it.uri to it.name }, name) {
                prefs.edit()
                    .putString(KEY_MODE, MODE_TREE)
                    .putString(KEY_TREE_URI, treeUri.toString())
                    .apply()
            }
        } catch (e: SecurityException) {
            publishError(StemsError.PERMISSION_LOST)
        } catch (e: Exception) {
            publishError(if (restoring) StemsError.PERMISSION_LOST else StemsError.UNREADABLE)
        }
    }

    private fun walkTree(
        treeUri: Uri,
        documentId: String,
        parentName: String,
        depth: Int,
        out: MutableList<FoundFile>,
    ) {
        if (depth > 3) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val childId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walkTree(treeUri, childId, name, depth + 1, out)
                } else {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    out += FoundFile(uri, name, parentName)
                }
            }
        }
    }

    private fun displayName(treeUri: Uri, documentId: String): String? {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return appContext.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun loadFiles(uris: List<Uri>, restoring: Boolean) {
        publishLoading()
        try {
            val named = uris.map { uri -> uri to (fileDisplayName(uri) ?: uri.lastPathSegment ?: "") }
                .filter { isStemAudioFile(it.second) }
            if (named.isEmpty()) {
                publishError(StemsError.NO_AUDIO)
                return
            }
            installSet(named, null) {
                prefs.edit()
                    .putString(KEY_MODE, MODE_FILES)
                    .putString(KEY_FILE_URIS, uris.joinToString("\n") { it.toString() })
                    .apply()
            }
        } catch (e: SecurityException) {
            publishError(StemsError.PERMISSION_LOST)
        } catch (e: Exception) {
            publishError(if (restoring) StemsError.PERMISSION_LOST else StemsError.UNREADABLE)
        }
    }

    private fun fileDisplayName(uri: Uri): String? =
        appContext.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    /**
     * Probes every candidate and keeps the ones that open. A file
     * that will not decode is dropped, not fatal — the rest of the
     * set still plays. Only when nothing opens is it an error.
     */
    private fun installSet(
        candidates: List<Pair<Uri, String>>,
        name: String?,
        remember: () -> Unit,
    ) {
        val probed = candidates.mapNotNull { (uri, fileName) ->
            runCatching { probe(uri, fileName) }.getOrNull()
        }
        if (probed.isEmpty()) {
            publishError(StemsError.UNREADABLE)
            return
        }
        val sorted = probed.sortedWith(
            compareBy<LoadedTrack> { it.kind.ordinal }.thenBy { it.label.lowercase() },
        )
        synchronized(lock) {
            stopEngineLocked()
            tracks = sorted
            setName = name
            outputRate = sorted.maxByOrNull { it.durationMs }?.sampleRate
                ?.coerceIn(8_000, 96_000) ?: 44_100
            val durationMs = sorted.maxOf { it.durationMs }
            durationFrames = durationMs * outputRate / 1_000L
            startFrame = 0L
            baseFrames = 0L
            playing = false
        }
        remember()
        publishState()
        updateActive()
        // Open the decoders now, on this IO thread, so the first tap
        // on play sounds at once instead of opening six files on the
        // main thread. The mixer thread it starts only sleeps until
        // play is pressed.
        scope.launch {
            synchronized(lock) {
                if (tracks.isNotEmpty()) ensureEngineLocked()
            }
        }
    }

    /** Opens a candidate far enough to know its format and length. */
    private fun probe(uri: Uri, fileName: String): LoadedTrack {
        val kind = classifyStemFile(fileName)
        val label = if (kind == StemKind.UNKNOWN) {
            fileName.substringBeforeLast('.', fileName)
        } else {
            kind.labelEs
        }
        val volume = prefs.getFloat(volumeKey(kind, label), 1f)
        val muted = prefs.getBoolean(muteKey(kind, label), false)

        // WAV first: Demucs writes it, and the header says everything.
        val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalArgumentException("Cannot open $fileName")
        try {
            val header = ByteArray(HEADER_BYTES)
            val read = java.io.FileInputStream(pfd.fileDescriptor).use { input ->
                var total = 0
                while (total < header.size) {
                    val n = input.read(header, total, header.size - total)
                    if (n < 0) break
                    total += n
                }
                total
            }
            val wav = parseWavHeader(
                header.copyOf(read.coerceAtLeast(0)),
                pfd.statSize,
            )
            if (wav != null) {
                return LoadedTrack(
                    uri, fileName, kind, label,
                    sampleRate = wav.sampleRate,
                    durationMs = wav.durationMs,
                    wavInfo = wav,
                    volume = volume,
                    muted = muted,
                )
            }
        } finally {
            runCatching { pfd.close() }
        }
        // Anything else: let the extractor say what it is.
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(appContext, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                return LoadedTrack(
                    uri, fileName, kind, label,
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION) / 1_000L
                    } else {
                        0L
                    },
                    wavInfo = null,
                    volume = volume,
                    muted = muted,
                )
            }
            throw IllegalArgumentException("No audio track in $fileName")
        } finally {
            extractor.release()
        }
    }

    // ---- Playback ---------------------------------------------------

    override fun togglePlay() {
        synchronized(lock) {
            if (tracks.isEmpty()) return
            if (playing) {
                playing = false
                audioTrack?.pause()
                abandonFocusLocked()
                publishState()
                updateActive()
                return
            }
            // At the end, play means again from the top.
            if (positionFramesLocked() >= durationFrames && durationFrames > 0) {
                startFrame = 0L
                baseFrames = 0L
                seekRequestFrames = 0L
            }
            if (!ensureEngineLocked()) {
                publishError(StemsError.UNREADABLE)
                return
            }
            requestFocusLocked()
            onPlaybackStarted?.invoke()
            playing = true
            audioTrack?.play()
            publishState()
            updateActive()
        }
    }

    override fun seekToMs(ms: Long) {
        synchronized(lock) {
            if (tracks.isEmpty()) return
            val frame = (ms.coerceAtLeast(0L) * outputRate / 1_000L)
                .coerceAtMost(durationFrames)
            startFrame = frame
            baseFrames = frame
            seekRequestFrames = frame
            // Rebase the head count now, so the position reads as the
            // seek target immediately; the mixer lands the decoders
            // there a moment later and rebases again to the same place.
            headBase = audioTrack?.playbackHeadPosition?.toLong()
                ?.and(0xFFFF_FFFFL) ?: 0L
            updateActive()
        }
    }

    override fun setVolume(id: String, volume: Float) {
        val track = synchronized(lock) { tracks.firstOrNull { it.id == id } } ?: return
        track.volume = volume.coerceIn(0f, 1f)
        prefs.edit().putFloat(volumeKey(track.kind, track.label), track.volume).apply()
        publishState()
    }

    override fun setMuted(id: String, muted: Boolean) {
        val track = synchronized(lock) { tracks.firstOrNull { it.id == id } } ?: return
        track.muted = muted
        prefs.edit().putBoolean(muteKey(track.kind, track.label), muted).apply()
        publishState()
    }

    override fun clearSet() {
        synchronized(lock) {
            stopEngineLocked()
            tracks = emptyList()
            setName = null
            durationFrames = 0L
            startFrame = 0L
            baseFrames = 0L
            playing = false
        }
        prefs.edit().remove(KEY_MODE).remove(KEY_TREE_URI).remove(KEY_FILE_URIS).apply()
        publishState()
        updateActive()
    }

    override fun positionMs(): Long = synchronized(lock) {
        if (tracks.isEmpty() || outputRate <= 0) 0L
        else positionFramesLocked() * 1_000L / outputRate
    }

    override fun durationMs(): Long = synchronized(lock) {
        if (outputRate <= 0) 0L else durationFrames * 1_000L / outputRate
    }

    override fun isPlaying(): Boolean = playing

    /** Where the mix is, from the output's own played-frame count. */
    private fun positionFramesLocked(): Long {
        val track = audioTrack ?: return startFrame
        val head = track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL
        return (baseFrames + (head - headBase)).coerceIn(0L, durationFrames)
    }

    /**
     * Opens the decoders and the output, once per set. The decoders
     * open at [startFrame], so a seek before the first play is where
     * the music starts.
     */
    private fun ensureEngineLocked(): Boolean {
        if (audioTrack != null) return true
        val opened = mutableListOf<StemSource>()
        try {
            for (track in tracks) {
                val decoder: StemDecoder = if (track.wavInfo != null) {
                    val pfd = appContext.contentResolver.openFileDescriptor(track.uri, "r")
                        ?: throw IllegalArgumentException("Cannot open ${track.fileName}")
                    WavStemDecoder(pfd, track.wavInfo)
                } else {
                    CodecStemDecoder(appContext, track.uri)
                }
                opened += StemSource(decoder, outputRate)
            }
        } catch (e: Exception) {
            opened.forEach { runCatching { it.close() } }
            return false
        }
        sources = opened
        sources.forEach { it.seekToOutputFrame(startFrame) }

        val minBuffer = AudioTrack.getMinBufferSize(
            outputRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        val bufferBytes = maxOf(minBuffer, outputRate * 2 * 4 / 5) // ~200 ms
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(outputRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            sources.forEach { runCatching { it.close() } }
            sources = emptyList()
            return false
        }
        audioTrack = track
        baseFrames = startFrame
        headBase = track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL
        seekRequestFrames = -1L
        engineRunning = true
        mixerThread = thread(name = "stems-mixer", isDaemon = true) { mixerLoop() }
        return true
    }

    private fun stopEngineLocked() {
        engineRunning = false
        playing = false
        val thread = mixerThread
        mixerThread = null
        // The mixer may be blocked in a write; pausing and flushing
        // lets it out. It is never joined under the lock it may want.
        runCatching { audioTrack?.pause() }
        runCatching { audioTrack?.flush() }
        if (thread != null && thread != Thread.currentThread()) {
            thread.join(500L)
        }
        runCatching { audioTrack?.release() }
        audioTrack = null
        sources.forEach { runCatching { it.close() } }
        sources = emptyList()
        abandonFocusLocked()
    }

    /**
     * The mix itself: pull a chunk from every stem, sum at gain,
     * write. The blocking write is the clock — it returns as the
     * output drains, so this thread paces itself to the music.
     */
    private fun mixerLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val chunkFrames = 1024
        val mix = FloatArray(chunkFrames * 2)
        val slice = FloatArray(chunkFrames * 2)
        var writtenFrames = 0L
        synchronized(lock) { writtenFrames = baseFrames }
        while (engineRunning) {
          try {
            val seek = seekRequestFrames
            if (seek >= 0L) {
                applySeek(seek)
                seekRequestFrames = -1L
                writtenFrames = seek
            }
            if (!playing) {
                Thread.sleep(40L)
                continue
            }
            val currentSources: List<StemSource>
            val currentTracks: List<LoadedTrack>
            val out: AudioTrack?
            synchronized(lock) {
                currentSources = sources
                currentTracks = tracks
                out = audioTrack
            }
            if (out == null || currentSources.isEmpty()) {
                Thread.sleep(40L)
                continue
            }
            mix.fill(0f)
            currentSources.forEachIndexed { index, source ->
                val track = currentTracks.getOrNull(index) ?: return@forEachIndexed
                val gain = stemGain(track.volume, track.muted)
                // A muted stem still decodes: skipping its read would
                // leave it behind the others when it comes back.
                source.read(slice, chunkFrames)
                mixInto(mix, slice, chunkFrames, gain)
            }
            for (i in mix.indices) mix[i] = clampSample(mix[i])
            val written = out.write(mix, 0, mix.size, AudioTrack.WRITE_BLOCKING)
            if (written < 0) {
                // The output went away under us; stop rather than spin.
                synchronized(lock) {
                    playing = false
                    publishState()
                    updateActive()
                }
                continue
            }
            writtenFrames += chunkFrames
            if (writtenFrames >= durationFrames && durationFrames > 0) {
                // Everything is queued; finish when it has sounded.
                val remainingMs = (durationMs() - positionMs()).coerceAtLeast(0L)
                if (remainingMs <= 60L) {
                    synchronized(lock) {
                        if (playing) {
                            playing = false
                            audioTrack?.pause()
                            abandonFocusLocked()
                            publishState()
                            updateActive()
                        }
                    }
                }
            }
          } catch (e: Exception) {
            // A decoder closed under the mixer by a set change, or the
            // output vanished: pause the state and let the loop see
            // whether the engine is still meant to run.
            synchronized(lock) {
                if (playing) {
                    playing = false
                    publishState()
                    updateActive()
                }
            }
            Thread.sleep(40L)
          }
        }
    }

    /** Lands every decoder on [frame] and rebases the position count. */
    private fun applySeek(frame: Long) {
        val out: AudioTrack?
        val currentSources: List<StemSource>
        synchronized(lock) {
            out = audioTrack
            currentSources = sources
        }
        val wasPlaying = playing
        runCatching { out?.pause() }
        runCatching { out?.flush() }
        currentSources.forEach { runCatching { it.seekToOutputFrame(frame) } }
        synchronized(lock) {
            baseFrames = frame
            headBase = out?.playbackHeadPosition?.toLong()?.and(0xFFFF_FFFFL) ?: 0L
        }
        if (wasPlaying && engineRunning) runCatching { out?.play() }
    }

    // ---- Audio focus --------------------------------------------------

    private fun requestFocusLocked() {
        val manager = appContext.getSystemService(AudioManager::class.java) ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    synchronized(lock) {
                        if (playing) {
                            playing = false
                            audioTrack?.pause()
                            publishState()
                            updateActive()
                        }
                    }
                }
            }
            .build()
        focusRequest = request
        manager.requestAudioFocus(request)
    }

    private fun abandonFocusLocked() {
        val request = focusRequest ?: return
        focusRequest = null
        appContext.getSystemService(AudioManager::class.java)
            ?.abandonAudioFocusRequest(request)
    }

    // ---- State --------------------------------------------------------

    private fun publishLoading() {
        state.value = state.value.copy(loading = true, error = null)
    }

    private fun publishError(error: StemsError) {
        state.value = state.value.copy(loading = false, error = error)
    }

    private fun publishState() {
        val snapshot: StemsUiState
        synchronized(lock) {
            snapshot = StemsUiState(
                loading = false,
                setName = setName,
                tracks = tracks.map {
                    StemTrackUi(it.id, it.label, it.volume, it.muted)
                },
                playing = playing,
                durationMs = if (outputRate > 0) {
                    durationFrames * 1_000L / outputRate
                } else {
                    0L
                },
                error = null,
            )
        }
        state.value = snapshot
    }

    private fun updateActive() {
        active.value = synchronized(lock) {
            tracks.isNotEmpty() && (playing || positionFramesLocked() > 0L)
        }
    }

    private fun volumeKey(kind: StemKind, label: String): String =
        "vol_${kind.name}_$label"

    private fun muteKey(kind: StemKind, label: String): String =
        "mute_${kind.name}_$label"

    private companion object {
        const val PREFS = "bitchord_stems"
        const val KEY_MODE = "mode"
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_FILE_URIS = "file_uris"
        const val MODE_TREE = "tree"
        const val MODE_FILES = "files"
        const val HEADER_BYTES = 64 * 1024
    }
}
