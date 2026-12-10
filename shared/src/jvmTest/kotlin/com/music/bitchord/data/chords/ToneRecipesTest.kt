package com.music.bitchord.data.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ToneRecipesTest {

    @Test
    fun `accents case and punctuation do not break a lookup`() {
        val recipe = findToneRecipe("soda stereo", "EN LA CIUDAD DE LA FURIA!")
        assertNotNull(recipe)
        assertEquals("En la Ciudad de la Furia", recipe.title)
    }

    @Test
    fun `an alternate spelling finds the same recipe`() {
        val byFullTitle = findToneRecipe("Soda Stereo", "En la Ciudad de la Furia")
        val byShortTitle = findToneRecipe("Soda Stereo", "Ciudad de la Furia")
        assertNotNull(byFullTitle)
        assertEquals(byFullTitle, byShortTitle)
        val tePara3 = findToneRecipe("Soda Stereo", "Té para 3")
        assertNotNull(tePara3)
        assertEquals("Té Para Tres", tePara3.title)
    }

    @Test
    fun `a song with no documented tone returns null`() {
        assertNull(findToneRecipe("Soda Stereo", "Cuando Pase el Temblor"))
        assertNull(findToneRecipe("Soda Stereo", "Prófugos"))
        assertNull(findToneRecipe("Soda Stereo", "Trátame Suavemente"))
    }

    @Test
    fun `another artist does not borrow a Soda Stereo recipe`() {
        assertNull(findToneRecipe("Gustavo Cerati", "En la Ciudad de la Furia"))
        assertNull(findToneRecipe("Soda Stereo", "Crimen"))
    }

    @Test
    fun `the chain keeps the source order`() {
        val recipe = findToneRecipe("Soda Stereo", "Persiana Americana")
        assertNotNull(recipe)
        assertEquals(
            listOf("Tremolo bar", "Delay", "Distorsión", "Chorus + eco ambiental"),
            recipe.chain.map { it.name },
        )
        assertEquals("Vox AC30", recipe.amp)
    }

    @Test
    fun `a song with no effects has an empty chain and no amp`() {
        val recipe = findToneRecipe("Soda Stereo", "Té Para Tres")
        assertNotNull(recipe)
        assertTrue(recipe.chain.isEmpty())
        assertNull(recipe.amp)
        assertEquals("Guitarra acústica de 12 cuerdas", recipe.guitar)
    }

    @Test
    fun `consensus marks community recipes and not documented ones`() {
        val furia = findToneRecipe("Soda Stereo", "En la Ciudad de la Furia")
        assertNotNull(furia)
        assertTrue(furia.consensus)
        val te = findToneRecipe("Soda Stereo", "Té Para Tres")
        assertNotNull(te)
        assertFalse(te.consensus)
    }

    @Test
    fun `every recipe names its source`() {
        for (recipe in TONE_RECIPES) {
            assertTrue(recipe.source.isNotBlank(), "${recipe.title} has no source")
        }
    }
}
