package com.muteify.app.core.network

import com.muteify.app.data.importer.ImportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One shared client: connection pool and cache are reused by importers and image loading. */
fun createHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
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

private suspend fun OkHttpClient.execute(request: Request): HttpResult =
    withContext(Dispatchers.IO) {
        try {
            newCall(request).execute().use { response -> HttpResult(response.code, response.body.string()) }
        } catch (e: IOException) {
            throw ImportException("Sem conexão com o serviço. Verifique a internet e tente de novo.", e)
        }
    }
