package com.muteify.app.feature.player

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.muteify.app.core.playback.PlayerController
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

/** The activity's [PlayerFrame], created with the app shell and released with it. */
@Composable
fun rememberYouTubePlayerView(controller: PlayerController): PlayerFrame {
    val context = LocalContext.current
    val frame = remember(controller) { PlayerFrame(context, controller) }
    DisposableEffect(frame) { onDispose { frame.release() } }
    return frame
}

/**
 * Holds the one YouTube IFrame player of the activity. The player is not a lifecycle
 * observer (the library's observer pauses on stop) and has background playback on, so music
 * goes on with the screen off; [com.muteify.app.core.playback.PlaybackService] keeps the app
 * alive meanwhile.
 *
 * If the WebView's renderer dies, the player view is thrown away and a new one is built,
 * instead of letting WebView take the whole app down with it. That swap happens here, in
 * plain views: Compose does not recompose while the app is in the background, and the next
 * song must still start with the screen off.
 */
class PlayerFrame(context: Context, private val controller: PlayerController) : FrameLayout(context) {
    private var holder: PlayerHolder? = null

    /** A video that never starts gets a fresh player, as reopening the app would give it. */
    private val rebuildWhenStuck: () -> Unit = { post { rebuild() } }

    init {
        rebuild()
        controller.onPlayerStuck = rebuildWhenStuck
    }

    private fun rebuild() {
        holder?.let(::dispose)
        holder = PlayerHolder(context, controller) {
            // Called from WebView's callback; swap the view after it returns.
            post {
                controller.onPlayerCrashed()
                rebuild()
            }
        }.also { addView(it.view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
    }

    private fun dispose(old: PlayerHolder) {
        old.player?.let(controller::detach)
        removeView(old.view)
        old.view.release()
    }

    fun release() {
        // A newer frame (activity recreated) may already have taken over the hook.
        if (controller.onPlayerStuck === rebuildWhenStuck) controller.onPlayerStuck = {}
        holder?.let(::dispose)
        holder = null
        (parent as? ViewGroup)?.removeView(this)
    }
}

private class PlayerHolder(context: Context, controller: PlayerController, onRendererGone: () -> Unit) {
    var player: YouTubePlayer? = null
        private set

    val view = YouTubePlayerView(context).apply {
        enableAutomaticInitialization = false
        enableBackgroundPlayback(true)
        findWebView()?.let(::keepOneVideoFormat)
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

/**
 * Only the audio is used, but YouTube still streams a video beside it and keeps switching
 * that video's format as the connection changes. A switch that changes codec (VP9 to AV1)
 * makes the device rebuild its video decoder, and Chromium stops the audio meanwhile: the
 * short hiccup heard some seconds into a song. A script run in YouTube's frame, before the
 * player loads, reports AV1 and every video size above 144p as unsupported, so the player
 * starts at 144p and has nothing to switch to. Audio formats are left alone.
 */
private fun keepOneVideoFormat(webView: WebView) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
    WebViewCompat.addDocumentStartJavaScript(webView, ONE_VIDEO_FORMAT_JS, YouTubeOrigins)
}

private val YouTubeOrigins = setOf("https://www.youtube.com", "https://www.youtube-nocookie.com")

private const val ONE_VIDEO_FORMAT_JS = """
(function() {
  var ms = window.MediaSource;
  if (!location.pathname.startsWith('/embed/') || !ms || !ms.isTypeSupported) return;
  var supported = ms.isTypeSupported.bind(ms);
  function param(type, pattern) {
    var m = pattern.exec(type);
    return m ? +m[1] : 0;
  }
  ms.isTypeSupported = function(type) {
    var ok = supported(type);
    if (ok && /^video\//.test(type)) {
      var w = param(type, /width=(\d+)/), h = param(type, /height=(\d+)/);
      if (/av01/.test(type)) ok = false;
      // Rejecting a huge size makes the player ask about each format's own size.
      else if (w > 4096 || h > 4096) ok = false;
      else if (w && h && w * h > 256 * 144) ok = false;
    }
    return ok;
  };
  var mc = navigator.mediaCapabilities;
  if (mc && mc.decodingInfo) {
    var decodingInfo = mc.decodingInfo.bind(mc);
    mc.decodingInfo = function(config) {
      var v = config && config.video;
      if (v && /av01/.test(v.contentType)) {
        return Promise.resolve({ supported: false, smooth: false, powerEfficient: false });
      }
      return decodingInfo(config);
    };
  }
})();
"""

private fun View.findWebView(): WebView? = when (this) {
    is WebView -> this
    is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findWebView() }
    else -> null
}

/**
 * Keeps the shared player laid out at [MinPlayerSize] but pushed outside the window, so the
 * IFrame keeps playing while the UI shows the cover instead of the video. It stays at one
 * place in the tree, so the WebView is never re-parented and playback never restarts.
 */
@Composable
fun HiddenPlayerHost(frame: PlayerFrame) {
    AndroidView(
        factory = {
            (frame.parent as? ViewGroup)?.removeView(frame)
            frame
        },
        modifier = Modifier
            .offset(x = -(MinPlayerSize + 64.dp), y = -(MinPlayerSize + 64.dp))
            .size(MinPlayerSize),
    )
}
