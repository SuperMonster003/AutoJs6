package org.autojs.autojs.core.plugin.xlsx

import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.plugin.xlsx.api.IXlsxPlugin
import org.autojs.plugin.xlsx.api.IXlsxViewerSession
import org.autojs.plugin.xlsx.api.IXlsxWorkbook
import org.autojs.plugin.xlsx.api.IXlsxWriter
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * What a leased opener call returned: the plugin proxy of the dedicated binding plus the handle (or operation id) it opened.
 * zh-CN: 租约内打开调用的结果: 专用绑定的插件代理, 以及打开的句柄 (或操作 id).
 */
internal class XlsxBound<V>(val plugin: IXlsxPlugin, val value: V)

/**
 * Shared lifecycle of the XLSX handles (3-Tally Sheet roadmap P1.2): the client owns the dedicated binding lease of the plugin
 * service and releases it once, when the script closes the handle, when the registry closes it at script exit or when the
 * plugin process dies. Closing ends the running operations of the handle with `CANCELLED`, the death of the plugin with
 * `SESSION_CLOSED`; later calls fail with `SESSION_CLOSED` without reaching the plugin. Subclasses call [linkToDeath] at the end
 * of their own initializer.
 * zh-CN: XLSX 句柄的公共生命周期 (3-Tally Sheet 路线图 P1.2): 客户端持有插件服务的专用绑定租约, 并在脚本关闭句柄, 注册表在脚本退出时关闭句柄,
 * 或插件进程死亡时释放一次. 关闭以 `CANCELLED` 结束句柄上正在运行的操作, 插件死亡以 `SESSION_CLOSED` 结束; 之后的调用不经插件即以 `SESSION_CLOSED` 失败.
 * 子类在自身初始化块末尾调用 [linkToDeath].
 */
