package com.music.bitchord.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.chords.SetlistLibrary
import com.music.bitchord.data.chords.SetlistSong
import com.music.bitchord.sharedui.resources.*
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource

/**
 * What the player UI needs from wherever the setlists live. The app
 * module implements it with [SetlistStore] behind it; the UI never
 * imports the app module, so the panel stays testable on its own.
 */
interface SetlistHost {
    val library: StateFlow<SetlistLibrary>
    fun create(name: String)
    fun rename(id: String, name: String)
    fun delete(id: String)
    fun addSong(id: String, song: SetlistSong)
    fun removeSong(id: String, videoId: String)
    fun moveSong(id: String, fromIndex: Int, toIndex: Int)
}

/**
 * The setlists, in the practice tab: create a list, add the song now
 * playing to it, open a list to reorder or remove its songs, rename
 * it or delete it. Everything is local — lists live in the phone's
 * SharedPreferences and nowhere else.
 */
@Composable
internal fun SetlistsPanel(
    host: SetlistHost,
    currentSong: SetlistSong?,
    modifier: Modifier = Modifier,
) {
    val library by host.library.collectAsStateWithLifecycle()
    var newName by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.setlists_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = newName,
                onValueChange = { newName = it },
                singleLine = true,
                cursorBrush = SolidColor(Color.White),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                modifier = Modifier.weight(1f),
                decorationBox = { innerTextField ->
                    if (newName.isEmpty()) {
                        Text(
                            stringResource(Res.string.setlists_name_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.4f),
                        )
                    }
                    innerTextField()
                },
            )
            TextButton(
                onClick = {
                    host.create(newName)
                    newName = ""
                },
                enabled = newName.isNotBlank(),
            ) {
                Text(stringResource(Res.string.setlists_create))
            }
        }
        if (library.setlists.isEmpty()) {
            Text(
                text = stringResource(Res.string.setlists_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        for (list in library.setlists) {
            val expanded = expandedId == list.id
            val renaming = renamingId == list.id
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedId = if (expanded) null else list.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (renaming) {
                        BasicTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            cursorBrush = SolidColor(Color.White),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            host.rename(list.id, renameText)
                            renamingId = null
                        }) {
                            Text(stringResource(Res.string.setlists_save))
                        }
                    } else {
                        Text(
                            text = list.name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${list.songs.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                        TextButton(onClick = {
                            renamingId = list.id
                            renameText = list.name
                        }) {
                            Text(stringResource(Res.string.setlists_rename))
                        }
                        TextButton(onClick = { host.delete(list.id) }) {
                            Text(stringResource(Res.string.setlists_delete))
                        }
                    }
                }
                if (expanded) {
                    if (list.songs.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.setlists_songs_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                        )
                    }
                    list.songs.forEachIndexed { index, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.55f),
                                )
                            }
                            TextButton(
                                onClick = { host.moveSong(list.id, index, index - 1) },
                                enabled = index > 0,
                            ) {
                                Text("↑", color = Color.White)
                            }
                            TextButton(
                                onClick = { host.moveSong(list.id, index, index + 1) },
                                enabled = index < list.songs.size - 1,
                            ) {
                                Text("↓", color = Color.White)
                            }
                            TextButton(onClick = { host.removeSong(list.id, song.videoId) }) {
                                Text("×", color = Color.White)
                            }
                        }
                    }
                    if (currentSong != null) {
                        val alreadyIn = list.songs.any { it.videoId == currentSong.videoId }
                        TextButton(
                            onClick = { host.addSong(list.id, currentSong) },
                            enabled = !alreadyIn,
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (alreadyIn) Res.string.setlists_in_list
                                    else Res.string.setlists_add_current,
                                ),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
