package com.muteify.app.core.design

import androidx.annotation.DrawableRes
import com.muteify.app.R
import com.muteify.app.domain.model.MusicProvider

/** The service's own logo, to tell at a glance where a link or playlist comes from. */
@get:DrawableRes
val MusicProvider.logo: Int
    get() = when (this) {
        MusicProvider.SPOTIFY -> R.drawable.ic_brand_spotify
        MusicProvider.YOUTUBE -> R.drawable.ic_brand_youtube
        MusicProvider.YOUTUBE_MUSIC -> R.drawable.ic_brand_youtube_music
    }
