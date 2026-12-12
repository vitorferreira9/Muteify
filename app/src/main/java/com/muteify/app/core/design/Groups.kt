package com.muteify.app.core.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Small heading above a group, in pale lime. */
@Composable
fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MuteifyColors.LimeSoft,
        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.lg, bottom = Spacing.xs),
    )
}

/** Rounded panel that holds the [GroupRow]s of one section, as Settings draws them. */
@Composable
fun RowGroup(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MuteifyColors.Surface),
    ) { content() }
}

@Composable
fun GroupDivider() {
    HorizontalDivider(Modifier.padding(start = 68.dp), color = MuteifyColors.Outline.copy(alpha = 0.5f))
}

/**
 * One row of a group: tinted icon, title and subtitle, and a trailing value, switch or arrow.
 * With [checked] the whole row toggles the switch; with [onClick] it is tappable.
 */
@Composable
fun GroupRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    checked: Boolean? = null,
    onCheckedChange: (Boolean) -> Unit = {},
    highlight: Boolean = false,
    trailing: @Composable () -> Unit = {},
    /** Drawn in place of [icon]'s circle: a service's logo. */
    logo: Painter? = null,
) {
    val interaction = when {
        checked != null -> Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(interaction)
            .padding(horizontal = Spacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (logo != null) {
            // A service's own mark, in its own colors.
            Image(logo, null, Modifier.size(36.dp))
        } else {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (highlight) MuteifyColors.Lime else MuteifyColors.SurfaceHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) {
                    Icon(icon, null, tint = if (highlight) MuteifyColors.OnLime else MuteifyColors.LimeSoft, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (highlight) MuteifyColors.Lime else Color.Unspecified)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
            }
        }
        Spacer(Modifier.width(Spacing.md))
        if (checked != null) {
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = MuteifyColors.Lime, checkedThumbColor = MuteifyColors.Background),
            )
        }
        trailing()
    }
}
