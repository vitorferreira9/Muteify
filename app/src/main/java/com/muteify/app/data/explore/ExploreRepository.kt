package com.muteify.app.data.explore

import android.content.Context
import android.content.res.Resources
import android.telephony.TelephonyManager
import androidx.core.content.edit
import com.muteify.app.R
import com.muteify.app.data.importer.PlaylistLinkOpener
import com.muteify.app.data.youtube.YouTubeMusicClient
import com.muteify.app.data.youtube.YtChartPlaylist
import com.muteify.app.data.youtube.YtCharts
import com.muteify.app.data.youtube.YtGenre
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Data of the Explore section of Search: YouTube Music's genres and the charts of a country.
 * The country starts as the device's and can be changed; the choice is kept. Pages are kept
 * in memory for [TTL_MS], so moving between tabs does not load them again.
 */
class ExploreRepository(
    private val context: Context,
    private val youTubeMusic: YouTubeMusicClient,
    private val opener: PlaylistLinkOpener,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences("explore", Context.MODE_PRIVATE)
    private val genres = ConcurrentHashMap<String, Timed<List<YtGenre>>>()
    private val charts = ConcurrentHashMap<String, Timed<YtCharts>>()

    private class Timed<T>(val value: T, val at: Long)

    /** The device's country when YouTube Music has charts for it, else null. */
    val deviceCountry: String? by lazy { detectCountry()?.takeIf { it in COUNTRIES } }

    /** The country chosen last, else the device's, else the whole world. */
    var country: String
        get() = prefs.getString(KEY_COUNTRY, null) ?: deviceCountry ?: GLOBAL
        set(value) = prefs.edit { putString(KEY_COUNTRY, value) }

    /** YouTube Music's genres named in [language]; a short built-in list when offline. */
    suspend fun genres(language: String): List<YtGenre> {
        genres[language]?.takeIf { fresh(it.at) }?.let { return it.value }
        val loaded = youTubeMusic.genres(language)
        if (loaded.isEmpty()) return fallbackGenres()
        genres[language] = Timed(loaded, clock())
        return loaded
    }

    /** Built-in genres for when YouTube Music cannot be reached. */
    fun fallbackGenres(): List<YtGenre> = FALLBACK_GENRES.map { YtGenre(it, params = "", color = null) } +
        listOf(R.string.genre_electronic, R.string.genre_classical).map { YtGenre(context.getString(it), "", null) }

    /** The chart playlists and top artists of [country]. Throws on network errors. */
    suspend fun charts(country: String, language: String): YtCharts {
        val key = "$country:$language"
        charts[key]?.takeIf { fresh(it.at) }?.let { return it.value }
        return youTubeMusic.charts(country, language).also { charts[key] = Timed(it, clock()) }
    }

    /** Library id of the chart: the saved copy, or a new import. Throws on network errors. */
    suspend fun open(chart: YtChartPlaylist): Long = opener.open(
        url = "https://music.youtube.com/playlist?list=${chart.playlistId}",
        name = chart.title,
        description = context.getString(R.string.explore_chart_description),
        artworkUrl = chart.thumbnailUrl,
    )

    private fun fresh(at: Long) = clock() - at < TTL_MS

    /**
     * The mobile network or SIM country, else the system's region (not the app's language,
     * which the user may have changed).
     */
    private fun detectCountry(): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(telephony?.networkCountryIso, telephony?.simCountryIso)
            .firstOrNull { it.isNotBlank() }
            ?.uppercase()
            ?: Resources.getSystem().configuration.locales[0].country.uppercase().ifEmpty { null }
    }

    companion object {
        const val GLOBAL = YouTubeMusicClient.GLOBAL_CHARTS
        private const val KEY_COUNTRY = "country"
        private const val TTL_MS = 60 * 60 * 1000L

        /** Countries YouTube Music has charts for. */
        val COUNTRIES = setOf(
            "AE", "AR", "AT", "AU", "BE", "BO", "BR", "CA", "CH", "CL", "CO", "CR", "CZ", "DE", "DK",
            "DO", "EC", "EE", "EG", "ES", "FI", "FR", "GB", "GT", "HK", "HN", "HU", "ID", "IE", "IL",
            "IN", "IS", "IT", "JP", "KE", "KR", "LU", "MX", "MY", "NG", "NI", "NL", "NO", "NZ", "PA",
            "PE", "PH", "PL", "PT", "PY", "RO", "RS", "RU", "SA", "SE", "SG", "SV", "TH", "TR", "TW",
            "TZ", "UA", "UG", "US", "UY", "VN", "ZA", "ZW",
        )

        private val FALLBACK_GENRES = listOf("Pop", "Rock", "Hip-hop", "R&B", "Jazz", "K-Pop", "Reggae", "Metal", "Country", "Blues")

        /** [code]'s name in [locale]; "Global" is the caller's to name. */
        fun countryName(code: String, locale: Locale): String =
            Locale.Builder().setRegion(code).build().getDisplayCountry(locale).ifEmpty { code }
    }
}
