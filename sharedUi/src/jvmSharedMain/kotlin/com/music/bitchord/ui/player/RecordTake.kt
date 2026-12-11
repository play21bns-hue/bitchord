package com.music.bitchord.ui.player

import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import java.io.File

/** The take, kept in the app's cache: one file, overwritten by the next take. */
private const val TAKE_FILE_NAME = "practice-take.m4a"

/**
 * Record yourself playing (or singing) over the song, then listen back.
 *
 * One take, kept as a single file in the cache and overwritten by the
 * next one — this is a practice mirror, not a studio. The recorder is
 * the platform [MediaRecorder]: it writes the file itself, so there is
 * no audio plumbing to own. It takes the mic, so starting a take stops
 * the singer's live listening first ([onStopOtherMicUse]); the tuner's
 * recorder and this one cannot hold the mic at once.
 */
@Composable
internal fun RecordTake(
    micHost: PracticeMicHost?,
    onStopOtherMicUse: () -> Unit,
    /** Increments when another tool needs the mic: stops a take in progress. */
    stopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val takeFile = remember(context) { File(context.cacheDir, TAKE_FILE_NAME) }
    var isRecording by remember { mutableStateOf(false) }
    var hasTake by remember(takeFile) { mutableStateOf(takeFile.exists()) }
    var isPlaying by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    // Never leave a recorder or a player open behind the section. The
    // effect never restarts (its key is constant), so the cleanup reads
    // the latest recorder and player through updated state, not the
    // values the first composition captured.
    val latestRecorder by androidx.compose.runtime.rememberUpdatedState(recorder)
    val latestPlayer by androidx.compose.runtime.rememberUpdatedState(player)
    DisposableEffect(Unit) {
        onDispose {
            runCatching { latestRecorder?.stop() }
            runCatching { latestRecorder?.release() }
            runCatching { latestPlayer?.release() }
        }
    }
    // Another tool took the mic (the singer started): stop this take.
    // The signal starts at 0 and only ever rises, so the first run is skipped.
    androidx.compose.runtime.LaunchedEffect(stopSignal) {
        if (stopSignal > 0 && isRecording) {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            isRecording = false
            hasTake = takeFile.exists()
        }
    }

    // No host: permission is assumed and the recorder fails on its own
    // if the system denies it.
    val fallbackState = remember { kotlinx.coroutines.flow.MutableStateFlow(TunerScreenState()) }
    val tunerState by (micHost?.state ?: fallbackState).collectAsStateWithLifecycle()
    val micGranted = micHost == null || tunerState.micGranted

    Column(modifier = modifier) {
        Text(
            text = stringResource(Res.string.practice_record_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (!micGranted && micHost != null) {
            Text(
                text = stringResource(Res.string.practice_record_mic_needed),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            TextButton(onClick = { micHost.requestMicPermission() }) {
                Text(stringResource(Res.string.practice_record_allow_mic))
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (isRecording) {
                        runCatching { recorder?.stop() }
                        runCatching { recorder?.release() }
                        recorder = null
                        isRecording = false
                        hasTake = takeFile.exists()
                    } else {
                        onStopOtherMicUse()
                        micHost?.stopListening()
                        runCatching { player?.release() }
                        player = null
                        isPlaying = false
                        val started = runCatching {
                            val fresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                MediaRecorder(context)
                            } else {
                                @Suppress("DEPRECATION")
                                MediaRecorder()
                            }
                            fresh.setAudioSource(MediaRecorder.AudioSource.MIC)
                            fresh.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                            fresh.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                            fresh.setOutputFile(takeFile.absolutePath)
                            fresh.prepare()
                            fresh.start()
                            fresh
                        }.getOrNull()
                        recorder = started
                        isRecording = started != null
                    }
                },
            ) {
                Text(
                    stringResource(
                        if (isRecording) Res.string.practice_record_stop
                        else Res.string.practice_record_start,
                    ),
                    color = if (isRecording) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.85f),
                    fontWeight = if (isRecording) FontWeight.Bold else FontWeight.Normal,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (hasTake && !isRecording) {
                TextButton(
                    onClick = {
                        if (isPlaying) {
                            runCatching { player?.stop() }
                            runCatching { player?.release() }
                            player = null
                            isPlaying = false
                        } else {
                            val started = runCatching {
                                MediaPlayer().apply {
                                    setDataSource(takeFile.absolutePath)
                                    prepare()
                                    setOnCompletionListener {
                                        isPlaying = false
                                        runCatching { release() }
                                        player = null
                                    }
                                    start()
                                }
                            }.getOrNull()
                            player = started
                            isPlaying = started != null
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (isPlaying) Res.string.practice_record_playing
                            else Res.string.practice_record_play,
                        ),
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
                TextButton(
                    onClick = {
                        runCatching { player?.release() }
                        player = null
                        isPlaying = false
                        runCatching { takeFile.delete() }
                        hasTake = false
                    },
                ) {
                    Text(
                        stringResource(Res.string.practice_record_delete),
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            } else if (!hasTake && !isRecording) {
                Text(
                    text = stringResource(Res.string.practice_record_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
        }
        if (isRecording) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "●",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFE07A7A),
            )
        }
    }
}
