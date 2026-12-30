package com.muteify.app.data.ai

import android.media.AudioManager
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.playback.PlaybackContext
import com.muteify.app.core.playback.PlaybackSource
import com.muteify.app.core.playback.PlayerController
import com.muteify.app.core.playback.QueueItem
import com.muteify.app.core.playback.RepeatMode
import com.muteify.app.core.playback.toQueueItem
import com.muteify.app.data.importer.youtube.YouTubeImporter
import com.muteify.app.data.radio.MusicRadio
import com.muteify.app.data.repository.LibraryRepository
import com.muteify.app.data.repository.RemovedEntries
import com.muteify.app.data.repository.mainArtist
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteSong
import com.muteify.app.domain.catalog.SearchKind
import com.muteify.app.domain.model.MusicProvider
import com.muteify.app.domain.model.PlaylistSummary
import com.muteify.app.domain.model.Track
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The liked songs, among the playlist ids. */
private const val LIKED = 0L

/** Songs returned for each search. */
private const val PER_SEARCH = 4
private const val MAX_SEARCHES = 30
private const val PARALLEL_SEARCHES = 4

/** Songs of a playlist the model is shown. */
private const val MAX_LISTED = 300

/** The play history calls what the assistant started this. */
private const val SOURCE = "assistant"

/** A song as the chat draws it. */
data class SongFace(val title: String, val artist: String, val artworkUrl: String?)

/** What the chat shows of one call. */
data class Step(
    /** The tool's name, which picks the icon. */
    val tool: String,
    val title: UiText,
    val detail: List<UiText> = emptyList(),
    val songs: List<SongFace> = emptyList(),
    /** A playlist the user can open from the step. */
    val playlistId: Long? = null,
    /** What was removed, to take it back. */
    val removed: RemovedEntries? = null,
    val done: Boolean = false,
    val failed: Boolean = false,
)

sealed interface Song {
    data class Remote(val song: RemoteSong) : Song
    data class Saved(val track: Track) : Song
}

private fun Song.face() = when (this) {
    is Song.Remote -> SongFace(song.title, song.artistLine, song.thumbnailUrl)
    is Song.Saved -> SongFace(track.title, track.artist, track.artworkUrl)
}

/** The songs the conversation spoke of, so that the model names them by a short ref. */
class Refs {
    private val songs = mutableListOf<Song>()

    fun add(song: Song): String {
        songs += song
        return "s${songs.size}"
    }

    fun get(refs: List<String>): List<Song> = refs.map { ref ->
        ref.removePrefix("s").toIntOrNull()?.let { songs.getOrNull(it - 1) }?.takeIf { ref.startsWith("s") }
            ?: refuse("unknown ref $ref: search or list again")
    }
}

/** A call the tool will not carry out; the message is for the model. */
private fun refuse(why: String): Nothing = throw IllegalArgumentException(why)

/** Small models send one value where a list is asked. */
internal fun strings(value: JsonElement?): List<String> = value.list.mapNotNull { it.string }.ifEmpty { listOfNotNull(value.string) }

internal fun numbers(value: JsonElement?): List<Int> = value.list.mapNotNull { (it.int ?: it.string?.toLongOrNull())?.toInt() }

/** Whether [order] names each of [count] positions once. */
internal fun isOrder(order: List<Int>, count: Int): Boolean =
    order.size == count && order.all { it in 0 until count } && order.toSet().size == count

private val refsSchema = obj("type" to "array", "items" to obj("type" to "string"), "description" to "Song refs from earlier results, such as \"s3\"")
private val idSchema = obj("type" to "integer", "description" to "Playlist id from list_playlists; 0 is the liked songs")
private val text = obj("type" to "string")

private fun positions(what: String) = obj("type" to "array", "items" to obj("type" to "integer"), "description" to what)

private fun tool(name: String, description: String, vararg properties: Pair<String, JsonObject>, required: List<String> = emptyList()) =
    ToolSpec(name, description, obj("type" to "object", "properties" to properties.toMap(), "required" to required))

