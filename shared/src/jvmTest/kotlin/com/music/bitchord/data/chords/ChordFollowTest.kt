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
}
