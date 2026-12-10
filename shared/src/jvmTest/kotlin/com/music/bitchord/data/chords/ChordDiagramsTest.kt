package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChordDiagramsTest {

    @Test
    fun `the open C shape is the textbook one`() {
        val c = findChordDiagram("C")!!
        assertEquals(listOf(-1, 3, 2, 0, 1, 0), c.frets)
        assertEquals(listOf(0, 3, 2, 0, 1, 0), c.fingers)
        assertEquals(false, c.isBarre)
    }

    @Test
    fun `G is 320003`() {
        assertEquals(listOf(3, 2, 0, 0, 0, 3), findChordDiagram("G")!!.frets)
    }

    @Test
    fun `F is a full barre at the first fret`() {
        val f = findChordDiagram("F")!!
        assertEquals(1, f.barreFret)
        assertTrue(f.isBarre)
        assertEquals(listOf(1, 3, 3, 2, 1, 1), f.frets)
    }

    @Test
    fun `B7 is x21202`() {
        assertEquals(listOf(-1, 2, 1, 2, 0, 2), findChordDiagram("B7")!!.frets)
    }

    @Test
    fun `lookup ignores case spaces and long spellings`() {
        assertEquals("Em", findChordDiagram("em")!!.name)
        assertEquals("Em", findChordDiagram("E m")!!.name)
        assertEquals("Em", findChordDiagram("Emin")!!.name)
        assertEquals("Em7", findChordDiagram("Emin7")!!.name)
        assertEquals("Em", findChordDiagram("Emin")!!.name)
    }

    @Test
    fun `a slash chord gets its own shape not the plain chord`() {
        val slash = findChordDiagram("D/F#")!!
        assertEquals("D/F#", slash.name)
        assertEquals(listOf(-1, -1, 4, 2, 3, 2), slash.frets)
        assertEquals("G/B", findChordDiagram("G/B")!!.name)
        assertEquals("Em/B", findChordDiagram("Em/B")!!.name)
    }

    @Test
    fun `flats and sharps are the same chord`() {
        assertEquals(findChordDiagram("Bb")!!.frets, findChordDiagram("A#")!!.frets)
        assertEquals(findChordDiagram("Eb")!!.frets, findChordDiagram("D#")!!.frets)
        assertEquals(findChordDiagram("Dbm7")!!.frets, findChordDiagram("C#m7")!!.frets)
    }

    @Test
    fun `M7 is major seventh and m7 is minor seventh`() {
        assertEquals("Cmaj7", findChordDiagram("CM7")!!.name)
        assertEquals("Cm7", findChordDiagram("Cm7")!!.name)
        assertEquals("Am7b5", findChordDiagram("Aø7")!!.name)
        assertEquals("Am7b5", findChordDiagram("Am7b5")!!.name)
    }

    @Test
    fun `a transposed chord finds its own diagram`() {
        assertEquals("E/G#", findChordDiagram(transposeChord("D/F#", 2))!!.name)
        assertEquals("C#", findChordDiagram(transposeChord("C", 1))!!.name)
        assertEquals("F#m7", findChordDiagram(transposeChord("Em7", 2))!!.name)
        assertEquals("Bbmaj7", findChordDiagram(transposeChord("Amaj7", 1))!!.name)
    }

    @Test
    fun `unknown chords and N C return nothing instead of a wrong shape`() {
        assertNull(findChordDiagram("N.C."))
        assertNull(findChordDiagram("H"))
        assertNull(findChordDiagram("C#m9"))
        assertNull(findChordDiagram("Em9"))
        assertNull(findChordDiagram("C5"))
        assertNull(findChordDiagram("C/D"))
        assertNull(findChordDiagram(""))
    }

    @Test
    fun `the table covers every root in every quality plus the slash chords`() {
        val roots = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B")
        val suffixes = listOf("", "m", "7", "m7", "maj7", "sus4", "add9", "6", "dim", "aug", "m7b5")
        for (root in roots) {
            for (suffix in suffixes) {
                assertNotNull(findChordDiagram(root + suffix), root + suffix)
            }
        }
        for (slash in listOf("D/F#", "G/B", "C/E", "E/G#", "A/C#", "C/G", "D/A", "G/D", "Em/B", "Am/G", "F/A")) {
            assertNotNull(findChordDiagram(slash), slash)
        }
        // 12 roots × 11 qualities, the 11 slash chords, and the open Asus2.
        assertEquals(144, CHORD_DIAGRAMS.size)
    }

    @Test
    fun `every diagram has six strings six fingers and frets in range`() {
        for (diagram in CHORD_DIAGRAMS) {
            assertEquals(6, diagram.frets.size, diagram.name)
            assertEquals(6, diagram.fingers.size, diagram.name)
            assertTrue(diagram.frets.all { it in -1..14 }, diagram.name)
            assertTrue(diagram.fingers.all { it in 0..4 }, diagram.name)
            // A fingered string is never muted, a muted string has no finger.
            diagram.frets.forEachIndexed { i, fret ->
                if (fret == -1) assertEquals(0, diagram.fingers[i], diagram.name)
                if (diagram.fingers[i] > 0) assertTrue(fret > 0, diagram.name)
            }
            // At least one string sounds.
            assertTrue(diagram.frets.any { it >= 0 }, diagram.name)
        }
    }

    @Test
    fun `a barre spans at least two strings at the lowest fretted fret`() {
        for (diagram in CHORD_DIAGRAMS) {
            val barre = diagram.barreFret ?: continue
            val lowest = diagram.frets.filter { it > 0 }.min()
            assertEquals(lowest, barre, diagram.name)
            assertTrue(diagram.frets.count { it == barre } >= 2, diagram.name)
        }
    }

    @Test
    fun `every diagram starts at the nut or its lowest fret and fits the five fret grid`() {
        for (diagram in CHORD_DIAGRAMS) {
            val lowest = diagram.frets.filter { it > 0 }.minOrNull() ?: 1
            assertEquals(if (diagram.frets.any { it == 0 }) 1 else lowest, diagram.baseFret, diagram.name)
            assertTrue(diagram.maxFret - diagram.baseFret <= 4, diagram.name)
        }
    }

    // --- The notes each diagram actually sounds, in standard tuning. ---

    /** Pitch class of each open string, low E to high e. */
    private val openStringPc = listOf(4, 9, 2, 7, 11, 4)

    /** The pitch classes a chord may sound, and the ones it must sound. */
    private fun tonesFor(suffix: String): Pair<Set<Int>, Set<Int>> = when (suffix) {
        "" -> setOf(0, 4, 7) to setOf(0, 4)
        "m" -> setOf(0, 3, 7) to setOf(0, 3)
        "7" -> setOf(0, 4, 7, 10) to setOf(0, 4, 10)
        "m7" -> setOf(0, 3, 7, 10) to setOf(0, 3, 10)
        "maj7" -> setOf(0, 4, 7, 11) to setOf(0, 4, 11)
        "sus4" -> setOf(0, 5, 7) to setOf(0, 5)
        "sus2" -> setOf(0, 2, 7) to setOf(0, 2)
        "add9" -> setOf(0, 4, 7, 2) to setOf(0, 4, 2)
        "6" -> setOf(0, 4, 7, 9) to setOf(0, 4, 9)
        "dim" -> setOf(0, 3, 6) to setOf(0, 3, 6)
        "aug" -> setOf(0, 4, 8) to setOf(0, 4, 8)
        "m7b5" -> setOf(0, 3, 6, 10) to setOf(0, 3, 6, 10)
        else -> error("no tones for $suffix")
    }

    private fun notePc(letter: Char, accidental: Char?): Int {
        val base = when (letter) {
            'C' -> 0
            'D' -> 2
            'E' -> 4
            'F' -> 5
            'G' -> 7
            'A' -> 9
            'B' -> 11
            else -> error("bad note $letter")
        }
        return when (accidental) {
            '#' -> (base + 1) % 12
            'b' -> (base + 11) % 12
            else -> base
        }
    }

    @Test
    fun `every diagram sounds only its chord tones with the right bass`() {
        val namePattern = Regex("""^([A-G])([#b]?)([^/]*)(?:/([A-G][#b]?))?$""")
        for (diagram in CHORD_DIAGRAMS) {
            val match = namePattern.matchEntire(diagram.name)
                ?: error("unparsable diagram name ${diagram.name}")
            val (letter, accidental, suffix, bass) = match.destructured
            val rootPc = notePc(letter.single(), accidental.singleOrNull())
            val (allowed, required) = tonesFor(suffix)
            val sounding = diagram.frets.mapIndexedNotNull { string, fret ->
                if (fret < 0) null else (openStringPc[string] + fret) % 12
            }
            assertTrue(sounding.isNotEmpty(), diagram.name)
            val relative = sounding.map { (it - rootPc + 12) % 12 }
            if (bass.isNotEmpty()) {
                // A slash bass may sit outside the triad (Am/G: G is
                // the flat seventh, not a chord tone). It is the lowest
                // string that sounds; the rest are chord tones.
                val bassPc = notePc(bass.first(), bass.getOrNull(1))
                assertEquals(bassPc, sounding.first(), "${diagram.name} bass")
                val chordNotes = relative.drop(1).toSet()
                assertTrue(chordNotes.all { it in allowed }, "${diagram.name} sounds $chordNotes")
                assertTrue(required.all { it in chordNotes }, "${diagram.name} lacks $required in $chordNotes")
            } else {
                // Every sounding note belongs to the chord, the notes
                // that define it are all there, and the bass is the
                // root or the fifth (a first-position inversion like
                // Bb 113331, whose lowest note is F).
                val relSet = relative.toSet()
                assertTrue(relSet.all { it in allowed }, "${diagram.name} sounds $relSet")
                assertTrue(required.all { it in relSet }, "${diagram.name} lacks $required in $relSet")
                assertTrue(relative.first() == 0 || relative.first() == 7, "${diagram.name} bass")
            }
        }
    }
}
