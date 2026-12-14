package com.muteify.app.data.importer

import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MusicProvider

/** Playlist metadata read from a provider, shown for confirmation before it is saved. */
data class ImportedPlaylist(
    val title: String,
    val owner: String?,
    val artworkUrl: String?,
    val provider: MusicProvider,
    val sourceUrl: String,
    val tracks: List<ImportedTrack>,
    /** Entries skipped because they are private, deleted or unavailable. */
    val skipped: Int = 0,
    /** True when the provider caps what can be read and the list has more tracks. */
    val truncated: Boolean = false,
    /** Track count the provider reports for a truncated list, when known. */
    val totalAvailable: Int? = null,
    /**
     * Shared from another Muteify: saved as a playlist of the user's own (no source to sync,
     * songs can be added and moved), and shown as coming from Muteify.
     */
    val shared: Boolean = false,
)

