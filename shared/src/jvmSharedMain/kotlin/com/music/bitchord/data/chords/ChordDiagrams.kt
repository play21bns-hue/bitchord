package com.music.bitchord.data.chords

/**
 * Chord diagrams: the standard fingerings for every common chord, so
 * tapping a chord in the sheet shows how it is played.
 *
 * Every fingering here is the one in the standard chord books — the
 * first-position shape a teacher would show, or the E-shape / A-shape
 * barre that shape becomes up the neck — not a voicing invented for
 * this app. The barre shapes are generated from those two templates,
 * which is why a root never gets a one-off fingering: F# major is the
 * F barre moved up one fret, Bb minor the Bm barre moved down one.
 * The shapes that were checked against chord-book sources are the
 * open ones and the ones that break the template (Fadd9 xx3213, F6
 * xx3231, Gsus4 330013, Bmaj7 x24342, Bbmaj7 x13231, Bbsus4 x13341,
 * Bbadd9 x10311, Badd9 x21x22, Cm x31013, Cdim x3454x, Daug xx0332,
 * Am7b5 x01213, Em7b5 012030, Aadd9 x02420, F#maj7 243322, Dadd9
 * x54230, Csus4 x33011, and the movable augmented diamond 1x322x); the rest
 * follow the templates, and every diagram in the table is checked
 * note by note in [ChordDiagramsTest].
 *
 * Strings run low to high (6th string E to 1st string e), the way a
 * chord chart reads them. A fret of -1 is a string not played, 0 is open.
 * A chord the table does not know returns null and the UI says so,
 * rather than drawing a wrong shape.
 */

/**
 * One way to play a chord.
 *
 * @param name the chord as written in a sheet ("C", "B7", "Fmaj7").
 * @param frets one fret per string, low E first; -1 muted, 0 open.
 * @param fingers one finger per string, same order; 0 means no finger
 *   (open or muted string), 1 index through 4 pinky.
 * @param barreFret the fret the index finger bars across, when the shape
 *   is a barre chord; null for open shapes.
 * @param baseFret the lowest fret the diagram starts at; 1 for open
 *   position. A shape up the neck (a barre at 3) draws from there.
 */
data class ChordFingering(
    val name: String,
    val frets: List<Int>,
    val fingers: List<Int>,
    val barreFret: Int? = null,
    val baseFret: Int = 1,
) {
    init {
        require(frets.size == 6) { "a fingering needs 6 strings" }
        require(fingers.size == 6) { "a fingering needs 6 fingers" }
    }

    /** The highest fret the shape reaches — the diagram's depth. */
    val maxFret: Int get() = frets.max()
    /** True when the shape bars across the neck. */
    val isBarre: Boolean get() = barreFret != null
}

private fun fingering(
    name: String,
    frets: List<Int>,
    fingers: List<Int>,
    barreFret: Int? = null,
    baseFret: Int = 1,
) = ChordFingering(name, frets, fingers, barreFret, baseFret)

/**
 * What a chord is once its root is off: the intervals above the root.
 * Sus2 is not a shape the sheets ask for, but the table keeps the one
 * open Asus2 the old list had, so it stays a quality here.
 */
private enum class ChordQuality {
    MAJOR, MINOR, SEVEN, MINOR_SEVEN, MAJOR_SEVEN, SUS4, SUS2, ADD9, SIX, DIM, AUG,
    MINOR_SEVEN_FLAT_FIVE,
}

private fun ChordQuality.suffix(): String = when (this) {
    ChordQuality.MAJOR -> ""
    ChordQuality.MINOR -> "m"
    ChordQuality.SEVEN -> "7"
    ChordQuality.MINOR_SEVEN -> "m7"
    ChordQuality.MAJOR_SEVEN -> "maj7"
    ChordQuality.SUS4 -> "sus4"
    ChordQuality.SUS2 -> "sus2"
    ChordQuality.ADD9 -> "add9"
    ChordQuality.SIX -> "6"
    ChordQuality.DIM -> "dim"
    ChordQuality.AUG -> "aug"
    ChordQuality.MINOR_SEVEN_FLAT_FIVE -> "m7b5"
}

/** The spelling the table files a pitch class under: flats for Eb, Bb. */
private val PC_NAME = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B")

private fun notePc(letter: Char, accidental: Char?): Int? {
    val base = when (letter) {
        'C' -> 0
        'D' -> 2
        'E' -> 4
        'F' -> 5
        'G' -> 7
        'A' -> 9
        'B' -> 11
        else -> return null
    }
    return when (accidental) {
        '#' -> (base + 1) % 12
        'b' -> (base + 11) % 12
        null -> base
        else -> null
    }
}

