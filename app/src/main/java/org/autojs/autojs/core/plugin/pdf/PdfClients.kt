package org.autojs.autojs.core.plugin.pdf

import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.plugin.pdf.api.IPdfDocument
import org.autojs.plugin.pdf.api.IPdfPlugin
import org.autojs.plugin.pdf.api.IPdfProgressCallback
import org.autojs.plugin.pdf.api.IPdfViewerCallback
import org.autojs.plugin.pdf.api.IPdfViewerSession
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What one call on a dedicated binding lease opened, with the plugin proxy of that binding (the proxy cancels the
 * operations of the opened object).
 * zh-CN: 专用绑定租约上的一次调用所打开的对象, 连同该绑定的插件代理 (由它取消所开对象的操作).
 */
internal class PdfOpened<T>(val plugin: IPdfPlugin, val value: T)

/**
 * Receives the outcome of one cancellable operation on a Binder thread: any number of [onProgress], then exactly one of
 * [onComplete] or [onError] (a local `SESSION_CLOSED` when the plugin process died or the document was closed).
 * zh-CN: 在 Binder 线程上接收一次可取消操作的结果: 任意次 [onProgress], 然后恰好一次 [onComplete] 或 [onError] (插件进程死亡或文档被关闭时为本地生成的
 * `SESSION_CLOSED`).
 */
interface PdfOperationListener {
    fun onProgress(progress: PdfProgress) {}
    fun onComplete(result: Bundle)
    fun onError(error: PdfError)
}

/**
 * One cancellable operation (`run`, `split`, `save`; protocol "Progress, Completion And Cancellation"): forwards the
 * oneway callbacks to [listener] until the operation ends, delivers the end once, and cancels through the plugin
 * proxy. Registered with [PdfBinders.trackOperation] so a stopped script cancels it.
 * zh-CN: 一次可取消的操作 (`run`, `split`, `save`; 协议 "Progress, Completion And Cancellation" 一节): 在操作结束前把 oneway 回调转给 [listener],
 * 结束只投递一次, 经插件代理取消. 以 [PdfBinders.trackOperation] 登记, 脚本停止时取消它.
 */
class PdfOperation internal constructor(private val listener: PdfOperationListener) : PdfCancellable {

    private val ended = AtomicBoolean(false)
    private val endActions = mutableListOf<() -> Unit>()

    @Volatile
    private var canceller: ((Int) -> Boolean)? = null

    /** The id the plugin answered (> 0), 0 until the starting call returned. zh-CN: 插件返回的 id (> 0), 启动调用返回前为 0. */
    @Volatile
    var opId: Int = 0
        private set

    val isEnded: Boolean
        get() = ended.get()

    /** Created on first use, so the end-once logic stays testable on the JVM. zh-CN: 首次使用时创建, 使只结束一次的逻辑可在 JVM 上测试. */
    internal val callback: IPdfProgressCallback.Stub by lazy {
        object : IPdfProgressCallback.Stub() {
            override fun onProgress(opId: Int, progress: Bundle?) {
                if (!ended.get()) runCatching { listener.onProgress(PdfBundles.decodeProgress(progress)) }
            }

            override fun onComplete(opId: Int, result: Bundle?) {
                end { listener.onComplete(result ?: Bundle()) }
            }

            override fun onError(opId: Int, error: Bundle?) {
                end { listener.onError(PdfBundles.decodeError(error)) }
            }
        }
    }

    internal fun started(id: Int, cancel: (Int) -> Boolean) {
        if (id <= 0) throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the plugin answered operation id $id")
        opId = id
        canceller = cancel
    }

    /** Runs [action] once the operation ended (at once when it already did). zh-CN: 操作结束后运行 [action] (已结束时立即运行). */
    internal fun onEnd(action: () -> Unit) {
        val runNow = synchronized(endActions) {
            if (ended.get()) true else {
                endActions += action
                false
            }
        }
        if (runNow) runCatching(action)
    }

    /**
     * Asks the plugin to cancel; the operation then ends with `onError(CANCELLED)`. False when it already ended, has not
     * started yet or the plugin no longer knows it.
     * zh-CN: 请求插件取消; 操作随后以 `onError(CANCELLED)` 结束. 已结束, 尚未启动或插件已不认识该操作时为 false.
     */
    fun requestCancel(): Boolean {
        val id = opId
        val cancel = canceller ?: return false
        if (ended.get() || id <= 0) return false
        return runCatching { cancel(id) }.getOrDefault(false)
    }

    override fun cancel() {
        requestCancel()
    }