abstract class XlsxRemoteClient<T : IInterface> internal constructor(
    protected val plugin: IXlsxPlugin,
    protected val remote: T,
    private val bindingLease: ServiceBindingLease,
    /** What the host agreed with the plugin; every request carries its version. zh-CN: 宿主与插件的约定; 每个请求都带其版本. */
    val peer: XlsxPeer,
    /** The package of the plugin that serves this handle. zh-CN: 为该句柄服务的插件包名. */
    val packageName: String,
    protected val noun: String,
) : XlsxTrackedHandle {

    private val closed = AtomicBoolean(false)
    private val died = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val releasedListener = AtomicReference<(() -> Unit)?>(null)
    private val deathRecipient = IBinder.DeathRecipient { onDied() }
    private val operations: MutableSet<XlsxOperationRelay> = ConcurrentHashMap.newKeySet()

    protected val version: Int get() = peer.contractVersion

    val isClosed: Boolean get() = closed.get()

    /** Whether the plugin process died while the handle was open. zh-CN: 句柄打开期间插件进程是否已死亡. */
    val hasDied: Boolean get() = died.get()

    /** Running operations of this handle. zh-CN: 该句柄上正在运行的操作数. */
    val runningOperations: Int get() = operations.size

    protected fun linkToDeath() {
        try {
            remote.asBinder().linkToDeath(deathRecipient, 0)
        } catch (e: RemoteException) {
            onDied()
        }
    }

    override fun setOnReleased(listener: (() -> Unit)?) {
        releasedListener.set(listener)
        if (released.get()) fireReleased()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { remote.asBinder().unlinkToDeath(deathRecipient, 0) }
        if (!died.get()) runCatching { closeRemote() }
        failOperations(XlsxErrorMapper.normalize(XlsxErrorCodes.CANCELLED, "the $noun was closed"))
        runCatching { bindingLease.close() }
        runCatching { onClosedLocally(died = false) }
        released.set(true)
        fireReleased()
    }

    private fun onDied() {
        died.set(true)
        if (!closed.compareAndSet(false, true)) return
        failOperations(XlsxErrorMapper.normalize(XlsxErrorCodes.SESSION_CLOSED, "XLSX plugin process died"))
        runCatching { bindingLease.close() }
        runCatching { onClosedLocally(died = true) }
        released.set(true)
        fireReleased()
    }

    /** Releases the remote side when the script closes the handle. zh-CN: 脚本关闭句柄时释放远端. */
    protected abstract fun closeRemote()

    /** Local cleanup after the handle closed or the plugin died. zh-CN: 句柄关闭或插件死亡之后的本地清理. */
    protected open fun onClosedLocally(died: Boolean) {}

    private fun fireReleased() {
        releasedListener.getAndSet(null)?.let { runCatching { it() } }
    }

    private fun failOperations(error: XlsxError) {
        // Direct iteration of the concurrent set (AGENTS C35 / C36); failing a relay removes it.
        // zh-CN: 直接遍历并发集合 (AGENTS C35 / C36); 使中转失败会将其移除.
        for (relay in operations) relay.fail(error)
        operations.clear()
    }

    /** Tracks [relay] until it finishes. zh-CN: 跟踪 [relay] 直到其结束. */
    internal fun track(relay: XlsxOperationRelay) {
        operations += relay
        relay.whenFinished { operations.remove(relay) }
        if (closed.get()) relay.fail(XlsxErrorMapper.normalize(XlsxErrorCodes.SESSION_CLOSED, "the $noun is closed"))
    }

    /**
     * Runs one call of the contract; failures carry the contract codes.
     * zh-CN: 执行一次契约调用; 失败携带契约错误码.
     */
    protected fun <R> call(method: String, phase: XlsxErrorMapper.Phase = XlsxErrorMapper.Phase.CALL, block: () -> R): R {
        if (closed.get()) throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the $noun is closed ($method)")
        return try {
            block()
        } catch (e: XlsxPluginException) {
            throw e
        } catch (t: Throwable) {
            throw XlsxPluginException(XlsxErrorMapper.fromThrowable(t, phase), t)
        }
    }

    /** A call answering with a Bundle of the contract. zh-CN: 以契约 Bundle 应答的调用. */
    protected fun answer(method: String, request: Bundle, block: (Bundle) -> Bundle?): Bundle = call(method) {
        XlsxBundles.answer(block(XlsxBundles.stamp(request, version)), method)
    }

    /**
     * Starts an operation reporting to [relay]: the relay is tracked until it finishes and detached when the start fails.
     * zh-CN: 启动向 [relay] 报告的操作: 中转被跟踪直到结束, 启动失败时解除.
     */
    protected fun startOperation(method: String, relay: XlsxOperationRelay, start: () -> Long): Long {
        track(relay)
        return try {
            call(method) { XlsxBundles.operationId(start(), method) }
        } catch (t: Throwable) {
            relay.detach()
            throw t
        }
    }

    /**
     * Throws `UNSUPPORTED` unless the peer serves the contract 2 script [method] ([XlsxNeeds.forMethod], roadmap D243); called
     * before the remote call, since a contract 1 plugin answers an unknown transaction code with an empty reply.
     * zh-CN: 对端不支持契约 2 的脚本方法 [method] 时抛出 `UNSUPPORTED` ([XlsxNeeds.forMethod], 路线图 D243); 在远程调用之前调用, 因为契约 1 的插件对未知事务码
     * 返回空回复.
     */
    protected fun requireMethod(method: String) {
        XlsxPeerGate.check(peer, XlsxNeeds.forMethod(method))
    }

    /** Cancels an operation of this handle; never throws. zh-CN: 取消该句柄的一个操作; 不会抛出. */
    fun cancel(opId: Long) {
        if (opId > 0L) runCatching { plugin.cancel(opId) }
    }
}

/**
 * One page of `readRows`: the decoded rows plus the paging keys of the answer.
 * zh-CN: `readRows` 的一页: 解码后的行与应答中的分页键.
 */
class XlsxRowPage(
    val rows: Any,
    val rowCount: Int,
    val chunkIndex: Int,
    val rowStart: Int,
    val hasMore: Boolean,
    val nextRow: Int,
)

/**
 * An open (or created) workbook of the plugin.
 * zh-CN: 插件中已打开 (或新建) 的工作簿.
 */
