package com.music.bitchord.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.PracticeRate
import com.music.bitchord.data.chords.PracticeSection
import com.music.bitchord.data.chords.PracticeState
import com.music.bitchord.data.chords.SetlistSong
import com.music.bitchord.data.chords.loopBackTarget
import com.music.bitchord.data.chords.practiceSections
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Practice mode: pick one section of the song, slow it down, repeat it.
 *
 * The section list comes from the sheet's headers with the times the
 * follow matched ([practiceSections]); without synced lyrics there are
 * no times and no sections, and the panel says so. The speed is asked
 * of the player through [onPracticeRate] — the player already owns a
 * speed control, so this panel never touches the player directly — and
 * the loop jumps the playhead back through [onSeekToMs].
 */
@Composable
internal fun PracticePanel(
    sheet: ChordSheet?,
    followTimes: List<Long?>,
    durationMs: Long,
    playhead: LyricPlayhead?,
    active: Boolean,
    trackKey: String,
    title: String,
    artist: String,
    onSeekToMs: ((Long) -> Unit)?,
    onPracticeRate: ((Float) -> Unit)?,
    setlistHost: SetlistHost?,
    modifier: Modifier = Modifier,
) {
    val sections = remember(sheet, followTimes, durationMs) {
        if (sheet == null) emptyList()
        else practiceSections(sheet.lines, followTimes, durationMs)
    }
    var state by remember(trackKey) { mutableStateOf(PracticeState()) }

    // The speed follows the panel: leaving practice — or the track —
    // puts the song back to full speed.
    LaunchedEffect(state.rate, state.section) {
        onPracticeRate?.invoke(if (state.section != null) state.rate.factor else 1f)
    }
    // The loop, on the same quarter-second poll the follow uses: when
    // the playhead passes the end of the section, back to its start.
    LaunchedEffect(state, active, playhead) {
        while (state.loop && state.section != null && active) {
            val target = playhead?.let { loopBackTarget(state, it.positionMs) }
            if (target != null) onSeekToMs?.invoke(target)
            delay(250L)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    ) {
        item {
            Text(
                text = stringResource(Res.string.practice_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Text(
                text = stringResource(Res.string.practice_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (sections.isEmpty()) {
            item {
                Text(
                    text = stringResource(Res.string.practice_no_sections),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = stringResource(Res.string.practice_no_sections_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            items(sections) { section ->
                val selected = state.section == section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            state = if (selected) {
                                state.copy(section = null, loop = false, rate = PracticeRate.FULL)
                            } else {
                                state.copy(section = section)
                            }
                            if (!selected) onSeekToMs?.invoke(section.startMs)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.9f),
                        )
                        Text(
                            text = "${formatPracticeTime(section.startMs)} – ${formatPracticeTime(section.endMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    }
                    if (selected) {
                        Text(
                            text = "●",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (state.section != null) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(Res.string.practice_speed),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.6f),
                            )
                            Spacer(Modifier.width(8.dp))
                            for (rate in PracticeRate.entries) {
                                TextButton(onClick = { state = state.copy(rate = rate) }) {
                                    Text(
                                        rate.label,
                                        color = if (rate == state.rate) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.85f),
                                        fontWeight = if (rate == state.rate) FontWeight.Bold
                                        else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { state = state.copy(loop = !state.loop) }) {
                            Text(
                                stringResource(
                                    if (state.loop) Res.string.practice_loop_on
                                    else Res.string.practice_loop,
                                ),
                                color = if (state.loop) MaterialTheme.colorScheme.primary
                                else Color.White.copy(alpha = 0.85f),
                                fontWeight = if (state.loop) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
        if (setlistHost != null) {
            item {
                Spacer(Modifier.height(20.dp))
                SetlistsPanel(
                    host = setlistHost,
                    currentSong = SetlistSong(videoId = trackKey, title = title, artist = artist),
                )
            }
        }
    }
}

/** "1:05" for a millisecond position. */
internal fun formatPracticeTime(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
