package com.muteify.app.data.importer

import androidx.annotation.StringRes
import com.muteify.app.core.common.UiText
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
)

/** Failure with a message meant for the user. */
class ImportException(val text: UiText, cause: Throwable? = null) : Exception(text.toString(), cause) {
    constructor(@StringRes message: Int, vararg args: Any) : this(UiText.of(message, *args))
}
