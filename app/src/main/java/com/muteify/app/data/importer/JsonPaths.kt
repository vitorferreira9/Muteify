package com.muteify.app.data.importer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Small helpers for reading provider JSON without a class per response shape. */
internal fun JsonElement.path(vararg keys: String): JsonElement? =
    keys.fold(this as JsonElement?) { node, key -> (node as? JsonObject)?.get(key) }

internal fun JsonElement.string(vararg keys: String): String? =
    (path(*keys) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

internal fun JsonElement.array(vararg keys: String): List<JsonElement> =
    (path(*keys) as? JsonArray).orEmpty()

/** First value stored under [key] anywhere below this node, depth first. */
internal fun JsonElement.deepFind(key: String): JsonElement? = when (this) {
    is JsonObject -> this[key] ?: values.firstNotNullOfOrNull { it.deepFind(key) }
    is JsonArray -> firstNotNullOfOrNull { it.deepFind(key) }
    else -> null
}

/** Every value stored under [key] below this node, in document order, without descending into matches. */
internal fun JsonElement.deepFindAll(key: String, out: MutableList<JsonElement> = mutableListOf()): List<JsonElement> {
    when (this) {
        is JsonObject -> forEach { (k, v) -> if (k == key) out += v else v.deepFindAll(key, out) }
        is JsonArray -> forEach { it.deepFindAll(key, out) }
        else -> Unit
    }
    return out
}

internal fun JsonElement.deepString(key: String): String? =
    (deepFind(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
