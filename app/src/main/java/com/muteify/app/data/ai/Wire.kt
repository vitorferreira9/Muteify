package com.muteify.app.data.ai

import android.util.Log
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.UserFacingException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/*
 * The two APIs spoken: OpenAI's chat completions, which most services and local programs have,
 * and Anthropic's Messages. Replies are streamed. The conversation is kept in the provider's own
 * format and replies go back to it exactly as they came, since some carry signed fields.
 */

private const val TAG = "Assistant"
private const val ANTHROPIC_VERSION = "2023-06-01"
private const val MAX_TOKENS = 16000

/** Anthropic's models that can hand a refused request to another model by themselves. */
private val WITH_FALLBACK = setOf(
    "claude-fable-5-2", "claude-fable-5-1", "claude-opus-5-6", "claude-opus-5-5", "claude-opus-5",
    "claude-sonnet-5-6", "claude-sonnet-5-5",
)
private val NOT_CHAT = listOf("embed", "whisper", "tts", "dall-e", "moderation", "audio", "image", "realtime", "transcribe")

/** A tool as the model is told of it. */
data class ToolSpec(val name: String, val description: String, val schema: JsonObject)

data class Call(val id: String, val name: String, val input: JsonElement)

/** One reply of the model. */
data class Turn(
    /** The reply as the conversation keeps it. */
    val message: JsonObject,
    val calls: List<Call>,
    val refused: Boolean,
    /** Cut off by the length limit. */
    val cut: Boolean,
)

fun userMessage(text: String): JsonObject = obj("role" to "user", "content" to text)

/** What the tools answered, as the messages that follow the model's calls. */
fun resultMessages(provider: AiProvider, results: List<Pair<Call, Result<JsonElement>>>): List<JsonObject> {
    fun text(result: Result<JsonElement>) =
        result.fold({ it.toString() }, { obj("error" to it.message.orEmpty()).toString() })
    if (provider != AiProvider.ANTHROPIC) {
        return results.map { (call, result) -> obj("role" to "tool", "tool_call_id" to call.id, "content" to text(result)) }
    }
    if (results.isEmpty()) return emptyList()
    val blocks = results.map { (call, result) ->
        obj("type" to "tool_result", "tool_use_id" to call.id, "content" to text(result), "is_error" to result.isFailure)
    }
    return listOf(obj("role" to "user", "content" to blocks))
}

internal fun requestBody(endpoint: Endpoint, system: String, tools: List<ToolSpec>, history: List<JsonObject>): JsonObject {
    if (endpoint.provider == AiProvider.ANTHROPIC) {
        val fields = mutableMapOf<String, Any?>(
            "model" to endpoint.model,
            "max_tokens" to MAX_TOKENS,
            "system" to system,
            "tools" to tools.map { obj("name" to it.name, "description" to it.description, "input_schema" to it.schema) },
            "messages" to history,
            "stream" to true,
            "cache_control" to obj("type" to "ephemeral"),
        )
        if (endpoint.model in WITH_FALLBACK) fields["fallbacks"] = "default"
        return json(fields) as JsonObject
    }
    return obj(
        "model" to endpoint.model,
        "messages" to listOf(obj("role" to "system", "content" to system)) + history,
        "tools" to tools.map {
            obj("type" to "function", "function" to obj("name" to it.name, "description" to it.description, "parameters" to it.schema))
        },
        "stream" to true,
    )
}

internal fun modelIds(provider: AiProvider, body: JsonElement): List<String> {
    val models = body["data"].list.ifEmpty { body["models"].list }
    val ids = models
        // OpenRouter says which of its models take tools.
        .filter { model -> model["supported_parameters"] == null || model["supported_parameters"].list.any { it.string == "tools" } }
        .mapNotNull { (it["id"].string ?: it["name"].string)?.removePrefix("models/") }
        .filter { id -> provider.local || NOT_CHAT.none { it in id } }
        .distinct()
    // Anthropic lists the newest first, which is worth keeping.
    return if (provider == AiProvider.ANTHROPIC) ids else ids.sorted()
}

/** The message inside a service's error body, short enough to show. */
private fun errorText(body: String): String {
    var value = runCatching { Json.parseToJsonElement(body) }.getOrNull()
    // Gemini wraps its error in a list.
    value = value.list.firstOrNull() ?: value
    return (value["error"]["message"].string ?: value["error"].string ?: body).take(240)
}

private fun failure(id: Int, vararg args: Any) = UserFacingException(UiText.Res(id, args.toList()))

class Wire(shared: OkHttpClient) {
    /** A model on the user's computer may stay quiet for minutes before the first word. */
    private val client = shared.newBuilder().readTimeout(300, TimeUnit.SECONDS).build()

