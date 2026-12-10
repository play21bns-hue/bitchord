package com.music.bitchord.data.tuner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * One pitch reading from a frame of microphone audio: the note, how far off
 * it the pitch sits, and how loud the frame was.
 */
data class PitchReading(
    val frequencyHz: Double,
    val note: NoteInfo,
    /** Signed cents off the note; negative is flat, positive is sharp. */
    val cents: Double,
    /** RMS level of the frame, 0..1. */
    val level: Float,
) {
    val inTune: Boolean get() = isInTune(cents)
}

/**
 * Pitch detection by normalized autocorrelation, written here rather than
 * taken from a library: the app has no pitch dependency, and the algorithm
 * is small enough to own — a frame of samples, the lag whose echo lines up
 * best, parabolic interpolation for sub-sample precision.
 *
 * Pure and platform-free on purpose: the microphone lives in the app module,
 * this file only ever sees a [FloatArray], so it runs unchanged in JVM tests
 * with synthetic sine waves.
 */
object PitchDetector {

    /** Lowest pitch the detector answers for: E1 is below a guitar, 55 Hz is not. */
    const val MIN_FREQUENCY_HZ = 55.0

    /** Highest pitch the detector answers for: above E6 a guitar has nothing to say. */
    const val MAX_FREQUENCY_HZ = 1200.0

    /**
     * Frames quieter than this are silence, not a note — a tuner that reads
     * room noise invents notes. 0.01 is roughly -40 dBFS.
     */
    const val MIN_RMS = 0.01f

    /**
     * How strongly a lag has to echo the frame to count as a pitch. Below
     * this the frame is noise or several notes at once, and the honest answer
     * is "no pitch".
     */
    const val MIN_CLARITY = 0.5

    /**
     * The pitch of [samples] at [sampleRateHz], or null when the frame is
     * silent, noisy, or outside [MIN_FREQUENCY_HZ]..[MAX_FREQUENCY_HZ].
     *
     * The frame should hold at least two periods of the lowest pitch — 2048
     * samples at 16 kHz is ~128 ms, about seven periods of 55 Hz.
     */
    fun detectPitch(samples: FloatArray, sampleRateHz: Int): PitchReading? {
        if (samples.size < 512 || sampleRateHz <= 0) return null
        val rms = rms(samples)
        if (rms < MIN_RMS) return null

        val minLag = (sampleRateHz / MAX_FREQUENCY_HZ).toInt().coerceAtLeast(1)
        val maxLag = (sampleRateHz / MIN_FREQUENCY_HZ).toInt().coerceAtMost(samples.size / 2)
        if (maxLag <= minLag) return null

        val autocorr = autocorrelation(samples, maxLag)
        val energy = autocorr[0]
        if (energy <= 0.0) return null

        // The strongest echo in range — but a period's echo is also strong at
        // twice the lag, so a raw maximum reads an octave low. Take the
        // *first* strong peak instead: walk up from the shortest lag and stop
        // at the first local maximum that clears the clarity bar.
        var lag = -1
        var bestValue = 0.0
        for (candidate in minLag..maxLag) {
            val value = autocorr[candidate] / energy
            if (value > bestValue) bestValue = value
            val prev = autocorr[candidate - 1] / energy
            val next = if (candidate < maxLag) autocorr[candidate + 1] / energy else 0.0
            if (value >= MIN_CLARITY && value >= prev && value >= next) {
                lag = candidate
                break
            }
        }
        // Nothing cleared the bar as a peak: fall back to the strongest echo
        // only if it is strong enough to trust at all.
        if (lag < 0) {
            if (bestValue < MIN_CLARITY) return null
            var bestLag = minLag
            for (candidate in minLag..maxLag) {
                if (autocorr[candidate] > autocorr[bestLag]) bestLag = candidate
            }
            lag = bestLag
        }

        val refinedLag = parabolicPeak(autocorr, lag)
        val frequency = sampleRateHz / refinedLag
        if (frequency !in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ) return null
        val deviation = frequencyToNote(frequency) ?: return null
        return PitchReading(
            frequencyHz = frequency,
            note = deviation.note,
            cents = deviation.cents,
            level = rms,
        )
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0.0
        for (sample in samples) sum += sample * sample
        return sqrt(sum / samples.size).toFloat()
    }

    /**
     * Autocorrelation up to [maxLag], with a Hann window first: without it
     * the frame's edges read as a false period of their own.
     */
    private fun autocorrelation(samples: FloatArray, maxLag: Int): DoubleArray {
        val n = samples.size
        val windowed = DoubleArray(n) { i ->
            val window = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            samples[i].toDouble() * window
        }
        val out = DoubleArray(maxLag + 1)
        for (lag in 0..maxLag) {
            var sum = 0.0
            for (i in 0 until n - lag) sum += windowed[i] * windowed[i + lag]
            out[lag] = sum
        }
        return out
    }

    /**
     * Parabolic interpolation around the peak at [lag]: the true period sits
     * between samples, and without this the frequency lands up to half a
     * sample off — ~10 cents at 16 kHz, enough to make a tuned string read
     * sharp.
     */
    private fun parabolicPeak(autocorr: DoubleArray, lag: Int): Double {
        if (lag <= 0 || lag >= autocorr.size - 1) return lag.toDouble()
        val before = autocorr[lag - 1]
        val at = autocorr[lag]
        val after = autocorr[lag + 1]
        val denominator = before - 2.0 * at + after
        if (denominator == 0.0) return lag.toDouble()
        val shift = 0.5 * (before - after) / denominator
        // A parabola's vertex never strays more than half a sample from its peak.
        return lag + shift.coerceIn(-0.5, 0.5)
    }
}
