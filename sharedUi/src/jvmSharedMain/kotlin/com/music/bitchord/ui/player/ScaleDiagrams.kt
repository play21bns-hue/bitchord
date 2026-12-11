package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The scales a guitarist reaches for to solo: pentatonic major and minor,
 * major and natural minor. Standard theory, not song data — the intervals
 * are the textbook ones (pentatonic major 1-2-3-5-6, pentatonic minor
 * 1-b3-4-5-b7, major 1-2-3-4-5-6-7, natural minor 1-2-b3-4-5-b6-b7).
 */
internal enum class ScaleType(val intervals: List<Int>) {
    PENTATONIC_MAJOR(listOf(0, 2, 4, 7, 9)),
    PENTATONIC_MINOR(listOf(0, 3, 5, 7, 10)),
    MAJOR(listOf(0, 2, 4, 5, 7, 9, 11)),
    NATURAL_MINOR(listOf(0, 2, 3, 5, 7, 8, 10)),
}

/** The twelve pitch classes, sharps, as the tuner spells them. */
private val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** Standard tuning, low E to high e, as pitch classes. */
private val OPEN_STRING_PC = listOf(4, 9, 2, 7, 11, 4)

/** How many frets the board shows: one octave plus the root again. */
private const val SHOWN_FRETS = 12

/**
 * A fretboard with the scale's notes on it: the root in the accent
 * colour, the rest as dots, each labelled with its note. The song's key
 * picks the starting root and scale — the first chord's root, major or
 * minor — and the reader can pick another root or scale underneath.
 */
@Composable
internal fun ScaleDiagrams(
    initialRootPc: Int,
    initialScale: ScaleType,
    modifier: Modifier = Modifier,
) {
    var rootPc by remember(initialRootPc) { mutableIntStateOf(initialRootPc.coerceIn(0, 11)) }
    var scale by remember(initialScale) { mutableStateOf(initialScale) }
    val scalePcs = remember(rootPc, scale) {
        scale.intervals.map { (rootPc + it) % 12 }.toSet()
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.practice_scales_root),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.width(4.dp))
            for (pc in 0..11) {
                TextButton(onClick = { rootPc = pc }) {
                    Text(
                        NOTE_NAMES[pc],
                        color = if (pc == rootPc) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                        fontWeight = if (pc == rootPc) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.practice_scales_type),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.width(4.dp))
            for (type in ScaleType.entries) {
                TextButton(onClick = { scale = type }) {
                    Text(
                        when (type) {
                            ScaleType.PENTATONIC_MAJOR ->
                                stringResource(Res.string.practice_scale_pent_major)
                            ScaleType.PENTATONIC_MINOR ->
                                stringResource(Res.string.practice_scale_pent_minor)
                            ScaleType.MAJOR ->
                                stringResource(Res.string.practice_scale_major)
                            ScaleType.NATURAL_MINOR ->
                                stringResource(Res.string.practice_scale_minor)
                        },
                        color = if (type == scale) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                        fontWeight = if (type == scale) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        ScaleFretboard(
            rootPc = rootPc,
            scalePcs = scalePcs,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Six strings down, frets 0..12 across, in the same drawing style as the
 * chord diagrams: dots where the scale sounds, the root filled in accent
 * colour, every dot labelled with its note so the reader learns the names
 * as well as the shape.
 */
@Composable
private fun ScaleFretboard(
    rootPc: Int,
    scalePcs: Set<Int>,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val dotColor = MaterialTheme.colorScheme.primary
    val lineColor = Color.White.copy(alpha = 0.65f)
    val noteStyle = TextStyle(
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    val fretStyle = TextStyle(
        color = Color.White.copy(alpha = 0.55f),
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
    )
    Canvas(modifier = modifier.height(190.dp)) {
        val w = size.width
        val h = size.height
        val topPad = 18f
        val bottomPad = 20f
        val sidePad = 14f
        val fretWidth = (w - sidePad * 2f) / SHOWN_FRETS
        val stringGap = (h - topPad - bottomPad) / 5f
        fun fretX(fret: Int) = sidePad + fret * fretWidth
        fun stringY(string: Int) = topPad + string * stringGap

        // The nut, then the frets.
        drawLine(
            color = lineColor,
            start = Offset(fretX(0), topPad),
            end = Offset(fretX(0), h - bottomPad),
            strokeWidth = 5f,
        )
        for (fret in 1..SHOWN_FRETS) {
            drawLine(
                color = lineColor,
                start = Offset(fretX(fret), topPad),
                end = Offset(fretX(fret), h - bottomPad),
                strokeWidth = 1.5f,
            )
        }
        for (s in 0..5) {
            drawLine(
                color = lineColor,
                start = Offset(fretX(0), stringY(s)),
                end = Offset(fretX(SHOWN_FRETS), stringY(s)),
                strokeWidth = 1.5f,
            )
        }
        // Fret numbers under the board.
        for (fret in 0..SHOWN_FRETS) {
            val label = measurer.measure("$fret", fretStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(
                    fretX(fret) + fretWidth / 2f - label.size.width / 2f,
                    h - bottomPad + 4f,
                ),
            )
        }
        // One dot per scale note, the root in accent colour.
        for (string in 0..5) {
            for (fret in 0..SHOWN_FRETS) {
                val pc = (OPEN_STRING_PC[string] + fret) % 12
                if (pc !in scalePcs) continue
                val isRoot = pc == rootPc
                val center = Offset(
                    fretX(fret) + fretWidth / 2f,
                    stringY(string),
                )
                val radius = (stringGap * 0.36f).coerceAtMost(fretWidth * 0.42f)
                drawCircle(
                    color = if (isRoot) dotColor else Color.White.copy(alpha = 0.75f),
                    radius = radius,
                    center = center,
                )
                val label = measurer.measure(NOTE_NAMES[pc], noteStyle)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(
                        center.x - label.size.width / 2f,
                        center.y - label.size.height / 2f,
                    ),
                )
            }
        }
    }
}

/**
 * The song's key from its first chord: the root, and major or minor by
 * its quality. A song whose first chord is not a plain major or minor
 * still gives its root; the scale then defaults to pentatonic minor,
 * the one a guitarist reaches for first. Null when the sheet has no
 * chord at all to read a key from.
 */
internal fun keyFromFirstChord(firstChord: String?): Pair<Int, ScaleType>? {
    if (firstChord.isNullOrBlank()) return null
    val tones = com.music.bitchord.data.chords.chordTones(firstChord) ?: return null
    val root = tones.firstOrNull() ?: return null
    val minor = firstChord.contains("m", ignoreCase = false) &&
        !firstChord.contains("maj", ignoreCase = true)
    return root to if (minor) ScaleType.PENTATONIC_MINOR else ScaleType.PENTATONIC_MAJOR
}
