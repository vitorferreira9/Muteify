package com.muteify.app.data.repository

import androidx.room.withTransaction
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.playlistCoverFrom
import com.muteify.app.core.common.textKey
import com.muteify.app.core.database.MuteifyDatabase
import com.muteify.app.core.database.dao.PlaylistSummaryRow
import com.muteify.app.core.database.dao.TrackRow
import com.muteify.app.core.database.entity.AlbumEntity
import com.muteify.app.core.database.entity.ArtistEntity
import com.muteify.app.core.database.entity.FavoriteEntity
import com.muteify.app.core.database.entity.PlaybackHistoryEntity
import com.muteify.app.core.database.entity.PlaylistEntity
import com.muteify.app.core.database.entity.PlaylistFolderEntity
import com.muteify.app.core.database.entity.PlaylistTrackEntity
import com.muteify.app.core.database.entity.TrackEntity
import com.muteify.app.core.playback.FavoriteStore
import com.muteify.app.domain.model.AlbumSummary
import com.muteify.app.domain.model.ArtistSummary
import com.muteify.app.domain.model.ImportedTrack
import com.muteify.app.domain.model.MixSeed
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.PlaylistEntry
import com.muteify.app.domain.model.PlaylistFolder
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Single entry point to the on-device library. All data lives in the local Room database. */
class LibraryRepository(
    private val database: MuteifyDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : FavoriteStore {
    private val tracks = database.trackDao()
    private val playlists = database.playlistDao()

    fun observePlaylists(limit: Int = Int.MAX_VALUE): Flow<List<PlaylistSummary>> =
        playlists.observeSummaries(limit).map { rows -> rows.map { it.toModel() } }

    fun observePlaylist(id: Long): Flow<PlaylistSummary?> =
        playlists.observeSummary(id).map { it?.toModel() }

    fun observePlaylistEntries(id: Long): Flow<List<PlaylistEntry>> =
        playlists.observeTracks(id).map { rows ->
            rows.map { PlaylistEntry(it.position, it.track.toModel(it.isFavorite), it.userAdded) }
        }

    fun observeRecentTracks(limit: Int): Flow<List<Track>> = tracks.observeRecent(limit).map(::toTracks)

    suspend fun track(id: Long): Track? = tracks.findById(id)?.toModel(isFavorite = tracks.isFavorite(id))

    /** Songs the user listened to, latest first, each once. */
    fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> = tracks.observeRecentlyPlayed(limit).map(::toTracks)

    /** Artists to offer mixes of, favoring what was played in the last [days] days. */
    fun observeMixSeeds(limit: Int, days: Int = 30): Flow<List<MixSeed>> =
        // Several artist rows can share a main artist ("A, B" and "A, C"): ask for more rows
        // and keep the most played one per main artist.
        tracks.observeMixSeeds(since = clock() - days * 86_400_000L, limit = limit * 3).map { rows ->
            rows.map { MixSeed(it.id, mainArtist(it.name), it.seedTrackId, it.artworkUri) }
                .distinctBy { it.artistName.lowercase() }
                .take(limit)
        }

    /** Records a listen: the history behind "Recently played" and, later, the mixes. */
    suspend fun recordPlay(trackId: Long, positionMs: Long, completed: Boolean, source: String? = null) =
        tracks.insertPlay(
            PlaybackHistoryEntity(trackId = trackId, playedAt = clock(), positionMs = positionMs, completed = completed, source = source),
        )

    /**
     * [count] playlists for the Home grid: the most played in the last [days] days first, then
     * the most recently updated, so the grid is full even before anything was played.
     */
    fun observeMostPlayedPlaylists(count: Int = 8, days: Int = 30): Flow<List<PlaylistSummary>> =
        combine(playlists.observeMostPlayedIds(clock() - days * 86_400_000L, count), observePlaylists()) { ids, all ->
            mostPlayedFirst(ids, all, count)
        }

    fun observeFolders(): Flow<List<PlaylistFolder>> =
        playlists.observeFolders().map { rows ->
            rows.map { PlaylistFolder(it.folder.id, it.folder.name, it.playlistCount, it.folder.pinnedAt != null) }
        }

    suspend fun createFolder(name: String): Long =
        playlists.insertFolder(PlaylistFolderEntity(name = name.trim(), createdAt = clock()))

    suspend fun renameFolder(id: Long, name: String) = playlists.renameFolder(id, name.trim())

    suspend fun deleteFolder(id: Long) = playlists.deleteFolder(id)

    suspend fun setFolderPinned(id: Long, pinned: Boolean) = playlists.setFolderPinned(id, clock().takeIf { pinned })

    suspend fun setPlaylistPinned(id: Long, pinned: Boolean) = playlists.setPinned(id, clock().takeIf { pinned })

    /** Puts the playlist in [folderId], or back at the top level when null. */
    suspend fun moveToFolder(playlistId: Long, folderId: Long?) = playlists.moveToFolder(playlistId, folderId)

    fun observeFavorites(): Flow<List<Track>> = tracks.observeFavorites().map(::toTracks)

    fun observeArtistTracks(artistId: Long): Flow<List<Track>> = tracks.observeByArtist(artistId).map(::toTracks)

    fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = tracks.observeByAlbum(albumId).map(::toTracks)

    fun observeArtists(): Flow<List<ArtistSummary>> =
        tracks.observeArtists().map { rows -> rows.map { ArtistSummary(it.id, it.name, it.trackCount) } }

    fun observeAlbums(): Flow<List<AlbumSummary>> =
        tracks.observeAlbums().map { rows -> rows.map { AlbumSummary(it.id, it.title, it.artistName, it.trackCount, it.artworkUri) } }

    /** Songs matching [query] that are favorited or in a playlist. */
    fun searchSavedTracks(query: String, limit: Int = 50): Flow<List<Track>> =
        tracks.searchSaved(textKey(query), limit).map(::toTracks)

    /** Songs matching [query] that were played but not kept, latest first. */
    fun searchPlayedTracks(query: String, limit: Int = 20): Flow<List<Track>> =
        tracks.searchPlayed(textKey(query), limit).map(::toTracks)

    fun searchPlaylists(query: String): Flow<List<PlaylistSummary>> =
        playlists.search(query.trim()).map { rows -> rows.map { it.toModel() } }

    override fun observeIsFavorite(trackId: Long): Flow<Boolean> = tracks.observeIsFavorite(trackId)

    override suspend fun setFavorite(trackId: Long, favorite: Boolean) {
        if (favorite) tracks.addFavorite(FavoriteEntity(trackId, clock())) else tracks.removeFavorite(trackId)
    }

    /** Creates an empty playlist of the user's own. */
    suspend fun createPlaylist(name: String): Long {
        val now = clock()
        return playlists.insertPlaylist(
            PlaylistEntity(name = name.trim(), sourceProvider = LOCAL_SOURCE, sourceUrl = "", createdAt = now, updatedAt = now),
        )
    }

    /** Appends a track (found or added to the library) to the end of a playlist. */
    suspend fun addToPlaylist(playlistId: Long, item: ImportedTrack) = database.withTransaction {
        val now = clock()
        val trackId = findOrInsertTrack(item, now)
        playlists.insertEntries(listOf(PlaylistTrackEntity(playlistId, playlists.nextPosition(playlistId), trackId, userAdded = true)))
        playlists.touch(playlistId, now)
        refreshOwnCover(playlistId)
    }

    /** Appends a library track to the end of a playlist. */
    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) = database.withTransaction {
        playlists.insertEntries(listOf(PlaylistTrackEntity(playlistId, playlists.nextPosition(playlistId), trackId, userAdded = true)))
        playlists.touch(playlistId, clock())
        refreshOwnCover(playlistId)
    }

    /** Removes the entry at [index] (playlist order); later entries move up one place. */
    suspend fun removeFromPlaylist(playlistId: Long, index: Int) = rewriteEntries(playlistId) { ids ->
        if (index in ids.indices) ids.removeAt(index)
    }

    /** Moves the entry at [from] to [to] (both in playlist order). */
    suspend fun moveInPlaylist(playlistId: Long, from: Int, to: Int) = rewriteEntries(playlistId) { ids ->
        if (from in ids.indices && to in ids.indices && from != to) ids.add(to, ids.removeAt(from))
    }

    /** Stores the playlist's entries in [order], which names every current place once. */
    suspend fun arrangePlaylist(playlistId: Long, order: List<Int>) = rewriteEntries(playlistId) { entries ->
        val before = entries.toList()
        if (order.size != before.size) return@rewriteEntries
        entries.clear()
        order.mapTo(entries) { before[it] }
    }

    /** Removes the entries at [indices] (playlist order) and hands them over, to be put back. */
    suspend fun removeEntries(playlistId: Long, indices: Set<Int>): RemovedEntries {
        val removed = mutableListOf<IndexedValue<PlaylistTrackEntity>>()
        rewriteEntries(playlistId) { entries ->
            removed += entries.withIndex().filter { it.index in indices }
            removed.asReversed().forEach { entries.removeAt(it.index) }
        }
        return RemovedEntries(playlistId, removed)
    }

    /** Puts back what [removeEntries] took, each in its old place. */
    suspend fun restoreEntries(removed: RemovedEntries) = rewriteEntries(removed.playlistId) { entries ->
        removed.entries.forEach { entries.add(it.index.coerceAtMost(entries.size), it.value) }
    }

    suspend fun setPlaylistDescription(id: Long, description: String) =
        playlists.setDescription(id, description.trim().ifEmpty { null }, clock())

    /** Applies [change] to the ordered track ids and stores them again with positions 0..n-1. */
    private suspend fun rewriteEntries(playlistId: Long, change: (MutableList<PlaylistTrackEntity>) -> Unit) = database.withTransaction {
        val entries = playlists.entries(playlistId).toMutableList()
        val before = entries.toList()
        change(entries)
        if (entries == before) return@withTransaction
        playlists.clearEntries(playlistId)
        playlists.insertEntries(entries.mapIndexed { i, entry -> entry.copy(position = i) })
        playlists.touch(playlistId, clock())
        refreshOwnCover(playlistId)
    }

    /**
     * A playlist of one's own has no cover of its own: it shows a mosaic of its first four
     * distinct track covers (or the first one). Imported playlists keep their source's cover.
     */
    suspend fun refreshOwnCover(playlistId: Long) {
        val playlist = playlists.findById(playlistId) ?: return
        if (playlist.sourceProvider != LOCAL_SOURCE) return
        val cover = playlistCoverFrom(playlists.trackCovers(playlistId, limit = 4))
        if (cover != playlist.artworkUri) playlists.replaceArtwork(playlistId, cover)
    }

    /** The user's own image for a playlist; null goes back to the cover it has by itself. */
    suspend fun setOwnCover(playlistId: Long, cover: String?) = playlists.setOwnCover(playlistId, cover)

    /** Every image of the user's that a playlist shows. */
    suspend fun ownCovers(): List<String> = playlists.ownCovers()

    /** The album a song was saved with, if any. */
    suspend fun albumOf(trackId: Long): String? = tracks.findById(trackId)?.albumTitle

    /** Library id for a track from a provider, adding it to the library when new. */
    /**
     * The library id of [item], saving it when new. With [exact], only the same video counts:
     * a live take or clip of a song already saved becomes a track of its own.
     */
    suspend fun trackIdFor(item: ImportedTrack, exact: Boolean = false): Long =
        database.withTransaction { findOrInsertTrack(item, clock(), exact) }

    /** Saved playlist imported from [url], if any. */
    suspend fun playlistIdBySource(url: String): Long? = playlists.idBySourceUrl(url)

    suspend fun renamePlaylist(id: Long, name: String) = playlists.rename(id, name.trim(), clock())

    suspend fun deletePlaylist(id: Long) = playlists.delete(id)

    /**
     * Saves an imported playlist in one transaction. Tracks already in the library (same
     * provider id, or same normalized title and artist) are reused instead of duplicated;
     * playlist order and repeated entries are kept as given. With [own] (a playlist shared
     * from another Muteify) it becomes a playlist of the user's own: no source to sync, and a
     * mosaic cover.
     */
    suspend fun saveImportedPlaylist(
        name: String,
        provider: MusicProvider,
        sourceUrl: String,
        items: List<ImportedTrack>,
        description: String? = null,
        artworkUrl: String? = null,
        own: Boolean = false,
    ): Long = database.withTransaction {
        val now = clock()
        val playlistId = playlists.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description,
                artworkUri = if (own) null else artworkUrl,
                sourceProvider = if (own) LOCAL_SOURCE else provider.id,
                sourceUrl = if (own) "" else sourceUrl,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val entries = items.mapIndexed { index, item ->
            PlaylistTrackEntity(playlistId = playlistId, position = index, trackId = findOrInsertTrack(item, now))
        }
        playlists.insertEntries(entries)
        if (own) refreshOwnCover(playlistId)
        playlistId
    }

    /**
     * What sharing playlist [id] needs: its name, its songs in order and, for an imported
     * playlist the user did not add songs to, the link it came from. Null when it is gone.
     */
    suspend fun playlistForSharing(id: Long): PlaylistForSharing? {
        val playlist = playlists.findById(id) ?: return null
        val entries = playlists.entries(id)
        val source = playlist.sourceUrl.takeIf { playlist.sourceProvider != LOCAL_SOURCE && it.isNotBlank() }
        return PlaylistForSharing(
            name = playlist.name,
            sourceUrl = source?.takeIf { entries.none { it.userAdded } },
            trackIds = entries.map { it.trackId },
        )
    }

    /** Source URL of a saved playlist, or null when it no longer exists. */
    suspend fun playlistSourceUrl(id: Long): String? = playlists.findById(id)?.sourceUrl

    /** Source ids of [provider]'s tracks that already have a cover, so a resync skips them. */
    suspend fun sourceIdsWithArtwork(provider: MusicProvider): Set<String> =
        tracks.sourceIdsWithArtwork(provider.id).toHashSet()

    /**
     * What a resync to [items] would change, without changing anything: null when the
     * source lists the same songs in the same order. Songs the user added are left out.
     */
    suspend fun previewResync(id: Long, items: List<ImportedTrack>): SyncChange? {
        val before = playlists.entries(id).filterNot { it.userAdded }.map { it.trackId }
        // A song not in the library yet gets a stand-in id below zero, one per position.
        val after = items.mapIndexed { i, item -> findTrackId(item) ?: -(i + 1L) }
        return if (after == before) null else SyncChange.between(before, after)
    }

    /**
     * Makes a playlist match what its source lists now, in one transaction. The source's
     * songs follow its order and duplicates; songs the user added keep their places, and the
     * source's move down around them. Tracks that left stay in the library. Returns how many
     * tracks came in and went out, or null when nothing changed.
     */
    suspend fun resyncPlaylist(id: Long, items: List<ImportedTrack>, artworkUrl: String?): SyncChange? =
        database.withTransaction {
            val now = clock()
            // The cover may change without the tracks changing; the name is left alone,
            // since the user may have renamed the playlist.
            artworkUrl?.let { playlists.setArtwork(id, it) }
            val current = playlists.entries(id)
            val source = items.map { findOrInsertTrack(it, now) }
            val merged = mergeUserEntries(current, source)
            if (merged.map { it.trackId to it.userAdded } == current.map { it.trackId to it.userAdded }) return@withTransaction null
            playlists.clearEntries(id)
            playlists.insertEntries(merged.mapIndexed { i, entry -> entry.copy(playlistId = id, position = i) })
            playlists.touch(id, now)
            SyncChange.between(current.filterNot { it.userAdded }.map { it.trackId }, source)
        }

    /** The library id of [item] when it is already saved; saves nothing. */
    private suspend fun findTrackId(item: ImportedTrack): Long? =
        item.provider?.let { provider -> item.externalId?.let { tracks.trackIdBySource(provider, it) } }
            ?: tracks.trackIdByKeys(textKey(item.title), textKey(item.artist))

    private suspend fun findOrInsertTrack(item: ImportedTrack, now: Long, exact: Boolean = false): Long {
        val titleKey = textKey(item.title)
        val artistKey = textKey(item.artist)
        val existing = item.provider?.let { provider ->
            item.externalId?.let { tracks.trackIdBySource(provider, it) }
        } ?: if (exact) null else tracks.trackIdByKeys(titleKey, artistKey)
        if (existing != null) {
            item.artworkUrl?.let { tracks.fillArtwork(existing, it) }
            return existing
        }

        val artistId = artistIdFor(item.artist, artistKey)
        val albumId = item.album?.takeIf { it.isNotBlank() }?.let { albumIdFor(it, artistId) }
        return tracks.insertTrack(
            TrackEntity(
                title = item.title,
                titleKey = titleKey,
                artistName = item.artist,
                artistKey = artistKey,
                albumTitle = item.album,
                artistId = artistId,
                albumId = albumId,
                durationMs = item.durationMs,
                isrc = item.isrc,
                artworkUri = item.artworkUrl,
                localUri = null,
                sourceProvider = item.provider,
                sourceExternalId = item.externalId,
                addedAt = now,
            ),
        )
    }

    private suspend fun artistIdFor(name: String, key: String): Long? {
        if (key.isEmpty()) return null
        tracks.artistIdByKey(key)?.let { return it }
        val inserted = tracks.insertArtist(ArtistEntity(name = name.trim(), nameKey = key))
        return if (inserted > 0) inserted else tracks.artistIdByKey(key)
    }

    private suspend fun albumIdFor(title: String, artistId: Long?): Long? {
        val key = textKey(title)
        if (key.isEmpty()) return null
        tracks.albumIdByKey(key, artistId)?.let { return it }
        val inserted = tracks.insertAlbum(AlbumEntity(title = title.trim(), titleKey = key, artistId = artistId))
        return if (inserted > 0) inserted else tracks.albumIdByKey(key, artistId)
    }
}

