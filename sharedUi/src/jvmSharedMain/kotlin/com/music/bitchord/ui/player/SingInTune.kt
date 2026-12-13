package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.chords.chordTones
import com.music.bitchord.data.tuner.PitchReading
import com.music.bitchord.data.tuner.isInTune
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The microphone for the practice section, borrowed from the tuner: the
 * tuner already owns the mic, the permission and the pitch detector, so
 * singing reuses it instead of opening a second recorder. The host
 * (MainActivity) wraps the [TunerController]; the section only reads its
 * state and asks it to start, stop or request the permission.
 */
interface PracticeMicHost {
    /** The tuner's live state: pitch, listening, permission. */
    val state: StateFlow<TunerScreenState>
    fun startListening()
    fun stopListening()
    fun requestMicPermission()
}

/**
 * Sing in tune: the mic hears the voice, the pitch detector names the
 * note, and the note is checked against the chord sounding right now.
 *
 * Honest about what it checks: the current chord's tones, not a vocal
 * melody — the app has no melody data, so a note that belongs to the
 * chord reads as right and one that does not reads as wrong, whatever
 * the singer meant to sing. The cents are the distance to the nearest
 * note; inside five cents of a chord tone is in tune.
 */
@Composable
internal fun SingInTune(
    currentChordState: State<String?>,
    micHost: PracticeMicHost?,
    onStopOtherMicUse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read here, not by the hosting item: the block recomposes when the
    // chord changes, not on every follow tick.
    val currentChord by currentChordState
    // Leaving the section — scrolled away or practice closed — stops
    // the mic. Nothing listens with nobody watching it.
    DisposableEffect(micHost) {
        onDispose { micHost?.stopListening() }
    }
    // No host: the sheet draws the idle state and nothing listens.
    val fallbackState = remember { MutableStateFlow(TunerScreenState()) }
    val tunerState by (micHost?.state ?: fallbackState).collectAsStateWithLifecycle()
    val pitch = tunerState.pitch
    val listening = tunerState.listening
    val tones = currentChord?.let { chordTones(it) }

    Column(modifier = modifier) {
        Text(
            text = PracticeStrings.singHint,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (micHost == null) {
            // No host: the section is inert, the hint above is all it says.
            return@Column
        }
        if (!tunerState.micGranted) {
            Text(
                text = PracticeStrings.micNeeded,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            TextButton(onClick = { micHost.requestMicPermission() }) {
                Text(PracticeStrings.micAllow)
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (listening) {
                        micHost.stopListening()
                    } else {
                        onStopOtherMicUse()
                        micHost.startListening()
                    }
                },
            ) {
                Text(
                    if (listening) PracticeStrings.singStop
                        else PracticeStrings.singStart,
                    color = if (listening) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.85f),
                    fontWeight = if (listening) FontWeight.Bold else FontWeight.Normal,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (listening) {
                Text(
                    text = PracticeStrings.singListening,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
        if (listening) {
            Spacer(Modifier.height(4.dp))
            SingReading(
                pitch = pitch,
                chordTones = tones,
                currentChord = currentChord,
            )
        }
        Text(
            text = PracticeStrings.singNote,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** The live verdict on one sung note: its name, how far off it sits, and whether it belongs. */
@Composable
private fun SingReading(
    pitch: PitchReading?,
    chordTones: List<Int>?,
    currentChord: String?,
) {
    if (pitch == null) {
        Text(
            text = PracticeStrings.singQuiet,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.55f),
        )
        return
    }
    val pc = ((pitch.note.midi % 12) + 12) % 12
    val isChordTone = chordTones?.contains(pc) ?: false
    val inTune = isInTune(pitch.cents)
    val verdict: String
    val verdictColor: Color
    when {
        currentChord == null || chordTones == null -> {
            verdict = PracticeStrings.singNoChord
            verdictColor = Color.White.copy(alpha = 0.6f)
        }
        isChordTone && inTune -> {
            verdict = PracticeStrings.singInTune
            verdictColor = Color(0xFF7BC47F)
        }
        isChordTone && pitch.cents < 0 -> {
            verdict = PracticeStrings.singFlat
            verdictColor = Color(0xFFE8B04B)
        }
        isChordTone -> {
            verdict = PracticeStrings.singSharp
            verdictColor = Color(0xFFE8B04B)
        }
        else -> {
            verdict = PracticeStrings.singNotChordTone
            verdictColor = Color(0xFFE07A7A)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pitch.note.label,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = verdict,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = verdictColor,
            )
            val cents = pitch.cents
            Text(
                text = when {
                    cents > 0 -> "+${cents.toInt()} cents"
                    cents < 0 -> "${cents.toInt()} cents"
                    else -> "0 cents"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
            )
            Text(
                text = if (isChordTone) PracticeStrings.singChordTone
                else PracticeStrings.singNotChordTone,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
    // The needle: a bar from -50 to +50 cents, the marker where the voice sits.
    Spacer(Modifier.height(8.dp))
    CentsNeedle(cents = pitch.cents, inTune = inTune)
}

/** A horizontal cents bar: centre is the note, the marker is the voice. */
@Composable
private fun CentsNeedle(cents: Double, inTune: Boolean) {
    val fraction = (cents / 50.0).coerceIn(-1.0, 1.0)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        val w = size.width
        val h = size.height
        val centerX = w / 2f
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(0f, h / 2f),
            end = Offset(w, h / 2f),
            strokeWidth = 3f,
        )
        // The in-tune window, ±5 cents around the centre.
        val windowHalf = (5.0 / 50.0 * (w / 2f)).toFloat()
        drawLine(
            color = Color(0xFF7BC47F).copy(alpha = 0.8f),
            start = Offset(centerX - windowHalf, h / 2f),
            end = Offset(centerX + windowHalf, h / 2f),
            strokeWidth = 6f,
        )
        val markerX = (centerX + (fraction * (w / 2f)).toFloat())
            .coerceIn(0f, w)
        drawCircle(
            color = if (inTune) Color(0xFF7BC47F) else Color(0xFFE8B04B),
            radius = 7f,
            center = Offset(markerX, h / 2f),
        )
    }
}
