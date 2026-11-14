package org.autojs.autojs.runtime.api.xlsx

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import kotlin.coroutines.cancellation.CancellationException

/**
 * The row state of one `Writer` (3-Tally Sheet roadmap Q93 (a), 2026-11-14): the rows [add] buffers, the rows the plugin
 * accepted, and the closed mark. [rowCount] is always the accepted rows plus the buffered ones, so a failed [flush] neither
 * loses nor counts twice a row: the chunks sent before the failure leave the buffer, the rest stay in it. Once [markClosed]
 * ran (`close`, also a failed one, `abort`, the end of the script), [checkOpen] fails with `SESSION_CLOSED`, so a later row
 * is refused at once instead of being buffered. A cancelled caller stops before the next chunk, never in the middle of one
 * ([transfer] runs to its end, roadmap Q104 (b)). The caller serializes [add], [flush] and [send] (the writer mutex).
 * zh-CN: 一个 `Writer` 的行状态 (3-Tally Sheet 路线图 Q93 (a), 2026-11-14): [add] 缓冲的行, 插件已接收的行, 以及关闭标记. [rowCount] 恒为已接收行数加
 * 缓冲行数, 因此 [flush] 失败既不丢行也不重复计数: 失败前已发送的行块离开缓冲, 其余留在缓冲中. [markClosed] 之后 (`close`, 包括失败的 `close`,
 * `abort`, 脚本结束), [checkOpen] 以 `SESSION_CLOSED` 失败, 之后的行立即被拒绝, 不再进入缓冲. 调用方被取消时在下一块之前停止, 不会停在一块中途 ([transfer]
 * 执行到底, 路线图 Q104 (b)). 调用方负责串行化 [add], [flush] 与 [send] (写入器互斥锁).
 *
 * @param chunker encodes buffered rows into contract chunks ([XlsxRuns.chunks] outside tests).
 *   zh-CN: 把缓冲行编码为契约行块 (测试之外为 [XlsxRuns.chunks]).
 */
internal class XlsxWriterRows(private val chunker: (List<Any?>) -> List<RowChunk> = XlsxRuns::chunks) {

    private val lock = Any()
    private val buffer = ArrayList<Any?>()
    private var sent = 0

    @Volatile
    private var closed = false

    /** Rows the script added so far: accepted plus buffered. zh-CN: 脚本至今添加的行: 已接收加缓冲. */
    val rowCount: Int get() = synchronized(lock) { sent + buffer.size }

    val isClosed: Boolean get() = closed

    /** Marks the writer closed; idempotent. zh-CN: 标记写入器已关闭; 可重复调用. */
    fun markClosed() {
        closed = true
    }

    /** Fails with `SESSION_CLOSED` once the writer is closed. zh-CN: 写入器关闭后以 `SESSION_CLOSED` 失败. */
    fun checkOpen(method: String) {
        if (closed) throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the writer is closed ($method)")
    }

    /** Buffers [row]; true when the buffer holds a full chunk. zh-CN: 缓冲 [row]; 缓冲达到一整块时返回 true. */
    fun add(row: Any?): Boolean = synchronized(lock) {
        buffer += row
        buffer.size >= XlsxContract.ROW_CHUNK_ROWS
    }

    /**
     * Sends the buffered rows chunk by chunk through [transfer]; each chunk leaves the buffer once [transfer] returned, so a
     * failure keeps exactly the rows not sent yet.
     * zh-CN: 通过 [transfer] 逐块发送缓冲行; 每块在 [transfer] 返回后才离开缓冲, 因此失败时缓冲中恰好保留尚未发送的行.
     */
    suspend fun flush(transfer: suspend (RowChunk) -> Unit) {
        val rows = synchronized(lock) {
            if (buffer.isEmpty()) return
            ArrayList(buffer)
        }
        for (chunk in chunker(rows)) {
            currentCoroutineContext().ensureActive()
            transfer(chunk)
            synchronized(lock) {
                buffer.subList(0, chunk.rowCount).clear()
                sent += chunk.rowCount
            }
        }
    }

    /**
     * Sends [chunks] that bypass the buffer (`addRows`, a styled row). A plugin failure is rethrown as an [XlsxRowsFailure]
     * and a cancellation as an [XlsxRowsCancelled], both counting the rows of [chunks] sent before (roadmap Q100 (a), Q104 (b)).
     * zh-CN: 发送不经缓冲的行块 (`addRows`, 带样式的行). 插件失败以 [XlsxRowsFailure], 取消以 [XlsxRowsCancelled] 重新抛出, 二者都计入此前已发送的
     * [chunks] 行数 (路线图 Q100 (a), Q104 (b)).
     */
    suspend fun send(chunks: List<RowChunk>, transfer: suspend (RowChunk) -> Unit) {
        var accepted = 0
        for (chunk in chunks) {
            try {
                currentCoroutineContext().ensureActive()
                transfer(chunk)
            } catch (e: XlsxPluginException) {
                throw XlsxRowsFailure(e, accepted)
            } catch (e: CancellationException) {
                throw XlsxRowsCancelled(accepted, e)
            }
            synchronized(lock) { sent += chunk.rowCount }
            accepted += chunk.rowCount
        }
    }
}

/**
 * The failure of a `Writer` call that sends rows of its own (`addRows`, a styled `addRow`) after the plugin accepted
 * [acceptedRows] of them (3-Tally Sheet roadmap Q100 (a), 2026-11-14): the error stays the same, so Rhino maps it as before,
 * and the Node.js / Bun bridge adds `acceptedRows` to its `reject` event, so that the facades put back only the rows the
 * plugin did not accept.
 * zh-CN: 自带行的 `Writer` 调用 (`addRows`, 带样式的 `addRow`) 在插件已接收其中 [acceptedRows] 行之后的失败 (3-Tally Sheet 路线图 Q100 (a), 2026-11-14):
 * 错误本身不变, 因此 Rhino 的映射照旧; Node.js / Bun 桥接在其 `reject` 事件中加上 `acceptedRows`, 使门面只放回插件未接收的行.
 */
internal class XlsxRowsFailure(error: XlsxError, val acceptedRows: Int, cause: Throwable?) : XlsxPluginException(error, cause) {

    /** [e] after [acceptedRows] rows of the call left. zh-CN: 调用的 [acceptedRows] 行已发出之后的 [e]. */
    constructor(e: XlsxPluginException, acceptedRows: Int) : this(e.error, acceptedRows, e)
}

/**
 * The cancellation of a `Writer` call that sends rows of its own after the plugin accepted [acceptedRows] of them
 * (3-Tally Sheet roadmap Q104 (b), 2026-11-14): it stays a cancellation (`CANCELLED` for scripts), and the Node.js / Bun
 * bridge adds `acceptedRows` to the `reject` event the cancelled send still answers, so that the facades put back only the
 * rows the plugin did not accept, as after a failure ([XlsxRowsFailure]).
 * zh-CN: 自带行的 `Writer` 调用在插件已接收其中 [acceptedRows] 行之后被取消 (3-Tally Sheet 路线图 Q104 (b), 2026-11-14): 它仍是取消 (对脚本为
 * `CANCELLED`), Node.js / Bun 桥接在被取消的发送仍然作答的 `reject` 事件中加上 `acceptedRows`, 使门面与失败时 ([XlsxRowsFailure]) 一样只放回插件未接收的行.
 */
internal class XlsxRowsCancelled(val acceptedRows: Int, cause: Throwable?) : CancellationException("XLSX rows cancelled after $acceptedRows accepted") {
    init {
        cause?.let(::initCause)
    }
}
