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
 */
fun matchSheetTimes(
    sheetLines: List<SheetLine>,
    lyricLines: List<LyricLine>,
): List<Long?> {
    val out = mutableListOf<Long?>()
    var searchFrom = 0
    for (line in sheetLines) {
        if (line !is SheetLine.ChordsAndLyric || line.lyric.isBlank()) {
            out += null
            continue
        }
        val wanted = normalizeLyricLine(line.lyric)
        var found: Int? = null
        // Exact first: the same words, in order, from where the last match ended.
        for (i in searchFrom until lyricLines.size) {
            if (normalizeLyricLine(lyricLines[i].text) == wanted) {
                found = i
                break
            }
        }
        // Then containment, for a sheet that splits or joins a sung line:
        // "un poco de miel" against "un poco de miel, un poco de miel".
        if (found == null) {
            for (i in searchFrom until lyricLines.size) {
                val candidate = normalizeLyricLine(lyricLines[i].text)
                if (candidate.isNotEmpty() && wanted.isNotEmpty() &&
                    (candidate.contains(wanted) || wanted.contains(candidate))
                ) {
                    found = i
                    break
                }
            }
        }
        if (found != null) {
            out += lyricLines[found].timeMs
            searchFrom = found + 1
        } else {
            out += null
        }
    }
    return out
}

/**
 * The sheet line playing at [nowMs]: the last one with a time at or before
 * it. Lines with no time — headers, blanks, chord-only interludes — never
 * become the active one; the lyric line before them stays active until the
 * next timed line arrives.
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
 * When each chord of the sheet sounds, estimated from the sheet's own
 * layout — not from audio analysis, which the app does not do.
 *
 * A sheet line only knows when its lyric starts (matched to the synced
 * lyrics). Inside a line, a chord sits over the syllable it belongs to:
 * its column offset in the chord row, against the lyric's length, says
 * how far along the line it falls. So the chords of a timed line are
 * spread across that line's window — from its start to the next timed
 * line, or the end of the song — in proportion to their offsets. A
 * chord-only line, with no lyric to measure against, spreads its chords
 * evenly instead. Chords on an untimed line keep the previous timed
 * line's time: the line before them is still the one playing, the same
 * as the line-level follow already did.
 *
 * This is an estimate, and it reads as one: a chord can only land
 * exactly where its syllable is sung if the singer holds the line's
 * rhythm evenly. But it is the sheet's own information, and it puts the
 * chord change inside the line where it belongs instead of holding the
 * line's first chord until the next line starts — which is why the
 * follow used to read a chord late for most of a line.
 *
 * The result runs parallel to the sheet's flat chord list, in order:
 * every chord of every [SheetLine.ChordsAndLyric], headers and blanks
 * skipped. A chord with no time — before the first timed line — is null.
 */
fun chordFollowTimes(
    sheet: ChordSheet,
    followTimes: List<Long?>,
    durationMs: Long,
): List<Long?> {
    val out = mutableListOf<Long?>()
    // The next timed line after each index, so a line knows where its
    // window ends.
    val nextTimedAfter = LongArray(followTimes.size) { -1L }
    var next = -1L
    for (i in followTimes.indices.reversed()) {
        nextTimedAfter[i] = next
        if (followTimes[i] != null) next = followTimes[i]!!
    }
    var lastTimed: Long? = null
    for ((lineIndex, line) in sheet.lines.withIndex()) {
        if (line !is SheetLine.ChordsAndLyric) continue
        val start = followTimes.getOrNull(lineIndex)
        if (start != null) lastTimed = start
        for ((chordIndex, chordAt) in line.chords.withIndex()) {
            if (start == null) {
                out += lastTimed
                continue
            }
            val end = nextTimedAfter[lineIndex].takeIf { it > start }
                ?: durationMs.takeIf { it > start }
                ?: start
            val window = (end - start).coerceAtLeast(0L)
            val fraction = if (line.lyric.isNotEmpty()) {
                (chordAt.offset.toDouble() / line.lyric.length.toDouble())
                    .coerceIn(0.0, 0.95)
            } else if (line.chords.size > 1) {
                chordIndex.toDouble() / line.chords.size.toDouble()
            } else {
                0.0
            }
            out += start + (fraction * window).toLong()
        }
    }
    return out
}

/**
 * The chord sounding at [nowMs]: the last one with an estimated time at
 * or before it. Chords with no time — before the first timed line —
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

/**
 * What two spellings of the same sung line reduce to: lowercased, accents
 * off, parentheticals such as `(x2)` dropped, punctuation and extra spaces
 * gone. A sheet that writes "Té para tres!" and synced lyrics that write
 * "te para tres" are the same line after this.
 */
fun normalizeLyricLine(text: String): String {
    val noParens = text.replace(Regex("""\([^)]*\)"""), " ")
    val folded = StringBuilder(noParens.length)
    for (ch in noParens) {
        folded.append(
            when (ch) {
                'á', 'à', 'ä', 'â' -> 'a'
                'é', 'è', 'ë', 'ê' -> 'e'
                'í', 'ì', 'ï', 'î' -> 'i'
                'ó', 'ò', 'ö', 'ô' -> 'o'
                'ú', 'ù', 'ü', 'û' -> 'u'
                'ñ' -> 'n'
                'ç' -> 'c'
                else -> ch
            },
        )
    }
    return folded.toString()
        .lowercase()
        .replace(Regex("""[^a-z0-9 ]"""), " ")
        .split(Regex("""\s+"""))
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}
