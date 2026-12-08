package com.muteify.app.core.common

import com.muteify.app.data.importer.ImportException
import kotlinx.coroutines.CancellationException

/**
 * [runCatching] for coroutines: a failure of [block] becomes a failed [Result], but
 * cancellation is rethrown, so a cancelled coroutine stays cancelled.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/** The message to show for this failure: the importer's own one, else [fallback]. */
fun Throwable.userMessage(fallback: UiText): UiText = (this as? ImportException)?.text ?: fallback