/** Songs taken out of a playlist, with the places they were in. */
class RemovedEntries(val playlistId: Long, val entries: List<IndexedValue<PlaylistTrackEntity>>)

/** `source_provider` of playlists made in Muteify. */
const val LOCAL_SOURCE = "local"

/** See [LibraryRepository.playlistForSharing]. */
data class PlaylistForSharing(val name: String, val sourceUrl: String?, val trackIds: List<Long>)

/**
 * The source's songs ([source], in its order) around the songs the user added to [current]:
 * each of the user's keeps its index, and the source's fill the other places in order, so a
 * source song at the index of one of the user's moves down one place. User songs past the
 * new end go last, in their order.
 */
internal fun mergeUserEntries(current: List<PlaylistTrackEntity>, source: List<Long>): List<PlaylistTrackEntity> {
    val playlistId = current.firstOrNull()?.playlistId ?: 0
    val user = current.withIndex().filter { it.value.userAdded }
    val result = ArrayList<PlaylistTrackEntity>(source.size + user.size)
    var u = 0
    var s = 0
    while (u < user.size || s < source.size) {
        val userFirst = u < user.size && (s >= source.size || user[u].index <= result.size)
        if (userFirst) {
            result += user[u++].value
        } else {
            result += PlaylistTrackEntity(playlistId, 0, source[s++])
        }
    }
    return result
}

