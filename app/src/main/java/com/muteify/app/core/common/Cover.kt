package com.muteify.app.core.common

private const val MOSAIC_PREFIX = "mosaic:"
private const val MOSAIC_SEPARATOR = '\n'

/**
 * Cover for a playlist from its first tracks' covers: four distinct ones make a 2 × 2 mosaic,
 * stored as one string so every screen that shows covers can draw it; fewer use the first.
 */
fun playlistCoverFrom(trackCovers: List<String>): String? {
    val distinct = trackCovers.distinct()
    return if (distinct.size >= 4) {
        MOSAIC_PREFIX + distinct.take(4).joinToString(MOSAIC_SEPARATOR.toString())
    } else {
        distinct.firstOrNull()
    }
}

/** The four covers of a mosaic made by [playlistCoverFrom], or null for a plain image URL. */
fun mosaicUrls(cover: String?): List<String>? =
    cover?.takeIf { it.startsWith(MOSAIC_PREFIX) }
        ?.removePrefix(MOSAIC_PREFIX)
        ?.split(MOSAIC_SEPARATOR)
        ?.takeIf { it.size == 4 }
