package com.muteify.app.core.common

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.muteify.app.R
import java.util.Locale

/** Languages the app can be shown in; [SYSTEM] follows the device. */
enum class AppLanguage(val tag: String?, @StringRes val label: Int) {
    SYSTEM(null, R.string.language_system),
    ENGLISH("en", R.string.language_english),
    PORTUGUESE("pt-BR", R.string.language_portuguese),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val language = tag?.let { Locale.forLanguageTag(it).language } ?: return SYSTEM
            return entries.firstOrNull { it.tag != null && Locale.forLanguageTag(it.tag).language == language } ?: SYSTEM
        }
    }
}

/**
 * The language chosen in Settings. Android 13+ keeps it as the per-app language, which
 * is the same choice the system's own app-language screen shows. Older versions have no
 * per-app language: the choice is kept here and applied to each context in
 * attachBaseContext ([wrap]).
 */
object AppLocale {
    private const val PREFS = "app_locale"
    private const val KEY = "language"

    fun current(context: Context): AppLanguage =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            AppLanguage.fromTag(if (locales.isEmpty) null else locales[0].toLanguageTag())
        } else {
            AppLanguage.fromTag(stored(context))
        }

    /** Applies [language] at once; the open screen is recreated in it. */
    fun set(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system recreates the activity with the new language.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                language.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
            return
        }
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { putString(KEY, language.tag) }
        // Strings resolved outside an activity (notification, saved descriptions) use the
        // application's resources, which were set up with the previous language.
        val app = activity.applicationContext
        @Suppress("DEPRECATION")
        app.resources.updateConfiguration(localized(app.resources.configuration, language.tag), app.resources.displayMetrics)
        activity.recreate()
    }

    /** [base] in the chosen language, before Android 13; [base] itself otherwise. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = stored(base) ?: return base
        return base.createConfigurationContext(localized(base.resources.configuration, tag))
    }

    private fun stored(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    private fun localized(current: Configuration, tag: String?): Configuration {
        val locales = tag?.let { LocaleList.forLanguageTags(it) } ?: Resources.getSystem().configuration.locales
        locales[0]?.let(Locale::setDefault)
        return Configuration(current).apply { setLocales(locales) }
    }
}
