package com.muteify.app.core.network

import com.muteify.app.data.importer.ImportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * One shared client: connection pool and cache are reused by importers and image loading.
 * [OkHttpClient.Builder.callTimeout] bounds a whole request, so a server that answers byte
 * by byte cannot keep a sync or a song spinning for minutes.
 */
fun createHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .callTimeout(25, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

data class HttpResult(val code: Int, val body: String)

/** GET returning status and body; network failures become [ImportException]. */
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
 * Runs the call on the IO pool. Cancelling the coroutine cancels the call too, so a song
 * the user skipped or a screen they left stops using the network at once.
 */
private suspend fun OkHttpClient.execute(request: Request): HttpResult =
    withContext(Dispatchers.IO) {
        val call = newCall(request)
        val cancelOnAbort = coroutineContext.job.invokeOnCompletion { if (it != null) call.cancel() }
        try {
            call.execute().use { response -> HttpResult(response.code, response.body.string()) }
        } catch (e: IOException) {
            ensureActive()
            throw ImportException("Sem conexão com o serviço. Verifique a internet e tente de novo.", e)
        } finally {
            cancelOnAbort.dispose()
        }
    }
