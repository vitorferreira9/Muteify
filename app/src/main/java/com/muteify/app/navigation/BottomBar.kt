package com.muteify.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.MuteifyColors

/**
 * Height of the tab area without the system bar: the bar, the gap under it and the import
 * button standing out of its top edge.
 */
val BottomBarHeight = 96.dp

private val PillHeight = 64.dp
private val PillGap = 8.dp
private val PillCorner = 24.dp
private val FabSize = 56.dp

/** How far the import button stands above the bar's top edge. */
private val FabOverhang = BottomBarHeight - PillGap - PillHeight

/** How far above the bar the fade starts, so content melts into it. */
private val BarFade = 40.dp

/**
 * Bottom navigation floating over the content: a rounded bar with a notch at the top
 * center, where the round lime import button sits, above one smooth fade so scrolled
 * content dims once and never shows through. The open tab gets a lime pill behind its icon.
 */
@Composable
fun MuteifyBottomBar(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fadePx = with(LocalDensity.current) { (BarFade + FabOverhang).toPx() }
    Box(
        modifier
            .fillMaxWidth()
            .background(barScrim(fadePx))
            .padding(top = BarFade)
            .navigationBarsPadding()
            .height(BottomBarHeight),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = FabOverhang)
                .height(PillHeight),
        ) {
            Row(
                Modifier
                    .matchParentSize()
                    .clip(NotchedBarShape)
                    .background(MuteifyColors.SurfaceHigh)
                    .border(1.dp, PillBorder, NotchedBarShape)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SideTabs.take(2).forEach { BarItem(it, selected = it == current, onClick = { onSelect(it) }) }
                Spacer(Modifier.width(NotchHalfWidth * 2))
                SideTabs.drop(2).forEach { BarItem(it, selected = it == current, onClick = { onSelect(it) }) }
            }
        }
        ImportButton(
            selected = current == TopLevelDestination.IMPORT,
            onClick = { onSelect(TopLevelDestination.IMPORT) },
        )
    }
}

/** The tabs beside the notch, two on each side; import is the button in the middle. */
private val SideTabs = listOf(
    TopLevelDestination.HOME,
    TopLevelDestination.SEARCH,
    TopLevelDestination.LIBRARY,
    TopLevelDestination.SETTINGS,
)

/** Round lime button in the notch; pressing it scales it down a little. */
@Composable
private fun ImportButton(selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(TopLevelDestination.IMPORT.label)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "fab-scale",
    )
    val rotation by animateFloatAsState(if (selected) 45f else 0f, label = "fab-rotation")
    Box(
        Modifier
            .size(FabSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(14.dp, CircleShape, ambientColor = MuteifyColors.Lime, spotColor = MuteifyColors.Lime)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(MuteifyColors.Lime, Color(0xFF9FD62A))))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Add,
            contentDescription = null,
            tint = MuteifyColors.OnLime,
            modifier = Modifier.size(30.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

/** Half the width of the notch at the bar's top edge, and how deep it goes. */
private val NotchHalfWidth = 42.dp
private val NotchDepth = 40.dp

/**
 * Rounded bar with a smooth bowl cut into the top center. The bowl is two cubic curves
 * fitted to leave about 6dp around the import button (center 4dp below the top edge).
 */
private val NotchedBarShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val r = PillCorner.toPx()
            val half = NotchHalfWidth.toPx()
            val depth = NotchDepth.toPx()
            val cx = size.width / 2
            val path = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(cx - half, 0f)
                cubicTo(cx - half * 0.8f, 0f, cx - half * 0.75f, depth, cx, depth)
                cubicTo(cx + half * 0.75f, depth, cx + half * 0.8f, 0f, cx + half, 0f)
                lineTo(size.width - r, 0f)
                quadraticTo(size.width, 0f, size.width, r)
                lineTo(size.width, size.height - r)
                quadraticTo(size.width, size.height, size.width - r, size.height)
                lineTo(r, size.height)
                quadraticTo(0f, size.height, 0f, size.height - r)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/**
 * One fade from clear to the background over [fadePx], eased so it has no visible step,
 * then fully opaque from where the bar begins.
 */
private fun barScrim(fadePx: Float) = Brush.verticalGradient(
    0f to Color.Transparent,
    0.25f to MuteifyColors.Background.copy(alpha = 0.2f),
    0.5f to MuteifyColors.Background.copy(alpha = 0.5f),
    0.75f to MuteifyColors.Background.copy(alpha = 0.82f),
    1f to MuteifyColors.Background,
    startY = 0f,
    endY = fadePx,
)

/** Light catching the top edge of the bar, fading out toward the bottom. */
private val PillBorder = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.10f), MuteifyColors.Outline.copy(alpha = 0.35f)),
)

@Composable
private fun RowScope.BarItem(destination: TopLevelDestination, selected: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (selected) MuteifyColors.Lime else MuteifyColors.TextSecondary, label = "bar-tint")
    val labelColor by animateColorAsState(if (selected) MuteifyColors.TextPrimary else MuteifyColors.TextSecondary, label = "bar-label")
    val indicator by animateFloatAsState(
        if (selected) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "bar-indicator",
    )
    val label = stringResource(destination.label)
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 56.dp, height = 30.dp), contentAlignment = Alignment.Center) {
            // Grows out from the icon when the tab opens.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 0.4f + 0.6f * indicator
                        alpha = indicator.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(50))
                    .background(MuteifyColors.Lime.copy(alpha = 0.16f)),
            )
            Icon(
                if (selected) destination.selectedIcon else destination.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
