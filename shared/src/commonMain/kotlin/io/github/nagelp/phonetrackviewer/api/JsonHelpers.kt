package io.github.nagelp.phonetrackviewer.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// PhoneTrack is written in PHP, whose JSON is loosely typed: a number may arrive as
// "50.1" or 50.1, and an empty map is encoded as [] instead of {}. So instead of
// mapping the JSON onto classes, the parsers walk it by hand with these tolerant helpers.
// That also means fields we don't ask for (such as secret share tokens) are never kept.

internal fun JsonElement.stringAt(key: String): String? {
    val value = (this as? JsonObject)?.get(key)
    return if (value is JsonPrimitive && value !is JsonNull) value.content else null
}

internal fun JsonElement.doubleAt(key: String): Double? = stringAt(key)?.toDoubleOrNull()

internal fun JsonElement.longAt(key: String): Long? =
    stringAt(key)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }

/** The values of a JSON object, or the elements of a JSON array. */
internal fun JsonElement?.children(): Collection<JsonElement> = when (this) {
    is JsonObject -> values
    is JsonArray -> this
    else -> emptyList()
}