/**
 * The E-shape barre: root on the low E string at [r], the F chord moved
 * up the neck. Frets are offsets from [r], fingers the standard ones
 * (index bars, ring and pinky take the two frets above it).
 */
private fun eShape(r: Int, quality: ChordQuality): Triple<List<Int>, List<Int>, Int?> =
    when (quality) {
        ChordQuality.MAJOR ->
            Triple(listOf(r, r + 2, r + 2, r + 1, r, r), listOf(1, 3, 4, 2, 1, 1), r)
        ChordQuality.MINOR ->
            Triple(listOf(r, r + 2, r + 2, r, r, r), listOf(1, 3, 4, 1, 1, 1), r)
        ChordQuality.SEVEN ->
            Triple(listOf(r, r + 2, r, r + 1, r, r), listOf(1, 3, 1, 2, 1, 1), r)
        ChordQuality.MINOR_SEVEN ->
            Triple(listOf(r, r + 2, r, r, r, r), listOf(1, 3, 1, 1, 1, 1), r)
        ChordQuality.MAJOR_SEVEN ->
            Triple(listOf(r, r + 2, r + 1, r + 1, r, r), listOf(1, 4, 2, 3, 1, 1), r)
        ChordQuality.SUS4 ->
            Triple(listOf(r, r + 2, r + 2, r + 2, r, r), listOf(1, 3, 4, 4, 1, 1), r)
        // The diminished triad on four strings: root, flat five, root,
        // flat third — the same diamond as the open Edim, moved up.
        ChordQuality.DIM ->
            Triple(listOf(r, r + 1, r + 2, r, -1, -1), listOf(1, 2, 3, 1, 0, 0), null)
        // The augmented triad on four strings: root, root, third,
        // sharp fifth — the movable 1x322x shape. The A string stays
        // muted: fretting it would sound the natural fifth, which an
        // augmented triad does not have.
        ChordQuality.AUG ->
            Triple(listOf(r, -1, r + 2, r + 1, r + 1, -1), listOf(1, 0, 4, 2, 3, 0), null)
        // The half-diminished on four strings, root on the low E: root,
        // flat seventh, flat third, flat fifth.
        ChordQuality.MINOR_SEVEN_FLAT_FIVE -> Triple(
            listOf(r, -1, r, r, r - 1, -1),
            listOf(1, 0, 2, 3, if (r - 1 == 0) 0 else 4, 0),
            null,
        )
        else -> error("no E-shape for $quality")
    }

/**
 * The A-shape barre: root on the A string at [r], the Bb chord moved
 * up the neck. The index bars from the A string to the high E.
 */
private fun aShape(r: Int, quality: ChordQuality): Triple<List<Int>, List<Int>, Int?> =
    when (quality) {
        ChordQuality.MAJOR ->
            Triple(listOf(-1, r, r + 2, r + 2, r + 2, r), listOf(0, 1, 3, 3, 3, 1), r)
        ChordQuality.MINOR ->
            Triple(listOf(-1, r, r + 2, r + 2, r + 1, r), listOf(0, 1, 3, 4, 2, 1), r)
        ChordQuality.SEVEN ->
            Triple(listOf(-1, r, r + 2, r, r + 2, r), listOf(0, 1, 3, 1, 2, 1), r)
        ChordQuality.MINOR_SEVEN ->
            Triple(listOf(-1, r, r + 2, r, r + 1, r), listOf(0, 1, 3, 1, 2, 1), r)
        ChordQuality.MAJOR_SEVEN ->
            Triple(listOf(-1, r, r + 2, r + 1, r + 2, r), listOf(0, 1, 3, 2, 4, 1), r)
        ChordQuality.SUS4 ->
            Triple(listOf(-1, r, r + 2, r + 2, r + 3, r), listOf(0, 1, 2, 3, 4, 1), r)
        // The sixth on the top four strings: the ring finger lies flat
        // across them at r + 2, the way the F6 chart shape does at 8.
        // No index barre: only the A string sits on r, so barreFret is null.
        ChordQuality.SIX ->
            Triple(listOf(-1, r, r + 2, r + 2, r + 2, r + 2), listOf(0, 1, 3, 3, 3, 3), null)
        // The diminished diamond with its root on the A string — the
        // Cdim x3454x every chord book prints, moved up the neck.
        ChordQuality.DIM ->
            Triple(listOf(-1, r, r + 1, r + 2, r + 1, -1), listOf(0, 1, 2, 4, 3, 0), null)
        else -> error("no A-shape for $quality")
    }

