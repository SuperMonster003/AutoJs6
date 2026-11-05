package org.autojs.autojs.core.console

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The file kept by [ConsoleEntryStore] (feedback-680 P4.4): limits, order across processes, clearing and damaged files.
 * A new store on the same directory stands for the next process.
 *
 * zh-CN: [ConsoleEntryStore] 保存的文件 (feedback-680 P4.4): 上限, 跨进程顺序, 清空与损坏的文件. 同一目录上的新存储代表下一个进程.
 */
class ConsoleEntryStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val stores = ArrayList<ConsoleEntryStore>()

    private val directory: File get() = File(folder.root, ConsoleEntryStore.DIRECTORY_NAME)

    private val file: File get() = File(directory, ConsoleEntryStore.FILE_NAME)

    @After
    fun tearDown() {
        stores.forEach { it.shutdown() }
    }

    private fun store(
        maxEntries: Int = ConsoleEntryStore.MAX_ENTRIES,
        maxBytes: Int = ConsoleEntryStore.MAX_BYTES,
        maxEntryChars: Int = ConsoleEntryStore.MAX_ENTRY_CHARS,
    ) = ConsoleEntryStore(directory, maxEntries, maxBytes, maxEntryChars, flushDelayMs = 10_000).also { stores.add(it) }

    private fun ConsoleEntryStore.restored(): List<ConsoleEntryStore.Record> {
        var records: List<ConsoleEntryStore.Record> = emptyList()
        restore { records = it }.get(5, TimeUnit.SECONDS)
        return records
    }

    private fun ConsoleEntryStore.texts() = restored().map { it.text }

    private fun ConsoleEntryStore.print(vararg texts: String) {
        texts.forEachIndexed { index, text -> append(3 + index % 4, 1_000L + index, text) }
        flushNow().get(5, TimeUnit.SECONDS)
    }

    @Test
    fun entriesComeBackInPrintOrderWithLevelAndTime() {
        store().apply { restored() }.print("a", "b", "c")
        val records = store().restored()
        assertEquals(listOf("a", "b", "c"), records.map { it.text })
        assertEquals(listOf(3, 4, 5), records.map { it.level })
        assertEquals(listOf(1_000L, 1_001L, 1_002L), records.map { it.timestamp })
    }

    @Test
    fun entriesOfSeveralProcessesFollowEachOther() {
        store().apply { restored() }.print("first 1", "first 2")
        store().apply { assertEquals(listOf("first 1", "first 2"), texts()) }.print("second 1")
        assertEquals(listOf("first 1", "first 2", "second 1"), store().texts())
    }

    @Test
    fun theNewestEntriesWithinTheCountLimitAreKept() {
        store(maxEntries = 5).apply { restored() }.print(*Array(8) { "entry $it" })
        assertEquals((3 until 8).map { "entry $it" }, store(maxEntries = 5).texts())
    }

    @Test
    fun theNewestEntriesWithinTheByteLimitAreKept() {
        // 13 header bytes and 10 text bytes per entry: 3 entries fit in 69 bytes, 4 do not.
        // zh-CN: 每条 13 字节头加 10 字节文本: 69 字节可容纳 3 条, 不足 4 条.
        val texts = Array(6) { "0123456-$it" }
        store(maxBytes = 69).apply { restored() }.print(*texts)
        assertEquals(texts.takeLast(3), store(maxBytes = 69).texts())
    }

    @Test
    fun theByteLimitCountsUtf8Bytes() {
        // "日志" is 6 UTF-8 bytes: 19 bytes per entry, so 2 entries fit in 40 bytes.
        // zh-CN: "日志" 为 6 个 UTF-8 字节: 每条 19 字节, 40 字节可容纳 2 条.
        store(maxBytes = 40).apply { restored() }.print("日志", "😀AB", "日志")
        assertEquals(listOf("😀AB", "日志"), store(maxBytes = 40).texts())
    }

    @Test
    fun longEntriesAreKeptCut() {
        store(maxEntryChars = 10).apply { restored() }.print("x".repeat(25), "short")
        assertEquals(listOf("x".repeat(10) + ConsoleEntryStore.TRUNCATED_MARK, "short"), store(maxEntryChars = 10).texts())
    }

    @Test
    fun theFileIsRewrittenBeforeItHoldsAQuarterMoreThanTheLimit() {
        val store = store(maxEntries = 4).apply { restored() }
        repeat(20) { store.print("entry $it") }
        // Header 5 bytes, each entry 13 + 7 (or 8) bytes: at most 5 entries are in the file at any time.
        // zh-CN: 文件头 5 字节, 每条 13 + 7 (或 8) 字节: 文件中任何时候最多 5 条.
        assertTrue(file.length() <= 5 + 5 * 21)
        assertEquals((16 until 20).map { "entry $it" }, store(maxEntries = 4).texts())
    }

    @Test
    fun clearingRemovesTheFileAndTheQueuedEntries() {
        val store = store().apply { restored() }
        store.print("before")
        store.append(3, 0, "queued")
        store.clear().get(5, TimeUnit.SECONDS)
        assertFalse(file.exists())
        store.flushNow().get(5, TimeUnit.SECONDS)
        assertFalse(file.exists())
        store.print("after")
        assertEquals(listOf("after"), store().texts())
    }

    @Test
    fun clearingBeforeTheRestoreLeavesNothingToRestore() {
        store().apply { restored() }.print("old")
        val store = store()
        store.clear()
        assertEquals(emptyList<String>(), store.texts())
        assertFalse(file.exists())
    }

    @Test
    fun aPartialRecordAtTheEndIsDroppedAndTheFileRepaired() {
        store().apply { restored() }.print("one", "two")
        val complete = file.length()
        // A record header that promises 100 bytes, cut short (the process was killed while writing).
        // zh-CN: 声明 100 字节但被截断的记录头 (写入时进程被杀).
        file.appendBytes(byteArrayOf(3, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 100, 65, 66))
        val store = store()
        assertEquals(listOf("one", "two"), store.texts())
        assertEquals(complete, file.length())
        store.print("three")
        assertEquals(listOf("one", "two", "three"), store().texts())
    }

    @Test
    fun anUnknownFileIsIgnoredAndRemoved() {
        directory.mkdirs()
        file.writeBytes("not a console file".toByteArray())
        assertEquals(emptyList<String>(), store().texts())
        assertFalse(file.exists())
    }

    @Test
    fun aFileRemovedByTheSystemIsWrittenAgain() {
        val store = store().apply { restored() }
        store.print("one")
        assertTrue(file.delete())
        store.print("two")
        // The kept entries are written again with the new one. zh-CN: 保留的条目与新条目一起重新写入.
        assertEquals(listOf("one", "two"), store().texts())
    }

    @Test
    fun entriesThatTheLimitsDropAnywayAreNotQueued() {
        val store = store(maxEntries = 3).apply { restored() }
        repeat(1_000) { store.append(3, it.toLong(), "entry $it") }
        store.flushNow().get(5, TimeUnit.SECONDS)
        assertEquals((997 until 1_000).map { "entry $it" }, store(maxEntries = 3).texts())
    }

}
