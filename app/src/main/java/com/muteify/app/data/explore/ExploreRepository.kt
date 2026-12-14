package com.muteify.app.data.explore

import android.content.Context
import android.content.res.Resources
import android.telephony.TelephonyManager
import com.muteify.app.R
import com.muteify.app.data.importer.PlaylistLinkOpener
import com.muteify.app.data.local.UserPreferencesRepository
import com.muteify.app.domain.catalog.MusicCatalog
import com.muteify.app.domain.catalog.RemoteChartPlaylist
import com.muteify.app.domain.catalog.RemoteCharts
import com.muteify.app.domain.catalog.RemoteGenre
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first

/**
 * Data of the Explore section of Search: YouTube Music's genres and the charts of a country.
 * The country starts as the device's and can be changed; the choice is kept. Pages are kept
 * in memory for [TTL_MS], so moving between tabs does not load them again.
 */
class ExploreRepository(
    private val context: Context,
    private val catalog: MusicCatalog,
    private val opener: PlaylistLinkOpener,
    private val preferences: UserPreferencesRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val genres = ConcurrentHashMap<String, Timed<List<RemoteGenre>>>()
    private val charts = ConcurrentHashMap<String, Timed<RemoteCharts>>()

    private class Timed<T>(val value: T, val at: Long)

    /** The device's country when YouTube Music has charts for it, else null. */
    val deviceCountry: String? by lazy { detectCountry()?.takeIf { it in COUNTRIES } }

    /** Before the saved choice is read: the device's country, else the whole world. */
    val defaultCountry: String get() = deviceCountry ?: GLOBAL

    /** The country chosen last, else [defaultCountry]. */
    suspend fun country(): String = preferences.exploreCountry.first() ?: defaultCountry

    suspend fun setCountry(country: String) = preferences.setExploreCountry(country)

    /** YouTube Music's genres named in [language]; a short built-in list when offline. */
    suspend fun genres(language: String): List<RemoteGenre> {
        genres[language]?.takeIf { fresh(it.at) }?.let { return it.value }
        val loaded = catalog.genres(language)
        if (loaded.isEmpty()) return fallbackGenres()
        genres[language] = Timed(loaded, clock())
        return loaded
    }

    /** Built-in genres for when YouTube Music cannot be reached. */
    fun fallbackGenres(): List<RemoteGenre> = FALLBACK_GENRES.map { RemoteGenre(it, params = "", color = null) } +
        listOf(R.string.genre_electronic, R.string.genre_classical).map { RemoteGenre(context.getString(it), "", null) }

    /** The chart playlists and top artists of [country]. Throws on network errors. */
    suspend fun charts(country: String, language: String): RemoteCharts {
        val key = "$country:$language"
        charts[key]?.takeIf { fresh(it.at) }?.let { return it.value }
        return catalog.charts(country, language).also { charts[key] = Timed(it, clock()) }
    }

    /** Library id of the chart: the saved copy, or a new import. Throws on network errors. */
    suspend fun open(chart: RemoteChartPlaylist): Long = opener.open(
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
        const val GLOBAL = MusicCatalog.GLOBAL_CHARTS
        private val TTL_MS = 1.hours.inWholeMilliseconds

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
