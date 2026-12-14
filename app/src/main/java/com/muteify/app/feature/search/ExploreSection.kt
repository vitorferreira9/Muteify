package com.muteify.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.muteify.app.R
import com.muteify.app.core.common.asString
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.ErrorText
import com.muteify.app.core.design.ListSectionHeader
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.SingleChoiceDialog
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.explore.ExploreRepository
import com.muteify.app.domain.catalog.RemoteChartPlaylist
import com.muteify.app.domain.catalog.RemoteGenre
import com.muteify.app.domain.catalog.RemotePodcast
import com.muteify.app.feature.common.Carousel
import com.muteify.app.feature.common.CoverCard
import com.muteify.app.feature.common.SmallCover
import java.text.Collator
import java.util.Locale

/**
 * Explore of the empty search: chips for the device's country, the whole world and any
 * other country; that country's chart playlists and top artists; then YouTube Music's genres.
 */
internal fun LazyListScope.exploreSection(
    state: ExploreUiState,
    onSelectCountry: (String) -> Unit,
    onPickCountry: () -> Unit,
    onRetry: () -> Unit,
    onOpenChart: (RemoteChartPlaylist) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onGenre: (RemoteGenre) -> Unit,
    onOpenPodcast: (RemotePodcast) -> Unit,
    cachedCover: (String) -> String?,
    loadCover: suspend (String) -> String?,
) {
    item(key = "explore-header") { ListSectionHeader(stringResource(R.string.search_explore)) }
    item(key = "explore-countries") { CountryChips(state, onSelectCountry, onPickCountry) }
    item(key = "explore-charts") { ChartsBlock(state, onRetry, onOpenChart, onOpenArtist) }
    if (state.podcasts.isNotEmpty()) {
        item(key = "explore-podcasts") {
            PodcastCarousel(stringResource(R.string.explore_top_podcasts), state.podcasts, onOpenPodcast, Modifier.padding(bottom = Spacing.md))
        }
    }
    if (state.genres.isEmpty()) return
    item(key = "explore-genres") { ListSectionHeader(stringResource(R.string.explore_genres)) }
    items(state.genres.withIndex().chunked(2), key = { "genre-${it.first().index}-${it.first().value.title}" }) { row ->
        Row(
            Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            row.forEach { (index, genre) -> GenreTile(genre, index, cachedCover, loadCover, Modifier.weight(1f), onClick = { onGenre(genre) }) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A row of podcast covers, each opening its show. */
@Composable
internal fun PodcastCarousel(title: String, podcasts: List<RemotePodcast>, onOpen: (RemotePodcast) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Carousel(title) {
            items(podcasts, key = { it.browseId }) { podcast ->
                CoverCard(
                    seed = podcast.title,
                    title = podcast.title,
                    subtitle = podcast.author ?: stringResource(R.string.label_podcast),
                    imageUrl = podcast.thumbnailUrl,
                    onClick = { onOpen(podcast) },
                )
            }
        }
    }
}

/** A country's name in the app's language; "Global" for the whole world. */
@Composable
internal fun countryLabel(code: String): String {
    if (code == ExploreRepository.GLOBAL) return stringResource(R.string.region_global)
    val locale = LocalConfiguration.current.locales[0]
    return remember(code, locale) { ExploreRepository.countryName(code, locale) }
}

@Composable
private fun CountryChips(state: ExploreUiState, onSelect: (String) -> Unit, onPick: () -> Unit) {
    val fixed = listOfNotNull(state.deviceCountry, ExploreRepository.GLOBAL)
    val other = state.country.takeIf { it !in fixed }
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.padding(bottom = Spacing.md),
    ) {
        items(fixed, key = { it }) { code ->
            ExploreChip(countryLabel(code), selected = code == state.country, onClick = { onSelect(code) })
        }
        item(key = "other") {
            ExploreChip(
                label = other?.let { countryLabel(it) } ?: stringResource(R.string.explore_other_country),
                selected = other != null,
                onClick = onPick,
                trailingArrow = true,
            )
        }
    }
}

@Composable
private fun ExploreChip(label: String, selected: Boolean, onClick: () -> Unit, trailingArrow: Boolean = false) {
    val fg = if (selected) MuteifyColors.OnLime else MuteifyColors.TextPrimary
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (selected) MuteifyColors.Lime else MuteifyColors.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = if (trailingArrow) 12.dp else 18.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
        if (trailingArrow) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.ExpandMore, null, tint = fg, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ChartsBlock(
    state: ExploreUiState,
    onRetry: () -> Unit,
    onOpenChart: (RemoteChartPlaylist) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
) {
    val charts = state.charts
    when {
        state.chartsFailed -> Column(
            Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            ErrorText(stringResource(R.string.explore_charts_failed))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry), color = MuteifyColors.Lime) }
        }
        charts == null -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            LoadingSpinner(size = 28.dp)
        }
        else -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg), modifier = Modifier.padding(bottom = Spacing.md)) {
            if (charts.playlists.isNotEmpty()) {
                Carousel(
                    stringResource(R.string.explore_trending_in, countryLabel(state.country)),
                    error = state.error?.asString(),
                ) {
                    items(charts.playlists, key = { it.browseId }) { chart ->
                        CoverCard(
                            seed = chart.title,
                            title = chart.title,
                            subtitle = stringResource(R.string.explore_chart_description),
                            imageUrl = chart.thumbnailUrl,
                            onClick = { onOpenChart(chart) },
                            loading = state.opening == chart.browseId,
                        )
                    }
                }
            }
            if (charts.artists.isNotEmpty()) {
                Carousel(stringResource(R.string.explore_top_artists)) {
                    items(charts.artists, key = { it.browseId }) { artist ->
                        CoverCard(
                            seed = artist.name,
                            title = artist.name,
                            subtitle = artist.subtitle ?: stringResource(R.string.label_artist),
                            imageUrl = artist.thumbnailUrl,
                            onClick = { onOpenArtist(artist.browseId, artist.name) },
                            size = SmallCover,
                            round = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreTile(
    genre: RemoteGenre,
    index: Int,
    cachedCover: (String) -> String?,
    loadCover: suspend (String) -> String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // YouTube Music's own color for the genre, deepened so white text reads on it; by
    // position when it has none, so neighbors never share a gradient.
    val (a, b) = genre.color?.let { Color(it.toInt()) }?.let { c -> lerp(c, Color.Black, 0.15f) to lerp(c, Color.Black, 0.55f) }
        ?: MuteifyColors.ArtworkGradients[index % MuteifyColors.ArtworkGradients.size]
    val cover by produceState(cachedCover(genre.title), genre.title) { value = loadCover(genre.title) }
    Box(
        modifier
            .height(96.dp)
            .clip(Corners.Panel)
            .background(Brush.linearGradient(listOf(a, b)))
            .clickable(onClick = onClick),
    ) {
        // A cover leaning out of the bottom-right corner, as music apps draw genre cards.
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 8.dp)
                    .size(68.dp)
                    .graphicsLayer { rotationZ = 22f }
                    .shadow(8.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp)),
            )
        }
        Text(
            genre.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MuteifyColors.OnMedia,
            maxLines = 2,
            modifier = Modifier.padding(start = Spacing.md, top = Spacing.md, end = 64.dp),
        )
    }
}

/** Every country with charts, by name, with the whole world first. */
@Composable
internal fun CountryPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val locale: Locale = LocalConfiguration.current.locales[0]
    val countries = remember(locale) {
        val collator = Collator.getInstance(locale)
        listOf(ExploreRepository.GLOBAL) +
            ExploreRepository.COUNTRIES.sortedWith(compareBy(collator) { ExploreRepository.countryName(it, locale) })
    }
    SingleChoiceDialog(
        title = stringResource(R.string.explore_choose_country),
        options = countries,
        selected = current,
        label = { countryLabel(it) },
        onSelect = onPick,
        onDismiss = onDismiss,
        icon = Icons.Outlined.Public,
    )
}
