package com.muteify.app.core.common

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources

/**
 * Text for the user that is decided outside the UI (errors, player messages). It holds a
 * string resource instead of the words, so it is shown in the device's language when
 * the screen draws it, not in the language that was active when it was created.
 * Arguments that are themselves [UiText] are resolved too.
 */
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = listOf(count)) : UiText
    /** Words that come from outside the app, such as a name, and need no translation. */
    data class Raw(val value: String) : UiText

    fun resolve(context: Context): String = when (this) {
        is Res -> context.getString(id, *args.resolved(context))
        is Plural -> context.resources.getQuantityString(id, count, *args.resolved(context))
        is Raw -> value
    }

    companion object {
        fun of(@StringRes id: Int, vararg args: Any): UiText = Res(id, args.toList())
    }
}

private fun List<Any>.resolved(context: Context): Array<Any> =
    map { if (it is UiText) it.resolve(context) else it }.toTypedArray()

@Composable
fun UiText.asString(): String {
    LocalResources.current // recompose when the configuration (language) changes
    return resolve(LocalContext.current)
}