private typealias DiagramKey = Triple<Int, ChordQuality, Int?>

/** Builds the table once: the list the UI draws from, keyed by chord. */
private class DiagramTable {
    val diagrams = mutableListOf<ChordFingering>()
    val byKey = mutableMapOf<DiagramKey, ChordFingering>()

    fun add(
        rootPc: Int,
        quality: ChordQuality,
        frets: List<Int>,
        fingers: List<Int>,
        barreFret: Int? = null,
        bassPc: Int? = null,
    ) {
        // Open strings pin the diagram to the nut; otherwise it starts
        // at its lowest fretted string.
        val baseFret = if (frets.any { it == 0 }) 1 else (frets.filter { it > 0 }.minOrNull() ?: 1)
        val name = buildString {
            append(PC_NAME[rootPc])
            append(quality.suffix())
            if (bassPc != null) {
                append('/')
                append(PC_NAME[bassPc])
            }
        }
        val diagram = fingering(name, frets, fingers, barreFret, baseFret)
        diagrams += diagram
        byKey[DiagramKey(rootPc, quality, bassPc)] = diagram
    }

    /** The E-shape barre for [rootPc]: root on the low E string. */
    fun addEShape(rootPc: Int, quality: ChordQuality) {
        val r = (rootPc + 8) % 12
        val (frets, fingers, barre) = eShape(r, quality)
        add(rootPc, quality, frets, fingers, barre)
    }

    /** The A-shape barre for [rootPc]: root on the A string. */
    fun addAShape(rootPc: Int, quality: ChordQuality) {
        val r = (rootPc + 3) % 12
        val (frets, fingers, barre) = aShape(r, quality)
        add(rootPc, quality, frets, fingers, barre)
    }
}

