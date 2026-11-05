package org.autojs.autojs.core.console

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * The entries of the global console kept in a file of the app's private cache (feedback-680 P4.4), so that the log page
 * still shows them after the system ended the process in the background. Only the newest [maxEntries] entries within
 * [maxBytes] bytes (UTF-8 text and a 13-byte header each) are kept; each entry is kept to [maxEntryChars] characters.
 *
 * Printing never waits for the disk: [append] queues the entry and one background thread writes the queue in batches
 * at most every [flushDelayMs] milliseconds (entries printed within that time before the process is killed are
 * missing). The file only grows by appends; when it holds a quarter more than the limits it is rewritten with the kept
 * entries. [restore] reads the file on that thread before any write of this process.
 *
 * zh-CN: 全局控制台的条目, 保存在应用私有缓存目录的文件中 (feedback-680 P4.4), 使进程在后台被系统结束后日志页仍能显示它们. 只保留最新的 [maxEntries]
 * 条且总计不超过 [maxBytes] 字节 (UTF-8 文本加每条 13 字节头); 单条最多保留 [maxEntryChars] 个字符. 打印从不等待磁盘: [append] 只把条目放进队列,
 * 由一个后台线程最多每 [flushDelayMs] 毫秒批量写入一次 (进程被杀前这段时间内打印的条目会缺失). 文件只做追加; 超出上限四分之一时按保留的条目重写.
 * [restore] 在该线程上读取文件, 先于本进程的任何写入.
 */