private val ACTIONS = linkedMapOf(
    "pause" to R.string.ai_action_pause,
    "resume" to R.string.ai_action_resume,
    "next" to R.string.ai_action_next,
    "previous" to R.string.ai_action_previous,
    "stop" to R.string.ai_action_stop,
    "shuffle_on" to R.string.ai_action_shuffle_on,
    "shuffle_off" to R.string.ai_action_shuffle_off,
    "repeat_off" to R.string.ai_action_repeat_off,
    "repeat_all" to R.string.ai_action_repeat_all,
    "repeat_one" to R.string.ai_action_repeat_one,
    "volume" to R.string.ai_action_volume,
)

/**
 * What the assistant can do, and nothing else: each tool is one the model may call, and each
 * call becomes a step the chat shows. Runs on the main thread, which the player requires.
 */
class AssistantTools(
    private val catalog: MusicCatalog,
    private val library: LibraryRepository,
    private val player: PlayerController,
    private val radio: MusicRadio,
    private val audio: AudioManager,
) {
    val specs: List<ToolSpec> = listOf(
        tool(
            "search_songs",
            "Searches the catalog. Send one query per song wanted (\"title artist\"), all in one call. Returns refs to use with the other tools.",
            "queries" to obj("type" to "array", "items" to text),
            required = listOf("queries"),
        ),
        tool(
            "play",
            "Plays now, replacing the queue. Give either refs, or playlist_id to play a playlist of the library.",
            "refs" to refsSchema, "playlist_id" to idSchema, "shuffle" to obj("type" to "boolean"),
        ),
        tool(
            "add_to_queue",
            "Adds songs to the queue without interrupting.",
            "refs" to refsSchema, "next" to obj("type" to "boolean", "description" to "Right after the current song"),
            required = listOf("refs"),
        ),
        tool(
            "player_control",
            "Controls the player.",
            "action" to obj("type" to "string", "enum" to ACTIONS.keys),
            "volume" to obj("type" to "integer", "description" to "0 to 100, with action \"volume\""),
            required = listOf("action"),
        ),
        tool("get_state", "What plays now, the next songs of the queue and the volume."),
        tool("list_playlists", "The playlists of the user's library."),
        tool("get_playlist", "The songs of a playlist, each with its position and a ref.", "playlist_id" to idSchema, required = listOf("playlist_id")),
        tool("get_taste", "The user's main artists, recently played songs and liked songs. Use it for suggestions."),
        tool(
            "create_playlist",
            "Creates a playlist with these songs, in this order.",
            "name" to text, "description" to text, "refs" to refsSchema,
            required = listOf("name", "refs"),
        ),
        tool(
            "edit_playlist",
            "Changes a playlist: rename, add, remove or reorder songs. To organize it, send new_order with every current position, each once, in the order wanted. Do not send new_order together with remove_positions. Imported playlists cannot be reordered.",
            "playlist_id" to idSchema, "name" to text, "description" to text, "add_refs" to refsSchema,
            "remove_positions" to positions("Positions to take out"),
            "new_order" to positions("All current positions, reordered"),
            required = listOf("playlist_id"),
        ),
    )

    /** The step as it starts, before the tool runs. */
    suspend fun stepOf(call: Call): Step {
        val name = call.input["playlist_id"].int?.let { playlistName(it) } ?: UiText.Raw("")
        val title = when (call.name) {
            "search_songs" -> UiText.of(R.string.ai_step_search)
            "play" -> UiText.of(R.string.ai_step_play)
            "add_to_queue" -> UiText.of(R.string.ai_step_queue)
            "player_control" -> UiText.of(R.string.ai_step_control)
            "get_state" -> UiText.of(R.string.ai_step_state)
            "list_playlists" -> UiText.of(R.string.ai_step_playlists)
            "get_playlist" -> UiText.of(R.string.ai_step_playlist, name)
            "get_taste" -> UiText.of(R.string.ai_step_taste)
            "create_playlist" -> UiText.of(R.string.ai_step_create, call.input["name"].string.orEmpty())
            "edit_playlist" -> UiText.of(R.string.ai_step_edit, name)
            else -> UiText.Raw(call.name)
        }
        return Step(call.name, title)
    }

    /** Carries out [call]; [show] updates its step in the chat. */
    suspend fun run(call: Call, refs: Refs, show: ((Step) -> Step) -> Unit): Result<JsonElement> = try {
        val input = call.input
        if (input.string != null) refuse("the arguments were not valid JSON")
        Result.success(
            when (call.name) {
                "search_songs" -> search(input, refs, show)
                "play" -> play(input, refs, show)
                "add_to_queue" -> queue(input, refs, show)
                "player_control" -> control(input, show)
                "get_state" -> state(show)
                "list_playlists" -> listPlaylists(show)
                "get_playlist" -> listSongs(input, refs, show)
                "get_taste" -> taste(refs)
                "create_playlist" -> create(input, refs, show)
                "edit_playlist" -> edit(input, refs, show)
                else -> refuse("there is no tool ${call.name}")
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun playlist(id: Long): PlaylistSummary = library.observePlaylist(id).first() ?: refuse("there is no such playlist")

    private suspend fun playlistName(id: Long): UiText? =
        if (id == LIKED) UiText.of(R.string.ai_liked) else library.observePlaylist(id).first()?.let { UiText.Raw(it.name) }

    private suspend fun tracks(id: Long): List<Track> =
        if (id == LIKED) library.observeFavorites().first() else library.observePlaylistEntries(id).first().map { it.track }

    private suspend fun search(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val queries = strings(input["queries"]).filter { it.isNotBlank() }.take(MAX_SEARCHES)
        if (queries.isEmpty()) refuse("queries is empty")
        show { it.copy(detail = listOf(UiText.Raw(queries.joinToString(" · ")))) }
        val gate = Semaphore(PARALLEL_SEARCHES)
        val found = coroutineScope {
            queries.map { query ->
                async {
                    gate.withPermit {
                        try {
                            Result.success(catalog.search(query, SearchKind.SONGS))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }
            }.awaitAll()
        }
        val faces = mutableListOf<SongFace>()
        val results = queries.zip(found).map { (query, result) ->
            val songs = result.getOrElse { return@map obj("query" to query, "error" to "the search failed") }
            val listed = songs.take(PER_SEARCH).mapIndexed { i, remote ->
                val song = Song.Remote(remote)
                if (i == 0) faces += song.face()
                listed(refs.add(song), song.face())
            }
            obj("query" to query, "songs" to listed)
        }
        if (faces.isEmpty()) refuse("nothing found")
        show { it.copy(songs = faces) }
        return obj("results" to results)
    }

    private fun listed(ref: String, face: SongFace) = obj("ref" to ref, "title" to face.title, "artist" to face.artist)

    private fun item(song: Song): QueueItem = when (song) {
        is Song.Remote -> radio.queueItem(song.song)
        is Song.Saved -> song.track.toQueueItem()
    }

    private suspend fun play(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val shuffle = input["shuffle"].flag
        val id = input["playlist_id"].int
        val songs: List<Song>
        var source = SOURCE
        var context: PlaybackContext? = null
        if (id != null) {
            val name = if (id == LIKED) null else playlist(id).name
            songs = tracks(id).map { Song.Saved(it) }
            if (id != LIKED) {
                source = PlaybackSource.playlist(id)
                context = PlaybackContext(PlaybackContext.Kind.PLAYLIST, name.orEmpty())
            }
        } else {
            songs = refs.get(strings(input["refs"]))
        }
        if (songs.isEmpty()) refuse("there are no songs to play")
        show { it.copy(songs = songs.map(Song::face), playlistId = id?.takeIf { p -> p != LIKED }) }
        player.play(songs.map(::item), if (shuffle == true) songs.indices.random() else 0, source, context)
        shuffle?.let(player::setShuffle)
        return obj("playing" to songs.size)
    }

    private fun queue(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val songs = refs.get(strings(input["refs"]))
        show { it.copy(songs = songs.map(Song::face)) }
        val items = songs.map(::item)
        // Each goes right after the current one, so the last goes first.
        if (input["next"].flag == true) items.asReversed().forEach(player::playNext) else items.forEach(player::addToQueue)
        return obj("added" to songs.size)
    }

    private fun volume(): Int {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
    }

    private fun control(input: JsonElement, show: ((Step) -> Step) -> Unit): JsonElement {
        val action = input["action"].string.orEmpty()
        val label = ACTIONS[action] ?: refuse("unknown action")
        var detail = UiText.of(label)
        when (action) {
            "pause" -> player.pause()
            "resume" -> player.resume()
            "next" -> player.next()
            "previous" -> player.previous(restartFirst = false)
            "stop" -> player.stop()
            "shuffle_on" -> player.setShuffle(true)
            "shuffle_off" -> player.setShuffle(false)
            "volume" -> {
                val volume = (input["volume"].int ?: refuse("volume is missing")).coerceIn(0, 100).toInt()
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * max / 100f).roundToInt(), 0)
                detail = UiText.of(label, volume)
            }
            else -> {
                val wanted = when (action) {
                    "repeat_all" -> RepeatMode.ALL
                    "repeat_one" -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                }
                repeat(RepeatMode.entries.size - 1) { if (player.state.value.repeat != wanted) player.cycleRepeat() }
            }
        }
        show { it.copy(detail = listOf(detail)) }
        return obj("done" to action)
    }

    private fun state(show: ((Step) -> Step) -> Unit): JsonElement {
        val state = player.state.value
        fun song(item: QueueItem) = obj("title" to item.title, "artist" to item.artist)
        state.current?.let { now -> show { it.copy(detail = listOf(UiText.Raw("${now.title} · ${now.artist}"))) } }
        return obj(
            "now" to state.current?.let(::song),
            "playing" to state.isPlaying,
            "next" to state.queue.drop(state.index + 1).take(10).map(::song),
            "volume" to volume(),
        )
    }

    private suspend fun listPlaylists(show: ((Step) -> Step) -> Unit): JsonElement {
        val playlists = library.observePlaylists().first()
        val liked = library.observeFavorites().first().size
        show { it.copy(detail = listOf(UiText.Raw(playlists.joinToString(" · ") { p -> p.name }))) }
        return obj(
            "liked_songs" to obj("playlist_id" to LIKED, "songs" to liked),
            "playlists" to playlists.map {
                obj("playlist_id" to it.id, "name" to it.name, "songs" to it.trackCount, "imported" to !it.isLocal)
            },
        )
    }

    private suspend fun listSongs(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val id = input["playlist_id"].int ?: refuse("playlist_id is missing")
        val name = if (id == LIKED) "Liked songs" else playlist(id).name
        val tracks = tracks(id)
        val songs = tracks.take(MAX_LISTED).mapIndexed { position, track ->
            val ref = refs.add(Song.Saved(track))
            obj("position" to position, "ref" to ref, "title" to track.title, "artist" to track.artist, "album" to track.album)
        }
        show {
            it.copy(
                detail = listOf(UiText.Plural(R.plurals.ai_song_count, tracks.size)),
                playlistId = id.takeIf { p -> p != LIKED },
            )
        }
        return obj("name" to name, "total" to tracks.size, "songs" to songs)
    }

    private suspend fun taste(refs: Refs): JsonElement {
        val recent = library.observeRecentlyPlayed(25).first()
        val liked = library.observeFavorites().first()
        val artists = (recent + liked).groupingBy { mainArtist(it.artist) }.eachCount()
            .entries.sortedByDescending { it.value }.take(20).map { it.key }
        fun songs(tracks: List<Track>) = tracks.map { listed(refs.add(Song.Saved(it)), Song.Saved(it).face()) }
        return obj("main_artists" to artists, "recently_played" to songs(recent), "liked" to songs(liked.take(25)))
    }

    private suspend fun add(playlistId: Long, songs: List<Song>) {
        for (song in songs) {
            when (song) {
                is Song.Saved -> library.addTrackToPlaylist(playlistId, song.track.id)
                is Song.Remote -> library.addToPlaylist(
                    playlistId,
                    YouTubeImporter.toTrack(song.song, MusicProvider.YOUTUBE_MUSIC, album = song.song.album),
                )
            }
        }
    }

    private suspend fun create(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val name = input["name"].string?.trim()?.takeIf { it.isNotEmpty() } ?: refuse("name is missing")
        // Checked before the playlist exists, so that a wrong ref leaves none behind.
        val songs = refs.get(strings(input["refs"]))
        if (songs.isEmpty()) refuse("refs is empty: search for the songs first")
        val id = library.createPlaylist(name)
        add(id, songs)
        input["description"].string?.let { library.setPlaylistDescription(id, it) }
        show { it.copy(songs = songs.map(Song::face), playlistId = id) }
        return obj("playlist_id" to id, "songs" to songs.size)
    }

    private suspend fun edit(input: JsonElement, refs: Refs, show: ((Step) -> Step) -> Unit): JsonElement {
        val id = input["playlist_id"].int ?: refuse("playlist_id is missing")
        if (id == LIKED) refuse("the liked songs cannot be edited here")
        val playlist = playlist(id)
        // Everything is checked before anything changes.
        val adding = refs.get(strings(input["add_refs"]))
        val removing = numbers(input["remove_positions"]).distinct()
        val order = numbers(input["new_order"])
        val entries = library.observePlaylistEntries(id).first()
        if (removing.isNotEmpty() && order.isNotEmpty()) refuse("send new_order or remove_positions, not both")
        if (order.isNotEmpty()) {
            if (!playlist.isLocal) refuse("this playlist is imported and keeps its source's order. Offer to create a copy instead")
            if (!isOrder(order, entries.size)) refuse("new_order must list each position from 0 to ${entries.size - 1} once")
        }
        if (removing.any { it !in entries.indices }) refuse("remove_positions has a position that does not exist")
        if (!playlist.isLocal && removing.any { !entries[it].userAdded }) {
            refuse("this playlist is imported: only songs the user added can be removed. Offer to create a copy instead")
        }
        val done = mutableListOf<UiText>()
        var songs = emptyList<SongFace>()
        var removed: RemovedEntries? = null
        if (order.isNotEmpty()) {
            library.arrangePlaylist(id, order)
            songs = order.map { Song.Saved(entries[it].track).face() }
            done += UiText.of(R.string.ai_done_reordered)
        }
        if (removing.isNotEmpty()) {
            songs = removing.map { Song.Saved(entries[it].track).face() }
            removed = library.removeEntries(id, removing.toSet())
            done += UiText.of(R.string.ai_done_removed, removing.size)
        }
        if (adding.isNotEmpty()) {
            add(id, adding)
            songs = songs + adding.map(Song::face)
            done += UiText.of(R.string.ai_done_added, adding.size)
        }
        val newName = input["name"].string?.trim()?.takeIf { it.isNotEmpty() }
        val description = input["description"].string
        newName?.let { library.renamePlaylist(id, it) }
        description?.let { library.setPlaylistDescription(id, it) }
        if (newName != null || description != null) done += UiText.of(R.string.ai_done_renamed)
        if (done.isEmpty()) refuse("nothing to change")
        show { it.copy(detail = done, songs = songs, removed = removed, playlistId = id) }
        return obj("done" to true)
    }
}