private fun buildDiagrams(): Pair<List<ChordFingering>, Map<DiagramKey, ChordFingering>> {
    val t = DiagramTable()
    with(t) {
        // C — the open shapes, then the half-diminished up the neck.
        add(0, ChordQuality.MAJOR, listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0))
        add(0, ChordQuality.MINOR, listOf(-1, 3, 1, 0, 1, 3), listOf(0, 3, 1, 0, 2, 4))
        add(0, ChordQuality.SEVEN, listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0))
        add(0, ChordQuality.MINOR_SEVEN, listOf(-1, 3, 1, 3, 1, -1), listOf(0, 3, 1, 4, 2, 0))
        add(0, ChordQuality.MAJOR_SEVEN, listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0))
        add(0, ChordQuality.SUS4, listOf(-1, 3, 3, 0, 1, 1), listOf(0, 3, 4, 0, 1, 1))
        add(0, ChordQuality.ADD9, listOf(-1, 3, 2, 0, 3, 0), listOf(0, 3, 2, 0, 4, 0))
        add(0, ChordQuality.SIX, listOf(-1, 3, 2, 2, 1, 0), listOf(0, 4, 3, 2, 1, 0))
        add(0, ChordQuality.DIM, listOf(-1, 3, 4, 5, 4, -1), listOf(0, 1, 2, 4, 3, 0))
        add(0, ChordQuality.AUG, listOf(-1, 3, 2, 1, 1, 0), listOf(0, 3, 2, 1, 1, 0))
        add(0, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(8, -1, 8, 8, 7, -1), listOf(1, 0, 2, 3, 4, 0))
        // C# / Db — the A-shape barre at 4, add9 and aug up the neck.
        addAShape(1, ChordQuality.MAJOR)
        addAShape(1, ChordQuality.MINOR)
        addAShape(1, ChordQuality.SEVEN)
        addAShape(1, ChordQuality.MINOR_SEVEN)
        addAShape(1, ChordQuality.MAJOR_SEVEN)
        addAShape(1, ChordQuality.SUS4)
        addAShape(1, ChordQuality.SIX)
        add(1, ChordQuality.ADD9, listOf(-1, -1, 11, 10, 9, 11), listOf(0, 0, 3, 2, 1, 4))
        add(1, ChordQuality.DIM, listOf(-1, 4, 5, 6, 5, -1), listOf(0, 1, 2, 4, 3, 0))
        add(1, ChordQuality.AUG, listOf(9, -1, 11, 10, 10, -1), listOf(1, 0, 4, 2, 3, 0))
        add(1, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(9, -1, 9, 9, 8, -1), listOf(1, 0, 2, 3, 4, 0))
        // D — the open shapes.
        add(2, ChordQuality.MAJOR, listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2))
        add(2, ChordQuality.MINOR, listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1))
        add(2, ChordQuality.SEVEN, listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3))
        add(2, ChordQuality.MINOR_SEVEN, listOf(-1, -1, 0, 2, 1, 1), listOf(0, 0, 0, 2, 1, 1))
        add(2, ChordQuality.MAJOR_SEVEN, listOf(-1, -1, 0, 2, 2, 2), listOf(0, 0, 0, 1, 2, 3))
        add(2, ChordQuality.SUS4, listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 3, 4))
        add(2, ChordQuality.ADD9, listOf(-1, 5, 4, 2, 3, 0), listOf(0, 4, 3, 1, 2, 0))
        add(2, ChordQuality.SIX, listOf(-1, -1, 0, 2, 0, 2), listOf(0, 0, 0, 1, 0, 2))
        add(2, ChordQuality.DIM, listOf(-1, -1, 0, 1, 3, 1), listOf(0, 0, 0, 1, 3, 2))
        add(2, ChordQuality.AUG, listOf(-1, -1, 0, 3, 3, 2), listOf(0, 0, 0, 2, 3, 1))
        add(2, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(10, -1, 10, 10, 9, -1), listOf(1, 0, 2, 3, 4, 0))
        // Eb — the A-shape barre at 6.
        addAShape(3, ChordQuality.MAJOR)
        addAShape(3, ChordQuality.MINOR)
        addAShape(3, ChordQuality.SEVEN)
        addAShape(3, ChordQuality.MINOR_SEVEN)
        addAShape(3, ChordQuality.MAJOR_SEVEN)
        addAShape(3, ChordQuality.SUS4)
        addAShape(3, ChordQuality.SIX)
        add(3, ChordQuality.ADD9, listOf(-1, 6, 5, 3, 6, 3), listOf(0, 3, 2, 1, 4, 1), barreFret = 3)
        add(3, ChordQuality.DIM, listOf(-1, 6, 7, 8, 7, -1), listOf(0, 1, 2, 4, 3, 0))
        add(3, ChordQuality.AUG, listOf(11, -1, 13, 12, 12, -1), listOf(1, 0, 4, 2, 3, 0))
        add(3, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(11, -1, 11, 11, 10, -1), listOf(1, 0, 2, 3, 4, 0))
        // E — the open shapes.
        add(4, ChordQuality.MAJOR, listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0))
        add(4, ChordQuality.MINOR, listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0))
        add(4, ChordQuality.SEVEN, listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0))
        add(4, ChordQuality.MINOR_SEVEN, listOf(0, 2, 0, 0, 0, 0), listOf(0, 2, 0, 0, 0, 0))
        add(4, ChordQuality.MAJOR_SEVEN, listOf(0, 2, 1, 1, 0, 0), listOf(0, 2, 1, 1, 0, 0))
        add(4, ChordQuality.SUS4, listOf(0, 2, 2, 2, 0, 0), listOf(0, 2, 3, 4, 0, 0))
        add(4, ChordQuality.ADD9, listOf(0, 2, 4, 1, 0, 0), listOf(0, 2, 4, 1, 0, 0))
        add(4, ChordQuality.SIX, listOf(0, 2, 2, 1, 2, 0), listOf(0, 2, 3, 1, 4, 0))
        add(4, ChordQuality.DIM, listOf(0, 1, 2, 0, -1, -1), listOf(0, 1, 2, 0, 0, 0))
        add(4, ChordQuality.AUG, listOf(0, 3, 2, 1, 1, 0), listOf(0, 3, 2, 1, 1, 0))
        add(4, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(0, 1, 2, 0, 3, 0), listOf(0, 1, 2, 0, 3, 0))
        // F — the E-shape barre at 1; Fmaj7 and Fadd9 keep their open shapes.
        addEShape(5, ChordQuality.MAJOR)
        addEShape(5, ChordQuality.MINOR)
        addEShape(5, ChordQuality.SEVEN)
        addEShape(5, ChordQuality.MINOR_SEVEN)
        addEShape(5, ChordQuality.SUS4)
        add(5, ChordQuality.MAJOR_SEVEN, listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0))
        add(5, ChordQuality.ADD9, listOf(-1, -1, 3, 2, 1, 3), listOf(0, 0, 3, 2, 1, 4))
        add(5, ChordQuality.SIX, listOf(-1, -1, 3, 2, 3, 1), listOf(0, 0, 3, 2, 4, 1))
        add(5, ChordQuality.DIM, listOf(1, 2, 3, 1, -1, -1), listOf(1, 2, 3, 1, 0, 0))
        add(5, ChordQuality.AUG, listOf(1, -1, 3, 2, 2, -1), listOf(1, 0, 4, 2, 3, 0))
        add(5, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(1, -1, 1, 1, 0, -1), listOf(1, 0, 2, 3, 0, 0))
        // F# — the E-shape barre at 2.
        addEShape(6, ChordQuality.MAJOR)
        addEShape(6, ChordQuality.MINOR)
        addEShape(6, ChordQuality.SEVEN)
        addEShape(6, ChordQuality.MINOR_SEVEN)
        addEShape(6, ChordQuality.MAJOR_SEVEN)
        addEShape(6, ChordQuality.SUS4)
        add(6, ChordQuality.ADD9, listOf(-1, 9, 8, 6, 9, 6), listOf(0, 3, 2, 1, 4, 1), barreFret = 6)
        add(6, ChordQuality.SIX, listOf(-1, -1, 4, 3, 4, 2), listOf(0, 0, 3, 2, 4, 1))
        add(6, ChordQuality.DIM, listOf(2, 3, 4, 2, -1, -1), listOf(1, 2, 3, 1, 0, 0))
        add(6, ChordQuality.AUG, listOf(2, -1, 4, 3, 3, -1), listOf(1, 0, 4, 2, 3, 0))
        add(6, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(2, -1, 2, 2, 1, -1), listOf(1, 0, 2, 3, 4, 0))
        // G — the open shapes; minor and m7 are E-shape barres at 3.
        add(7, ChordQuality.MAJOR, listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3))
        add(7, ChordQuality.MINOR, listOf(3, 5, 5, 3, 3, 3), listOf(1, 3, 4, 1, 1, 1), barreFret = 3)
        add(7, ChordQuality.SEVEN, listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1))
        add(7, ChordQuality.MINOR_SEVEN, listOf(3, 5, 3, 3, 3, 3), listOf(1, 3, 1, 1, 1, 1), barreFret = 3)
        add(7, ChordQuality.MAJOR_SEVEN, listOf(3, 2, 0, 0, 0, 2), listOf(2, 1, 0, 0, 0, 3))
        add(7, ChordQuality.SUS4, listOf(3, 3, 0, 0, 1, 3), listOf(2, 3, 0, 0, 1, 4))
        add(7, ChordQuality.ADD9, listOf(3, 2, 0, 2, 0, 3), listOf(3, 1, 0, 2, 0, 4))
        add(7, ChordQuality.SIX, listOf(3, 2, 0, 0, 0, 0), listOf(3, 1, 0, 0, 0, 0))
        add(7, ChordQuality.DIM, listOf(3, 4, 5, 3, -1, -1), listOf(1, 2, 3, 1, 0, 0))
        add(7, ChordQuality.AUG, listOf(3, 2, 1, 0, 0, 3), listOf(3, 2, 1, 0, 0, 4))
        add(7, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(3, -1, 3, 3, 2, -1), listOf(1, 0, 2, 3, 4, 0))
        // G# — the E-shape barre at 4.
        addEShape(8, ChordQuality.MAJOR)
        addEShape(8, ChordQuality.MINOR)
        addEShape(8, ChordQuality.SEVEN)
        addEShape(8, ChordQuality.MINOR_SEVEN)
        addEShape(8, ChordQuality.MAJOR_SEVEN)
        addEShape(8, ChordQuality.SUS4)
        add(8, ChordQuality.ADD9, listOf(-1, -1, 6, 5, 4, 6), listOf(0, 0, 3, 2, 1, 4))
        add(8, ChordQuality.SIX, listOf(-1, -1, 6, 5, 6, 4), listOf(0, 0, 3, 2, 4, 1))
        add(8, ChordQuality.DIM, listOf(4, 5, 6, 4, -1, -1), listOf(1, 2, 3, 1, 0, 0))
        add(8, ChordQuality.AUG, listOf(4, -1, 6, 5, 5, -1), listOf(1, 0, 4, 2, 3, 0))
        add(8, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(4, -1, 4, 4, 3, -1), listOf(1, 0, 2, 3, 4, 0))
        // A — the open shapes, plus the Asus2 the old list had.
        add(9, ChordQuality.MAJOR, listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0))
        add(9, ChordQuality.MINOR, listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0))
        add(9, ChordQuality.SEVEN, listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0))
        add(9, ChordQuality.MINOR_SEVEN, listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0))
        add(9, ChordQuality.MAJOR_SEVEN, listOf(-1, 0, 2, 1, 2, 0), listOf(0, 0, 2, 1, 3, 0))
        add(9, ChordQuality.SUS4, listOf(-1, 0, 2, 2, 3, 0), listOf(0, 0, 1, 2, 3, 0))
        add(9, ChordQuality.SUS2, listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 1, 2, 0, 0))
        add(9, ChordQuality.ADD9, listOf(-1, 0, 2, 4, 2, 0), listOf(0, 0, 1, 3, 2, 0))
        add(9, ChordQuality.SIX, listOf(-1, 0, 2, 2, 2, 2), listOf(0, 0, 1, 2, 3, 4))
        add(9, ChordQuality.DIM, listOf(-1, 0, 1, 2, 1, -1), listOf(0, 0, 1, 2, 3, 0))
        add(9, ChordQuality.AUG, listOf(-1, 0, 3, 2, 2, 1), listOf(0, 0, 4, 2, 3, 1))
        add(9, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(-1, 0, 1, 2, 1, 3), listOf(0, 0, 1, 3, 2, 4))
        // Bb — E-shape major kept from the old list, the rest A-shape at 1.
        add(10, ChordQuality.MAJOR, listOf(1, 1, 3, 3, 3, 1), listOf(1, 1, 2, 3, 4, 1), barreFret = 1)
        addAShape(10, ChordQuality.MINOR)
        addAShape(10, ChordQuality.SEVEN)
        addAShape(10, ChordQuality.MINOR_SEVEN)
        addAShape(10, ChordQuality.MAJOR_SEVEN)
        addAShape(10, ChordQuality.SUS4)
        addAShape(10, ChordQuality.SIX)
        add(10, ChordQuality.ADD9, listOf(-1, 1, 0, 3, 1, 1), listOf(0, 1, 0, 4, 2, 3))
        add(10, ChordQuality.DIM, listOf(-1, 1, 2, 3, 2, -1), listOf(0, 1, 2, 4, 3, 0))
        add(10, ChordQuality.AUG, listOf(6, -1, 8, 7, 7, -1), listOf(1, 0, 4, 2, 3, 0))
        add(10, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(6, -1, 6, 6, 5, -1), listOf(1, 0, 2, 3, 4, 0))
        // B — A-shape at 2; 7 and m7 keep their open shapes.
        addAShape(11, ChordQuality.MAJOR)
        add(11, ChordQuality.MINOR, listOf(-1, 2, 4, 4, 3, 2), listOf(0, 1, 3, 4, 2, 1), barreFret = 2)
        add(11, ChordQuality.SEVEN, listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4))
        add(11, ChordQuality.MINOR_SEVEN, listOf(-1, 2, 0, 2, 0, 2), listOf(0, 1, 0, 2, 0, 3))
        addAShape(11, ChordQuality.MAJOR_SEVEN)
        addAShape(11, ChordQuality.SUS4)
        addAShape(11, ChordQuality.SIX)
        add(11, ChordQuality.ADD9, listOf(-1, 2, 1, -1, 2, 2), listOf(0, 2, 1, 0, 3, 4))
        add(11, ChordQuality.DIM, listOf(-1, 2, 3, 4, 3, -1), listOf(0, 1, 2, 4, 3, 0))
        add(11, ChordQuality.AUG, listOf(7, -1, 9, 8, 8, -1), listOf(1, 0, 4, 2, 3, 0))
        add(11, ChordQuality.MINOR_SEVEN_FLAT_FIVE, listOf(7, -1, 7, 7, 6, -1), listOf(1, 0, 2, 3, 4, 0))
        // The slash chords a sheet actually writes: the bass note is the
        // lowest string that sounds, and the shape is its own, not the
        // plain chord with the bass ignored.
        add(2, ChordQuality.MAJOR, listOf(-1, -1, 4, 2, 3, 2), listOf(0, 0, 4, 1, 3, 2), bassPc = 6)
        add(7, ChordQuality.MAJOR, listOf(-1, 2, 0, 0, 0, 3), listOf(0, 1, 0, 0, 0, 4), bassPc = 11)
        add(0, ChordQuality.MAJOR, listOf(0, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0), bassPc = 4)
        add(4, ChordQuality.MAJOR, listOf(4, 2, 2, 1, 0, 0), listOf(4, 2, 3, 1, 0, 0), bassPc = 8)
        add(9, ChordQuality.MAJOR, listOf(-1, 4, 2, 2, 2, 0), listOf(0, 4, 1, 2, 3, 0), bassPc = 1)
        add(0, ChordQuality.MAJOR, listOf(3, 3, 2, 0, 1, 0), listOf(3, 4, 2, 0, 1, 0), bassPc = 7)
        add(2, ChordQuality.MAJOR, listOf(-1, 0, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2), bassPc = 9)
        add(7, ChordQuality.MAJOR, listOf(-1, -1, 0, 0, 0, 3), listOf(0, 0, 0, 0, 0, 3), bassPc = 2)
        add(4, ChordQuality.MINOR, listOf(-1, 2, 2, 0, 0, 0), listOf(0, 1, 2, 0, 0, 0), bassPc = 11)
        add(9, ChordQuality.MINOR, listOf(3, 0, 2, 2, 1, 0), listOf(4, 0, 2, 3, 1, 0), bassPc = 7)
        add(5, ChordQuality.MAJOR, listOf(-1, 0, 3, 2, 1, 1), listOf(0, 0, 3, 2, 1, 1), bassPc = 9)
    }
    return t.diagrams to t.byKey
}

