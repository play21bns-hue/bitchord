package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChordSheetTest {

    @Test
    fun `slash chords transpose both the root and the bass`() {
        assertEquals("E/G#", transposeChord("D/F#", 2))
        assertEquals("C/E", transposeChord("D/F#", -2))
        assertEquals("A#/D", transposeChord("G/B", 3))
    }

    @Test
    fun `suffixes survive transposition`() {
        assertEquals("Dm9", transposeChord("Em9", -2))
        assertEquals("A#7", transposeChord("A7", 1))
        assertEquals("Dm7", transposeChord("C#m7", 1))
        assertEquals("Fm7b5", transposeChord("F#m7b5", -1))
    }

    @Test
    fun `flats stay flats and sharps stay sharps`() {
        assertEquals("B", transposeChord("Bb", 1))
        assertEquals("Bb", transposeChord("Ab", 2))
        assertEquals("F", transposeChord("G", -2))
        assertEquals("C", transposeChord("B", 1))
    }

    @Test
    fun `a full octave and a non-chord come back untouched`() {
        assertEquals("D/F#", transposeChord("D/F#", 12))
        assertEquals("D/F#", transposeChord("D/F#", 0))
        assertEquals("N.C.", transposeChord("N.C.", 2))
    }

    @Test
    fun `a tab block parses into chords over its lyric line`() {
        val content = "[tab]   [ch]D/F#[/ch]               [ch]Em9[/ch]\r\n" +
            "Las tazas sobre el mantel[/tab]\r\n" +
            "[tab]    [ch]G[/ch]\r\n" +
            "un poco de miel[/tab]"
        val lines = parseChordContent(content)
        assertEquals(2, lines.size)
        val first = lines[0] as SheetLine.ChordsAndLyric
        assertEquals("Las tazas sobre el mantel", first.lyric)
        assertEquals(listOf(ChordAt(3, "D/F#"), ChordAt(22, "Em9")), first.chords)
        val second = lines[1] as SheetLine.ChordsAndLyric
        assertEquals("un poco de miel", second.lyric)
        assertEquals(listOf(ChordAt(4, "G")), second.chords)
    }

    @Test
    fun `section markers and chord-only lines parse as their own lines`() {
        val content = "[Interlude]\r\n\r\n[ch]Em9[/ch]  [ch]D/F#[/ch]  [ch]G[/ch]\r\n\r\n[Ending]"
        val lines = parseChordContent(content)
        assertEquals(SheetLine.Header("Interlude"), lines[0])
        assertEquals(SheetLine.Blank, lines[1])
        val chords = lines[2] as SheetLine.ChordsAndLyric
        assertEquals("", chords.lyric)
        assertEquals(listOf(ChordAt(0, "Em9"), ChordAt(5, "D/F#"), ChordAt(11, "G")), chords.chords)
        assertEquals(SheetLine.Blank, lines[3])
        assertEquals(SheetLine.Header("Ending"), lines[4])
    }

    @Test
    fun `a transposed chord row keeps its columns`() {
        val row = buildChordRow(listOf(ChordAt(3, "D/F#"), ChordAt(22, "Em9")), 2)
        assertEquals("   E/G#               F#m9", row)
    }

    @Test
    fun `titles match with or without accents`() {
        assertEquals("te para tres", ChordsRepository.normalizeTitle("Té Para Tres"))
        assertEquals("te para tres", ChordsRepository.normalizeTitle("Te Para Tres"))
        assertEquals(
            "en la ciudad de la furia",
            ChordsRepository.normalizeTitle("En La Ciudad De La Furia"),
        )
        assertEquals(
            "en la ciudad de la furia remastered",
            ChordsRepository.normalizeTitle("En La Ciudad De La Furia (Remastered)"),
        )
    }

    @Test
    fun `no tab closing leaks into a lyric line`() {
        val lines = parseChordContent("[tab] [ch]G[/ch]\r\nun poco de miel[/tab]")
        val line = lines[0] as SheetLine.ChordsAndLyric
        assertEquals("un poco de miel", line.lyric)
        assertTrue(lines.none { (it as? SheetLine.ChordsAndLyric)?.lyric?.contains("[/tab]") == true })
    }
}
