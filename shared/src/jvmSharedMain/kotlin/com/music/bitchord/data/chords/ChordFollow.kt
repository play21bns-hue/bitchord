package com.music.bitchord.data.chords

import com.music.bitchord.data.lyrics.LyricLine

/**
 * Following the song in the chord sheet, the way Chordify does — minus the
 * part Chordify does on its servers.
 *
 * Exact per-chord sync needs the audio analysed to know in which second each
 * chord sounds, and a chord sheet carries no timings at all. What the app
 * already has is the synced lyrics: every sung line with the millisecond it
 * starts at. So the sheet follows the song through its own lyric lines: each
 * sheet line is matched to the synced line saying the same words, and the
 * sheet line whose time has come is the one playing.
 *
 * The match is by words, not by position: a sheet and the synced lyrics
 * rarely number their lines the same way (the sheet has section headers,
 * chord-only interludes and blank lines between verses), so the match walks
 * both in order and pairs lines that say the same thing. Repeated lines — a
 * chorus sung twice — pair in order, first occurrence with first.
 *
 * Two passes, because one greedy pass used to poison itself: a loose
 * containment match ("someday" inside some later line) jumped the search
 * past the lines the rest of the sheet needed, and every line after it
 * landed on the wrong time — the follow read a whole section out of place.
 * Exact matches go first and anchor the sheet; containment only fills the
 * gaps between two anchors, searching only the synced lines between them,
 * so a loose match can be wrong about its own line but never about the
 * rest of the song.
 */
fun matchSheetTimes(
    sheetLines: List<SheetLine>,
    lyricLines: List<LyricLine>,
): List<Long?> {
    // Normalized once, up front: the walk compares every candidate, and
    // normalizing inside the loop recompiled three regexes per comparison
    // on the thread that was trying to open practice.
    val lyricNorm = lyricLines.map { normalizeLyricLine(it.text) }
    // Sheet line index -> synced line index, for the lines that matched.
    val matched = HashMap<Int, Int>()

    // Pass one: exact words, in order. Earliest-match greedy pairs the most
    // lines a subsequence match can pair, and repeated lines pair first
    // with first.
    var searchFrom = 0
    for ((sheetIndex, line) in sheetLines.withIndex()) {
        val wanted = wantedWords(line) ?: continue
        for (i in searchFrom until lyricNorm.size) {
            if (lyricNorm[i] == wanted) {
                matched[sheetIndex] = i
                searchFrom = i + 1
                break
            }
        }
    }

    // Pass two: containment, for a sheet that splits or joins a sung line —
    // "un poco de miel" against "un poco de miel, un poco de miel" — but
    // only inside the gap between the exact anchors around it.
    val anchors = matched.entries.map { it.key to it.value }.sortedBy { it.first }
    var previousSheet = -1
    var previousLyric = -1
    for ((anchorSheet, anchorLyric) in anchors + (sheetLines.size to lyricLines.size)) {
        var gapSearchFrom = previousLyric + 1
        for (sheetIndex in previousSheet + 1 until anchorSheet) {
            val wanted = wantedWords(sheetLines[sheetIndex]) ?: continue
            for (i in gapSearchFrom until anchorLyric) {
                if (containsWords(lyricNorm[i], wanted)) {
                    matched[sheetIndex] = i
                    gapSearchFrom = i + 1
                    break
                }
            }
        }
        previousSheet = anchorSheet
        previousLyric = anchorLyric
    }

    return sheetLines.indices.map { sheetIndex ->
        matched[sheetIndex]?.let { lyricLines[it].timeMs }
    }
}

/** The words a sheet line can be matched by, or null when it has none. */
private fun wantedWords(line: SheetLine): String? {
    if (line !is SheetLine.ChordsAndLyric || line.lyric.isBlank()) return null
    // A line that is only a repeat marker — "(x2)" — normalizes to nothing,
    // and nothing must not match the synced line that is only "(oh oh)".
    return normalizeLyricLine(line.lyric).ifEmpty { null }
}

/**
 * Whether one line's words contain the other's, whole words only and long
 * enough to mean it: a short fragment ("oh oh", "someday") sits inside
 * half the lines of a song, and matching it is how the follow used to
 * jump sections. The shorter side also has to be a fair share of the
 * longer, or any long line would swallow any short one it mentions.
 */
private fun containsWords(candidate: String, wanted: String): Boolean {
    if (candidate.isEmpty() || wanted.isEmpty()) return false
    val shorter = minOf(candidate.length, wanted.length)
    val longer = maxOf(candidate.length, wanted.length)
    if (shorter < MIN_CONTAINMENT_CHARS) return false
    if (shorter.toDouble() / longer < MIN_CONTAINMENT_SHARE) return false
    return " $candidate ".contains(" $wanted ") || " $wanted ".contains(" $candidate ")
}

private const val MIN_CONTAINMENT_CHARS = 8
private const val MIN_CONTAINMENT_SHARE = 0.4

/**
 * The sheet line playing at [nowMs]: the last one with a time at or before
 * it. Lines with no time — headers and blanks — never become the active
 * one; the line before them stays active until the next timed line
 * arrives. Times are non-decreasing among the lines that have one (see
 * [followTimeline]), so the first future time ends the walk.
 */
