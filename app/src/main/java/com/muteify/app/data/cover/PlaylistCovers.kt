package com.muteify.app.data.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import android.widget.Toast
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import com.muteify.app.R
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.data.repository.LibraryRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Covers the user chose for playlists. Each is a copy in the app's own files, so it outlives
 * the photo it came from, under a name of its own, so no image cache shows the one before.
 * Work runs in the application's [scope]: the sheet that asked for it may be gone already.
 */
class PlaylistCovers(
    private val context: Context,
    private val library: LibraryRepository,
    private val scope: CoroutineScope,
) {
    private val directory = File(context.filesDir, "playlist-covers")

    /** Keeps [sweep] from deleting a file whose playlist is still being updated. */
    private val lock = Mutex()

    /** Shows [image] as the cover of a playlist; a toast tells when it cannot be read. */
    fun set(playlistId: Long, image: Uri) {
        scope.launch {
            runCatchingCancellable { lock.withLock { library.setOwnCover(playlistId, save(image)) } }.onFailure {
                Log.w(TAG, "could not use the image", it)
                withContext(Dispatchers.Main) { Toast.makeText(context, R.string.cover_error, Toast.LENGTH_LONG).show() }
            }
        }
    }

    /** Back to the cover the playlist has by itself. */
    fun remove(playlistId: Long) {
        scope.launch { library.setOwnCover(playlistId, null) }
    }

    /** Deletes the images no playlist shows any more. */
    fun sweep() {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                val files = directory.listFiles().orEmpty()
                if (files.isEmpty()) return@withLock
                val used = library.ownCovers().toSet()
                files.filter { Uri.fromFile(it).toString() !in used }.forEach { it.delete() }
            }
        }
    }

    /** Copies the middle square of [image] and returns the address of the copy. */
    private suspend fun save(image: Uri): String = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context)
            .data(image)
            .size(SIDE)
            .scale(Scale.FILL)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
        val bitmap = when (val result = SingletonImageLoader.get(context).execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }
        directory.mkdirs()
        val file = File(directory, "${UUID.randomUUID()}.jpg")
        file.outputStream().use { square(bitmap).compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        Uri.fromFile(file).toString()
    }

    /** The middle square of [image], at most [SIDE] wide; see-through parts turn dark. */
    private fun square(image: Bitmap): Bitmap {
        val side = minOf(image.width, image.height)
        val left = (image.width - side) / 2
        val top = (image.height - side) / 2
        val size = minOf(side, SIDE)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { square ->
            Canvas(square).apply {
                drawColor(Color.rgb(24, 24, 24))
                drawBitmap(image, Rect(left, top, left + side, top + side), Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
    }

    private companion object {
        const val TAG = "MuteifyCovers"

        /** Wide enough for the largest a cover is drawn. */
        const val SIDE = 640
        const val QUALITY = 90
    }
}