    /** Ends the operation locally with [error] unless it already ended. zh-CN: 若操作尚未结束, 以 [error] 在本地结束它. */
    internal fun failLocally(error: PdfError) = end { listener.onError(error) }

    private fun end(deliver: () -> Unit) {
        if (!ended.compareAndSet(false, true)) return
        runCatching(deliver)
        val actions = synchronized(endActions) { endActions.concurrentSnapshot().also { endActions.clear() } }
        actions.forEach { runCatching(it) }
    }
}

/**
 * `IPdfDocument` held on a dedicated binding lease (3-Paper PDF roadmap P1.2): every call maps its failures through
 * [PdfErrorMapper] and checks the answer envelope; a death of the plugin process releases the lease, ends the
 * document's operations with `SESSION_CLOSED`, and later calls answer `SESSION_CLOSED`; [close] closes the remote
 * document and releases the lease exactly once. Requests are built with [request], stamped with the negotiated version.
 * Methods of contract version 2 ([formFields]) check the negotiated version first: with a version-1 plugin they end
 * with `UNSUPPORTED` and [upgradeHint] before any request is built (roadmap D58).
 * zh-CN: 持有专用绑定租约的 `IPdfDocument` (3-Paper PDF 路线图 P1.2): 每次调用经 [PdfErrorMapper] 映射失败并检查应答外层; 插件进程死亡时释放租约, 以
 * `SESSION_CLOSED` 结束该文档的操作, 之后的调用返回 `SESSION_CLOSED`; [close] 关闭远端文档并只释放一次租约. 请求用 [request] 构造, 写入协商版本.
 * 契约版本 2 的方法 ([formFields]) 先检查协商版本: 插件为版本 1 时, 在构造任何请求之前以 `UNSUPPORTED` 加 [upgradeHint] 结束 (路线图 D58).
 */
