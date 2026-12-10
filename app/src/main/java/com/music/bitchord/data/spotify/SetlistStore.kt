package com.music.bitchord.data.spotify

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.chords.Setlist
import com.music.bitchord.data.chords.SetlistLibrary
import com.music.bitchord.data.chords.SetlistSong
import com.music.bitchord.data.chords.addSongToSetlist
import com.music.bitchord.data.chords.createSetlist
import com.music.bitchord.data.chords.decodeSetlistLibrary
import com.music.bitchord.data.chords.deleteSetlist
import com.music.bitchord.data.chords.encodeSetlistLibrary
import com.music.bitchord.data.chords.moveSongInSetlist
import com.music.bitchord.data.chords.removeSongFromSetlist
import com.music.bitchord.data.chords.renameSetlist
import com.music.bitchord.ui.player.SetlistHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * The phone's copy of the setlists, kept the same way the local
 * playlists are kept (see [LocalPlaylistStore]): one SharedPreferences
 * file, one JSON string in it.
 *
 * Stored in SharedPreferences `bitchord_setlists`, key `setlists_json`.
 * The list operations themselves are pure and live in
 * `com.music.bitchord.data.chords`; this object only owns the stored
 * copy and hands the UI a flow of it. Initialised from
 * `AppSettings.init`, next to the local playlists.
 */
object SetlistStore {
    private const val PREF_NAME = "bitchord_setlists"
    private const val KEY_SETLISTS = "setlists_json"

    private lateinit var prefs: SharedPreferences

    private val _library = MutableStateFlow(SetlistLibrary())
    val library = _library.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _library.value = decodeSetlistLibrary(prefs.getString(KEY_SETLISTS, null))
    }

    private fun persist(library: SetlistLibrary) {
        _library.value = library
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SETLISTS, encodeSetlistLibrary(library)).apply()
        }
    }

    fun create(name: String): Setlist? {
        if (name.isBlank()) return null
        val id = "setlist_" + UUID.randomUUID().toString()
        val updated = createSetlist(_library.value, name, id)
        persist(updated)
        return updated.get(id)
    }

    fun rename(id: String, name: String) {
        persist(renameSetlist(_library.value, id, name))
    }

    fun delete(id: String) {
        persist(deleteSetlist(_library.value, id))
    }

    fun addSong(id: String, song: SetlistSong) {
        persist(addSongToSetlist(_library.value, id, song))
    }

    fun removeSong(id: String, videoId: String) {
        persist(removeSongFromSetlist(_library.value, id, videoId))
    }

    fun moveSong(id: String, fromIndex: Int, toIndex: Int) {
        persist(moveSongInSetlist(_library.value, id, fromIndex, toIndex))
    }
}

/**
 * The bridge the player UI talks to: [SetlistStore], behind the
 * interface the shared UI defines so it never imports the app module.
 */
object SetlistStoreHost : SetlistHost {
    override val library = SetlistStore.library

    override fun create(name: String) {
        SetlistStore.create(name)
    }

    override fun rename(id: String, name: String) {
        SetlistStore.rename(id, name)
    }

    override fun delete(id: String) {
        SetlistStore.delete(id)
    }

    override fun addSong(id: String, song: SetlistSong) {
        SetlistStore.addSong(id, song)
    }

    override fun removeSong(id: String, videoId: String) {
        SetlistStore.removeSong(id, videoId)
    }

    override fun moveSong(id: String, fromIndex: Int, toIndex: Int) {
        SetlistStore.moveSong(id, fromIndex, toIndex)
    }
}
