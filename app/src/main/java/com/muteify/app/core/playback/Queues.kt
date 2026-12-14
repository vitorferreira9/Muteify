package com.muteify.app.core.playback

import com.muteify.app.core.common.songKey
import kotlin.random.Random

/**
 * The queue rules of [PlayerController], as pure functions of the queue: no player, no
 * coroutines, so each rule is tested on its own (QueuesTest). [original] is the list in the
 * order it was started (what shuffle off goes back to).
 */
internal object Queues {

    /** Same song for autoplay and Smart Shuffle, whatever its source or version. */
    fun key(item: QueueItem): String = songKey(item.title, item.artist)

    /**
     * [list] with [item] added after position [from] - 1: right there when [next] ("Play
     * next"), else after what the user queued and before autoplay's suggestions.
     */
    fun insert(list: List<QueueItem>, from: Int, item: QueueItem, next: Boolean): List<QueueItem> {
        val at = if (next) from else (from..list.lastIndex).firstOrNull { list[it].suggested } ?: list.size
        return list.toMutableList().apply { add(at.coerceIn(0, size), item) }
    }

    /**
     * [state] in shuffle [mode]. Turning shuffle on shuffles what comes after the current
     * track; off restores [original] (a Smart Shuffle song playing now stays, ahead of it);
     * Smart to plain shuffle takes the Smart Shuffle songs out.
     */
    fun shuffle(state: PlaybackState, mode: ShuffleMode, original: List<QueueItem>, random: Random = Random): PlaybackState {
        val current = state.current ?: return state.copy(shuffleMode = mode)
        return when {
            mode == ShuffleMode.OFF -> {
                val at = original.indexOfFirst { it.uid == current.uid }
                if (at >= 0) {
                    state.copy(queue = original, index = at, shuffleMode = mode)
                } else {
                    state.copy(queue = listOf(current) + original, index = 0, shuffleMode = mode)
                }
            }
            state.shuffleMode == ShuffleMode.OFF -> {
                val rest = state.queue.filterIndexed { i, _ -> i != state.index }.shuffled(random)
                state.copy(queue = listOf(current) + rest, index = 0, shuffleMode = mode)
            }
            mode == ShuffleMode.ON ->
                state.withQueue(state.queue.filterIndexed { i, item -> i == state.index || !item.smart }).copy(shuffleMode = mode)
            else -> state.copy(shuffleMode = mode)
        }
    }

    /**
     * Smart Shuffle candidates from the radios of a few songs ([batches]): taken in turn, so
     * no single song's radio takes over, without songs already in [queue] or repeats.
     */
    fun smartPicks(batches: List<List<QueueItem>>, queue: List<QueueItem>): List<QueueItem> {
        val known = queue.flatMapTo(HashSet()) { listOfNotNull(it.videoId, key(it)) }
        return (0 until (batches.maxOfOrNull { it.size } ?: 0))
            .flatMap { i -> batches.mapNotNull { it.getOrNull(i) } }
            .filter { it.videoId !in known && key(it) !in known }
            .distinctBy(::key)
            .map { it.copy(smart = true, suggested = true) }
    }

    /**
     * [state] with [picks] mixed among the songs to come: one after every [every] songs, at
     * most [max], and at least one. Smart Shuffle songs already there are replaced.
     */
    fun mixSmart(state: PlaybackState, picks: List<QueueItem>, every: Int, max: Int): PlaybackState {
        if (picks.isEmpty()) return state
        val head = state.queue.subList(0, state.index + 1)
        val upcoming = state.queue.drop(state.index + 1).filter { !it.smart }
        val wanted = (upcoming.size / every).coerceIn(1, max)
        val mixed = ArrayList<QueueItem>(upcoming.size + wanted)
        var used = 0
        upcoming.forEachIndexed { i, item ->
            mixed += item
            if ((i + 1) % every == 0 && used < wanted && used < picks.size) mixed += picks[used++]
        }
        if (used == 0) mixed += picks.first()
        return state.withQueue(head + mixed)
    }

    /**
     * Autoplay's songs from the radio of [seedVideoId] ([related]): without the seed, songs
     * already in [queue] or repeats, at most [max].
     */
    fun autoplayPicks(related: List<QueueItem>, queue: List<QueueItem>, seedVideoId: String, max: Int): List<QueueItem> {
        val known = queue.flatMapTo(HashSet()) { listOfNotNull(it.videoId, key(it)) }
        return related
            .filter { it.videoId != seedVideoId && it.videoId !in known && key(it) !in known }
            .distinctBy(::key)
            .take(max)
    }

    /**
     * The [ahead] entries after the current one, going round to the start with repeat-all;
     * the songs whose videos are worth looking up early.
     */
    fun upcoming(state: PlaybackState, ahead: Int): List<QueueItem> = (1..ahead).mapNotNull { offset ->
        val i = state.index + offset
        when {
            i <= state.queue.lastIndex -> state.queue[i]
            state.repeat == RepeatMode.ALL && state.queue.isNotEmpty() -> state.queue[i % state.queue.size]
            else -> null
        }
    }

    /** Moves an entry; the current track keeps playing wherever it ends up. Null when nothing moves. */
    fun move(state: PlaybackState, from: Int, to: Int): PlaybackState? {
        if (from !in state.queue.indices || to !in state.queue.indices || from == to) return null
        return state.withQueue(state.queue.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Removes an entry other than the current one. Null when [index] cannot be removed. */
    fun remove(state: PlaybackState, index: Int): PlaybackState? {
        if (index !in state.queue.indices || index == state.index) return null
        return state.copy(
            queue = state.queue.filterIndexed { i, _ -> i != index },
            index = if (index < state.index) state.index - 1 else state.index,
        )
    }

    /** [state] with [queue], still pointing at the track playing now. */
    private fun PlaybackState.withQueue(queue: List<QueueItem>): PlaybackState {
        val uid = current?.uid
        return copy(queue = queue, index = queue.indexOfFirst { it.uid == uid }.coerceAtLeast(0))
    }
}
