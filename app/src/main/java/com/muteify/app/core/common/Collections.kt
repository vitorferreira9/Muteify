package com.muteify.app.core.common

import kotlinx.serialization.json.Json

/** JSON for data the app reads from others (services, older saves): unknown fields are skipped. */
val LenientJson: Json = Json { ignoreUnknownKeys = true }

/**
 * A map that keeps the [maxEntries] most recently used entries and drops the oldest. Not
 * thread-safe: guard it with `synchronized` when coroutines share it.
 */
fun <K, V> lruMap(maxEntries: Int): MutableMap<K, V> =
    object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?) = size > maxEntries
    }
