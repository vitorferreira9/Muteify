package com.muteify.app.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SectionHeader
import com.muteify.app.core.design.Spacing

/** Width of a [CoverCard] in a main row. */
val LargeCover = 156.dp
/** Width of a [CoverCard] in a secondary row, such as artists. */
val SmallCover = 124.dp

/** A titled, horizontally scrolling row of [CoverCard]s, with an optional error under it. */
@Composable
fun Carousel(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    error: String? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(title, Modifier.padding(horizontal = Spacing.screen), actionLabel, onAction)
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            content = content,
        )
        error?.let { ErrorText(it, Modifier.padding(horizontal = Spacing.screen)) }
    }
}

/**
 * Cover with a title and subtitle under it. [badge] labels the cover's corner ("MIX");
 * [loading] darkens it under a spinner while it opens.
 */
@Composable
fun CoverCard(
    seed: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    onClick: () -> Unit,
    size: Dp = LargeCover,
    badge: String? = null,
    loading: Boolean = false,
    /** A circle, for artists. */
    round: Boolean = false,
) {
    // No rounded clip on the column: its bottom corner cut the first letter of the subtitle.
    Column(
        Modifier.width(size).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box {
            GeneratedArtwork(
                seed = seed,
                label = title,
                modifier = Modifier.size(size),
                cornerRadius = if (round) size / 2 else 18.dp,
                imageUrl = imageUrl,
            )
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MuteifyColors.Background,
                    modifier = Modifier
                        .padding(Spacing.sm)
                        .background(MuteifyColors.Lime, Corners.Badge)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (loading) {
                Box(
                    Modifier.size(size).clip(Corners.Cover).background(MuteifyColors.Scrim),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingSpinner()
                }
            }
        }
        Spacer(Modifier.size(Spacing.xs))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MuteifyColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
