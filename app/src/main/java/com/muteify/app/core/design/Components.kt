package com.muteify.app.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.unit.dp

/** Soft violet glow at the top of a screen, as in the brand references. */
fun Modifier.ambientGlow(color: Color = MuteifyColors.Violet): Modifier = drawBehind {
    drawRect(
        Brush.radialGradient(
            colors = listOf(color.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(size.width * 0.85f, 0f),
            radius = size.maxDimension * 0.6f,
        ),
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MuteifyColors.TextSecondary,
                modifier = Modifier
                    .clip(Corners.Small)
                    .clickable(onClick = onAction)
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        }
    }
}

/** [SectionHeader] as a list item: inset like the screen's content, with a little air. */
@Composable
fun ListSectionHeader(title: String) {
    SectionHeader(title, Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm))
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

/** Heart toggle used by track rows, the mini player and Now Playing; magenta when on. */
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
            contentDescription = if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
            tint = if (isFavorite) MuteifyColors.Magenta else tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xxl, horizontal = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MuteifyColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MuteifyColors.Lavender, modifier = Modifier.size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MuteifyColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            PrimaryButton(actionLabel, onAction, Modifier.padding(top = Spacing.sm))
        }
    }
}

/** Main call to action: lime pill. */
@Composable
fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PillButton(label, onClick, modifier, enabled, MuteifyColors.Lime, MuteifyColors.OnLime)
}

/** Secondary action next to a [PrimaryButton]: dark pill. */
@Composable
fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PillButton(label, onClick, modifier, enabled, MuteifyColors.SurfaceHigh, MuteifyColors.TextPrimary)
}

@Composable
private fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    container: Color,
    content: Color,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(if (enabled) container else MuteifyColors.SurfaceHighest)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) content else MuteifyColors.TextTertiary,
        )
    }
}

/** The app's progress spinner: lime, with a stroke that suits its size. */
@Composable
fun LoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp? = null,
    color: Color = MuteifyColors.Lime,
) {
    val stroke = if (size != null && size <= 24.dp) 2.dp else 3.dp
    CircularProgressIndicator(
        modifier = if (size != null) modifier.size(size) else modifier,
        color = color,
        strokeWidth = stroke,
    )
}

/** A spinner centered in a list, while a section loads. */
@Composable
fun LoadingRow(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
        LoadingSpinner()
    }
}

/** A short error under the thing that failed. */
@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.Error, modifier = modifier)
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Corners.Row)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
                        contentDescription = "Fixada",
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

/** Lime equalizer that marks the song or playlist playing now. */
@Composable
fun PlayingIndicator(modifier: Modifier = Modifier) {
    Icon(
        Icons.Filled.GraphicEq,
        contentDescription = "Tocando agora",
        tint = MuteifyColors.Lime,
        modifier = modifier.size(width = 24.dp, height = 16.dp),
    )
}

@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(top = Spacing.lg, bottom = Spacing.md)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
        }
    }
}

@Composable
fun FullScreenMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MuteifyColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The app's bottom sheet: fully expanded, on the raised surface color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuteifySheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MuteifyColors.SurfaceHigh,
        content = content,
    )
}

/**
 * A tappable line of a [MuteifySheet]: an optional icon, the label, and a check when it is
 * the [selected] option.
 */
@Composable
fun SheetOption(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    selected: Boolean = false,
    color: Color = MuteifyColors.TextPrimary,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MuteifyColors.TextSecondary, modifier = Modifier.padding(horizontal = 10.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MuteifyColors.Lime else color,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(Icons.Outlined.Check, null, tint = MuteifyColors.Lime)
    }
}

/** Bold title of a section inside a [MuteifySheet]. */
@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.md, bottom = Spacing.xs),
    )
}

/** Round avatar with the user's initials on the brand gradient; a person icon when there is no name. */
@Composable
fun ProfileAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp, onClick: (() -> Unit)? = null) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MuteifyColors.BrandGradient)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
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
