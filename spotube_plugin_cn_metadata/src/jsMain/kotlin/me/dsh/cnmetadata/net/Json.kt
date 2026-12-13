package me.dsh.cnmetadata.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Lenient JSON + tiny accessors so we can map NetEase's loosely-typed payloads
 * without declaring dozens of @Serializable DTOs.
 */
internal val NE_JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

internal fun parseObj(body: String?): JsonObject? {
    if (body.isNullOrBlank()) return null
    return runCatching { NE_JSON.parseToJsonElement(body) as? JsonObject }.getOrNull()
}

internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
internal fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
internal fun JsonObject.dbl(k: String): Double? = (this[k] as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
internal fun JsonObject.arr(k: String): JsonArray? = this[k] as? JsonArray
internal fun JsonArray.objects(): List<JsonObject> = this.mapNotNull { it as? JsonObject }