class XlsxWorkbookClient internal constructor(
    plugin: IXlsxPlugin,
    workbook: IXlsxWorkbook,
    bindingLease: ServiceBindingLease,
    peer: XlsxPeer,
    packageName: String,
    private val carrier: RowChunkCarrier,
) : XlsxRemoteClient<IXlsxWorkbook>(plugin, workbook, bindingLease, peer, packageName, "workbook") {

    init {
        linkToDeath()
    }

    /** The `info` document. zh-CN: `info` 文档. */
    fun info(): String = call("getInfo") {
        XlsxBundles.document(XlsxBundles.answer(remote.info, "getInfo"), XlsxContract.KEY_INFO, "getInfo")
    }

    /** The `sheetInfo` document of the sheet the request names. zh-CN: 请求所指工作表的 `sheetInfo` 文档. */
    fun sheetInfo(request: Bundle): String =
        XlsxBundles.document(answer("getSheetInfo", request) { remote.getSheetInfo(it) }, XlsxContract.KEY_SHEET_INFO, "getSheetInfo")

    /**
     * One chunk of rows; the caller repeats the request from [XlsxRowPage.nextRow] while [XlsxRowPage.hasMore].
     * zh-CN: 一个行块; [XlsxRowPage.hasMore] 为 true 时调用方从 [XlsxRowPage.nextRow] 起重复请求.
     */
    fun readRows(request: Bundle, factory: RowValueFactory): XlsxRowPage = call("readRows", XlsxErrorMapper.Phase.TRANSFER) {
        XlsxBundles.stamp(request, version)
        request.putBoolean(XlsxContract.KEY_SHARED_MEMORY, carrier.useSharedMemory(peer))
        carrier.fallbackOutput().use { fallback ->
            val raw = remote.readRows(request, fallback)
            try {
                val answer = XlsxBundles.answer(raw, "readRows")
                val decoded = carrier.readAnswer(answer, fallback, factory)
                XlsxRowPage(
                    rows = decoded.rows,
                    rowCount = decoded.rowCount,
                    chunkIndex = answer.getInt(XlsxContract.KEY_CHUNK_INDEX),
                    rowStart = answer.getInt(XlsxContract.KEY_ROW_START),
                    hasMore = answer.getBoolean(XlsxContract.KEY_HAS_MORE),
                    nextRow = answer.getInt(XlsxContract.KEY_NEXT_ROW),
                )
            } finally {
                RowChunkCarrier.release(raw)
            }
        }
    }

    /**
     * Starts a row stream; [relay] receives the chunks, the consumer acknowledges each through [ackRows].
     * zh-CN: 启动行流; [relay] 接收行块, 消费方逐块经 [ackRows] 确认.
     */
    fun streamRows(request: Bundle, relay: XlsxRowRelay): Long = startOperation("streamRows", relay) {
        XlsxBundles.stamp(request, version)
        request.putBoolean(XlsxContract.KEY_SHARED_MEMORY, carrier.useSharedMemory(peer))
        remote.streamRows(request, relay)
    }

    /** Acknowledges a streamed chunk; never throws. zh-CN: 确认一个流式行块; 不会抛出. */
    fun ackRows(opId: Long, chunkIndex: Int) {
        if (!isClosed) runCatching { remote.ackRows(opId, chunkIndex) }
    }

    /** The JSON of one cell value (or `CellDetail` with `cells`). zh-CN: 单元格值 (带 `cells` 时为 `CellDetail`) 的 JSON. */
    fun getCell(request: Bundle): String =
        XlsxBundles.document(answer("getCell", request) { remote.getCell(it) }, XlsxContract.KEY_VALUE, "getCell")

    fun find(request: Bundle): Bundle = answer("find", request) { remote.find(it) }

    /**
     * Writes one chunk starting at sheet row [rowStart]; larger arrays go through several calls.
     * zh-CN: 从工作表第 [rowStart] 行起写入一个行块; 更大的数组分多次调用.
     */
    fun writeRows(request: Bundle, chunk: RowChunk, rowStart: Int): Bundle = call("writeRows", XlsxErrorMapper.Phase.TRANSFER) {
        XlsxBundles.stamp(request, version)
        carrier.outgoing(chunk, request, carrier.useSharedMemory(peer), rowStart).use { outgoing ->
            XlsxBundles.answer(remote.writeRows(request, outgoing.descriptor), "writeRows")
        }
    }

    fun setCells(request: Bundle): Bundle = answer("setCells", request) { remote.setCells(it) }

    fun setStyles(request: Bundle): Bundle = answer("setStyles", request) { remote.setStyles(it) }

    fun setSheetProps(request: Bundle): Bundle = answer("setSheetProps", request) { remote.setSheetProps(it) }

    /** Adds an image; [image] is closed after the call. zh-CN: 添加图片; 调用后关闭 [image]. */
    fun addImage(request: Bundle, image: ParcelFileDescriptor): Bundle = image.use {
        answer("addImage", request) { remote.addImage(it, image) }
    }

    fun addRule(request: Bundle): Bundle = answer("addRule", request) { remote.addRule(it) }

    fun getRules(request: Bundle): Bundle = answer("getRules", request) { remote.getRules(it) }

    fun clearRules(request: Bundle): Bundle = answer("clearRules", request) { remote.clearRules(it) }

    fun sheetOps(request: Bundle): Bundle = answer("sheetOps", request) { remote.sheetOps(it) }

    fun rowColumnOps(request: Bundle): Bundle = answer("rowColumnOps", request) { remote.rowColumnOps(it) }

    fun recalc(request: Bundle): Bundle = answer("recalc", request) { remote.recalc(it) }

    /** `plan` and `planId` of a split; the host creates one output per plan entry. zh-CN: 拆分的 `plan` 与 `planId`; 宿主按计划逐项创建输出. */
    fun planSplit(request: Bundle): Bundle = answer("planSplit", request) { remote.planSplit(it) }

    /** Splits along the plan of `planId`; [outputs] are closed after the call. zh-CN: 按 `planId` 的计划拆分; 调用后关闭 [outputs]. */
    fun split(request: Bundle, outputs: Array<ParcelFileDescriptor>, relay: XlsxProgressRelay): Long = try {
        startOperation("split", relay) { remote.split(XlsxBundles.stamp(request, version), outputs, relay) }
    } finally {
        outputs.forEach { runCatching { it.close() } }
    }

    /** Saves to [output], which is closed after the call. zh-CN: 保存到 [output], 调用后关闭它. */
    fun save(request: Bundle, output: ParcelFileDescriptor, relay: XlsxProgressRelay): Long = output.use {
        startOperation("save", relay) { remote.save(XlsxBundles.stamp(request, version), output, relay) }
    }

    /** Adds the chart of `chart` to a sheet (contract 2, `charts`); answers `index` and `name`. zh-CN: 向工作表添加 `chart` 图表 (契约 2, `charts`); 应答 `index` 与 `name`. */
    fun addChart(request: Bundle): Bundle {
        requireMethod("Sheet.addChart")
        return answer("addChart", request) { remote.addChart(it) }
    }

    /** `charts`: the ChartInfo documents of a sheet (contract 2). zh-CN: `charts`: 工作表的 ChartInfo 文档 (契约 2). */
    fun getCharts(request: Bundle): Bundle {
        requireMethod("Sheet.charts")
        return answer("getCharts", request) { remote.getCharts(it) }
    }

    /** Removes the chart `index` of a sheet (contract 2). zh-CN: 删除工作表的第 `index` 个图表 (契约 2). */
    fun removeChart(request: Bundle): Bundle {
        requireMethod("Sheet.removeChart")
        return answer("removeChart", request) { remote.removeChart(it) }
    }

    /** Overlays `chart` on the chart `index` of a sheet (contract 2). zh-CN: 以 `chart` 覆盖工作表第 `index` 个图表的键 (契约 2). */
    fun updateChart(request: Bundle): Bundle {
        requireMethod("Sheet.updateChart")
        return answer("updateChart", request) { remote.updateChart(it) }
    }

    /** `renderPlan` and `planId` of a render of the current state (contract 2). zh-CN: 渲染当前状态的 `renderPlan` 与 `planId` (契约 2). */
    fun planRenderImage(request: Bundle): Bundle {
        requireMethod("Sheet.renderImage")
        return answer("planRenderImage", request) { remote.planRenderImage(it) }
    }

    /**
     * Renders the current state into [outputs] (one, or one per plan entry), which are closed after the call (contract 2).
     * zh-CN: 把当前状态渲染到 [outputs] (一个, 或按计划每项一个), 调用后关闭它们 (契约 2).
     */
    fun renderImage(request: Bundle, outputs: Array<ParcelFileDescriptor>, relay: XlsxProgressRelay): Long = try {
        requireMethod("Sheet.renderImage")
        startOperation("renderImage", relay) { remote.renderImage(XlsxBundles.stamp(request, version), outputs, relay) }
    } finally {
        outputs.forEach { runCatching { it.close() } }
    }

    override fun closeRemote() {
        remote.close()
    }
}

