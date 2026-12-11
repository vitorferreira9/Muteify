package com.muteify.app.feature.importer

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.muteify.app.MainActivity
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

    /** Keeps the link inside shared text; apps often add words around it ("Listen to … on Spotify"). */
    fun receive(text: String?): Boolean {
        val link = text?.let { url.find(it)?.value ?: spotifyUri.find(it)?.value } ?: return false
        _pending.value = link
        return true
    }

    /** The Import screen took the link. */
    fun consume(link: String) {
        _pending.compareAndSet(link, null)
    }
}

/**
 * Invisible stop on the Share menu: it keeps the shared link and brings the app's own task to
 * the front, so the player and its activity are never opened a second time inside the app the
 * link came from.
 */
class ShareLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == Intent.ACTION_SEND && SharedLinks.receive(intent.getStringExtra(Intent.EXTRA_TEXT))) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            )
        }
        finish()
    }
}
