package org.autojs.autojs.core.plugin.xlsx

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.google.gson.stream.MalformedJsonException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeDate
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Symbol
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.Wrapper
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.util.Date
import org.mozilla.javascript.Function as RhinoFunction

/**
 * Builds the script values of a decoded row chunk: arrays, objects in key order and dates.
 * zh-CN: 构建解码后行块的脚本值: 数组, 按键顺序的对象与日期.
 */
interface RowValueFactory {
    fun array(items: List<Any?>): Any
    fun obj(entries: Map<String, Any?>): Any
    fun date(epochMillis: Double): Any
}

/**
 * Plain JVM values ([ArrayList], [LinkedHashMap], [Date]) for the bridges of the other engines and the JVM tests.
 * zh-CN: 普通 JVM 值 ([ArrayList], [LinkedHashMap], [Date]), 供其他引擎的桥接与 JVM 测试使用.
 */
object PlainRowValues : RowValueFactory {
    override fun array(items: List<Any?>): Any = ArrayList(items)
    override fun obj(entries: Map<String, Any?>): Any = LinkedHashMap(entries)
    override fun date(epochMillis: Double): Any = Date(epochMillis.toLong())
}

/**
 * Rhino values: arrays, plain objects and `Date` objects of [scope]. A key in the canonical form of an array index (`"2024"`)
 * becomes an index property, so `row[2024]` and `row["2024"]` both find it, as with `JSON.parse`.
 * zh-CN: Rhino 值: [scope] 中的数组, 普通对象与 `Date` 对象. 数组下标规范形式的键 (`"2024"`) 成为下标属性, 与 `JSON.parse` 一样 `row[2024]` 与
 * `row["2024"]` 都能取到.
 */
class RhinoRowValues(private val context: Context, private val scope: VarScope) : RowValueFactory {

    override fun array(items: List<Any?>): Any = context.newArray(scope, items.toTypedArray())

    override fun obj(entries: Map<String, Any?>): Any {
        val target: Scriptable = context.newObject(scope)
        for ((key, value) in entries) {
            val index = RowTransport.arrayIndexOf(key)
            if (index >= 0) target.put(index, target, value) else target.put(key, target, value)
        }
        return target
    }

    override fun date(epochMillis: Double): Any = context.newObject(scope, "Date", arrayOf<Any?>(epochMillis))
}

/**
 * The rows of one decoded chunk: [rows] is the array built by the [RowValueFactory], [rowCount] its length.
 * zh-CN: 一个已解码行块的行: [rows] 是 [RowValueFactory] 构建的数组, [rowCount] 是其长度.
 */
class DecodedRows(val rows: Any, val rowCount: Int)

/**
 * One encoded chunk of a write: [bytes] is the JSON array of [rowCount] rows, the first of them at index [firstRow] of the
 * script's array; [index] counts the chunks of the write from 0.
 * zh-CN: 一次写入中已编码的一个行块: [bytes] 是 [rowCount] 行的 JSON 数组, 其首行位于脚本数组的 [firstRow] 下标; [index] 从 0 起为本次写入的行块计数.
 */
class RowChunk(val index: Int, val firstRow: Int, val rowCount: Int, val bytes: ByteArray)

