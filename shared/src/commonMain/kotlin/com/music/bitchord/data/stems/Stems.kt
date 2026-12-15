package com.music.bitchord.data.stems

/**
 * The stems a separation folder can carry, in the order the practice
 * block lists them: voice first, then the rhythm section, then the
 * instruments a player usually wants to turn down and play over.
 *
 * Demucs names its files in English (vocals.wav, drums.wav, bass.wav,
 * guitar.wav, piano.wav, other.wav) and the 4-stem model folds guitar
 * and piano into "other". The labels here are Spanish because the
 * practice section reads in Spanish whatever the phone's language is.
 */
enum class StemKind(val labelEs: String) {
    VOCALS("Voz"),
    DRUMS("Batería"),
    BASS("Bajo"),
    GUITAR("Guitarra"),
    PIANO("Piano"),
    OTHER("Otros"),
    UNKNOWN("Pista"),
}

/**
 * Which stem a file is, from its name. The name may carry the song in
 * front of it ("Someday - guitar.wav", "guitar (1).wav") or be the
 * bare Demucs word; the stem word is searched as a whole word so a
 * song called "Bassline" does not become the bass. Spanish names are
 * accepted too, for folders renamed by hand. Anything unrecognised is
 * [StemKind.UNKNOWN] and keeps its own file name as its label — the
 * set is whatever files came, never a fixed list.
 */
fun classifyStemFile(fileName: String): StemKind {
    val base = fileName.substringBeforeLast('.', fileName).lowercase()
    val words = base.split(Regex("[^a-záéíóúñ]+")).filter { it.isNotEmpty() }
    fun has(vararg names: String): Boolean = words.any { it in names }
    return when {
        has("vocals", "vocal", "voice", "voz", "voces", "canto") -> StemKind.VOCALS
        has("drums", "drum", "bateria", "batería", "percusion", "percusión") -> StemKind.DRUMS
        has("bass", "bajo") -> StemKind.BASS
        has("guitar", "guitars", "guitarra", "guitarras") -> StemKind.GUITAR
        has("piano", "keys", "teclado", "teclas") -> StemKind.PIANO
        has("other", "otros", "otro", "resto", "instrumental", "minus", "backing") -> StemKind.OTHER
        else -> StemKind.UNKNOWN
    }
}

/** Audio files a stems folder may hold, by extension. */
val STEM_AUDIO_EXTENSIONS = setOf("wav", "mp3", "ogg", "oga", "flac", "m4a", "aac", "opus")

/** Whether [fileName] looks like a stem the player can open. */
fun isStemAudioFile(fileName: String): Boolean =
    fileName.substringAfterLast('.', "").lowercase() in STEM_AUDIO_EXTENSIONS

/**
 * The gain a track contributes to the mix: the slider is 0..1 and the
 * ear hears loudness roughly with the square, so the gain is the
 * square — half slider is a quarter of the signal, which is what
 * "half as loud" feels like. Muted is silence whatever the slider says.
 */
fun stemGain(volume: Float, muted: Boolean): Float {
    if (muted) return 0f
    val v = volume.coerceIn(0f, 1f)
    return v * v
}

/** One mixed sample, kept inside what the output can play. */
fun clampSample(sample: Float): Float = sample.coerceIn(-1f, 1f)

/**
 * Adds [frames] interleaved stereo frames from [source] into [mix] at
 * [gain], starting at frame [mixStart]. The one piece of arithmetic
 * the whole player stands on: every stem decoded to the same format,
 * summed sample by sample, so the tracks cannot drift apart and a
 * volume is exact. Kept pure so the tests can hold it still.
 */
fun mixInto(mix: FloatArray, source: FloatArray, frames: Int, gain: Float, mixStart: Int = 0) {
    if (gain == 0f) return
    val count = frames * 2
    val base = mixStart * 2
    for (i in 0 until count) {
        mix[base + i] += source[i] * gain
    }
}

