package org.autojs.autojs.runtime.api.xlsx

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.RowChunker
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.engine.RuntimeXlsxBridge
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * The row state of a `Writer` (3-Tally Sheet roadmap Q93 (a)): a failed flush keeps only the chunks not sent, the row count
 * never counts a row twice, and a closed writer refuses every later row at once.
 * zh-CN: `Writer` 的行状态 (3-Tally Sheet 路线图 Q93 (a)): flush 失败只保留未发送的行块, 行数从不重复计入, 关闭后的写入器立即拒绝之后的行.
 */
class XlsxWriterRowsTest {

    /** Chunks of two rows, so that five rows make three chunks. zh-CN: 每块两行, 五行成三块. */
    private fun rowsOfTwo() = XlsxWriterRows { RowChunker(it.iterator(), maxRows = 2).asSequence().toList() }

    private fun row(n: Int) = listOf("r$n", n.toDouble())

    private fun codeOf(block: () -> Unit): String {
        try {
            block()
        } catch (e: XlsxPluginException) {
            return e.error.code
        }
        fail("expected an XlsxPluginException")
        throw AssertionError()
    }

    @Test
    fun aFailedFlushPutsBackOnlyTheChunksNotSent() = runBlocking {
        val rows = rowsOfTwo()
        (1..5).forEach { rows.add(row(it)) }
        val accepted = ArrayList<Int>()
        try {
            rows.flush { chunk ->
                if (chunk.index == 1) throw IOException("binder failed on the second chunk")
                accepted += chunk.rowCount
            }
            fail("the flush should fail")
        } catch (expected: IOException) {
        }
        assertEquals(listOf(2), accepted)
        assertEquals(5, rows.rowCount)

        val retried = ArrayList<RowChunk>()
        rows.flush { retried += it }
        assertEquals(listOf(2, 1), retried.map { it.rowCount })
        assertEquals(5, rows.rowCount)

        val again = ArrayList<RowChunk>()
        rows.flush { again += it }
        assertTrue(again.isEmpty())
        assertEquals(5, rows.rowCount)
    }

    @Test
    fun aFlushFailingAtTheFirstChunkKeepsEveryRow() = runBlocking {
        val rows = rowsOfTwo()
        (1..3).forEach { rows.add(row(it)) }
        try {
            rows.flush { throw IOException("binder failed") }
            fail("the flush should fail")
        } catch (expected: IOException) {
        }
        assertEquals(3, rows.rowCount)
        val retried = ArrayList<Int>()
        rows.flush { retried += it.rowCount }
        assertEquals(listOf(2, 1), retried)
        assertEquals(3, rows.rowCount)
    }

    @Test
    fun directChunksCountOnlyWhatWasSent() = runBlocking {
        val rows = rowsOfTwo()
        val chunks = RowChunker((1..4).map { row(it) }.iterator(), maxRows = 2).asSequence().toList()
        try {
            rows.send(chunks) { if (it.index == 1) throw IOException("binder failed") }
            fail("the send should fail")
        } catch (expected: IOException) {
        }
        assertEquals(2, rows.rowCount)
    }

    /**
     * A plugin failure at the second chunk tells the rows of the first (roadmap Q100 (a), D205), which the Node.js / Bun
     * bridge passes as `acceptedRows`.
     * zh-CN: 第二块的插件失败带回第一块的行数 (路线图 Q100 (a), D205), Node.js / Bun 桥接以 `acceptedRows` 传出.
     */
    @Test
    fun aPluginFailureAtTheSecondChunkTellsTheRowsOfTheFirst() = runBlocking {
        val rows = rowsOfTwo()
        val chunks = RowChunker((1..5).map { row(it) }.iterator(), maxRows = 2).asSequence().toList()
        val failure = XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "the plugin failed on the second chunk")
        try {
            rows.send(chunks) { if (it.index == 1) throw failure }
            fail("the send should fail")
        } catch (e: XlsxRowsFailure) {
            assertEquals(2, e.acceptedRows)
            assertEquals(failure.error, e.error)
            assertTrue(e.cause === failure)
            assertEquals(XlsxErrorCodes.IO_ERROR, RuntimeXlsxBridge.rejection(e)["code"])
            assertEquals(2, RuntimeXlsxBridge.rejection(e)["acceptedRows"])
        }
        assertEquals(2, rows.rowCount)

        // A failure before any row of the call left counts none; other failures have no count.
        // zh-CN: 本次调用的行一行未发出时计为 0; 其他失败没有计数.
        try {
            rows.send(chunks) { throw failure }
            fail("the send should fail")
        } catch (e: XlsxRowsFailure) {
            assertEquals(0, e.acceptedRows)
            assertEquals(0, RuntimeXlsxBridge.rejection(e)["acceptedRows"])
        }
        assertEquals(2, rows.rowCount)
        assertFalse(RuntimeXlsxBridge.rejection(failure).containsKey("acceptedRows"))
        assertEquals(setOf("code", "message"), RuntimeXlsxBridge.rejection(IllegalStateException("x")).keys)
    }

    @Test
    fun addReportsAFullChunk() {
        val rows = XlsxWriterRows()
        repeat(XlsxContract.ROW_CHUNK_ROWS - 1) { assertFalse(rows.add(row(it))) }
        assertTrue(rows.add(row(XlsxContract.ROW_CHUNK_ROWS)))
        assertEquals(XlsxContract.ROW_CHUNK_ROWS, rows.rowCount)
    }

    @Test
    fun aClosedWriterRefusesLaterCallsAndKeepsItsCount() = runBlocking {
        val rows = rowsOfTwo()
        (1..3).forEach { rows.add(row(it)) }
        rows.flush { }
        assertFalse(rows.isClosed)
        rows.checkOpen("addRow")

        rows.markClosed()
        assertTrue(rows.isClosed)
        assertEquals(XlsxErrorCodes.SESSION_CLOSED, codeOf { rows.checkOpen("addRow") })
        assertEquals(XlsxErrorCodes.SESSION_CLOSED, codeOf { rows.checkOpen("close") })
        assertEquals(3, rows.rowCount)
        rows.markClosed()
        assertEquals(XlsxErrorCodes.SESSION_CLOSED, codeOf { rows.checkOpen("addSheet") })
    }
}
