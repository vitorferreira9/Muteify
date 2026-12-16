package com.muteify.app.feature.playlists

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import com.muteify.app.appContainer

/**
 * Opens Android's photo picker, which needs no permission, and makes the photo the cover of
 * the playlist. [onPicked] runs only when one was chosen.
 */
@Composable
fun rememberCoverPicker(playlistId: Long, onPicked: () -> Unit = {}): () -> Unit {
    val covers = appContainer().playlistCovers
    val launcher = rememberLauncherForActivityResult(PickVisualMedia()) { image ->
        if (image != null) {
            covers.set(playlistId, image)
            onPicked()
        }
    }
    return { launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
}
