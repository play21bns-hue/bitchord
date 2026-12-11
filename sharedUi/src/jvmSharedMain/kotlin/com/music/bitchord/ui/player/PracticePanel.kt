package com.music.bitchord.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.chords.PracticeRate
import com.music.bitchord.data.chords.PracticeSection
import com.music.bitchord.data.chords.PracticeState

/**
 * Practice mode: pick one section of the song, slow it down, repeat it.
 *
 * The section list comes from the sheet's headers with the times the
 * follow matched ([practiceSections]); without synced lyrics there are
 * no times and no sections, and the panel says so. The speed is asked
 * of the player through [onPracticeRate] — the player already owns a
 * speed control, so this panel never touches the player directly — and
 * the loop jumps the playhead back through [onSeekToMs].
 *
 * These are list items, not a panel of their own: the practice section
 * hosts them as one block, between the chord sequence and the scales,
 * so there is exactly one place to practise. The state and the two
 * loops (speed, repeat) live in the hosting section; this only draws.
 * The setlists live in their own block further down, not here.
 */
internal fun LazyListScope.practiceModeItems(
    sections: List<PracticeSection>,
    state: PracticeState,
    onStateChange: (PracticeState) -> Unit,
    onSeekToMs: ((Long) -> Unit)?,
) {
    item {
        Text(
            text = PracticeStrings.modeTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = PracticeStrings.modeHint,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
    if (sections.isEmpty()) {
        item {
            Text(
                text = PracticeStrings.modeNoSections,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Text(
                text = PracticeStrings.modeNoSectionsHint,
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
                        onStateChange(
                            if (selected) {
                                state.copy(section = null, loop = false, rate = PracticeRate.FULL)
                            } else {
                                state.copy(section = section)
                            },
                        )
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
                            text = PracticeStrings.speedLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(8.dp))
                        for (rate in PracticeRate.entries) {
                            TextButton(onClick = { onStateChange(state.copy(rate = rate)) }) {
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
                    Text(
                        text = PracticeStrings.speedPitch,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    TextButton(onClick = { onStateChange(state.copy(loop = !state.loop)) }) {
                        Text(
                            if (state.loop) PracticeStrings.loopOn
                            else PracticeStrings.loopLabel,
                            color = if (state.loop) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.85f),
                            fontWeight = if (state.loop) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/** "1:05" for a millisecond position. */
internal fun formatPracticeTime(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
