package com.music.bitchord.data.tuner

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PitchDetectorTest {

    private val sampleRate = 16_000

    /** A clean sine at [frequencyHz], full scale, [seconds] long. */
    private fun sine(frequencyHz: Double, seconds: Double = 0.25, amplitude: Float = 0.8f): FloatArray {
        val n = (sampleRate * seconds).toInt()
        return FloatArray(n) { i ->
            (sin(2.0 * PI * frequencyHz * i / sampleRate) * amplitude).toFloat()
        }
    }

    @Test
    fun `a 440 Hz sine reads as A4`() {
        val reading = PitchDetector.detectPitch(sine(440.0), sampleRate)
        assertNotNull(reading)
        assertEquals("A4", reading.note.label)
        assertEquals(440.0, reading.frequencyHz, 2.0)
        assertTrue(reading.cents in -5.0..5.0)
    }

    @Test
    fun `the open guitar strings are detected`() {
        val strings = mapOf(
            82.41 to "E2",
            110.0 to "A2",
            146.83 to "D3",
            196.0 to "G3",
            246.94 to "B3",
            329.63 to "E4",
        )
        for ((frequency, label) in strings) {
            val reading = PitchDetector.detectPitch(sine(frequency), sampleRate)
            assertNotNull(reading, "expected a reading for $frequency Hz")
            assertEquals(label, reading.note.label, "wrong note for $frequency Hz")
            assertEquals(frequency, reading.frequencyHz, frequency * 0.01)
        }
    }

    @Test
    fun `a sharp note reports positive cents`() {
        val reading = PitchDetector.detectPitch(sine(445.0), sampleRate)
        assertNotNull(reading)
        assertEquals("A4", reading.note.label)
        assertTrue(reading.cents > 10.0, "expected sharp, got ${reading.cents} cents")
    }

    @Test
    fun `a flat note reports negative cents`() {
        val reading = PitchDetector.detectPitch(sine(435.0), sampleRate)
        assertNotNull(reading)
        assertEquals("A4", reading.note.label)
        assertTrue(reading.cents < -10.0, "expected flat, got ${reading.cents} cents")
    }

    @Test
    fun `a note with harmonics still reads its fundamental`() {
        // A plucked string is never a pure sine: fundamental plus a quieter
        // octave and fifth on top.
        val n = sampleRate / 4
        val samples = FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            (
                0.7 * sin(2.0 * PI * 220.0 * t) +
                    0.2 * sin(2.0 * PI * 440.0 * t) +
                    0.1 * sin(2.0 * PI * 330.0 * t)
                ).toFloat()
        }
        val reading = PitchDetector.detectPitch(samples, sampleRate)
        assertNotNull(reading)
        assertEquals("A3", reading.note.label)
        assertEquals(220.0, reading.frequencyHz, 3.0)
    }

    @Test
    fun `silence reads as no pitch`() {
        assertNull(PitchDetector.detectPitch(FloatArray(4096), sampleRate))
    }

    @Test
    fun `a whisper-quiet frame reads as no pitch`() {
        assertNull(PitchDetector.detectPitch(sine(440.0, amplitude = 0.005f), sampleRate))
    }

    @Test
    fun `white noise reads as no pitch`() {
        // Seeded noise: no period anywhere, so no lag clears the clarity bar.
        val random = Random(42)
        val noise = FloatArray(4096) { (random.nextFloat() * 2f - 1f) * 0.5f }
        assertNull(PitchDetector.detectPitch(noise, sampleRate))
    }

    @Test
    fun `a frame too short to hold a period reads as no pitch`() {
        assertNull(PitchDetector.detectPitch(sine(440.0, seconds = 0.01), sampleRate))
    }
}