    private fun request(endpoint: Endpoint, path: String, body: JsonObject?): Request {
        val builder = Request.Builder().url("${endpoint.url}/$path")
        body?.let { builder.post(it.toString().toRequestBody("application/json".toMediaType())) }
        if (endpoint.provider == AiProvider.ANTHROPIC) {
            builder.header("anthropic-version", ANTHROPIC_VERSION)
            endpoint.key?.let { builder.header("x-api-key", it) }
            if (body?.containsKey("fallbacks") == true) builder.header("anthropic-beta", "server-side-fallback-2026-07-01")
        } else {
            endpoint.key?.let { builder.header("Authorization", "Bearer $it") }
        }
        return builder.build()
    }

    /** Runs the request and hands an accepted answer to [read]; cancelling cuts the connection. */
    private suspend fun <T> send(endpoint: Endpoint, request: Request, read: suspend (Response) -> T): T = coroutineScope {
        val call = client.newCall(request)
        val watcher = launch(Dispatchers.Unconfined) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            withContext(Dispatchers.IO) {
                var answered = false
                try {
                    call.execute().use { response ->
                        answered = true
                        if (!response.isSuccessful) throw httpFailure(response)
                        read(response)
                    }
                } catch (e: IOException) {
                    ensureActive()
                    Log.w(TAG, "request failed", e)
                    throw when {
                        answered -> failure(R.string.ai_error_stream)
                        endpoint.provider.local -> failure(R.string.ai_error_local, endpoint.url)
                        else -> failure(R.string.error_offline)
                    }
                }
            }
        } finally {
            // Disposing without cancelling the finished call is harmless.
            watcher.cancel()
        }
    }

    private fun httpFailure(response: Response): UserFacingException {
        val body = runCatching { response.body.string() }.getOrDefault("")
        Log.w(TAG, "HTTP ${response.code}: ${body.take(600)}")
        return when (response.code) {
            401, 403 -> failure(R.string.ai_error_key)
            429 -> failure(R.string.ai_error_limit)
            else -> failure(R.string.ai_error_server, response.code.toString(), errorText(body))
        }
    }

    /** The models the provider offers that can hold this chat. */
    suspend fun models(endpoint: Endpoint): List<String> {
        val path = if (endpoint.provider == AiProvider.ANTHROPIC) "models?limit=1000" else "models"
        return send(endpoint, request(endpoint, path, null)) { response ->
            val body = runCatching { Json.parseToJsonElement(response.body.string()) }.getOrNull()
                ?: throw failure(R.string.ai_error_stream)
            modelIds(endpoint.provider, body)
        }
    }

    /** Asks for the next reply, handing each piece of text to [onText] as it comes. */
    suspend fun reply(
        endpoint: Endpoint,
        system: String,
        tools: List<ToolSpec>,
        history: List<JsonObject>,
        onText: (String) -> Unit,
    ): Turn {
        val path = if (endpoint.provider == AiProvider.ANTHROPIC) "messages" else "chat/completions"
        val body = requestBody(endpoint, system, tools, history)
        return send(endpoint, request(endpoint, path, body)) { response ->
            val reader = StreamReader(endpoint.provider)
            val source = response.body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                reader.line(line, onText)
            }
            reader.finish()
        }
    }
}

/** Puts a streamed reply back together. */
internal class StreamReader(private val provider: AiProvider) {
    private val text = StringBuilder()
    /** OpenAI: the tool calls. Anthropic: every content block. */
    private val parts = mutableListOf<MutableMap<String, JsonElement>>()
    /** The JSON of each Anthropic block's input, which comes in pieces. */
    private val inputs = mutableMapOf<Int, StringBuilder>()
    /** OpenRouter's reasoning, which its models want back. */
    private val reasoning = mutableListOf<JsonElement>()
    private var stop = ""
    private var ended = false

    fun line(line: String, onText: (String) -> Unit) {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return
        val data = trimmed.removePrefix("data:").trim()
        if (data == "[DONE]") {
            ended = true
            return
        }
        val event = runCatching { Json.parseToJsonElement(data) }.getOrNull() ?: return
        event["error"]?.let { if (it != JsonNull) throw failure(R.string.ai_error_server, "stream", errorText(data)) }
        if (provider == AiProvider.ANTHROPIC) anthropic(event, onText) else openAi(event, onText)
    }

    private fun show(piece: String, onText: (String) -> Unit) {
        text.append(piece)
        onText(piece)
    }

    private fun append(map: MutableMap<String, JsonElement>, field: String, more: String) {
        map[field] = json(map[field].string.orEmpty() + more)
    }

