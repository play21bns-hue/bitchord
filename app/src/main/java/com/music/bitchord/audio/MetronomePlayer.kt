package com.music.bitchord.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.music.bitchord.data.tuner.Metronome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The metronome's sound: a dedicated scheduler thread that writes
 * pre-synthesized clicks to an [AudioTrack] exactly on the beat grid.
 *
 * The timing lives in [Metronome.beatTimeNanos]: every beat is anchored to
 * the start instant, never to the previous beat, so a sleep that overshoots
 * by a millisecond makes one beat late instead of shifting every beat after
 * it. The thread sleeps coarsely until 2 ms before the beat, then spins on
 * [System.nanoTime] for the last stretch — the only way to land a click
 * within a millisecond on Android without a real-time thread.
 *
 * The clicks themselves are PCM synthesized once per accent state in shared
 * code ([Metronome.clickPcm]): no ToneGenerator, no per-beat allocation,
 * nothing to stutter on.
 */
class MetronomePlayer {

    /** True while clicks are sounding. */
    private val _running = MutableStateFlow(false)
    val running = _running.asStateFlow()

    /**
     * Which beat of the bar just sounded, 0-based — the UI lights its dots
     * from this. -1 between runs.
     */
    private val _currentBeat = MutableStateFlow(-1)
    val currentBeat = _currentBeat.asStateFlow()

    private val bpm = AtomicInteger(Metronome.DEFAULT_BPM)
    private val beatsPerBar = AtomicInteger(Metronome.DEFAULT_BEATS_PER_BAR)

    @Volatile
    private var thread: Thread? = null
    private val stopFlag = AtomicBoolean(false)

    /**
     * Starts clicking at [startBpm] in bars of [startBeatsPerBar]. A second
     * start while running just retunes: the grid is re-anchored to now, so
     * the next beat is one fresh interval away rather than a leftover.
     */
    fun start(startBpm: Int = bpm.get(), startBeatsPerBar: Int = beatsPerBar.get()) {
        bpm.set(Metronome.clampBpm(startBpm))
        beatsPerBar.set(Metronome.clampBeatsPerBar(startBeatsPerBar))
        if (_running.value) {
            reanchor()
            return
        }
        stopFlag.set(false)
        _running.value = true
        thread = Thread(::runLoop, "metronome").apply { isDaemon = true; start() }
    }

    fun stop() {
        if (!_running.value) return
        stopFlag.set(true)
        thread?.interrupt()
        thread = null
        _running.value = false
        _currentBeat.value = -1
    }

    /** Retunes a running metronome without stopping it. */
    fun updateTempo(newBpm: Int, newBeatsPerBar: Int) {
        bpm.set(Metronome.clampBpm(newBpm))
        beatsPerBar.set(Metronome.clampBeatsPerBar(newBeatsPerBar))
        if (_running.value) reanchor()
    }

    /**
     * Re-anchors the grid to now: the next beat falls one interval from this
     * instant, and the bar restarts on an accent — a tempo change mid-bar
     * that kept the old count would accent the wrong beat. The beat counter
     * restarts with the anchor: the grid is (anchor, beat 0), never a stale
     * count against a fresh anchor.
     */
    @Volatile
    private var anchorNanos = 0L

    @Volatile
    private var beatIndex = 0

    private fun reanchor() {
        anchorNanos = System.nanoTime()
        beatIndex = 0
    }

    private fun runLoop() {
        val accentClick = Metronome.clickPcm(accent = true)
        val plainClick = Metronome.clickPcm(accent = false)
        // The media stream, at media volume: the click is music the
        // reader plays along with, not a system sonification. On the
        // assistance-sonification stream it never sounded — that stream
        // has a volume of its own, the media keys do not move it, and
        // it can sit at nothing while the song plays at full volume.
        val minBufferBytes = AudioTrack.getMinBufferSize(
            Metronome.CLICK_SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        // A click is 16-bit samples, two bytes each, and the buffer has
        // to clear the device's minimum or the track refuses to build
        // at all — the other half of why no click ever sounded: four
        // sample-counts is under the minimum on this phone.
        val clickBytes = accentClick.size * 2
        val bufferBytes = maxOf(minBufferBytes, clickBytes * 2)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(Metronome.CLICK_SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferBytes)
                .build()
        } catch (e: IllegalArgumentException) {
            _running.value = false
            return
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            _running.value = false
            return
        }
        reanchor()
        try {
            track.setVolume(1.0f)
            track.play()
            while (!stopFlag.get()) {
                val now = System.nanoTime()
                val due = Metronome.beatTimeNanos(anchorNanos, beatIndex, bpm.get())
                val waitNanos = due - now
                if (waitNanos > SPIN_THRESHOLD_NANOS) {
                    // Coarse sleep first: parking the thread is cheap, and
                    // waking a millisecond early costs nothing — the spin
                    // below lands the click.
                    val sleepMs = (waitNanos - SPIN_THRESHOLD_NANOS) / 1_000_000
                    if (sleepMs > 0) Thread.sleep(sleepMs)
                    continue
                }
                if (waitNanos > 0) {
                    // Final stretch: spin, don't sleep — Thread.sleep's
                    // granularity is milliseconds, the beat wants better.
                    // (No Thread.onSpinWait(): it needs API 33 and the app
                    // runs from 26; the nanoTime() call in the condition
                    // keeps the loop from optimizing away.)
                    while (System.nanoTime() < due && !stopFlag.get()) {
                        // Intentionally empty.
                    }
                }
                if (stopFlag.get()) break
                // A beat missed by more than half an interval is a beat
                // already gone: skip it rather than firing a late click into
                // the next beat's place.
                if (System.nanoTime() - due > Metronome.beatIntervalNanos(bpm.get()) / 2) {
                    beatIndex++
                    continue
                }
                val accent = Metronome.isAccentBeat(beatIndex, beatsPerBar.get())
                val click = if (accent) accentClick else plainClick
                val written = track.write(click, 0, click.size, AudioTrack.WRITE_BLOCKING)
                // A refused write means the track is gone; spinning on
                // would light the dots with no click behind them.
                if (written < 0) break
                _currentBeat.value = beatIndex % beatsPerBar.get()
                beatIndex++
            }
        } catch (e: InterruptedException) {
            // stop() — the loop ends below.
        } finally {
            runCatching { track.stop() }
            track.release()
            _running.value = false
            _currentBeat.value = -1
        }
    }

    companion object {
        /** Inside this window before a beat, sleep gives way to spinning. */
        private const val SPIN_THRESHOLD_NANOS = 2_000_000L
    }
}
