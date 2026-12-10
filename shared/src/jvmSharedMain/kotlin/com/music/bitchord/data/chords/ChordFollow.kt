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