fun activeSheetIndex(times: List<Long?>, nowMs: Long): Int? {
    var active: Int? = null
    for (i in times.indices) {
        val at = times[i] ?: continue
        if (at <= nowMs) active = i else break
    }
    return active
}

/**
 * When every line and every chord of the sheet sounds, estimated from the
 * sheet's own layout and the synced lines it matched — not from audio
 * analysis, which the app does not do.
 *
 * [lineStarts] runs parallel to the sheet's lines: when each line begins.
 * Matched lines begin at their synced time; the lines between two matched
 * ones — an interlude's chord run, a verse the synced lyrics spell
 * differently — share the tail of the window after the singing, in order,
 * so the highlight walks through them instead of holding the last sung
 * line. Intro lines before the first matched line share the run-up to it,
 * so the intro's chords light up while they play instead of the follow
 * starting cold at the first lyric. Headers and blanks have no start.
 *
 * [chordTimes] runs parallel to the sheet's flat chord list. Inside a
 * line, a chord sits over the syllable it belongs to: its column offset
 * in the chord row, against the lyric's length, says how far along the
 * line it falls, and the chords spread across the line's window in that
 * proportion. The window is the line as sung, not the whole gap to the
 * next line: a verse line followed by four bars of guitar used to spread
 * its chords across the riff too, and every change after the first landed
 * late, in the silence after the singing. The sung length is estimated
 * from the lyric's length, softened towards the gap when nothing follows
 * the line, so a slow-held line is not cut short either. A chord-only
 * line has no syllables to measure against and spreads its chords evenly
 * across its window.
 *
 * Both lists are non-decreasing where they have times, by construction —
 * the highlight walks rely on it. The old estimate handed untimed lines
 * the previous line's start time, which broke that order: an interlude's
 * chords all sat at the verse's first millisecond, later in the list than
 * the verse's own later chords, so once those sounded the walk landed on
 * the interlude's last chord and stayed there for the rest of the verse.
 *
 * With no matched line at all there is nothing to anchor to and every
 * time is null: the sheet shows with no highlight instead of guessing.
 */
data class FollowTimeline(
    val lineStarts: List<Long?>,
    val chordTimes: List<Long?>,
)

fun followTimeline(
    sheet: ChordSheet,
    followTimes: List<Long?>,
    durationMs: Long,
): FollowTimeline {
    val lines = sheet.lines
    val lineStarts = MutableList<Long?>(lines.size) { null }
    // Each chord line's window, filled in below; null for headers/blanks
    // and for outro lines when the song's length is unknown.
    val windows = MutableList<Pair<Long, Long>?>(lines.size) { null }

    // Anchor times, coerced non-decreasing: synced lyrics arrive in order,
    // but one out-of-order stamp must not run the follow backwards.
    val anchors = mutableListOf<Pair<Int, Long>>()
    var lastAnchor = Long.MIN_VALUE
    for (i in lines.indices) {
        val at = followTimes.getOrNull(i) ?: continue
        val coerced = maxOf(at, lastAnchor)
        lastAnchor = coerced
        anchors += i to coerced
    }
    if (anchors.isEmpty()) {
        val chordCount = lines.sumOf { (it as? SheetLine.ChordsAndLyric)?.chords?.size ?: 0 }
        return FollowTimeline(lineStarts, List(chordCount) { null })
    }

    fun chordLineIndices(from: Int, until: Int): List<Int> =
        (from until until).filter { lines[it] is SheetLine.ChordsAndLyric }

    // A run of untimed lines sharing [fromMs, untilMs) in equal slices.
    fun spreadRun(indices: List<Int>, fromMs: Long, untilMs: Long) {
        if (indices.isEmpty()) return
        val span = (untilMs - fromMs).coerceAtLeast(0L)
        indices.forEachIndexed { position, lineIndex ->
            val start = fromMs + span * position / indices.size
            val end = fromMs + span * (position + 1) / indices.size
            windows[lineIndex] = start to end
            lineStarts[lineIndex] = start
        }
    }

    // The intro: everything before the first sung line, from the top of
    // the song to where the singing starts.
    val (firstAnchorLine, firstAnchorMs) = anchors.first()
    spreadRun(chordLineIndices(0, firstAnchorLine), 0L, firstAnchorMs)

    for ((anchorPos, anchor) in anchors.withIndex()) {
        val (lineIndex, startMs) = anchor
        val line = lines[lineIndex] as SheetLine.ChordsAndLyric
        val next = anchors.getOrNull(anchorPos + 1)
        val gapEndMs = next?.second ?: durationMs
        val gapKnown = gapEndMs > startMs
        val gapMs = if (gapKnown) gapEndMs - startMs else 0L
        val untimedAfter = chordLineIndices(
            lineIndex + 1,
            next?.first ?: lines.size,
        )
        val sungMs = sungWindowMs(line, gapMs, gapKnown, untimedAfter.isNotEmpty())
        windows[lineIndex] = startMs to startMs + sungMs
        lineStarts[lineIndex] = startMs
        // The tail of the gap belongs to the untimed lines after this one.
        // After the last anchor with no known duration there is no tail to
        // share: those lines keep no time, and the highlight rests on the
        // last sung line instead of collapsing onto the outro's last chord.
        if (next != null || gapKnown) {
            spreadRun(untimedAfter, startMs + sungMs, maxOf(gapEndMs, startMs + sungMs))
        }
    }

    val chordTimes = mutableListOf<Long?>()
    var lastChordMs = Long.MIN_VALUE
    for ((lineIndex, line) in lines.withIndex()) {
        if (line !is SheetLine.ChordsAndLyric) continue
        val window = windows[lineIndex]
        for ((chordIndex, chordAt) in line.chords.withIndex()) {
            if (window == null) {
                chordTimes += null
                continue
            }
            val (startMs, endMs) = window
            val fraction = when {
                line.lyric.isNotEmpty() ->
                    (chordAt.offset.toDouble() / line.lyric.length.toDouble())
                        .coerceIn(0.0, MAX_CHORD_FRACTION)
                line.chords.size > 1 -> chordIndex.toDouble() / line.chords.size
                else -> 0.0
            }
            val at = startMs + (fraction * (endMs - startMs).coerceAtLeast(0L)).toLong()
            // Non-decreasing, whatever the estimates did: the highlight
            // walk stops at the first future chord and must not be lied to.
            val coerced = maxOf(at, lastChordMs)
            lastChordMs = coerced
            chordTimes += coerced
        }
    }
    return FollowTimeline(lineStarts, chordTimes)
}

