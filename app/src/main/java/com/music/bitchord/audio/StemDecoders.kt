package com.music.bitchord.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.music.bitchord.data.stems.WavInfo
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * One stem decoded to interleaved stereo float at its own sample
 * rate, pulled chunk by chunk — a three-minute WAV is 30 MB and six
 * of them never sit in RAM at once. [read] returns the frames it
 * wrote; short means the file ended. [seekToFrame] lands on an exact
 * frame of the file's own rate, which is what keeps every stem in
 * sample sync after a seek.
 */
internal interface StemDecoder {
    val sampleRate: Int
    val durationMs: Long
    fun read(out: FloatArray, maxFrames: Int): Int
    fun seekToFrame(frame: Long)
    fun close()
}

/**
 * WAV straight off the file channel: Demucs writes PCM16 and the
 * header parser already said where the samples live, so seeking is
 * one channel position and reading is a byte-to-float walk. 24-bit,
 * 32-bit and float exports read the same way.
 */
internal class WavStemDecoder(
    private val pfd: ParcelFileDescriptor,
    private val info: WavInfo,
) : StemDecoder {
    override val sampleRate: Int = info.sampleRate
    override val durationMs: Long = info.durationMs

    private val channel: FileChannel = FileInputStream(pfd.fileDescriptor).channel
    private var framesLeft: Long = info.frames
    private var bytes = ByteArray(0)

    init {
        channel.position(info.dataOffset)
    }

    override fun seekToFrame(frame: Long) {
        val clamped = frame.coerceIn(0L, info.frames)
        channel.position(info.dataOffset + clamped * info.blockAlign)
        framesLeft = info.frames - clamped
    }

    override fun read(out: FloatArray, maxFrames: Int): Int {
        val frames = minOf(maxFrames.toLong(), framesLeft).toInt()
        if (frames <= 0) return 0
        val needed = frames * info.blockAlign
        if (bytes.size < needed) bytes = ByteArray(needed)
        val buffer = ByteBuffer.wrap(bytes, 0, needed)
        var readTotal = 0
        while (readTotal < needed) {
            val n = channel.read(buffer)
            if (n < 0) break
            readTotal += n
        }
        val wholeFrames = readTotal / info.blockAlign
        val bytesPerSample = info.bitsPerSample / 8
        for (frame in 0 until wholeFrames) {
            val base = frame * info.blockAlign
            val left = sampleAt(base)
            val right = if (info.channels >= 2) sampleAt(base + bytesPerSample) else left
            out[frame * 2] = left
            out[frame * 2 + 1] = right
        }
        framesLeft -= wholeFrames
        return wholeFrames
    }

    private fun sampleAt(offset: Int): Float = when {
        info.audioFormat == 3 && info.bitsPerSample == 32 -> {
            val bits = (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
            Float.fromBits(bits)
        }
        info.bitsPerSample == 16 -> {
            val v = (bytes[offset].toInt() and 0xFF) or (bytes[offset + 1].toInt() shl 8)
            v / 32768f
        }
        info.bitsPerSample == 24 -> {
            var v = (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                (bytes[offset + 2].toInt() shl 16)
            if (v and 0x800000 != 0) v = v or -0x1000000
            v / 8388608f
        }
        else -> { // 32-bit integer
            val v = (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                (bytes[offset + 3].toInt() shl 24)
            v / 2147483648f
        }
    }

    override fun close() {
        runCatching { channel.close() }
        runCatching { pfd.close() }
    }
}

/**
 * Everything that is not WAV — MP3, OGG, FLAC, M4A — through
 * MediaExtractor and MediaCodec, decoded synchronously on the mixer
 * thread. Seeking lands on the sync frame before the target and
 * discards decoded frames up to the exact sample, so a compressed
 * stem lines up with the WAV ones instead of near them.
 */
internal class CodecStemDecoder(
    context: Context,
    uri: Uri,
) : StemDecoder {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    override val sampleRate: Int
    override val durationMs: Long
    private var channels: Int
    private var pcmFloat: Boolean

    private var inputDone = false
    private var outputDone = false
    /** Decoded stereo frames waiting to be read, and the read cursor. */
    private var pending = FloatArray(0)
    private var pendingFrames = 0
    private var pendingCursor = 0
    /** Frames to throw away before the next read counts (after a seek). */
    private var discardFrames = 0L
    private val bufferInfo = MediaCodec.BufferInfo()

    init {
        extractor.setDataSource(context, uri, null)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val candidate = extractor.getTrackFormat(i)
            val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = candidate
                break
            }
        }
        val audioFormat = format ?: throw IllegalArgumentException("No audio track")
        extractor.selectTrack(trackIndex)
        sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        durationMs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
            audioFormat.getLong(MediaFormat.KEY_DURATION) / 1_000L
        } else {
            0L
        }
        pcmFloat = audioFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
            audioFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) ==
            android.media.AudioFormat.ENCODING_PCM_FLOAT
        codec = MediaCodec.createDecoderByType(
            audioFormat.getString(MediaFormat.KEY_MIME)!!,
        )
        codec.configure(audioFormat, null, null, 0)
        codec.start()
    }

    override fun seekToFrame(frame: Long) {
        val targetUs = if (sampleRate > 0) frame * 1_000_000L / sampleRate else 0L
        // Previous sync, never closest: closest can land after the
        // target, and then this stem would start late against the rest.
        extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        codec.flush()
        inputDone = false
        outputDone = false
        pendingFrames = 0
        pendingCursor = 0
        // The sync frame sits at or before the target; how far before
        // is known from the first decoded buffer's timestamp, so the
        // discard is armed there. -1 frame marks "measure on arrival".
        discardFrames = -frame
    }

    override fun read(out: FloatArray, maxFrames: Int): Int {
        var written = 0
        while (written < maxFrames) {
            if (pendingCursor >= pendingFrames) {
                if (!decodeMore()) break
                continue
            }
            val take = minOf(maxFrames - written, pendingFrames - pendingCursor)
            System.arraycopy(pending, pendingCursor * 2, out, written * 2, take * 2)
            pendingCursor += take
            written += take
        }
        return written
    }

    /** Decodes one output buffer into [pending]; false at end of stream. */
    private fun decodeMore(): Boolean {
        var idleRounds = 0
        while (true) {
            if (!inputDone) feedInput()
            val index = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val format = codec.outputFormat
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmFloat = format.getInteger(MediaFormat.KEY_PCM_ENCODING) ==
                            android.media.AudioFormat.ENCODING_PCM_FLOAT
                    }
                }
                index >= 0 -> {
                    val buffer = codec.getOutputBuffer(index)
                    val frames = convert(buffer, bufferInfo)
                    codec.releaseOutputBuffer(index, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                    if (frames > 0) return true
                    if (outputDone) return false
                }
                outputDone -> return false
                // Timed out with nothing decoded. After the input EOS
                // the codec still owes its tail, so give it a few
                // rounds before calling the stream over.
                inputDone && ++idleRounds > 50 -> return false
            }
        }
    }

    private fun feedInput() {
        val index = codec.dequeueInputBuffer(0L)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index) ?: return
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(
                index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM,
            )
            inputDone = true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    /** One codec buffer to stereo float in [pending], honouring the seek discard. */
    private fun convert(buffer: ByteBuffer?, info: MediaCodec.BufferInfo): Int {
        if (buffer == null || info.size <= 0) return 0
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerSample = if (pcmFloat) 4 else 2
        val frameBytes = bytesPerSample * channels.coerceAtLeast(1)
        var frames = info.size / frameBytes
        var skip = 0
        if (discardFrames < 0L) {
            // First buffer after a seek: its timestamp says where the
            // sync frame landed; throw away up to the exact target.
            val bufferStartFrame = info.presentationTimeUs * sampleRate / 1_000_000L
            val targetFrame = -discardFrames
            discardFrames = (targetFrame - bufferStartFrame).coerceAtLeast(0L)
        }
        if (discardFrames > 0L) {
            skip = minOf(discardFrames, frames.toLong()).toInt()
            discardFrames -= skip
            frames -= skip
            if (frames <= 0) return 0
        }
        if (pending.size < frames * 2) pending = FloatArray(frames * 2)
        for (frame in 0 until frames) {
            val base = info.offset + (frame + skip) * frameBytes
            val left = sampleAt(buffer, base)
            val right = if (channels >= 2) sampleAt(buffer, base + bytesPerSample) else left
            pending[frame * 2] = left
            pending[frame * 2 + 1] = right
        }
        pendingFrames = frames
        pendingCursor = 0
        return frames
    }

    private fun sampleAt(buffer: ByteBuffer, offset: Int): Float =
        if (pcmFloat) buffer.getFloat(offset) else buffer.getShort(offset) / 32768f

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }
}

