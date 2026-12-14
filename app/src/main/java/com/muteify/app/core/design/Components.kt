package com.muteify.app.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muteify.app.R

/** Soft glow at the top of a screen over the black background; lime by default. */
fun Modifier.ambientGlow(color: Color = MuteifyColors.Lime, alpha: Float = 0.13f): Modifier = drawBehind {
    drawRect(
        Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = Offset(size.width * 0.85f, 0f),
            radius = size.maxDimension * 0.6f,
        ),
    )
}

@Composable
fun MuteifyChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (selected) MuteifyColors.Lime else MuteifyColors.SurfaceHigh
    val fg = if (selected) MuteifyColors.OnLime else MuteifyColors.TextPrimary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MuteifyColors.SurfaceHigh,
    tint: Color = MuteifyColors.TextPrimary,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Heart toggle used by track rows, the mini player and Now Playing; lime when on. */
@Composable
fun FavoriteButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MuteifyColors.TextSecondary,
    iconSize: Dp = 24.dp,
) {
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add),
            tint = if (isFavorite) MuteifyColors.Lime else tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** One track line: artwork, title, subtitle and a trailing slot. */
@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    artworkSeed: String,
    modifier: Modifier = Modifier,
    artworkUrl: String? = null,
    leadingIndex: Int? = null,
    onClick: (() -> Unit)? = null,
    /** Touch and hold: a song's row opens its options, as its "⋮" does. */
    onLongClick: (() -> Unit)? = null,
    /**
     * Marks what is playing now: lime title and an equalizer, in place of the number when
     * there is one, otherwise after the text (a playlist row).
     */
    highlighted: Boolean = false,
    /** Shows a lime pin before the subtitle: the row is pinned to the top of its list. */
    pinned: Boolean = false,
    /** Drawn in place of the generated cover (a folder icon). */
    artwork: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Corners.Row)
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(
                        onClick = onClick ?: {},
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                        onLongClickLabel = stringResource(R.string.track_options),
                    )
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                },
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (leadingIndex != null && highlighted) {
            PlayingIndicator()
        } else if (leadingIndex != null) {
            Text(
                "$leadingIndex",
                style = MaterialTheme.typography.labelMedium,
                color = MuteifyColors.TextTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.size(width = 24.dp, height = 16.dp),
            )
        }
        if (artwork != null) {
            artwork()
        } else {
            GeneratedArtwork(
                seed = artworkSeed,
                label = title,
                modifier = Modifier.size(52.dp),
                cornerRadius = 12.dp,
                showLabel = false,
                imageUrl = artworkUrl,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlighted) MuteifyColors.Lime else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pinned) {
                    Icon(
                        Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.pinned),
                        tint = MuteifyColors.Lime,
                        modifier = Modifier.padding(end = 4.dp).size(14.dp),
                    )
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MuteifyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (leadingIndex == null && highlighted) PlayingIndicator()
        trailing()
    }
}

/**
 * Round avatar with the user's initials on the brand gradient; a person icon when there is no
 * name. With [onClick] it is a button, announced by screen readers as [clickLabel] instead of
 * its initials.
 */
@Composable
fun ProfileAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    onClick: (() -> Unit)? = null,
    clickLabel: String? = null,
) {
    val button = if (onClick != null) {
        Modifier
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = clickLabel ?: name
                role = Role.Button
                onClick { onClick(); true }
            }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MuteifyColors.BrandGradient)
            .then(button),
        contentAlignment = Alignment.Center,
    ) {
        if (name.isBlank()) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = MuteifyColors.Background, modifier = Modifier.size(size * 0.55f))
        } else {
            Text(
                initialsOf(name),
                color = MuteifyColors.Background,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.38f).sp,
            )
        }
    }
}
