package com.muteify.app.feature.player

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.muteify.app.core.playback.PlayerController
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/**
 * One YouTube IFrame player for the whole activity, hosted off screen by [HiddenPlayerHost]. As a
 * lifecycle observer it pauses when the activity stops: no background playback.
 *
 * If the WebView's renderer dies, the view is thrown away and a new one is built, instead of
 * letting WebView take the whole app down with it.
 */
@Composable
fun rememberYouTubePlayerView(controller: PlayerController): YouTubePlayerView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var generation by remember { mutableIntStateOf(0) }
    val holder = remember(generation) {
        PlayerHolder(context, controller) {
            controller.onPlayerCrashed()
            generation++
        }
    }
    DisposableEffect(holder, lifecycle) {
        lifecycle.addObserver(holder.view)
        onDispose {
            lifecycle.removeObserver(holder.view)
            holder.player?.let(controller::detach)
            (holder.view.parent as? ViewGroup)?.removeView(holder.view)
            holder.view.release()
        }
    }
    return holder.view
}

private class PlayerHolder(context: Context, controller: PlayerController, onRendererGone: () -> Unit) {
    var player: YouTubePlayer? = null
        private set

    val view = YouTubePlayerView(context).apply {
        enableAutomaticInitialization = false
        findWebView()?.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onRendererGone()
                return true
            }
        }
        val options = IFramePlayerOptions.Builder(context)
            .controls(0)
            .rel(0)
            .ivLoadPolicy(3)
            .ccLoadPolicy(0)
            .build()
        initialize(
            object : AbstractYouTubePlayerListener() {
                override fun onReady(youTubePlayer: YouTubePlayer) {
                    player = youTubePlayer
                    controller.attach(youTubePlayer)
                }
                override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) =
                    controller.onStateChange(state)
                override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) = controller.onSecond(second)
                override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) = controller.onDuration(duration)
                override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) =
                    controller.onError(error)
            },
            true,
            options,
        )
    }
}

private fun View.findWebView(): WebView? = when (this) {
    is WebView -> this
    is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findWebView() }
    else -> null
}

/** Shows the shared player view here, taking it from wherever it was before. */
@Composable
fun PlayerSurface(view: YouTubePlayerView, modifier: Modifier = Modifier) {
    // Keyed on the view: a replacement view (after a renderer crash) needs a new AndroidView.
    key(view) {
        AndroidView(
            factory = {
                (view.parent as? ViewGroup)?.removeView(view)
                // WRAP_CONTENT makes the view force 16:9; fill the box so the square size holds.
                view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                view
            },
            modifier = modifier,
        )
    }
}

/**
 * Keeps the shared player laid out at [MinPlayerSize] but pushed outside the window, so the
 * IFrame keeps playing while the UI shows the cover and logo instead of the video. It stays at
 * one place in the tree, so the WebView is never re-parented and playback never restarts.
 */
@Composable
fun HiddenPlayerHost(view: YouTubePlayerView) {
    PlayerSurface(
        view,
        Modifier
            .offset(x = -(MinPlayerSize + 64.dp), y = -(MinPlayerSize + 64.dp))
            .size(MinPlayerSize),
    )
}
