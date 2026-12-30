package com.muteify.app.data.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/* Lenient reading of JSON whose shape is another program's: a missing piece is null. */

internal operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)

internal val JsonElement?.string: String?
    get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

internal val JsonElement?.int: Long?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toLongOrNull()

internal val JsonElement?.flag: Boolean?
    get() = (this as? JsonPrimitive)?.content?.toBooleanStrictOrNull()

internal val JsonElement?.list: List<JsonElement>
    get() = (this as? JsonArray).orEmpty()

/** A JSON object from Kotlin values: strings, numbers, booleans, lists, maps and JSON itself. */
internal fun obj(vararg fields: Pair<String, Any?>): JsonObject = JsonObject(fields.associate { (k, v) -> k to json(v) })

internal fun json(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k as String to json(v) })
    is Iterable<*> -> JsonArray(value.map(::json))
    else -> error("not JSON: $value")
}
