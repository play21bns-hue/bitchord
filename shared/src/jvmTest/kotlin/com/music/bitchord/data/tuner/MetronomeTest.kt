package com.music.bitchord.data.tuner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MetronomeTest {

    @Test
    fun `the beat interval follows the tempo`() {
        assertEquals(1500.0, Metronome.beatIntervalMs(40), 0.001)
        assertEquals(1000.0, Metronome.beatIntervalMs(60), 0.001)
        assertEquals(500.0, Metronome.beatIntervalMs(120), 0.001)
        assertEquals(288.4615, Metronome.beatIntervalMs(208), 0.001)
    }

    @Test
    fun `tempos outside the range clamp instead of breaking`() {
        assertEquals(40, Metronome.clampBpm(1))
        assertEquals(40, Metronome.clampBpm(39))
        assertEquals(208, Metronome.clampBpm(300))
        assertEquals(120, Metronome.clampBpm(120))
        assertEquals(1500.0, Metronome.beatIntervalMs(0), 0.001)
    }

    @Test
    fun `the first beat of every bar is accented and only that one`() {
        for (beatsPerBar in listOf(2, 3, 4)) {
            for (bar in 0 until 4) {
                for (beat in 0 until beatsPerBar) {
                    val index = bar * beatsPerBar + beat
                    assertEquals(
                        beat == 0,
                        Metronome.isAccentBeat(index, beatsPerBar),
                        "beat $index in $beatsPerBar/4",
                    )
                }
            }
        }
    }

    @Test
    fun `beats per bar clamps to 2, 3 or 4`() {
        assertEquals(2, Metronome.clampBeatsPerBar(1))
        assertEquals(4, Metronome.clampBeatsPerBar(9))
        assertEquals(3, Metronome.clampBeatsPerBar(3))
    }

    @Test
    fun `anchored beats never drift`() {
        // Ten beats at 120 BPM from an arbitrary start: the tenth lands
        // exactly 5 seconds on, not 5 seconds plus ten sleeps' overshoot.
        val start = 1_000_000_000L
        val bpm = 120
        for (beat in 0..10) {
            assertEquals(
                start + beat * 500_000_000L,
                Metronome.beatTimeNanos(start, beat, bpm),
            )
        }
        // And at 100 BPM the grid is 600 ms, not a rounded 500.
        assertEquals(start + 3 * 600_000_000L, Metronome.beatTimeNanos(start, 3, 100))
    }

    @Test
    fun `the click is a short decaying burst, louder at the start`() {
        val click = Metronome.clickPcm(accent = false)
        // 50 ms at 44.1 kHz.
        assertEquals(2205, click.size)
        val peak = click.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue(peak > Short.MAX_VALUE / 2, "click too quiet: peak $peak")
        // Decayed to near-silence by the end of the burst.
        assertTrue(kotlin.math.abs(click.last().toInt()) < Short.MAX_VALUE / 100)
        // The first samples carry the attack.
        assertTrue(kotlin.math.abs(click[1].toInt()) > kotlin.math.abs(click.last().toInt()))
    }

    @Test
    fun `the accent click is higher than the plain click`() {
        val accent = Metronome.clickPcm(accent = true)
        val plain = Metronome.clickPcm(accent = false)
        // Both are sine bursts of the same length; the accent's zero crossings
        // come faster. Count sign changes in the first 10 ms.
        fun crossings(pcm: ShortArray): Int {
            var count = 0
            val end = (Metronome.CLICK_SAMPLE_RATE_HZ * 0.01).toInt()
            for (i in 1 until end) {
                if ((pcm[i - 1] < 0) != (pcm[i] < 0)) count++
            }
            return count
        }
        assertTrue(crossings(accent) > crossings(plain))
        assertFalse(accent.contentEquals(plain))
    }
}
