package com.muteify.app.feature.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.design.CircleIconButton
import com.muteify.app.core.design.GeneratedArtwork
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.Spacing

/** Header for playlist, album and artist pages: back button, cover, title and actions. */
@Composable
fun CollectionHeader(
    title: String,
    eyebrow: String,
    meta: String,
    artworkSeed: String,
    onBack: () -> Unit,
    artworkUrl: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(
        Modifier.statusBarsPadding().padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), content = actions)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            GeneratedArtwork(seed = artworkSeed, label = title, modifier = Modifier.size(132.dp), cornerRadius = 24.dp, imageUrl = artworkUrl)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelSmall, color = MuteifyColors.Lime)
                Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MuteifyColors.TextSecondary)
            }
        }
    }
}
