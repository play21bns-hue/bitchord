package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.music.bitchord.data.chords.fingeringFromSheet
import com.music.bitchord.data.chords.findToneRecipe
import com.music.bitchord.data.chords.matchSheetTimes
import com.music.bitchord.data.chords.transposeChord
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * The lyrics panel: only the lyrics. The chords and the tone used to
 * live here as tabs, but they moved to the Practice section — the one
 * place for everything about learning and playing the song. The lyrics
 * toggles that float over the panel stay a lyrics thing.
 */
@Composable
internal fun LyricsChordsPanel(
    modifier: Modifier = Modifier,
    lyricsContent: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            lyricsContent()
        }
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
            val note = recipe.note
            if (note != null) {
                item {
                    Text(
                        text = note,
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
    durationMs: Long = 0L,
    /** The lyrics' frame clock, when the caller runs one — the line then moves where the audio is. */
    followPositionMs: (() -> Long)? = null,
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
    // highlight that has to keep up with a singer: sample the lyrics'
    // frame clock on a short poll instead, when the caller runs one, and
    // the active line moves where the vocal is rather than half a second
    // behind it. Paused, the line stays where the song stopped; a seek
    // jumps it.
    LaunchedEffect(follow, active, followTimes, playhead, followPositionMs) {
        while (follow && active) {
            val nowMs = followPositionMs?.invoke() ?: playhead?.positionMs
            activeIndex = nowMs?.let { activeSheetIndex(followTimes, it) }
            delay(100L)
        }
    }
    // The sheet lowers itself to the line being sung, the same way the
    // lyrics panel holds the sung line mid-panel: the line lands a third
    // of the way down the sheet, not snapped to the very top — a jump to
    // the top on every line read as the sheet stuttering while the song
    // plays.
    LaunchedEffect(activeIndex, follow) {
        val index = activeIndex
        if (follow && index != null) {
            val offset = (listState.layoutInfo.viewportSize.height / 3).coerceAtLeast(0)
            listState.animateScrollToItem(index, scrollOffset = offset)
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
            // The table first; the sheet's own fingering head second —
            // a slash chord like A/E is not in the table, but the sheet
            // prints how it is played (077650).
            val sheet = (state as? ChordsUiState.Loaded)?.sheet
            ChordDiagramOverlay(
                chordName = diagram,
                fingering = remember(diagram, sheet, transpose) {
                    findChordDiagram(diagram)
                        ?: sheet?.let { fingeringFromSheet(it, diagram, transpose) }
                },
                onDismiss = { diagramChord = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Every distinct chord this sheet uses, in order of first appearance,
 * transposed with the sheet. A song is more than its first three chords:
 * Someday uses A, Bm, D, E and F#m, and the palette has to show all five.
 */
internal fun distinctChordNames(sheet: ChordSheet, transpose: Int): List<String> =
    sheet.lines.filterIsInstance<SheetLine.ChordsAndLyric>()
        .flatMap { it.chords }
        .map { transposeChord(it.chord, transpose) }
        .distinct()

/**
 * The chords this sheet uses, as chips that wrap onto as many rows as
 * they need: tapping one opens its diagram. Transposed with the sheet,
 * so the chip names the chord as it is drawn.
 *
 * It used to be one horizontally scrolling row, and the chords past the
 * screen edge — E and F#m in Someday — never showed up unless the reader
 * happened to swipe it. Now they are all on screen at once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordChipsRow(
    sheet: ChordSheet,
    transpose: Int,
    onChordClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chordNames = remember(sheet, transpose) { distinctChordNames(sheet, transpose) }
    if (chordNames.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(Res.string.chords_diagram_hint),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.padding(bottom = 2.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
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
                TextButton(
                    onClick = { onFollowChange(!follow) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(
                        stringResource(
                            if (follow) Res.string.chords_following
                            else Res.string.chords_follow,
                        ),
                        color = if (follow) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                        // The bar is crowded: without this the label
                        // wraps mid-word ("Follow-" / "ing") on a phone.
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            TextButton(
                onClick = { onAutoScrollChange(!autoScroll) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) {
                Text(
                    stringResource(
                        if (autoScroll) Res.string.chords_scroll_stop
                        else Res.string.chords_scroll_start,
                    ),
                    // "Auto-scroll" used to split as "Auto-scr" / "oll".
                    maxLines = 1,
                    softWrap = false,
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
 *
 * Each line is its own skippable composable with a stable key: the follow
 * only changes which line is active, so a highlight change re-renders the
 * two lines that changed, not every line on screen. The chord row is built
 * once per line and transpose, not on every recomposition.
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
        itemsIndexed(
            items = sheet.lines,
            key = { index, line -> "$index:${line.hashCode()}" },
        ) { index, line ->
            SheetLineItem(
                line = line,
                isActive = index == activeIndex,
                transpose = transpose,
            )
        }
    }
}

/** One line of the sheet, skippable on its own. */
@Composable
private fun SheetLineItem(
    line: SheetLine,
    isActive: Boolean,
    transpose: Int,
    modifier: Modifier = Modifier,
) {
    when (line) {
        is SheetLine.Blank -> Spacer(Modifier.height(10.dp))
        is SheetLine.Header -> Text(
            text = line.text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 6.dp),
        )

        is SheetLine.ChordsAndLyric -> {
            // The chord row is built once per line and transpose.
            val chordRow = remember(line, transpose) {
                if (line.chords.isNotEmpty()) buildChordRow(line.chords, transpose) else null
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    // The line being sung, held out from the rest of the
                    // sheet: a wash behind it, and its words at full
                    // brightness while the others sit a step dimmer.
                    .background(
                        color = if (isActive) Color.White.copy(alpha = 0.09f)
                        else Color.Transparent,
                        shape = RoundedCornerShape(6.dp),
                    )
                    // The chord row and its lyric scroll together as one
                    // line, and neither wraps: a long chord row used to
                    // wrap onto the lyric's line, which read as the chord
                    // sitting on the lyric — the "overlapped" lines in
                    // the video. Nothing wraps now, so the row stays
                    // over its own lyric.
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                if (chordRow != null) {
                    Text(
                        text = chordRow,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (line.lyric.isNotBlank()) {
                    Text(
                        text = line.lyric,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp,
                        ),
                        color = Color.White.copy(alpha = if (isActive) 1f else 0.9f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
