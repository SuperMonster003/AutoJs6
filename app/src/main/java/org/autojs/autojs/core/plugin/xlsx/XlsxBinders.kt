package org.autojs.autojs.core.plugin.xlsx

import android.os.Bundle
import org.autojs.plugin.xlsx.api.IXlsxProgressCallback
import org.autojs.plugin.xlsx.api.IXlsxRowCallback
import org.autojs.plugin.xlsx.api.IXlsxViewerCallback
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.Closeable
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * The contract version and capabilities the host agreed with one plugin (3-Tally Sheet roadmap P1.2): [contractVersion]
 * travels in every request of the handles opened with it; the other values mirror the plugin's capability keys.
 * zh-CN: 宿主与某个插件商定的契约版本与能力 (3-Tally Sheet 路线图 P1.2): [contractVersion] 随以其打开的句柄的每个请求传递; 其余值对应插件的能力键.
 */
data class XlsxPeer(
    val contractVersion: Int,
    val features: Set<String> = emptySet(),
    val sharedMemory: Boolean = false,
    val formatsRead: Set<String> = emptySet(),
    val formatsWrite: Set<String> = emptySet(),
    val maxCellsFullLoad: Long = XlsxContract.MAX_CELLS_FULL_LOAD,
) {

    fun supports(feature: String): Boolean = feature in features

    companion object {
        /** The baseline peer, what a plugin whose info could not be read gets. zh-CN: 基线对端, 无法读取信息的插件按此处理. */
        val BASELINE = XlsxPeer(XlsxContract.MIN_CONTRACT_VERSION)

        /**
         * The negotiated version for a plugin advertising [base] (`xlsxContractVersion`) and [max] (`xlsxMaxContractVersion`,
         * null when absent): the plugin's newest version bounded by the host's own, never below [base].
         * zh-CN: 插件声明 [base] (`xlsxContractVersion`) 与 [max] (`xlsxMaxContractVersion`, 缺省为 null) 时的协商版本: 插件最新版本受宿主自身上限约束,
         * 但不低于 [base].
         */
        fun negotiate(base: Int, max: Int?): Int {
            val newest = maxOf(base, max ?: base)
            return maxOf(base, minOf(newest, XlsxContract.MAX_CONTRACT_VERSION))
        }
    }
}

/**
 * Bundle shapes of the XLSX contract as written and read by the host.
 * zh-CN: 宿主写入与读取的 XLSX 契约 Bundle 形态.
 */
object XlsxBundles {

    /** A request stamped with the negotiated [version]; [build] adds the request keys. zh-CN: 带协商版本 [version] 的请求; [build] 添加请求键. */
    fun request(version: Int, build: Bundle.() -> Unit = {}): Bundle = Bundle().apply {
        putInt(XlsxContract.KEY_CONTRACT_VERSION, version)
        build()
    }

    /** Stamps [bundle] (a request built by the script layer) with [version]. zh-CN: 为 [bundle] (脚本层构建的请求) 写入 [version]. */
    fun stamp(bundle: Bundle, version: Int): Bundle = bundle.apply { putInt(XlsxContract.KEY_CONTRACT_VERSION, version) }

    fun closeOptions(version: Int, finish: Boolean): Bundle = request(version) { putBoolean(XlsxContract.KEY_FINISH, finish) }

    /**
     * A Bundle answer of the contract: refuses a missing answer or an unsupported contract version, throws the carried error,
     * otherwise returns the Bundle for its result keys.
     * zh-CN: 契约的 Bundle 应答: 拒绝缺失的应答或不支持的契约版本, 抛出其携带的错误, 否则返回该 Bundle 以读取结果键.
     */
    fun answer(bundle: Bundle?, label: String): Bundle {
        if (bundle == null) throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "$label returned no answer")
        XlsxErrorMapper.fromBundle(bundle)?.let { throw XlsxPluginException(it) }
        val version = bundle.getInt(XlsxContract.KEY_CONTRACT_VERSION, 0)
        if (!XlsxContract.supportsContractVersion(version)) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.PLUGIN_INCOMPATIBLE, "$label answered with contract version $version")
        }
        return bundle
    }

    /** A required JSON document of an answer. zh-CN: 应答中必需的 JSON 文档. */
    fun document(bundle: Bundle, key: String, label: String): String =
        bundle.getString(key) ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "$label answered without $key")

    /** The id of a started operation, which the contract keeps above 0. zh-CN: 已启动操作的 id, 契约保证大于 0. */
    fun operationId(id: Long, label: String): Long {
        if (id <= 0L) throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "$label returned the operation id $id")
        return id
    }

    fun progress(bundle: Bundle?): XlsxProgress = XlsxProgress(
        percent = bundle?.getInt(XlsxContract.KEY_PERCENT, -1) ?: -1,
        stage = bundle?.getString(XlsxContract.KEY_STAGE),
        current = bundle?.getLong(XlsxContract.KEY_CURRENT, -1L) ?: -1L,
        total = bundle?.getLong(XlsxContract.KEY_TOTAL, -1L) ?: -1L,
    )
}

