package com.music.bitchord.ui.player

import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.parseChordContent
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The chord palette has to show every chord the song uses. Someday by
 * The Strokes uses five (A, Bm, D, E, F#m); the palette used to be one
 * scrolling row, and E and F#m sat past the screen edge, unseen.
 */
class ChordChipsRowTest {

    /** A verse and a chorus of the real Someday sheet (tab 1066031). */
    private val someday = "[Verse]\r\n\r\n" +
        "[tab][ch]A[/ch]\r\n" +
        "In many ways[/tab]\r\n" +
        "[tab]        [ch]Bm[/ch]\r\n" +
        "They'll miss the good old days[/tab]\r\n" +
        "[tab][ch]D[/ch]        [ch]A[/ch]\r\n" +
        "Someday, someday[/tab]\r\n" +
        "\r\n[Chorus]\r\n\r\n" +
        "[tab]    [ch]A[/ch]              [ch]E[/ch]           [ch]F#m[/ch]\r\n" +
        "Oh, Maya says I'm lacking in depth[/tab]\r\n" +
        "[tab][ch]D[/ch]            [ch]A[/ch]\r\n" +
        "I will do my best[/tab]"

    private fun sheet() = ChordSheet(
        title = "Someday",
        artist = "The Strokes",
        sourceUrl = "",
        lines = parseChordContent(someday),
    )

    @Test
    fun `all five chords of Someday show, in order of first appearance`() {
        assertEquals(
            listOf("A", "Bm", "D", "E", "F#m"),
            distinctChordNames(sheet(), 0),
        )
    }

    @Test
    fun `the palette transposes with the sheet`() {
        assertEquals(
            listOf("B", "C#m", "E", "F#", "G#m"),
            distinctChordNames(sheet(), 2),
        )
    }

    @Test
    fun `a sheet with no chords has an empty palette`() {
        val empty = ChordSheet(
            title = "x",
            artist = "y",
            sourceUrl = "",
            lines = parseChordContent("just words, no chords"),
        )
        assertEquals(emptyList<String>(), distinctChordNames(empty, 0))
    }
}