/**
 * A streaming writer of the plugin: [finish] (the writer `close`) completes the file and closes the handle when it ends;
 * closing the handle before discards the output (`abort`), closing it while finishing cancels the operation.
 * zh-CN: 插件的流式写入器: [finish] (写入器的 `close`) 完成文件, 结束后关闭句柄; 在此之前关闭句柄会丢弃输出 (`abort`), 完成过程中关闭句柄会取消该操作.
 */
class XlsxWriterClient internal constructor(
    plugin: IXlsxPlugin,
    writer: IXlsxWriter,
    bindingLease: ServiceBindingLease,
    peer: XlsxPeer,
    packageName: String,
    private val carrier: RowChunkCarrier,
) : XlsxRemoteClient<IXlsxWriter>(plugin, writer, bindingLease, peer, packageName, "writer") {

    private val finishRelay = AtomicReference<XlsxProgressRelay?>(null)
    private val finishOperation = AtomicLong(0L)

    init {
        linkToDeath()
    }

    fun addSheet(options: Bundle): Bundle = answer("addSheet", options) { remote.addSheet(it) }

    /** Adds the chart of `chart` to the current sheet (contract 2, `writerCharts`). zh-CN: 向当前工作表添加 `chart` 图表 (契约 2, `writerCharts`). */
    fun addChart(request: Bundle): Bundle {
        requireMethod("Writer.addChart")
        return answer("addChart", request) { remote.addChart(it) }
    }

    /** Appends one chunk to the current sheet; the answer carries `rowCount`. zh-CN: 向当前工作表追加一个行块; 应答带 `rowCount`. */
    fun addRows(request: Bundle, chunk: RowChunk): Bundle = call("addRows", XlsxErrorMapper.Phase.TRANSFER) {
        XlsxBundles.stamp(request, version)
        carrier.outgoing(chunk, request, carrier.useSharedMemory(peer)).use { outgoing ->
            XlsxBundles.answer(remote.addRows(request, outgoing.descriptor), "addRows")
        }
    }

    /**
     * Completes the file; [relay] receives the `result`. At most one finish runs; a finish that failed to start may be repeated.
     * zh-CN: 完成文件; [relay] 接收 `result`. 至多运行一次完成; 启动失败的完成可以重试.
     */
    fun finish(request: Bundle, relay: XlsxProgressRelay): Long {
        if (!finishRelay.compareAndSet(null, relay)) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the writer is already finishing")
        }
        val id = try {
            startOperation("close", relay) { remote.close(XlsxBundles.stamp(request, version), relay) }
        } catch (t: Throwable) {
            finishRelay.compareAndSet(relay, null)
            throw t
        }
        finishOperation.set(id)
        relay.whenFinished { close() }
        return id
    }

    override fun closeRemote() {
        val relay = finishRelay.get()
        val operation = finishOperation.get()
        when {
            relay == null || operation == 0L -> remote.abort()
            !relay.isFinished -> plugin.cancel(operation)
        }
    }
}

