package com.muteify.app.feature.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.muteify.app.R
import com.muteify.app.appContainer
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.asString
import com.muteify.app.core.common.songCount
import com.muteify.app.core.common.userMessage
import com.muteify.app.core.design.LoadingSpinner
import com.muteify.app.core.design.MuteifyColors
import com.muteify.app.core.design.MuteifySheet
import com.muteify.app.core.design.PrimaryButton
import com.muteify.app.core.design.SecondaryButton
import com.muteify.app.core.design.SheetTitle
import com.muteify.app.core.design.Spacing
import com.muteify.app.data.share.PlaylistCode
import com.muteify.app.data.share.PlaylistSharer
import kotlinx.coroutines.CancellationException

/**
 * Shares playlist [playlistId] in a sheet: its QR code, which another phone scans to open
 * Muteify on the playlist, and the same code as text to copy or send, which is pasted in
 * Import. [onDone] when it closes.
 */
@Composable
fun PlaylistShareSheet(playlistId: Long, name: String, onDone: () -> Unit) {
    val sharer = appContainer().sharer
    var shared by remember(playlistId) { mutableStateOf<PlaylistSharer.Shared?>(null) }
    var error by remember(playlistId) { mutableStateOf<UiText?>(null) }
    LaunchedEffect(playlistId) {
        try {
            shared = sharer.share(playlistId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.userMessage(UiText.of(R.string.share_error))
        }
    }
    MuteifySheet(onDone) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = Spacing.screen).padding(bottom = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SheetTitle(stringResource(R.string.share_title, name), Modifier.fillMaxWidth())
            val ready = shared
            val failed = error
            when {
                failed != null -> Text(failed.asString(), style = MaterialTheme.typography.bodyMedium)
                ready == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    LoadingSpinner()
                    Text(stringResource(R.string.share_preparing), style = MaterialTheme.typography.bodyMedium)
                }
                else -> SharedCode(ready)
            }
        }
    }
}

@Composable
private fun SharedCode(shared: PlaylistSharer.Shared) {
    val context = LocalContext.current
    val qr = remember(shared.code) { if (shared.fitsQr) qrBitmap(PlaylistCode.appLink(shared.code)) else null }
    var copied by remember(shared.code) { mutableStateOf(false) }
    if (qr != null) {
        Box(
            Modifier
                .size(240.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(12.dp),
        ) {
            Image(
                qr,
                stringResource(R.string.share_qr),
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    Text(
        "${shared.name} · ${songCount(shared.songs)}",
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(if (qr != null) R.string.share_how else R.string.share_how_no_qr),
        style = MaterialTheme.typography.bodySmall,
        color = MuteifyColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
    Text(
        shared.code,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MuteifyColors.TextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MuteifyColors.SurfaceHigh)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    )
    ShareNotes(shared)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        PrimaryButton(
            stringResource(if (copied) R.string.share_copied else R.string.share_copy),
            onClick = {
                copyCode(context, shared)
                copied = true
            },
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(stringResource(R.string.share_send), onClick = { sendCode(context, shared) }, modifier = Modifier.weight(1f))
    }
}

/** What the code leaves out, if anything. */
@Composable
private fun ShareNotes(shared: PlaylistSharer.Shared) {
    val notes = listOfNotNull(
        shared.leftOut.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.share_left_out, it, it) },
        shared.cut.takeIf { it > 0 }?.let { (shared.songs + shared.leftOut).let { n -> pluralStringResource(R.plurals.share_truncated, n, n) } },
    )
    notes.forEach {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MuteifyColors.TextSecondary, textAlign = TextAlign.Center)
    }
}

/** Copies the code; Muteify's own "copied, import?" prompt leaves it alone. */
private fun copyCode(context: Context, shared: PlaylistSharer.Shared) {
    CopiedLinks.ignore(shared.code)
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(shared.name, shared.code))
}

/** Android's share sheet with the code and a line that says what to do with it. */
private fun sendCode(context: Context, shared: PlaylistSharer.Shared) {
    val text = context.getString(R.string.share_message, shared.name, shared.code)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
        .putExtra(Intent.EXTRA_TITLE, shared.name)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_title, shared.name)))
}

/** One pixel per QR module; drawn scaled up without smoothing. */
private fun qrBitmap(text: String): ImageBitmap {
    val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 0)
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    val size = matrix.width
    val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) BLACK else WHITE }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