class ConsoleEntryStore @JvmOverloads constructor(
    private val directory: File,
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxBytes: Int = MAX_BYTES,
    private val maxEntryChars: Int = MAX_ENTRY_CHARS,
    private val flushDelayMs: Long = FLUSH_DELAY_MS,
    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, THREAD_NAME).apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    },
) {

    /** One kept entry. zh-CN: 一条保存的条目. */
    data class Record(val level: Int, val timestamp: Long, val text: String)

    /** A kept entry as written to the file. zh-CN: 按文件格式保存的条目. */
    private class Encoded(val level: Int, val timestamp: Long, val bytes: ByteArray) {
        val size: Int get() = RECORD_HEADER_BYTES + bytes.size
    }

    private val flushTask = Runnable { flush() }

    private val file = File(directory, FILE_NAME)
    private val temp = File(directory, "$FILE_NAME.tmp")

    /** Entries printed and not written yet; guarded by itself. zh-CN: 已打印但尚未写入的条目, 以自身为锁. */
    private val pending = ArrayDeque<Record>()
    private var pendingWeight = 0L
    private var flushScheduled = false

    // The state below is only touched on the store's thread. zh-CN: 以下状态只在存储线程上访问.
    private val kept = ArrayDeque<Encoded>()
    private var keptBytes = 0L
    private var fileBytes = 0L
    private var fileRecords = 0
    private var failureLogged = false

    /**
     * Queues an entry to be written. zh-CN: 把一条条目放入待写队列.
     */
    fun append(level: Int, timestamp: Long, content: CharSequence) {
        val text = content.toString().let { if (it.length > maxEntryChars) it.substring(0, maxEntryChars) + TRUNCATED_MARK else it }
        val record = Record(level, timestamp, text)
        val schedule = synchronized(pending) {
            pending.addLast(record)
            pendingWeight += weightOf(record)
            // Entries that the limits drop anyway are not queued (a UTF-8 byte per character at least).
            // zh-CN: 必然被上限挤出的条目不再排队 (每个字符至少一个 UTF-8 字节).
            while (pending.size > maxEntries || pendingWeight - weightOf(pending.first()) > maxBytes) {
                pendingWeight -= weightOf(pending.removeFirst())
            }
            !flushScheduled.also { flushScheduled = true }
        }
        if (schedule) executor.schedule(flushTask, flushDelayMs, TimeUnit.MILLISECONDS)
    }

    /**
     * Reads the entries kept by earlier processes (oldest first) and gives them to [consumer] on the store's thread, an
     * empty list when there are none. They stay in the file until newer entries push them out or [clear] is called.
     * zh-CN: 读取先前进程保存的条目 (从旧到新), 在存储线程上交给 [consumer], 没有时为空列表. 这些条目留在文件中, 直到被新条目挤出或调用 [clear].
     */
    fun restore(consumer: (List<Record>) -> Unit): Future<*> = executor.submit(Runnable {
        val records = read()
        kept.clear()
        keptBytes = 0
        records.forEach(::keep)
        // A partial record at the end (the process was killed while writing), an unknown file or entries over the limits.
        // zh-CN: 末尾有不完整记录 (写入时进程被杀), 文件无法识别或条目超出上限.
        if (fileBytes != expectedFileBytes() || fileRecords != kept.size) rewrite()
        consumer(kept.map { Record(it.level, it.timestamp, String(it.bytes, Charsets.UTF_8)) })
    })

    /**
     * Drops the queued entries and removes the file (after the write in progress, if any).
     * zh-CN: 丢弃待写的条目并删除文件 (在进行中的写入之后).
     */
    fun clear(): Future<*> {
        synchronized(pending) {
            pending.clear()
            pendingWeight = 0
        }
        return executor.submit(Runnable {
            kept.clear()
            keptBytes = 0
            delete()
        })
    }

    /** Writes the queued entries now (for tests). zh-CN: 立即写入待写条目 (供测试使用). */
    fun flushNow(): Future<*> = executor.submit(flushTask)

    /** Stops the store's thread after the queued work. zh-CN: 完成已排队的工作后停止存储线程. */
    fun shutdown() {
        executor.submit(flushTask)
        executor.shutdown()
    }

    private fun flush() {
        val batch = synchronized(pending) {
            flushScheduled = false
            if (pending.isEmpty()) return
            pending.map { Encoded(it.level, it.timestamp, it.text.toByteArray(Charsets.UTF_8)) }.also {
                pending.clear()
                pendingWeight = 0
            }
        }
        batch.forEach(::keep)
        val batchBytes = batch.sumOf { it.size.toLong() }
        val overLimits = fileBytes + batchBytes > maxBytes + maxBytes / 4 + HEADER_BYTES || fileRecords + batch.size > maxEntries + maxEntries / 4
        if (fileBytes == 0L || overLimits || !file.isFile) {
            // No file yet (or the system cleared the cache), or it would hold too much: write the kept entries.
            // zh-CN: 尚无文件 (或系统清理了缓存), 或文件将超出上限: 写入保留的条目.
            rewrite()
            return
        }
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(file, true))).use { out ->
                batch.forEach { writeRecord(out, it) }
            }
            fileBytes += batchBytes
            fileRecords += batch.size
        } catch (e: IOException) {
            logFailure(e)
            // The file content is unknown now: write the kept entries next time. zh-CN: 文件内容已不确定: 下次写入保留的条目.
            fileBytes = Long.MAX_VALUE / 2
        }
    }

    private fun keep(entry: Encoded) {
        kept.addLast(entry)
        keptBytes += entry.size
        while (kept.isNotEmpty() && (kept.size > maxEntries || keptBytes > maxBytes)) {
            keptBytes -= kept.removeFirst().size
        }
    }

    private fun expectedFileBytes() = if (kept.isEmpty()) 0L else HEADER_BYTES + keptBytes

    /** Writes the kept entries to a new file that replaces the old one. zh-CN: 把保留的条目写入新文件并替换旧文件. */
    private fun rewrite() {
        if (kept.isEmpty()) {
            delete()
            return
        }
        try {
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw IOException("Cannot create the directory")
            }
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.write(MAGIC)
                out.writeByte(VERSION)
                kept.forEach { writeRecord(out, it) }
            }
            if (!temp.renameTo(file)) {
                file.delete()
                if (!temp.renameTo(file)) throw IOException("Cannot replace the file")
            }
            fileBytes = HEADER_BYTES + keptBytes
            fileRecords = kept.size
        } catch (e: IOException) {
            logFailure(e)
            temp.delete()
            fileBytes = Long.MAX_VALUE / 2
        }
    }

    private fun delete() {
        file.delete()
        temp.delete()
        fileBytes = 0
        fileRecords = 0
    }

    /** The complete records of the file; a damaged file gives the records before the damage. */
    private fun read(): List<Encoded> {
        fileBytes = 0
        fileRecords = 0
        if (!file.isFile) return emptyList()
        fileBytes = file.length()
        val records = ArrayList<Encoded>()
        try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val magic = ByteArray(MAGIC.size)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC) || input.readUnsignedByte() != VERSION) return emptyList()
                while (true) {
                    val level = input.read().takeIf { it >= 0 } ?: break
                    val timestamp = input.readLong()
                    val length = input.readInt()
                    if (length < 0 || length > MAX_RECORD_BYTES) break
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    records.add(Encoded(level, timestamp, bytes))
                }
            }
        } catch (_: EOFException) {
            /* A partial record at the end: keep the complete ones. zh-CN: 末尾为不完整记录: 保留完整的部分. */
        } catch (e: IOException) {
            logFailure(e)
        }
        fileRecords = records.size
        return records
    }

    private fun writeRecord(out: DataOutputStream, entry: Encoded) {
        out.writeByte(entry.level)
        out.writeLong(entry.timestamp)
        out.writeInt(entry.bytes.size)
        out.write(entry.bytes)
    }

    private fun logFailure(e: Exception) {
        if (failureLogged) return
        failureLogged = true
        runCatching { Log.w(TAG, "Console entries cannot be kept: ${e.message}") }
    }

    companion object {

        /** At most this many entries are kept. zh-CN: 最多保留的条目数. */
        const val MAX_ENTRIES = 2000

        /** At most this many bytes of entries are kept. zh-CN: 最多保留的条目字节数. */
        const val MAX_BYTES = 1024 * 1024

        /** Longer entries are kept cut to this many characters. zh-CN: 更长的条目截断到该字符数后保存. */
        const val MAX_ENTRY_CHARS = 16 * 1024

        const val FLUSH_DELAY_MS = 300L

        /** The directory under the app's cache directory. zh-CN: 应用缓存目录下的子目录名. */
        const val DIRECTORY_NAME = "console"

        const val FILE_NAME = "entries.bin"

        const val TRUNCATED_MARK = " [...]"

        private const val TAG = "ConsoleEntryStore"
        private const val THREAD_NAME = "console-entry-store"
        private const val VERSION = 1
        private val MAGIC = byteArrayOf('A'.code.toByte(), 'J'.code.toByte(), '6'.code.toByte(), 'C'.code.toByte())
        private val HEADER_BYTES = MAGIC.size + 1
        private const val RECORD_HEADER_BYTES = 1 + 8 + 4
        private const val MAX_RECORD_BYTES = 4 * 1024 * 1024

        private fun weightOf(record: Record) = RECORD_HEADER_BYTES + record.text.length

    }

}
