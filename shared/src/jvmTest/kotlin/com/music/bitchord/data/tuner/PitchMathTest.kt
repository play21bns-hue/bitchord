package com.music.bitchord.data.tuner

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PitchMathTest {

    @Test
    fun `A4 440 Hz is A4 at zero cents`() {
        val deviation = frequencyToNote(440.0)
        assertNotNull(deviation)
        assertEquals("A", deviation.note.name)
        assertEquals(4, deviation.note.octave)
        assertEquals(69, deviation.note.midi)
        assertEquals("A4", deviation.note.label)
        assertEquals(0.0, deviation.cents, 0.001)
    }

    @Test
    fun `the guitar open strings land on their notes`() {
        // Standard tuning, low to high.
        assertEquals("E2", frequencyToNote(82.41)?.note?.label)
        assertEquals("A2", frequencyToNote(110.0)?.note?.label)
        assertEquals("D3", frequencyToNote(146.83)?.note?.label)
        assertEquals("G3", frequencyToNote(196.0)?.note?.label)
        assertEquals("B3", frequencyToNote(246.94)?.note?.label)
        assertEquals("E4", frequencyToNote(329.63)?.note?.label)
    }

    @Test
    fun `a sharp A4 reads as A4 plus cents`() {
        val deviation = frequencyToNote(445.0)
        assertNotNull(deviation)
        assertEquals("A4", deviation.note.label)
        // 1200 * log2(445/440) ≈ 19.6 cents.
        assertEquals(19.6, deviation.cents, 0.5)
        assertFalse(deviation.cents < 0)
    }

    @Test
    fun `a flat A4 reads as A4 minus cents`() {
        val deviation = frequencyToNote(435.0)
        assertNotNull(deviation)
        assertEquals("A4", deviation.note.label)
        assertEquals(-19.8, deviation.cents, 0.5)
    }

    @Test
    fun `the halfway point between two notes rounds to the nearer one`() {
        // Halfway between A4 (440) and A#4 (466.16) in cents is +50: it
        // rounds up to A#4 at -50, still the same pitch either way.
        val deviation = frequencyToNote(452.89)
        assertNotNull(deviation)
        assertTrue(abs(deviation.cents) in 49.0..50.0)
    }

    @Test
    fun `middle C is C4`() {
        val deviation = frequencyToNote(261.63)
        assertNotNull(deviation)
        assertEquals("C4", deviation.note.label)
        assertEquals(60, deviation.note.midi)
    }

    @Test
    fun `silence and nonsense have no note`() {
        assertNull(frequencyToNote(0.0))
        assertNull(frequencyToNote(-440.0))
        assertNull(frequencyToNote(Double.NaN))
        assertNull(frequencyToNote(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `noteFrequency is the inverse of frequencyToNote`() {
        for (midi in 40..88) {
            val frequency = noteFrequency(midi)
            val back = frequencyToNote(frequency)
            assertNotNull(back)
            assertEquals(midi, back.note.midi)
            assertEquals(0.0, back.cents, 0.001)
        }
    }

    @Test
    fun `in-tune window is five cents by default`() {
        assertTrue(isInTune(0.0))
        assertTrue(isInTune(4.9))
        assertTrue(isInTune(-5.0))
        assertFalse(isInTune(5.1))
        assertFalse(isInTune(-20.0))
        assertTrue(isInTune(20.0, toleranceCents = 25.0))
    }
}
