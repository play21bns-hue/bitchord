package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.animateScrollToItem
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.ChordsRepository
import com.music.bitchord.data.chords.SheetLine
import com.music.bitchord.data.chords.activeSheetIndex
import com.music.bitchord.data.chords.buildChordRow
import com.music.bitchord.data.chords.findChordDiagram
import com.music.bitchord.data.chords.findToneRecipe
import com.music.bitchord.data.chords.matchSheetTimes
import com.music.bitchord.data.chords.transposeChord
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Which of the four sheets the open player panel is showing. */
internal enum class PlayerSheetTab { LYRICS, CHORDS, TONE, PRACTICE }

/**
 * The lyrics panel with three more tabs beside it: the chords for this
 * song, the tone that makes it, and practice mode. Practice lives in
 * the chords panel's half — it shares its sheet load — and draws its
 * own content instead of the sheet. The tuner and metronome live in
 * their own sheet, opened from the player's ⋯ menu.
 *
 * The tab row sits at the top of the panel, so both layouts — the portrait
 * panel and the landscape column — get it from the same place, and the
 * lyrics panel itself is untouched: it is only ever drawn, or not, by the
 * tab. The lyrics toggles that float over the panel stay a lyrics thing:
 * the player hides them while the chords or tone tab is up.
 */
@Composable
internal fun LyricsChordsPanel(
    tab: PlayerSheetTab,
    onSelectTab: (PlayerSheetTab) -> Unit,
    trackKey: String,
    title: String,
    artist: String,
    active: Boolean = true,
    onScrollingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    /** The synced lyrics for this track, when the player has them. */
    lyrics: List<LyricLine> = emptyList(),
    /** The playhead the lyrics read — the chords follow the song through it. */
    playhead: LyricPlayhead? = null,
    /** The track's length, for practice sections that run to its end. */
    durationMs: Long = 0L,
    /** Seek the player, for practice mode jumping back to a section start. */
    onSeekToMs: ((Long) -> Unit)? = null,
    /** Ask the player for a practice speed; the host applies it to playback. */
    onPracticeRate: ((Float) -> Unit)? = null,
    /** The setlists, when the host wired them; null hides the lists. */
    setlistHost: SetlistHost? = null,
    lyricsContent: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, top = 2.dp, bottom = 4.dp),
            // Start, not Center: a centred row wider than the screen
            // scrolls its first tab out of reach.
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SheetTab(
                label = stringResource(Res.string.lyrics_tab),
                selected = tab == PlayerSheetTab.LYRICS,
                onClick = { onSelectTab(PlayerSheetTab.LYRICS) },
            )
            Spacer(Modifier.width(32.dp))
            SheetTab(
                label = stringResource(Res.string.chords_tab),
                selected = tab == PlayerSheetTab.CHORDS,
                onClick = { onSelectTab(PlayerSheetTab.CHORDS) },
            )
            Spacer(Modifier.width(32.dp))
            SheetTab(
                label = stringResource(Res.string.tone_tab),
                selected = tab == PlayerSheetTab.TONE,
                onClick = { onSelectTab(PlayerSheetTab.TONE) },
            )
            Spacer(Modifier.width(32.dp))
            SheetTab(
                label = stringResource(Res.string.practice_tab),
                selected = tab == PlayerSheetTab.PRACTICE,
                onClick = { onSelectTab(PlayerSheetTab.PRACTICE) },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                PlayerSheetTab.LYRICS -> lyricsContent()
                PlayerSheetTab.CHORDS,
                PlayerSheetTab.PRACTICE -> ChordsPanel(
                    tab = tab,
                    trackKey = trackKey,
                    title = title,
                    artist = artist,
                    active = active,
                    onScrollingChange = onScrollingChange,
                    lyrics = lyrics,
                    playhead = playhead,
                    durationMs = durationMs,
                    onSeekToMs = onSeekToMs,
                    onPracticeRate = onPracticeRate,
                    setlistHost = setlistHost,
                    modifier = Modifier.fillMaxSize(),
                )

                PlayerSheetTab.TONE -> TonePanel(
                    trackKey = trackKey,
                    title = title,
                    artist = artist,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun SheetTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            ),
            color = Color.White.copy(alpha = if (selected) 0.95f else 0.55f),
            modifier = Modifier.clickable(onClick = onClick),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(width = 24.dp, height = 2.dp)
                .background(
                    color = if (selected) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(1.dp),
                ),
        )
    }
}

