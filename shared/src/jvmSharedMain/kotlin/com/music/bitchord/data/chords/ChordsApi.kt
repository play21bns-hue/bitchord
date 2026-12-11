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

    /** A sheet and the tab it came from. */
    data class Result(val sheet: ChordSheet, val tabId: Int)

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
            readDisk(videoId)?.let {
                cache[videoId] = it
                return it
            }
        }
        val found = withContext(Dispatchers.IO) { lookup(title, artist) }
        if (found != null) {
            misses.remove(videoId)
            cache[videoId] = found.first
            writeDisk(videoId, found.first, found.second)
        } else {
            misses.add(videoId)
        }
        return found?.first
    }

    /** True when this track's sheet is kept on disk and opens without internet. */
    fun isCachedOnDisk(videoId: String): Boolean {
        val dir = diskCacheDir ?: return false
        return File(dir, diskName(videoId)).exists()
    }

    /** A sheet kept on disk, keyed by video id. Null when there is none or it does not parse. */
    private fun readDisk(videoId: String): Result? {
        val dir = diskCacheDir ?: return null
        val file = File(dir, diskName(videoId))
        val body = runCatching { file.readText() }.getOrNull() ?: return null
        val cached = runCatching { json.decodeFromString<CachedSheet>(body) }.getOrNull()
            ?: return null
        if (cached.content.isBlank()) return null
        return Result(
            sheet = ChordSheet(
                title = cached.title,
                artist = cached.artist,
                sourceUrl = cached.sourceUrl,
                lines = parseChordContent(cached.content),
            ),
            tabId = cached.tabId,
        )
    }

    /** Keeps a fetched sheet on disk for the next visit without internet. Failures are silent. */
    private fun writeDisk(videoId: String, result: Result, content: String) {
        val dir = diskCacheDir ?: return
        runCatching {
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
        }
    }

    private fun diskName(videoId: String): String =
        videoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.takeIf { it.isNotEmpty() }
            ?.plus(".json") ?: "sheet.json"

    private fun lookup(title: String, artist: String): Pair<Result, String>? {
        val searchArtist = artist.artistForLyricsSearch()
        val body = chordsGet("$SEARCH_BASE?q=${URLEncoder.encode(searchArtist, "UTF-8")}")
            ?: return null
        val response = runCatching { json.decodeFromString<SearchResponse>(body) }.getOrNull()
            ?: return null
        val want = normalizeTitle(title.forLyricsSearch())
        if (want.isBlank()) return null
        val chordsOnly = response.results.filter { it.content_type == "chord" }
        val hit = bestHit(chordsOnly, want) ?: return null
        val sheetUrl = hit.api_url.takeIf { it.isNotBlank() }
            ?: "$SONG_BASE${hit.tab_id}/?type=chord"
        val sheetBody = chordsGet(sheetUrl) ?: return null
        val sheet = runCatching { json.decodeFromString<SheetResponse>(sheetBody) }.getOrNull()
            ?: return null
        if (sheet.content.isBlank()) return null
        return Result(
            sheet = ChordSheet(
                title = sheet.song,
                artist = sheet.artist,
                sourceUrl = sheet.url,
                lines = parseChordContent(sheet.content),
            ),
            tabId = hit.tab_id,
        ) to sheet.content
    }

    /**
     * The best sheet for a title: an exact match first, then a title that
     * contains the one asked for (or the other way round — "Ciudad de la
     * Furia" is filed as "En La Ciudad De La Furia"). Among same-title
     * sheets the best rated wins, with popularity breaking the tie.
     */
    private fun bestHit(candidates: List<SearchHit>, want: String): SearchHit? {
        val exact = candidates.filter { normalizeTitle(it.song) == want }
        if (exact.isNotEmpty()) return exact.maxWithOrNull(RANKING)
        val loose = candidates.filter {
            val name = normalizeTitle(it.song)
            name.contains(want) || want.contains(name)
        }
        if (loose.isNotEmpty()) return loose.maxWithOrNull(RANKING)
        return null
    }

    private val RANKING = compareBy<SearchHit>({ it.rating }, { it.pop })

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
