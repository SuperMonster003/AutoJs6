package org.autojs.autojs.core.plugin.pdf

import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.Closeable

/**
 * Something the registry cancels when its script exits: an operation started with `run`, `split` or `save`.
 * zh-CN: 脚本退出时由登记表取消的对象: 经 `run`, `split` 或 `save` 启动的操作.
 */
fun interface PdfCancellable {
    fun cancel()
}

/**
 * Per-script registry of the PDF plugin handles (3-Paper PDF roadmap P1.2, D10, D11, D23): the documents a script
 * keeps open (at most [maxDocuments], `PdfContract.MAX_OPEN_DOCUMENTS` = 8; one more is `LIMIT_EXCEEDED`), its
 * operations in progress and its one viewer session. A document slot is reserved before the Binder call, so eight
 * concurrent opens cannot overshoot the ceiling, and attached once the plugin answered. [close] runs on script exit:
 * it cancels every operation (whose owner then deletes the unfinished outputs), ends the viewer session without
 * finishing the viewer (D23) and closes every document; anything attached afterwards is closed at once and refused
 * with `SESSION_CLOSED`. Instances are owned by one script runtime and hold no process-wide state.
 * zh-CN: PDF 插件句柄的每脚本登记表 (3-Paper PDF 路线图 P1.2, D10, D11, D23): 脚本保持打开的文档 (至多 [maxDocuments], 即
 * `PdfContract.MAX_OPEN_DOCUMENTS` = 8; 再多一个为 `LIMIT_EXCEEDED`), 进行中的操作与唯一的查看器会话. 文档名额在 Binder 调用之前预留, 八个并发打开也
 * 不会越过上限, 插件应答后再挂接句柄. [close] 在脚本退出时运行: 取消每个操作 (其属主随后删除未完成的输出), 结束查看器会话但不关闭查看器 (D23), 关闭每个
 * 文档; 此后挂接的任何句柄立即关闭并以 `SESSION_CLOSED` 拒绝. 实例归一个脚本运行时所有, 不持有进程级状态.
 */
class PdfBinders(val maxDocuments: Int = PdfContract.MAX_OPEN_DOCUMENTS) : Closeable {

    private val lock = Any()
    private val documents = LinkedHashSet<Closeable>()
    private val operations = LinkedHashSet<PdfCancellable>()
    private var viewer: Closeable? = null
    private var reserved = 0
    private var closed = false

    init {
        require(maxDocuments > 0) { "maxDocuments must be positive: $maxDocuments" }
    }

    val isClosed: Boolean
        get() = synchronized(lock) { closed }

    /** Documents attached and still open. zh-CN: 已挂接且仍打开的文档数. */
    val openDocumentCount: Int
        get() = synchronized(lock) { documents.size }

    /** Slots reserved for opens in flight. zh-CN: 为进行中的打开预留的名额数. */
    val reservedDocumentCount: Int
        get() = synchronized(lock) { reserved }

    val operationCount: Int
        get() = synchronized(lock) { operations.size }

    val hasViewer: Boolean
        get() = synchronized(lock) { viewer != null }

    /**
     * Reserves one document slot before the plugin is asked to open a document: `LIMIT_EXCEEDED` when open and
     * reserved documents already reach [maxDocuments], `SESSION_CLOSED` once the script exits.
     * zh-CN: 在请求插件打开文档之前预留一个文档名额: 已打开与已预留的文档达到 [maxDocuments] 时为 `LIMIT_EXCEEDED`, 脚本退出后为 `SESSION_CLOSED`.
     */
    fun reserveDocument(): DocumentSlot = synchronized(lock) {
        ensureOpenLocked()
        if (documents.size + reserved >= maxDocuments) {
            throw PdfErrorMapper.failure(
                PdfErrorCodes.LIMIT_EXCEEDED,
                "a script keeps at most $maxDocuments PDF documents open; close one before opening another",
            )
        }
        reserved += 1
        DocumentSlot()
    }

    /**
     * Forgets [document] after the script closed it; false when it was not registered.
     * zh-CN: 脚本关闭 [document] 后将其移出登记表; 未登记时为 false.
     */
    fun releaseDocument(document: Closeable): Boolean = synchronized(lock) { documents.remove(document) }

