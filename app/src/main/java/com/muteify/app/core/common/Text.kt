package com.muteify.app.core.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.muteify.app.R
import java.text.Normalizer
import java.util.Locale

private val DIACRITICS = Regex("\\p{Mn}+")
private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")

/**
 * Normalized key for matching names: lower case, no accents, punctuation collapsed to
 * single spaces. "Beyoncé - Halo!" and "beyonce halo" give the same key.
 */
fun textKey(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .lowercase(Locale.ROOT)
        .replace(NON_ALNUM, " ")
        .trim()

/** A playlist's total length, rounded to minutes: "19 min", "2 h 05 min". */
@Composable
fun formatTotalDuration(millis: Long): String {
    val minutes = ((millis + 30_000) / 60_000).toInt()
    return if (minutes >= 60) {
        stringResource(R.string.duration_hours_minutes, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.duration_minutes, minutes)
    }
}

/** 3:05, or 1:02:09 past one hour. */
fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** Parses "3:45", "03:45" or "1:02:09" into milliseconds; null when not a duration. */
fun parseDuration(text: String): Long? {
    val parts = text.trim().split(':')
    if (parts.size !in 2..3 || parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null
    val numbers = parts.map { it.toLong() }
    if (numbers.drop(1).any { it >= 60 }) return null
    val seconds = numbers.fold(0L) { acc, n -> acc * 60 + n }
    return seconds * 1000
}

/** Album artist shown when a compilation has none. */
@Composable
fun variousArtists(): String = stringResource(R.string.various_artists)

/** Joins the parts that are present with " · ": "Djavan · 3:45". */
fun metaLine(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

/** "1 song", "12 songs": [count] with the word that agrees with it, in the device's language. */
@Composable
fun songCount(count: Int): String = pluralStringResource(R.plurals.song_count, count, count)

@Composable
fun playlistCount(count: Int): String = pluralStringResource(R.plurals.playlist_count, count, count)
