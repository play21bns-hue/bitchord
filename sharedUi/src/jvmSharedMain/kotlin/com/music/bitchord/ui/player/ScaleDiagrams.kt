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
 * picks the starting root and scale — the detected key, major or minor —
 * and the reader can pick another root or scale underneath. A manual
 * pick stays until a different song loads ([resetKey] changes); the
 * playhead ticking or a recomposition never resets it.
 */
@Composable
internal fun ScaleDiagrams(
    initialRootPc: Int,
    initialScale: ScaleType,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
) {
    var rootPc by remember(resetKey, initialRootPc) { mutableIntStateOf(initialRootPc.coerceIn(0, 11)) }
    var scale by remember(resetKey, initialScale) { mutableStateOf(initialScale) }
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
                text = PracticeStrings.scalesRoot,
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
                text = PracticeStrings.scalesType,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.width(4.dp))
            for (type in ScaleType.entries) {
                TextButton(onClick = { scale = type }) {
                    Text(
                        when (type) {
                            ScaleType.PENTATONIC_MAJOR ->
                                PracticeStrings.scalePentMajor
                            ScaleType.PENTATONIC_MINOR ->
                                PracticeStrings.scalePentMinor
                            ScaleType.MAJOR ->
                                PracticeStrings.scaleMajor
                            ScaleType.NATURAL_MINOR ->
                                PracticeStrings.scaleMinor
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

/** A chord reduced to its root and its triad kind, for key detection. */
private enum class TriadKind { MAJOR, MINOR, DIMINISHED }

/**
 * A chord's root and triad kind, from its tones: a major third (4) over
 * a perfect fifth (7) is major, a minor third (3) over a perfect fifth
 * is minor, a minor third over a diminished fifth (6) is diminished.
 * Null when the chord has no clear triad — sus chords, augmented, or a
 * name the table does not read — so those never vote for a key.
 */
private fun triadKind(chordName: String): Pair<Int, TriadKind>? {
    val tones = com.music.bitchord.data.chords.chordTones(chordName) ?: return null
    if (tones.size < 3) return null
    val root = tones[0]
    val third = (tones[1] - root + 12) % 12
    val fifth = (tones[2] - root + 12) % 12
    return when {
        third == 4 && fifth == 7 -> root to TriadKind.MAJOR
        third == 3 && fifth == 7 -> root to TriadKind.MINOR
        third == 3 && fifth == 6 -> root to TriadKind.DIMINISHED
        else -> null
    }
}

/** The song's key: its tonic pitch class and whether it is minor. */
internal data class DetectedKey(val tonicPc: Int, val isMinor: Boolean)

/**
 * The song's key from the WHOLE progression, not the first chord: a song
 * can open on a chord that is not its tonic (the V, the IV), so the first
 * chord alone points at the wrong key and the diagram would teach the
 * wrong notes. Each of the 24 keys (12 major, 12 natural minor) is
 * scored by how many of the song's chords are diatonic to it, each
 * occurrence counting once, so a chord the song leans on weighs more
 * than one it touches once. The highest score wins; ties break to the
 * key whose tonic chord sounds most often, then to the one whose tonic
 * sounds first. Null when no chord in the list has a clear triad.
 *
 * Diatonic slots, as intervals above the tonic: major I ii iii IV V vi
 * vii° (0 2 4 5 7 9 11, major minor minor major major minor diminished),
 * natural minor i ii° III iv v VI VII (0 2 3 5 7 8 10, minor diminished
 * major minor minor major major).
 */
internal fun detectSongKey(chords: List<String>): DetectedKey? {
    val parsed = chords.mapNotNull { triadKind(it) }
    if (parsed.isEmpty()) return null
    val counts = parsed.groupingBy { it }.eachCount()
    val firstIndex = mutableMapOf<Pair<Int, TriadKind>, Int>()
    parsed.forEachIndexed { index, chord -> firstIndex.putIfAbsent(chord, index) }
    val majorSlots = listOf(
        0 to TriadKind.MAJOR, 2 to TriadKind.MINOR, 4 to TriadKind.MINOR,
        5 to TriadKind.MAJOR, 7 to TriadKind.MAJOR, 9 to TriadKind.MINOR,
        11 to TriadKind.DIMINISHED,
    )
    val minorSlots = listOf(
        0 to TriadKind.MINOR, 2 to TriadKind.DIMINISHED, 3 to TriadKind.MAJOR,
        5 to TriadKind.MINOR, 7 to TriadKind.MINOR, 8 to TriadKind.MAJOR,
        10 to TriadKind.MAJOR,
    )
    var best: DetectedKey? = null
    var bestScore = -1
    var bestTonicCount = -1
    var bestTonicFirst = Int.MAX_VALUE
    for (tonic in 0..11) {
        for ((isMinor, slots) in listOf(false to majorSlots, true to minorSlots)) {
            val slotSet = slots.map { ((tonic + it.first) % 12) to it.second }.toSet()
            var score = 0
            for ((chord, count) in counts) {
                if (chord in slotSet) score += count
            }
            val tonicKind = if (isMinor) TriadKind.MINOR else TriadKind.MAJOR
            val tonicCount = counts[tonic to tonicKind] ?: 0
            val tonicFirst = firstIndex[tonic to tonicKind] ?: Int.MAX_VALUE
            if (score > bestScore ||
                (score == bestScore && tonicCount > bestTonicCount) ||
                (score == bestScore && tonicCount == bestTonicCount && tonicFirst < bestTonicFirst)
            ) {
                best = DetectedKey(tonic, isMinor)
                bestScore = score
                bestTonicCount = tonicCount
                bestTonicFirst = tonicFirst
            }
        }
    }
    return best
}

/** The twelve pitch classes in Spanish, sharps as #. */
private val NOTE_NAMES_ES = listOf(
    "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si",
)

/** A key's name in Spanish, e.g. "La mayor" or "Mi menor". */
internal fun keyNameEs(tonicPc: Int, isMinor: Boolean): String {
    val name = NOTE_NAMES_ES[tonicPc.coerceIn(0, 11)]
    return "$name ${if (isMinor) "menor" else "mayor"}"
}
