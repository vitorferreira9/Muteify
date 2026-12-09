package com.muteify.app.data.download

import androidx.annotation.StringRes
import com.muteify.app.R

/**
 * Download quality, as the Opus bitrate aimed at. YouTube offers about 50, 70 and 130-160
 * kbps; Opus at 70 kbps already sounds better than MP3 at 128. The ordinal is stored, so
 * entries are only ever added at the end.
 */
enum class AudioQuality(
    val targetKbps: Int,
    @StringRes val label: Int,
    @StringRes val description: Int,
) {
    LOW(50, R.string.download_quality_low, R.string.download_quality_low_desc),
    NORMAL(70, R.string.download_quality_normal, R.string.download_quality_normal_desc),
    HIGH(160, R.string.download_quality_high, R.string.download_quality_high_desc),
    ;

    /** Rough size of [durationMs] of audio at this quality, for the choice dialog. */
    fun estimateBytes(durationMs: Long): Long = targetKbps * 1000L / 8 * (durationMs / 1000)

    companion object {
        val DEFAULT = NORMAL

        fun fromOrdinal(ordinal: Int): AudioQuality = entries.getOrElse(ordinal) { DEFAULT }
    }
}
