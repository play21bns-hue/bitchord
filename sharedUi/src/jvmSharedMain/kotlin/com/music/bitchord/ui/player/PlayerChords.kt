package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.SheetLine
import com.music.bitchord.data.chords.ToneRecipe
import com.music.bitchord.data.chords.sheetLineSegments
import com.music.bitchord.data.chords.transposeChord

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
 * The tone recipe for the track now playing, as items of the practice
 * section's one list: the guitar, the pedals in signal order and the
 * amp that make this song's sound.
 *
 * The recipes are curated and sourced (see findToneRecipe in shared
 * code) — a song with no documented tone says so plainly, the same way
 * the chord sheet does for a song with no sheet. Nothing here is
 * guessed, and a recipe that is community consensus rather than
 * documented gear says so under its title.
 *
 * Items, not a panel with a list of its own: a lazy list inside the
 * practice list measured and drew in the wrong places while the page
 * scrolled — sections landed on top of each other. One list scrolls
 * the whole screen now, and every block is items in it.
 */
internal fun LazyListScope.toneItems(recipe: ToneRecipe?) {
    if (recipe == null) {
        item(key = "tone-not-found") {
            ChordsMessage(
                text = PracticeStrings.toneNotFound,
                hint = PracticeStrings.toneNotFoundHint,
            )
        }
        return
    }
    item(key = "tone-title") {
        Column {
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
                    text = PracticeStrings.toneConsensus,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.45f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
            }
        }
    }
    // The chain in signal order: guitar, pedals, amp. Whatever a
    // recipe does not document is left out, not filled in.
    val nodes = buildList<Triple<String?, String, String?>> {
        recipe.guitar?.let { add(Triple(PracticeStrings.toneGuitar, it, null)) }
        recipe.chain.forEach { step -> add(Triple(null, step.name, step.setting)) }
        recipe.amp?.let { add(Triple(PracticeStrings.toneAmp, it, null)) }
    }
    item(key = "tone-chain") {
        Text(
            text = PracticeStrings.toneChain,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
    }
    itemsIndexed(nodes, key = { index, _ -> "tone-node-$index" }) { index, node ->
        Column(Modifier.padding(horizontal = 20.dp)) {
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
            ToneChainRow(
                label = node.first,
                name = node.second,
                setting = node.third,
            )
        }
    }
    val note = recipe.note
    if (note != null) {
        item(key = "tone-note") {
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
    item(key = "tone-source") {
        Text(
            text = PracticeStrings.toneSourcePrefix + recipe.source,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.4f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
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
internal fun ChordChipsRow(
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
            text = PracticeStrings.diagramHint,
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

/** A plain message where a sheet or a recipe would be, with a way to retry. */
@Composable
internal fun ChordsMessage(
    text: String,
    hint: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp),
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
                Text(PracticeStrings.sheetRetry)
            }
        }
    }
}

/**
 * The sheet's controls, in two clean rows: transpose on the first,
 * follow and auto-scroll on the second, the scroll speed under them
 * while it runs. One crowded row used to split "Auto-scroll" across
 * two lines; in Spanish and on its own row nothing clips.
 */
@Composable
internal fun ChordsControlBar(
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
                text = PracticeStrings.transposeLabel,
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
                    Text(PracticeStrings.transposeReset)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Follow is the timed scroll's replacement, not its companion:
            // one moves the sheet by the clock, the other by the song.
            if (followAvailable) {
                TextButton(
                    onClick = { onFollowChange(!follow) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = if (follow) {
                            PracticeStrings.followingLabel
                        } else {
                            PracticeStrings.followLabel
                        },
                        color = if (follow) MaterialTheme.colorScheme.primary
                        else Color.White.copy(alpha = 0.85f),
                        fontWeight = if (follow) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            TextButton(
                onClick = { onAutoScrollChange(!autoScroll) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = if (autoScroll) {
                        PracticeStrings.scrollStop
                    } else {
                        PracticeStrings.scrollStart
                    },
                    color = if (autoScroll) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.85f),
                    fontWeight = if (autoScroll) FontWeight.Bold else FontWeight.Normal,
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
                    text = PracticeStrings.speedLabel,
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
 * One line of the sheet, an item of the practice section's one list:
 * section markers in the accent colour, blank lines kept so the
 * verses stay apart, and chord lines cut into chord-over-word pieces
 * that wrap onto the next row instead of running off the screen.
 *
 * Each line is its own skippable composable with a stable key: the
 * follow only changes which line is active, so a highlight change
 * re-renders the two lines that changed, not every line on screen.
 * The pieces are built once per line and transpose.
 */
@Composable
internal fun SheetLineItem(
    line: SheetLine,
    isActive: Boolean,
    transpose: Int,
    modifier: Modifier = Modifier,
) {
    when (line) {
        is SheetLine.Blank -> Spacer(modifier.height(10.dp))
        is SheetLine.Header -> Text(
            text = line.text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier.padding(vertical = 6.dp),
        )

        is SheetLine.ChordsAndLyric -> {
            if (line.chords.isEmpty() && isTabStaffLine(line.lyric)) {
                TabStaffLine(text = line.lyric, isActive = isActive, modifier = modifier)
            } else {
                SegmentedSheetLine(
                    line = line,
                    isActive = isActive,
                    transpose = transpose,
                    modifier = modifier,
                )
            }
        }
    }
}

/** A guitar-tab staff line ("e|---5-7---|"): drawn whole, never wrapped. */
private fun isTabStaffLine(lyric: String): Boolean =
    lyric.contains('|') && lyric.count { it == '-' } >= 4

/**
 * A tab staff line shrunk to fit the width there is: wrapping would
 * break the staff, and cutting its end off hid the last notes. The
 * type only shrinks as far as the line needs, and never below
 * readable.
 */
@Composable
private fun TabStaffLine(
    text: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (isActive) Color.White.copy(alpha = 0.09f)
                else Color.Transparent,
                shape = RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        val density = LocalDensity.current
        val fontSize = remember(text, maxWidth, density) {
            // Monospace advance is 0.6em; 0.62 leaves a hair of margin.
            val fitPx = with(density) { maxWidth.toPx() } /
                (0.62f * text.length.coerceAtLeast(1))
            val fitSp = with(density) { fitPx.toSp() }
            when {
                fitSp.value < 9f -> 9.sp
                fitSp.value > 15f -> 15.sp
                else -> fitSp
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize,
            ),
            color = Color.White.copy(alpha = if (isActive) 1f else 0.9f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * A chord line as flowing chord-over-word pieces: each chord stays
 * over the word it sounds on, and a line too long for the phone wraps
 * with its chords instead of being cut at the right edge — "depth"
 * no longer reads as "dept", and no line hides behind a sideways
 * scroll the reader has to discover.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SegmentedSheetLine(
    line: SheetLine.ChordsAndLyric,
    isActive: Boolean,
    transpose: Int,
    modifier: Modifier = Modifier,
) {
    val segments = remember(line, transpose) { sheetLineSegments(line, transpose) }
    val hasChords = segments.any { it.chord != null }
    val hasText = segments.any { it.text.isNotEmpty() }
    // Built once per line: a style copy per segment per recomposition
    // was allocation in the sheet's hottest path for no reason.
    val typography = MaterialTheme.typography
    val chordStyle = remember(typography) {
        typography.bodyLarge.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
    }
    val lyricStyle = remember(typography) {
        typography.bodyLarge.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
        )
    }
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (isActive) Color.White.copy(alpha = 0.09f)
                else Color.Transparent,
                shape = RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (segment in segments) {
            Column {
                if (hasChords) {
                    Text(
                        text = segment.chord ?: " ",
                        style = chordStyle,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (hasText) {
                    Text(
                        text = segment.text.ifEmpty { " " },
                        style = lyricStyle,
                        color = Color.White.copy(alpha = if (isActive) 1f else 0.9f),
                    )
                }
            }
        }
    }
}
