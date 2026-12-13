package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.chords.ChordSheet
import com.music.bitchord.data.chords.ChordsRepository
import com.music.bitchord.data.chords.PracticeState
import com.music.bitchord.data.chords.SetlistSong
import com.music.bitchord.data.chords.SheetLine
import com.music.bitchord.data.chords.activeChordIndex
import com.music.bitchord.data.chords.chordFollowTimes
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
    const val toneTitle = "Tono"
    const val toneHint = "La guitarra, los pedales y el ampli de esta canción."
    const val perfTitle = "Modo rendimiento"
    const val perfHint = "Apaga el blur y el movimiento del fondo. Para teléfonos de gama media."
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

/** The sheet's load, local to this section — the chords panel keeps its own. */
private sealed interface PracticeSheetState {
    data object Loading : PracticeSheetState
    data object NotFound : PracticeSheetState
    data class Loaded(val sheet: ChordSheet) : PracticeSheetState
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

/**
 * The practice section: every practice tool for the song now playing, in
 * one organised place, opened from the player's ⋯ menu — not a tab inside
 * the lyrics panel, and never popping up when the lyrics are tapped.
 *
 * The blocks, in order: performance mode, the chord sequence, the full
 * chord sheet, the tone recipe, repeat one section (slow it down, loop
 * it), scales for soloing, the tuner and the metronome, recording
 * yourself, singing in tune, the setlists, and the offline-chords note.
 * The sequence, the scales and the practice mode share one sheet load:
 * the chords are fetched once here and read by the blocks that need
 * them. The full sheet keeps its own load — the same one the lyrics
 * panel used to run — which reads the same on-disk cache, so the song
 * is not fetched twice over the network.
 *
 * Performance: the playhead is polled every 250 ms, but the ticking state
 * lives in [rememberFollowSnapshot] and is only read inside the two small
 * blocks that need it (the sequence highlight and the singer). The rest
 * of the section — the fretboard above all — never recomposes on a tick.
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
) {
    var sheetState by remember(trackKey) { mutableStateOf<PracticeSheetState>(PracticeSheetState.Loading) }
    LaunchedEffect(trackKey) {
        sheetState = PracticeSheetState.Loading
        sheetState = try {
            val found = ChordsRepository.chordsFor(
                videoId = trackKey,
                title = title,
                artist = artist,
            )
            if (found != null) PracticeSheetState.Loaded(found.sheet)
            else PracticeSheetState.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PracticeSheetState.NotFound
        }
    }
    val sheet = (sheetState as? PracticeSheetState.Loaded)?.sheet
    val followTimes = remember(sheet, lyrics) {
        if (sheet == null) emptyList()
        else matchSheetTimes(sheet.lines, lyrics)
    }
    // When each chord sounds, not just each line: the chords of a timed
    // line are spread across its window by their column in the sheet, so
    // the follow moves inside the line instead of holding the line's
    // first chord until the next line starts.
    val chordTimes = remember(sheet, followTimes, durationMs) {
        if (sheet == null) emptyList()
        else chordFollowTimes(sheet, followTimes, durationMs)
    }
    val followAvailable = chordTimes.any { it != null }

    // The full progression, consecutive repeats collapsed, computed once
    // per sheet — it never changes while the song plays. The flat chord
    // list too: the follow used to rebuild both every tenth of a second.
    val sequence = remember(sheet) { chordSequence(sheet) }
    val flatChords = remember(sheet) {
        sheet?.lines?.flatMap { line ->
            (line as? SheetLine.ChordsAndLyric)?.chords?.map { it.chord } ?: emptyList()
        } ?: emptyList()
    }
    // The live follow, on the lyrics' own frame clock rather than the
    // raw playhead: the player reports its position twice a second, and
    // a quarter-second poll of that moved the current chord up to half a
    // second behind the audio. The clock steers between reports, so the
    // chord changes where it sounds — and the poll is now a tenth of a
    // second, so a change lands within a beat of it. This section never
    // reads the follow itself — only the sequence block and the singer
    // do, inside their own items, so a tick recomposes those two blocks
    // and nothing else.
    val followClock = if (playhead != null) {
        rememberLyricClock(trackKey, playhead, isPlaying)
    } else {
        null
    }
    val followPositionMs = remember(followClock) {
        followClock?.let { clock -> { clock.longValue } }
    }
    val follow = rememberFollowSnapshot(
        sheet, chordTimes, followAvailable, followClock, playhead, sequence, flatChords,
    )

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
    val offlineSaved = remember(sheetState, trackKey) {
        sheet != null && ChordsRepository.isCachedOnDisk(trackKey)
    }

    // Practice mode's state and its two loops: the speed follows the
    // section, the loop jumps the playhead back at the section's end.
    var practiceState by remember(trackKey) { mutableStateOf(PracticeState()) }
    val sections = remember(sheet, followTimes, durationMs) {
        if (sheet == null) emptyList()
        else practiceSections(sheet.lines, followTimes, durationMs)
    }
    LaunchedEffect(practiceState.rate, practiceState.section) {
        onPracticeRate?.invoke(
            if (practiceState.section != null) practiceState.rate.factor else 1f,
        )
    }
    LaunchedEffect(practiceState, playhead) {
        while (practiceState.loop && practiceState.section != null) {
            val target = playhead?.let { loopBackTarget(practiceState, it.positionMs) }
            if (target != null) onSeekToMs?.invoke(target)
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

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // The full-screen practice screen carries its own top bar with the
        // title and the song, so the section's header is skipped there.
        if (showHeader) {
            item {
                Text(
                    text = PracticeStrings.sectionTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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

        // Performance mode first, so it is easy to find on a phone that lags.
        item {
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
                text = if (performanceMode) PracticeStrings.perfOn else PracticeStrings.perfOff,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // The song's chord progression, in order — even without synced
        // timing. With timing, the chord sounding now is marked and the
        // next one carries a border.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.sequenceTitle)
            Text(
                text = PracticeStrings.sequenceHint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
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
                    val snapshot = follow.value
                    ChordSequence(
                        sequence = sequence,
                        currentIndex = snapshot.currentSeqIndex,
                        nextIndex = snapshot.nextSeqIndex,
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

        // The full chord sheet: transpose, follow, tap a chord for its
        // diagram. A fixed height, so the sheet scrolls inside its own
        // area instead of fighting the section's scroll.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.sheetTitle)
            Text(
                text = PracticeStrings.sheetHint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            ChordsPanel(
                trackKey = trackKey,
                title = title,
                artist = artist,
                active = true,
                onScrollingChange = {},
                modifier = Modifier.fillMaxWidth().height(520.dp),
                lyrics = lyrics,
                playhead = playhead,
                durationMs = durationMs,
                followPositionMs = followPositionMs,
            )
        }

        // The tone recipe for this song: guitar, pedals, amp.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.toneTitle)
            Text(
                text = PracticeStrings.toneHint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            TonePanel(
                trackKey = trackKey,
                title = title,
                artist = artist,
                modifier = Modifier.fillMaxWidth().height(360.dp),
            )
        }

        // Repeat one section, slow it down, loop it.
        practiceModeItems(
            sections = sections,
            state = practiceState,
            onStateChange = { practiceState = it },
            onSeekToMs = onSeekToMs,
        )

        // Scales for soloing over this song, in the song's own key.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.scalesTitle)
            Text(
                text = PracticeStrings.scalesHint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 4.dp),
            )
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
            item {
                Spacer(Modifier.height(20.dp))
                PracticeSubheading(PracticeStrings.tunerMetroTitle)
                Text(
                    text = PracticeStrings.tunerMetroHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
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
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.recordTitle)
            RecordTake(
                micHost = micHost,
                onStopOtherMicUse = { micHost?.stopListening() },
                stopSignal = stopRecordSignal,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Sing in tune with the chord sounding now.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.singTitle)
            SingInTune(
                currentChord = follow.value.currentChord,
                micHost = micHost,
                onStopOtherMicUse = { stopRecordSignal++ },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // The setlists.
        if (setlistHost != null) {
            item {
                Spacer(Modifier.height(20.dp))
                SetlistsPanel(
                    host = setlistHost,
                    currentSong = SetlistSong(videoId = trackKey, title = title, artist = artist),
                )
            }
        }

        // Offline chords: whether this sheet is already on the phone.
        item {
            Spacer(Modifier.height(20.dp))
            PracticeSubheading(PracticeStrings.offlineTitle)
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
 * The progression as a lazy grid of chips: the chord sounding now
 * filled in the accent colour, the next one with an accent border, the
 * rest plain. No timing, no highlight — the sequence still reads, which
 * is the point: a song without synced lyrics still has a progression.
 *
 * Lazy on purpose: the old flowing row composed all sixty-odd chips at
 * once, and every follow tick recomposed them again. The grid only
 * composes the rows on screen, and each chip is its own skippable
 * composable — a tick re-renders the two chips that changed, not the
 * grid. The grid scrolls inside a fixed height instead of fighting the
 * section's scroll.
 */
@Composable
private fun ChordSequence(
    sequence: List<SequenceChord>,
    currentIndex: Int?,
    nextIndex: Int?,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(48.dp),
        modifier = modifier.fillMaxWidth().height(280.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        items(
            count = sequence.size,
            key = { it },
        ) { index ->
            val entry = sequence[index]
            ChordChip(
                chord = entry.chord,
                isCurrent = index == currentIndex,
                isNext = index == nextIndex,
            )
        }
    }
}

/** One chip of the progression: only its own highlight can re-render it. */
@Composable
private fun ChordChip(chord: String, isCurrent: Boolean, isNext: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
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
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = chord,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.9f),
            maxLines = 1,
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
 * The live follow, polled every 100 ms on the lyrics' frame clock.
 * The clock steers between the player's twice-a-second reports, so the
 * position the follow reads is where the audio is, not where it was
 * half a second ago. The state is created and written here, and only
 * ever read inside the two small blocks that need it (the sequence
 * highlight and the singer) — this holder never reads it, so a tick
 * does not recompose the section that hosts it. The clock itself is
 * read only inside this loop, never in composition, so its sixty
 * frames a second do not recompose anything here.
 */
@Composable
private fun rememberFollowSnapshot(
    sheet: ChordSheet?,
    chordTimes: List<Long?>,
    followAvailable: Boolean,
    followClock: MutableLongState?,
    playhead: LyricPlayhead?,
    sequence: List<SequenceChord>,
    flatChords: List<String>,
): State<FollowSnapshot> {
    val snapshot = remember(sheet, followAvailable) {
        mutableStateOf(FollowSnapshot(null, null, null, null))
    }
    LaunchedEffect(sheet, followAvailable, chordTimes, followClock, playhead) {
        while (followAvailable) {
            val nowMs = followClock?.longValue ?: playhead?.positionMs
            snapshot.value = computeFollowSnapshot(sheet, chordTimes, nowMs, sequence, flatChords)
            delay(100L)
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
