package com.music.bitchord.data.tuner

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The metronome's pure half: tempo math, the accent pattern, the click
 * itself as PCM, and the drift-free beat schedule. No clock, no thread, no
 * audio device here — the app module owns those and asks this file only
 * *when* the next beat falls and *what* it should sound like, so every
 * number below is checkable in a JVM test.
 */
object Metronome {

    /** Slowest tempo offered: below this a click stops being a pulse. */
    const val MIN_BPM = 40

    /** Fastest tempo offered: above this the clicks blur into a buzz. */
    const val MAX_BPM = 208

    /** The tempo a metronome opens on: a comfortable walking pace. */
    const val DEFAULT_BPM = 120

    /** Beats in a bar the metronome opens on: common time. */
    const val DEFAULT_BEATS_PER_BAR = 4

    /** Sample rate the click PCM is synthesized at. */
    const val CLICK_SAMPLE_RATE_HZ = 44100

    /** How long one click lasts: short enough to stay a tick, long enough to hear. */
    const val CLICK_DURATION_MS = 50

    /** Pitch of the accented (first) beat's click. */
    const val ACCENT_CLICK_HZ = 2000.0

    /** Pitch of an unaccented beat's click — a musical fourth below the accent. */
    const val CLICK_HZ = 1500.0

    fun clampBpm(bpm: Int): Int = bpm.coerceIn(MIN_BPM, MAX_BPM)

    fun clampBeatsPerBar(beats: Int): Int = beats.coerceIn(2, 4)

    /** Milliseconds between beats at [bpm] — 500 ms at the default 120. */
    fun beatIntervalMs(bpm: Int): Double = 60_000.0 / clampBpm(bpm)

    /** Nanoseconds between beats, the unit the scheduler sleeps in. */
    fun beatIntervalNanos(bpm: Int): Long = (beatIntervalMs(bpm) * 1_000_000).toLong()

    /**
     * Whether [beatIndex] — counted from 0 since the metronome started — is
     * the accented first beat of its bar. Beat 0, 4, 8… in 4/4; beat 0, 3,
     * 6… in 3/4.
     */
    fun isAccentBeat(beatIndex: Int, beatsPerBar: Int): Boolean =
        beatIndex % clampBeatsPerBar(beatsPerBar) == 0

    /**
     * The exact nanosecond [beatIndex] falls on, measured from [startNanos].
     *
     * Anchored to the start, never to the previous beat: a scheduler that
     * adds "one interval from now" on every beat accumulates the sleep's
     * overshoot forever, and after a minute the clicks have drifted audibly
     * late. Anchored beats cannot drift — a late beat is late once, and the
     * next one is still on the grid.
     */
    fun beatTimeNanos(startNanos: Long, beatIndex: Int, bpm: Int): Long =
        startNanos + beatIndex * beatIntervalNanos(bpm)

    /**
     * One click as 16-bit mono PCM: a sine burst with an exponential decay,
     * so it ticks instead of ringing. The accent click is higher — the ear
     * hears the bar line without counting.
     */
    fun clickPcm(accent: Boolean, sampleRateHz: Int = CLICK_SAMPLE_RATE_HZ): ShortArray {
        val samples = sampleRateHz * CLICK_DURATION_MS / 1000
        val frequency = if (accent) ACCENT_CLICK_HZ else CLICK_HZ
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            val t = i.toDouble() / sampleRateHz
            val envelope = exp(-t * 90.0)
            val value = sin(2.0 * PI * frequency * t) * envelope
            out[i] = (value * Short.MAX_VALUE * 0.8).toInt().toShort()
        }
        return out
    }
}