/**
 * The row chunk codec of the XLSX contract (3-Tally Sheet roadmap P1.2, D31, docs/dev/plugin-xlsx-contract.md "Row Chunks").
 *
 * Decoding turns a UTF-8 JSON array of rows into script values: a value position holding exactly `{"$d": number}` becomes a
 * date of those epoch milliseconds (appendix D Q7 (a), no time zone arithmetic), any other object (a `CellDetail` of the
 * `cells` mode, or an object row of the `header` mode) stays an object whose values are decoded the same way; an object row
 * itself is never a date. Encoding is the reverse with the rules of `JSON.stringify` for `undefined`, functions and
 * symbols (left out of objects, `null` in arrays); dates become `{"$d": epochMillis}`, and NaN, infinities, invalid dates,
 * BigInt and values that are not JSON refuse with `INVALID_ARGUMENT`. [RowChunker] cuts the encoded rows into chunks.
 *
 * The chunk itself travels through shared memory or a descriptor; [decode] and [write] take the mapped [ByteBuffer] or the
 * [FileChannel], and `RowChunkCarrier` binds them to the Android types.
 * zh-CN: XLSX 契约的行块编解码 (3-Tally Sheet 路线图 P1.2, D31, docs/dev/plugin-xlsx-contract.md "Row Chunks").
 *
 * 解码把 UTF-8 JSON 行数组转为脚本值: 值位置上恰为 `{"$d": number}` 的对象成为该纪元毫秒的日期 (附录 D Q7 (a), 不做时区换算), 其他对象 (`cells` 模式的
 * `CellDetail`, 或 `header` 模式的对象行) 保持为对象, 其值按同样规则解码; 对象行本身从不视为日期. 编码相反, `undefined`, 函数与 symbol 按
 * `JSON.stringify` 的规则处理 (对象中省略, 数组中为 `null`); 日期成为 `{"$d": epochMillis}`, NaN, 无穷, 无效日期, BigInt 与非 JSON 值以
 * `INVALID_ARGUMENT` 拒绝. [RowChunker] 把编码后的行切成行块.
 *
 * 行块本身经共享内存或描述符传递; [decode] 与 [write] 接收映射后的 [ByteBuffer] 或 [FileChannel], 由 `RowChunkCarrier` 对接 Android 类型.
 */
object RowTransport {

    /** Nesting limit of a decoded or encoded value, rows included. zh-CN: 解码或编码值的嵌套上限 (含行本身). */
    const val MAX_VALUE_DEPTH = 64

    private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991.0

    // Decoding.

    /**
     * Decodes one chunk from [input], which is closed afterwards. A malformed chunk fails with `INTERNAL`, a failing read
     * with `IO_ERROR`.
     * zh-CN: 从 [input] 解码一个行块, 结束后关闭 [input]. 格式错误的行块以 `INTERNAL` 失败, 读取失败以 `IO_ERROR` 失败.
     */
    fun decode(input: InputStream, factory: RowValueFactory): DecodedRows = try {
        JsonReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { reader -> decodeChunk(reader, factory) }
    } catch (e: XlsxPluginException) {
        throw e
    } catch (e: MalformedJsonException) {
        throw malformed(e.message)
    } catch (e: EOFException) {
        throw malformed("the chunk ends early")
    } catch (e: IOException) {
        throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot read the row chunk: ${e.message}", e)
    } catch (e: IllegalStateException) {
        throw malformed(e.message)
    } catch (e: NumberFormatException) {
        throw malformed(e.message)
    }

