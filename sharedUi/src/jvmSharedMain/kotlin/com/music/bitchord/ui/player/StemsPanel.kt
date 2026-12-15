package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/**
 * The stems block's words, in Spanish, as literals — same reason as
 * [PracticeStrings]: the section reads in Spanish whatever language
 * the phone and the app are set to.
 */
internal object StemsStrings {
    const val title = "Pistas · Tocar encima"
    const val hint =
        "Baja la guitarra y toca tú. Separa la canción en tu PC con Demucs y trae la carpeta al teléfono."
    const val emptyHint =
        "Elige la carpeta que Demucs genera por canción, o los archivos de las pistas sueltos."
    const val pickFolder = "Elegir carpeta"
    const val pickFiles = "Elegir archivos"
    const val changeFolder = "Cambiar carpeta"
    const val clearSet = "Quitar pistas"
    const val loading = "Cargando pistas…"
    const val play = "Reproducir"
    const val pause = "Pausar"
    const val mute = "Silenciar"
    const val unmute = "Activar"
    const val errorNoAudio =
        "En esa carpeta no hay pistas de audio. Elige la carpeta de la canción separada."
    const val errorUnreadable =
        "No se pudieron leer esas pistas. Revisa que sean archivos de audio válidos."
    const val errorPermission =
        "Se perdió el permiso para leer las pistas. Elige la carpeta de nuevo."
}

/** Why loading a set failed, named so the block can say it in Spanish. */
enum class StemsError { NO_AUDIO, UNREADABLE, PERMISSION_LOST }

/** One stem as the block draws it: its name and where its volume sits. */
data class StemTrackUi(
    val id: String,
    val label: String,
    val volume: Float,
    val muted: Boolean,
)

/** Everything the stems block draws, published by the host. */
data class StemsUiState(
    val loading: Boolean = false,
    /** The song folder's name, once a set is loaded. */
    val setName: String? = null,
    val tracks: List<StemTrackUi> = emptyList(),
    val playing: Boolean = false,
    val durationMs: Long = 0L,
    val error: StemsError? = null,
)

/**
 * The stems player, owned by the host (MainActivity on Android): it
 * opens the folder picker, decodes and mixes the tracks, and
 * remembers the last set. The section only reads its state and asks.
 * Null host, no block — desktop practice has no stems to load.
 */
interface StemsHost {
    val state: StateFlow<StemsUiState>

    /**
     * A set is loaded and is where the reader is: playing, or paused
     * partway through. While this holds, the chord follow reads the
     * stems' position instead of the song player's. Changes rarely,
     * so the section can collect it without recomposing on a tick.
     */
    val active: StateFlow<Boolean>

    /** Reloads the remembered set, once, the first time the block shows. */
    fun ensureRestored()
    fun pickFolder()
    fun pickFiles()
    fun togglePlay()
    fun seekToMs(ms: Long)
    fun setVolume(id: String, volume: Float)
    fun setMuted(id: String, muted: Boolean)
    fun clearSet()

    /** Where the stems are, asked at poll time by the follow. */
    fun positionMs(): Long
    fun durationMs(): Long
    fun isPlaying(): Boolean
}

/**
 * Play over the song: the separated stems with a volume each, so the
 * guitar can come down and the reader plays it. One item of the
 * practice list; its state is collected inside, so a volume drag
 * recomposes this block and nothing above it.
 */
internal fun LazyListScope.stemsItems(host: StemsHost) {
    item(key = "stems") {
        StemsBlock(host)
    }
}

@Composable
private fun StemsBlock(host: StemsHost) {
    val state by host.state.collectAsStateWithLifecycle()
    LaunchedEffect(host) { host.ensureRestored() }

    Column(Modifier.fillMaxWidth()) {
        PracticeBlockHeading(StemsStrings.title, StemsStrings.hint)
        state.error?.let { error ->
            Text(
                text = when (error) {
                    StemsError.NO_AUDIO -> StemsStrings.errorNoAudio
                    StemsError.UNREADABLE -> StemsStrings.errorUnreadable
                    StemsError.PERMISSION_LOST -> StemsStrings.errorPermission
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        when {
            state.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = StemsStrings.loading,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }

            state.tracks.isEmpty() -> {
                Text(
                    text = StemsStrings.emptyHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
                Row(Modifier.padding(top = 4.dp)) {
                    TextButton(onClick = host::pickFolder) {
                        Text(
                            text = StemsStrings.pickFolder,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    TextButton(onClick = host::pickFiles) {
                        Text(
                            text = StemsStrings.pickFiles,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            else -> StemsLoaded(host, state)
        }
    }
}

@Composable
private fun StemsLoaded(host: StemsHost, state: StemsUiState) {
    // The position, polled while the stems sound — the same cheap
    // cadence as the follow, and only this block reads it.
    var positionMs by remember(state.setName) { mutableLongStateOf(host.positionMs()) }
    var scrubFraction by remember(state.setName) { mutableStateOf<Float?>(null) }
    LaunchedEffect(state.playing, state.setName) {
        positionMs = host.positionMs()
        while (state.playing) {
            delay(100L)
            if (scrubFraction == null) positionMs = host.positionMs()
        }
    }
    val durationMs = state.durationMs.coerceAtLeast(1L)
    val shownMs = scrubFraction?.let { (it * durationMs).toLong() } ?: positionMs

    state.setName?.let { name ->
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = host::togglePlay) {
            Text(
                text = if (state.playing) StemsStrings.pause else StemsStrings.play,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "${formatPracticeTime(shownMs)} / ${formatPracticeTime(state.durationMs)}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
    ThinSlider(
        value = (shownMs.toFloat() / durationMs).coerceIn(0f, 1f),
        onValueChange = { scrubFraction = it },
        onValueChangeFinished = {
            scrubFraction?.let { host.seekToMs((it * durationMs).toLong()) }
            scrubFraction = null
            positionMs = host.positionMs()
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))
    for (track in state.tracks) {
        StemTrackRow(
            track = track,
            onVolume = { host.setVolume(track.id, it) },
            onMuted = { host.setMuted(track.id, it) },
        )
    }
    Row(Modifier.padding(top = 4.dp)) {
        TextButton(onClick = host::pickFolder) {
            Text(
                text = StemsStrings.changeFolder,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
        TextButton(onClick = host::pickFiles) {
            Text(
                text = StemsStrings.pickFiles,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
        TextButton(onClick = host::clearSet) {
            Text(
                text = StemsStrings.clearSet,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
}

/** One stem: its name, its volume, and its silence. */
@Composable
private fun StemTrackRow(
    track: StemTrackUi,
    onVolume: (Float) -> Unit,
    onMuted: (Boolean) -> Unit,
) {
    // The slider's own value while dragging, so the thumb never waits
    // on the host publishing the change back.
    var dragging by remember(track.id) { mutableStateOf<Float?>(null) }
    val volume = dragging ?: track.volume
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = track.label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = if (track.muted) Color.White.copy(alpha = 0.4f)
                else Color.White.copy(alpha = 0.92f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(volume * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
            )
            TextButton(onClick = { onMuted(!track.muted) }) {
                Text(
                    text = if (track.muted) StemsStrings.unmute else StemsStrings.mute,
                    color = if (track.muted) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.7f),
                    fontWeight = if (track.muted) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        ThinSlider(
            value = volume,
            onValueChange = {
                dragging = it
                onVolume(it)
            },
            onValueChangeFinished = { dragging = null },
            modifier = Modifier.fillMaxWidth(),
            activeColor = if (track.muted) Color.White.copy(alpha = 0.35f)
            else Color.White.copy(alpha = 0.92f),
        )
    }
}
