package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.xlsx.XlsxOperations
import org.autojs.autojs.runtime.api.xlsx.XlsxOptions
import org.autojs.autojs.runtime.api.xlsx.XlsxService
import org.autojs.autojs.runtime.api.xlsx.XlsxViewHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWork
import org.autojs.autojs.runtime.api.xlsx.createWorkbook
import org.autojs.autojs.runtime.api.xlsx.createWriter
import org.autojs.autojs.runtime.api.xlsx.openWorkbook
import org.autojs.autojs.runtime.api.xlsx.view

/**
 * The global `xlsx` object (3-Tally Sheet roadmap P1.3, appendix B.1): the convenience layer `info`, `sheetNames`, `read`,
 * `readAll`, `write`, `writeAll`, `append`, `convert`, `toCsv`, `merge`, `split`, `dedupe`, `recalc`, `encrypt`, `decrypt`
 * and `sniff` (each opens what it needs, answers and closes it), the object layer entries `open` / `create` -> `Workbook`,
 * `createWriter` -> `Writer` and `view` -> `SheetViewSession`, each with an `Async` form, plus `isAvailable()` and the
 * `XlsxError` constructor. Paths follow the script's working-directory rules (`files.path`); an omitted output goes to
 * `/sdcard/Documents/3-Tally Sheet/<source>-<operation>-<timestamp>.<ext>` and the result carries the real path. Argument
 * shapes are checked in `runtime/api/xlsx` (engine-neutral, shared with the Node / Bun bridge); only the Rhino conversion
 * happens here ([XlsxCalls]).
 * zh-CN: 全局 `xlsx` 对象 (3-Tally Sheet 路线图 P1.3, 附录 B.1): 便捷层 `info`, `sheetNames`, `read`, `readAll`, `write`, `writeAll`, `append`,
 * `convert`, `toCsv`, `merge`, `split`, `dedupe`, `recalc`, `encrypt`, `decrypt` 与 `sniff` (各自打开所需文件, 应答后关闭), 对象层入口
 * `open` / `create` -> `Workbook`, `createWriter` -> `Writer`, `view` -> `SheetViewSession`, 均带 `Async` 形态, 外加 `isAvailable()` 与 `XlsxError`
 * 构造器. 路径遵循脚本工作目录规则 (`files.path`); 省略输出时写到 `/sdcard/Documents/3-Tally Sheet/<源名>-<操作>-<时间戳>.<扩展名>`, 结果带实际路径.
 * 参数形态在 `runtime/api/xlsx` (与引擎无关, 与 Node / Bun 桥接共用) 检查; 这里只做 Rhino 转换 ([XlsxCalls]).
 */
internal class Xlsx(private val scriptRuntime: ScriptRuntime, val service: XlsxService) {

    private val ops = XlsxOperations(service)