    /**
     * Decodes the [chunkBytes] bytes at the position of [buffer] (a mapped shared memory region); the buffer is not moved.
     * zh-CN: 解码 [buffer] (映射的共享内存区域) 当前位置起的 [chunkBytes] 字节; 不移动缓冲区位置.
     */
    fun decode(buffer: ByteBuffer, chunkBytes: Int, factory: RowValueFactory): DecodedRows {
        requireChunkBytes(chunkBytes)
        if (buffer.remaining() < chunkBytes) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "the shared memory holds ${buffer.remaining()} bytes, fewer than the $chunkBytes of the chunk")
        }
        val view = buffer.duplicate()
        view.limit(view.position() + chunkBytes)
        return decode(ByteBufferInputStream(view), factory)
    }

    /**
     * Decodes the first [chunkBytes] bytes of [channel] (a chunk file read from offset 0) with positional reads; the channel
     * stays open.
     * zh-CN: 以定位读取解码 [channel] (从偏移 0 读取的行块文件) 的前 [chunkBytes] 字节; 通道保持打开.
     */
    fun decode(channel: FileChannel, chunkBytes: Int, factory: RowValueFactory): DecodedRows {
        requireChunkBytes(chunkBytes)
        val size = try {
            channel.size()
        } catch (e: IOException) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot read the row chunk: ${e.message}", e)
        }
        if (size < chunkBytes) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "the chunk file holds $size bytes, fewer than the $chunkBytes of the chunk")
        }
        return decode(BufferedInputStream(ChannelInputStream(channel, chunkBytes.toLong()), 64 * 1024), factory)
    }

    private fun decodeChunk(reader: JsonReader, factory: RowValueFactory): DecodedRows {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) throw malformed("a row chunk must be a JSON array")
        reader.beginArray()
        val rows = ArrayList<Any?>()
        while (reader.hasNext()) {
            rows += when (reader.peek()) {
                JsonToken.BEGIN_ARRAY -> readArray(reader, factory, 1)
                JsonToken.BEGIN_OBJECT -> readObject(reader, factory, 1, rowLevel = true)
                else -> throw malformed("row ${rows.size} of the chunk is neither an array nor an object")
            }
        }
        reader.endArray()
        if (reader.peek() != JsonToken.END_DOCUMENT) throw malformed("data follows the row array")
        return DecodedRows(factory.array(rows), rows.size)
    }

    private fun readValue(reader: JsonReader, factory: RowValueFactory, depth: Int): Any? = when (reader.peek()) {
        JsonToken.NULL -> {
            reader.nextNull()
            null
        }
        JsonToken.BOOLEAN -> reader.nextBoolean()
        JsonToken.NUMBER -> reader.nextDouble()
        JsonToken.STRING -> reader.nextString()
        JsonToken.BEGIN_ARRAY -> readArray(reader, factory, depth + 1)
        JsonToken.BEGIN_OBJECT -> readObject(reader, factory, depth + 1, rowLevel = false)
        else -> throw malformed("unexpected ${reader.peek()}")
    }

    private fun readArray(reader: JsonReader, factory: RowValueFactory, depth: Int): Any {
        checkDecodeDepth(depth)
        reader.beginArray()
        val items = ArrayList<Any?>()
        while (reader.hasNext()) items += readValue(reader, factory, depth)
        reader.endArray()
        return factory.array(items)
    }

    private fun readObject(reader: JsonReader, factory: RowValueFactory, depth: Int, rowLevel: Boolean): Any {
        checkDecodeDepth(depth)
        reader.beginObject()
        val entries = LinkedHashMap<String, Any?>()
        var first = true
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (first && !rowLevel && name == XlsxContract.FIELD_DATE && reader.peek() == JsonToken.NUMBER) {
                val millis = reader.nextDouble()
                if (!reader.hasNext()) {
                    reader.endObject()
                    return factory.date(millis)
                }
                entries[name] = millis
            } else {
                entries[name] = readValue(reader, factory, depth)
            }
            first = false
        }
        reader.endObject()
        return factory.obj(entries)
    }

    private fun checkDecodeDepth(depth: Int) {
        if (depth > MAX_VALUE_DEPTH) throw malformed("values are nested deeper than $MAX_VALUE_DEPTH levels")
    }

    private fun malformed(detail: String?) =
        XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "malformed row chunk" + (detail?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""))

    // Encoding.

    /**
     * The JSON of one script row (an array, or an object keyed by column name); [rowIndex] names the row in errors.
     * zh-CN: 一个脚本行 (数组, 或以列名为键的对象) 的 JSON; [rowIndex] 用于在错误中指明该行.
     */
    fun encodeRow(row: Any?, rowIndex: Int): ByteArray {
        val output = ByteArrayOutputStream(256)
        val writer = JsonWriter(OutputStreamWriter(output, StandardCharsets.UTF_8))
        try {
            when (val value = unwrap(row)) {
                null -> throw InvalidValue("is null, not an array or an object")
                else -> when {
                    isArrayLike(value) -> writeArray(writer, value, 1)
                    isObjectLike(value) -> writeObject(writer, value, 1)
                    else -> throw InvalidValue("is ${describe(value)}, not an array or an object")
                }
            }
            writer.flush()
        } catch (e: InvalidValue) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.INVALID_ARGUMENT, "rows[$rowIndex]${e.path()} ${e.reason}")
        }
        return output.toByteArray()
    }

    private fun writeValue(writer: JsonWriter, raw: Any?, depth: Int) {
        val value = unwrap(raw)
        when {
            value == null || value === Scriptable.NOT_FOUND || isAbsent(value) -> writer.nullValue()
            value is CharSequence -> writer.value(value.toString())
            value is Boolean -> writer.value(value)
            value is Char -> writer.value(value.toString())
            value is BigInteger || value is BigDecimal -> throw InvalidValue("is a BigInt or BigDecimal; convert it to a Number or a String")
            value is Number -> writeNumber(writer, value.toDouble())
            value is NativeDate -> writeDate(writer, value.date)
            value is Date -> writeDate(writer, value.time.toDouble())
            isArrayLike(value) -> writeArray(writer, value, depth + 1)
            isObjectLike(value) -> writeObject(writer, value, depth + 1)
            else -> throw InvalidValue("is ${describe(value)}, which cannot be written to a cell")
        }
    }

    private fun writeNumber(writer: JsonWriter, number: Double) {
        if (number.isNaN() || number.isInfinite()) throw InvalidValue("is $number; NaN and infinite numbers cannot be written")
        if (number == Math.floor(number) && Math.abs(number) <= MAX_SAFE_INTEGER) writer.value(number.toLong()) else writer.value(number)
    }

    private fun writeDate(writer: JsonWriter, millis: Double) {
        if (millis.isNaN() || millis.isInfinite()) throw InvalidValue("is an invalid Date")
        writer.beginObject().name(XlsxContract.FIELD_DATE)
        writeNumber(writer, millis)
        writer.endObject()
    }

    private fun writeArray(writer: JsonWriter, value: Any, depth: Int) {
        checkEncodeDepth(depth)
        writer.beginArray()
        var index = 0
        fun item(item: Any?) {
            try {
                writeValue(writer, item, depth)
            } catch (e: InvalidValue) {
                throw e.at("[$index]")
            }
            index++
        }
        when (value) {
            is NativeArray -> {
                val length = value.length
                var i = 0L
                while (i < length) {
                    item(if (i <= Int.MAX_VALUE) value.get(i.toInt(), value) else null)
                    i++
                }
            }
            is Scriptable -> {
                val length = (ScriptableObject.getProperty(value, "length") as? Number)?.toLong() ?: 0L
                var i = 0L
                while (i < length && i <= Int.MAX_VALUE) {
                    item(ScriptableObject.getProperty(value, i.toInt()))
                    i++
                }
            }
            is Iterable<*> -> value.forEach { item(it) }
            is Array<*> -> value.forEach { item(it) }
        }
        writer.endArray()
    }

    private fun writeObject(writer: JsonWriter, value: Any, depth: Int) {
        checkEncodeDepth(depth)
        writer.beginObject()
        fun member(key: String, item: Any?) {
            val unwrapped = unwrap(item)
            if (unwrapped === Scriptable.NOT_FOUND || isAbsent(unwrapped)) return
            writer.name(key)
            try {
                writeValue(writer, unwrapped, depth)
            } catch (e: InvalidValue) {
                throw e.at(if (isIdentifier(key)) ".$key" else "[\"$key\"]")
            }
        }
        when (value) {
            is Scriptable -> for (id in value.ids) {
                when (id) {
                    is Int -> member(id.toString(), ScriptableObject.getProperty(value, id))
                    is CharSequence -> member(id.toString(), ScriptableObject.getProperty(value, id.toString()))
                }
            }
            is Map<*, *> -> for ((key, item) in value) {
                if (key != null) member(key.toString(), item)
            }
        }
        writer.endObject()
    }

    private fun checkEncodeDepth(depth: Int) {
        if (depth > MAX_VALUE_DEPTH) throw InvalidValue("is nested deeper than $MAX_VALUE_DEPTH levels (a value that contains itself?)")
    }

    private fun unwrap(value: Any?): Any? = if (value is Wrapper) value.unwrap() else value

    private fun isAbsent(value: Any?): Boolean = Undefined.isUndefined(value) || value is RhinoFunction || value is Symbol

    private fun isArrayLike(value: Any): Boolean =
        value is NativeArray || value is Iterable<*> || value is Array<*> || (value is Scriptable && value.className == "Array")

    private fun isObjectLike(value: Any): Boolean =
        (value is Scriptable && value !is NativeDate && !isAbsent(value)) || value is Map<*, *>

    private fun describe(value: Any): String = when (value) {
        is CharSequence -> "a string"
        is Number -> "a number"
        is Boolean -> "a boolean"
        is NativeDate, is Date -> "a Date"
        else -> "a value of type " + value.javaClass.simpleName.ifEmpty { value.javaClass.name }
    }

    private fun isIdentifier(key: String): Boolean =
        key.isNotEmpty() && (key[0].isLetter() || key[0] == '_' || key[0] == '$') && key.all { it.isLetterOrDigit() || it == '_' || it == '$' }

    /** An invalid script value; the levels above add their path segments. zh-CN: 无效脚本值; 外层逐级补上路径片段. */
    private class InvalidValue(val reason: String) : RuntimeException(reason, null, false, false) {
        private val segments = ArrayList<String>()
        fun at(segment: String): InvalidValue = apply { segments += segment }
        fun path(): String = segments.asReversed().joinToString("")
    }

    // Shared helpers.

    /**
     * Writes [chunk] at the position of [buffer] (a writable shared memory mapping of at least its size).
     * zh-CN: 把 [chunk] 写到 [buffer] (至少与其等大的可写共享内存映射) 的当前位置.
     */
    fun write(buffer: ByteBuffer, chunk: ByteArray) {
        if (buffer.remaining() < chunk.size) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the shared memory holds ${buffer.remaining()} bytes, fewer than the ${chunk.size} of the chunk")
        }
        buffer.put(chunk)
    }

    /**
     * Replaces the content of [channel] with [chunk], written from offset 0.
     * zh-CN: 用 [chunk] 替换 [channel] 的内容, 从偏移 0 写入.
     */
    fun write(channel: FileChannel, chunk: ByteArray) {
        try {
            channel.truncate(0)
            val source = ByteBuffer.wrap(chunk)
            var position = 0L
            while (source.hasRemaining()) position += channel.write(source, position)
        } catch (e: IOException) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot write the row chunk: ${e.message}", e)
        }
    }

    /**
     * Validates a `chunkBytes` value of the plugin: at least the 2 bytes of `[]`, at most `MAX_CHUNK_BYTES`.
     * zh-CN: 校验插件给出的 `chunkBytes`: 至少为 `[]` 的 2 字节, 至多 `MAX_CHUNK_BYTES`.
     */
    fun requireChunkBytes(chunkBytes: Int) {
        if (chunkBytes > XlsxContract.MAX_CHUNK_BYTES) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "a row chunk of $chunkBytes bytes is above the ${XlsxContract.MAX_CHUNK_BYTES} bytes ceiling")
        }
        if (chunkBytes < 2) throw malformed("chunkBytes is $chunkBytes")
    }

    /**
     * The index of [key] when it is the canonical form of an array index (`"0"`, `"2024"`, no sign or leading zero), else -1.
     * zh-CN: [key] 为数组下标的规范形式 (`"0"`, `"2024"`, 无符号, 无前导零) 时返回该下标, 否则返回 -1.
     */
    fun arrayIndexOf(key: String): Int {
        if (key.isEmpty() || key.length > 10 || (key.length > 1 && key[0] == '0')) return -1
        var value = 0L
        for (c in key) {
            if (c !in '0'..'9') return -1
            value = value * 10 + (c - '0')
        }
        return if (value <= Int.MAX_VALUE) value.toInt() else -1
    }

    private class ByteBufferInputStream(private val buffer: ByteBuffer) : InputStream() {
        override fun read(): Int = if (buffer.hasRemaining()) buffer.get().toInt() and 0xFF else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!buffer.hasRemaining()) return -1
            val count = minOf(len, buffer.remaining())
            buffer.get(b, off, count)
            return count
        }

        override fun available(): Int = buffer.remaining()
    }

    /** Reads the first [limit] bytes of [channel] with positional reads. zh-CN: 以定位读取读出 [channel] 的前 [limit] 字节. */
    private class ChannelInputStream(private val channel: FileChannel, private val limit: Long) : InputStream() {
        private var position = 0L

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) == 1) one[0].toInt() and 0xFF else -1
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val remaining = limit - position
            if (remaining <= 0) return -1
            val count = channel.read(ByteBuffer.wrap(b, off, minOf(len.toLong(), remaining).toInt()), position)
            if (count < 0) throw EOFException("the chunk file ends at $position of $limit bytes")
            position += count
            return count
        }
    }
}

