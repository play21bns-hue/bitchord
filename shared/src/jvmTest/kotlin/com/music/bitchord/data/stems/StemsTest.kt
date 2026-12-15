package com.music.bitchord.data.stems

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StemsTest {

    @Test
    fun demucsNamesClassify() {
        assertEquals(StemKind.VOCALS, classifyStemFile("vocals.wav"))
        assertEquals(StemKind.DRUMS, classifyStemFile("drums.wav"))
        assertEquals(StemKind.BASS, classifyStemFile("bass.wav"))
        assertEquals(StemKind.GUITAR, classifyStemFile("guitar.wav"))
        assertEquals(StemKind.PIANO, classifyStemFile("piano.wav"))
        assertEquals(StemKind.OTHER, classifyStemFile("other.wav"))
    }

    @Test
    fun namesWithTheSongInFrontClassify() {
        assertEquals(StemKind.GUITAR, classifyStemFile("Someday - guitar.wav"))
        assertEquals(StemKind.VOCALS, classifyStemFile("vocals (1).wav"))
        assertEquals(StemKind.DRUMS, classifyStemFile("BATERIA.mp3"))
        assertEquals(StemKind.BASS, classifyStemFile("bajo.flac"))
    }

    @Test
    fun aSongTitleIsNotAStem() {
        // Whole words only: "Bassline" is a song, not the bass.
        assertEquals(StemKind.UNKNOWN, classifyStemFile("Bassline.wav"))
        assertEquals(StemKind.UNKNOWN, classifyStemFile("mezcla final.wav"))
    }

    @Test
    fun audioExtensions() {
        assertTrue(isStemAudioFile("guitar.WAV"))
        assertTrue(isStemAudioFile("guitar.mp3"))
        assertTrue(!isStemAudioFile("guitar.txt"))
        assertTrue(!isStemAudioFile("guitar"))
    }

    @Test
    fun gainIsTheSquareAndMuteIsSilence() {
        assertEquals(1f, stemGain(1f, muted = false))
        assertEquals(0.25f, stemGain(0.5f, muted = false))
        assertEquals(0f, stemGain(1f, muted = true))
        assertEquals(0f, stemGain(0f, muted = false))
    }

    @Test
    fun mixingSumsAtGainAndClamps() {
        val mix = FloatArray(4)
        mixInto(mix, floatArrayOf(0.5f, -0.5f, 0.25f, 0.25f), frames = 2, gain = 0.5f)
        mixInto(mix, floatArrayOf(0.5f, 0.5f, 0f, 0f), frames = 2, gain = 1f)
        assertEquals(0.75f, mix[0])
        assertEquals(0.25f, mix[1])
        assertEquals(0.125f, mix[2])
        assertEquals(1f, clampSample(1.4f))
        assertEquals(-1f, clampSample(-1.4f))
    }

    /** A minimal PCM16 stereo WAV header, the shape Demucs writes. */
    private fun wavHeader(
        format: Int = 1,
        channels: Int = 2,
        sampleRate: Int = 44_100,
        bits: Int = 16,
        dataBytes: Int = 176_400,
        extraChunk: Boolean = false,
    ): ByteArray {
        val blockAlign = channels * (bits / 8)
        val byteRate = sampleRate * blockAlign
        val extra = if (extraChunk) 8 + 5 + 1 else 0 // odd-sized LIST + pad
        val out = ByteArray(44 + extra)
        fun putTag(at: Int, tag: String) {
            tag.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
        }
        fun put16(at: Int, v: Int) {
            out[at] = (v and 0xFF).toByte()
            out[at + 1] = ((v shr 8) and 0xFF).toByte()
        }
        fun put32(at: Int, v: Long) {
            for (i in 0 until 4) out[at + i] = ((v shr (8 * i)) and 0xFF).toByte()
        }
        putTag(0, "RIFF")
        put32(4, (out.size - 8 + dataBytes).toLong())
        putTag(8, "WAVE")
        putTag(12, "fmt ")
        put32(16, 16)
        put16(20, format)
        put16(22, channels)
        put32(24, sampleRate.toLong())
        put32(28, byteRate.toLong())
        put16(32, blockAlign)
        put16(34, bits)
        var pos = 36
        if (extraChunk) {
            putTag(pos, "LIST")
            put32(pos + 4, 5)
            pos += extra
        }
        putTag(pos, "data")
        put32(pos + 4, dataBytes.toLong())
        return out
    }

    @Test
    fun plainPcmWavParses() {
        val header = wavHeader()
        val info = parseWavHeader(header, header.size + 176_400L)!!
        assertEquals(44L, info.dataOffset)
        assertEquals(176_400L, info.dataBytes)
        assertEquals(44_100, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(44_100L, info.frames)
        assertEquals(1_000L, info.durationMs)
    }

    @Test
    fun oddChunksBeforeDataAreSkipped() {
        val header = wavHeader(extraChunk = true)
        val info = parseWavHeader(header, header.size + 176_400L)!!
        assertEquals(58L, info.dataOffset)
    }

    @Test
    fun floatAnd24BitParse() {
        val floatHeader = wavHeader(format = 3, bits = 32)
        assertEquals(3, parseWavHeader(floatHeader, floatHeader.size + 176_400L)!!.audioFormat)
        val wideHeader = wavHeader(bits = 24)
        assertEquals(24, parseWavHeader(wideHeader, wideHeader.size + 176_400L)!!.bitsPerSample)
    }

    @Test
    fun notAWavIsNull() {
        assertNull(parseWavHeader(ByteArray(64), 64))
        val compressed = wavHeader(format = 85) // MP3-in-WAV: not streamable here
        assertNull(parseWavHeader(compressed, compressed.size + 176_400L))
    }

    @Test
    fun declaredDataSizeIsBoundedByTheFile() {
        val header = wavHeader(dataBytes = 1_000_000)
        val info = parseWavHeader(header, header.size + 400L)!!
        assertEquals(400L, info.dataBytes)
    }
}
