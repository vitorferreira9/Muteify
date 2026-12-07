package com.muteify.app.core.playback

import com.muteify.app.domain.model.Track

/** A library track as a queue entry. */
fun Track.toQueueItem(): QueueItem = QueueItem(id, title, artist, artworkUrl, durationMs)
