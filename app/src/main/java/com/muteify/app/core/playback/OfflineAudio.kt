package com.muteify.app.core.playback

import java.io.File

/** A song kept on the device: its audio [file], and the YouTube video it came from. */
data class OfflineTrack(val file: File, val videoId: String?)

/** Where the player finds songs that play without the network. */
fun interface OfflineAudio {
    /** The downloaded audio of library track [trackId], or null when it is not on the device. */
    suspend fun find(trackId: Long): OfflineTrack?
}
