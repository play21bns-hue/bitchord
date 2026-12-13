package com.music.bitchord.data.chords

/**
 * A chord sheet from Free Chord Book, parsed into lines the player can draw.
 *
 * The API's `content` field is chordpro-like: a `[tab]` line holds the chords
 * for the lyric line that follows it, `[ch]D/F#[/ch]` marks one chord, and a
 * bare `[Interlude]` or `[Ending]` line marks a section. A chord's offset is
 * its column in the chord row — lyric characters plus the width of the chord
 * tokens before it — which is how the sheet itself lines the chords up over
 * the syllables, and why the rows are drawn in a monospace face.
 *
 * Chords are stored untransposed: [transposeChord] is applied at draw time,
 * so moving the key never re-parses the sheet.
 */
data class ChordSheet(
    val title: String,
    val artist: String,
    val sourceUrl: String,
    val lines: List<SheetLine>,
    /**
     * The fingerings the sheet prints at its head ("[ch]A/E[/ch] 077650"):
     * chord name to frets, low E first, -1 muted. A sheet already knows
     * how its slash chords are played — the diagram table does not — so
     * the diagram falls back to these instead of saying the chord has
     * no diagram. The head lines stay in [lines]; this only reads them.
     */
    val fingerings: Map<String, List<Int>> = emptyMap(),
)

/** One chord in a row, at its column. */
data class ChordAt(val offset: Int, val chord: String)

sealed interface SheetLine {
    /** Chords over one lyric line; either side may be empty. */
    data class ChordsAndLyric(val chords: List<ChordAt>, val lyric: String) : SheetLine

    /** A section marker such as `[Interlude]`, brackets already off. */
    data class Header(val text: String) : SheetLine

    /** A blank line, kept so the verses stay apart. */
    data object Blank : SheetLine
}

private val CHORD_TAG = Regex("""\[ch\]([^\[]+)\[/ch\]""")
private val SECTION_LINE = Regex("""^\[([^\[\]]+)\]$""")

/**
 * Parses a sheet's `content` into draw lines.
 *
 * A `[tab]` line's chords belong to the lyric line after it — the two are one
 * row in the sheet, and the `[/tab]` that closes it is stripped from the
 * lyric. A chord-only line (an interlude's run of chords) stands on its own
 * with an empty lyric.
 */
fun parseChordContent(content: String): List<SheetLine> {
    val rawLines = content.split("\r\n", "\n")
    val out = mutableListOf<SheetLine>()
    var i = 0
    while (i < rawLines.size) {
        val line = rawLines[i].trimEnd()
        when {
            line.isBlank() -> {
                out += SheetLine.Blank
                i++
            }

            line.startsWith("[tab]") -> {
                val (chords, _) = parseChordLyricLine(line.removePrefix("[tab]"))
                val lyric = if (i + 1 < rawLines.size) {
                    rawLines[i + 1].trimEnd().removeSuffix("[/tab]")
                } else {
                    ""
                }
                out += SheetLine.ChordsAndLyric(chords, lyric)
                // The lyric line is consumed with its chord line.
                i += 2
            }

            SECTION_LINE.matches(line.trim()) -> {
                out += SheetLine.Header(SECTION_LINE.find(line.trim())!!.groupValues[1].trim())
                i++
            }

            CHORD_TAG.containsMatchIn(line) -> {
                val (chords, lyric) = parseChordLyricLine(line)
                out += SheetLine.ChordsAndLyric(chords, lyric)
                i++
            }

            else -> {
                out += SheetLine.ChordsAndLyric(emptyList(), line.removeSuffix("[/tab]"))
                i++
            }
        }
    }
    return out
}

/**
 * Splits one chord-carrying line into its chord tokens and its lyric text.
 * The offset of each chord is its column in the chord row, so a chord drawn
 * at that offset in a monospace face lands over the syllable it belongs to.
 */
private fun parseChordLyricLine(text: String): Pair<List<ChordAt>, String> {
    val chords = mutableListOf<ChordAt>()
    val lyric = StringBuilder()
    var cursor = 0
    var column = 0
    for (match in CHORD_TAG.findAll(text)) {
        val gap = match.range.first - cursor
        column += gap
        lyric.append(text, cursor, match.range.first)
        val chord = match.groupValues[1].trim()
        chords += ChordAt(column, chord)
        column += chord.length
        cursor = match.range.last + 1
    }
    lyric.append(text, cursor, text.length)
    return chords to lyric.toString().trimEnd()
}

/**
 * The chord row for one line, transposed, as a single string: each chord at
 * its column, spaces elsewhere. A transposed chord that grew or shrank pushes
 * the chords after it along, so the row stays readable instead of piling two
 * chords onto one column.
 */