/**
 * One progress report of a long operation; -1 marks an unknown value.
 * zh-CN: 长操作的一次进度报告; -1 表示未知.
 */
data class XlsxProgress(val percent: Int, val stage: String?, val current: Long, val total: Long)

/**
 * A relay of one operation that its handle fails when the handle closes or the plugin dies.
 * zh-CN: 单个操作的中转, 句柄关闭或插件死亡时由句柄使其失败.
 */
interface XlsxOperationRelay {

    /** Ends the operation locally with [error] unless it already ended. zh-CN: 操作尚未结束时以 [error] 在本地结束它. */
    fun fail(error: XlsxError)

    /** Drops the delegate without a final event. zh-CN: 丢弃委托, 不发送最终事件. */
    fun detach()

    /** Runs [action] once the operation ended, at once when it already did. zh-CN: 操作结束后执行一次 [action], 已结束时立即执行. */
    fun whenFinished(action: () -> Unit)
}

/**
 * Shared bookkeeping of the relays: the delegate lives in an [AtomicReference] only, the stub handed to the plugin never
 * pins the script objects after the end, and the finish actions run exactly once (AGENTS "交给插件进程的 Binder 存根").
 * zh-CN: 中转的公共记账: 委托只存于 [AtomicReference], 交给插件的存根在结束后不再钉住脚本对象, 结束动作恰好执行一次 (AGENTS "交给插件进程的 Binder 存根").
 */
internal class RelayState<S : Any>(sink: S) {

    private val delegate = AtomicReference<S?>(sink)
    private val finished = AtomicBoolean(false)
    private val actions = ConcurrentLinkedQueue<() -> Unit>()

    val isFinished: Boolean get() = finished.get()

    fun current(): S? = delegate.get()

    /** The delegate for a final event, taken at most once. zh-CN: 用于最终事件的委托, 至多取得一次. */
    fun take(): S? = delegate.getAndSet(null)

    fun finish() {
        delegate.set(null)
        finished.set(true)
        drain()
    }

    fun whenFinished(action: () -> Unit) {
        actions += action
        if (finished.get()) drain()
    }

    private fun drain() {
        while (true) {
            val action = actions.poll() ?: return
            runCatching { action() }
        }
    }
}

/**
 * Receives the events of a long operation (`run`, `split`, `save`, writer `close`).
 * zh-CN: 接收长操作 (`run`, `split`, `save`, writer `close`) 的事件.
 */
interface XlsxProgressSink {
    fun onProgress(progress: XlsxProgress) {}
    fun onComplete(result: Bundle)
    fun onError(error: XlsxError)
}

/**
 * The [IXlsxProgressCallback] of one operation: forwards progress until exactly one of completion and error, which also
 * detaches the sink.
 * zh-CN: 单个操作的 [IXlsxProgressCallback]: 转发进度, 直到完成与错误二者之一 (恰好一次), 随后解除委托.
 */
class XlsxProgressRelay(sink: XlsxProgressSink) : IXlsxProgressCallback.Stub(), XlsxOperationRelay {

    private val state = RelayState(sink)

    val isFinished: Boolean get() = state.isFinished

    override fun onProgress(opId: Long, progress: Bundle?) {
        val sink = state.current() ?: return
        runCatching { sink.onProgress(XlsxBundles.progress(progress)) }
    }

    override fun onComplete(opId: Long, result: Bundle?) {
        val sink = state.take() ?: return
        try {
            val answer = try {
                XlsxBundles.answer(result, "the operation")
            } catch (e: XlsxPluginException) {
                runCatching { sink.onError(e.error) }
                return
            }
            runCatching { sink.onComplete(answer) }
        } finally {
            state.finish()
        }
    }

