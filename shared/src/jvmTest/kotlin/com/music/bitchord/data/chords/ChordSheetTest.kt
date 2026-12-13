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

    @Test
    fun `the fingering head is read off the sheet`() {
        // The head of Hombre Al Agua, as the catalogue prints it.
        val content = "[ch]E[/ch]       022100\n" +
            "[ch]Em7[/ch]     055430\n" +
            "[ch]A/E[/ch]     077650\n" +
            "[ch]Cadd9[/ch]   x32030\n" +
            "\n" +
            "[Intro]\n" +
            "[ch]E[/ch]  [ch]Em7[/ch]  [ch]A/E[/ch]  x2,  [ch]E[/ch]"
        val fingerings = extractSheetFingerings(parseChordContent(content))
        assertEquals(
            mapOf(
                "E" to listOf(0, 2, 2, 1, 0, 0),
                "Em7" to listOf(0, 5, 5, 4, 3, 0),
                "A/E" to listOf(0, 7, 7, 6, 5, 0),
                "Cadd9" to listOf(-1, 3, 2, 0, 3, 0),
            ),
            fingerings,
        )
    }

    @Test
    fun `a slash chord the table does not know draws from the sheet`() {
        val sheet = ChordSheet(
            title = "Hombre Al Agua",
            artist = "Soda Stereo",
            sourceUrl = "",
            lines = emptyList(),
            fingerings = mapOf("A/E" to listOf(0, 7, 7, 6, 5, 0)),
        )
        val fingering = fingeringFromSheet(sheet, "A/E")!!
        assertEquals(listOf(0, 7, 7, 6, 5, 0), fingering.frets)
        assertEquals(5, fingering.baseFret)
        assertEquals("A/E", fingering.name)
    }

    @Test
    fun `a sheet fingering follows the transposition`() {
        val sheet = ChordSheet(
            title = "Hombre Al Agua",
            artist = "Soda Stereo",
            sourceUrl = "",
            lines = emptyList(),
            fingerings = mapOf("A/E" to listOf(0, 7, 7, 6, 5, 0)),
        )
        // The chip shows B/F# at +2; the sheet's A/E shape moves up with it.
        val fingering = fingeringFromSheet(sheet, "B/F#", 2)!!
        assertEquals(listOf(2, 9, 9, 8, 7, 2), fingering.frets)
        assertEquals(2, fingering.baseFret)
    }

    @Test
    fun `a long line cuts into chord-over-word pieces that can wrap`() {
        // The Someday chorus line that ran off the phone's edge:
        // "depth" read as "dept" and the F#m after it as F#.
        val line = SheetLine.ChordsAndLyric(
            chords = listOf(ChordAt(0, "G"), ChordAt(18, "D"), ChordAt(30, "Em")),
            lyric = "Oh, Maya says I'm lacking in depth",
        )
        assertEquals(
            listOf(
                SheetSegment("G", "Oh,"),
                SheetSegment(null, "Maya"),
                SheetSegment(null, "says"),
                SheetSegment(null, "I'm"),
                SheetSegment("D", "lacking"),
                SheetSegment(null, "in"),
                SheetSegment("Em", "depth"),
            ),
            sheetLineSegments(line, 0),
        )
    }

    @Test
    fun `segments transpose with the sheet`() {
        val line = SheetLine.ChordsAndLyric(
            chords = listOf(ChordAt(0, "A"), ChordAt(8, "Bm")),
            lyric = "In many ways",
        )
        assertEquals(
            listOf(
                SheetSegment("B", "In"),
                SheetSegment(null, "many"),
                SheetSegment("C#m", "ways"),
            ),
            sheetLineSegments(line, 2),
        )
    }

    @Test
    fun `a chord-only line and a separator line come back as chords alone`() {
        val run = SheetLine.ChordsAndLyric(
            chords = listOf(ChordAt(0, "Em9"), ChordAt(5, "D/F#"), ChordAt(11, "G")),
            lyric = "",
        )
        assertEquals(
            listOf(
                SheetSegment("Em9", ""),
                SheetSegment("D/F#", ""),
                SheetSegment("G", ""),
            ),
            sheetLineSegments(run, 0),
        )
        // "G - Am - C - G" inline: the lyric is only the separators.
        val separators = parseChordContent("[ch]G[/ch] - [ch]Am[/ch] - [ch]C[/ch] - [ch]G[/ch]")
            .single() as SheetLine.ChordsAndLyric
        assertEquals(
            listOf(
                SheetSegment("G", ""),
                SheetSegment("Am", ""),
                SheetSegment("C", ""),
                SheetSegment("G", ""),
            ),
            sheetLineSegments(separators, 0),
        )
    }

    @Test
    fun `intro chords stand before the word and a second chord follows it`() {
        // Hombre Al Agua's intro: two chords, then the repeat mark.
        val intro = parseChordContent("[ch]E[/ch]  [ch]Em7[/ch]  [ch]A/E[/ch]  x2,  [ch]E[/ch]")
            .single() as SheetLine.ChordsAndLyric
        assertEquals(
            listOf(
                SheetSegment("E", ""),
                SheetSegment("Em7", ""),
                SheetSegment("A/E", "x2,"),
                SheetSegment("E", ""),
            ),
            sheetLineSegments(intro, 0),
        )
    }

    @Test
    fun `a plain lyric line is just its words`() {
        val line = SheetLine.ChordsAndLyric(emptyList(), "una línea sin acordes")
        assertEquals(
            listOf(
                SheetSegment(null, "una"),
                SheetSegment(null, "línea"),
                SheetSegment(null, "sin"),
                SheetSegment(null, "acordes"),
            ),
            sheetLineSegments(line, 0),
        )
    }
}