/**
 * A stem resampled to the mixer's rate by linear interpolation, pulled
 * frame by frame. Stems from one separation share a rate and pass
 * through untouched; the resampler is for the folder that mixes a
 * 48 kHz export with 44.1 kHz ones. The phase is exact, so tracks
 * stay in sync over a whole song instead of drifting by rounding.
 */
internal class StemSource(
    private val decoder: StemDecoder,
    private val outputRate: Int,
) {
    private val step = decoder.sampleRate.toDouble() / outputRate.toDouble()
    private var phase = 0.0
    private var native = FloatArray(0)
    private var nativeFrames = 0
    private var nativeBase = 0L // absolute native frame of native[0]
    private var nativeEof = false

    fun seekToOutputFrame(frame: Long) {
        val nativeFrame = (frame * step).toLong()
        decoder.seekToFrame(nativeFrame)
        phase = frame * step - nativeFrame
        nativeFrames = 0
        nativeBase = nativeFrame
        nativeEof = false
    }

    /** Fills [out] with [frames] stereo frames at the output rate; silence past the end. */
    fun read(out: FloatArray, frames: Int) {
        if (step == 1.0) {
            val got = decoder.read(out, frames)
            for (i in got * 2 until frames * 2) out[i] = 0f
            return
        }
        for (frame in 0 until frames) {
            val at = nativeBase + phase.toLong()
            ensureNative(at + 1)
            val index = (at - nativeBase).toInt()
            val frac = (phase - phase.toLong()).toFloat()
            val left0 = nativeSample(index, 0)
            val right0 = nativeSample(index, 1)
            val left1 = nativeSample(index + 1, 0)
            val right1 = nativeSample(index + 1, 1)
            out[frame * 2] = left0 + (left1 - left0) * frac
            out[frame * 2 + 1] = right0 + (right1 - right0) * frac
            phase += step
            // Drop consumed native frames so the buffer stays small.
            val consumed = phase.toLong()
            if (consumed >= 4096) {
                val drop = minOf(consumed, nativeFrames.toLong()).toInt()
                System.arraycopy(native, drop * 2, native, 0, (nativeFrames - drop) * 2)
                nativeFrames -= drop
                nativeBase += drop
                phase -= drop
            }
        }
    }

    private fun nativeSample(index: Int, channel: Int): Float =
        if (index in 0 until nativeFrames) native[index * 2 + channel] else 0f

    /** Buffers native frames up to absolute frame [upTo], or to the end of the file. */
    private fun ensureNative(upTo: Long) {
        while (!nativeEof && nativeBase + nativeFrames <= upTo) {
            val want = 4096
            if (native.size < (nativeFrames + want) * 2) {
                native = native.copyOf((nativeFrames + want) * 2)
            }
            val slice = FloatArray(want * 2)
            val got = decoder.read(slice, want)
            if (got <= 0) {
                nativeEof = true
                break
            }
            System.arraycopy(slice, 0, native, nativeFrames * 2, got * 2)
            nativeFrames += got
        }
    }

    fun close() = decoder.close()
}
