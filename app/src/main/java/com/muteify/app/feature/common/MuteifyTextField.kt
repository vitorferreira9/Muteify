package com.muteify.app.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.muteify.app.core.design.MuteifyColors

/** Rounded dark input used across the app. */
@Composable
fun MuteifyTextField(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    maxLength: Int? = null,
    minLines: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    /** Drawn at the end of a single-line field (a clear button). */
    trailing: (@Composable () -> Unit)? = null,
) {
    val singleLine = minLines == null
    val shape = RoundedCornerShape(if (singleLine) 26.dp else 18.dp)
    BasicTextField(
        state = state,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minLines),
        inputTransformation = maxLength?.let { InputTransformation.maxLengthTrim(it) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MuteifyColors.TextPrimary),
        cursorBrush = SolidColor(MuteifyColors.Lime),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        modifier = modifier
            .clip(shape)
            .background(MuteifyColors.SurfaceHigh)
            .border(1.dp, MuteifyColors.Outline, shape),
        decorator = { inner ->
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, tint = MuteifyColors.TextSecondary)
                    Spacer(Modifier.width(10.dp))
                }
                Box(if (trailing != null) Modifier.weight(1f) else Modifier) {
                    if (state.text.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MuteifyColors.TextTertiary)
                    }
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}
