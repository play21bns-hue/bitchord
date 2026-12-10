package com.music.bitchord.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.music.bitchord.data.tuner.PitchDetector
import com.music.bitchord.data.tuner.PitchReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The microphone side of the tuner: an [AudioRecord] reading 16 kHz mono
 * PCM into [PitchDetector], which does the actual listening in shared code.
 *
 * The detector is the only thing that understands pitch — this class only
 * owns the Android part: opening the recorder, feeding it frames, and
 * closing it again. It never holds the mic while the tuner is closed: [stop]
 * releases the recorder, so playback and the tuner never fight over input.
 *
 * Callers must hold RECORD_AUDIO before [start] — the recorder throws
 * [SecurityException] without it, which [start] reports as [MicError.DENIED]
 * rather than crashing on.
 */
class TunerMicCapture(
    private val scope: CoroutineScope,
) {

    /** The latest pitch reading, or null while the room is quiet. */
    private val _pitch = MutableStateFlow<PitchReading?>(null)
    val pitch = _pitch.asStateFlow()

    /** True while the recorder is open and frames are flowing. */
    private val _listening = MutableStateFlow(false)
    val listening = _listening.asStateFlow()

    /** Why the last start failed, if it did. Null while listening or idle. */
    private val _error = MutableStateFlow<MicError?>(null)
    val error = _error.asStateFlow()

    private var readJob: Job? = null
    private var recorder: AudioRecord? = null

    enum class MicError { DENIED, UNAVAILABLE }

    fun start() {
        if (_listening.value) return
        _error.value = null
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            _error.value = MicError.UNAVAILABLE
            return
        }
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                // Two frames of headroom: the detector eats one while the
                // recorder fills the other, so no frame is ever dropped.
                maxOf(minBuffer, FRAME_SAMPLES * 2 * BYTES_PER_SAMPLE),
            )
        } catch (e: SecurityException) {
            _error.value = MicError.DENIED
            return
        } catch (e: IllegalArgumentException) {
            _error.value = MicError.UNAVAILABLE
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            _error.value = MicError.UNAVAILABLE
            return
        }
        recorder = record
        _listening.value = true
        readJob = scope.launch(Dispatchers.Default) {
            val pcm = ShortArray(FRAME_SAMPLES)
            val floats = FloatArray(FRAME_SAMPLES)
            try {
                record.startRecording()
                while (_listening.value) {
                    val read = record.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    if (read <= 0) continue
                    for (i in 0 until read) floats[i] = pcm[i] / 32768f
                    // Stale tail, zeroed: the detector must never read last
                    // frame's samples as this frame's.
                    for (i in read until FRAME_SAMPLES) floats[i] = 0f
                    _pitch.value = PitchDetector.detectPitch(floats, SAMPLE_RATE_HZ)
                }
            } catch (e: SecurityException) {
                _error.value = MicError.DENIED
            } finally {
                runCatching { record.stop() }
                record.release()
                recorder = null
                _listening.value = false
                _pitch.value = null
            }
        }
    }

    fun stop() {
        if (!_listening.value) return
        _listening.value = false
        readJob?.cancel()
        readJob = null
    }

    companion object {
        /** The rate the detector is tuned for: 16 kHz covers a guitar with room to spare. */
        const val SAMPLE_RATE_HZ = 16_000

        /** One detector frame: 2048 samples, ~128 ms, seven periods of the lowest note. */
        const val FRAME_SAMPLES = 2048

        private const val BYTES_PER_SAMPLE = 2
    }
}
