package org.autojs.autojs.core.plugin.xlsx

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.autojs.plugin.xlsx.api.XlsxContract

/**
 * The capability declarations of the `xlsx` script module (3-Tally Sheet roadmap D32, P1.2): every `xlsx.*` method and every
 * method of the `Workbook`, `Sheet` and `Writer` objects needs `files` (it reads or writes script paths through the plugin);
 * the methods that write a file also need `files.write` (roadmap Q23 (a), as `PdfScriptCapabilities`): [MODULE_WRITE_METHODS]
 * with their `Async` forms, `Workbook.save` and every `Writer` method; `xlsx.view` and the `SheetViewSession` methods also need
 * `ui`, since they show the plugin's viewer Activity. Editing a `Sheet` changes the open workbook only, so it needs `files`
 * alone until `save`. The names are those of the Node bridge manifest ([NodeBridgePermissionManifest]), so a project declares
 * one set for Rhino, Node and Bun (the Node / Bun bridge reads this table, roadmap P1.4). Rhino does not enforce declarations;
 * the table documents them for the packager, the protocol document and MCP.
 * zh-CN: `xlsx` 脚本模块的能力声明 (3-Tally Sheet 路线图 D32, P1.2): 每个 `xlsx.*` 方法, 以及 `Workbook`, `Sheet`, `Writer` 对象的每个方法都需要 `files`
 * (经插件读写脚本路径); 写文件的方法另需 `files.write` (路线图 Q23 (a), 同 `PdfScriptCapabilities`): [MODULE_WRITE_METHODS] 及其 `Async` 形态,
 * `Workbook.save` 与 `Writer` 的全部方法; `xlsx.view` 与 `SheetViewSession` 的方法还需要 `ui`, 因为它们显示插件的查看器 Activity. 编辑 `Sheet` 只改动打开的
 * 工作簿, 在 `save` 之前只需 `files`. 名称与 Node 桥接清单 ([NodeBridgePermissionManifest]) 相同, 项目为 Rhino, Node 与 Bun 声明同一组 (Node / Bun 桥接读取
 * 本表, 路线图 P1.4). Rhino 不强制声明; 本表记录声明, 供打包, 协议文档与 MCP 使用.
 */
object XlsxScriptCapabilities {

    const val MODULE = "xlsx"
    const val VIEW = "xlsx.view"

    /** The objects whose methods need `files`. zh-CN: 其方法需要 `files` 的对象. */
    val FILE_OBJECTS: List<String> = listOf("Workbook", "Sheet", "Writer")

    /** The object whose methods need `files` and `ui`. zh-CN: 其方法需要 `files` 与 `ui` 的对象. */
    const val VIEW_OBJECT = "SheetViewSession"

    /**
     * The `xlsx` methods of roadmap appendix B.1; each has an `xxxAsync` twin except `isAvailable`.
     * zh-CN: 路线图附录 B.1 中的 `xlsx` 方法; 除 `isAvailable` 外均有对应的 `xxxAsync`.
     */
    val MODULE_METHODS: List<String> = listOf(
        "isAvailable", "info", "sheetNames", "read", "readAll", "write", "writeAll", "append", "convert", "toCsv", "merge", "split",
        "dedupe", "recalc", "encrypt", "decrypt", "sniff", "open", "create", "createWriter", "view", "fill", "renderImage",
    ).map { "$MODULE.$it" }

    /** Every `xlsx` method this table declares, the asynchronous twins included. zh-CN: 本表声明的全部 `xlsx` 方法, 含异步版本. */
    val METHODS: List<String> = MODULE_METHODS + MODULE_METHODS.filter { it != "$MODULE.isAvailable" }.map { it + "Async" }

    /**
     * The `xlsx` methods that write a file (Q23 (a)); their `Async` forms too.
     * zh-CN: 写文件的 `xlsx` 方法 (Q23 (a)); 其 `Async` 形态亦然.
     */
    val MODULE_WRITE_METHODS: List<String> = listOf(
        "write", "writeAll", "append", "convert", "toCsv", "merge", "split", "dedupe", "recalc", "encrypt", "decrypt", "createWriter",
        "fill", "renderImage",
    ).map { "$MODULE.$it" }