/**
 * The tone recipe for the track now playing: the guitar, the pedals in
 * signal order and the amp that make this song's sound.
 *
 * The recipes are curated and sourced (see [findToneRecipe]) — a song with
 * no documented tone says so plainly, the same way the chords panel does
 * for a song with no sheet. Nothing here is guessed, and a recipe that is
 * community consensus rather than documented gear says so under its title.
 */
@Composable
internal fun TonePanel(
    trackKey: String,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    val recipe = remember(trackKey, title, artist) { findToneRecipe(artist, title) }
    Column(modifier = modifier) {
        if (recipe == null) {
            ChordsMessage(
                text = stringResource(Res.string.tone_not_found),
                hint = stringResource(Res.string.tone_not_found_hint),
            )
            return@Column
        }
        Text(
            text = "${recipe.title} · ${recipe.artist}",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
        )
        if (recipe.consensus) {
            Text(
                text = stringResource(Res.string.tone_consensus),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
        }
        // The chain in signal order: guitar, pedals, amp. Whatever a
        // recipe does not document is left out, not filled in.
        val nodes = buildList<Triple<String?, String, String?>> {
            recipe.guitar?.let { add(Triple(stringResource(Res.string.tone_guitar), it, null)) }
            recipe.chain.forEach { step -> add(Triple(null, step.name, step.setting)) }
            recipe.amp?.let { add(Triple(stringResource(Res.string.tone_amp), it, null)) }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            item {
                Text(
                    text = stringResource(Res.string.tone_chain),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            itemsIndexed(nodes) { index, node ->
                Column {
                    if (index > 0) {
                        Text(
                            text = "↓",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.5f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                        )
                    }
                    ToneChainRow(label = node.first, name = node.second, setting = node.third)
                }
            }
            if (recipe.note != null) {
                item {
                    Text(
                        text = recipe.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            item {
                Text(
                    text = stringResource(Res.string.tone_source, recipe.source),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ToneChainRow(label: String?, name: String, setting: String?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        if (setting != null) {
            Text(
                text = setting,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

private sealed interface ChordsUiState {
    data object Loading : ChordsUiState
    data object NotFound : ChordsUiState
    data object Error : ChordsUiState
    data class Loaded(val sheet: ChordSheet) : ChordsUiState
}

/** Pixels the sheet moves per tick at 1x speed; a tick is [AUTOSCROLL_TICK_MS]. */
private const val AUTOSCROLL_TICK_MS = 50L
private const val AUTOSCROLL_PX_PER_TICK = 2f

/**
 * The chord sheet for the track now playing: looked up when the track
 * changes, transposable, and able to scroll itself while the reader plays.
 *
 * The lookup is Free Chord Book, searched by artist with the title matched
 * here — see [ChordsRepository]. A track it has no sheet for says so
 * plainly; the panel never guesses at chords.
 *
 * Follow mode is the Chordify-style bit: each sheet line is matched to the
 * synced lyric line saying the same words (see [matchSheetTimes]), and the
 * line being sung is highlighted and kept on screen. It is not per-chord
 * exact — a sheet carries no timings, so the line is the finest grain there
 * is — but the reader never has to touch the sheet while the song plays.
 */
@Composable
internal fun ChordsPanel(
    trackKey: String,
    title: String,
    artist: String,
    active: Boolean = true,
    onScrollingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    lyrics: List<LyricLine> = emptyList(),
    playhead: LyricPlayhead? = null,
    /** Which view of the chords feature is up: sheet or practice. */
    tab: PlayerSheetTab = PlayerSheetTab.CHORDS,
    durationMs: Long = 0L,
    onSeekToMs: ((Long) -> Unit)? = null,
    onPracticeRate: ((Float) -> Unit)? = null,
    setlistHost: SetlistHost? = null,
) {
    var state by remember(trackKey) { mutableStateOf<ChordsUiState>(ChordsUiState.Loading) }
    var transpose by remember(trackKey) { mutableIntStateOf(0) }
    var autoScroll by remember(trackKey) { mutableStateOf(false) }
    var speed by remember(trackKey) { mutableFloatStateOf(1f) }
    var follow by remember(trackKey) { mutableStateOf(false) }
    var activeIndex by remember(trackKey) { mutableStateOf<Int?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var diagramChord by remember(trackKey) { mutableStateOf<String?>(null) }
    val listState = remember(trackKey) { LazyListState() }

    LaunchedEffect(trackKey, retryNonce) {
        state = ChordsUiState.Loading
        transpose = 0
        autoScroll = false
        follow = false
        activeIndex = null
        diagramChord = null
        state = try {
            val found = ChordsRepository.chordsFor(
                videoId = trackKey,
                title = title,
                artist = artist,
                forceRefresh = retryNonce > 0,
            )
            if (found != null) ChordsUiState.Loaded(found.sheet) else ChordsUiState.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ChordsUiState.Error
        }
    }

    // When the sheet lands, the times its lines start at — matched against
    // the synced lyrics. Follow only exists when at least one line matched:
    // without synced lyrics there is nothing to follow the song with.
    val loadedSheet = (state as? ChordsUiState.Loaded)?.sheet
    val followTimes = remember(loadedSheet, lyrics) {
        if (loadedSheet == null) emptyList()
        else matchSheetTimes(loadedSheet.lines, lyrics)
    }
    val followAvailable = followTimes.any { it != null }
    LaunchedEffect(followAvailable) {
        if (followAvailable) follow = true
    }

    // The playhead is read about twice a second, which is coarse for a
    // sweeping highlight and plenty for a line: sample it on a short poll
    // and the active line moves within a quarter of a second of the vocal.
    // Paused, the line stays where the song stopped; a seek jumps it.
    LaunchedEffect(follow, active, followTimes, playhead) {
        while (follow && active) {
            activeIndex = playhead?.let { activeSheetIndex(followTimes, it.positionMs) }
            delay(250L)
        }
    }
    // The sheet lowers itself to the line being sung, the same way the
    // lyrics panel holds the sung line mid-panel.
    LaunchedEffect(activeIndex, follow) {
        val index = activeIndex
        if (follow && index != null) {
            listState.animateScrollToItem(index)
        }
    }

    // Reports scrolling the same way the lyrics panel does, so the player
    // above it stands down its own swipe gestures for as long as the sheet
    // is moving under a finger.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect(onScrollingChange)
    }
    // A hand on the list stops the auto-scroll: the reader needs the sheet
    // to stay put so they can find their place again. Same for follow: a
    // drag is the reader saying "I am looking somewhere else".
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                autoScroll = false
                follow = false
            }
        }
    }
    // The sheet scrolls itself while auto-scroll runs: a small nudge every
    // tick, so it reads as one smooth movement rather than a jump every
    // second. Stops at the foot of the sheet, and while the panel is off
    // screen there is nothing to scroll for.
    LaunchedEffect(autoScroll, speed, active) {
        while (autoScroll && active) {
            delay(AUTOSCROLL_TICK_MS)
            if (!listState.canScrollForward) {
                autoScroll = false
            } else {
                listState.scrollBy(AUTOSCROLL_PX_PER_TICK * speed)
            }
        }
    }

    // The practice view shares this panel's sheet load — it reads the
    // same loaded sheet and follow times — but draws its own content
    // instead of the sheet.
    if (tab == PlayerSheetTab.PRACTICE) {
        PracticePanel(
            sheet = loadedSheet,
            followTimes = followTimes,
            durationMs = durationMs,
            playhead = playhead,
            active = active,
            trackKey = trackKey,
            title = title,
            artist = artist,
            onSeekToMs = onSeekToMs,
            onPracticeRate = onPracticeRate,
            setlistHost = setlistHost,
            modifier = modifier,
        )
        return
    }

    // The diagram opens over the sheet: tapping a chord chip shows how
    // it is played, without leaving the song.
    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            val loaded = state as? ChordsUiState.Loaded
            if (loaded != null) {
                Text(
                    text = "${loaded.sheet.title} · ${loaded.sheet.artist}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                )
                Text(
                    text = stringResource(Res.string.chords_source),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.4f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
                ChordsControlBar(
                    transpose = transpose,
                    onTranspose = { transpose = it },
                    autoScroll = autoScroll,
                    onAutoScrollChange = {
                        autoScroll = it
                        if (it) follow = false
                    },
                    speed = speed,
                    onSpeedChange = { speed = it },
                    followAvailable = followAvailable,
                    follow = follow,
                    onFollowChange = {
                        follow = it
                        if (it) autoScroll = false
                    },
                )
                ChordChipsRow(
                    sheet = loaded.sheet,
                    transpose = transpose,
                    onChordClick = { diagramChord = it },
                )
            }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val current = state) {
                ChordsUiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(Res.string.chords_loading),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }

                ChordsUiState.NotFound -> ChordsMessage(
                    text = stringResource(Res.string.chords_not_found),
                    hint = stringResource(Res.string.chords_not_found_hint),
                )

                ChordsUiState.Error -> ChordsMessage(
                    text = stringResource(Res.string.chords_error),
                    onRetry = { retryNonce++ },
                )

                is ChordsUiState.Loaded -> ChordsSheetList(
                    sheet = current.sheet,
                    transpose = transpose,
                    listState = listState,
                    activeIndex = if (follow) activeIndex else null,
                )
            }
        }
        }
        val diagram = diagramChord
        if (diagram != null) {
            ChordDiagramOverlay(
                chordName = diagram,
                fingering = remember(diagram) { findChordDiagram(diagram) },
                onDismiss = { diagramChord = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The chords this sheet uses, as a scrollable row of chips: tapping
 * one opens its diagram. Transposed with the sheet, so the chip names
 * the chord as it is drawn.
 */
@Composable
private fun ChordChipsRow(
    sheet: ChordSheet,
    transpose: Int,
    onChordClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chordNames = remember(sheet, transpose) {
        sheet.lines.filterIsInstance<SheetLine.ChordsAndLyric>()
            .flatMap { it.chords }
            .map { transposeChord(it.chord, transpose) }
            .distinct()
    }
    if (chordNames.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.chords_diagram_hint),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.padding(end = 4.dp),
        )
        for (name in chordNames) {
            TextButton(
                onClick = { onChordClick(name) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ChordsMessage(
    text: String,
    hint: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
        )
        if (hint != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
            )
        }
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onRetry) {
                Text(stringResource(Res.string.chords_retry))
            }
        }
    }
}

/**
 * The transpose and auto-scroll controls: a semitone step either way with a
 * way back to the written key, and a play/pause for the scroll with its
 * speed beside it. The speed row only shows while the scroll is running.
 */
@Composable
private fun ChordsControlBar(
    transpose: Int,
    onTranspose: (Int) -> Unit,
    autoScroll: Boolean,
    onAutoScrollChange: (Boolean) -> Unit,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    followAvailable: Boolean,
    follow: Boolean,
    onFollowChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.chords_tone),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            ChordStepButton(label = "-") { onTranspose((transpose - 1).coerceIn(-11, 11)) }
            Text(
                text = if (transpose > 0) "+$transpose" else "$transpose",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(36.dp),
            )
            ChordStepButton(label = "+") { onTranspose((transpose + 1).coerceIn(-11, 11)) }
            if (transpose != 0) {
                TextButton(onClick = { onTranspose(0) }) {
                    Text(stringResource(Res.string.chords_reset))
                }
            }
            Spacer(Modifier.weight(1f))
            // Follow is the timed scroll's replacement, not its companion:
            // one moves the sheet by the clock, the other by the song.
            if (followAvailable) {
                TextButton(onClick = { onFollowChange(!follow) }) {
                    Text(
                        stringResource(
                            if (follow) Res.string.chords_following
                            else Res.string.chords_follow,
                        ),
                        color = if (follow) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                    )
                }
            }
            TextButton(onClick = { onAutoScrollChange(!autoScroll) }) {
                Text(
                    stringResource(
                        if (autoScroll) Res.string.chords_scroll_stop
                        else Res.string.chords_scroll_start,
                    ),
                )
            }
        }
        if (autoScroll) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.chords_speed),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.6f),
                )
                ChordStepButton(label = "-") { onSpeedChange((speed - 0.5f).coerceIn(0.5f, 2.5f)) }
                Text(
                    text = "${speed}×",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(48.dp),
                )
                ChordStepButton(label = "+") { onSpeedChange((speed + 0.5f).coerceIn(0.5f, 2.5f)) }
            }
        }
    }
}

@Composable
private fun ChordStepButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
    }
}

/**
 * The sheet itself: chords over their lyric line in a monospace face, so a
 * chord at its column lands over the syllable it belongs to; section
 * markers in the accent colour; blank lines kept so the verses stay apart.
 */
@Composable
private fun ChordsSheetList(
    sheet: ChordSheet,
    transpose: Int,
    listState: LazyListState,
    activeIndex: Int? = null,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    ) {
        itemsIndexed(sheet.lines) { index, line ->
            when (line) {
                is SheetLine.Blank -> Spacer(Modifier.height(10.dp))
                is SheetLine.Header -> Text(
                    text = line.text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )

                is SheetLine.ChordsAndLyric -> Column(
                    Modifier
                        .fillMaxWidth()
                        // The line being sung, held out from the rest of the
                        // sheet: a wash behind it, and its words at full
                        // brightness while the others sit a step dimmer.
                        .background(
                            color = if (index == activeIndex) Color.White.copy(alpha = 0.09f)
                            else Color.Transparent,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    if (line.chords.isNotEmpty()) {
                        Text(
                            text = buildChordRow(line.chords, transpose),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (line.lyric.isNotBlank()) {
                        Text(
                            text = line.lyric,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 15.sp,
                            ),
                            color = Color.White.copy(alpha = if (index == activeIndex) 1f else 0.9f),
                        )
                    }
                }
            }
        }
    }
}
