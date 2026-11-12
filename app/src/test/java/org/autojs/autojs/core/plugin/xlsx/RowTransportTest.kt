package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.StandardOpenOption
import java.util.Date

/**
 * The row chunk codec of the XLSX host (3-Tally Sheet roadmap P1.2, D31): decoding with the `$d` date rule, encoding with the
 * `JSON.stringify` rules and refusal paths, both carriers (the mapped shared memory [ByteBuffer] and the fallback [FileChannel])
 * with a chunk above 1 MB, and the cuts of [RowChunker].
 * zh-CN: XLSX 宿主的行块编解码 (3-Tally Sheet 路线图 P1.2, D31): 按 `$d` 日期规则解码, 按 `JSON.stringify` 规则编码及其拒绝路径, 两种载体 (映射后的共享内存
 * [ByteBuffer] 与回退的 [FileChannel]) 均含 1 MB 以上的行块, 以及 [RowChunker] 的切分.
 */
class RowTransportTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val d = XlsxContract.FIELD_DATE

    /** About 1.8 MB of UTF-8 in one cell. zh-CN: 单个单元格约 1.8 MB 的 UTF-8. */
    private val bigText = "表格".repeat(300_000) + "end"
    private val bigRow = listOf(1, bigText, Date(1_700_000_000_000L), null, true)

    private fun bytes(json: String) = json.toByteArray(StandardCharsets.UTF_8)

    private fun decode(json: String): DecodedRows = RowTransport.decode(ByteArrayInputStream(bytes(json)), PlainRowValues)

    @Suppress("UNCHECKED_CAST")
    private fun DecodedRows.list(): List<Any?> = rows as List<Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asList(): List<Any?> = this as List<Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asMap(): Map<String, Any?> = this as Map<String, Any?>

    private fun json(row: Any?, index: Int = 0) = String(RowTransport.encodeRow(row, index), StandardCharsets.UTF_8)

    private inline fun expectError(code: String, block: () -> Unit): XlsxPluginException {
        try {
            block()
        } catch (e: XlsxPluginException) {
            assertEquals(e.error.message, code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    private fun assertBigRow(row: Any?) {
        val cells = row.asList()
        assertEquals(5, cells.size)
        assertEquals(1.0, cells[0])
        assertEquals(bigText, cells[1])
        assertEquals(Date(1_700_000_000_000L), cells[2])
        assertNull(cells[3])
        assertEquals(true, cells[4])
    }

    private fun nestedList(levels: Int): Any? {
        var value: Any? = "leaf"
        repeat(levels) { value = listOf(value) }
        return value
    }

    // Decoding.

    @Test
    fun valuesDecodeWithTheDateRule() {
        val decoded = decode(
            """[[1,"a",true,null,{"$d":1700000000000},{"$d":5,"x":1},{"x":1,"$d":5},{"$d":"5"},[{"$d":0}]],{"$d":5},{"b":1,"a":{"$d":86400000}}]""",
        )
        assertEquals(3, decoded.rowCount)
        val rows = decoded.list()
        val first = rows[0].asList()
        assertEquals(listOf(1.0, "a", true, null, Date(1_700_000_000_000L)), first.subList(0, 5))
        assertEquals(mapOf(d to 5.0, "x" to 1.0), first[5])
        assertEquals(listOf("x", d), first[6].asMap().keys.toList())
        assertEquals(mapOf(d to "5"), first[7])
        assertEquals(listOf(Date(0L)), first[8])
        assertEquals("an object row is never a date", mapOf(d to 5.0), rows[1])
        val keyed = rows[2].asMap()
        assertEquals(listOf("b", "a"), keyed.keys.toList())
        assertEquals(Date(86_400_000L), keyed["a"])
    }

    @Test
    fun cellDetailsKeepTheirDateValues() {
        val rows = decode("""[[{"v":{"$d":86400000},"t":"date","f":null},{"v":"=A1","error":"#REF!"}]]""").list()
        val detail = rows[0].asList()[0].asMap()
        assertEquals(Date(86_400_000L), detail["v"])
        assertEquals("date", detail["t"])
        assertTrue(detail.containsKey("f"))
        assertEquals("#REF!", rows[0].asList()[1].asMap()["error"])
        assertEquals(0, decode("[]").rowCount)
        assertEquals(1, decode(" [ [ ] ] ").rowCount)
    }

    @Test
    fun malformedChunksAreInternalErrors() {
        mapOf(
            "[1]" to "malformed row chunk: row 0 of the chunk is neither an array nor an object",
            "{}" to "malformed row chunk: a row chunk must be a JSON array",
        ).forEach { (chunk, message) ->
            assertEquals(message, expectError(XlsxErrorCodes.INTERNAL) { decode(chunk) }.error.message)
        }
        listOf("", "[[1]", "[[1]] x", "[[1,]]", "[{1:2}]", "[[\"a]]").forEach { chunk ->
            val error = expectError(XlsxErrorCodes.INTERNAL) { decode(chunk) }
            assertTrue(chunk, error.error.message.startsWith("malformed row chunk"))
        }
    }

    @Test
    fun valuesNestDeeperThanTheLimitAreRefused() {
        val depth = RowTransport.MAX_VALUE_DEPTH
        fun chunk(levels: Int) = "[" + "[".repeat(levels) + "\"x\"" + "]".repeat(levels) + "]"
        assertEquals(1, decode(chunk(depth)).rowCount)
        val error = expectError(XlsxErrorCodes.INTERNAL) { decode(chunk(depth + 1)) }
        assertEquals("malformed row chunk: values are nested deeper than $depth levels", error.error.message)
    }

    @Test
    fun decodingClosesTheStreamAndMapsReadFailures() {
        var closes = 0
        val good = object : ByteArrayInputStream(bytes("[[1]]")) {
            override fun close() {
                closes++
                super.close()
            }
        }
        RowTransport.decode(good, PlainRowValues)
        assertEquals(1, closes)
        val bad = object : ByteArrayInputStream(bytes("[1]")) {
            override fun close() {
                closes++
                super.close()
            }
        }
        expectError(XlsxErrorCodes.INTERNAL) { RowTransport.decode(bad, PlainRowValues) }
        assertEquals(2, closes)
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("disk gone")
            override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("disk gone")
        }
        val error = expectError(XlsxErrorCodes.IO_ERROR) { RowTransport.decode(failing, PlainRowValues) }
        assertEquals("cannot read the row chunk: disk gone", error.error.message)
    }

    @Test
    fun chunkSizesAreChecked() {
        RowTransport.requireChunkBytes(2)
        RowTransport.requireChunkBytes(XlsxContract.MAX_CHUNK_BYTES)
        expectError(XlsxErrorCodes.LIMIT_EXCEEDED) { RowTransport.requireChunkBytes(XlsxContract.MAX_CHUNK_BYTES + 1) }
        assertEquals("malformed row chunk: chunkBytes is 1", expectError(XlsxErrorCodes.INTERNAL) { RowTransport.requireChunkBytes(1) }.error.message)
        expectError(XlsxErrorCodes.INTERNAL) { RowTransport.decode(ByteBuffer.wrap(bytes("[[1]]")), 0, PlainRowValues) }
        val short = expectError(XlsxErrorCodes.IO_ERROR) { RowTransport.decode(ByteBuffer.wrap(bytes("[[1]]")), 10, PlainRowValues) }
        assertEquals("the shared memory holds 5 bytes, fewer than the 10 of the chunk", short.error.message)
        expectError(XlsxErrorCodes.INTERNAL) { RowTransport.write(ByteBuffer.allocate(3), bytes("[[1]]")) }
    }

    @Test
    fun arrayIndexKeysAreRecognisedInTheirCanonicalFormOnly() {
        assertEquals(0, RowTransport.arrayIndexOf("0"))
        assertEquals(2024, RowTransport.arrayIndexOf("2024"))
        assertEquals(Int.MAX_VALUE, RowTransport.arrayIndexOf("2147483647"))
        listOf("", "01", "-1", "+1", "1e3", "1.0", " 1", "2147483648", "12345678901", "a").forEach { key ->
            assertEquals(key, -1, RowTransport.arrayIndexOf(key))
        }
    }

    // Carriers.

    @Test
    fun theSharedMemoryPathCarriesAChunkAboveOneMegabyte() {
        val chunks = RowChunker(listOf(listOf("head"), bigRow, listOf("tail")).iterator()).asSequence().toList()
        assertEquals(listOf(1, 1, 1), chunks.map { it.rowCount })
        assertEquals(listOf(0, 1, 2), chunks.map { it.firstRow })
        val big = chunks[1].bytes
        assertTrue("${big.size} bytes", big.size > 1024 * 1024)
        listOf(ByteBuffer.allocateDirect(big.size + 64), ByteBuffer.allocate(big.size + 64)).forEach { buffer ->
            buffer.position(32)
            RowTransport.write(buffer, big)
            assertEquals(32 + big.size, buffer.position())
            buffer.position(32)
            val decoded = RowTransport.decode(buffer, big.size, PlainRowValues)
            assertEquals("decoding does not move the mapping", 32, buffer.position())
            assertEquals(1, decoded.rowCount)
            assertBigRow(decoded.list()[0])
        }
    }

    @Test
    fun theDescriptorPathCarriesAChunkAboveOneMegabyte() {
        val big = RowChunker(listOf(bigRow).iterator()).next().bytes
        assertTrue("${big.size} bytes", big.size > 1024 * 1024)
        val file = folder.newFile("chunk.json").toPath()
        FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE).use { channel ->
            channel.write(ByteBuffer.wrap(ByteArray(big.size + 4096) { 'x'.code.toByte() }))
            RowTransport.write(channel, big)
            assertEquals("a reused chunk file is truncated first", big.size.toLong(), channel.size())
            val decoded = RowTransport.decode(channel, big.size, PlainRowValues)
            assertTrue("the channel stays open", channel.isOpen)
            assertEquals(1, decoded.rowCount)
            assertBigRow(decoded.list()[0])
        }
    }

    @Test
    fun theDescriptorPathReadsTheDeclaredBytesOnly() {
        val chunk = bytes("""[[1,{"$d":2}]]""")
        val file = folder.newFile("prefix.json").toPath()
        FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE).use { channel ->
            RowTransport.write(channel, chunk)
            channel.write(ByteBuffer.wrap(bytes(" trailing garbage")), chunk.size.toLong())
            val rows = RowTransport.decode(channel, chunk.size, PlainRowValues).list()
            assertEquals(listOf(1.0, Date(2L)), rows[0])
            val error = expectError(XlsxErrorCodes.IO_ERROR) { RowTransport.decode(channel, chunk.size + 100, PlainRowValues) }
            assertEquals("the chunk file holds ${chunk.size + 17} bytes, fewer than the ${chunk.size + 100} of the chunk", error.error.message)
        }
    }

    @Test
    fun aLongWriteRoundTripsThroughEitherCarrier() {
        val source = (0 until 2500).map { i -> listOf(i, "row $i", Date(i * 1000L), if (i % 7 == 0) null else i % 2 == 0) }
        val chunks = RowChunker(source.iterator()).asSequence().toList()
        val file = folder.newFile("rows.json").toPath()
        val viaBuffer = ArrayList<Any?>()
        val viaChannel = ArrayList<Any?>()
        FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE).use { channel ->
            chunks.forEach { chunk ->
                val buffer = ByteBuffer.allocateDirect(chunk.bytes.size)
                RowTransport.write(buffer, chunk.bytes)
                buffer.flip()
                viaBuffer.addAll(RowTransport.decode(buffer, chunk.bytes.size, PlainRowValues).list())
                RowTransport.write(channel, chunk.bytes)
                viaChannel.addAll(RowTransport.decode(channel, chunk.bytes.size, PlainRowValues).list())
            }
        }
        val expected = source.map { row -> listOf((row[0] as Int).toDouble(), row[1], row[2], row[3]) }
        assertEquals(expected, viaBuffer)
        assertEquals(expected, viaChannel)
    }

    // Encoding.

    @Test
    fun rowsEncodeWithTheJsonRules() {
        assertEquals("""[1,2.5,"a",true,null,{"$d":1700000000000},"c",-3]""", json(listOf(1, 2.5, "a", true, null, Date(1_700_000_000_000L), 'c', -3.0)))
        assertEquals("""{"name":"x","n":3,"skip":null}""", json(linkedMapOf("name" to StringBuilder("x"), "n" to 3.0, "skip" to null)))
        assertEquals("""{"a":2}""", json(linkedMapOf(null to 1, "a" to 2)))
        assertEquals("""[1,"b",[]]""", json(arrayOf<Any?>(1, "b", emptyList<Any?>())))
        assertEquals("[]", json(emptyList<Any?>()))
        assertEquals("""["表格"]""", json(listOf("表格")))
    }

    @Test
    fun encodedRowsDecodeToTheSameValues() {
        val chunk = RowChunker(listOf(listOf(1, "a", Date(5L)), linkedMapOf("k" to listOf(true, Date(6L)))).iterator()).next()
        val rows = RowTransport.decode(ByteArrayInputStream(chunk.bytes), PlainRowValues).list()
        assertEquals(listOf(1.0, "a", Date(5L)), rows[0])
        assertEquals(mapOf("k" to listOf(true, Date(6L))), rows[1])
    }

    @Test
    fun invalidValuesAreRefusedWithTheirPath() {
        mapOf(
            "rows[3][1] is NaN; NaN and infinite numbers cannot be written" to { json(listOf(1, Double.NaN), 3) },
            "rows[2][\"a b\"][0].x is Infinity; NaN and infinite numbers cannot be written" to
                { json(linkedMapOf("a b" to listOf(mapOf("x" to Double.POSITIVE_INFINITY))), 2) },
            "rows[0][0] is a BigInt or BigDecimal; convert it to a Number or a String" to { json(listOf(BigInteger.TEN)) },
            "rows[4] is null, not an array or an object" to { json(null, 4) },
            "rows[0] is a string, not an array or an object" to { json("abc") },
            "rows[0] is a Date, not an array or an object" to { json(Date()) },
            "rows[0] is a number, not an array or an object" to { json(7) },
            "rows[0][0] is a value of type Object, which cannot be written to a cell" to { json(listOf(Any())) },
            "rows[0].\$id[1] is -Infinity; NaN and infinite numbers cannot be written" to
                { json(mapOf("\$id" to listOf(0, Double.NEGATIVE_INFINITY))) },
        ).forEach { (message, block) ->
            assertEquals(message, expectError(XlsxErrorCodes.INVALID_ARGUMENT) { block() }.error.message)
        }
    }

    @Test
    fun selfContainingAndTooDeepValuesAreRefused() {
        val depth = RowTransport.MAX_VALUE_DEPTH
        assertTrue(json(nestedList(depth)).startsWith("[".repeat(depth) + "\"leaf\""))
        val deep = expectError(XlsxErrorCodes.INVALID_ARGUMENT) { json(nestedList(depth + 1)) }
        assertTrue(deep.error.message.endsWith("is nested deeper than $depth levels (a value that contains itself?)"))
        val loop = ArrayList<Any?>()
        loop.add(loop)
        val error = expectError(XlsxErrorCodes.INVALID_ARGUMENT) { json(loop, 9) }
        assertTrue(error.error.message.startsWith("rows[9][0][0]"))
    }

    // Chunking.

    @Test
    fun chunksCloseAtTheRowLimit() {
        val chunks = RowChunker((0 until 2500).map { listOf(it) }.iterator()).asSequence().toList()
        assertEquals(1000, XlsxContract.ROW_CHUNK_ROWS)
        assertEquals(listOf(1000, 1000, 500), chunks.map { it.rowCount })
        assertEquals(listOf(0, 1000, 2000), chunks.map { it.firstRow })
        assertEquals(listOf(0, 1, 2), chunks.map { it.index })
        val ids = chunks.flatMap { chunk ->
            RowTransport.decode(ByteArrayInputStream(chunk.bytes), PlainRowValues).list().map { (it.asList()[0] as Double).toInt() }
        }
        assertEquals((0 until 2500).toList(), ids)
    }

    @Test
    fun chunksCloseBeforeTheByteLimit() {
        val small = RowChunker((0 until 10).map { listOf("x".repeat(10)) }.iterator(), maxBytes = 50).asSequence().toList()
        assertEquals(listOf(3, 3, 3, 1), small.map { it.rowCount })
        assertEquals(listOf(0, 3, 6, 9), small.map { it.firstRow })
        assertTrue(small.all { it.bytes.size <= 50 })
        val wide = RowChunker((0 until 12).map { listOf("w".repeat(100_000)) }.iterator()).asSequence().toList()
        assertEquals(512 * 1024, XlsxContract.ROW_CHUNK_BYTES)
        assertEquals(listOf(5, 5, 2), wide.map { it.rowCount })
        assertTrue(wide.all { it.bytes.size <= XlsxContract.ROW_CHUNK_BYTES })
    }

    @Test
    fun aRowAboveTheHardLimitIsLimitExceeded() {
        val atLimit = RowChunker(listOf(listOf("z".repeat(94))).iterator(), maxBytes = 50, hardLimit = 100).next()
        assertEquals(100, atLimit.bytes.size)
        val chunker = RowChunker(listOf(listOf(1), listOf("y".repeat(200))).iterator(), maxBytes = 50, hardLimit = 100)
        assertEquals(1, chunker.next().rowCount)
        val error = expectError(XlsxErrorCodes.LIMIT_EXCEEDED) { chunker.next() }
        assertEquals("rows[1] encodes to 204 bytes, above the 100 bytes ceiling of one chunk", error.error.message)
        assertEquals(32 * 1024 * 1024, XlsxContract.MAX_CHUNK_BYTES)
    }

    @Test
    fun rowsAreEncodedLazily() {
        var consumed = 0
        val source = object : Iterator<Any?> {
            override fun hasNext() = consumed < 100
            override fun next(): Any? = listOf(consumed++)
        }
        val chunker = RowChunker(source, maxRows = 10)
        assertEquals(10, chunker.next().rowCount)
        assertTrue("$consumed rows read for the first chunk", consumed <= 11)
        val bytesBound = RowChunker((0 until 100).map { listOf(it) }.iterator(), maxBytes = 20)
        assertTrue(bytesBound.next().bytes.size <= 20)
    }

    @Test
    fun anInvalidRowNamesItsIndexInTheWrite() {
        val chunker = RowChunker(listOf(listOf(1), listOf(2), listOf(Double.NaN)).iterator(), maxRows = 2)
        assertEquals(2, chunker.next().rowCount)
        val error = expectError(XlsxErrorCodes.INVALID_ARGUMENT) { chunker.next() }
        assertEquals("rows[2][0] is NaN; NaN and infinite numbers cannot be written", error.error.message)
    }

    @Test
    fun anEmptyWriteHasNoChunksAndRowsMustBeAnArray() {
        val empty = RowChunker(emptyList<Any?>().iterator())
        assertFalse(empty.hasNext())
        try {
            empty.next()
            fail("no chunk to take")
        } catch (expected: NoSuchElementException) {
            assertFalse(empty.hasNext())
        }
        assertEquals(listOf(1, 2), RowChunker.rowsOf(listOf(1, 2)).asSequence().toList())
        assertEquals(listOf(3), RowChunker.rowsOf(arrayOf(3)).asSequence().toList())
        listOf("rows", null, 5, mapOf("a" to 1)).forEach { value ->
            val error = expectError(XlsxErrorCodes.INVALID_ARGUMENT) { RowChunker.rowsOf(value) }
            assertEquals("rows must be an array of rows", error.error.message)
        }
    }
}
