package com.muteify.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.UserFacingException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Longest a request may keep its caller waiting, from connecting to the last byte. */
private const val REQUEST_TIMEOUT_MS = 25_000L

private val OFFLINE = UiText.of(R.string.error_offline)

/**
 * One shared client: connection pool and cache are reused by importers, image loading and
 * the updater. HTTP/2 pings find connections the network dropped without notice, and the
 * pool is emptied when the device switches networks, so no request waits on a dead socket.
 */
fun createHttpClient(context: Context): OkHttpClient {
    val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = client.connectionPool.evictAll()
            override fun onLost(network: Network) = client.connectionPool.evictAll()
        },
    )
    return client
}

data class HttpResult(val code: Int, val body: String)

/** GET returning status and body; network failures become [UserFacingException]. */
suspend fun OkHttpClient.getText(url: String, headers: Map<String, String> = emptyMap()): HttpResult =
    execute(Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build())

/** POST of a JSON body; same error handling as [getText]. */
suspend fun OkHttpClient.postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): HttpResult =
    execute(
        Request.Builder().url(url)
            .post(json.toRequestBody("application/json".toMediaType()))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build(),
    )

/**
 * Runs the call on OkHttp's threads and suspends until it is answered. Cancelling the
 * coroutine, or [REQUEST_TIMEOUT_MS] passing, cancels the call and releases the caller at
 * once, even while the call is still stuck in a lookup or a socket.
 */
private suspend fun OkHttpClient.execute(request: Request): HttpResult =
    withTimeoutOrNull(REQUEST_TIMEOUT_MS) { newCall(request).await() } ?: throw UserFacingException(OFFLINE)

private suspend fun Call.await(): HttpResult = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            try {
                continuation.resume(response.use { HttpResult(it.code, it.body.string()) })
            } catch (e: IOException) {
                onFailure(call, e)
            }
        }

        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(UserFacingException(OFFLINE, e))
        }
    })
}