/**
 * One viewer session (two-step launch, D32): [relay] carries its events. Closing without `finish` (the default, also at script
 * exit) only detaches the host and leaves the viewer open; [close] with `finish` also ends the Activity and reports `finished`.
 * zh-CN: 一个查看器会话 (两步启动, D32): [relay] 承载其事件. 不带 `finish` 关闭 (默认, 脚本退出时亦然) 只解除宿主关联, 查看器保持打开;
 * 带 `finish` 的 [close] 同时结束 Activity 并报告 `finished`.
 */
class XlsxViewerClient internal constructor(
    plugin: IXlsxPlugin,
    session: IXlsxViewerSession,
    bindingLease: ServiceBindingLease,
    peer: XlsxPeer,
    packageName: String,
    val relay: XlsxViewerRelay,
    private val carrier: RowChunkCarrier,
) : XlsxRemoteClient<IXlsxViewerSession>(plugin, session, bindingLease, peer, packageName, "viewer session") {

    private val finishOnClose = AtomicBoolean(false)

    /** The session token, known after `getState`. zh-CN: 会话令牌, `getState` 之后可知. */
    @Volatile
    var token: String? = null
        internal set

    init {
        linkToDeath()
        relay.whenFinished { close() }
    }

    /** `token`, `visible`, `sheet`, `row`, `col`, `rows` and `cols`. zh-CN: `token`, `visible`, `sheet`, `row`, `col`, `rows` 与 `cols`. */
    fun state(): Bundle = call("getState") { XlsxBundles.answer(remote.state, "getState") }

    /**
     * The token a new `xlsx.view` of the script may take over (roadmap appendix D Q36 (b), D114): this session's while it is
     * open, the plugin reports `viewerReplace` and the viewer shows it, else null.
     * zh-CN: 脚本新的 `xlsx.view` 可接管的令牌 (路线图附录 D Q36 (b), D114): 本会话未关闭, 插件声明 `viewerReplace` 且查看器正显示它时为本会话的令牌, 否则为 null.
     */
    fun replaceToken(): String? = XlsxViewerLauncher.replaceToken(peer.supports(XlsxContract.FEATURE_VIEWER_REPLACE), token.takeUnless { isClosed }) {
        state().getBoolean(XlsxContract.KEY_VISIBLE, false)
    }

    /** Replaces the content with a workbook; [source] is closed after the call. zh-CN: 以工作簿替换内容; 调用后关闭 [source]. */
    fun update(request: Bundle, source: ParcelFileDescriptor): Bundle = source.use {
        call("update", XlsxErrorMapper.Phase.TRANSFER) {
            XlsxBundles.stamp(request, version)
            request.putString(XlsxContract.KEY_SOURCE_KIND, XlsxContract.SOURCE_FILE)
            XlsxBundles.answer(remote.update(request, source), "update")
        }
    }

    /** Sends one chunk of rows: chunk 0 replaces the content, later chunks append. zh-CN: 发送一个行块: 第 0 块替换内容, 之后的块追加. */
    fun updateRows(request: Bundle, chunk: RowChunk): Bundle = call("update", XlsxErrorMapper.Phase.TRANSFER) {
        XlsxBundles.stamp(request, version)
        request.putString(XlsxContract.KEY_SOURCE_KIND, XlsxContract.SOURCE_ROWS)
        carrier.outgoing(chunk, request, carrier.useSharedMemory(peer)).use { outgoing ->
            XlsxBundles.answer(remote.update(request, outgoing.descriptor), "update")
        }
    }

    fun select(request: Bundle) {
        call("select") { remote.select(XlsxBundles.stamp(request, version)) }
    }

    /** Closes the session; [finish] also ends the viewer Activity. zh-CN: 关闭会话; [finish] 同时结束查看器 Activity. */
    fun close(finish: Boolean) {
        if (finish) finishOnClose.set(true)
        close()
    }

    override fun closeRemote() {
        // The plugin already ended a session that reported onClosed. zh-CN: 已报告 onClosed 的会话已由插件结束.
        if (!relay.isFinished) remote.close(XlsxBundles.closeOptions(version, finishOnClose.get()))
    }

    override fun onClosedLocally(died: Boolean) {
        when {
            died -> relay.closeLocally(XlsxContract.REASON_CLOSED)
            finishOnClose.get() -> relay.closeLocally(XlsxContract.REASON_FINISHED)
            else -> relay.detach()
        }
    }
}

/**
 * One `run` operation (convert, merge, dedupe, encrypt, decrypt, csvRecode, sniff, recalc): closing it before the end cancels
 * the operation; the handle closes itself once the operation ended.
 * zh-CN: 一个 `run` 操作 (convert, merge, dedupe, encrypt, decrypt, csvRecode, sniff, recalc): 结束前关闭会取消该操作; 操作结束后句柄自行关闭.
 */
class XlsxOperationClient internal constructor(
    plugin: IXlsxPlugin,
    bindingLease: ServiceBindingLease,
    peer: XlsxPeer,
    packageName: String,
    val opId: Long,
    private val relay: XlsxProgressRelay,
) : XlsxRemoteClient<IXlsxPlugin>(plugin, plugin, bindingLease, peer, packageName, "operation") {

    val isFinished: Boolean get() = relay.isFinished

    init {
        track(relay)
        linkToDeath()
        relay.whenFinished { close() }
    }

    override fun closeRemote() {
        if (!relay.isFinished) plugin.cancel(opId)
    }
}
