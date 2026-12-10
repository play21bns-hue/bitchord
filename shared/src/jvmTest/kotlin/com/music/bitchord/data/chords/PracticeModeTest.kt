package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PracticeModeTest {

    private fun sheetWithSections() = listOf(
        SheetLine.Header("Verso 1"),
        SheetLine.ChordsAndLyric(emptyList(), "primera línea"),
        SheetLine.ChordsAndLyric(emptyList(), "segunda línea"),
        SheetLine.Header("Estribillo"),
        SheetLine.ChordsAndLyric(emptyList(), "coro"),
        SheetLine.Header("Outro"),
    )

    @Test
    fun `headers become sections at the times the song sings them`() {
        val times: List<Long?> = listOf(null, 1_000L, 5_000L, null, 10_000L, null)
        val sections = practiceSections(sheetWithSections(), times, 20_000L)
        assertEquals(
            listOf(
                PracticeSection("Verso 1", 1_000L, 10_000L),
                PracticeSection("Estribillo", 10_000L, 20_000L),
            ),
            sections,
        )
    }

    @Test
    fun `a header with no sung line after it gets no section`() {
        val times: List<Long?> = listOf(null, 1_000L, 5_000L, null, 10_000L, null)
        // The outro header has no timed line after it.
        val sections = practiceSections(sheetWithSections(), times, 20_000L)
        assertTrue(sections.none { it.title == "Outro" })
    }

    @Test
    fun `no headers or no times means no sections to loop`() {
        assertEquals(
            emptyList(),
            practiceSections(
                listOf(SheetLine.ChordsAndLyric(emptyList(), "solo una línea")),
                listOf(1_000L),
                20_000L,
            ),
        )
        assertEquals(
            emptyList(),
            practiceSections(sheetWithSections(), listOf(null, null, null, null, null, null), 20_000L),
        )
        assertEquals(emptyList(), practiceSections(sheetWithSections(), listOf(null, 1_000L), 0L))
    }

    @Test
    fun `the loop jumps back only at the end of the section`() {
        val state = PracticeState(
            section = PracticeSection("Estribillo", 10_000L, 20_000L),
            loop = true,
            rate = PracticeRate.HALF,
        )
        assertNull(loopBackTarget(state, 15_000L))
        assertNull(loopBackTarget(state, 19_999L))
        assertEquals(10_000L, loopBackTarget(state, 20_000L))
        assertEquals(10_000L, loopBackTarget(state, 25_000L))
    }

    @Test
    fun `no section or no loop means no jump`() {
        val section = PracticeSection("Estribillo", 10_000L, 20_000L)
        assertNull(loopBackTarget(PracticeState(section, loop = false), 20_000L))
        assertNull(loopBackTarget(PracticeState(null, loop = true), 20_000L))
        assertNull(loopBackTarget(PracticeState(), 20_000L))
    }

    @Test
    fun `practice rates are half three quarters and full`() {
        assertEquals(listOf(0.5f, 0.75f, 1f), PracticeRate.entries.map { it.factor })
    }
}
