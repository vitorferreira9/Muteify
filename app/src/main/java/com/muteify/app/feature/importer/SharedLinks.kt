package com.muteify.app.feature.importer

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.muteify.app.MainActivity
import com.muteify.app.data.share.PlaylistCode
import com.muteify.app.navigation.OpenRequests
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A link shared to Muteify from another app (Spotify's or YouTube's Share menu), waiting for
 * the Import screen to read it. Lives in the process, so it survives the hop from
 * [ShareLinkActivity] to [MainActivity].
 */
object SharedLinks {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    private val url = Regex("""https?://\S+""")
    private val spotifyUri = Regex("""spotify:[a-z]+:[A-Za-z0-9]+""")

    /**
     * The link or Muteify code inside [text]; apps often add words around it ("Listen to … on
     * Spotify"), and a scanned QR code wraps the code in `muteify://p/`.
     */
    fun linkIn(text: String): String? =
        PlaylistCode.find(text) ?: url.find(text)?.value ?: spotifyUri.find(text)?.value

    /** Keeps the link inside shared text for the Import screen. */
    fun receive(text: String?): Boolean {
        val link = text?.let(::linkIn) ?: return false
        _pending.value = link
        return true
    }

    /** The Import screen took the link. */
    fun consume(link: String) {
        _pending.compareAndSet(link, null)
    }
}

/**
 * Invisible stop for everything that opens Muteify from outside: a link shared from another
 * app's Share menu, a playlist QR code from another Muteify scanned with the camera, and the
 * launcher shortcuts. It keeps what was asked and brings the app's own task to
 * the front, so the player and its activity are never opened a second time inside the app the
 * link came from, and music playing now does not stop.
 */
class ShareLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val received = when (intent?.action) {
            Intent.ACTION_SEND -> SharedLinks.receive(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> OpenRequests.receive(intent.data) || SharedLinks.receive(intent.dataString)
            else -> false
        }
        if (received) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            )
        }
        finish()
    }
}
