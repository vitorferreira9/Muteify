package com.muteify.app.core

/**
 * The app's name and where it lives, in one place. The update endpoint is built from the
 * same repository in `app/build.gradle.kts` (`BuildConfig.UPDATE_API`); change both together.
 */
object AppInfo {
    const val NAME = "Muteify"
    const val REPOSITORY = "vitorferreira9/Muteify"
    const val REPOSITORY_URL = "https://github.com/$REPOSITORY"

    /** How Muteify introduces itself to services that ask clients to (LRCLIB, GitHub). */
    const val USER_AGENT = "$NAME ($REPOSITORY_URL)"

    /** For pages that only answer a phone browser (Spotify's embed). */
    const val MOBILE_BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    /** For YouTube Music's web client, which expects a desktop browser. */
    const val DESKTOP_BROWSER_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

    /** File name of a downloaded update: "Muteify-1.2.3.apk". */
    fun apkFileName(version: String): String = "$NAME-$version.apk"
}
