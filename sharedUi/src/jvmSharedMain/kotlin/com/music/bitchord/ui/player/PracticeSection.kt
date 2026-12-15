package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.ChordsRepository
import com.music.bitchord.data.chords.PracticeState
import com.music.bitchord.data.chords.SetlistSong
import com.music.bitchord.data.chords.SheetLine
import com.music.bitchord.data.chords.activeChordIndex
import com.music.bitchord.data.chords.activeSheetIndex
import com.music.bitchord.data.chords.followTimeline
import com.music.bitchord.data.chords.findChordDiagram
import com.music.bitchord.data.chords.findToneRecipe
import com.music.bitchord.data.chords.fingeringFromSheet
import com.music.bitchord.data.chords.loopBackTarget
import com.music.bitchord.data.chords.matchSheetTimes
import com.music.bitchord.data.chords.practiceSections
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * The practice section's words, in Spanish, as literals — not resources.
 *
 * The app's language picker and the phone's language can both sit on
 * English, and the section still has to read in Spanish for this reader,
 * so the words live here instead of in the string tables. One place,
 * so the section's wording stays consistent across its blocks.
 */
internal object PracticeStrings {
    const val sectionTitle = "Práctica"
    const val sectionHint = "Todo para practicar esta canción en un solo lugar."
    const val sequenceTitle = "Secuencia de acordes"
    const val sequenceHint = "Toda la progresión de la canción, en orden."
    const val sequenceFollowHint = "El acorde que suena está marcado; el siguiente tiene borde."
    const val sequenceNoSheet = "Sin hoja para esta canción"
    const val sequenceNoChords = "Esta hoja no tiene acordes"
    const val sheetTitle = "Acordes de la canción"
    const val sheetHint = "La hoja completa: transponer, seguir y tocar un acorde para ver su diagrama."
    const val sheetSource = "Acordes · Free Chord Book"
    const val sheetLoading = "Buscando acordes…"
    const val sheetNotFound = "Sin acordes para esta canción"
    const val sheetNotFoundHint =
        "Free Chord Book todavía no tiene la hoja de esta canción. Prueba con otra."
    const val sheetError =
        "No se pudieron cargar los acordes. Revisa tu conexión e inténtalo de nuevo."
    const val sheetRetry = "Reintentar"
    const val transposeLabel = "Transponer"
    const val transposeReset = "Reiniciar"
    const val followLabel = "Seguir"
    const val followingLabel = "Siguiendo"
    const val scrollStart = "Desplazar"
    const val scrollStop = "Parar"
    const val diagramHint = "Toca un acorde para ver cómo se toca"
    const val diagramMissingPrefix = "Todavía no hay diagrama para "
    const val closeLabel = "Cerrar"
    const val toneNotFound = "Todavía no hay notas de tono para esta canción"
    const val toneNotFoundHint =
        "Aquí solo aparecen canciones con equipo documentado; nada se inventa."
    const val toneConsensus = "Consenso de la comunidad, no un ajuste exacto"
    const val toneChain = "Cadena de efectos"
    const val toneGuitar = "Guitarra"
    const val toneAmp = "Amplificador"
    const val toneSourcePrefix = "Fuente: "
    const val toneTitle = "Tono"
    const val toneHint = "La guitarra, los pedales y el ampli de esta canción."
    const val perfTitle = "Modo rendimiento"
    const val perfHint = "Fondo del reproductor plano y sin movimiento. Para teléfonos de gama media."
    const val perfOn = "Activado"
    const val perfOff = "Apagado"
    const val modeTitle = "Modo de práctica"
    const val modeHint = "Elige una sección, baja la velocidad y repítela hasta que salga."
    const val modeNoSections = "Sin secciones para practicar"
    const val modeNoSectionsHint =
        "Las secciones salen de los encabezados de la hoja, cuando la letra sincronizada de la canción está disponible."
    const val speedLabel = "Velocidad"
    const val speedPitch = "La velocidad baja sin desafinar: el tono queda igual."
    const val loopLabel = "Repetir sección"
    const val loopOn = "Repitiendo"
    const val scalesTitle = "Escalas"
    const val scalesHint = "Las notas para improvisar sobre esta canción."
    const val scalesKeyPrefix = "Tono de la canción: "
    const val scalesKeyUnknown = "Tono no detectado: elige la tónica y la escala a mano."
    const val scalesRoot = "Tónica"
    const val scalesType = "Escala"
    const val scalePentMajor = "Pentatónica mayor"
    const val scalePentMinor = "Pentatónica menor"
    const val scaleMajor = "Mayor"
    const val scaleMinor = "Menor natural"
    const val tunerMetroTitle = "Afinador y metrónomo"
    const val tunerMetroHint = "Afina la guitarra y lleva el tempo sin salir de práctica."
    const val tunerEntry = "Afinador"
    const val metronomeEntry = "Metrónomo"
    const val recordTitle = "Grabarte"
    const val recordHint = "Toca encima de la canción y escúchate después."
    const val recordStart = "Grabar"
    const val recordStop = "Parar"
    const val recordPlay = "Escuchar la toma"
    const val recordPlaying = "Sonando…"
    const val recordNone = "Sin toma todavía"
    const val recordDelete = "Borrar"
    const val micNeeded = "Falta el permiso del micrófono"
    const val micAllow = "Permitir micrófono"
    const val singTitle = "Cantar afinado"
    const val singHint = "Canta y mira si estás afinado con el acorde que suena."
    const val singNote =
        "Se compara con las notas del acorde actual, no con la melodía de la voz: la app no tiene la melodía."
    const val singStart = "Empezar a cantar"
    const val singStop = "Parar"
    const val singListening = "Escuchando… canta"
    const val singQuiet = "Sin voz todavía"
    const val singInTune = "Afinado"
    const val singFlat = "Bemol"
    const val singSharp = "Sostenido"
    const val singChordTone = "Nota del acorde"
    const val singNotChordTone = "No es nota del acorde"
    const val singNoChord = "Sin acorde ahora"
    const val offlineTitle = "Acordes sin internet"
    const val offlineSaved = "Hoja guardada en el teléfono"
    const val offlineNotSaved = "Se guarda sola la primera vez que abre con internet"
    const val offlineNone = "Sin hoja para esta canción"
    const val setlistsTitle = "Mis listas"
    const val setlistsNameHint = "Nombre de la lista"
    const val setlistsCreate = "Crear"
    const val setlistsEmpty = "Sin listas todavía"
    const val setlistsRename = "Renombrar"
    const val setlistsDelete = "Eliminar"
    const val setlistsSave = "Guardar"
    const val setlistsSongsEmpty = "Lista vacía"
    const val setlistsAddCurrent = "Agregar esta canción"
    const val setlistsInList = "Ya está en esta lista"
}

