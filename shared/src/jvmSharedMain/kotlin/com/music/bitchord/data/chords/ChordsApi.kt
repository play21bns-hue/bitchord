package com.music.bitchord.data.chords

import com.music.bitchord.data.Http
import com.music.bitchord.data.lyrics.artistForLyricsSearch
import com.music.bitchord.data.lyrics.forLyricsSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Where the player gets its chords: Free Chord Book, free and key-less.
 *
 * The search is by artist, and the title is matched on this side — asking
 * the API for a title misses as often as it hits, while the artist's whole
 * catalogue comes back in one call. Only `chord` sheets are taken: the same
 * search also returns `tab` sheets, which are fret numbers, not chords.
 *
 * Two calls per track at most: one search, one sheet. Answers are kept
 * against the video id for the session, so a track asked about twice pays for
 * this once — and a miss stays a miss until the reader asks for a retry.
 */
object ChordsRepository {

    /**
     * A sheet, the tab it came from, and whether it is kept on disk —
     * carried by the load so the screen never stats the disk on the main
     * thread to answer "saved for offline?".
     */
    data class Result(val sheet: ChordSheet, val tabId: Int, val onDisk: Boolean = false)

    private const val SEARCH_BASE = "https://www.free-chords.com/api/v1/search/"
    private const val SONG_BASE = "https://www.free-chords.com/api/v1/songs/"
    private const val CHORDS_AGENT = "BitChord (https://github.com/bitchord)"

