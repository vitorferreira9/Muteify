package com.muteify.app.feature.common

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.Track

/** What is known of a song to open its album and its artists: the ids when the catalog linked them. */
data class SongCredits(
    val title: String,
    val artist: String,
    val album: String? = null,
    val albumId: String? = null,
    val artistIds: Map<String, String> = emptyMap(),
    val trackId: Long = 0,
) {
    /** The names in "A, B", one by one; "Tyler, The Creator" is one name. */
    val artists: List<String>
        get() = artist.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .fold(emptyList()) { names, part ->
                if (names.isNotEmpty() && part.startsWith("the ", ignoreCase = true)) {
                    names.dropLast(1) + "${names.last()}, $part"
                } else {
                    names + part
                }
            }
}

fun Track.credits() = SongCredits(title, artist, album, trackId = id)

fun QueueItem.credits() = SongCredits(title, artist, trackId = trackId)

/** A video's own title and channel say little: its artist and song are read from its title. */
fun RemoteSong.credits(): SongCredits {
    val track = YouTubeImporter.toTrack(this, MusicProvider.YOUTUBE_MUSIC, album)
    return SongCredits(track.title, track.artist, album, albumId, artistIds)
}

/** Opens the pages a song leads to, from any screen, sheet or the player; given by the app shell. */
class SongLinks(
    val openAlbum: (SongCredits) -> Unit,
    val openArtist: (song: SongCredits, name: String) -> Unit,
)

val LocalSongLinks = staticCompositionLocalOf<SongLinks?> { null }

/** The artists of a song in one line; each name opens its page. */
@Composable
fun ArtistLinks(credits: SongCredits, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val links = LocalSongLinks.current
    val text = remember(credits, links) {
        buildAnnotatedString {
            credits.artists.forEachIndexed { i, name ->
                if (i > 0) append(", ")
                if (links == null) {
                    append(name)
                } else {
                    withLink(LinkAnnotation.Clickable("artist-$i") { links.openArtist(credits, name) }) { append(name) }
                }
            }
        }
    }
    Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
