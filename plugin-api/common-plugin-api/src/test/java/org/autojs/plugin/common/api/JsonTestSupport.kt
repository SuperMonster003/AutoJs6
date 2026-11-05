package org.autojs.plugin.common.api

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

// Test sources compile against the org.json API of android.jar (no keySet, similar or toList) and run with the real
// org.json, so the tests use these helpers instead.

/** The member names of the object. */
internal fun JSONObject.keyNames(): Set<String> = keys().asSequence().toSet()

/** The items of the array. */
internal fun JSONArray.items(): List<Any?> = (0 until length()).map { get(it) }

/** [value] as plain Kotlin values with numbers compared by value, so that two JSON documents compare by content. */
internal fun canonical(value: Any?): Any? = when (value) {
    is JSONObject -> value.keyNames().associateWith { canonical(value.get(it)) }.toSortedMap()
    is JSONArray -> value.items().map(::canonical)
    is Number -> BigDecimal(value.toString()).stripTrailingZeros()
    else -> value
}