    override fun onError(opId: Long, error: Bundle?) {
        val sink = state.take() ?: return
        try {
            runCatching { sink.onError(XlsxErrorMapper.fromErrorBundle(error, "the operation")) }
        } finally {
            state.finish()
        }
    }

    override fun fail(error: XlsxError) {
        val sink = state.take() ?: return
        try {
            runCatching { sink.onError(error) }
        } finally {
            state.finish()
        }
    }

    override fun detach() = state.finish()

    override fun whenFinished(action: () -> Unit) = state.whenFinished(action)
}

/**
 * One streamed chunk as the host received it: [decode] it once (which closes its carrier) or [close] it to drop it. The
 * consumer acknowledges [chunkIndex] through [XlsxWorkbookClient.ackRows] after handing the rows to the script.
 * zh-CN: 宿主收到的一个流式行块: [decode] 一次 (同时关闭其载体), 或 [close] 以丢弃. 消费方把行交给脚本后经 [XlsxWorkbookClient.ackRows] 确认 [chunkIndex].
 */
class XlsxIncomingChunk internal constructor(private val bundle: Bundle, private val carrier: RowChunkCarrier) : Closeable {

    private val used = AtomicBoolean(false)

    val chunkIndex: Int get() = bundle.getInt(XlsxContract.KEY_CHUNK_INDEX)
    val rowStart: Int get() = bundle.getInt(XlsxContract.KEY_ROW_START)
    val rowCount: Int get() = bundle.getInt(XlsxContract.KEY_ROW_COUNT)
    val chunkBytes: Int get() = bundle.getInt(XlsxContract.KEY_CHUNK_BYTES)

    fun decode(factory: RowValueFactory): DecodedRows {
        if (!used.compareAndSet(false, true)) throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "row chunk $chunkIndex was already consumed")
        return carrier.readIncoming(bundle, factory)
    }

    override fun close() {
        if (used.compareAndSet(false, true)) RowChunkCarrier.release(bundle)
    }
}

/**
 * Receives the chunks of `streamRows`; the sink owns every chunk it is given.
 * zh-CN: 接收 `streamRows` 的行块; 交给 sink 的每个行块归 sink 所有.
 */
interface XlsxRowSink {
    fun onRows(chunk: XlsxIncomingChunk)
    fun onEnd(rowCount: Long)
    fun onError(error: XlsxError)
}

/**
 * The [IXlsxRowCallback] of one stream; a chunk arriving after the end or without a sink is released at once.
 * zh-CN: 单个流的 [IXlsxRowCallback]; 结束后或没有 sink 时到达的行块立即释放.
 */
class XlsxRowRelay(sink: XlsxRowSink, private val carrier: RowChunkCarrier) : IXlsxRowCallback.Stub(), XlsxOperationRelay {

    private val state = RelayState(sink)

    override fun onRows(opId: Long, chunk: Bundle?) {
        if (chunk == null) return
        val sink = state.current()
        if (sink == null) {
            RowChunkCarrier.release(chunk)
            return
        }
        val incoming = XlsxIncomingChunk(chunk, carrier)
        try {
            sink.onRows(incoming)
        } catch (t: Throwable) {
            incoming.close()
        }
    }

    override fun onEnd(opId: Long, summary: Bundle?) {
        val sink = state.take() ?: return
        try {
            @Suppress("DEPRECATION")
            val rowCount = (summary?.get(XlsxContract.KEY_ROW_COUNT) as? Number)?.toLong() ?: 0L
            runCatching { sink.onEnd(rowCount) }
        } finally {
            state.finish()
        }
    }

    override fun onError(opId: Long, error: Bundle?) {
        val sink = state.take() ?: return
        try {
            runCatching { sink.onError(XlsxErrorMapper.fromErrorBundle(error, "the row stream")) }
        } finally {
            state.finish()
        }
    }

    override fun fail(error: XlsxError) {
        val sink = state.take() ?: return
        try {
            runCatching { sink.onError(error) }
        } finally {
            state.finish()
        }
    }

    override fun detach() = state.finish()

    override fun whenFinished(action: () -> Unit) = state.whenFinished(action)
}