/** Result of a resync that changed the playlist; [added]/[removed] count tracks, not positions. */
data class SyncChange(val added: Int, val removed: Int) {
    companion object {
        /** Distinct tracks that appear only in [after] (added) or only in [before] (removed). */
        fun between(before: List<Long>, after: List<Long>): SyncChange {
            val old = before.toSet()
            val new = after.toSet()
            return SyncChange(added = (new - old).size, removed = (old - new).size)
        }
    }
}

/** "BK, FYE & Nansy" is stored as one artist; the first name is the one to show and search. */
internal fun mainArtist(name: String): String =
    name.split(",", " & ", " feat. ", " ft. ").first().trim().ifEmpty { name }

private fun toTracks(rows: List<TrackRow>): List<Track> = rows.map { it.track.toModel(it.isFavorite) }

private fun TrackEntity.toModel(isFavorite: Boolean) = Track(
    id = id,
    title = title,
    artist = artistName,
    album = albumTitle,
    durationMs = durationMs,
    artworkUrl = artworkUri,
    isFavorite = isFavorite,
)

private fun PlaylistSummaryRow.toModel() = PlaylistSummary(
    id = playlist.id,
    name = playlist.name,
    description = playlist.description,
    sourceLabel = if (playlist.sourceProvider == LOCAL_SOURCE) AppInfo.NAME
    else MusicProvider.fromId(playlist.sourceProvider)?.label ?: playlist.sourceProvider,
    artworkUrl = playlist.ownCover ?: playlist.artworkUri,
    trackCount = trackCount,
    totalDurationMs = totalDurationMs ?: 0L,
    updatedAt = playlist.updatedAt,
    isLocal = playlist.sourceProvider == LOCAL_SOURCE,
    pinned = playlist.pinnedAt != null,
    folderId = playlist.folderId,
    hasOwnCover = playlist.ownCover != null,
)

/** [mostPlayedIds] in order, then the rest of [all] (already latest first), [count] at most. */
internal fun mostPlayedFirst(mostPlayedIds: List<Long>, all: List<PlaylistSummary>, count: Int): List<PlaylistSummary> {
    val byId = all.associateBy { it.id }
    val played = mostPlayedIds.mapNotNull(byId::get)
    val playedIds = played.mapTo(HashSet()) { it.id }
    return (played + all.filterNot { it.id in playedIds }).take(count)
}