class PdfDocumentClient internal constructor(
    private val leased: AidlPluginHost.LeasedCall<PdfOpened<IPdfDocument>>,
    val peer: PdfPeer = PdfPeer.BASELINE,
    private val upgradeHint: (contractVersion: Int) -> String = PdfPeer::defaultUpgradeHint,
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val died = AtomicBoolean(false)
    private val deathRecipient = IBinder.DeathRecipient { onDied() }
    private val operations = ConcurrentHashMap.newKeySet<PdfOperation>()

    private val document: IPdfDocument get() = leased.value.value
    private val plugin: IPdfPlugin get() = leased.value.plugin

    val isClosed: Boolean get() = closed.get()

    init {
        try {
            document.asBinder().linkToDeath(deathRecipient, 0)
        } catch (e: RemoteException) {
            onDied()
        }
    }

    /** A request Bundle of this document's negotiated version. zh-CN: 带本文档协商版本的请求 Bundle. */
    fun request(build: Bundle.() -> Unit = {}): Bundle = PdfBundles.request(peer.contractVersion, build)

    fun info(): Bundle = answer("getInfo") { document.info }

    fun outline(): Bundle = answer("getOutline") { document.outline }

    fun text(request: Bundle): Bundle = answer("getText") { document.getText(request) }

    fun search(request: Bundle): Bundle = answer("search") { document.search(request) }

    /** `render` with the host-created fallback file ([PdfRenderFallback]); [PdfBitmapReceiver] reads the answer. zh-CN: 带宿主所建回落文件 ([PdfRenderFallback]) 的 `render`; 应答由 [PdfBitmapReceiver] 读取. */
    fun render(request: Bundle, fallbackOutput: ParcelFileDescriptor): Bundle =
        answer("render", PdfErrorMapper.Phase.TRANSFER) { document.render(request, fallbackOutput) }

    fun renderToFile(request: Bundle, output: ParcelFileDescriptor): Bundle =
        answer("renderToFile", PdfErrorMapper.Phase.TRANSFER) { document.renderToFile(request, output) }

    fun planImages(request: Bundle): Bundle = answer("planImages") { document.planImages(request) }

    fun extractImage(request: Bundle, output: ParcelFileDescriptor): Bundle =
        answer("extractImage", PdfErrorMapper.Phase.TRANSFER) { document.extractImage(request, output) }

    fun planSplit(request: Bundle): Bundle = answer("planSplit") { document.planSplit(request) }

    /** Starts `split`; the outputs are the files of the `planSplit` answer of the same request. zh-CN: 启动 `split`; 输出为同一请求的 `planSplit` 应答所列的文件. */
    fun split(request: Bundle, outputs: Array<ParcelFileDescriptor>, listener: PdfOperationListener): PdfOperation =
        start("split", listener) { callback -> document.split(request, outputs, callback) }

    fun save(request: Bundle, output: ParcelFileDescriptor, listener: PdfOperationListener): PdfOperation =
        start("save", listener) { callback -> document.save(request, output, callback) }

    /** Whether this document's negotiated version may use [op] (`PdfOps.isAvailable`). zh-CN: 本文档协商出的版本能否使用 [op]. */
    fun supports(op: String): Boolean = peer.supports(op)

    /**
     * Ends with `UNSUPPORTED` and [upgradeHint] when this document's negotiated version cannot use [op] (a run operation
     * the caller prepares in steps, such as `makeSearchable` before its OCR, D58).
     * zh-CN: 本文档协商出的版本不能使用 [op] 时以 `UNSUPPORTED` 加 [upgradeHint] 结束 (供分步准备的 run 操作使用, 例如 OCR 之前的 `makeSearchable`, D58).
     */
    fun requireSupported(op: String) = peer.requireSupported(op, upgradeHint)

    /**
     * `getFormFields` (contract version 2, roadmap D62): one page of the AcroForm fields; [build] adds `offset` and
     * `limit` to the request. The answer carries `items`, `hasMore` and `nextOffset`. With a version-1 plugin it ends with
     * `UNSUPPORTED` before the request is built, so the plugin receives nothing.
     * zh-CN: `getFormFields` (契约版本 2, 路线图 D62): 一页 AcroForm 字段; [build] 向请求追加 `offset` 与 `limit`. 应答带 `items`, `hasMore` 与
     * `nextOffset`. 插件为版本 1 时在构造请求之前以 `UNSUPPORTED` 结束, 插件收不到任何请求.
     */
    fun formFields(build: Bundle.() -> Unit = {}): Bundle {
        peer.requireSupported(PdfOps.FORM_FIELDS, upgradeHint)
        return answer("getFormFields") { document.getFormFields(request(build)) }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { document.asBinder().unlinkToDeath(deathRecipient, 0) }
            if (!died.get()) runCatching { document.close() }
            failOperations("the document was closed")
            runCatching { leased.bindingLease.close() }
        }
    }

    private fun onDied() {
        died.set(true)
        if (closed.compareAndSet(false, true)) {
            failOperations("PDF plugin process died")
            runCatching { leased.bindingLease.close() }
        }
    }

    private fun failOperations(reason: String) {
        val pending = operations.concurrentSnapshot()
        operations.clear()
        pending.forEach { it.failLocally(PdfErrorMapper.normalize(PdfErrorCodes.SESSION_CLOSED, reason)) }
    }

    private inline fun start(label: String, listener: PdfOperationListener, block: (IPdfProgressCallback) -> Int): PdfOperation {
        val operation = PdfOperation(listener)
        operations.add(operation)
        operation.onEnd { operations.remove(operation) }
        try {
            val id = call(label) { block(operation.callback) }
            operation.started(id) { opId -> plugin.cancel(opId) }
        } catch (t: Throwable) {
            operations.remove(operation)
            throw t
        }
        // Closed or died while the call ran: the late operation ends as SESSION_CLOSED too. zh-CN: 调用期间被关闭或死亡: 迟到的操作同样以 SESSION_CLOSED 结束.
        if (closed.get()) failOperations(if (died.get()) "PDF plugin process died" else "the document was closed")
        return operation
    }

    private inline fun answer(label: String, phase: PdfErrorMapper.Phase = PdfErrorMapper.Phase.CALL, block: () -> Bundle?): Bundle =
        call(label, phase) { PdfBundles.answer(block(), label) }

    private inline fun <T> call(label: String, phase: PdfErrorMapper.Phase = PdfErrorMapper.Phase.CALL, block: () -> T): T {
        if (closed.get()) {
            val reason = if (died.get()) "PDF plugin process died" else "the document is closed"
            throw PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "$label: $reason")
        }
        return try {
            block()
        } catch (e: PdfPluginException) {
            throw e
        } catch (t: Throwable) {
            throw PdfPluginException(PdfErrorMapper.fromThrowable(t, phase), t)
        }
    }
}

/**
 * Receives the events of one viewer session on a Binder thread. zh-CN: 在 Binder 线程上接收一个查看器会话的事件.
 */
interface PdfViewerSink {
    /** The viewer shows [page] of [pageCount] (1-based). zh-CN: 查看器显示第 [page] 页, 共 [pageCount] 页 (从 1 计). */
    fun onPage(page: Int, pageCount: Int)

    /** The session ended; delivered once (a `PdfContract.REASON_*` name or a host reason of [PdfViewerClient]). zh-CN: 会话结束; 只投递一次. */
    fun onClosed(reason: String)
}

