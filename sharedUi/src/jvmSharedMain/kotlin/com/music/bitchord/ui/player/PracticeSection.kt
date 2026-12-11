package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.ChordsRepository
import com.music.bitchord.data.chords.PracticeState
import com.music.bitchord.data.chords.SheetLine
import com.music.bitchord.data.chords.activeSheetIndex
import com.music.bitchord.data.chords.loopBackTarget
import com.music.bitchord.data.chords.matchSheetTimes
import com.music.bitchord.data.chords.practiceSections
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The sheet's load, local to this section — the chords panel keeps its own. */
private sealed interface PracticeSheetState {
    data object Loading : PracticeSheetState
    data object NotFound : PracticeSheetState
    data class Loaded(val sheet: ChordSheet) : PracticeSheetState
}

/**
 * The practice section: every practice tool for the song now playing, in
 * one organised place, opened from the player's ⋯ menu — not a tab inside
 * the lyrics panel, and never popping up when the lyrics are tapped.
 *
 * The blocks, in order: repeat one section (slow it down, loop it),
 * scales for soloing, recording yourself, the next chord before it
 * comes, performance mode for mid-range phones, singing in tune, and
 * the offline-chords note. They share one sheet load: the chords are
 * fetched once here and read by the blocks that need them.
 */
@Composable
internal fun PracticeSection(
    trackKey: String,
    title: String,
    artist: String,
    lyrics: List<LyricLine>,
    playhead: LyricPlayhead?,
    durationMs: Long,
    onSeekToMs: ((Long) -> Unit)?,
    onPracticeRate: ((Float) -> Unit)?,
    setlistHost: SetlistHost?,
    micHost: PracticeMicHost?,
    modifier: Modifier = Modifier,
) {
    var sheetState by remember(trackKey) { mutableStateOf<PracticeSheetState>(PracticeSheetState.Loading) }
    LaunchedEffect(trackKey) {
        sheetState = PracticeSheetState.Loading
        sheetState = try {
            val found = ChordsRepository.chordsFor(
                videoId = trackKey,
                title = title,
                artist = artist,
            )
            if (found != null) PracticeSheetState.Loaded(found.sheet)
            else PracticeSheetState.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PracticeSheetState.NotFound
        }
    }
    val sheet = (sheetState as? PracticeSheetState.Loaded)?.sheet
    val followTimes = remember(sheet, lyrics) {
        if (sheet == null) emptyList()
        else matchSheetTimes(sheet.lines, lyrics)
    }
    val followAvailable = followTimes.any { it != null }

    // The active sheet line, polled like the chords panel does: the
    // playhead ticks twice a second, and a quarter-second poll moves the
    // current chord within a beat of the vocal.
    var activeIndex by remember(trackKey) { mutableStateOf<Int?>(null) }
    LaunchedEffect(followAvailable, followTimes, playhead) {
        while (followAvailable) {
            activeIndex = playhead?.let { activeSheetIndex(followTimes, it.positionMs) }
            delay(250L)
        }
    }
    val (currentChord, nextChord) = remember(sheet, activeIndex, followAvailable) {
        currentAndNextChord(sheet, followTimes, activeIndex, followAvailable)
    }
    val firstChord = remember(sheet) {
        sheet?.lines?.firstNotNullOfOrNull { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.firstOrNull()?.chord
        }
    }
    val (initialRoot, initialScale) = remember(firstChord) {
        keyFromFirstChord(firstChord)?.let { it.first to it.second }
            ?: (0 to ScaleType.PENTATONIC_MINOR)
    }
    val offlineSaved = remember(sheetState, trackKey) {
        sheet != null && ChordsRepository.isCachedOnDisk(trackKey)
    }

    // Practice mode's state and its two loops: the speed follows the
    // section, the loop jumps the playhead back at the section's end.
    var practiceState by remember(trackKey) { mutableStateOf(PracticeState()) }
    val sections = remember(sheet, followTimes, durationMs) {
        if (sheet == null) emptyList()
        else practiceSections(sheet.lines, followTimes, durationMs)
    }
    LaunchedEffect(practiceState.rate, practiceState.section) {
        onPracticeRate?.invoke(
            if (practiceState.section != null) practiceState.rate.factor else 1f,
        )
    }
    LaunchedEffect(practiceState, playhead) {
        while (practiceState.loop && practiceState.section != null) {
            val target = playhead?.let { loopBackTarget(practiceState, it.positionMs) }
            if (target != null) onSeekToMs?.invoke(target)
            delay(250L)
        }
    }
    // Leaving practice puts the song back to full speed.
    DisposableEffect(trackKey) {
        onDispose { onPracticeRate?.invoke(1f) }
    }

    // One mic for the two tools that use it: starting a take stops the
    // singer's live listening, and starting to sing stops a take.
    var stopRecordSignal by remember { mutableIntStateOf(0) }

    val performanceMode by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        item {
            Text(
                text = stringResource(Res.string.practice_section_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Text(
                text = "$title · $artist",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = stringResource(Res.string.practice_section_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
        }

        // Repeat one section, slow it down, loop it.
        practiceModeItems(
            sections = sections,
            state = practiceState,
            onStateChange = { practiceState = it },
            onSeekToMs = onSeekToMs,
            setlistHost = setlistHost,
            trackKey = trackKey,
            title = title,
            artist = artist,
        )

        // Scales for soloing over this song.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(stringResource(Res.string.practice_scales_title))
            Text(
                text = stringResource(Res.string.practice_scales_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ScaleDiagrams(
                initialRootPc = initialRoot,
                initialScale = initialScale,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Record yourself playing over the song.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(stringResource(Res.string.practice_record_title))
            RecordTake(
                micHost = micHost,
                onStopOtherMicUse = { micHost?.stopListening() },
                stopSignal = stopRecordSignal,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // The next chord, before it comes.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(stringResource(Res.string.practice_next_chord_title))
            if (!followAvailable) {
                Text(
                    text = stringResource(Res.string.practice_next_chord_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NextChordChip(
                        label = stringResource(Res.string.practice_next_chord_now),
                        chord = currentChord
                            ?: stringResource(Res.string.practice_next_chord_none),
                        emphasized = true,
                    )
                    Spacer(Modifier.width(16.dp))
                    NextChordChip(
                        label = stringResource(Res.string.practice_next_chord_next),
                        chord = nextChord
                            ?: stringResource(Res.string.practice_next_chord_none),
                        emphasized = false,
                    )
                }
            }
        }

        // Performance mode for mid-range phones.
        item {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    PracticeSubheading(stringResource(Res.string.practice_perf_title))
                    Text(
                        text = stringResource(Res.string.practice_perf_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
                Switch(
                    checked = performanceMode,
                    onCheckedChange = { PlayerSettings.setReduceAnimation(it) },
                )
            }
            Text(
                text = stringResource(
                    if (performanceMode) Res.string.practice_perf_on
                    else Res.string.practice_perf_off,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // Sing in tune with the chord sounding now.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(stringResource(Res.string.practice_sing_title))
            SingInTune(
                currentChord = currentChord,
                micHost = micHost,
                onStopOtherMicUse = { stopRecordSignal++ },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Offline chords: whether this sheet is already on the phone.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(stringResource(Res.string.practice_offline_title))
            Text(
                text = when {
                    sheet == null -> stringResource(Res.string.practice_offline_none)
                    offlineSaved -> stringResource(Res.string.practice_offline_saved)
                    else -> stringResource(Res.string.practice_offline_not_saved)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A block's heading inside the practice section. */
@Composable
private fun PracticeSubheading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/** One chord in the next-chord preview: its label and the chord itself. */
@Composable
private fun NextChordChip(label: String, chord: String, emphasized: Boolean) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.55f),
        )
        Text(
            text = chord,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (emphasized) MaterialTheme.colorScheme.primary
            else Color.White.copy(alpha = 0.9f),
        )
    }
}

/**
 * The chord sounding now and the one after it, from the sheet's lines
 * and the follow times. The current chord is the first chord of the
 * active line — a sheet carries no timings inside a line, so the line
 * is the finest grain there is — and the next is the chord after it in
 * the sheet. Without synced lyrics there is no active line, so both
 * are null and the section says so instead of guessing.
 */
private fun currentAndNextChord(
    sheet: ChordSheet?,
    followTimes: List<Long?>,
    activeIndex: Int?,
    followAvailable: Boolean,
): Pair<String?, String?> {
    if (sheet == null || !followAvailable) return null to null
    val flat = sheet.lines.flatMapIndexed { lineIndex, line ->
        if (line is SheetLine.ChordsAndLyric) line.chords.map { lineIndex to it.chord }
        else emptyList()
    }
    if (flat.isEmpty()) return null to null
    val currentIdx = when {
        activeIndex == null -> 0
        else -> {
            val atActive = flat.indexOfFirst { it.first == activeIndex }
            if (atActive >= 0) atActive
            else flat.indexOfLast { it.first < activeIndex }.coerceAtLeast(0)
        }
    }
    return flat.getOrNull(currentIdx)?.second to flat.getOrNull(currentIdx + 1)?.second
}