/**
 * Cuts the rows of a write into chunks (docs/dev/plugin-xlsx-contract.md "Row Chunks"): a chunk closes at [maxRows] rows or
 * before the row that would take it past [maxBytes]; a single row above [maxBytes] travels alone, one whose chunk would pass
 * [hardLimit] fails with `LIMIT_EXCEEDED`. Rows are encoded lazily, one chunk ahead at most.
 * zh-CN: 把一次写入的行切成行块 (docs/dev/plugin-xlsx-contract.md "Row Chunks"): 行块在 [maxRows] 行处, 或在会使其超过 [maxBytes] 的那一行之前结束;
 * 单行超过 [maxBytes] 时单独成块, 其行块超过 [hardLimit] 时以 `LIMIT_EXCEEDED` 失败. 行按需编码, 最多超前一个行块.
 */
class RowChunker(
    private val rows: Iterator<Any?>,
    private val maxRows: Int = XlsxContract.ROW_CHUNK_ROWS,
    private val maxBytes: Int = XlsxContract.ROW_CHUNK_BYTES,
    private val hardLimit: Int = XlsxContract.MAX_CHUNK_BYTES,
) : Iterator<RowChunk> {

    private var nextRowIndex = 0
    private var pending: ByteArray? = null
    private var chunkIndex = 0

    override fun hasNext(): Boolean = pending != null || rows.hasNext()

    override fun next(): RowChunk {
        if (!hasNext()) throw NoSuchElementException()
        val firstRow = nextRowIndex - (if (pending != null) 1 else 0)
        val output = ByteArrayOutputStream()
        output.write('['.code)
        var count = 0
        var size = 2
        while (count < maxRows) {
            val row = pending ?: if (rows.hasNext()) encodeNext() else break
            pending = null
            if (count == 0) {
                if (row.size + 2 > hardLimit) {
                    throw XlsxErrorMapper.failure(
                        XlsxErrorCodes.LIMIT_EXCEEDED,
                        "rows[$firstRow] encodes to ${row.size} bytes, above the $hardLimit bytes ceiling of one chunk",
                    )
                }
            } else if (size + 1 + row.size > maxBytes) {
                pending = row
                break
            } else {
                output.write(','.code)
                size += 1
            }
            output.write(row)
            size += row.size
            count++
        }
        output.write(']'.code)
        return RowChunk(chunkIndex++, firstRow, count, output.toByteArray())
    }

    private fun encodeNext(): ByteArray = RowTransport.encodeRow(rows.next(), nextRowIndex++)

    companion object {
        /**
         * The rows of a script value: a Rhino array, a Java list or array; anything else refuses with `INVALID_ARGUMENT`.
         * zh-CN: 脚本值中的行: Rhino 数组, Java 列表或数组; 其他值以 `INVALID_ARGUMENT` 拒绝.
         */
        fun rowsOf(value: Any?): Iterator<Any?> = when (val rows = if (value is Wrapper) value.unwrap() else value) {
            is NativeArray -> object : Iterator<Any?> {
                private val length = rows.length
                private var index = 0L
                override fun hasNext() = index < length && index <= Int.MAX_VALUE
                override fun next(): Any? = rows.get((index++).toInt(), rows).takeUnless { it === Scriptable.NOT_FOUND }
            }
            is Iterable<*> -> rows.iterator()
            is Array<*> -> rows.iterator()
            else -> throw XlsxErrorMapper.failure(XlsxErrorCodes.INVALID_ARGUMENT, "rows must be an array of rows")
        }
    }
}
