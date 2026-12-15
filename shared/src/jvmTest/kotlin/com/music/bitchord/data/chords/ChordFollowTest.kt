package com.music.bitchord.data.chords

import com.music.bitchord.data.lyrics.LyricLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun `a joined line matches by containment between its anchors`() {
        // The sheet writes half of what the synced lyrics sing as one line.
        val times = matchSheetTimes(
            sheet("verso uno", "un poco de miel", "verso tres"),
            synced(
                0L to "verso uno",
                4_000L to "un poco de miel, un poco de miel",
                8_000L to "verso tres",
            ),
        )
        assertEquals(listOf(0L, 4_000L, 8_000L), times)
    }

    @Test
    fun `a loose match cannot jump ahead and steal the rest of the song`() {
        // "estribillo" only appears inside a line a minute later. Matching
        // it there used to move the search past "verso dos", which then
        // never matched at all — one loose line, the whole follow shifted.
        val times = matchSheetTimes(
            sheet("verso uno", "estribillo", "verso dos"),
            synced(
                0L to "verso uno",
                4_000L to "verso dos",
                60_000L to "estribillo, estribillo, estribillo",
            ),
        )
        assertEquals(listOf(0L, null, 4_000L), times)
    }

    @Test
    fun `a short fragment does not match by containment`() {
        val times = matchSheetTimes(
            sheet("verso uno", "oh oh", "verso tres"),
            synced(
                0L to "verso uno",
                4_000L to "oh oh oh oh oh",
                8_000L to "verso tres",
            ),
        )
        assertEquals(listOf(0L, null, 8_000L), times)
    }

    @Test
    fun `a repeat marker alone matches nothing`() {
        val times = matchSheetTimes(
            sheet("(x2)", "verso uno"),
            synced(0L to "(oh oh)", 4_000L to "verso uno"),
        )
        assertEquals(listOf(null, 4_000L), times)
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
    fun `chords spread over the sung window, not the whole gap`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
            chordLine(0 to "Am", lyric = "Persiana americana"),
        )
        val times = followTimeline(sheet, listOf(0L, 8_000L), 16_000L).chordTimes
        // The line is sung well before the next one starts eight seconds
        // on; G at the halfway column lands inside the singing, not at
        // the middle of the gap.
        assertEquals(listOf(0L, 2_600L, 8_000L), times)
    }

    @Test
    fun `a chord-only line spreads its chords evenly`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 4 to "G", 8 to "Am", lyric = ""),
            chordLine(0 to "F", lyric = "Persiana americana"),
        )
        val times = followTimeline(sheet, listOf(0L, 8_000L), 16_000L).chordTimes
        assertEquals(listOf(0L, 2_666L, 5_333L, 8_000L), times)
    }

    @Test
    fun `an untimed line between anchors takes the tail of the window`() {
        val sheet = chordSheet(
            chordLine(0 to "C", lyric = "Ciudad de la furia"),
            chordLine(0 to "G", lyric = "verso sin tiempo"),
            chordLine(0 to "Am", lyric = "Persiana americana"),
        )
        val timeline = followTimeline(sheet, listOf(0L, null, 8_000L), 16_000L)
        // The untimed line starts where the singing of the line before it
        // ends, not at that line's first millisecond.
        assertEquals(listOf(0L, 2_160L, 8_000L), timeline.chordTimes)
        assertEquals(listOf(0L, 2_160L, 8_000L), timeline.lineStarts)
    }

    @Test
    fun `an interlude does not steal the highlight from the verse`() {
        val sheet = chordSheet(
            chordLine(0 to "A", 6 to "Bm", lyric = "In many ways"),
            chordLine(0 to "D", 4 to "E", lyric = ""),
            chordLine(0 to "A", lyric = "Someday someday"),
        )
        val timeline = followTimeline(sheet, listOf(0L, null, 8_000L), 12_000L)
        assertEquals(listOf(0L, 720L, 1_440L, 4_720L, 8_000L), timeline.chordTimes)
        // While the verse is still being sung the marked chord is Bm —
        // the interlude's chords used to sit at the verse's start time,
        // later in the list, and the walk landed on the last of them.
        assertEquals(1, activeChordIndex(timeline.chordTimes, 1_000L))
        assertEquals(2, activeChordIndex(timeline.chordTimes, 2_000L))
        assertEquals(3, activeChordIndex(timeline.chordTimes, 5_000L))
        // The interlude line itself is the highlighted line while it plays.
        assertEquals(1, activeSheetIndex(timeline.lineStarts, 2_000L))
    }

    @Test
    fun `intro chords light up before the first lyric`() {
        val sheet = chordSheet(
            chordLine(0 to "E", 4 to "A", lyric = ""),
            chordLine(0 to "E", lyric = "Meses navegando"),
        )
        val timeline = followTimeline(sheet, listOf(null, 10_000L), 14_000L)
        assertEquals(listOf(0L, 5_000L, 10_000L), timeline.chordTimes)
        assertEquals(listOf(0L, 10_000L), timeline.lineStarts)
        assertEquals(1, activeChordIndex(timeline.chordTimes, 6_000L))
    }

    @Test
    fun `the last line spreads over its sung window, not to the end`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
        )
        val times = followTimeline(sheet, listOf(60_000L), 68_000L).chordTimes
        assertEquals(listOf(60_000L, 62_600L), times)
    }

    @Test
    fun `without a duration the chords still spread by the lyric`() {
        val sheet = chordSheet(
            chordLine(0 to "C", 9 to "G", lyric = "Ciudad de la furia"),
        )
        val times = followTimeline(sheet, listOf(60_000L), 0L).chordTimes
        assertEquals(listOf(60_000L, 61_080L), times)
    }

    @Test
    fun `an outro past an unknown duration keeps no time`() {
        val sheet = chordSheet(
            chordLine(0 to "C", lyric = "Ciudad de la furia"),
            chordLine(0 to "G", lyric = ""),
        )
        val timeline = followTimeline(sheet, listOf(0L, null), 0L)
        assertEquals(listOf(0L, null), timeline.chordTimes)
        assertEquals(listOf(0L, null), timeline.lineStarts)
        assertEquals(0, activeChordIndex(timeline.chordTimes, 60_000L))
    }

    @Test
    fun `with no matched line nothing is timed`() {
        val sheet = chordSheet(
            chordLine(0 to "C", lyric = "Ciudad de la furia"),
            chordLine(0 to "G", lyric = ""),
        )
        val timeline = followTimeline(sheet, listOf(null, null), 60_000L)
        assertEquals(listOf(null, null), timeline.chordTimes)
        assertEquals(listOf(null, null), timeline.lineStarts)
    }

    @Test
    fun `chord times never run backwards`() {
        val sheet = chordSheet(
            chordLine(0 to "E", 4 to "A", lyric = ""),
            chordLine(0 to "E", 8 to "Em7", lyric = "Meses navegando, tierra"),
            chordLine(0 to "A", 4 to "E", lyric = ""),
            SheetLine.Header("Coro"),
            chordLine(0 to "C", 6 to "G", lyric = "una linea sin par"),
            chordLine(0 to "D", lyric = "otra linea cantada"),
            chordLine(0 to "E", lyric = ""),
        )
        val timeline = followTimeline(
            sheet,
            listOf(null, 10_000L, null, null, null, 30_000L, null),
            40_000L,
        )
        val timed = timeline.chordTimes.filterNotNull()
        assertTrue(timed.zipWithNext().all { (a, b) -> b >= a }, "chord times: $timed")
        val starts = timeline.lineStarts.filterNotNull()
        assertTrue(starts.zipWithNext().all { (a, b) -> b >= a }, "line starts: $starts")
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