/**
 * A `select` event of the viewer: the sheet, the 1-based row and column and the row values as a JSON array.
 * zh-CN: 查看器的 `select` 事件: 工作表, 1 基行列号, 以及该行值的 JSON 数组.
 */
data class XlsxViewerSelection(val sheet: String?, val row: Int, val col: Int, val valuesJson: String?)

/**
 * Receives the events of one viewer session.
 * zh-CN: 接收单个查看器会话的事件.
 */
interface XlsxViewerSink {
    fun onSelect(selection: XlsxViewerSelection)
    fun onClosed(reason: String)
}

/**
 * The [IXlsxViewerCallback] of one session: events of another token are ignored once [token] is known; `onClosed` ends the
 * stream (reasons outside `XlsxContract.REASONS` read as `closed`).
 * zh-CN: 单个会话的 [IXlsxViewerCallback]: 已知 [token] 后忽略其他令牌的事件; `onClosed` 结束事件流 (`XlsxContract.REASONS` 之外的原因按 `closed` 处理).
 */
class XlsxViewerRelay(sink: XlsxViewerSink) : IXlsxViewerCallback.Stub(), XlsxOperationRelay {

    private val state = RelayState(sink)

    @Volatile
    var token: String? = null

    val isFinished: Boolean get() = state.isFinished

    override fun onSelect(token: String?, event: Bundle?) {
        if (!accepts(token) || event == null) return
        val sink = state.current() ?: return
        runCatching {
            sink.onSelect(
                XlsxViewerSelection(
                    sheet = event.getString(XlsxContract.KEY_SHEET),
                    row = event.getInt(XlsxContract.KEY_ROW),
                    col = event.getInt(XlsxContract.KEY_COL),
                    valuesJson = event.getString(XlsxContract.KEY_VALUES),
                ),
            )
        }
    }

    override fun onClosed(token: String?, reason: String?) {
        if (!accepts(token)) return
        closeLocally(reason?.takeIf { it in XlsxContract.REASONS } ?: XlsxContract.REASON_CLOSED)
    }

    /** Ends the event stream with [reason] unless it already ended. zh-CN: 事件流尚未结束时以 [reason] 结束它. */
    fun closeLocally(reason: String) {
        val sink = state.take() ?: return
        try {
            runCatching { sink.onClosed(reason) }
        } finally {
            state.finish()
        }
    }

    override fun fail(error: XlsxError) = closeLocally(XlsxContract.REASON_CLOSED)

    override fun detach() = state.finish()

    override fun whenFinished(action: () -> Unit) = state.whenFinished(action)

    private fun accepts(eventToken: String?): Boolean {
        val expected = token ?: return true
        return eventToken == expected
    }
}

/**
 * A handle the [XlsxHandleRegistry] tracks. [setOnReleased] registers the single listener run when the handle is released
 * (closed by the script, at script exit or by the death of the plugin); a handle already released runs it at once.
 * zh-CN: [XlsxHandleRegistry] 跟踪的句柄. [setOnReleased] 登记句柄被释放 (脚本关闭, 脚本退出或插件死亡) 时执行的唯一监听器; 已释放的句柄立即执行它.
 */
interface XlsxTrackedHandle : Closeable {
    fun setOnReleased(listener: (() -> Unit)?)
}

/**
 * The handles one script opened (3-Tally Sheet roadmap P1.2, D22): at most [limit] workbooks and writers at a time
 * (`MAX_OPEN_WORKBOOKS`, viewer sessions and operations are tracked but not counted), released in reverse order by
 * [closeAll] when the script ends. A slot is reserved before the plugin is called, so a script above the limit fails with
 * `TOO_MANY_HANDLES` without binding; a handle bound after [closeAll] is closed at once and fails with `SESSION_CLOSED`.
 * The script runtime owns one registry per script (P1.3 registers [closeAll] with its `RuntimeResourceScope`).
 * zh-CN: 一个脚本打开的句柄 (3-Tally Sheet 路线图 P1.2, D22): 同时至多 [limit] 个工作簿与写入器 (`MAX_OPEN_WORKBOOKS`, 查看器会话与操作被跟踪但不计数),
 * 脚本结束时由 [closeAll] 逆序释放. 调用插件之前先预留名额, 因此超出上限的脚本不经绑定即以 `TOO_MANY_HANDLES` 失败; [closeAll] 之后才绑定的句柄立即关闭,
 * 并以 `SESSION_CLOSED` 失败. 脚本运行时为每个脚本持有一个注册表 (P1.3 把 [closeAll] 登记到其 `RuntimeResourceScope`).
 */
