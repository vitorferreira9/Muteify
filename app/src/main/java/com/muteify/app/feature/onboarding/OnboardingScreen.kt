package com.muteify.app.feature.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.Spacing
import com.muteify.app.core.design.ambientGlow
import com.muteify.app.feature.common.MuteifyTextField

@Composable
fun OnboardingScreen(onFinish: (displayName: String) -> Unit) {
    val name = rememberTextFieldState()
    Box(Modifier.fillMaxSize().ambientGlow(MuteifyColors.Lime, alpha = 0.2f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = Spacing.xl),
            verticalArrangement = Arrangement.Center,
        ) {
            Column(Modifier.widthIn(max = 460.dp)) {
                BrandMark()
                Spacer(Modifier.height(Spacing.xxl))
                Text(
                    buildAnnotatedString {
                        append(stringResource(R.string.onboarding_headline_start))
                        withStyle(SpanStyle(brush = MuteifyColors.TitleGradient, fontStyle = FontStyle.Italic)) {
                            append(stringResource(R.string.onboarding_headline_end))
                        }
                    },
                    style = MaterialTheme.typography.displayMedium,
                )
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    stringResource(R.string.onboarding_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MuteifyColors.TextSecondary,
                )
                Spacer(Modifier.height(Spacing.xl))
                Box(Modifier.width(32.dp).height(3.dp).background(MuteifyColors.Lime))
                Spacer(Modifier.height(Spacing.xl))
                MuteifyTextField(
                    state = name,
                    placeholder = stringResource(R.string.onboarding_name_hint),
                    maxLength = 40,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { onFinish(name.text.toString()) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.lg))
                PrimaryButton(stringResource(R.string.onboarding_start), onClick = { onFinish(name.text.toString()) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun BrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Image(
            painter = painterResource(R.drawable.muteify_logo),
            contentDescription = null,
            modifier = Modifier.size(52.dp),
        )
        Column {
            Text(AppInfo.NAME, style = MaterialTheme.typography.titleLarge, color = MuteifyColors.Lime)
            Text(stringResource(R.string.onboarding_footer), style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary)
        }
    }
}
