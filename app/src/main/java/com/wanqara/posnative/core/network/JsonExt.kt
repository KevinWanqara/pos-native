package com.wanqara.posnative.core.network

import com.wanqara.posnative.core.money.dec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.math.BigDecimal

/** Small, allocation-light readers for loosely typed backend JSON. */

fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

fun JsonObject.strOr(key: String, default: String = ""): String = str(key) ?: default

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

/** Backend booleans arrive as true/false, 1/0 or "1"/"0". */
fun JsonObject.bool(key: String): Boolean {
    val p = this[key] as? JsonPrimitive ?: return false
    if (p is JsonNull) return false
    p.booleanOrNull?.let { return it }
    p.intOrNull?.let { return it != 0 }
    return p.contentOrNull == "1" || p.contentOrNull.equals("true", ignoreCase = true)
}

fun JsonObject.decimal(key: String): BigDecimal = dec(str(key))

fun JsonObject.int(key: String, default: Int = 0): Int =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: default

fun JsonElement?.asObj(): JsonObject? = this as? JsonObject

/** `data` of a Laravel resource response, as array. */
fun JsonObject.dataArray(): List<JsonObject> = arr("data")?.mapNotNull { it as? JsonObject } ?: emptyList()

/** `data` of a Laravel resource response, as object. */
fun JsonObject.dataObject(): JsonObject? = obj("data")

/** Copy with some keys replaced (JsonObject is immutable). */
fun JsonObject.with(vararg pairs: Pair<String, JsonElement>): JsonObject =
    JsonObject(LinkedHashMap(this).apply { pairs.forEach { (k, v) -> put(k, v) } })

fun JsonObject.without(vararg keys: String): JsonObject =
    JsonObject(LinkedHashMap(this).apply { keys.forEach { remove(it) } })
