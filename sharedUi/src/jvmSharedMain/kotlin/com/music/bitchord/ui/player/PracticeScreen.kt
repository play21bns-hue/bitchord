package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * The practice screen's words, in Spanish, as literals — not resources.
 * Same reason as [PracticeStrings]: the phone and the app can both sit
 * on English and this screen still has to read in Spanish.
 */
internal object PracticeScreenStrings {
    const val title = "Práctica"
    const val changeSong = "Cambiar canción"
    const val searchHint = "Buscar una canción…"
    const val searchSearching = "Buscando…"
    const val searchEmpty = "Sin resultados para esa búsqueda"
    const val searchError = "No se pudo buscar. Revisa el internet e inténtalo de nuevo."
    const val searchBack = "Volver a práctica"
    const val close = "Cerrar práctica"
}

/**
 * Practice as its own screen: full screen, its own top bar, its own
 * song — not a sheet hanging off the player.
 *
 * It opens over the player and stays up while the song changes, so the
 * player underneath keeps playing and this screen reloads for the new
 * track: the sheet, the sequence, the tone and the scales all follow
 * [trackKey], and the mic and the recorder keep working across the
 * change. The song is changed from here, with the search in the top
 * bar: pick another song and it starts playing without leaving
 * practice.
 *
 * Everything below the top bar is [PracticeSection] unchanged — the
 * same blocks, in the same order — except its header, which the top
 * bar already carries.
 */
@Composable
internal fun PracticeScreen(
    trackKey: String,
    title: String,
    artist: String,
    lyrics: List<LyricLine>,
    playhead: LyricPlayhead?,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekToMs: ((Long) -> Unit)?,
    onPracticeRate: ((Float) -> Unit)?,
    setlistHost: SetlistHost?,
    micHost: PracticeMicHost?,
    onOpenTuner: (() -> Unit)? = null,
    onOpenMetronome: (() -> Unit)? = null,
    onSearchSongs: (suspend (String) -> List<Song>)? = null,
    onPlaySong: ((Song) -> Unit)? = null,
    stemsHost: StemsHost? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searching by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "‹",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = PracticeScreenStrings.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = "$title · $artist",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
            if (onSearchSongs != null && onPlaySong != null) {
                IconButton(onClick = { searching = !searching }) {
                    Icon(
                        imageVector = BitChordIcons.Search,
                        contentDescription = PracticeScreenStrings.changeSong,
                        tint = Color.White,
                    )
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .background(Color.White.copy(alpha = 0.12f)),
        )
        if (searching && onSearchSongs != null && onPlaySong != null) {
            PracticeSongSearch(
                onSearchSongs = onSearchSongs,
                onPlaySong = { song ->
                    onPlaySong(song)
                    searching = false
                },
                onBack = { searching = false },
                modifier = Modifier.weight(1f),
            )
        } else {
            PracticeSection(
                trackKey = trackKey,
                title = title,
                artist = artist,
                lyrics = lyrics,
                playhead = playhead,
                durationMs = durationMs,
                onSeekToMs = onSeekToMs,
                onPracticeRate = onPracticeRate,
                setlistHost = setlistHost,
                micHost = micHost,
                onOpenTuner = onOpenTuner,
                onOpenMetronome = onOpenMetronome,
                modifier = Modifier.weight(1f),
                isPlaying = isPlaying,
                showHeader = false,
                stemsHost = stemsHost,
            )
        }
    }
}

/**
 * Change the song without leaving practice: type, wait half a second,
 * and the matches come back as rows. Tapping one starts it playing —
 * the radio carries on after it — and practice goes back to the tools,
 * now for the new song.
 */
@Composable
private fun PracticeSongSearch(
    onSearchSongs: suspend (String) -> List<Song>,
    onPlaySong: (Song) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = null
            searching = false
            error = false
            return@LaunchedEffect
        }
        delay(500L)
        searching = true
        error = false
        results = try {
            onSearchSongs(query.trim())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = true
            null
        }
        searching = false
    }

    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = {
                Text(
                    text = PracticeScreenStrings.searchHint,
                    color = Color.White.copy(alpha = 0.45f),
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            colors = TextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                unfocusedIndicatorColor = Color.White.copy(alpha = 0.35f),
                cursorColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                searching -> Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f))
                        Text(
                            text = PracticeScreenStrings.searchSearching,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }

                error -> Text(
                    text = PracticeScreenStrings.searchError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )

                results != null && results!!.isEmpty() -> Text(
                    text = PracticeScreenStrings.searchEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )

                results != null -> LazyColumn(Modifier.fillMaxSize()) {
                    items(results!!, key = { it.videoId }) { song ->
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onPlaySong(song) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyLarge
                                    .copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                            )
                            Text(
                                text = song.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.6f),
                                maxLines = 1,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        TextButton(
            onClick = onBack,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        ) {
            Text(
                text = PracticeScreenStrings.searchBack,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
