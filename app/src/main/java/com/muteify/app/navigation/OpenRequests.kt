package com.muteify.app.navigation

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A screen asked for from outside the app: a launcher shortcut (touch and hold the icon).
 * They arrive as `muteify://open/...` links at the share trampoline, wait here, and
 * [MuteifyApp] opens the screen once it is on screen (after onboarding, on a cold start).
 */
object OpenRequests {

    sealed interface Request {
        data object Liked : Request
        data object Search : Request
        data object Import : Request
        data class Playlist(val id: Long) : Request
    }

    const val SCHEME = "muteify"
    const val HOST = "open"

    private val _pending = MutableStateFlow<Request?>(null)
    val pending: StateFlow<Request?> = _pending.asStateFlow()

    /** The link of a shortcut to [request]. */
    fun uri(request: Request): Uri = Uri.parse(
        "$SCHEME://$HOST/" + when (request) {
            Request.Liked -> "liked"
            Request.Search -> "search"
            Request.Import -> "import"
            is Request.Playlist -> "playlist/${request.id}"
        },
    )

    /** Keeps the request [uri] holds; false when it is not one. */
    fun receive(uri: Uri?): Boolean {
        if (uri?.scheme != SCHEME || uri.host != HOST) return false
        val parts = uri.pathSegments
        _pending.value = when (parts.firstOrNull()) {
            "liked" -> Request.Liked
            "search" -> Request.Search
            "import" -> Request.Import
            "playlist" -> parts.getOrNull(1)?.toLongOrNull()?.let(Request::Playlist)
            else -> null
        } ?: return false
        return true
    }

    fun consume(request: Request) {
        _pending.compareAndSet(request, null)
    }
}
