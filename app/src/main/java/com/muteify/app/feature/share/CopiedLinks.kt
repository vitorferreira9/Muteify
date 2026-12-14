package com.muteify.app.feature.share

import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.muteify.app.R
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.importer.ImportLink
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.share.PlaylistCode
import com.muteify.app.feature.importer.SharedLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter

/**
 * A playlist link or Muteify code the user copied elsewhere, offered for import when the app
 * comes back to the front, like a bank app offers a copied payment code. Each copied text is
 * offered once, so dismissing it is not undone the next time the app opens.
 */
object CopiedLinks {
    private const val PREFS = "copied_links"
    private const val LAST = "last_offered"

    /** What a copied text is, for the prompt. */
    data class Offer(val link: String, @StringRes val title: Int, val logo: Int)

    /** Text Muteify copied itself (a shared code): never offered back. */
    @Volatile private var ignored: String? = null

    fun ignore(text: String) {
        ignored = text
    }

    /** The offer for [text]; null when it is nothing to import or was offered already. */
    internal fun offerFor(context: Context, text: String?): Offer? {
        if (text.isNullOrBlank() || text == ignored) return null
        val link = PlaylistCode.find(text) ?: SharedLinks.linkIn(text) ?: return null
        val parsed = runCatching { ImportLinkParser.parse(link) }.getOrNull() ?: return null
        val key = link.hashCode().toString()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(LAST, null) == key) return null
        prefs.edit { putString(LAST, key) }
        return Offer(link, titleOf(parsed), logoOf(parsed))
    }

    @StringRes
    private fun titleOf(link: ImportLink): Int = when (link) {
        is ImportLink.Spotify -> when (link.kind) {
            ImportLink.Spotify.Kind.PLAYLIST -> R.string.copied_playlist
            ImportLink.Spotify.Kind.ALBUM -> R.string.copied_album
            ImportLink.Spotify.Kind.TRACK -> R.string.copied_song
        }
        is ImportLink.YouTube.Video -> R.string.copied_song
        is ImportLink.YouTube.Playlist, is ImportLink.Shared -> R.string.copied_playlist
    }

    private fun logoOf(link: ImportLink): Int = when (link) {
        is ImportLink.Spotify -> R.drawable.ic_brand_spotify
        is ImportLink.YouTube -> if (link.music) R.drawable.ic_brand_youtube_music else R.drawable.ic_brand_youtube
        is ImportLink.Shared -> R.drawable.muteify_logo
    }
}

/**
 * The prompt at the bottom of the screen: "Playlist copied. Import it?". Checks the clipboard
 * whenever the window gets focus (Android lets only the focused app read it); hidden while
 * [enabled] is false, as on the Import screen, which has its own paste button.
 */
@Composable
fun CopiedLinkPrompt(enabled: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    var offer by remember { mutableStateOf<CopiedLinks.Offer?>(null) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            offer = null
            return@LaunchedEffect
        }
        snapshotFlow { window.isWindowFocused }.filter { it }.collect {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            val text = runCatching { clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
            CopiedLinks.offerFor(context, text)?.let { offer = it }
        }
    }
    val shown = offer
    LaunchedEffect(shown) {
        if (shown != null) {
            delay(PROMPT_MS)
            if (offer == shown) offer = null
        }
    }
    AnimatedVisibility(
        visible = shown != null && enabled,
        enter = slideInVertically { it },
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        val current = shown ?: return@AnimatedVisibility
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(12.dp, MaterialTheme.shapes.large)
                .clip(MaterialTheme.shapes.large)
                .background(MuteifyColors.SurfaceHigh)
                .padding(start = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Image(painterResource(current.logo), null, Modifier.size(32.dp).clip(CircleShape))
            Column(Modifier.weight(1f)) {
                Text(stringResource(current.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.copied_question), style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
            }
            TextButton(onClick = {
                offer = null
                SharedLinks.receive(current.link)
            }) {
                Text(stringResource(R.string.action_import), color = MuteifyColors.Lime, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = { offer = null }) {
                Icon(Icons.Filled.Close, stringResource(R.string.action_close), tint = MuteifyColors.TextSecondary)
            }
        }
    }
}

/** How long the prompt stays before it goes away by itself. */
private const val PROMPT_MS = 15_000L