/** The sheet's load, shared by every block that reads the chords. */
private sealed interface PracticeSheetState {
    data object Loading : PracticeSheetState
    data object NotFound : PracticeSheetState
    data object Error : PracticeSheetState
    data class Loaded(val sheet: ChordSheet, val onDisk: Boolean) : PracticeSheetState
}

/** One chord of the progression, and where it first sounds in the flat chord list. */
private data class SequenceChord(val chord: String, val flatIndex: Int)

/** Which chord of the sequence is sounding now and which comes next. */
private data class FollowSnapshot(
    val currentChord: String?,
    val nextChord: String?,
    val currentSeqIndex: Int?,
    val nextSeqIndex: Int?,
)

/** Pixels the sheet moves per tick at 1x speed; a tick is [AUTOSCROLL_TICK_MS]. */
private const val AUTOSCROLL_TICK_MS = 50L
private const val AUTOSCROLL_PX_PER_TICK = 2f

/**
 * How often the follow asks where the song is. A poll is a steering-engine
 * reading and a short walk over the chord times — cheap enough at twenty
 * a second, and the marked chord then changes within a twentieth of a
 * second of where it sounds instead of a tenth.
 */
private const val FOLLOW_POLL_MS = 50L

/**
 * The practice section: every practice tool for the song now playing, in
 * one organised place, opened from the player's ⋯ menu — not a tab inside
 * the lyrics panel, and never popping up when the lyrics are tapped.
 *
 * The blocks, in order: performance mode, the chord sequence, the full
 * chord sheet, the tone recipe, repeat one section (slow it down, loop
 * it), scales for soloing, the tuner and the metronome, recording
 * yourself, singing in tune, the setlists, and the offline-chords note.
 * The sequence, the sheet, the scales and the practice mode share one
 * sheet load: the chords are fetched once here and read by the blocks
 * that need them.
 *
 * One list scrolls the whole screen, and every block is items in it —
 * the sequence a flowing row of chips, each sheet line an item of its
 * own. It used to nest a lazy grid and two fixed-height lazy lists
 * inside this list, and while the page scrolled they measured and drew
 * in the wrong places: chips landed over the sheet's heading, lines
 * over each other, and three scrollers fought for the same drag. With
 * one list there is nothing to fight and nothing to land wrong.
 *
 * Performance: the playhead is polled every [FOLLOW_POLL_MS], but the ticking state
 * lives in [rememberFollowSnapshot] and is only read inside the two small
 * blocks that need it (the sequence highlight and the singer). The rest
 * of the section — the fretboard above all — never recomposes on a tick.
 * The sheet's own follow reads the same clock and only re-renders the
 * two lines whose highlight changed.
 */