/** What a WAV header says: where the samples live and how to read them. */
data class WavInfo(
    val dataOffset: Long,
    val dataBytes: Long,
    val sampleRate: Int,
    val channels: Int,
    /** 1 = integer PCM, 3 = float, 65534 = extensible (subformat resolved). */
    val audioFormat: Int,
    val bitsPerSample: Int,
    val blockAlign: Int,
) {
    val frames: Long get() = if (blockAlign > 0) dataBytes / blockAlign else 0L
    val durationMs: Long get() = if (sampleRate > 0) frames * 1_000L / sampleRate else 0L
}

/**
 * Reads a WAV (RIFF) header from the first bytes of the file. Demucs
 * writes plain PCM16, but a folder may hold 24-bit or float exports
 * from somewhere else, and an extensible header hides the real format
 * in a GUID — all of those are read here so the decoder never has to
 * guess. Returns null when the bytes are not a WAV this player can
 * stream (compressed WAV, RF64, truncated header).
 *
 * [header] only needs to cover the chunks before `data`; a few KB is
 * plenty for anything sane. [fileSize] bounds the data chunk, whose
 * declared size is sometimes left at 0xFFFFFFFF by streaming writers.
 */
fun parseWavHeader(header: ByteArray, fileSize: Long): WavInfo? {
    if (header.size < 44) return null
    fun tag(at: Int): String = buildString(4) {
        for (i in 0 until 4) append((header[at + i].toInt() and 0xFF).toChar())
    }
    fun u16(at: Int): Int =
        (header[at].toInt() and 0xFF) or ((header[at + 1].toInt() and 0xFF) shl 8)
    fun u32(at: Int): Long =
        (header[at].toLong() and 0xFF) or
            ((header[at + 1].toLong() and 0xFF) shl 8) or
            ((header[at + 2].toLong() and 0xFF) shl 16) or
            ((header[at + 3].toLong() and 0xFF) shl 24)
    if (tag(0) != "RIFF" || tag(8) != "WAVE") return null

    var format = -1
    var channels = 0
    var sampleRate = 0
    var bits = 0
    var blockAlign = 0
    var pos = 12
    while (pos + 8 <= header.size) {
        val chunkTag = tag(pos)
        val chunkSize = u32(pos + 4)
        val body = pos + 8
        when (chunkTag) {
            "fmt " -> {
                if (body + 16 > header.size) return null
                format = u16(body)
                channels = u16(body + 2)
                sampleRate = u32(body + 4).toInt()
                blockAlign = u16(body + 12)
                bits = u16(body + 14)
                if (format == 65534) {
                    // WAVE_FORMAT_EXTENSIBLE: the real format is the
                    // first word of the SubFormat GUID, 24 bytes in.
                    if (body + 26 > header.size) return null
                    format = u16(body + 24)
                    // Valid bits can be fewer than the container; the
                    // container size is what stepping through samples
                    // needs, so bits stays as declared.
                }
            }
            "data" -> {
                if (format < 0 || channels <= 0 || sampleRate <= 0) return null
                if (format != 1 && format != 3) return null
                if (bits != 16 && bits != 24 && bits != 32) return null
                if (blockAlign <= 0) blockAlign = channels * (bits / 8)
                val available = (fileSize - body).coerceAtLeast(0L)
                val declared = if (chunkSize == 0xFFFF_FFFFL) available else chunkSize
                return WavInfo(
                    dataOffset = body.toLong(),
                    dataBytes = minOf(declared, available),
                    sampleRate = sampleRate,
                    channels = channels,
                    audioFormat = format,
                    bitsPerSample = bits,
                    blockAlign = blockAlign,
                )
            }
        }
        // Chunks are word-aligned: an odd size carries a pad byte.
        val advance = 8L + chunkSize + (chunkSize and 1L)
        if (advance <= 0L || pos + advance > Int.MAX_VALUE) return null
        pos += advance.toInt()
    }
    return null
}
