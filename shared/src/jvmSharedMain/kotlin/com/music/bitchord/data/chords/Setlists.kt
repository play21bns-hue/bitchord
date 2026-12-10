package com.music.bitchord.data.chords

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Setlists: local lists of songs to practise or to play live, kept on
 * the phone and nowhere else.
 *
 * The model and every operation on it are pure and live here, next to
 * the other chord features; the phone's copy is [SetlistStore] in the
 * app module, which keeps the library in SharedPreferences — the same
 * mechanism the local playlists use (LocalPlaylistStore) — under
 * `bitchord_setlists` / `setlists_json`. A song is identified by its
 * video id, so the same track cannot sit twice in one list.
 */
@Serializable
data class SetlistSong(
    val videoId: String,
    val title: String,
    val artist: String,
)

@Serializable
data class Setlist(
    val id: String,
    val name: String,
    val songs: List<SetlistSong> = emptyList(),
)

@Serializable
data class SetlistLibrary(val setlists: List<Setlist> = emptyList()) {
    fun get(id: String): Setlist? = setlists.firstOrNull { it.id == id }
}

private val setlistJson = Json { ignoreUnknownKeys = true }

/** The library as one JSON string, for storage. */
fun encodeSetlistLibrary(library: SetlistLibrary): String =
    setlistJson.encodeToString(library)

/**
 * The library back from storage. A corrupted or foreign string is not
 * worth crashing over: it reads as an empty library, the way the local
 * playlists treat a bad read.
 */
fun decodeSetlistLibrary(raw: String?): SetlistLibrary {
    if (raw.isNullOrBlank()) return SetlistLibrary()
    return runCatching { setlistJson.decodeFromString<SetlistLibrary>(raw) }
        .getOrDefault(SetlistLibrary())
}

/** A new empty list with a unique id. The name is kept as typed. */
fun createSetlist(library: SetlistLibrary, name: String, id: String): SetlistLibrary {
    if (name.isBlank()) return library
    return library.copy(setlists = library.setlists + Setlist(id, name.trim()))
}

/** Renames a list; a blank name or an unknown id changes nothing. */
fun renameSetlist(library: SetlistLibrary, id: String, name: String): SetlistLibrary {
    if (name.isBlank()) return library
    return library.copy(
        setlists = library.setlists.map {
            if (it.id == id) it.copy(name = name.trim()) else it
        },
    )
}

/** Deletes a list; an unknown id changes nothing. */
fun deleteSetlist(library: SetlistLibrary, id: String): SetlistLibrary =
    library.copy(setlists = library.setlists.filterNot { it.id == id })

/**
 * Adds a song to a list. A song already in the list stays where it is —
 * adding it again is a no-op, not a duplicate — and an unknown list
 * changes nothing.
 */
fun addSongToSetlist(library: SetlistLibrary, id: String, song: SetlistSong): SetlistLibrary =
    library.copy(
        setlists = library.setlists.map {
            if (it.id == id && it.songs.none { s -> s.videoId == song.videoId }) {
                it.copy(songs = it.songs + song)
            } else {
                it
            }
        },
    )

/** Removes a song from a list; an unknown list or song changes nothing. */
fun removeSongFromSetlist(library: SetlistLibrary, id: String, videoId: String): SetlistLibrary =
    library.copy(
        setlists = library.setlists.map {
            if (it.id == id) it.copy(songs = it.songs.filterNot { s -> s.videoId == videoId })
            else it
        },
    )

/**
 * Moves a song inside a list, for the live order. An out-of-range index
 * on either side changes nothing.
 */
fun moveSongInSetlist(library: SetlistLibrary, id: String, fromIndex: Int, toIndex: Int): SetlistLibrary =
    library.copy(
        setlists = library.setlists.map { list ->
            if (list.id != id) return@map list
            if (fromIndex !in list.songs.indices || toIndex !in list.songs.indices) return@map list
            if (fromIndex == toIndex) return@map list
            val songs = list.songs.toMutableList()
            val song = songs.removeAt(fromIndex)
            songs.add(toIndex, song)
            list.copy(songs = songs)
        },
    )