private val BUILT_DIAGRAMS = buildDiagrams()

/**
 * Every fingering the table knows: 12 roots × 11 qualities, the 11
 * slash chords above, and the open Asus2 the old list had.
 */
val CHORD_DIAGRAMS: List<ChordFingering> = BUILT_DIAGRAMS.first

private val DIAGRAM_BY_KEY: Map<DiagramKey, ChordFingering> = BUILT_DIAGRAMS.second

private val CHORD_NAME = Regex("""^([A-Ga-g])([#b]?)(.*)$""")
private val BASS_NOTE = Regex("""^([A-Ga-g])([#b]?)$""")

/**
 * What the suffix after a root means. The case-sensitive ones go
 * first: "M" is major and "m" is minor, "M7" a major seventh and "m7"
 * a minor one — lowercasing first would read them as the same chord.
 */
private fun parseQuality(suffix: String): ChordQuality? {
    when (suffix) {
        "M" -> return ChordQuality.MAJOR
        "M7" -> return ChordQuality.MAJOR_SEVEN
        "Δ7" -> return ChordQuality.MAJOR_SEVEN
        "ø", "ø7" -> return ChordQuality.MINOR_SEVEN_FLAT_FIVE
        "°" -> return ChordQuality.DIM
    }
    return when (suffix.lowercase()) {
        "", "maj", "major" -> ChordQuality.MAJOR
        "m", "min", "minor", "-" -> ChordQuality.MINOR
        "7" -> ChordQuality.SEVEN
        "m7", "min7" -> ChordQuality.MINOR_SEVEN
        "maj7", "ma7" -> ChordQuality.MAJOR_SEVEN
        "sus4", "sus", "4" -> ChordQuality.SUS4
        "sus2" -> ChordQuality.SUS2
        "add9", "add2" -> ChordQuality.ADD9
        "6" -> ChordQuality.SIX
        "dim", "o" -> ChordQuality.DIM
        "aug", "+", "#5" -> ChordQuality.AUG
        "m7b5", "m7-5", "min7b5", "m7♭5" -> ChordQuality.MINOR_SEVEN_FLAT_FIVE
        else -> null
    }
}

