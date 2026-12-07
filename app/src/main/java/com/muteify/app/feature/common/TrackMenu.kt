package com.muteify.app.feature.common

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.muteify.app.appContainer
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.playback.QueueItem
import kotlinx.coroutines.launch

/**
 * The "⋮" menu of a song: play it next or add it to the queue, then any [moreActions] of the
 * screen. [queueItem] may suspend, for a search result that joins the library first.
 */
@Composable
fun TrackMenu(
    queueItem: suspend () -> QueueItem,
    enabled: Boolean = true,
    moreActions: @Composable (close: () -> Unit) -> Unit = {},
) {
    val player = appContainer().player
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val close = { open = false }
    val enqueue = { next: Boolean ->
        close()
        scope.launch {
            val item = queueItem()
            if (next) player.playNext(item) else player.addToQueue(item)
            Toast.makeText(context, if (next) "Vai tocar a seguir" else "Adicionada à fila", Toast.LENGTH_SHORT).show()
        }
        Unit
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, "Opções da música", tint = MuteifyColors.TextSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = close, containerColor = MuteifyColors.SurfaceHigh) {
            if (enabled) {
                DropdownMenuItem(
                    text = { Text("Tocar a seguir") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.PlaylistPlay, null) },
                    onClick = { enqueue(true) },
                )
                DropdownMenuItem(
                    text = { Text("Adicionar à fila") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, null) },
                    onClick = { enqueue(false) },
                )
            }
            moreActions(close)
        }
    }
}