    private fun openAi(event: JsonElement, onText: (String) -> Unit) {
        val choice = event["choices"].list.firstOrNull()
        choice["finish_reason"].string?.let {
            stop = it
            ended = true
        }
        val delta = choice["delta"]
        delta["content"].string?.takeIf { it.isNotEmpty() }?.let { show(it, onText) }
        reasoning += delta["reasoning_details"].list
        for (piece in delta["tool_calls"].list) {
            val id = piece["id"].string?.takeIf { it.isNotEmpty() }
            // Gemini leaves the index out: a new id is then a new call.
            val index = piece["index"].int?.toInt() ?: run {
                val found = if (id == null) -1 else parts.indexOfFirst { it["id"].string == id }
                when {
                    found >= 0 -> found
                    id != null -> parts.size
                    else -> maxOf(parts.size - 1, 0)
                }
            }
            while (parts.size <= index) {
                parts += mutableMapOf("id" to json(""), "type" to json("function"), "function" to obj("name" to "", "arguments" to ""))
            }
            val call = parts[index]
            if (id != null) call["id"] = json(id)
            val function = (call["function"] as JsonObject).toMutableMap()
            piece["function"]["name"].string?.takeIf { it.isNotEmpty() }?.let { function["name"] = json(it) }
            piece["function"]["arguments"].string?.let { append(function, "arguments", it) }
            call["function"] = JsonObject(function)
            // Signatures and the like, which go back untouched.
            piece["extra_content"]?.let { call["extra_content"] = it }
        }
    }

    private fun anthropic(event: JsonElement, onText: (String) -> Unit) {
        val index = event["index"].int?.toInt() ?: 0
        when (event["type"].string) {
            "content_block_start" -> {
                while (parts.size <= index) parts += mutableMapOf<String, JsonElement>()
                parts[index] = (event["content_block"] as? JsonObject).orEmpty().toMutableMap()
            }
            "content_block_delta" -> {
                val block = parts.getOrNull(index) ?: return
                val delta = event["delta"]
                when (delta["type"].string) {
                    "text_delta" -> delta["text"].string.orEmpty().let {
                        append(block, "text", it)
                        show(it, onText)
                    }
                    "input_json_delta" -> inputs.getOrPut(index, ::StringBuilder).append(delta["partial_json"].string.orEmpty())
                    "thinking_delta" -> append(block, "thinking", delta["thinking"].string.orEmpty())
                    "signature_delta" -> append(block, "signature", delta["signature"].string.orEmpty())
                }
            }
            "content_block_stop" -> inputs[index]?.toString()?.takeIf { it.isNotEmpty() }?.let { input ->
                parts.getOrNull(index)?.put("input", runCatching { Json.parseToJsonElement(input) }.getOrNull() ?: obj())
            }
            "message_delta" -> event["delta"]["stop_reason"].string?.let { stop = it }
            "message_stop" -> ended = true
        }
    }

    fun finish(): Turn {
        if (!ended) throw failure(R.string.ai_error_stream)
        val refused = stop == "refusal" || stop == "content_filter"
        val cut = stop == "length" || stop == "max_tokens"
        return if (provider == AiProvider.ANTHROPIC) finishAnthropic(refused, cut) else finishOpenAi(refused, cut)
    }

    private fun finishAnthropic(refused: Boolean, cut: Boolean): Turn {
        // What came before a fallback block is from the model that refused.
        val fallback = parts.indexOfLast { it["type"].string == "fallback" }
        val content = parts.filterIndexed { i, block ->
            val type = block["type"].string
            val stale = i < fallback && type in setOf("thinking", "redacted_thinking", "tool_use")
            !stale && type != null && !(type == "text" && block["text"].string.isNullOrEmpty())
        }.map(::JsonObject)
        val calls = content.filter { it["type"].string == "tool_use" }
            .map { Call(it["id"].string.orEmpty(), it["name"].string.orEmpty(), it["input"] ?: obj()) }
        return Turn(obj("role" to "assistant", "content" to content), calls, refused, cut)
    }

    private fun finishOpenAi(refused: Boolean, cut: Boolean): Turn {
        val calls = mutableListOf<Call>()
        parts.forEachIndexed { i, part ->
            // Some local programs send no id, and the answer has to name one.
            if (part["id"].string.isNullOrEmpty()) part["id"] = json("call_$i")
            val name = part["function"]["name"].string.orEmpty()
            val arguments = part["function"]["arguments"].string.orEmpty()
            // Kept as text when unreadable: the tool then says what is wrong.
            val input = if (arguments.isBlank()) obj() else {
                runCatching { Json.parseToJsonElement(arguments) }.getOrNull()?.takeIf { it is JsonObject } ?: json(arguments)
            }
            if (input.string != null || arguments.isBlank()) part["function"] = obj("name" to name, "arguments" to "{}")
            calls += Call(part["id"].string.orEmpty(), name, input)
        }
        val message = mutableMapOf<String, Any?>("role" to "assistant", "content" to text.toString())
        if (parts.isNotEmpty()) message["tool_calls"] = parts.map(::JsonObject)
        if (reasoning.isNotEmpty()) message["reasoning_details"] = reasoning
        return Turn(json(message) as JsonObject, calls, refused, cut)
    }
}
