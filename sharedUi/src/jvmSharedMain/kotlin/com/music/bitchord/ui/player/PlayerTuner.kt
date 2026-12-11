package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.tuner.Metronome
import com.music.bitchord.data.tuner.PitchReading
import com.music.bitchord.data.tuner.isInTune
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Everything the tuner sheet draws, fed by the Android-side controller. */
data class TunerScreenState(
    val pitch: PitchReading? = null,
    val listening: Boolean = false,
    /** The recorder itself failed to open — not a permission problem. */
    val micUnavailable: Boolean = false,
    val micGranted: Boolean = false,
    /** Denied with "don't ask again": the sheet points at Settings, not the dialog. */
    val micDeniedForever: Boolean = false,
    val bpm: Int = Metronome.DEFAULT_BPM,
    val beatsPerBar: Int = Metronome.DEFAULT_BEATS_PER_BAR,
    val metronomeRunning: Boolean = false,
    /** Which beat of the bar just sounded, 0-based; -1 between runs. */
    val currentBeat: Int = -1,
)

/** Which tab of the tuner sheet opens: the tuner, or the metronome. */
enum class TunerTab { TUNER, METRONOME }

/**
 * Tuner and metronome, in one sheet opened from the player's ⋯ menu.
 *
 * The look is the player's own: white type over the dark sheet, the same
 * tab row the lyrics/chords/tone panel uses, no new theme. The tuner
 * listens only while this sheet is up — the controller stops the mic when
 * it closes — and the metronome keeps the tempo it was left on.
 *
 * [initialTab] is which tab the sheet opens on: the practice section
 * opens it straight on the metronome when that is what was asked for.
 */
@Composable
fun TunerSheet(
    state: TunerScreenState,
    onRequestMicPermission: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onSetBpm: (Int) -> Unit,
    onSetBeatsPerBar: (Int) -> Unit,
    onToggleMetronome: () -> Unit,
    initialTab: TunerTab = TunerTab.TUNER,
    modifier: Modifier = Modifier,
) {
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(Res.string.tuner_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TunerSheetTab(
                label = stringResource(Res.string.tuner_tab),
                selected = tab == TunerTab.TUNER,
                onClick = { tab = TunerTab.TUNER },
            )
            Spacer(Modifier.width(32.dp))
            TunerSheetTab(
                label = stringResource(Res.string.metronome_tab),
                selected = tab == TunerTab.METRONOME,
                onClick = { tab = TunerTab.METRONOME },
            )
        }
        Spacer(Modifier.height(16.dp))
        when (tab) {
            TunerTab.TUNER -> TunerPanel(
                state = state,
                onRequestMicPermission = onRequestMicPermission,
                onStartListening = onStartListening,
                onStopListening = onStopListening,
            )

            TunerTab.METRONOME -> MetronomePanel(
                state = state,
                onSetBpm = onSetBpm,
                onSetBeatsPerBar = onSetBeatsPerBar,
                onToggleMetronome = onToggleMetronome,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TunerSheetTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            ),
            color = Color.White.copy(alpha = if (selected) 0.95f else 0.55f),
            modifier = Modifier.clickable(onClick = onClick),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(width = 24.dp, height = 2.dp)
                .background(
                    color = if (selected) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(1.dp),
                ),
        )
    }
}

