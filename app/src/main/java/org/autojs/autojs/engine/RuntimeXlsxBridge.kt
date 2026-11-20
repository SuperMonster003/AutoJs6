package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import com.google.gson.JsonElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.autojs.autojs.core.plugin.xlsx.PlainRowValues
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxScriptCapabilities
import org.autojs.autojs.runtime.api.xlsx.XlsxHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxOperations
import org.autojs.autojs.runtime.api.xlsx.XlsxOptions
import org.autojs.autojs.runtime.api.xlsx.XlsxProgressListener
import org.autojs.autojs.runtime.api.xlsx.XlsxRenderedImage
import org.autojs.autojs.runtime.api.xlsx.XlsxRowsCancelled
import org.autojs.autojs.runtime.api.xlsx.XlsxRowsFailure
import org.autojs.autojs.runtime.api.xlsx.XlsxRuns
import org.autojs.autojs.runtime.api.xlsx.XlsxService
import org.autojs.autojs.runtime.api.xlsx.XlsxSheetHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxValues
import org.autojs.autojs.runtime.api.xlsx.XlsxViewEvents
import org.autojs.autojs.runtime.api.xlsx.XlsxViewHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWorkbookHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWork
import org.autojs.autojs.runtime.api.xlsx.XlsxWriterHandle
import org.autojs.autojs.runtime.api.xlsx.createWorkbook
import org.autojs.autojs.runtime.api.xlsx.createWriter
import org.autojs.autojs.runtime.api.xlsx.openWorkbook
import org.autojs.autojs.runtime.api.xlsx.view
import org.autojs.autojs.runtime.api.xlsx.xlsxErrorOf
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Host side of the `xlsx` script API for the JS runtimes (3-Tally Sheet roadmap P1.4): the method tables, argument rules,
 * outputs and per-client [XlsxService] of Rhino's `xlsx` (the engine-neutral layer `runtime/api/xlsx`), shared by Node and
 * Bun through [RuntimeOperationClients]. Every call is one operation of the client; methods that report progress emit
 * `progress` events with the progress object of Rhino's `onProgress`. What differs from Rhino is only what JSON cannot
 * carry:
 * - Dates travel as `{"$d": epochMillis}` both ways (D31), in arguments, rows and results.
 * - Objects travel as references `{ id, type, ... }`: `Workbook` (`format`, `mode`), `Sheet` (`name`, `workbook`), `Writer`
 *   (`format`) and `SheetViewSession`. Their methods are the `workbook.<name>`, `sheet.<name>`, `writer.<name>` and
 *   `view.<name>` operations with the id first; the same object always answers the same id. The live properties are the
 *   `<kind>.properties` operations (`Workbook`: `format`, `mode`, `isClosed`; `Sheet`: `name`, `index`, `rows`, `cols`,
 *   `dimension`; `Writer`: `format`, `rowCount`).
 * - `sheet.eachRow(id, options?)` streams `rows` events (`{ rows, startRow }`, one per chunk) and answers the number of rows
 *   delivered; the reader waits while [EACH_ROW_PENDING_CHUNKS] chunks are undrained, and cancelling the operation stops
 *   the read (the early stop of Rhino's callback returning `false`).
 * - `view(pathOrRows, options?)` answers `{ id, type }` and then follows the viewer on its own event stream (`{ type:
 *   'select', sheet, row, col, values }`, the terminal `{ type: 'close', reason }`); `view.close` without `finish` ends the
 *   stream without a `close` event and leaves the viewer to the user, as in Rhino.
 * - A `writer.addRows` (or styled `writer.addRow`) that fails adds `acceptedRows` to its `reject` value, the rows of the call
 *   the plugin had accepted ([rejection], Q100 (a)); Rhino counts them in `rowCount` the same way. A cancelled one still
 *   answers ([reportsCancel], Q104 (b)): `resolve` when all its rows had left, otherwise a `CANCELLED` `reject` with the
 *   `acceptedRows` sent before the cancel; a chunk the plugin took is always counted.
 * - The contract version 2 methods (`fill`, `renderImage`, `sheet.renderImage`, `sheet.addChart` / `charts` /
 *   `removeChart` / `updateChart`, `writer.addChart`, 3-Tally Sheet roadmap P11.2, D312) are carried like the others. A
 *   `renderImage` without an output answers an image handle of the runtime ([registerImage], `{ id, __autojs6ImageHandle,
 *   width, height, ... }`, D355) where Rhino answers an `ImageWrapper`; it needs no capability beyond those of the method.
 * Closing the client (the script or Worker ended) closes the workbooks and writers (discarding unfinished outputs) and
 * detaches the viewers, as at Rhino's script exit. Capabilities are those of [XlsxScriptCapabilities] (Q23).
 *
 * zh-CN: JS 运行时的 `xlsx` 脚本 API 宿主侧 (3-Tally Sheet 路线图 P1.4): 方法表, 参数规则, 输出与每客户端的 [XlsxService] 同 Rhino 的 `xlsx` (与引擎无关的
 * `runtime/api/xlsx` 层), Node 与 Bun 经 [RuntimeOperationClients] 共用. 每次调用是客户端的一个操作; 会报告进度的方法发出 `progress` 事件, 携带与 Rhino
 * `onProgress` 相同的进度对象. 与 Rhino 的差别只在 JSON 无法承载的部分:
 * - 日期双向以 `{"$d": 毫秒}` 传递 (D31), 包括参数, 行与结果.
 * - 对象以引用 `{ id, type, ... }` 传递: `Workbook` (`format`, `mode`), `Sheet` (`name`, `workbook`), `Writer` (`format`) 与 `SheetViewSession`.
 *   其方法是以该 id 为首参的 `workbook.<name>`, `sheet.<name>`, `writer.<name>` 与 `view.<name>` 操作; 同一对象总是返回同一 id. 实时属性由
 *   `<种类>.properties` 操作读取 (`Workbook`: `format`, `mode`, `isClosed`; `Sheet`: `name`, `index`, `rows`, `cols`, `dimension`; `Writer`:
 *   `format`, `rowCount`).
 * - `sheet.eachRow(id, options?)` 以 `rows` 事件 (`{ rows, startRow }`, 每块一个) 流式送出行, 结果为已交付的行数; 未取走的块达到
 *   [EACH_ROW_PENDING_CHUNKS] 时读取暂停, 取消操作即停止读取 (相当于 Rhino 回调返回 `false` 的提前停止).
 * - `view(pathOrRows, options?)` 返回 `{ id, type }`, 之后在自己的事件流上跟随查看器 (`{ type: 'select', sheet, row, col, values }` 与终结的
 *   `{ type: 'close', reason }`); 不带 `finish` 的 `view.close` 结束事件流且不发 `close` 事件, 查看器留给用户, 同 Rhino.
 * - 失败的 `writer.addRows` (或带样式的 `writer.addRow`) 在 `reject` 值中加上 `acceptedRows`, 即插件已接收的本次调用的行数 ([rejection], Q100 (a));
 *   Rhino 同样把这些行计入 `rowCount`. 被取消时仍然作答 ([reportsCancel], Q104 (b)): 行已全部发出时为 `resolve`, 否则为 `CANCELLED` 的 `reject`,
 *   带取消前已发出的 `acceptedRows`; 插件已接收的行块一定计入.
 * - 契约版本 2 的方法 (`fill`, `renderImage`, `sheet.renderImage`, `sheet.addChart` / `charts` / `removeChart` / `updateChart`, `writer.addChart`,
 *   3-Tally Sheet 路线图 P11.2, D312) 与其他方法一样承载. 不给输出的 `renderImage` 返回运行时的图片句柄 ([registerImage], `{ id,
 *   __autojs6ImageHandle, width, height, ... }`, D355), Rhino 则返回 `ImageWrapper`; 除该方法本身的能力外不需要其他能力.
 * 关闭客户端 (脚本或 Worker 结束) 时关闭工作簿与写入器 (丢弃未完成的输出) 并断开查看器, 同 Rhino 的脚本退出. 能力取自 [XlsxScriptCapabilities] (Q23).
 */
internal class RuntimeXlsxBridge(
    private val context: Context,
    /**
     * Turns a rendered bitmap into an image handle of the runtime (`NodeBridgeProtocol.registerImage`), which then owns the
     * bitmap; without one (unit tests) an image answer fails with `UNSUPPORTED`.
     * zh-CN: 把渲染出的位图登记为运行时的图片句柄 (`NodeBridgeProtocol.registerImage`), 位图此后归句柄所有; 未提供时 (单元测试) 图片结果以
     * `UNSUPPORTED` 失败.
     */
    private val registerImage: (Bitmap, String) -> JSONObject = { bitmap, _ ->
        bitmap.recycle()
        throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED, "image handles are not available here")
    },
    private val resolve: (String) -> File?,
) : RuntimeOperationClients<RuntimeXlsxBridge.Session>(MODULE, ERROR_PREFIX) {

    override val operations = OPERATIONS

    override fun newSession() = Session()

    override fun errorOf(error: Throwable): Pair<String, String> = xlsxErrorOf(error).let { it.code to it.message }

    override fun rejectionOf(error: Throwable): Map<String, Any?> = rejection(error)

    /** The `Writer` sends answer after a cancel (Q104 (b)). zh-CN: `Writer` 的发送在取消后仍作答 (Q104 (b)). */
    override fun reportsCancel(method: String): Boolean = method in ROW_SENDS

    override fun stagedLimitError(message: String): Throwable = XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, message)

    /**
     * A cancelled operation releases the object it answered (a workbook closes, a writer discards its output); a cancelled
     * `view` detaches its viewer like a script exit.
     * zh-CN: 被取消的操作释放它返回的对象 (工作簿关闭, 写入器丢弃输出); 被取消的 `view` 像脚本退出一样断开查看器.
     */
    override fun onCancel(client: Client, id: String) {
        client.session.handles.remove(id)?.release()
        client.session.viewers[id]?.cancelSilently()
    }

    /** What one client owns: its [XlsxService], objects and viewers. zh-CN: 一个客户端拥有的对象: 其 [XlsxService], 对象与查看器. */
    inner class Session : Closeable {
        val service = XlsxService(context, { path -> resolve(path)?.path ?: path })
        val ops = XlsxOperations(service)
        val handles = ConcurrentHashMap<String, XlsxHandle>()
        val viewers = ConcurrentHashMap<String, Viewer>()

        override fun close() {
            viewers.values.toList().forEach { it.cancelSilently() }
            handles.clear()
            service.close()
        }
    }

    override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? {
        val values = (0 until args.length()).map { args.json(it) }
        val progress: XlsxProgressListener = { value -> if (client.pending(id) < MAX_PENDING_EVENTS) client.emit(id, EVENT_PROGRESS, encode(value)) }
        val result = when {
            method.startsWith(WORKBOOK_PREFIX) -> workbook(client.session, method.removePrefix(WORKBOOK_PREFIX), values, progress)
            method.startsWith(SHEET_PREFIX) -> sheet(client, id, method.removePrefix(SHEET_PREFIX), values, progress)
            method.startsWith(WRITER_PREFIX) -> writer(client.session, method.removePrefix(WRITER_PREFIX), values, progress)
            method.startsWith(VIEW_PREFIX) -> viewCall(client.session, method.removePrefix(VIEW_PREFIX), values)
            else -> module(client, id, method, arguments(values), progress)
        }
        return when (result) {
            is XlsxHandle -> register(client.session, id, result)
            is XlsxRenderedImage -> image(result)
            else -> encode(result)
        }
    }

    /**
     * The image handle of a `renderImage` without an output (D355); a cancelled call recycles the bitmap instead, and a full
     * image register answers `LIMIT_EXCEEDED`.
     * zh-CN: 不给输出的 `renderImage` 的图片句柄 (D355); 已取消的调用改为回收位图, 图片登记表已满时返回 `LIMIT_EXCEEDED`.
     */
    private suspend fun image(rendered: XlsxRenderedImage): JSONObject {
        try {
            currentCoroutineContext().ensureActive()
        } catch (t: Throwable) {
            rendered.bitmap.recycle()
            throw t
        }
        return try {
            registerImage(rendered.bitmap, IMAGE_SOURCE)
        } catch (t: RuntimeException) {
            if (t is XlsxPluginException || t is CancellationException) throw t
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, t.message ?: "no room for another image handle")
        }
    }

    // ------------------------------------------------------------------ module calls

    private suspend fun module(client: Client, id: String, method: String, a: List<Any?>, progress: XlsxProgressListener): Any? {
        checkArity("$MODULE.$method", a, MODULE_METHODS.getValue(method))
        val ops = client.session.ops
        val work: XlsxWork = when (method) {
            "isAvailable" -> return client.session.service.isAvailable()
            "view" -> return view(client, id, a)
            "info" -> ops.info(a[0], a.getOrNull(1))
            "sheetNames" -> ops.sheetNames(a[0], a.getOrNull(1))
            "read" -> ops.read(a[0], a.getOrNull(1))
            "readAll" -> ops.readAll(a[0], a.getOrNull(1))
            "write" -> ops.write(a[0], a[1], a.getOrNull(2), progress)
            "writeAll" -> ops.writeAll(a[0], a[1], a.getOrNull(2), progress)
            "append" -> ops.append(a[0], a[1], a.getOrNull(2), progress)
            "convert" -> ops.convert(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "toCsv" -> ops.toCsv(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "merge" -> ops.merge(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "split" -> ops.split(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "dedupe" -> ops.dedupe(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "recalc" -> ops.recalc(a[0], a.getOrNull(1), progress)
            "encrypt" -> ops.encrypt(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "decrypt" -> ops.decrypt(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            "sniff" -> {
                XlsxOptions.of(a.getOrNull(1), "sniff", emptySet())
                ops.sniff(a[0], progress)
            }
            "open" -> ops.openWorkbook(a[0], a.getOrNull(1))
            "create" -> ops.createWorkbook(a.getOrNull(0))
            "createWriter" -> ops.createWriter(a[0], a.getOrNull(1))
            "fill" -> ops.v2.fill(a[0], a[1], a[2], a.getOrNull(3), progress)
            "renderImage" -> ops.v2.renderImage(a[0], a.getOrNull(1), a.getOrNull(2), progress)
            else -> throw XlsxValues.invalid("Unknown xlsx operation: $method")
        }
        return work()
    }

    /**
     * Registers [handle] under the id of the operation [id] that answered it, or answers the id it already has; a cancel that
     * came before the registration found nothing to release, so the check after it releases a new handle.
     * zh-CN: 把 [handle] 登记在返回它的操作 [id] 之下, 或返回它已有的 id; 登记之前的取消找不到可释放的对象, 因此登记后的检查会释放新句柄.
     */
    private suspend fun register(session: Session, id: String, handle: XlsxHandle): Map<String, Any?> {
        (handle.attachment as? String)?.takeIf { session.handles[it] === handle }?.let { return referenceOf(it, handle) }
        handle.attachment = id
        session.handles[id] = handle
        try {
            currentCoroutineContext().ensureActive()
        } catch (t: Throwable) {
            if (session.handles.remove(id, handle)) handle.release()
            throw t
        }
        return referenceOf(id, handle)
    }

    // ------------------------------------------------------------------ Workbook

    private suspend fun workbook(session: Session, name: String, values: List<JsonElement?>, progress: XlsxProgressListener): Any? {
        val handle = handleOf<XlsxWorkbookHandle>(session, values, "workbook")
        val rest = arguments(values.drop(1))
        if (name == PROPERTIES) {
            checkArity("Workbook.$PROPERTIES", rest, 0..0)
            return linkedMapOf("format" to handle.format, "mode" to handle.mode, "isClosed" to handle.isClosed)
        }
        val work = handle.call(name, rest, progress)
        if (name != "close") return work()
        try {
            return work()
        } finally {
            forgetWorkbook(session, handle)
        }
    }

    /** A closed workbook and its sheets leave the session. zh-CN: 已关闭的工作簿及其工作表离开会话. */
    private fun forgetWorkbook(session: Session, workbook: XlsxWorkbookHandle) {
        session.handles.entries.removeIf { (_, handle) -> handle === workbook || (handle as? XlsxSheetHandle)?.workbook === workbook }
    }

    // ------------------------------------------------------------------ Sheet

    private suspend fun sheet(client: Client, id: String, name: String, values: List<JsonElement?>, progress: XlsxProgressListener): Any? {
        val handle = handleOf<XlsxSheetHandle>(client.session, values, "sheet")
        val rest = arguments(values.drop(1))
        return when (name) {
            PROPERTIES -> {
                checkArity("Sheet.$PROPERTIES", rest, 0..0)
                val info = handle.info()
                linkedMapOf<String, Any?>().apply {
                    XlsxSheetHandle.PROPERTIES.forEach { key -> put(key, if (key == "name") handle.name else info[key]) }
                }
            }
            EACH_ROW -> {
                checkArity("Sheet.$EACH_ROW", rest, 0..1)
                val work = handle.eachRow(rest.getOrNull(0)) { chunk -> deliverRows(client, id, chunk.decode(PlainRowValues).rows, chunk.rowStart) }
                work()
            }
            else -> handle.call(name, rest, progress)()
        }
    }

    /**
     * One chunk of `eachRow` as a `rows` event; the reader waits while [EACH_ROW_PENDING_CHUNKS] chunks are undrained, so a
     * slow script holds the plugin back instead of filling the host.
     * zh-CN: `eachRow` 的一个行块作为 `rows` 事件; 未取走的块达到 [EACH_ROW_PENDING_CHUNKS] 时读取等待, 慢脚本因此拖住插件而不是占满宿主.
     */
    private suspend fun deliverRows(client: Client, id: String, rows: Any?, startRow: Int): Boolean {
        client.emit(id, EVENT_ROWS, linkedMapOf("rows" to encode(rows), "startRow" to startRow))
        while (client.pending(id) >= EACH_ROW_PENDING_CHUNKS) delay(EACH_ROW_WAIT_MILLIS)
        return true
    }

    // ------------------------------------------------------------------ Writer

    private suspend fun writer(session: Session, name: String, values: List<JsonElement?>, progress: XlsxProgressListener): Any? {
        val handle = handleOf<XlsxWriterHandle>(session, values, "writer")
        val rest = arguments(values.drop(1))
        if (name == PROPERTIES) {
            checkArity("Writer.$PROPERTIES", rest, 0..0)
            return linkedMapOf("format" to handle.format, "rowCount" to handle.rowCount)
        }
        val work = handle.call(name, rest, progress)
        if (name != "close" && name != "abort") return work()
        try {
            return work()
        } finally {
            (handle.attachment as? String)?.let { session.handles.remove(it, handle) }
        }
    }

    // ------------------------------------------------------------------ SheetViewSession

    /** `view(pathOrRows, options?)` (D12): `{ id, type }`, then the events of [Viewer]. zh-CN: 返回 `{ id, type }`, 随后是 [Viewer] 的事件. */
    private suspend fun view(client: Client, id: String, a: List<Any?>): Any? {
        val session = client.session
        val viewer = Viewer(client, id)
        val work = session.ops.view(a[0], a.getOrNull(1), viewer)
        session.viewers[id] = viewer
        try {
            viewer.attach(work() as XlsxViewHandle)
        } catch (t: Throwable) {
            viewer.cancelSilently()
            throw t
        }
        return linkedMapOf("id" to id, "type" to TYPE_VIEW)
    }

    private suspend fun viewCall(session: Session, name: String, values: List<JsonElement?>): Any? {
        val viewId = idOf(values.firstOrNull(), "session")
        val rest = arguments(values.drop(1))
        val viewer = session.viewers[viewId]
        if (name == "close") {
            checkArity("SheetViewSession.close", rest, 0..1)
            // Idempotent, as in Rhino. zh-CN: 可重复调用, 同 Rhino.
            val handle = viewer?.handle() ?: return null
            val work = handle.call(name, rest)
            if ((rest.firstOrNull() as? Map<*, *>)?.get(FINISH) != true) {
                viewer.cancelSilently()
                return null
            }
            try {
                work()
            } catch (t: Throwable) {
                viewer.cancelSilently()
                throw t
            }
            // The plugin answers with the `close` event of reason `finished`. zh-CN: 插件随后发出原因为 `finished` 的 `close` 事件.
            return null
        }
        val handle = viewer?.handle() ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the viewer session is closed")
        return handle.call(name, rest)()
    }

    /**
     * One viewer session: the `select` and `close` events of Rhino's `SheetViewSession`, delivered to the event stream of the
     * `view` operation. A script that stops draining gets `close` with `reason` `overflow` and the viewer stays with the
     * user.
     * zh-CN: 一个查看器会话: Rhino `SheetViewSession` 的 `select` 与 `close` 事件, 投递到 `view` 操作的事件流. 脚本不再取事件时收到 `reason` 为
     * `overflow` 的 `close`, 查看器留给用户.
     */
    inner class Viewer(private val client: RuntimeOperationClients<Session>.Client, private val id: String) : XlsxViewEvents {

        private val finished = AtomicBoolean(false)
        private val bound = AtomicReference<XlsxViewHandle?>()

        fun handle(): XlsxViewHandle? = bound.get()?.takeUnless { finished.get() || it.client.isClosed }

        fun attach(handle: XlsxViewHandle) {
            bound.set(handle)
            // The viewer may have closed, or the operation been cancelled, while it was opening. zh-CN: 查看器可能在打开期间已关闭, 或操作已被取消.
            if (finished.get()) handle.release()
        }

        /** Detaches without a `close` event (script exit, cancel, a failed open, `close` without `finish`). zh-CN: 断开且不发 `close` 事件. */
        fun cancelSilently() {
            if (!finished.compareAndSet(false, true)) return
            bound.get()?.release()
            forget()
        }

        override fun onSelect(event: Map<String, Any?>) {
            if (finished.get()) return
            if (client.pending(id) >= MAX_PENDING_EVENTS) return overflow()
            send(linkedMapOf<String, Any?>("type" to EVENT_SELECT).apply { (encode(event) as Map<*, *>).forEach { (key, value) -> put(key.toString(), value) } })
        }

        override fun onClose(event: Map<String, Any?>) {
            if (!finished.compareAndSet(false, true)) return
            send(closeEvent(event["reason"]?.toString() ?: XlsxContract.REASON_CLOSED))
            forget()
        }

        private fun overflow() {
            if (!finished.compareAndSet(false, true)) return
            send(closeEvent(REASON_OVERFLOW))
            bound.get()?.release()
            forget()
        }

        private fun send(value: Map<String, Any?>) = client.emit(id, EVENT_VIEW, value)

        private fun closeEvent(reason: String) = linkedMapOf<String, Any?>("type" to EVENT_CLOSE, "reason" to reason)

        private fun forget() {
            client.session.viewers.remove(id, this)
        }
    }

    // ------------------------------------------------------------------ handles

    private inline fun <reified H : XlsxHandle> handleOf(session: Session, values: List<JsonElement?>, label: String): H {
        val id = idOf(values.firstOrNull(), label)
        return session.handles[id] as? H ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the $label is closed or belongs to another execution")
    }

    companion object {

        const val MODULE = XlsxScriptCapabilities.MODULE

        const val ERROR_PREFIX = "XLSX"

        const val WORKBOOK_PREFIX = "workbook."

        const val SHEET_PREFIX = "sheet."

        const val WRITER_PREFIX = "writer."

        const val VIEW_PREFIX = "view."

        /** The operation of the live properties of an object. zh-CN: 读取对象实时属性的操作. */
        const val PROPERTIES = "properties"

        const val EACH_ROW = "eachRow"

        const val FINISH = "finish"

        /** The progress events of an operation. zh-CN: 操作的进度事件. */
        const val EVENT_PROGRESS = "progress"

        /** The chunks of `eachRow`. zh-CN: `eachRow` 的行块. */
        const val EVENT_ROWS = "rows"

        /** The `select` and `close` events of a viewer. zh-CN: 查看器的 `select` 与 `close` 事件. */
        const val EVENT_VIEW = "event"

        const val EVENT_SELECT = "select"

        const val EVENT_CLOSE = "close"

        /** A viewer whose events were not drained. zh-CN: 事件未被取走的查看器. */
        const val REASON_OVERFLOW = "overflow"

        const val TYPE_WORKBOOK = "Workbook"

        const val TYPE_SHEET = "Sheet"

        const val TYPE_WRITER = "Writer"

        const val TYPE_VIEW = XlsxScriptCapabilities.VIEW_OBJECT

        /** `eachRow` waits while this many chunks are undrained. zh-CN: 未取走的行块达到此数时 `eachRow` 等待. */
        const val EACH_ROW_PENDING_CHUNKS = 2

        private const val EACH_ROW_WAIT_MILLIS = 10L

        /**
         * What the Bun provider declares for xlsx.control: the capabilities of every xlsx operation (reading, writing,
         * the viewer).
         * zh-CN: Bun provider 为 xlsx.control 声明的能力: 每个 xlsx 操作所需的能力 (读取, 写入, 查看器).
         */
        val BUN_PROVIDER_CAPABILITIES = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.FILES_WRITE, NodeBridgePermissionManifest.UI)

        /** The module methods with their argument counts, as in Rhino's `xlsx`. zh-CN: 模块方法及其参数个数, 同 Rhino 的 `xlsx`. */
        val MODULE_METHODS: Map<String, IntRange> = linkedMapOf(
            "isAvailable" to 0..0, "info" to 1..2, "sheetNames" to 1..2, "read" to 1..2, "readAll" to 1..2, "write" to 2..3,
            "writeAll" to 2..3, "append" to 2..3, "convert" to 1..3, "toCsv" to 1..3, "merge" to 1..3, "split" to 1..3,
            "dedupe" to 1..3, "recalc" to 1..2, "encrypt" to 1..3, "decrypt" to 1..3, "sniff" to 1..2, "open" to 1..2,
            "create" to 0..1, "createWriter" to 1..2, "view" to 1..2,
            // Contract version 2 (3-Tally Sheet roadmap P11.2, D312). zh-CN: 契约版本 2 (3-Tally Sheet 路线图 P11.2, D312).
            "fill" to 3..4, "renderImage" to 1..3,
        )

        /** The `source` of the image handles of `renderImage`. zh-CN: `renderImage` 图片句柄的 `source`. */
        const val IMAGE_SOURCE = "xlsx.renderImage"

        /** `Sheet` operations: the shared method table without `info`, plus `eachRow` and the properties. zh-CN: `Sheet` 的操作. */
        val SHEET_METHODS: List<String> = XlsxSheetHandle.METHODS.keys.filter { it !in XlsxSheetHandle.INTERNAL_METHODS } + PROPERTIES

        /** Every operation `start` accepts. zh-CN: `start` 接受的全部操作. */
        val OPERATIONS: Set<String> = linkedSetOf<String>().apply {
            addAll(MODULE_METHODS.keys)
            (XlsxWorkbookHandle.METHODS.keys + PROPERTIES).mapTo(this) { WORKBOOK_PREFIX + it }
            SHEET_METHODS.mapTo(this) { SHEET_PREFIX + it }
            (XlsxWriterHandle.METHODS.keys + PROPERTIES).mapTo(this) { WRITER_PREFIX + it }
            XlsxViewHandle.METHODS.keys.mapTo(this) { VIEW_PREFIX + it }
        }

        /**
         * The capabilities of an `xlsx` bridge request (`NodeBridgePermissionManifest`): those of [XlsxScriptCapabilities]
         * for the operation of a `start` (Q23: `files.write` for the writing methods, `ui` for the viewer); the client
         * methods need none, an unknown operation needs `files`.
         * zh-CN: `xlsx` 桥接请求所需的能力: `start` 的操作取 [XlsxScriptCapabilities] 的能力 (Q23: 写入方法另加 `files.write`, 查看器另加 `ui`); 客户端
         * 方法不需要能力, 未知操作需要 `files`.
         */
        fun capabilities(method: String, argsJson: String): List<String> {
            if (method != "start") return emptyList()
            val request = runCatching { JSONArray(argsJson) }.getOrNull()
            val operation = request?.optString(1)?.takeIf { it in OPERATIONS } ?: return listOf(NodeBridgePermissionManifest.FILES)
            return XlsxScriptCapabilities.requiredFor(scriptMethodOf(operation))
        }

        /**
         * `read` -> `xlsx.read`, `workbook.save` -> `Workbook.save`, `sheet.eachRow` -> `Sheet.eachRow`, `writer.close` ->
         * `Writer.close`, `view.update` -> `SheetViewSession.update`.
         * zh-CN: 操作名到脚本方法名.
         */
        fun scriptMethodOf(operation: String): String = when {
            operation.startsWith(WORKBOOK_PREFIX) -> TYPE_WORKBOOK + "." + operation.removePrefix(WORKBOOK_PREFIX)
            operation.startsWith(SHEET_PREFIX) -> TYPE_SHEET + "." + operation.removePrefix(SHEET_PREFIX)
            operation.startsWith(WRITER_PREFIX) -> TYPE_WRITER + "." + operation.removePrefix(WRITER_PREFIX)
            operation.startsWith(VIEW_PREFIX) -> TYPE_VIEW + "." + operation.removePrefix(VIEW_PREFIX)
            else -> "$MODULE.$operation"
        }

        /**
         * The `reject` value of [error]: `{ code, message }`, the details Rhino's `XlsxError` carries when known (`cause`,
         * `sheet`, `ref`, and `maxScale` of a render beyond the ceilings, 3-Tally Sheet roadmap Q228 (a), D427), plus
         * `acceptedRows` when a `writer.addRows` (or a styled `writer.addRow`) failed or was cancelled after the plugin
         * accepted that many of its rows (Q100 (a), D205, Q104 (b)), so that the facades put back only the others.
         * zh-CN: [error] 的 `reject` 值: `{ code, message }`, 已知时加上 Rhino 的 `XlsxError` 所带的详情 (`cause`, `sheet`, `ref`, 以及超出上限的渲染的
         * `maxScale`, 3-Tally Sheet 路线图 Q228 (a), D427); `writer.addRows` (或带样式的 `writer.addRow`) 在插件已接收其中若干行之后失败或被取消时, 另加
         * `acceptedRows` 为该行数 (Q100 (a), D205, Q104 (b)), 使门面只放回其余的行.
         */
        internal fun rejection(error: Throwable): Map<String, Any?> = xlsxErrorOf(error).let { failure ->
            linkedMapOf<String, Any?>("code" to failure.code, "message" to failure.message).apply {
                failure.cause?.let { put("cause", it) }
                failure.sheet?.let { put("sheet", it) }
                failure.ref?.let { put("ref", it) }
                failure.maxScale?.let { put("maxScale", it) }
                when (error) {
                    is XlsxRowsFailure -> put("acceptedRows", error.acceptedRows)
                    is XlsxRowsCancelled -> put("acceptedRows", error.acceptedRows)
                }
            }
        }

        /**
         * The operations that send rows of a `Writer`; they answer after a cancel ([reportsCancel], Q104 (b)).
         * zh-CN: 发送 `Writer` 行的操作; 它们在取消后仍作答 ([reportsCancel], Q104 (b)).
         */
        internal val ROW_SENDS = setOf(WRITER_PREFIX + "addRow", WRITER_PREFIX + "addRows")

        /** The reference a script receives for [handle] under [id]. zh-CN: 脚本收到的 [handle] 的引用, id 为 [id]. */
        internal fun referenceOf(id: String, handle: XlsxHandle): Map<String, Any?> = when (handle) {
            is XlsxWorkbookHandle -> linkedMapOf("id" to id, "type" to TYPE_WORKBOOK, "format" to handle.format, "mode" to handle.mode)
            is XlsxSheetHandle -> linkedMapOf("id" to id, "type" to TYPE_SHEET, "name" to handle.name, "workbook" to handle.workbook.attachment as? String)
            is XlsxWriterHandle -> linkedMapOf("id" to id, "type" to TYPE_WRITER, "format" to handle.format)
            else -> linkedMapOf("id" to id, "type" to handle.noun)
        }

        /** The id a reference carries. zh-CN: 引用携带的 id. */
        internal fun idOf(value: JsonElement?, label: String): String =
            value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString?.takeIf { it.isNotBlank() }
                ?: throw XlsxValues.invalid("'$label' must be the id of an xlsx $label reference")

        /**
         * Bridge arguments as the plain values of the shared layer (`null`, `String`, `Boolean`, `Double`, `ArrayList`,
         * `LinkedHashMap`), with `{"$d": n}` turned into dates (D31).
         * zh-CN: 把桥接参数转为共享层的普通值 (`null`, `String`, `Boolean`, `Double`, `ArrayList`, `LinkedHashMap`), `{"$d": n}` 转为日期 (D31).
         */
        internal fun arguments(values: List<JsonElement?>): List<Any?> = values.map { XlsxRuns.revive(plainOf(it)) }

        internal fun plainOf(element: JsonElement?): Any? = when {
            element == null || element.isJsonNull -> null
            element.isJsonPrimitive -> element.asJsonPrimitive.let { p ->
                when {
                    p.isBoolean -> p.asBoolean
                    p.isNumber -> p.asDouble
                    else -> p.asString
                }
            }
            element.isJsonArray -> element.asJsonArray.mapTo(ArrayList()) { plainOf(it) }
            else -> LinkedHashMap<String, Any?>().also { out -> element.asJsonObject.entrySet().forEach { (key, value) -> out[key] = plainOf(value) } }
        }

        /** A result JSON can carry: dates become `{"$d": epochMillis}` (D31). zh-CN: JSON 可承载的结果: 日期转为 `{"$d": 毫秒}` (D31). */
        internal fun encode(value: Any?): Any? = when (value) {
            is Date -> linkedMapOf(XlsxContract.FIELD_DATE to value.time)
            is Map<*, *> -> LinkedHashMap<String, Any?>().also { out -> value.forEach { (key, item) -> out[key.toString()] = encode(item) } }
            is Iterable<*> -> value.map { encode(it) }
            is Array<*> -> value.map { encode(it) }
            else -> value
        }

        internal fun checkArity(label: String, args: List<Any?>, arity: IntRange) {
            if (args.size < arity.first) throw XlsxValues.invalid("$label needs at least ${arity.first} argument(s), got ${args.size}")
            if (args.size > arity.last) throw XlsxValues.invalid("$label takes at most ${arity.last} argument(s), got ${args.size}")
        }
    }
}
