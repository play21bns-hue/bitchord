package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChordsApiTest {

    @Test
    fun `remaster packaging comes off the title`() {
        assertEquals(
            "De Música Ligera",
            ChordsRepository.cleanTitlePackaging("De Música Ligera (Remasterizado 2007)"),
        )
        assertEquals(
            "En La Ciudad De La Furia",
            ChordsRepository.cleanTitlePackaging("En La Ciudad De La Furia (Remastered)"),
        )
        assertEquals(
            "De Música Ligera",
            ChordsRepository.cleanTitlePackaging("De Música Ligera - Remasterizado 2007"),
        )
        assertEquals(
            "De Música Ligera",
            ChordsRepository.cleanTitlePackaging("De Música Ligera [Remaster 2011]"),
        )
    }

    @Test
    fun `any bracketed packaging comes off the title`() {
        // A tour bracket is packaging too: En Remolinos with it
        // returns nothing from the catalogue, without it two sheets.
        assertEquals(
            "En Remolinos",
            ChordsRepository.cleanTitlePackaging("En Remolinos (Me Verás Volver Gira 2007)"),
        )
        assertEquals(
            "Someday",
            ChordsRepository.cleanTitlePackaging("Someday (Live)"),
        )
        assertEquals(
            "Someday",
            ChordsRepository.cleanTitlePackaging("Someday (Acoustic)"),
        )
    }

    @Test
    fun `a remastered title matches the filed title`() {
        assertEquals(
            "de musica ligera",
            ChordsRepository.normalizeForMatch("De Música Ligera (Remasterizado 2007)"),
        )
        assertEquals(
            "de musica ligera",
            ChordsRepository.normalizeForMatch("De Música Ligera"),
        )
    }

    @Test
    fun `the capo is read off the head of the sheet`() {
        assertEquals(
            2,
            ChordsRepository.detectCapo("Capo 2 for the original, capo 1 for the acoustic cover.\n\n[Intro]\n"),
        )
        assertEquals(
            1,
            ChordsRepository.detectCapo("capo 1\n\n[ch]G[/ch]"),
        )
        assertEquals(0, ChordsRepository.detectCapo("Chords\n\n[tab]   [ch]A[/ch]"))
    }

    @Test
    fun `a capo mentioned deep in the lyrics does not misfire`() {
        val content = "Verse\n\n".repeat(4) + "he wore a capo on the third fret\n"
        assertEquals(0, ChordsRepository.detectCapo(content))
    }

    @Test
    fun `a capo sheet transposes to real pitch`() {
        val sheet = ChordSheet(
            title = "Someday",
            artist = "The Strokes",
            sourceUrl = "",
            lines = listOf(
                SheetLine.ChordsAndLyric(
                    listOf(ChordAt(0, "G"), ChordAt(4, "Am"), ChordAt(8, "C"), ChordAt(12, "G")),
                    "In many ways",
                ),
                SheetLine.ChordsAndLyric(
                    listOf(ChordAt(0, "D"), ChordAt(4, "Em")),
                    "Yeah, it hurts to say",
                ),
            ),
        )
        val transposed = transposeSheet(sheet, 2)
        val chords = transposed.lines
            .filterIsInstance<SheetLine.ChordsAndLyric>()
            .flatMap { it.chords.map { chordAt -> chordAt.chord } }
        assertEquals(listOf("A", "Bm", "D", "A", "E", "F#m"), chords)
    }

    @Test
    fun `transposing by a full octave leaves the sheet alone`() {
        val sheet = ChordSheet(
            title = "X",
            artist = "Y",
            sourceUrl = "",
            lines = listOf(
                SheetLine.ChordsAndLyric(listOf(ChordAt(0, "G")), "la"),
            ),
        )
        assertTrue(transposeSheet(sheet, 12) === sheet)
        assertTrue(transposeSheet(sheet, 0) === sheet)
    }
}
