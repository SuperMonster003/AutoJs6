package org.autojs.plugin.alarm.api

/**
 * Minimal JSON writer and reader for the value tree of [AlarmValues], used for the event document of the
 * [AlarmPluginActions.HOST_TRIGGER] broadcast. It has no dependency, so the host, the plugin and the JVM tests produce
 * the same text. Objects keep their key order; integral numbers read back as `Long`, other numbers as `Double`; an
 * array of integers reads back as `LongArray`, an array of strings as a string list and an array of objects as a map
 * list.
 *
 * zh-CN: [AlarmValues] 值树的极简 JSON 写读, 用于 [AlarmPluginActions.HOST_TRIGGER] 广播的事件文档. 它不依赖任何库, 因此宿主, 插件与 JVM 测试
 * 生成相同的文本. 对象保持键序; 整数读回为 `Long`, 其他数字为 `Double`; 整数数组读回为 `LongArray`, 字符串数组为字符串列表, 对象数组为 map 列表.
 */
object AlarmJson {

    private val BACKSLASH: Char = 92.toChar()
    private const val QUOTE = '"'
    private const val HEX = "0123456789abcdef"

    /** Writes [values] as a JSON object; throws [IllegalArgumentException] for a value outside the value tree. */
    fun write(values: Map<String, Any?>): String = StringBuilder().also { writeValue(it, values) }.toString()

    /**
     * Parses a JSON object into the value tree; null for blank, malformed or non-object text, and for nesting deeper
     * than [MAX_DEPTH].
     */
    fun parse(text: String?): Map<String, Any?>? {
        if (text.isNullOrBlank()) return null
        return try {
            val reader = Reader(text)
            reader.skipWhitespace()
            val value = reader.readValue(0)
            reader.skipWhitespace()
            if (!reader.atEnd()) return null
            @Suppress("UNCHECKED_CAST")
            value as? Map<String, Any?>
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }
    }

    /** Deepest nesting [parse] accepts. */
    const val MAX_DEPTH = 16

    private fun writeValue(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is String -> writeString(out, value)
            is Boolean -> out.append(value.toString())
            is Int, is Long -> out.append(value.toString())
            is Double -> {
                require(!value.isNaN() && !value.isInfinite()) { "JSON cannot carry $value" }
                if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) out.append(value.toLong().toString()).append(".0") else out.append(value.toString())
            }
            is LongArray -> {
                out.append('[')
                value.forEachIndexed { index, item -> if (index > 0) out.append(','); out.append(item.toString()) }
                out.append(']')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item -> if (index > 0) out.append(','); writeValue(out, item) }
                out.append(']')
            }
            is Map<*, *> -> {
                out.append('{')
                var first = true
                value.forEach { (key, item) ->
                    require(key is String) { "JSON object keys must be strings" }
                    if (!first) out.append(',')
                    first = false
                    writeString(out, key)
                    out.append(':')
                    writeValue(out, item)
                }
                out.append('}')
            }
            else -> throw IllegalArgumentException("Not a value tree node: ${value::class.java.name}")
        }
    }

    private fun writeString(out: StringBuilder, value: String) {
        out.append(QUOTE)
        for (c in value) {
            when {
                c == QUOTE || c == BACKSLASH -> out.append(BACKSLASH).append(c)
                c.code == 10 -> out.append(BACKSLASH).append('n')
                c.code == 13 -> out.append(BACKSLASH).append('r')
                c.code == 9 -> out.append(BACKSLASH).append('t')
                c.code < 0x20 || c.code == 0x2028 || c.code == 0x2029 -> {
                    out.append(BACKSLASH).append('u')
                    val code = c.code
                    out.append(HEX[(code shr 12) and 0xF]).append(HEX[(code shr 8) and 0xF]).append(HEX[(code shr 4) and 0xF]).append(HEX[code and 0xF])
                }
                else -> out.append(c)
            }
        }
        out.append(QUOTE)
    }

    private class Reader(private val text: String) {

        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && (text[index] == ' ' || text[index].code == 9 || text[index].code == 10 || text[index].code == 13)) index++
        }

        fun readValue(depth: Int): Any? {
            require(depth <= MAX_DEPTH) { "too deep" }
            skipWhitespace()
            return when (val c = text[index]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                QUOTE -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else throw IllegalArgumentException("unexpected '$c'")
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            require(text.startsWith(word, index)) { "expected $word" }
            index += word.length
            return value
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            index++
            skipWhitespace()
            if (text[index] == '}') {
                index++
                return map
            }
            while (true) {
                skipWhitespace()
                require(text[index] == QUOTE) { "expected a key" }
                val key = readString()
                skipWhitespace()
                require(text[index] == ':') { "expected ':'" }
                index++
                map[key] = readValue(depth + 1)
                skipWhitespace()
                when (text[index]) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return map
                    }
                    else -> throw IllegalArgumentException("expected ',' or '}'")
                }
            }
        }

        private fun readArray(depth: Int): Any {
            val items = ArrayList<Any?>()
            index++
            skipWhitespace()
            if (text[index] == ']') {
                index++
                return items
            }
            while (true) {
                items.add(readValue(depth + 1))
                skipWhitespace()
                when (text[index]) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return if (items.isNotEmpty() && items.all { it is Long }) LongArray(items.size) { items[it] as Long } else items
                    }
                    else -> throw IllegalArgumentException("expected ',' or ']'")
                }
            }
        }

        private fun readString(): String {
            val out = StringBuilder()
            index++
            while (true) {
                val c = text[index++]
                when {
                    c == QUOTE -> return out.toString()
                    c == BACKSLASH -> {
                        when (val escape = text[index++]) {
                            QUOTE, BACKSLASH, '/' -> out.append(escape)
                            'n' -> out.append(10.toChar())
                            'r' -> out.append(13.toChar())
                            't' -> out.append(9.toChar())
                            'b' -> out.append(8.toChar())
                            'f' -> out.append(12.toChar())
                            'u' -> {
                                val hex = text.substring(index, index + 4)
                                out.append(hex.toInt(16).toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException("bad escape")
                        }
                    }
                    c.code < 0x20 -> throw IllegalArgumentException("control character in string")
                    else -> out.append(c)
                }
            }
        }

        private fun readNumber(): Any {
            val start = index
            if (text[index] == '-') index++
            while (index < text.length && (text[index] in '0'..'9' || text[index] == '.' || text[index] == 'e' || text[index] == 'E' || text[index] == '+' || text[index] == '-')) index++
            val literal = text.substring(start, index)
            val integral = if (literal.any { it == '.' || it == 'e' || it == 'E' }) null else literal.toLongOrNull()
            return integral ?: literal.toDoubleOrNull() ?: throw IllegalArgumentException("bad number $literal")
        }
    }
}
