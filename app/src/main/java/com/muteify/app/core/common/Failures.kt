package com.muteify.app.core.common

import androidx.annotation.StringRes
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

/**
 * A failure whose cause the user can understand and act on (offline, link not found, a
 * service limiting requests), with the words to show for it.
 */
class UserFacingException(val text: UiText, cause: Throwable? = null) : Exception(text.toString(), cause) {
    constructor(@StringRes message: Int, vararg args: Any) : this(UiText.of(message, *args))
}

/** The message to show for this failure: its own one when it has one, else [fallback]. */
fun Throwable.userMessage(fallback: UiText): UiText = (this as? UserFacingException)?.text ?: fallback