/**
 * The fingering for [chordName], matched the way sheets write chords:
 * case and spaces do not matter ("em", "E m" and "Em" are the same
 * chord), the long spellings ("Emin", "Emin7") find their short form,
 * and flats and sharps are the same note ("Bb" and "A#" play alike).
 * The chord looked up is the one shown — after transposition, not
 * before it — and a slash bass looks up its own shape ("D/F#" is
 * xx4232, not the plain D). Null when the table has no shape for it:
 * "N.C.", a chord with a quality it does not cover ("Em9", "C5"), or
 * a slash it does not know ("C/D").
 */
fun findChordDiagram(chordName: String): ChordFingering? {
    val compact = chordName.replace(" ", "")
    if (compact.isEmpty() || compact.equals("N.C.", ignoreCase = true)) return null
    val main = compact.substringBefore("/")
    val rootMatch = CHORD_NAME.matchEntire(main) ?: return null
    val (letter, accidental, suffix) = rootMatch.destructured
    val rootPc = notePc(letter.first().uppercaseChar(), accidental.singleOrNull()) ?: return null
    val quality = parseQuality(suffix) ?: return null
    val bassPc = if (compact.contains("/")) {
        val bassMatch = BASS_NOTE.matchEntire(compact.substringAfter("/")) ?: return null
        val (bassLetter, bassAccidental) = bassMatch.destructured
        notePc(bassLetter.first().uppercaseChar(), bassAccidental.singleOrNull()) ?: return null
    } else {
        null
    }
    return DIAGRAM_BY_KEY[DiagramKey(rootPc, quality, bassPc)]
}