    private const val CHORDS_TIMEOUT_SECONDS = 6L

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        // Derived from the shared client, so the connection pool and DNS stay
        // common — only the deadline differs, as in [LyricsHttp].
        Http.client.newBuilder()
            .callTimeout(CHORDS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    private val cache = ConcurrentHashMap<String, Result>()
    // A miss is remembered too, so a track with no sheet is not asked about
    // again on every visit — a plain map cannot hold it, because
    // ConcurrentHashMap refuses null values and storing one would throw.
    private val misses = ConcurrentHashMap.newKeySet<String>()

    /**
     * Where fetched sheets are kept on disk, so the chords open without
     * internet the second time. The app sets this once at startup to a
     * private files dir; null means memory-only, as before. The raw sheet
     * text is stored, not the parsed lines — re-parsing on read keeps one
     * source of truth for the sheet format.
     */
    var diskCacheDir: File? = null

    /**
     * The chord sheet for a track, or null when Free Chord Book has no chord
     * sheet for it. Never invents one: a null is the panel saying so, not a
     * guess at the chords.
     */
    suspend fun chordsFor(
        videoId: String,
        title: String,
        artist: String,
        forceRefresh: Boolean = false,
    ): Result? {
        if (!forceRefresh) {
            cache[videoId]?.let { return it }
            if (videoId in misses) return null
        }
        // The disk read, the network lookup and the disk write all run on
        // IO: the caller is a composition effect on the main thread, and
        // reading, decoding and re-parsing a sheet there hitched the very
        // screen the reader had just opened.
        val found = withContext(Dispatchers.IO) {
            if (!forceRefresh) readDisk(videoId)?.let { return@withContext it }
            val lookup = lookup(title, artist) ?: return@withContext null
            val written = writeDisk(videoId, lookup.result, lookup.content)
            lookup.result.copy(onDisk = written)
        }
        if (found != null) {
            misses.remove(videoId)
            cache[videoId] = found
        } else {
            misses.add(videoId)
        }
        return found
    }

    /** A sheet kept on disk, keyed by video id. Null when there is none or it does not parse. */
    private fun readDisk(videoId: String): Result? {
        val dir = diskCacheDir ?: return null
        val file = File(dir, diskName(videoId))
        val body = runCatching { file.readText() }.getOrNull() ?: return null
        val cached = runCatching { json.decodeFromString<CachedSheet>(body) }.getOrNull()
            ?: return null
        if (cached.content.isBlank()) return null
        val lines = parseChordContent(cached.content)
        val parsed = ChordSheet(
            title = cached.title,
            artist = cached.artist,
            sourceUrl = cached.sourceUrl,
            lines = lines,
            fingerings = extractSheetFingerings(lines),
        )
        // A sheet stored before the capo fix still comes back in tune:
        // the raw text is the source of truth, so the capo is read off
        // it again here instead of trusting a stored flag.
        val capo = detectCapo(cached.content)
        val sheet = if (capo > 0) transposeSheet(parsed, capo) else parsed
        return Result(sheet = sheet, tabId = cached.tabId, onDisk = true)
    }

    /**
     * Keeps a fetched sheet on disk for the next visit without internet.
     * True when it landed; failures are silent and simply mean the sheet
     * is not saved for offline.
     */
    private fun writeDisk(videoId: String, result: Result, content: String): Boolean {
        val dir = diskCacheDir ?: return false
        return runCatching {
            dir.mkdirs()
            File(dir, diskName(videoId)).writeText(
                json.encodeToString(
                    CachedSheet(
                        title = result.sheet.title,
                        artist = result.sheet.artist,
                        sourceUrl = result.sheet.sourceUrl,
                        tabId = result.tabId,
                        content = content,
                    ),
                ),
            )
            true
        }.getOrDefault(false)
    }

    private fun diskName(videoId: String): String =
        videoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.takeIf { it.isNotEmpty() }
            ?.plus(".json") ?: "sheet.json"

    /**
     * A sheet lookup: the result, the raw sheet text it was parsed from,
     * and the capo the sheet was written for (0 when it is already in
     * real pitch). The raw text is what goes on disk; the capo is
     * re-applied when the cached sheet is read back.
     */
    private data class Lookup(val result: Result, val content: String, val capo: Int)

    /** A fetched sheet that has chords, and the capo it was written for. */
    private data class CapoSheet(
        val sheet: ChordSheet,
        val content: String,
        val capo: Int,
        val tabId: Int,
        val rating: Double,
    )

    private sealed interface Pick {
        data class Found(val result: Result, val content: String) : Pick
        data class Capo(val capo: CapoSheet) : Pick
        data object None : Pick
    }

    private fun lookup(title: String, artist: String): Lookup? {
        val want = normalizeForMatch(title.forLyricsSearch())
        if (want.isBlank()) return null
        val wantArtist = normalizeTitle(artist.artistForLyricsSearch())
        val cleanTitle = cleanTitlePackaging(title.forLyricsSearch())

        // The artist search first: the catalogue as the API files it.
        val artistHits = rankedHits(
            search(artist.artistForLyricsSearch()),
            want, wantArtist, requireArtist = false,
        )
        var bestCapo: CapoSheet? = null
        when (val pick = pickSheet(artistHits, 3)) {
            is Pick.Found -> return Lookup(pick.result, pick.content, 0)
            is Pick.Capo -> bestCapo = pick.capo
            is Pick.None -> Unit
        }

        // No sheet without a capo yet. The artist search only returns
        // ten rows, so a song it capped out — or a no-capo tab it
        // missed — is found by title instead.
        if (cleanTitle.isNotBlank()) {
            val titleHits = rankedHits(
                search(cleanTitle),
                want, wantArtist, requireArtist = true,
            )
            when (val pick = pickSheet(titleHits, 3)) {
                is Pick.Found -> return Lookup(pick.result, pick.content, 0)
                is Pick.Capo -> {
                    if (bestCapo == null || pick.capo.rating > bestCapo.rating) {
                        bestCapo = pick.capo
                    }
                }
                is Pick.None -> Unit
            }
        }

        // Every sheet found was written for a capo: transpose the
        // best-rated one up to real pitch, so what shows is what sounds.
        val capo = bestCapo ?: return null
        return Lookup(
            result = Result(
                sheet = transposeSheet(capo.sheet, capo.capo),
                tabId = capo.tabId,
            ),
            content = capo.content,
            capo = capo.capo,
        )
    }

    /** One search call: the hits, or an empty list for any failure. */
    private fun search(query: String): List<SearchHit> {
        val body = chordsGet("$SEARCH_BASE?q=${URLEncoder.encode(query, "UTF-8")}")
            ?: return emptyList()
        return runCatching { json.decodeFromString<SearchResponse>(body) }.getOrNull()
            ?.results ?: emptyList()
    }

    /**
     * The hits for a title, best first: an exact match first, then a
     * title that contains the one asked for (or the other way round —
     * "Ciudad de la Furia" is filed as "En La Ciudad De La Furia").
     * Within each tier the best rated wins, with popularity breaking
     * the tie. A title search also has to match the artist, or a
     * same-named song by someone else would win. Both `chord` and
     * `tab` sheets count — a tab whose sheet actually has chords is
     * a chord sheet the catalogue mislabelled.
     */
    private fun rankedHits(
        candidates: List<SearchHit>,
        want: String,
        wantArtist: String,
        requireArtist: Boolean,
    ): List<SearchHit> {
        val byTitle = candidates
            .filter { it.content_type == "chord" || it.content_type == "tab" }
            .filter { hit ->
                val name = normalizeForMatch(hit.song)
                name == want || name.contains(want) || want.contains(name)
            }
        val filtered = if (requireArtist) {
            byTitle.filter { hit ->
                val a = normalizeTitle(hit.artist)
                a.isNotBlank() &&
                    (a == wantArtist || a.contains(wantArtist) || wantArtist.contains(a))
            }
        } else byTitle
        val exact = filtered.filter { normalizeForMatch(it.song) == want }
        val loose = filtered.filter { normalizeForMatch(it.song) != want }
        val byRating = compareByDescending<SearchHit> { it.rating }.thenByDescending { it.pop }
        return exact.sortedWith(byRating) + loose.sortedWith(byRating)
    }

    /**
     * The best sheet among the hits: fetch them in order, keep the
     * first one that actually has chords and was written without a
     * capo. A capo sheet is only a fallback — the best-rated one is
     * remembered, so the caller can transpose it when nothing better
     * turns up.
     */
    private fun pickSheet(hits: List<SearchHit>, limit: Int): Pick {
        var bestCapo: CapoSheet? = null
        for (hit in hits.take(limit)) {
            val fetched = fetchSheet(hit) ?: continue
            val (sheet, content) = fetched
            if (!sheetHasChords(sheet)) continue
            val capo = detectCapo(content)
            if (capo == 0) return Pick.Found(Result(sheet, hit.tab_id), content)
            val candidate = CapoSheet(sheet, content, capo, hit.tab_id, hit.rating)
            if (bestCapo == null || candidate.rating > bestCapo.rating) bestCapo = candidate
        }
        return bestCapo?.let { Pick.Capo(it) } ?: Pick.None
    }

    /** One sheet, fetched and parsed — or null for any failure. */
    private fun fetchSheet(hit: SearchHit): Pair<ChordSheet, String>? {
        val sheetUrl = hit.api_url.takeIf { it.isNotBlank() }
            ?: "$SONG_BASE${hit.tab_id}/?type=chord"
        val sheetBody = chordsGet(sheetUrl) ?: return null
        val sheet = runCatching { json.decodeFromString<SheetResponse>(sheetBody) }.getOrNull()
            ?: return null
        if (sheet.content.isBlank()) return null
        val lines = parseChordContent(sheet.content)
        return ChordSheet(
            title = sheet.song,
            artist = sheet.artist,
            sourceUrl = sheet.url,
            lines = lines,
            fingerings = extractSheetFingerings(lines),
        ) to sheet.content
    }

    /** True when the parsed sheet has at least one chord to show. */
    private fun sheetHasChords(sheet: ChordSheet): Boolean =
        sheet.lines.any { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.isNotEmpty() == true
        }

    /**
     * The capo a sheet was written for, from its own head ("Capo 2 for
     * the original") — 0 when it is already in real pitch. Only the
     * first lines are read, so a "capo" mentioned in a lyric further
     * down cannot misfire. The first number wins: it is the one for
     * the original recording.
     */
    internal fun detectCapo(content: String): Int {
        val head = content.lineSequence().take(5).joinToString("\n").take(500)
        return CAPO.find(head)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private val CAPO = Regex("""\bcapo\s+(\d+)\b""", RegexOption.IGNORE_CASE)

    /**
     * A title without its packaging, for searching and matching: the
     * catalogue files the song bare, and an upload's brackets name the
     * edition, not a different song — "(Remasterizado 2007)",
     * "(Remastered)", "(Me Verás Volver Gira 2007)". Asking with them
     * misses: En Remolinos with its tour bracket returns nothing,
     * without it two sheets. A " - Remaster..." suffix comes off too.
     */
    internal fun cleanTitlePackaging(title: String): String {
        val stripped = ANY_PAREN.replace(title, " ")
            .let { REMASTER_SUFFIX.replace(it, " ") }
        return stripped.replace(Regex("""\s+"""), " ").trim().ifBlank { title.trim() }
    }

    private val ANY_PAREN =
        Regex("""\s*[(\[][^)\]]*[)\]]""")
    private val REMASTER_SUFFIX = Regex("""\s*[-–—]\s*remaster.*$""", RegexOption.IGNORE_CASE)

    /** A title as the catalogue spells it, packaging off. */
    internal fun normalizeForMatch(title: String): String = normalizeTitle(cleanTitlePackaging(title))

    /**
     * A title as the catalogue spells it: lowercased, accents off, punctuation
     * to spaces. "Té Para Tres" and the filed "Te Para Tres" are the same
     * title this way.
     */
    internal fun normalizeTitle(title: String): String {
        val noDiacritics = Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
        return noDiacritics.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    /** Body of a successful GET, or null for any failure at all. */
    private fun chordsGet(url: String): String? = runCatching {
        val request = Request.Builder().url(url)
            .header("User-Agent", CHORDS_AGENT)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }.getOrNull()
}

@Serializable
private data class SearchResponse(
    val count: Int = 0,
    val results: List<SearchHit> = emptyList(),
)

@Serializable
private data class SearchHit(
    val tab_id: Int = 0,
    val song: String = "",
    val artist: String = "",
    val content_type: String = "",
    val rating: Double = 0.0,
    val pop: Int = 0,
    val api_url: String = "",
)

/** One sheet as kept on disk: the raw text plus its identity, re-parsed on read. */
@Serializable
private data class CachedSheet(
    val title: String = "",
    val artist: String = "",
    val sourceUrl: String = "",
    val tabId: Int = 0,
    val content: String = "",
)

@Serializable
private data class SheetResponse(
    val tab_id: Int = 0,
    val song: String = "",
    val artist: String = "",
    val content_type: String = "",
    val url: String = "",
    val content: String = "",
)