@Composable
internal fun PracticeSection(
    trackKey: String,
    title: String,
    artist: String,
    lyrics: List<LyricLine>,
    playhead: LyricPlayhead?,
    durationMs: Long,
    onSeekToMs: ((Long) -> Unit)?,
    onPracticeRate: ((Float) -> Unit)?,
    setlistHost: SetlistHost?,
    micHost: PracticeMicHost?,
    onOpenTuner: (() -> Unit)? = null,
    onOpenMetronome: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    showHeader: Boolean = true,
    stemsHost: StemsHost? = null,
) {
    var retryNonce by remember { mutableIntStateOf(0) }
    var sheetState by remember(trackKey) {
        mutableStateOf<PracticeSheetState>(PracticeSheetState.Loading)
    }
    LaunchedEffect(trackKey, retryNonce) {
        sheetState = PracticeSheetState.Loading
        sheetState = try {
            val found = ChordsRepository.chordsFor(
                videoId = trackKey,
                title = title,
                artist = artist,
                forceRefresh = retryNonce > 0,
            )
            if (found != null) PracticeSheetState.Loaded(found.sheet, found.onDisk)
            else PracticeSheetState.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PracticeSheetState.Error
        }
    }
    val sheet = (sheetState as? PracticeSheetState.Loaded)?.sheet
    val followTimes = remember(sheet, lyrics) {
        if (sheet == null) emptyList()
        else matchSheetTimes(sheet.lines, lyrics)
    }
    // The stems, when a set is loaded and is where the reader is: the
    // follow then reads the stems' position instead of the song
    // player's, and the timeline is bounded by the stems' length.
    // Collected as one boolean that changes rarely — the block below
    // collects the full state itself, so a volume drag never
    // recomposes this section.
    val stemsInactive = remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
    val stemsActive by (stemsHost?.active ?: stemsInactive)
        .collectAsStateWithLifecycle()
    val stemsDurationMs = if (stemsActive) stemsHost?.durationMs() ?: 0L else 0L
    val effectiveDurationMs = if (stemsDurationMs > 0L) stemsDurationMs else durationMs

    // When each line and each chord sounds: matched lines anchor the
    // timeline, the lines between them share the tail after the singing,
    // and a line's chords spread across its sung window by their column
    // in the sheet — so the follow moves inside a line, walks through
    // interludes, and lights the intro before the first lyric.
    val timeline = remember(sheet, followTimes, effectiveDurationMs) {
        if (sheet == null) null
        else followTimeline(sheet, followTimes, effectiveDurationMs)
    }
    val chordTimes = timeline?.chordTimes ?: emptyList()
    val lineStarts = timeline?.lineStarts ?: emptyList()
    // Follow exists only when a line actually matched the synced lyrics;
    // interpolated times alone would be the sheet guessing at itself.
    val followAvailable = followTimes.any { it != null }

    // The full progression, consecutive repeats collapsed, computed once
    // per sheet — it never changes while the song plays. The flat chord
    // list too: the follow used to rebuild both every tenth of a second.
    val sequence = remember(sheet) { chordSequence(sheet) }
    val flatChords = remember(sheet) {
        sheet?.lines?.flatMap { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.map { it.chord } ?: emptyList()
        } ?: emptyList()
    }
    // The song position for the follow polls, computed when a poll
    // asks — not on a frame loop. The lyrics panel runs a frame clock
    // because it draws a sweep every frame; practice only reads the
    // position twenty times a second, and a withFrameNanos loop asking
    // for frames forever to feed a 50 ms poll kept the phone
    // rendering while nothing on screen moved. The same steering
    // engine answers at poll time: readings still steer, the rate is
    // still learned, seeks still land — the chords stay where they
    // sound, and between polls nothing runs.
    val practiceClock = remember(trackKey) {
        LyricClock(Snapshot.withoutReadObservation { playhead?.positionMs } ?: 0L)
    }
    val positionNowMs: () -> Long? =
        remember(practiceClock, playhead, isPlaying, stemsHost, stemsActive) {
            {
                val stems = stemsHost
                if (stems != null && stemsActive && (stems.isPlaying() || !isPlaying)) {
                    // The stems are sounding (or paused partway with
                    // the song player quiet): the marked chord is the
                    // one in the stems, at the stems' own position —
                    // exact, no steering engine needed.
                    stems.positionMs()
                } else {
                    playhead?.let { ph ->
                        practiceClock.frame(
                            System.nanoTime() / 1_000_000.0,
                            ph.reading(isPlaying),
                        )
                    }
                }
            }
        }
    val followSnapshot = rememberFollowSnapshot(
        sheet, chordTimes, followAvailable, positionNowMs, sequence, flatChords,
    )
    // The singer's chord as its own derived state: the sing block
    // recomposes when the chord changes, not on every follow tick.
    val singChord = remember(followSnapshot) {
        derivedStateOf { followSnapshot.value.currentChord }
    }

    val firstChord = remember(sheet) {
        sheet?.lines?.firstNotNullOfOrNull { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.firstOrNull()?.chord
        }
    }
    // The song's key from the whole progression, not the first chord: a
    // song can open on a chord that is not its tonic, and the diagram
    // would then teach the wrong notes. Falls back to the first chord,
    // then to C pentatonic minor, when the sheet has no usable chord.
    val detectedKey = remember(sheet) {
        val allChords = sheet?.lines?.flatMap { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.map { it.chord } ?: emptyList()
        } ?: emptyList()
        detectSongKey(allChords)
    }
    val (initialRoot, initialScale) = remember(detectedKey, firstChord) {
        detectedKey?.let {
            it.tonicPc to if (it.isMinor) ScaleType.PENTATONIC_MINOR else ScaleType.PENTATONIC_MAJOR
        } ?: keyFromFirstChord(firstChord)?.let { it.first to it.second }
            ?: (0 to ScaleType.PENTATONIC_MINOR)
    }
    // Carried by the load itself: asking the disk here was a stat on the
    // main thread every time practice opened.
    val offlineSaved = (sheetState as? PracticeSheetState.Loaded)?.onDisk == true
    val toneRecipe = remember(trackKey, title, artist) { findToneRecipe(artist, title) }

    // Practice mode's state and its two loops: the speed follows the
    // section, the loop jumps the playhead back at the section's end.
    var practiceState by remember(trackKey) { mutableStateOf(PracticeState()) }
    val sections = remember(sheet, followTimes, effectiveDurationMs) {
        if (sheet == null) emptyList()
        else practiceSections(sheet.lines, followTimes, effectiveDurationMs)
    }
    LaunchedEffect(practiceState.rate, practiceState.section) {
        onPracticeRate?.invoke(
            if (practiceState.section != null) practiceState.rate.factor else 1f,
        )
    }
    LaunchedEffect(practiceState, playhead, stemsHost, stemsActive) {
        while (practiceState.loop && practiceState.section != null) {
            // The loop pulls back whichever source is sounding: the
            // stems when they are active, the song player otherwise.
            val stems = stemsHost
            if (stems != null && stemsActive) {
                loopBackTarget(practiceState, stems.positionMs())
                    ?.also { stems.seekToMs(it) }
            } else {
                playhead?.let { loopBackTarget(practiceState, it.positionMs) }
                    ?.also { onSeekToMs?.invoke(it) }
            }
            delay(250L)
        }
    }
    // Leaving practice puts the song back to full speed.
    DisposableEffect(trackKey) {
        onDispose { onPracticeRate?.invoke(1f) }
    }

    // One mic for the two tools that use it: starting a take stops the
    // singer's live listening, and starting to sing stops a take.
    var stopRecordSignal by remember { mutableIntStateOf(0) }

    val performanceMode by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    // The sheet's own controls. They lived in a panel with a list of its
    // own; now the sheet's lines are items of this list, so its state
    // lives here with the list it scrolls.
    var transpose by remember(trackKey) { mutableIntStateOf(0) }
    var autoScroll by remember(trackKey) { mutableStateOf(false) }
    var speed by remember(trackKey) { mutableFloatStateOf(1f) }
    var follow by remember(trackKey) { mutableStateOf(false) }
    // Set when the reader taps Following: that tap means "take me to the
    // line being sung", even from the top of the page. Follow switching
    // itself on when the timing lands means no such thing — it only
    // keeps the line in view once the sheet is on screen, so opening
    // practice mid-song does not yank the page away from the sequence.
    var followJump by remember(trackKey) { mutableStateOf(false) }
    var activeLineIndex by remember(trackKey) { mutableStateOf<Int?>(null) }
    var diagramChord by remember(trackKey) { mutableStateOf<String?>(null) }
    val listState = remember(trackKey) { LazyListState() }

    // Where the sheet's lines start in the one list: header (when shown),
    // performance, sequence and the sheet heading come first, then the
    // sheet's title, controls and chord palette when it has loaded.
    // The follow and the auto-scroll aim with this, so it is counted in
    // one place and the items below are emitted in exactly this order.
    val sheetLinesStart = (if (showHeader) 1 else 0) + 3 +
        (if (sheetState is PracticeSheetState.Loaded) 3 else 0)
    val sheetLinesStartState = rememberUpdatedState(sheetLinesStart)
    val sheetLineCountState = rememberUpdatedState(sheet?.lines?.size ?: 0)

    // Follow exists only when a line matched the synced lyrics; when it
    // lands, it starts on — the reader opened practice to play along.
    LaunchedEffect(followAvailable) {
        if (followAvailable) follow = true
    }
    // The line being sung, sampled on the lyrics' frame clock: the
    // highlight moves where the vocal is, not half a second behind it.
    LaunchedEffect(follow, lineStarts, positionNowMs) {
        while (follow) {
            activeLineIndex = positionNowMs()?.let { activeSheetIndex(lineStarts, it) }
            delay(FOLLOW_POLL_MS)
        }
    }
    // The page lowers itself to the line being sung, the line landing a
    // third of the way down instead of snapped to the very top — but
    // only while the sheet is on screen, or when the reader just asked
    // for it with the Following button. A reader up at the sequence is
    // reading the sequence; the page stays where they put it.
    LaunchedEffect(activeLineIndex, follow) {
        val index = activeLineIndex
        if (follow && index != null) {
            val start = sheetLinesStartState.value
            val end = start + sheetLineCountState.value - 1
            val sheetVisible = listState.layoutInfo.visibleItemsInfo
                .any { it.index in start..end }
            if (sheetVisible || followJump) {
                followJump = false
                val offset = (listState.layoutInfo.viewportSize.height / 3)
                    .coerceAtLeast(0)
                listState.animateScrollToItem(start + index, scrollOffset = -offset)
            }
        }
    }
    // A hand on the page stops the auto-scroll and the follow: the
    // reader needs the sheet to stay put so they can find their place
    // again. A drag is the reader saying "I am looking somewhere else".
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                autoScroll = false
                follow = false
            }
        }
    }
    // The sheet scrolls itself while auto-scroll runs: a small nudge
    // every tick, so it reads as one smooth movement rather than a jump
    // every second. It stops when the sheet's last line is on screen —
    // the sections below it are not part of the song.
    LaunchedEffect(autoScroll, speed) {
        while (autoScroll) {
            delay(AUTOSCROLL_TICK_MS)
            val end = sheetLinesStartState.value + sheetLineCountState.value - 1
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()
            val sheetDone = lastVisible != null &&
                lastVisible.index >= end &&
                lastVisible.offset + lastVisible.size <= info.viewportEndOffset
            if (!listState.canScrollForward || sheetDone) {
                autoScroll = false
            } else {
                listState.scrollBy(AUTOSCROLL_PX_PER_TICK * speed)
            }
        }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // The full-screen practice screen carries its own top bar with
            // the title and the song, so the section's header is skipped
            // there.
            if (showHeader) {
                item(key = "header") {
                    Text(
                        text = PracticeStrings.sectionTitle,
                        style = MaterialTheme.typography.titleLarge
                            .copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = "$title · $artist",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        text = PracticeStrings.sectionHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                }
            }

            // Performance mode first, so it is easy to find on a phone
            // that lags.
            item(key = "performance") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        PracticeSubheading(PracticeStrings.perfTitle)
                        Text(
                            text = PracticeStrings.perfHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }
                    Switch(
                        checked = performanceMode,
                        onCheckedChange = { PlayerSettings.setReduceAnimation(it) },
                    )
                }
                Text(
                    text = if (performanceMode) {
                        PracticeStrings.perfOn
                    } else {
                        PracticeStrings.perfOff
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            // The song's chord progression, in order — even without
            // synced timing. With timing, the chord sounding now is
            // marked and the next one carries a border.
            item(key = "sequence") {
                PracticeBlockHeading(PracticeStrings.sequenceTitle, PracticeStrings.sequenceHint)
                when {
                    sheet == null -> Text(
                        text = PracticeStrings.sequenceNoSheet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.55f),
                    )

                    sequence.isEmpty() -> Text(
                        text = PracticeStrings.sequenceNoChords,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.55f),
                    )

                    else -> {
                        ChordSequence(
                            sequence = sequence,
                            follow = followSnapshot,
                        )
                        if (followAvailable) {
                            Text(
                                text = PracticeStrings.sequenceFollowHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }

            // The full chord sheet: transpose, follow, tap a chord for
            // its diagram. Its lines are items of this list, so the
            // sheet scrolls with the page instead of inside a box of
            // its own.
            item(key = "sheet-heading") {
                PracticeBlockHeading(PracticeStrings.sheetTitle, PracticeStrings.sheetHint)
            }
            when (val current = sheetState) {
                PracticeSheetState.Loading -> item(key = "sheet-loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = PracticeStrings.sheetLoading,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }

                PracticeSheetState.NotFound -> item(key = "sheet-not-found") {
                    ChordsMessage(
                        text = PracticeStrings.sheetNotFound,
                        hint = PracticeStrings.sheetNotFoundHint,
                    )
                }

                PracticeSheetState.Error -> item(key = "sheet-error") {
                    ChordsMessage(
                        text = PracticeStrings.sheetError,
                        onRetry = { retryNonce++ },
                    )
                }

                is PracticeSheetState.Loaded -> {
                    item(key = "sheet-title") {
                        Column {
                            Text(
                                text = "${current.sheet.title} · ${current.sheet.artist}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 2.dp),
                            )
                            Text(
                                text = PracticeStrings.sheetSource,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.4f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            )
                        }
                    }
                    item(key = "sheet-controls") {
                        ChordsControlBar(
                            transpose = transpose,
                            onTranspose = { transpose = it },
                            autoScroll = autoScroll,
                            onAutoScrollChange = {
                                autoScroll = it
                                if (it) follow = false
                            },
                            speed = speed,
                            onSpeedChange = { speed = it },
                            followAvailable = followAvailable,
                            follow = follow,
                            onFollowChange = {
                                follow = it
                                followJump = it
                                if (it) autoScroll = false
                            },
                        )
                    }
                    item(key = "sheet-chips") {
                        ChordChipsRow(
                            sheet = current.sheet,
                            transpose = transpose,
                            onChordClick = { diagramChord = it },
                        )
                    }
                    itemsIndexed(
                        items = current.sheet.lines,
                        key = { index, _ -> "sheet-line-$index" },
                    ) { index, line ->
                        SheetLineItem(
                            line = line,
                            isActive = follow && index == activeLineIndex,
                            transpose = transpose,
                        )
                    }
                }
            }

            // The tone recipe for this song: guitar, pedals, amp.
            item(key = "tone-heading") {
                PracticeBlockHeading(PracticeStrings.toneTitle, PracticeStrings.toneHint)
            }
            toneItems(toneRecipe)

            // Repeat one section, slow it down, loop it. Picking a
            // section seeks whichever source is sounding.
            practiceModeItems(
                sections = sections,
                state = practiceState,
                onStateChange = { practiceState = it },
                onSeekToMs = { target ->
                    val stems = stemsHost
                    if (stems != null && stemsActive) stems.seekToMs(target)
                    else onSeekToMs?.invoke(target)
                },
            )

            // The separated stems: a volume per instrument, so the
            // guitar comes down and the reader plays over the rest.
            // The follow above reads their position while they sound.
            if (stemsHost != null) {
                stemsItems(stemsHost)
            }

            // Scales for soloing over this song, in the song's own key.
            item(key = "scales") {
                PracticeBlockHeading(PracticeStrings.scalesTitle, PracticeStrings.scalesHint)
                Text(
                    text = if (detectedKey != null) {
                        PracticeStrings.scalesKeyPrefix +
                            keyNameEs(detectedKey.tonicPc, detectedKey.isMinor)
                    } else {
                        PracticeStrings.scalesKeyUnknown
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ScaleDiagrams(
                    initialRootPc = initialRoot,
                    initialScale = initialScale,
                    modifier = Modifier.fillMaxWidth(),
                    resetKey = trackKey,
                )
            }

            // Tuner and metronome: the existing sheets, opened from here.
            if (onOpenTuner != null || onOpenMetronome != null) {
                item(key = "tuner-metronome") {
                    PracticeBlockHeading(PracticeStrings.tunerMetroTitle, PracticeStrings.tunerMetroHint)
                    if (onOpenTuner != null) {
                        PracticeToolRow(
                            label = PracticeStrings.tunerEntry,
                            onClick = onOpenTuner,
                        )
                    }
                    if (onOpenMetronome != null) {
                        PracticeToolRow(
                            label = PracticeStrings.metronomeEntry,
                            onClick = onOpenMetronome,
                        )
                    }
                }
            }

            // Record yourself playing over the song.
            item(key = "record") {
                PracticeBlockHeading(PracticeStrings.recordTitle)
                RecordTake(
                    micHost = micHost,
                    onStopOtherMicUse = { micHost?.stopListening() },
                    stopSignal = stopRecordSignal,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Sing in tune with the chord sounding now.
            item(key = "sing") {
                PracticeBlockHeading(PracticeStrings.singTitle)
                SingInTune(
                    currentChordState = singChord,
                    micHost = micHost,
                    onStopOtherMicUse = { stopRecordSignal++ },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // The setlists.
            if (setlistHost != null) {
                item(key = "setlists") {
                    PracticeDivider()
                    SetlistsPanel(
                        host = setlistHost,
                        currentSong = SetlistSong(
                            videoId = trackKey,
                            title = title,
                            artist = artist,
                        ),
                    )
                }
            }

            // Offline chords: whether this sheet is already on the phone.
            item(key = "offline") {
                PracticeBlockHeading(PracticeStrings.offlineTitle)
                Text(
                    text = when {
                        sheet == null -> PracticeStrings.offlineNone
                        offlineSaved -> PracticeStrings.offlineSaved
                        else -> PracticeStrings.offlineNotSaved
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        // The diagram opens over the page: tapping a chord chip shows
        // how it is played, without leaving the song.
        val diagram = diagramChord
        if (diagram != null) {
            // The table first; the sheet's own fingering head second —
            // a slash chord like A/E is not in the table, but the sheet
            // prints how it is played (077650).
            ChordDiagramOverlay(
                chordName = diagram,
                fingering = remember(diagram, sheet, transpose) {
                    findChordDiagram(diagram)
                        ?: sheet?.let { fingeringFromSheet(it, diagram, transpose) }
                },
                onDismiss = { diagramChord = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The line that separates one practice block from the one above it. */
@Composable
internal fun PracticeDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 16.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.12f)),
    )
}

/**
 * A block's heading: the divider, the title, and what the block is
 * for. Every block opens the same way, so in a screen this long it is
 * always clear where one tool ends and the next begins.
 */
@Composable
internal fun PracticeBlockHeading(title: String, hint: String? = null) {
    Column {
        PracticeDivider()
        PracticeSubheading(title)
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

/** A block's heading inside the practice section. */
@Composable
private fun PracticeSubheading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/** One row that opens another tool: its name and a chevron. */
@Composable
private fun PracticeToolRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "›",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.55f),
        )
    }
}

/**
 * The progression as a flowing row of chips: the chord sounding now
 * filled in the accent colour, the next one with an accent border, the
 * rest plain. No timing, no highlight — the sequence still reads, which
 * is the point: a song without synced lyrics still has a progression.
 *
 * A flowing row inside the page's one list, not a lazy grid of its own:
 * the grid nested in the list drew its chips over the blocks below it
 * while the page scrolled, and its fixed-height box fought the page
 * for every drag. The chips are small and each is its own skippable
 * composable — a follow tick re-renders the two chips that changed,
 * not the row.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordSequence(
    sequence: List<SequenceChord>,
    follow: State<FollowSnapshot>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sequence.forEachIndexed { index, entry ->
            ChordChip(chord = entry.chord, index = index, follow = follow)
        }
    }
}

/**
 * One chip of the progression. It watches its own highlight through
 * derived state, so a chord change recomposes the two chips that
 * changed — the one that was sounding and the one that is — instead
 * of the whole progression on every follow tick.
 */
@Composable
private fun ChordChip(chord: String, index: Int, follow: State<FollowSnapshot>) {
    val isCurrent by remember(index, follow) {
        derivedStateOf { follow.value.currentSeqIndex == index }
    }
    val isNext by remember(index, follow) {
        derivedStateOf { follow.value.nextSeqIndex == index }
    }
    Box(
        modifier = Modifier
            .widthIn(min = 42.dp)
            .background(
                color = if (isCurrent) MaterialTheme.colorScheme.primary
                else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(8.dp),
            )
            .then(
                if (isNext) Modifier.border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp),
                ) else Modifier,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = chord,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * The song's progression in order, taken from the loaded sheet:
 * every chord of every line, consecutive repeats of the same chord
 * collapsed so the progression reads cleanly (C – G – Am – F, not
 * C C C G G Am…). The flat index of each kept chord is where it first
 * sounds, so the follow can map the chord playing now onto it.
 */
private fun chordSequence(sheet: ChordSheet?): List<SequenceChord> {
    if (sheet == null) return emptyList()
    val out = mutableListOf<SequenceChord>()
    var flatIndex = 0
    for (line in sheet.lines) {
        if (line !is SheetLine.ChordsAndLyric) continue
        for (chordAt in line.chords) {
            if (out.isEmpty() || out.last().chord != chordAt.chord) {
                out += SequenceChord(chordAt.chord, flatIndex)
            }
            flatIndex++
        }
    }
    return out
}

/**
 * The live follow, polled every [FOLLOW_POLL_MS]. The position comes from the
 * steering engine at poll time (see [LyricClock]), so the chord
 * changes where it sounds without a frame loop running. The state is
 * created and written here, and only ever read inside the blocks that
 * need it — each sequence chip through its own derived highlight, the
 * singer through its derived chord — so a tick recomposes almost
 * nothing, and an unchanged snapshot recomposes nothing at all.
 */
@Composable
private fun rememberFollowSnapshot(
    sheet: ChordSheet?,
    chordTimes: List<Long?>,
    followAvailable: Boolean,
    positionNowMs: () -> Long?,
    sequence: List<SequenceChord>,
    flatChords: List<String>,
): State<FollowSnapshot> {
    val snapshot = remember(sheet, followAvailable) {
        mutableStateOf(FollowSnapshot(null, null, null, null))
    }
    LaunchedEffect(sheet, followAvailable, chordTimes, positionNowMs) {
        while (followAvailable) {
            snapshot.value =
                computeFollowSnapshot(sheet, chordTimes, positionNowMs(), sequence, flatChords)
            delay(FOLLOW_POLL_MS)
        }
    }
    return snapshot
}

/**
 * Which chord of the sequence is sounding now and which comes next.
 * The current chord is the one whose estimated time has come — the
 * chords of a line are spread across it by their column in the sheet,
 * so the follow moves inside a line instead of holding the line's
 * first chord until the next line starts. The next is the chord after
 * it in the progression. Without synced lyrics there is no chord with
 * a time, so both are null and the sequence shows with no highlight
 * instead of guessing.
 */
private fun computeFollowSnapshot(
    sheet: ChordSheet?,
    chordTimes: List<Long?>,
    nowMs: Long?,
    sequence: List<SequenceChord>,
    flatChords: List<String>,
): FollowSnapshot {
    if (sheet == null || nowMs == null) return FollowSnapshot(null, null, null, null)
    if (flatChords.isEmpty()) return FollowSnapshot(null, null, null, null)
    val currentFlatIdx = activeChordIndex(chordTimes, nowMs)
        ?: return FollowSnapshot(null, null, null, null)
    if (sequence.isEmpty()) return FollowSnapshot(null, null, null, null)
    // The sequence entry sounding now: the last one whose first
    // occurrence is at or before the chord playing now.
    val currentSeq = sequence.indexOfLast { it.flatIndex <= currentFlatIdx }.coerceAtLeast(0)
    val nextSeq = (currentSeq + 1).takeIf { it < sequence.size }
    return FollowSnapshot(
        currentChord = flatChords.getOrNull(currentFlatIdx),
        nextChord = sequence.getOrNull(currentSeq + 1)?.chord,
        currentSeqIndex = currentSeq,
        nextSeqIndex = nextSeq,
    )
}