/**
 * How long a matched line is sung for, inside the gap before the next
 * matched line. Estimated from the lyric's length at a generous singing
 * rate; when untimed lines follow, the estimate stands so the interlude
 * gets its tail, and when nothing follows, the window stretches towards
 * the gap so a held line keeps its chords. A chord-only line has no
 * syllables — its chords are the content and take the whole gap. With no
 * known gap (the last line and no duration) the estimate alone spreads
 * the chords, rather than collapsing them onto the line's first instant.
 */
private fun sungWindowMs(
    line: SheetLine.ChordsAndLyric,
    gapMs: Long,
    gapKnown: Boolean,
    untimedAfter: Boolean,
): Long {
    if (line.lyric.isBlank()) return gapMs
    val estimated = (line.lyric.length * MS_PER_CHAR)
        .coerceIn(MIN_SUNG_MS, MAX_SUNG_MS)
    if (!gapKnown) return estimated
    return if (untimedAfter) {
        minOf(gapMs, estimated)
    } else {
        minOf(gapMs, maxOf(estimated, (gapMs * GAP_SHARE).toLong()))
    }
}

/** A generous singing rate: held notes stretch a line well past its syllables. */
private const val MS_PER_CHAR = 120L
private const val MIN_SUNG_MS = 1_200L
private const val MAX_SUNG_MS = 9_000L

/** With nothing after a line, its window keeps at least this share of the gap. */
private const val GAP_SHARE = 0.65

/** The last chord of a line lands inside the line, not on the next one's doorstep. */
private const val MAX_CHORD_FRACTION = 0.95

/**
 * The chord sounding at [nowMs]: the last one with an estimated time at
 * or before it. Chords with no time — an outro past an unknown duration —
 * never become the sounding one.
 */
fun activeChordIndex(chordTimes: List<Long?>, nowMs: Long): Int? {
    var active: Int? = null
    for (i in chordTimes.indices) {
        val at = chordTimes[i] ?: continue
        if (at <= nowMs) active = i else break
    }
    return active
}

private val PARENTHETICAL = Regex("""\([^)]*\)""")
private val NON_WORD = Regex("""[^a-z0-9 ]""")
private val WHITESPACE = Regex("""\s+""")

/**
 * What two spellings of the same sung line reduce to: lowercased, accents
 * off, parentheticals such as `(x2)` dropped, punctuation and extra spaces
 * gone. A sheet that writes "Té para tres!" and synced lyrics that write
 * "te para tres" are the same line after this.
 */
fun normalizeLyricLine(text: String): String {
    val noParens = text.replace(PARENTHETICAL, " ")
    val folded = StringBuilder(noParens.length)
    for (ch in noParens) {
        folded.append(
            when (ch) {
                'á', 'à', 'ä', 'â', 'Á', 'À', 'Ä', 'Â' -> 'a'
                'é', 'è', 'ë', 'ê', 'É', 'È', 'Ë', 'Ê' -> 'e'
                'í', 'ì', 'ï', 'î', 'Í', 'Ì', 'Ï', 'Î' -> 'i'
                'ó', 'ò', 'ö', 'ô', 'Ó', 'Ò', 'Ö', 'Ô' -> 'o'
                'ú', 'ù', 'ü', 'û', 'Ú', 'Ù', 'Ü', 'Û' -> 'u'
                'ñ', 'Ñ' -> 'n'
                'ç', 'Ç' -> 'c'
                else -> ch
            },
        )
    }
    return folded.toString()
        .lowercase()
        .replace(NON_WORD, " ")
        .split(WHITESPACE)
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}
