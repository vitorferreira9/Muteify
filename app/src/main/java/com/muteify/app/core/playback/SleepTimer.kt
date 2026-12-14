package com.muteify.app.core.playback

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One countdown at a time for the player's sleep timer; [now] is the monotonic clock. */
internal class SleepTimer(
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private var job: Job? = null

    /** Runs [onFire] in [minutes], replacing any countdown; returns when, on the [now] clock. */
    fun start(minutes: Int, onFire: () -> Unit): Long {
        cancel()
        val at = now() + minutes * 60_000L
        job = scope.launch {
            delay(at - now())
            onFire()
        }
        return at
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
