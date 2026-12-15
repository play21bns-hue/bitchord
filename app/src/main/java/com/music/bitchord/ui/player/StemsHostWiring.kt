package com.music.bitchord.ui.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.media3.session.MediaController
import com.music.bitchord.audio.StemsPlayer

/**
 * The stems player with its pickers wired, in its own composable:
 * BitChordApp sits at the JVM's 64 KB method limit, and the launchers
 * and callbacks below were the lines that pushed it over.
 *
 * The player loads nothing until the practice block first shows; the
 * pickers live here because the activity-result launchers do, and
 * starting the stems pauses the song — two audios at once help
 * nobody practise.
 */
@Composable
internal fun rememberStemsPlayer(controller: MediaController?): StemsPlayer {
    val context = LocalContext.current
    val stemsPlayer = remember { StemsPlayer(context) }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { stemsPlayer.onFolderPicked(it) } }
    val filesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> stemsPlayer.onFilesPicked(uris) }
    val controllerNow = rememberUpdatedState(controller)
    LaunchedEffect(stemsPlayer) {
        stemsPlayer.folderPicker = { folderPicker.launch(null) }
        stemsPlayer.filesPicker = { filesPicker.launch(arrayOf("audio/*")) }
        stemsPlayer.onPlaybackStarted = { controllerNow.value?.pause() }
    }
    return stemsPlayer
}
