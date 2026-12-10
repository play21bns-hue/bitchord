package com.music.bitchord.data.tuner

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The twelve pitch classes, in semitone order from C.
 *
 * Sharps, not flats: a tuner reads "F#" where a score might write "Gb",
 * and one spelling keeps the needle unambiguous.
 */
private val NOTE_NAMES = listOf(
    "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B",
)

/** A4, the reference every other note is measured from. */
const val REFERENCE_FREQUENCY_HZ = 440.0

/** MIDI note number of A4. */
const val REFERENCE_MIDI = 69

/** A detected pitch, expressed the way a tuner shows it. */
data class NoteInfo(
    /** Pitch class, e.g. "A". */
    val name: String,
    /** Scientific octave, e.g. 4 for A4. */
    val octave: Int,
    /** MIDI note number, e.g. 69 for A4. */
    val midi: Int,
) {
    /** "A4" — the label the needle sits under. */
    val label: String get() = "$name$octave"
}

/**
 * The nearest note to [frequencyHz] and how far off it the pitch sits, in
 * cents — hundredths of a semitone, the unit tuners speak.
 *
 * Returns null for a non-positive or non-finite frequency: there is no note
 * in silence or in a NaN.
 */
fun frequencyToNote(frequencyHz: Double): NoteDeviation? {
    if (frequencyHz <= 0.0 || !frequencyHz.isFinite()) return null
    // Semitones above A4, fractional: 12 * log2(f / 440).
    val semitones = 12.0 * (ln(frequencyHz / REFERENCE_FREQUENCY_HZ) / ln(2.0))
    val midi = (REFERENCE_MIDI + semitones).roundToInt()
    val cents = (semitones - (midi - REFERENCE_MIDI)) * 100.0
    val pitchClass = ((midi % 12) + 12) % 12
    val octave = midi / 12 - 1
    return NoteDeviation(
        note = NoteInfo(NOTE_NAMES[pitchClass], octave, midi),
        cents = cents,
    )
}

/** A note plus the signed distance to it, in cents. Negative is flat, positive sharp. */
data class NoteDeviation(
    val note: NoteInfo,
    /** -50..50 by construction; 0 is exactly in tune. */
    val cents: Double,
)

/** The equal-tempered frequency of a MIDI note. Inverse of [frequencyToNote]. */
fun noteFrequency(midi: Int): Double =
    REFERENCE_FREQUENCY_HZ * 2.0.pow((midi - REFERENCE_MIDI) / 12.0)

/**
 * Whether a reading counts as in tune: within [toleranceCents] of the note.
 * Five cents is the usual tuner window — tighter than a human ear reliably
 * hears, loose enough that a plucked string's wobble doesn't flicker the
 * needle.
 */
fun isInTune(cents: Double, toleranceCents: Double = 5.0): Boolean =
    cents in -toleranceCents..toleranceCents
