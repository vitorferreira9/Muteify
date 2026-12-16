package com.muteify.app.feature.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.common.formatTotalDuration
import com.muteify.app.core.common.metaLine
import com.muteify.app.core.common.songCount
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.ProfileAvatar
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.animatedCoverColor
import com.muteify.app.core.design.playlistArtworkSeed
import com.muteify.app.domain.model.PlaylistSummary

private val CoverSize = 236.dp
private val CoverShape = RoundedCornerShape(20.dp)

/**
 * Top of a playlist page: the cover's own color washes down from the top into the black
 * background, the cover sits large in the middle with a glow of that color, and shrinks and
 * fades as the list scrolls over it ([collapse], 0 to 1). Above it, back and a search that
 * filters the songs; under it, the title, who made it, and how long it plays. [actions] (the
 * action row) and [status] (download, sync and match lines) come last.
 */
@Composable
fun PlaylistHeader(
    playlist: PlaylistSummary,
    ownerName: String,
    colorSource: String?,
    search: TextFieldState,
    collapse: () -> Float,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
    status: @Composable () -> Unit,
) {
    val tint = animatedCoverColor(colorSource)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to tint, 0.72f to tint.copy(alpha = 0.18f), 1f to Color.Transparent))
            .statusBarsPadding()
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CircleIconButton(
                Icons.AutoMirrored.Outlined.ArrowBack,
                stringResource(R.string.action_back),
                onBack,
                container = Color.Black.copy(alpha = 0.28f),
            )
            SearchPill(search, Modifier.weight(1f))
        }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val chooseCover = rememberCoverPicker(playlist.id)
            Box(
                Modifier
                    .graphicsLayer {
                        val c = collapse()
                        val scale = 1f - 0.22f * c
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.85f * c
                        translationY = size.height * 0.18f * c
                    }
                    .shadow(28.dp, CoverShape, ambientColor = tint, spotColor = tint)
                    .size(CoverSize)
                    .clip(CoverShape)
                    .clickable(onClickLabel = stringResource(R.string.cover_choose), onClick = chooseCover),
            ) {
                GeneratedArtwork(
                    seed = playlistArtworkSeed(playlist.id),
                    label = playlist.name,
                    imageUrl = playlist.artworkUrl,
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                // Tells that the cover can be changed.
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Spacing.sm)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Edit, null, tint = MuteifyColors.OnMedia, modifier = Modifier.size(16.dp))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (playlist.isLocal) {
                    ProfileAvatar(ownerName, size = 22.dp)
                    Text(ownerName.ifBlank { stringResource(R.string.app_name) }, style = MaterialTheme.typography.titleSmall)
                } else {
                    SourceBadge(playlist.sourceLabel)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Schedule, null, tint = MuteifyColors.TextSecondary, modifier = Modifier.size(15.dp))
                Text(
                    metaLine(songCount(playlist.trackCount), formatTotalDuration(playlist.totalDurationMs).takeIf { playlist.totalDurationMs > 0 }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuteifyColors.TextSecondary,
                )
            }
            status()
        }
        actions()
    }
}

/** Where an imported playlist comes from, as a small pill with a lime dot. */
@Composable
private fun SourceBadge(source: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(MuteifyColors.Lime))
        Text(source, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

/** "Search in playlist": filters the list as you type; the cross clears it. */
@Composable
private fun SearchPill(state: TextFieldState, modifier: Modifier = Modifier) {
    BasicTextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MuteifyColors.TextPrimary),
        cursorBrush = SolidColor(MuteifyColors.Lime),
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.1f)),
        decorator = { inner ->
            Row(
                Modifier.padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(Icons.Outlined.Search, null, tint = MuteifyColors.OnMediaSecondary, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) {
                        Text(
                            stringResource(R.string.playlist_search),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MuteifyColors.OnMediaSecondary,
                        )
                    }
                    inner()
                }
                if (state.text.isNotEmpty()) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).clickable { state.clearText() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            stringResource(R.string.action_clear),
                            tint = MuteifyColors.OnMediaSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