    val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf(XlsxJsErrors.NAME to XlsxJsErrors.constructor(scriptRuntime))
    }

    /** One method of appendix B.1. zh-CN: 附录 B.1 中的一个方法. */
    private class Method(
        val raw: Set<Int> = emptySet(),
        val reportsProgress: Boolean = false,
        val build: (XlsxCall) -> XlsxWork,
    )

    private val methods: Map<String, Method> = linkedMapOf(
        "info" to Method() { c -> ops.info(c[0], c[1]) },
        "sheetNames" to Method() { c -> ops.sheetNames(c[0], c[1]) },
        "read" to Method() { c -> ops.read(c[0], c[1]) },
        "readAll" to Method() { c -> ops.readAll(c[0], c[1]) },
        "write" to Method(raw = setOf(1), reportsProgress = true) { c -> ops.write(c[0], c[1], c[2], c.progress) },
        "writeAll" to Method(raw = setOf(1), reportsProgress = true) { c -> ops.writeAll(c[0], XlsxJsValues.toShallowMap(c[1]), c[2], c.progress) },
        "append" to Method(raw = setOf(1), reportsProgress = true) { c -> ops.append(c[0], c[1], c[2], c.progress) },
        "convert" to Method(reportsProgress = true) { c -> ops.convert(c[0], c[1], c[2], c.progress) },
        "toCsv" to Method(reportsProgress = true) { c -> ops.toCsv(c[0], c[1], c[2], c.progress) },
        "merge" to Method(reportsProgress = true) { c -> ops.merge(c[0], c[1], c[2], c.progress) },
        "split" to Method(reportsProgress = true) { c -> ops.split(c[0], c[1], c[2], c.progress) },
        "dedupe" to Method(reportsProgress = true) { c -> ops.dedupe(c[0], c[1], c[2], c.progress) },
        "recalc" to Method(reportsProgress = true) { c -> ops.recalc(c[0], c[1], c.progress) },
        "encrypt" to Method(reportsProgress = true) { c -> ops.encrypt(c[0], c[1], c[2], c.progress) },
        "decrypt" to Method(reportsProgress = true) { c -> ops.decrypt(c[0], c[1], c[2], c.progress) },
        "sniff" to Method(reportsProgress = true) { c ->
            // `onProgress` is the only option and has been taken out by now. zh-CN: `onProgress` 是唯一的选项, 此时已被取出.
            XlsxOptions.of(c[1], "sniff", emptySet())
            ops.sniff(c[0], c.progress)
        },
        "open" to Method() { c -> ops.openWorkbook(c[0], c[1]) },
        "create" to Method() { c -> ops.createWorkbook(c[0]) },
        "createWriter" to Method() { c -> ops.createWriter(c[0], c[1]) },
        "view" to Method(raw = setOf(0)) { c -> viewWork(c) },
        // Contract version 2 (roadmap P11.1, appendix B.9 / B.10). zh-CN: 契约版本 2 (路线图 P11.1, 附录 B.9 / B.10).
        "fill" to Method(reportsProgress = true) { c -> ops.v2.fill(c[0], c[1], c[2], c[3], c.progress) },
        "renderImage" to Method(raw = setOf(0), reportsProgress = true) { c -> ops.v2.renderImage(c[0], c[1], c[2], c.progress) },
    )

    /** The method names of appendix B.1 other than `isAvailable`. zh-CN: 附录 B.1 中除 `isAvailable` 外的方法名. */
    val methodNames: Set<String> get() = methods.keys

    fun isAvailable(args: Array<out Any?>): Any? {
        val count = XlsxCalls.count("isAvailable", args, 0..0)
        return XlsxCalls.sync(scriptRuntime, count.name, count.arity, emptySet(), count.args) { _ -> { service.isAvailable() } }
    }

    fun info(args: Array<out Any?>): Any? = sync(XlsxCalls.count("info", args, 1..2))

    fun infoAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("info", args, 1..2))

    fun sheetNames(args: Array<out Any?>): Any? = sync(XlsxCalls.count("sheetNames", args, 1..2))

    fun sheetNamesAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("sheetNames", args, 1..2))

    fun read(args: Array<out Any?>): Any? = sync(XlsxCalls.count("read", args, 1..2))

    fun readAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("read", args, 1..2))

    fun readAll(args: Array<out Any?>): Any? = sync(XlsxCalls.count("readAll", args, 1..2))

    fun readAllAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("readAll", args, 1..2))

    fun write(args: Array<out Any?>): Any? = sync(XlsxCalls.count("write", args, 2..3))

    fun writeAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("write", args, 2..3))

    fun writeAll(args: Array<out Any?>): Any? = sync(XlsxCalls.count("writeAll", args, 2..3))

    fun writeAllAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("writeAll", args, 2..3))

    fun append(args: Array<out Any?>): Any? = sync(XlsxCalls.count("append", args, 2..3))

    fun appendAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("append", args, 2..3))

    fun convert(args: Array<out Any?>): Any? = sync(XlsxCalls.count("convert", args, 1..3))

    fun convertAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("convert", args, 1..3))

    fun toCsv(args: Array<out Any?>): Any? = sync(XlsxCalls.count("toCsv", args, 1..3))

    fun toCsvAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("toCsv", args, 1..3))

    fun merge(args: Array<out Any?>): Any? = sync(XlsxCalls.count("merge", args, 1..3))

    fun mergeAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("merge", args, 1..3))

    fun split(args: Array<out Any?>): Any? = sync(XlsxCalls.count("split", args, 1..3))

    fun splitAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("split", args, 1..3))

    fun dedupe(args: Array<out Any?>): Any? = sync(XlsxCalls.count("dedupe", args, 1..3))

    fun dedupeAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("dedupe", args, 1..3))

    fun recalc(args: Array<out Any?>): Any? = sync(XlsxCalls.count("recalc", args, 1..2))

    fun recalcAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("recalc", args, 1..2))

    fun encrypt(args: Array<out Any?>): Any? = sync(XlsxCalls.count("encrypt", args, 1..3))

    fun encryptAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("encrypt", args, 1..3))

    fun decrypt(args: Array<out Any?>): Any? = sync(XlsxCalls.count("decrypt", args, 1..3))

    fun decryptAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("decrypt", args, 1..3))

    fun sniff(args: Array<out Any?>): Any? = sync(XlsxCalls.count("sniff", args, 1..2))

    fun sniffAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("sniff", args, 1..2))

    fun open(args: Array<out Any?>): Any? = sync(XlsxCalls.count("open", args, 1..2))

    fun openAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("open", args, 1..2))

    fun create(args: Array<out Any?>): Any? = sync(XlsxCalls.count("create", args, 0..1))

    fun createAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("create", args, 0..1))

    fun createWriter(args: Array<out Any?>): Any? = sync(XlsxCalls.count("createWriter", args, 1..2))

    fun createWriterAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("createWriter", args, 1..2))

    fun view(args: Array<out Any?>): Any? = sync(XlsxCalls.count("view", args, 1..2))

    fun viewAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("view", args, 1..2))

    fun fill(args: Array<out Any?>): Any? = sync(XlsxCalls.count("fill", args, 3..4))

    fun fillAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("fill", args, 3..4))

    fun renderImage(args: Array<out Any?>): Any? = sync(XlsxCalls.count("renderImage", args, 1..3))

    fun renderImageAsync(args: Array<out Any?>): Any = async(XlsxCalls.count("renderImage", args, 1..3))

    /** The synchronous form of a method. zh-CN: 方法的同步形态. */
    private fun sync(count: XlsxCount): Any? {
        val method = methods.getValue(count.name)
        return XlsxCalls.sync(scriptRuntime, count.name, count.arity, method.raw, count.args, method.build)
    }

    /** The `Async` form of a method. zh-CN: 方法的 `Async` 形态. */
    private fun async(count: XlsxCount): Any {
        val method = methods.getValue(count.name)
        return XlsxCalls.async(scriptRuntime, count.name, count.arity, method.raw, count.args, method.reportsProgress, method.build)
    }

    /**
     * `view(pathOrRows, options)`: the session (dispatcher and emitter) is created on the script thread before the viewer
     * starts, so no event is lost; a viewer that does not open ends the session without an event.
     * zh-CN: `view(pathOrRows, options)`: 会话 (分发器与发射器) 在查看器启动前于脚本线程上创建, 不丢事件; 查看器未能打开时会话无事件地结束.
     */
    private fun viewWork(call: XlsxCall): XlsxWork {
        val opening = XlsxViewSession.Opening(scriptRuntime)
        val inner = try {
            ops.view(call[0], call[1], opening.events)
        } catch (t: Throwable) {
            opening.abandon()
            throw t
        }
        return {
            try {
                opening.attach(inner() as XlsxViewHandle)
            } catch (t: Throwable) {
                opening.abandon()
                throw t
            }
        }
    }
}