    /**
     * Registers an operation in progress; once the script exited it is cancelled at once and refused with `SESSION_CLOSED`.
     * zh-CN: 登记进行中的操作; 脚本已退出时立即取消并以 `SESSION_CLOSED` 拒绝.
     */
    fun <T : PdfCancellable> trackOperation(operation: T): T {
        val refused = synchronized(lock) {
            if (closed) true else {
                operations.add(operation)
                false
            }
        }
        if (refused) {
            runCatching { operation.cancel() }
            throw exiting()
        }
        return operation
    }

    /** Forgets an operation that ended. zh-CN: 移除已结束的操作. */
    fun releaseOperation(operation: PdfCancellable): Boolean = synchronized(lock) { operations.remove(operation) }

    /**
     * Registers [session] as the script's viewer session and answers the one it replaces (the plugin already closed that
     * one with `REASON_REPLACED`; the caller ends it locally). Once the script exited [session] is closed at once and
     * refused with `SESSION_CLOSED`.
     * zh-CN: 把 [session] 登记为脚本的查看器会话, 返回被它替换的会话 (插件已以 `REASON_REPLACED` 关闭该会话, 调用方在本地结束它). 脚本已退出时立即关闭
     * [session] 并以 `SESSION_CLOSED` 拒绝.
     */
    fun replaceViewer(session: Closeable): Closeable? {
        var refused = false
        val previous = synchronized(lock) {
            if (closed) {
                refused = true
                null
            } else {
                viewer.also { viewer = session }
            }
        }
        if (refused) {
            runCatching { session.close() }
            throw exiting()
        }
        return previous?.takeIf { it !== session }
    }

    /** Forgets [session] when it is still the registered one. zh-CN: [session] 仍是已登记的会话时将其移除. */
    fun releaseViewer(session: Closeable): Boolean = synchronized(lock) {
        if (viewer === session) {
            viewer = null
            true
        } else false
    }

    /**
     * Script exit: cancels the operations, ends the viewer session (the viewer stays open, D23) and closes the documents,
     * each failure isolated; later calls are refused with `SESSION_CLOSED`.
     * zh-CN: 脚本退出: 取消操作, 结束查看器会话 (查看器保持打开, D23) 并关闭文档, 每项失败互不影响; 之后的调用以 `SESSION_CLOSED` 拒绝.
     */
    override fun close() {
        val snapshot = synchronized(lock) {
            if (closed) return
            closed = true
            Snapshot(operations.concurrentSnapshot(), viewer, documents.concurrentSnapshot()).also {
                operations.clear()
                viewer = null
                documents.clear()
            }
        }
        snapshot.operations.forEach { runCatching { it.cancel() } }
        snapshot.viewer?.let { runCatching { it.close() } }
        snapshot.documents.forEach { runCatching { it.close() } }
    }

    private fun ensureOpenLocked() {
        if (closed) throw exiting()
    }

    private fun exiting() = PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "the script is exiting")

    private class Snapshot(val operations: List<PdfCancellable>, val viewer: Closeable?, val documents: List<Closeable>)

    /**
     * One reserved document slot: [attach] turns it into a registered document, [close] gives it back when the open
     * failed. Either happens once.
     * zh-CN: 一个已预留的文档名额: [attach] 把它变为已登记的文档, 打开失败时 [close] 归还名额. 两者只发生一次.
     */
    inner class DocumentSlot internal constructor() : Closeable {

        private var settled = false

        /**
         * Registers [document] in this slot; when the script exited meanwhile the document is closed at once and refused
         * with `SESSION_CLOSED`.
         * zh-CN: 在本名额中登记 [document]; 期间脚本已退出时立即关闭该文档并以 `SESSION_CLOSED` 拒绝.
         */
        fun <T : Closeable> attach(document: T): T {
            val refused = synchronized(lock) {
                check(!settled) { "document slot already settled" }
                settled = true
                reserved -= 1
                if (closed) true else {
                    documents.add(document)
                    false
                }
            }
            if (refused) {
                runCatching { document.close() }
                throw exiting()
            }
            return document
        }

        /** Gives the slot back unless a document was attached. zh-CN: 未挂接文档时归还名额. */
        override fun close() {
            synchronized(lock) {
                if (!settled) {
                    settled = true
                    reserved -= 1
                }
            }
        }
    }
}