/**
 * A chord's diagram from the sheet's own fingering head, for chords
 * the diagram table does not know — slash chords like A/E, whose
 * fingering the sheet prints (077650) but the table never filed.
 * The name is un-transposed first (the chips show the transposed
 * chord), then the frets move up by the transposition, so the shape
 * sounds what is shown. A sheet gives no finger numbers, so the dots
 * carry none; the frets are the sheet's own, never invented. Null
 * when the sheet has no fingering for the chord, or the shape would
 * fall off the neck.
 */
fun fingeringFromSheet(sheet: ChordSheet, chordName: String, transpose: Int = 0): ChordFingering? {
    val compact = chordName.replace(" ", "")
    if (compact.isEmpty()) return null
    val sheetName = transposeChord(compact, -transpose)
    val frets = sheet.fingerings[sheetName]
        ?: sheet.fingerings.entries.firstOrNull { it.key.equals(sheetName, ignoreCase = true) }?.value
        ?: return null
    val shifted = frets.map { fret -> if (fret < 0) -1 else fret + transpose }
    if (shifted.any { it < -1 || it > 15 }) return null
    val baseFret = shifted.filter { it > 0 }.minOrNull() ?: 1
    return ChordFingering(
        name = compact,
        frets = shifted,
        fingers = List(6) { 0 },
        barreFret = null,
        baseFret = baseFret,
    )
}

