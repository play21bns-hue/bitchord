package com.music.bitchord.data.chords

/**
 * What makes one song's guitar sound: the documented gear, in signal
 * order, for that exact song.
 *
 * There is no database of exact settings per song — not even the artist's
 * own rig rundown lists knob positions per track — so every recipe here
 * comes from a named source, and anything that is forum consensus rather
 * than documented gear is marked [consensus]. A song with no documented
 * tone is simply not in the list: the panel says so instead of guessing.
 * Settings stay qualitative ("ligero", "muy presente") unless a source
 * gives a number; none of the sources below does.
 */
data class ToneStep(
    /** The pedal or processor, as the source names it. */
    val name: String,
    /** What the source says about how it is set, when it says anything. */
    val setting: String? = null,
)

data class ToneRecipe(
    val artist: String,
    val title: String,
    /** Other spellings the track can arrive under ("Té para 3"). */
    val alternateTitles: List<String> = emptyList(),
    /** Null when no guitar is documented for the song. */
    val guitar: String? = null,
    /** Null when no amp is documented for the song. */
    val amp: String? = null,
    /** The effects in signal order: guitar first, amp last. */
    val chain: List<ToneStep> = emptyList(),
    /** What the tone is, in one or two lines. */
    val note: String? = null,
    /** Where the recipe comes from, named so the reader can check it. */
    val source: String,
    /** True when the chain is community consensus, not documented gear. */
    val consensus: Boolean = false,
)

/**
 * The recipe for the track now playing, matched the same way the chord
 * sheets are matched: accents, case and punctuation do not matter, so
 * "Té Para Tres" and "te para 3" find the same recipe. The artist has to
 * match too — a Gustavo Cerati solo track is not a Soda Stereo track,
 * and its rig is a different era. Null when the song has no recipe.
 */
fun findToneRecipe(artist: String, title: String): ToneRecipe? {
    val wantArtist = normalizeLyricLine(artist)
    val wantTitle = normalizeLyricLine(title)
    return TONE_RECIPES.firstOrNull { recipe ->
        normalizeLyricLine(recipe.artist) == wantArtist &&
            (normalizeLyricLine(recipe.title) == wantTitle ||
                recipe.alternateTitles.any { normalizeLyricLine(it) == wantTitle })
    }
}

val TONE_RECIPES: List<ToneRecipe> = listOf(
    ToneRecipe(
        artist = "Soda Stereo",
        title = "En la Ciudad de la Furia",
        alternateTitles = listOf("Ciudad de la Furia"),
        guitar = "Parker Fly",
        amp = "Vox AC30 (principal) · Roland JC-120 (efectos)",
        chain = listOf(
            ToneStep("Chorus", "Ligero"),
            ToneStep("Delay", "TC 2290"),
            ToneStep("Reverb"),
        ),
        note = "En el solo del Unplugged, Cerati controla el delay con el " +
            "Digitech MC-2 y al final el feedback llega casi al 100%.",
        source = "Foro Guitarristas.info; Equipboard; tab Unplugged en " +
            "La Cuerda; rig rundown 1995–97 (Scribd)",
        consensus = true,
    ),
    ToneRecipe(
        artist = "Soda Stereo",
        title = "Persiana Americana",
        guitar = "Ibanez RG2",
        amp = "Vox AC30",
        chain = listOf(
            ToneStep("Tremolo bar", "Efecto púa"),
            ToneStep("Delay", "TC 2290 o Roland"),
            ToneStep("Distorsión", "Gain medio"),
            ToneStep("Chorus + eco ambiental", "Eventide Ultra Harmonizer o Yamaha"),
        ),
        note = "La intro vive del riff con delay; para acercarse al sonido " +
            "original basta un ligero delay o chorus.",
        source = "Tab de la comunidad en La Cuerda; GuitarraViva",
        consensus = true,
    ),
    ToneRecipe(
        artist = "Soda Stereo",
        title = "De Música Ligera",
        guitar = "PRS (Paul Reed Smith)",
        amp = "Vox AC-50 + caja Marshall",
        chain = listOf(
            ToneStep("Chorus"),
            ToneStep("Delay"),
        ),
        note = "Se grabó en una sola toma. El segundo solo va cargado de " +
            "chorus y delay, con sonido espacial y envolvente; la base usa " +
            "doubling: la misma toma dos veces, una a cada lado.",
        source = "DeGuitarra.online; entrevista a Cerati en El Musiquero, 1990",
        consensus = true,
    ),
    ToneRecipe(
        artist = "Soda Stereo",
        title = "Té Para Tres",
        alternateTitles = listOf("Té para 3"),
        guitar = "Guitarra acústica de 12 cuerdas",
        chain = emptyList(),
        note = "Sin efectos: voz y acústica de 12 cuerdas, limpia. En vivo " +
            "(Unplugged) mete solos con eléctrica, comúnmente la Gibson ES-335.",
        source = "Wikipedia (créditos de Canción Animal)",
    ),
    ToneRecipe(
        artist = "Soda Stereo",
        title = "Signos",
        guitar = "Guitarra acústica",
        chain = listOf(
            ToneStep("Delay", "Muy presente en el riff inicial"),
        ),
        note = "Acústica de principio a fin, sin guitarra eléctrica; el riff " +
            "inicial lleva el delay muy presente.",
        source = "Wikipedia",
        consensus = true,
    ),
)