@Composable
private fun TunerPanel(
    state: TunerScreenState,
    onRequestMicPermission: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            state.micUnavailable -> {
                Text(
                    text = stringResource(Res.string.tuner_mic_unavailable),
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }

            !state.micGranted -> {
                Text(
                    text = stringResource(
                        if (state.micDeniedForever) {
                            Res.string.tuner_mic_denied
                        } else {
                            Res.string.tuner_mic_needed
                        },
                    ),
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
                if (!state.micDeniedForever) {
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRequestMicPermission) {
                        Text(stringResource(Res.string.tuner_mic_grant))
                    }
                }
            }

            else -> {
                val reading = state.pitch
                // The note, big enough to read at arm's length while holding
                // a guitar — the needle is the precision, this is the answer.
                Text(
                    text = reading?.note?.label ?: "—",
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = reading?.let { stringResource(Res.string.tuner_frequency, it.frequencyHz) }
                        ?: stringResource(Res.string.tuner_no_signal),
                    color = Color.White.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(8.dp))
                TuningNeedle(cents = reading?.cents ?: 0.0, hasReading = reading != null)
                Spacer(Modifier.height(8.dp))
                val status = when {
                    reading == null -> ""
                    isInTune(reading.cents) -> stringResource(Res.string.tuner_in_tune)
                    reading.cents < 0 -> stringResource(Res.string.tuner_flat)
                    else -> stringResource(Res.string.tuner_sharp)
                }
                Text(
                    text = when {
                        reading == null -> ""
                        isInTune(reading.cents) -> status
                        else -> "$status · ${if (reading.cents > 0) "+" else ""}${reading.cents.roundToInt()}¢"
                    },
                    color = when {
                        reading == null -> Color.White.copy(alpha = 0.6f)
                        isInTune(reading.cents) -> InTuneGreen
                        else -> Color.White
                    },
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = if (state.listening) onStopListening else onStartListening,
                ) {
                    Text(
                        stringResource(
                            if (state.listening) Res.string.tuner_stop else Res.string.tuner_listen,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * The needle: a track from -50 to +50 cents, a green window in the middle
 * (±5, the in-tune tolerance), and a needle that parks at the reading.
 * No reading, no needle — an empty gauge is honest, a centred needle on
 * silence would be a lie.
 */
@Composable
private fun TuningNeedle(cents: Double, hasReading: Boolean) {
    val trackColor = Color.White.copy(alpha = 0.25f)
    val needleColor = Color.White
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        val width = size.width
        val centerX = width / 2f
        val halfRange = width / 2f
        // Track.
        drawLine(
            color = trackColor,
            start = Offset(0f, size.height / 2),
            end = Offset(width, size.height / 2),
            strokeWidth = 4.dp.toPx(),
        )
        // In-tune window: ±5 cents around centre.
        val windowHalf = halfRange * (5f / 50f)
        drawLine(
            color = InTuneGreen.copy(alpha = 0.8f),
            start = Offset(centerX - windowHalf, size.height / 2),
            end = Offset(centerX + windowHalf, size.height / 2),
            strokeWidth = 4.dp.toPx(),
        )
        // Centre tick.
        drawLine(
            color = Color.White.copy(alpha = 0.6f),
            start = Offset(centerX, size.height / 2 - 10.dp.toPx()),
            end = Offset(centerX, size.height / 2 + 10.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )
        if (hasReading) {
            val clamped = cents.coerceIn(-50.0, 50.0)
            val x = centerX + (clamped / 50.0).toFloat() * halfRange
            drawLine(
                color = needleColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 3.dp.toPx(),
            )
        }
    }
}

@Composable
private fun MetronomePanel(
    state: TunerScreenState,
    onSetBpm: (Int) -> Unit,
    onSetBeatsPerBar: (Int) -> Unit,
    onToggleMetronome: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Beat dots: one per beat in the bar, the first one the accent.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (beat in 0 until state.beatsPerBar) {
                val isCurrent = state.metronomeRunning && state.currentBeat == beat
                Box(
                    Modifier
                        .size(if (beat == 0) 16.dp else 12.dp)
                        .background(
                            color = if (isCurrent) {
                                if (beat == 0) AccentRed else Color.White
                            } else {
                                Color.White.copy(alpha = 0.25f)
                            },
                            shape = CircleShape,
                        ),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.metronome_bpm, state.bpm),
            fontSize = 56.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedButton(
                onClick = { onSetBpm(state.bpm - 1) },
                enabled = state.bpm > Metronome.MIN_BPM,
            ) { Text("−", fontSize = 20.sp) }
            ThinSlider(
                value = (state.bpm - Metronome.MIN_BPM).toFloat() /
                    (Metronome.MAX_BPM - Metronome.MIN_BPM),
                onValueChange = { fraction ->
                    onSetBpm(
                        Metronome.MIN_BPM +
                            (fraction * (Metronome.MAX_BPM - Metronome.MIN_BPM)).roundToInt(),
                    )
                },
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { onSetBpm(state.bpm + 1) },
                enabled = state.bpm < Metronome.MAX_BPM,
            ) { Text("+", fontSize = 20.sp) }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.metronome_beats_per_bar),
            color = Color.White.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (beats in listOf(2, 3, 4)) {
                val selected = state.beatsPerBar == beats
                OutlinedButton(
                    onClick = { onSetBeatsPerBar(beats) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) {
                            Color.White.copy(alpha = 0.15f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = Color.White,
                    ),
                ) { Text("$beats") }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onToggleMetronome,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.metronomeRunning) AccentRed else Color.White,
                contentColor = if (state.metronomeRunning) Color.White else Color.Black,
            ),
        ) {
            Text(
                stringResource(
                    if (state.metronomeRunning) {
                        Res.string.metronome_stop
                    } else {
                        Res.string.metronome_start
                    },
                ),
            )
        }
    }
}

private val InTuneGreen = Color(0xFF34C759)
private val AccentRed = Color(0xFFE5484D)