class XlsxHandleRegistry(private val limit: Int = XlsxContract.MAX_OPEN_WORKBOOKS) {

    enum class Kind(val counted: Boolean, val noun: String) {
        WORKBOOK(true, "workbook"),
        WRITER(true, "writer"),
        VIEWER(false, "viewer session"),
        OPERATION(false, "operation"),
    }

    private class Entry(val kind: Kind) {
        var handle: XlsxTrackedHandle? = null
    }

    private val lock = Any()
    private val entries = LinkedHashMap<Long, Entry>()
    private var nextId = 1L
    private var closed = false

    val isClosed: Boolean get() = synchronized(lock) { closed }

    /** Workbooks and writers open or opening. zh-CN: 已打开或正在打开的工作簿与写入器数. */
    val countedHandles: Int get() = synchronized(lock) { entries.values.count { it.kind.counted } }

    /** Every tracked entry, opening ones included. zh-CN: 全部被跟踪的条目, 含正在打开的. */
    val size: Int get() = synchronized(lock) { entries.size }

    /**
     * The bound handle of [kind] reserved last and not yet released, or null (roadmap appendix D Q36 (b), D114: the viewer
     * session a new `xlsx.view` of the script may take over).
     * zh-CN: 最后预留, 已绑定且尚未释放的 [kind] 类句柄, 没有时为 null (路线图附录 D Q36 (b), D114: 脚本新的 `xlsx.view` 可接管的查看器会话).
     */
    fun latest(kind: Kind): XlsxTrackedHandle? = synchronized(lock) {
        entries.values.lastOrNull { it.kind == kind && it.handle != null }?.handle
    }

    /**
     * Reserves a slot for a handle of [kind]; `TOO_MANY_HANDLES` above the limit, `SESSION_CLOSED` after [closeAll].
     * zh-CN: 为 [kind] 类句柄预留名额; 超出上限为 `TOO_MANY_HANDLES`, [closeAll] 之后为 `SESSION_CLOSED`.
     */
    fun reserve(kind: Kind): Reservation = synchronized(lock) {
        if (closed) throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the script has ended")
        if (kind.counted && entries.values.count { it.kind.counted } >= limit) {
            throw XlsxErrorMapper.failure(
                XlsxErrorCodes.TOO_MANY_HANDLES,
                "a script may keep at most $limit workbooks and writers open; close one before opening another ${kind.noun}",
            )
        }
        val id = nextId++
        entries[id] = Entry(kind)
        Reservation(id, kind)
    }

    /**
     * Closes every tracked handle in reverse order and refuses later reservations; idempotent.
     * zh-CN: 逆序关闭全部被跟踪的句柄并拒绝之后的预留; 可重复调用.
     */
    fun closeAll() {
        val handles = synchronized(lock) {
            closed = true
            val list = entries.values.mapNotNull { it.handle }.asReversed()
            entries.clear()
            list
        }
        handles.forEach { runCatching { it.close() } }
    }

    private fun unregister(id: Long) {
        synchronized(lock) { entries.remove(id) }
    }

    /**
     * A reserved slot: [bind] the opened handle to it, or [release] it when opening failed.
     * zh-CN: 已预留的名额: 打开成功后用 [bind] 绑定句柄, 打开失败时 [release].
     */
    inner class Reservation internal constructor(val id: Long, val kind: Kind) {

        private val used = AtomicBoolean(false)

        fun <H : XlsxTrackedHandle> bind(handle: H): H {
            check(used.compareAndSet(false, true)) { "reservation $id is already used" }
            val accepted = synchronized(lock) {
                val entry = entries[id]
                if (closed || entry == null) {
                    false
                } else {
                    entry.handle = handle
                    true
                }
            }
            if (!accepted) {
                runCatching { handle.close() }
                throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the script ended while the ${kind.noun} was opening")
            }
            handle.setOnReleased { unregister(id) }
            return handle
        }

        fun release() {
            if (used.compareAndSet(false, true)) unregister(id)
        }
    }
}