/** The viewer session's state as `IPdfViewerSession.getState` answers it. zh-CN: `IPdfViewerSession.getState` 返回的会话状态. */
data class PdfViewerState(val token: String?, val page: Int, val pageCount: Int, val zoom: Float?, val visible: Boolean)

/**
 * Token check and once-only close of one viewer session (protocol "Viewer Sessions"): events of another token are
 * dropped, every event after the close is dropped, and only the first close reason passes. Pure so the JVM tests
 * cover it.
 * zh-CN: 一个查看器会话的令牌检查与只关闭一次 (协议 "Viewer Sessions" 一节): 丢弃其他令牌的事件与关闭之后的全部事件, 只有第一个关闭原因能通过. 纯逻辑, 便于
 * JVM 测试覆盖.
 */
class PdfViewerGate {

    @Volatile
    private var token: String? = null
    private val closed = AtomicBoolean(false)

    val isClosed: Boolean get() = closed.get()

    /** Binds the gate to the session token once `openViewer` answered. zh-CN: `openViewer` 应答后把闸门绑定到会话令牌. */
    fun bind(sessionToken: String) {
        require(sessionToken.isNotBlank()) { "blank viewer token" }
        token = sessionToken
    }

    /** Whether an event of [eventToken] reaches the sink. zh-CN: [eventToken] 的事件是否投递给接收方. */
    fun accepts(eventToken: String?): Boolean {
        val expected = token ?: return false
        return !closed.get() && eventToken == expected
    }

    /** True for the first close only. zh-CN: 只有第一次关闭返回 true. */
    fun close(): Boolean = closed.compareAndSet(false, true)
}

/**
 * The `IPdfViewerCallback` of one session: page events pass the [gate] to the sink; a close by the plugin ends the
 * [PdfViewerClient] once it is attached (a close that arrives between the token check and [attach] is kept and
 * delivered by [attach]).
 * zh-CN: 一个会话的 `IPdfViewerCallback`: 翻页事件经 [gate] 投递给接收方; 插件关闭会话时, 在 [PdfViewerClient] 挂接后结束它 (在令牌检查与 [attach] 之间
 * 到达的关闭会被保留, 由 [attach] 投递).
 */
internal class PdfViewerCallbackBinder(private val gate: PdfViewerGate, private val sink: PdfViewerSink) : IPdfViewerCallback.Stub() {

    private val lock = Any()
    private var client: PdfViewerClient? = null
    private var pendingReason: String? = null

    fun attach(viewer: PdfViewerClient) {
        val pending = synchronized(lock) {
            client = viewer
            pendingReason.also { pendingReason = null }
        }
        pending?.let { viewer.closedByPlugin(it) }
    }

    override fun onPage(token: String?, event: Bundle?) {
        if (!gate.accepts(token) || event == null) return
        runCatching { sink.onPage(event.getInt(PdfContract.KEY_PAGE), event.getInt(PdfContract.KEY_PAGE_COUNT)) }
    }

    override fun onClosed(token: String?, reason: String?) {
        if (!gate.accepts(token)) return
        val known = reason?.takeIf { it in PdfContract.REASONS } ?: PdfContract.REASON_CLOSED
        val target = synchronized(lock) {
            client ?: run {
                pendingReason = known
                null
            }
        }
        target?.closedByPlugin(known)
    }
}

/**
 * The dedicated binding lease of one `run` operation (protocol "Run operations"): held until the operation ends; a death
 * of the plugin process ends the operation with `SESSION_CLOSED`.
 * zh-CN: 一次 `run` 操作的专用绑定租约 (协议 "Run operations" 一节): 持有到操作结束; 插件进程死亡时以 `SESSION_CLOSED` 结束该操作.
 */
internal class PdfRunBinding(
    private val leased: AidlPluginHost.LeasedCall<PdfOpened<Int>>,
    private val operation: PdfOperation,
) {

    private val released = AtomicBoolean(false)
    private val deathRecipient = IBinder.DeathRecipient {
        operation.failLocally(PdfErrorMapper.normalize(PdfErrorCodes.SESSION_CLOSED, "PDF plugin process died"))
    }

    fun start(): PdfOperation {
        val plugin = leased.value.plugin
        try {
            operation.started(leased.value.value) { opId -> plugin.cancel(opId) }
        } catch (t: Throwable) {
            release()
            throw t
        }
        try {
            plugin.asBinder().linkToDeath(deathRecipient, 0)
        } catch (e: RemoteException) {
            operation.failLocally(PdfErrorMapper.normalize(PdfErrorCodes.SESSION_CLOSED, "PDF plugin process died"))
        }
        operation.onEnd { release() }
        return operation
    }

    private fun release() {
        if (!released.compareAndSet(false, true)) return
        runCatching { leased.value.plugin.asBinder().unlinkToDeath(deathRecipient, 0) }
        runCatching { leased.bindingLease.close() }
    }
}

