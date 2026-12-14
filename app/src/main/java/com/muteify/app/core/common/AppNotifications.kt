package com.muteify.app.core.common

/**
 * Every notification the app posts, in one place, so two of them never share an id and a
 * channel id is never reused for something else.
 */
object AppNotifications {
    /** The media notification of the playback service. */
    const val PLAYBACK_ID = 1
    const val PLAYBACK_CHANNEL = "playback"

    /** Progress of offline downloads, shown while the worker runs. */
    const val DOWNLOADS_ID = 2
    const val DOWNLOADS_CHANNEL = "downloads"
}