fun buildChordRow(chords: List<ChordAt>, semitones: Int): String {
    val row = StringBuilder()
    var shift = 0
    for ((offset, chord) in chords.sortedBy { it.offset }) {
        val transposed = transposeChord(chord, semitones)
        val target = (offset + shift).coerceAtLeast(row.length)
        while (row.length < target) row.append(' ')
        row.append(transposed)
        shift += transposed.length - chord.length
    }
    return row.toString().trimEnd()
}

/**
 * A whole sheet transposed by [semitones]: every chord token moves,
 * headers and blanks stay. Used for a sheet written for a capo — a
 * capo N sheet sounds N semitones above what is written, so moving
 * the chords up by N is what the audio plays. The head fingerings move
 * with the chords, so a diagram drawn from them still sounds right.
 */
fun transposeSheet(sheet: ChordSheet, semitones: Int): ChordSheet {
    if (semitones.mod(12) == 0) return sheet
    return sheet.copy(
        lines = sheet.lines.map { line ->
            if (line !is SheetLine.ChordsAndLyric) line
            else line.copy(
                chords = line.chords.map { it.copy(chord = transposeChord(it.chord, semitones)) },
            )
        },
        fingerings = transposeFingerings(sheet.fingerings, semitones),
    )
}

/** The head fingerings moved up by [semitones]: names and frets move together. */
private fun transposeFingerings(
    fingerings: Map<String, List<Int>>,
    semitones: Int,
): Map<String, List<Int>> {
    if (fingerings.isEmpty()) return fingerings
    val out = mutableMapOf<String, List<Int>>()
    for ((name, frets) in fingerings) {
        // A fingering that would fall off the neck is dropped rather
        // than drawn wrong; a capo only ever moves shapes up, so this
        // is the transpose-down edge, not the common one.
        val shifted = frets.map { fret -> if (fret < 0) -1 else fret + semitones }
        if (shifted.any { it < 0 || it > 15 }) continue
        out[transposeChord(name, semitones)] = shifted
    }
    return out
}

private val FINGERING = Regex("""^[0-9xX]{6}$""")

/**
 * The fingerings a sheet prints at its head: one chord and a
 * six-character fingering, low E first, x muted — "[ch]A/E[/ch] 077650".
 * Only the head is read (the first lines), and only a line that is
 * exactly one chord plus a fingering counts, so a lyric that happens
 * to look like digits cannot misfire.
 */
fun extractSheetFingerings(lines: List<SheetLine>): Map<String, List<Int>> {
    val out = mutableMapOf<String, List<Int>>()
    for (line in lines.take(12)) {
        if (line !is SheetLine.ChordsAndLyric) continue
        if (line.chords.size != 1) continue
        val fingering = line.lyric.trim()
        if (!FINGERING.matches(fingering)) continue
        val frets = fingering.map { ch ->
            if (ch == 'x' || ch == 'X') -1 else ch.digitToInt()
        }
        out[line.chords[0].chord.replace(" ", "")] = frets
    }
    return out
}

private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

private val NOTE = Regex("""^([A-G])([#b]?)$""")
private val CHORD_ROOT = Regex("""^([A-G][#b]?)(.*)$""")

/**
 * Transposes one chord by [semitones], keeping its suffix (`m`, `7`, `maj7`,
 * `sus4` …) and transposing a bass note after `/` as well: `D/F#` up two is
 * `E/G#`, `Em9` down two is `Dm9`.
 *
 * The spelling follows the chord as written: a chord spelled with flats stays
 * in flats (`Bb` up one is `B`, not `A#`), everything else is spelled in
 * sharps. A token that is not a chord at all (`N.C.`) comes back untouched
 * rather than half-transposed.
 */
fun transposeChord(chord: String, semitones: Int): String {
    val steps = semitones.mod(12)
    if (steps == 0) return chord
    val parts = chord.split("/")
    val root = CHORD_ROOT.matchEntire(parts[0]) ?: return chord
    val (rootNote, suffix) = root.destructured
    val transposedRoot = transposeNote(rootNote, steps)
    // A root that survived untouched is one the parser could not read at all.
    if (transposedRoot == rootNote) return chord
    val transposed = transposedRoot + suffix
    if (parts.size == 1) return transposed
    return "$transposed/${transposeNote(parts[1], steps)}"
}

private fun transposeNote(note: String, semitones: Int): String {
    val match = NOTE.matchEntire(note) ?: return note
    val (letter, accidental) = match.destructured
    val spelled = letter + accidental
    val index = SHARPS.indexOf(spelled).takeIf { it >= 0 }
        ?: FLATS.indexOf(spelled).takeIf { it >= 0 }
        ?: return note
    // Flats in, flats out; anything else is spelled in sharps.
    val table = if (accidental == "b") FLATS else SHARPS
    return table[(index + semitones).mod(12)]
}
