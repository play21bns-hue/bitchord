package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetlistsTest {

    private val songA = SetlistSong("vid-a", "De Música Ligera", "Soda Stereo")
    private val songB = SetlistSong("vid-b", "Té Para Tres", "Soda Stereo")
    private val songC = SetlistSong("vid-c", "Persiana Americana", "Soda Stereo")

    @Test
    fun `create rename and delete`() {
        var library = SetlistLibrary()
        library = createSetlist(library, "Ensayo viernes", "id-1")
        assertEquals(listOf("Ensayo viernes"), library.setlists.map { it.name })
        assertEquals(emptyList(), library.get("id-1")!!.songs)

        library = renameSetlist(library, "id-1", "  Vivo sábado ")
        assertEquals("Vivo sábado", library.get("id-1")!!.name)

        library = renameSetlist(library, "id-1", "   ")
        assertEquals("Vivo sábado", library.get("id-1")!!.name)

        library = deleteSetlist(library, "id-1")
        assertNull(library.get("id-1"))
        assertEquals(emptyList(), deleteSetlist(library, "no-existe").setlists)
    }

    @Test
    fun `a blank name creates nothing`() {
        val library = createSetlist(SetlistLibrary(), "   ", "id-1")
        assertEquals(emptyList(), library.setlists)
    }

    @Test
    fun `adding the same song twice keeps one copy in place`() {
        var library = createSetlist(SetlistLibrary(), "Ensayo", "id-1")
        library = addSongToSetlist(library, "id-1", songA)
        library = addSongToSetlist(library, "id-1", songB)
        library = addSongToSetlist(library, "id-1", songA)
        assertEquals(listOf(songA, songB), library.get("id-1")!!.songs)
    }

    @Test
    fun `remove and reorder`() {
        var library = createSetlist(SetlistLibrary(), "Vivo", "id-1")
        library = addSongToSetlist(library, "id-1", songA)
        library = addSongToSetlist(library, "id-1", songB)
        library = addSongToSetlist(library, "id-1", songC)

        library = moveSongInSetlist(library, "id-1", 0, 2)
        assertEquals(listOf(songB, songC, songA), library.get("id-1")!!.songs)

        library = moveSongInSetlist(library, "id-1", 5, 0)
        assertEquals(listOf(songB, songC, songA), library.get("id-1")!!.songs)

        library = removeSongFromSetlist(library, "id-1", "vid-c")
        assertEquals(listOf(songB, songA), library.get("id-1")!!.songs)
    }

    @Test
    fun `operations on an unknown list change nothing`() {
        val library = createSetlist(SetlistLibrary(), "Ensayo", "id-1")
        assertEquals(library, addSongToSetlist(library, "otra", songA))
        assertEquals(library, removeSongFromSetlist(library, "otra", "vid-a"))
        assertEquals(library, moveSongInSetlist(library, "otra", 0, 1))
        assertEquals(library, renameSetlist(library, "otra", "Nuevo"))
    }

    @Test
    fun `the library survives a JSON round trip`() {
        var library = createSetlist(SetlistLibrary(), "Ensayo", "id-1")
        library = addSongToSetlist(library, "id-1", songA)
        library = addSongToSetlist(library, "id-1", songB)
        val decoded = decodeSetlistLibrary(encodeSetlistLibrary(library))
        assertEquals(library, decoded)
    }

    @Test
    fun `a corrupted stored string reads as an empty library`() {
        assertEquals(SetlistLibrary(), decodeSetlistLibrary("{no es json"))
        assertEquals(SetlistLibrary(), decodeSetlistLibrary(null))
        assertEquals(SetlistLibrary(), decodeSetlistLibrary(""))
    }

    @Test
    fun `an empty library encodes and decodes`() {
        assertEquals(SetlistLibrary(), decodeSetlistLibrary(encodeSetlistLibrary(SetlistLibrary())))
        assertTrue(encodeSetlistLibrary(SetlistLibrary()).isNotBlank())
    }
}
