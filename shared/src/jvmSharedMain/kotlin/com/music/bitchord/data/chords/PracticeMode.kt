package com.music.bitchord.data.chords

/**
 * Practice mode: repeat one section of the song in a loop, at a slower
 * speed, until the hands know it.
 *
 * The speed the song actually plays at is the player's own: the app
 * already has one (AppSettings.playbackSpeed, applied to the ExoPlayer
 * through the crossfade controller), so practice mode only decides which
 * speed to ask for — 0.5×, 0.75× or 1× — and the player host applies it
 * through the `onPracticeRate` callback. The loop is the same idea: this
 * file decides *when* to jump back, the player does the seeking.
 *
 * A section is a slice of the sheet between two section headers — a
 * verse, a chorus — with its start and end taken from the follow times
 * (matchSheetTimes), so the section boundaries are where the song
 * actually sings them, not where the sheet happens to number its lines.
 */

/** The speeds practice mode offers: half, three quarters, full. */
enum class PracticeRate(val factor: Float, val label: String) {
    HALF(0.5f, "0.5×"),
    THREE_QUARTERS(0.75f, "0.75×"),
    FULL(1f, "1×"),
}

/** One slice of the song to practise: a section header and its span. */
data class PracticeSection(
    /** The header as the sheet wrote it ("Estribillo", "Verso 2"). */
    val title: String,
    /** Where the section starts, in milliseconds into the track. */
    val startMs: Long,
    /** Where it ends; the end of the track when it is the last section. */
    val endMs: Long,
)

/**
 * The sections of a sheet, from its headers and the times the follow
 * matched to its lines.
 *
 * A header's start is the first timed line at or after it — a header
 * with no sung line after it (an outro the lyrics never reach) gets no
 * section. A section ends where the next one starts; the last one runs
 * to [durationMs]. Empty when the sheet has no headers, or when nothing
 * matched — without times there is nothing to loop over.
 */
fun practiceSections(
    sheetLines: List<SheetLine>,
    followTimes: List<Long?>,
    durationMs: Long,
): List<PracticeSection> {
    if (durationMs <= 0L) return emptyList()
    val headers = sheetLines.mapIndexedNotNull { index, line ->
        if (line is SheetLine.Header) index to line.text else null
    }
    if (headers.isEmpty()) return emptyList()
    val starts = headers.map { (headerIndex, _) ->
        // The first timed line from the header on: the header itself has
        // no time, and the chords-only interlude under it may not either.
        followTimes.drop(headerIndex).firstOrNull { it != null }
    }
    val sections = mutableListOf<PracticeSection>()
    for (i in headers.indices) {
        val start = starts[i] ?: continue
        val end = starts.drop(i + 1).firstOrNull { it != null } ?: durationMs
        if (end > start) {
            sections += PracticeSection(headers[i].second, start, end)
        }
    }
    return sections
}

/** What practice mode is doing right now. */
data class PracticeState(
    /** The section being repeated, or null when no section is picked. */
    val section: PracticeSection? = null,
    /** Whether the section repeats when it ends. */
    val loop: Boolean = false,
    /** The speed the song plays at while practising. */
    val rate: PracticeRate = PracticeRate.FULL,
) {
    val active: Boolean get() = section != null
}

/**
 * Where the playhead should jump to, or null to leave it alone.
 *
 * When the loop is on and the playhead has reached the end of the
 * section, it goes back to the section's start. A playhead before the
 * section (a seek elsewhere, a restart) is left alone — the loop only
 * ever pulls the song back, never pushes it forward.
 */
fun loopBackTarget(state: PracticeState, positionMs: Long): Long? {
    val section = state.section ?: return null
    if (!state.loop) return null
    return if (positionMs >= section.endMs) section.startMs else null
}