/**
 * `IPdfViewerSession` held on a dedicated binding lease with its event gate (3-Paper PDF roadmap P1.2, D21, D23):
 * [close] with `finish = false` only disconnects the events and leaves the viewer open for the user; with
 * `finish = true` the viewer Activity is finished too. A death of the plugin process delivers one [REASON_ERROR];
 * a close by the plugin (`closed`, `replaced`, `timeout`, `finished`) releases the lease.
 * zh-CN: 持有专用绑定租约与事件闸门的 `IPdfViewerSession` (3-Paper PDF 路线图 P1.2, D21, D23): `finish = false` 的 [close] 只断开事件, 查看器留给用户;
 * `finish = true` 同时结束查看器 Activity. 插件进程死亡时投递一次 [REASON_ERROR]; 插件关闭会话 (`closed`, `replaced`, `timeout`, `finished`) 时释放租约.
 */
class PdfViewerClient internal constructor(
    private val leased: AidlPluginHost.LeasedCall<PdfOpened<IPdfViewerSession>>,
    private val gate: PdfViewerGate,
    private val sink: PdfViewerSink,
    val token: String,
    val peer: PdfPeer = PdfPeer.BASELINE,
) : Closeable {

    private val died = AtomicBoolean(false)
    private val deathRecipient = IBinder.DeathRecipient { onDied() }

    private val session: IPdfViewerSession get() = leased.value.value

    val isClosed: Boolean get() = gate.isClosed

    init {
        try {
            session.asBinder().linkToDeath(deathRecipient, 0)
        } catch (e: RemoteException) {
            onDied()
        }
    }

    fun state(): PdfViewerState = call("getState") { decodeState(PdfBundles.answer(session.state, "getState")) }

    fun goTo(page: Int) = call("goTo") { session.goTo(page) }

    /** Ends the session; with [finish] the viewer Activity is finished too (D23). zh-CN: 结束会话; [finish] 为 true 时同时结束查看器 Activity (D23). */
    fun close(finish: Boolean) {
        if (gate.isClosed) return
        if (!died.get()) runCatching { session.close(finish) }
        end(if (finish) PdfContract.REASON_FINISHED else REASON_HOST)
    }

    override fun close() = close(finish = false)

    /** The plugin closed the session (callback). zh-CN: 插件关闭了会话 (回调). */
    internal fun closedByPlugin(reason: String) = end(reason)

    private fun onDied() {
        died.set(true)
        end(REASON_ERROR)
    }

    private fun end(reason: String) {
        if (!gate.close()) return
        runCatching { session.asBinder().unlinkToDeath(deathRecipient, 0) }
        runCatching { leased.bindingLease.close() }
        runCatching { sink.onClosed(reason) }
    }

    private inline fun <T> call(label: String, block: () -> T): T {
        if (gate.isClosed) {
            val reason = if (died.get()) "PDF plugin process died" else "the viewer session is closed"
            throw PdfErrorMapper.failure(PdfErrorCodes.SESSION_CLOSED, "$label: $reason")
        }
        return try {
            block()
        } catch (e: PdfPluginException) {
            throw e
        } catch (t: Throwable) {
            throw PdfPluginException(PdfErrorMapper.fromThrowable(t, PdfErrorMapper.Phase.CALL), t)
        }
    }

    companion object {
        /** Host-side reason: the script closed the session without finishing the viewer. zh-CN: 宿主端原因: 脚本结束会话但未关闭查看器. */
        const val REASON_HOST = "host"

        /** Host-side reason: the plugin process died. zh-CN: 宿主端原因: 插件进程死亡. */
        const val REASON_ERROR = "error"

        internal fun decodeState(answer: Bundle): PdfViewerState = PdfViewerState(
            token = answer.getString(PdfContract.KEY_TOKEN),
            page = answer.getInt(PdfContract.KEY_PAGE),
            pageCount = answer.getInt(PdfContract.KEY_PAGE_COUNT),
            zoom = if (answer.containsKey(PdfContract.KEY_ZOOM)) answer.getFloat(PdfContract.KEY_ZOOM) else null,
            visible = answer.getBoolean(PdfContract.KEY_VISIBLE),
        )
    }
}