/**
 * The pitch classes (0 = C, 11 = B) of a chord's tones, for the singer
 * and the scale viewer: the notes that belong to the chord. A slash bass
 * adds its own note. Null when the name is not a chord this table reads —
 * the same names [findChordDiagram] refuses.
 *
 * Standard intervals above the root: major 0-4-7, minor 0-3-7, dominant
 * seventh 0-4-7-10, minor seventh 0-3-7-10, major seventh 0-4-7-11,
 * sus4 0-5-7, sus2 0-2-7, add9 0-4-7-2, sixth 0-4-7-9, diminished
 * 0-3-6, augmented 0-4-8, half-diminished 0-3-6-10.
 */
fun chordTones(chordName: String): List<Int>? {
    val compact = chordName.replace(" ", "")
    if (compact.isEmpty() || compact.equals("N.C.", ignoreCase = true)) return null
    val main = compact.substringBefore("/")
    val rootMatch = CHORD_NAME.matchEntire(main) ?: return null
    val (letter, accidental, suffix) = rootMatch.destructured
    val rootPc = notePc(letter.first().uppercaseChar(), accidental.singleOrNull()) ?: return null
    val quality = parseQuality(suffix) ?: return null
    val intervals = when (quality) {
        ChordQuality.MAJOR -> listOf(0, 4, 7)
        ChordQuality.MINOR -> listOf(0, 3, 7)
        ChordQuality.SEVEN -> listOf(0, 4, 7, 10)
        ChordQuality.MINOR_SEVEN -> listOf(0, 3, 7, 10)
        ChordQuality.MAJOR_SEVEN -> listOf(0, 4, 7, 11)
        ChordQuality.SUS4 -> listOf(0, 5, 7)
        ChordQuality.SUS2 -> listOf(0, 2, 7)
        ChordQuality.ADD9 -> listOf(0, 4, 7, 2)
        ChordQuality.SIX -> listOf(0, 4, 7, 9)
        ChordQuality.DIM -> listOf(0, 3, 6)
        ChordQuality.AUG -> listOf(0, 4, 8)
        ChordQuality.MINOR_SEVEN_FLAT_FIVE -> listOf(0, 3, 6, 10)
    }
    val tones = intervals.map { (rootPc + it) % 12 }.toMutableList()
    if (compact.contains("/")) {
        val bassMatch = BASS_NOTE.matchEntire(compact.substringAfter("/")) ?: return null
        val (bassLetter, bassAccidental) = bassMatch.destructured
        val bassPc = notePc(bassLetter.first().uppercaseChar(), bassAccidental.singleOrNull())
            ?: return null
        if (bassPc !in tones) tones += bassPc
    }
    return tones
}
