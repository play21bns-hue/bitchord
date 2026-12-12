package com.music.bitchord.data.chords

import com.music.bitchord.data.lyrics.LyricLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChordFollowTest {

    private fun sheet(vararg lyrics: String) = lyrics.map { lyric ->
        if (lyric.isEmpty()) SheetLine.Blank
        else SheetLine.ChordsAndLyric(emptyList(), lyric)
    }

    private fun synced(vararg lines: Pair<Long, String>) = lines.map { (ms, text) ->
        LyricLine(timeMs = ms, text = text)
    }

    @Test
    fun `sheet lines pair with the synced lines saying the same words`() {
        val times = matchSheetTimes(
            sheet("Las tazas sobre el mantel", "un poco de miel"),
            synced(0L to "Las tazas sobre el mantel", 4_000L to "un poco de miel"),
        )
        assertEquals(listOf(0L, 4_000L), times)
    }

    @Test
    fun `accents case and punctuation do not break a match`() {
        val times = matchSheetTimes(
            sheet("Té para tres!"),
            synced(12_000L to "te para tres"),
        )
        assertEquals(listOf(12_000L), times)
    }

    @Test
    fun `headers blanks and chord-only lines get no time`() {
        val lines = listOf(
            SheetLine.Header("Interlude"),
            SheetLine.Blank,
            SheetLine.ChordsAndLyric(emptyList(), ""),
            SheetLine.ChordsAndLyric(emptyList(), "Ciudad de la furia"),
        )
        val times = matchSheetTimes(lines, synced(30_000L to "Ciudad de la furia"))
        assertEquals(listOf(null, null, null, 30_000L), times)
    }

    @Test
    fun `a repeated chorus pairs in order first with first`() {
        val times = matchSheetTimes(
            sheet("Persiana americana", "Persiana americana"),
            synced(
                5_000L to "Persiana americana",
                60_000L to "Persiana americana",
            ),
        )
        assertEquals(listOf(5_000L, 60_000L), times)
    }

    @Test
    fun `a line the synced lyrics do not have stays unmatched`() {
        val times = matchSheetTimes(
            sheet("Las tazas sobre el mantel", "verso que no existe"),
            synced(0L to "Las tazas sobre el mantel"),
        )
        assertEquals(listOf(0L, null), times)
    }

    @Test
    fun `the active line is the last timed line at or before now`() {
        val times = listOf<Long?>(null, 0L, null, 4_000L, 9_000L, null)
        assertNull(activeSheetIndex(times, -1L))
        assertEquals(1, activeSheetIndex(times, 0L))
        assertEquals(1, activeSheetIndex(times, 3_999L))
        assertEquals(3, activeSheetIndex(times, 4_000L))
        assertEquals(4, activeSheetIndex(times, 60_000L))
    }

    private fun chordSheet(vararg lines: SheetLine) = ChordSheet(
        title = "Test",
        artist = "Test",
        sourceUrl = "",
        lines = lines.toList(),
    )

    private fun chordLine(vararg chords: Pair<Int, String>, lyric: String) =
        SheetLine.ChordsAndLyric(
            chords.map { (offset, chord) -> ChordAt(offset, chord) },
            lyric,
        )

    @Test
    fun `chords of a timed line spread across its window by offset`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
            chordLine(0 to "Am", lyric = "Persiana americana"),
        )
        val times = chordFollowTimes(sheet, listOf(0L, 8_000L), 16_000L)
        // "Ciudad de la furia" is 18 long; G at column 9 is halfway.
        assertEquals(listOf(0L, 4_000L, 8_000L), times)
    }

    @Test
    fun `a chord-only line spreads its chords evenly`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 4 to "G", 8 to "Am", lyric = ""),
            chordLine(0 to "F", lyric = "Persiana americana"),
        )
        val times = chordFollowTimes(sheet, listOf(0L, 8_000L), 16_000L)
        assertEquals(listOf(0L, 2_666L, 5_333L, 8_000L), times)
    }

    @Test
    fun `chords on an untimed line keep the previous timed line time`() {
        val sheet = chordSheet(
            chordLine(0 to "C", lyric = "Ciudad de la furia"),
            chordLine(0 to "G", lyric = "verso sin tiempo"),
            chordLine(0 to "Am", lyric = "Persiana americana"),
        )
        val times = chordFollowTimes(sheet, listOf(0L, null, 8_000L), 16_000L)
        assertEquals(listOf(0L, 0L, 8_000L), times)
    }

    @Test
    fun `the last line spreads to the end of the song`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
        )
        val times = chordFollowTimes(sheet, listOf(60_000L), 68_000L)
        assertEquals(listOf(60_000L, 64_000L), times)
    }

    @Test
    fun `without a duration the chords of a line all sit at its start`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
        )
        val times = chordFollowTimes(sheet, listOf(60_000L), 0L)
        assertEquals(listOf(60_000L, 60_000L), times)
    }

    @Test
    fun `the active chord is the last one at or before now`() {
        val times = listOf<Long?>(0L, 4_000L, 8_000L)
        assertNull(activeChordIndex(times, -1L))
        assertEquals(0, activeChordIndex(times, 0L))
        assertEquals(0, activeChordIndex(times, 3_999L))
        assertEquals(1, activeChordIndex(times, 4_000L))
        assertEquals(1, activeChordIndex(times, 7_999L))
        assertEquals(2, activeChordIndex(times, 8_000L))
        assertEquals(2, activeChordIndex(times, 60_000L))
    }
}
