package com.music.bitchord.audio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.tuner.PitchReading
import com.music.bitchord.ui.player.TunerScreenState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * The tuner's wiring: the microphone, the metronome, the permission, and
 * the persisted tempo, combined into the one state the sheet draws.
 *
 * The sheet itself lives in shared UI and knows nothing about Android —
 * this is the Android half that feeds it. [refreshMicPermission] is called
 * when the sheet opens and after every permission answer, so the sheet
 * never has to guess whether the mic is available.
 *
 * The metronome keeps its own tempo in [AppSettings] — the sheet reads it
 * back through the same flow, so a tempo set here survives the sheet
 * closing and the app restarting.
 */
class TunerController(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {

    private val appContext = context.applicationContext
    private val micCapture = TunerMicCapture(scope)
    private val metronome = MetronomePlayer()

    private val micGranted = MutableStateFlow(false)
    private val micDeniedForever = MutableStateFlow(false)

    /** Everything [com.music.bitchord.ui.player.TunerSheet] draws. */
    val state = combine(
        micCapture.pitch,
        micCapture.listening,
        micCapture.error,
        micGranted,
        micDeniedForever,
        AppSettings.metronomeBpm,
        AppSettings.metronomeBeatsPerBar,
        metronome.running,
        metronome.currentBeat,
    ) { values ->
        // The 9-flow typed combine overload does not resolve here, so this
        // takes the vararg form (one Array<Any?>) and reads the flows back
        // in the order they were passed above.
        val pitch = values[0] as PitchReading?
        val listening = values[1] as Boolean
        val error = values[2] as TunerMicCapture.MicError?
        val granted = values[3] as Boolean
        val deniedForever = values[4] as Boolean
        val bpm = values[5] as Int
        val beats = values[6] as Int
        val running = values[7] as Boolean
        val beat = values[8] as Int
        TunerScreenState(
            pitch = pitch,
            listening = listening,
            micUnavailable = error == TunerMicCapture.MicError.UNAVAILABLE,
            micGranted = granted,
            micDeniedForever = deniedForever,
            bpm = bpm,
            beatsPerBar = beats,
            metronomeRunning = running,
            currentBeat = beat,
        )
    }.stateIn(scope, SharingStarted.Eagerly, TunerScreenState())

    /** Re-reads the microphone permission from the system. Returns whether it is granted. */
    fun refreshMicPermission(activity: Activity): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        micGranted.value = granted
        micDeniedForever.value = !granted &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO) &&
            permissionWasAskedBefore()
        return granted
    }

    /**
     * The answer from the runtime permission dialog. A denial with no
     * rationale left means "don't ask again" — the sheet then points at
     * Settings instead of asking a second time.
     */
    fun onMicPermissionResult(granted: Boolean, activity: Activity) {
        micGranted.value = granted
        if (granted) {
            micDeniedForever.value = false
            micCapture.start()
        } else {
            micDeniedForever.value =
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        }
    }

    fun startListening() {
        if (!micGranted.value) return
        micCapture.start()
    }

    fun stopListening() {
        micCapture.stop()
    }

    fun setBpm(bpm: Int) {
        AppSettings.setMetronomeBpm(bpm)
        if (metronome.running.value) {
            metronome.updateTempo(AppSettings.metronomeBpm.value, AppSettings.metronomeBeatsPerBar.value)
        }
    }

    fun setBeatsPerBar(beats: Int) {
        AppSettings.setMetronomeBeatsPerBar(beats)
        if (metronome.running.value) {
            metronome.updateTempo(AppSettings.metronomeBpm.value, AppSettings.metronomeBeatsPerBar.value)
        }
    }

    fun toggleMetronome() {
        if (metronome.running.value) {
            metronome.stop()
        } else {
            metronome.start(AppSettings.metronomeBpm.value, AppSettings.metronomeBeatsPerBar.value)
        }
    }

    /** Stops everything sounding or listening — called when the sheet closes. */
    fun stopAll() {
        micCapture.stop()
        metronome.stop()
    }

    fun release() {
        stopAll()
        scope.cancel()
    }

    /**
     * Whether the permission dialog has been shown at least once: a first
     * run has no rationale to show either, and must not be read as "don't
     * ask again". The sheet's own request is the marker — until it fires,
     * a denial state cannot be permanent.
     */
    private var permissionAsked = false

    private fun permissionWasAskedBefore(): Boolean = permissionAsked

    /** Called by the sheet's permission button, before the system dialog opens. */
    fun markPermissionAsked() {
        permissionAsked = true
    }
}