    /**
     * The `Workbook` and `Sheet` methods that write a file (Q23 (a)); their `Async` forms too. `Sheet.renderImage` writes the
     * image file (roadmap appendix B.9).
     * zh-CN: 写文件的 `Workbook` 与 `Sheet` 方法 (Q23 (a)); 其 `Async` 形态亦然. `Sheet.renderImage` 写出图片文件 (路线图附录 B.9).
     */
    val WORKBOOK_WRITE_METHODS: List<String> = listOf("Workbook.save", "Sheet.renderImage")

    /**
     * The methods of contract version 2 (3-Tally Sheet 1.1.0, roadmap P11.1, appendix B.9 / B.10): a plugin of contract
     * version 1 or one that lacks the feature fails them with `UNSUPPORTED` before any call (D243).
     * zh-CN: 契约版本 2 的方法 (3-Tally Sheet 1.1.0, 路线图 P11.1, 附录 B.9 / B.10): 契约版本 1 或缺少该特性的插件在任何调用之前即以 `UNSUPPORTED` 失败 (D243).
     */
    val VERSION_2_METHODS: List<String> = listOf(
        "$MODULE.fill", "$MODULE.renderImage",
        "Sheet.addChart", "Sheet.charts", "Sheet.removeChart", "Sheet.updateChart", "Sheet.renderImage",
        "Writer.addChart",
    )

    /** The object every method of which writes the file of the writer (Q23 (a)). zh-CN: 每个方法都写入写入器文件的对象 (Q23 (a)). */
    const val WRITER_OBJECT = "Writer"

    private const val ASYNC_SUFFIX = "Async"

    private val FILES_ONLY = listOf(NodeBridgePermissionManifest.FILES)
    private val FILES_AND_WRITE = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.FILES_WRITE)
    private val FILES_AND_UI = listOf(NodeBridgePermissionManifest.FILES, NodeBridgePermissionManifest.UI)

    /**
     * The capabilities [method] needs (`xlsx.read`, `xlsx.writeAsync`, `Sheet.setRows`, `SheetViewSession.update`, ...); empty
     * for a method this table does not know.
     * zh-CN: [method] 需要的能力 (`xlsx.read`, `xlsx.writeAsync`, `Sheet.setRows`, `SheetViewSession.update` 等); 本表不认识的方法为空.
     */
    fun requiredFor(method: String): List<String> {
        val owner = method.substringBefore('.', missingDelimiterValue = "")
        return when {
            method == VIEW || method == VIEW + ASYNC_SUFFIX -> FILES_AND_UI
            owner == VIEW_OBJECT -> FILES_AND_UI
            owner == MODULE && method in METHODS -> if (method.removeSuffix(ASYNC_SUFFIX) in MODULE_WRITE_METHODS) FILES_AND_WRITE else FILES_ONLY
            owner == WRITER_OBJECT -> FILES_AND_WRITE
            method.removeSuffix(ASYNC_SUFFIX) in WORKBOOK_WRITE_METHODS -> FILES_AND_WRITE
            owner in FILE_OBJECTS -> FILES_ONLY
            else -> emptyList()
        }
    }

    /**
     * Whether [peer] serves [format] for reading (or writing when [write]): the formats of contract version 1 as declared,
     * ods only with contract version 2 and listed in `xlsxFormatsRead` / `xlsxFormatsWrite` (roadmap P7.5, D234).
     * zh-CN: [peer] 是否支持读取 (或在 [write] 时写出) [format]: 契约版本 1 的格式按声明判断, ods 需要契约版本 2 且列在 `xlsxFormatsRead` /
     * `xlsxFormatsWrite` 中 (路线图 P7.5, D234).
     */
    fun supportsFormat(peer: XlsxPeer, format: String, write: Boolean = false): Boolean {
        val normalized = format.lowercase()
        if (normalized !in XlsxContract.FORMATS) return false
        if (normalized == XlsxContract.FORMAT_ODS) {
            val needs = if (write) XlsxNeeds.formats("write", writes = listOf(normalized)) else XlsxNeeds.formats("read", reads = listOf(normalized))
            return XlsxPeerGate.refusal(peer, needs) == null
        }
        val declared = if (write) peer.formatsWrite else peer.formatsRead
        return declared.isEmpty() || normalized in declared
    }

    /** The Android permissions of [requiredFor]. zh-CN: [requiredFor] 对应的 Android 权限. */
    fun androidPermissionsFor(method: String): List<String> =
        NodeBridgePermissionManifest.androidPermissionsForCapabilities(requiredFor(method))
}
