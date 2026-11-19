package org.autojs.autojs.core.plugin.pdf

import org.autojs.autojs.engine.NodeBridgePermissionManifest

/**
 * Capabilities the `pdf` module of a script declares per method (3-Paper PDF roadmap P1.2, appendix B, Q20): every
 * method reads files (`files`); a method that writes an output adds `files.write` (Q20); `pdf.view` adds `ui`; `text`
 * with `ocr: true` or `'always'` adds `ocr` (D19). Names are those of `NodeBridgePermissionManifest`, the same the
 * bare-script declarations, the MCP Server and the Node bridge use; Rhino does not enforce them, packaging and the
 * protocol documentation read this table (`MediaStudioScriptCapabilities` precedent). An `Async` suffix needs the same
 * capabilities as its synchronous method. The methods of contract version 2 (3-Paper PDF 1.1.0, roadmap P6.9) follow
 * the same rule: `forms` reads, the eight others write an output ([VERSION_2_METHODS]); `makeSearchable` also adds `ocr`
 * (D63, [OCR_METHODS]).
 * zh-CN: 脚本的 `pdf` 模块按方法声明的能力 (3-Paper PDF 路线图 P1.2, 附录 B, Q20): 每个方法都读文件 (`files`); 写出输出的方法另加 `files.write` (Q20);
 * `pdf.view` 加 `ui`; `ocr: true` 或 `'always'` 的 `text` 加 `ocr` (D19). 名称取自 `NodeBridgePermissionManifest`, 与裸脚本声明, MCP Server 和 Node
 * 桥接使用的相同; Rhino 不强制, 由打包与协议文档读取本表 (沿用 `MediaStudioScriptCapabilities` 的做法). 带 `Async` 后缀的方法与其同步方法所需能力相同.
 * 契约版本 2 的方法 (3-Paper PDF 1.1.0, 路线图 P6.9) 遵循同一规则: `forms` 只读, 其余八个写出输出 ([VERSION_2_METHODS]); `makeSearchable` 另加 `ocr`
 * (D63, [OCR_METHODS]).
 */
object PdfScriptCapabilities {

    const val MODULE = "pdf"
    const val DOCUMENT = "PdfDocument"
    const val VIEW_SESSION = "PdfViewSession"

    private const val ASYNC_SUFFIX = "Async"

    /** `pdf.*` methods that only read. zh-CN: 只读取的 `pdf.*` 方法. */
    val MODULE_READ_METHODS: List<String> = listOf("info", "text", "outline", "search", "render", "images", "open", "isAvailable", "forms")

    /** `pdf.*` methods that write an output file. zh-CN: 写出输出文件的 `pdf.*` 方法. */
    val MODULE_WRITE_METHODS: List<String> = listOf(
        "renderToFile", "extractImages", "merge", "split", "extract", "delete", "reorder", "rotate",
        "fromImages", "fromText", "fromHtml", "encrypt", "decrypt",
        "fillForm", "watermark", "stamp", "addTextLayer", "compress", "setInfo", "setOutline", "makeSearchable",
    )

    /** `PdfDocument` methods that only read. zh-CN: 只读取的 `PdfDocument` 方法. */
    val DOCUMENT_READ_METHODS: List<String> = listOf("info", "pageCount", "pageSize", "text", "outline", "search", "render", "images", "close", "forms")

    /** `PdfDocument` methods that write an output file. zh-CN: 写出输出文件的 `PdfDocument` 方法. */
    val DOCUMENT_WRITE_METHODS: List<String> = listOf(
        "renderToFile", "extractImages", "save",
        "fillForm", "watermark", "stamp", "addTextLayer", "compress", "setInfo", "setOutline", "makeSearchable",
    )

    /**
     * The methods of contract version 2 (3-Paper PDF 1.1.0, roadmap P6.9, appendix B.6), on `pdf` and on `PdfDocument`
     * alike: with 3-Paper PDF 1.0.0 they end with `UNSUPPORTED` and the upgrade hint (D58).
     * zh-CN: 契约版本 2 的方法 (3-Paper PDF 1.1.0, 路线图 P6.9, 附录 B.6), `pdf` 与 `PdfDocument` 上相同: 遇到 3-Paper PDF 1.0.0 时以 `UNSUPPORTED` 加升级提示结束 (D58).
     */
    val VERSION_2_METHODS: List<String> = listOf("forms", "fillForm", "watermark", "stamp", "addTextLayer", "compress", "setInfo", "setOutline", "makeSearchable")

    /** Methods that always run OCR (`makeSearchable`, D63), on `pdf` and on `PdfDocument`. zh-CN: 总是运行 OCR 的方法 (`makeSearchable`, D63). */
    val OCR_METHODS: List<String> = listOf("makeSearchable")

    /** `PdfViewSession` methods (D21; the session was opened by `pdf.view`). zh-CN: `PdfViewSession` 的方法 (D21; 会话由 `pdf.view` 打开). */
    val VIEW_SESSION_METHODS: List<String> = listOf("on", "goTo", "state", "close")

    /** Every method of the module as `pdf.<name>`, `PdfDocument.<name>` and `PdfViewSession.<name>`. zh-CN: 模块的全部方法. */
    val ALL_METHODS: List<String> =
        (MODULE_READ_METHODS + MODULE_WRITE_METHODS + "view").map { "$MODULE.$it" } +
            (DOCUMENT_READ_METHODS + DOCUMENT_WRITE_METHODS).map { "$DOCUMENT.$it" } +
            VIEW_SESSION_METHODS.map { "$VIEW_SESSION.$it" }

    /** Every capability the module may need. zh-CN: 模块可能需要的全部能力. */
    val ALL_CAPABILITIES: List<String> = listOf(
        NodeBridgePermissionManifest.FILES,
        NodeBridgePermissionManifest.FILES_WRITE,
        NodeBridgePermissionManifest.UI,
        NodeBridgePermissionManifest.OCR,
    )

    /**
     * The capabilities [method] needs (`pdf.text`, `PdfDocument.save`, `pdf.renderToFileAsync`, ...); [ocr] is the
     * `ocr` option of `text` (`true`, `'always'`, `false`, absent). An unknown method is `IllegalArgumentException`.
     * zh-CN: [method] 所需的能力 (`pdf.text`, `PdfDocument.save`, `pdf.renderToFileAsync` 等); [ocr] 为 `text` 的 `ocr` 选项 (`true`, `'always'`,
     * `false` 或缺失). 未知方法抛出 `IllegalArgumentException`.
     */
    fun requiredFor(method: String, ocr: Any? = null): List<String> {
        val owner = method.substringBefore('.', missingDelimiterValue = "")
        val name = method.substringAfter('.').removeSuffix(ASYNC_SUFFIX)
        val capabilities = linkedSetOf(NodeBridgePermissionManifest.FILES)
        when (owner) {
            MODULE -> when (name) {
                in MODULE_READ_METHODS -> Unit
                in MODULE_WRITE_METHODS -> capabilities += NodeBridgePermissionManifest.FILES_WRITE
                "view" -> capabilities += NodeBridgePermissionManifest.UI
                else -> throw IllegalArgumentException("unknown PDF method: $method")
            }
            DOCUMENT -> when (name) {
                in DOCUMENT_READ_METHODS -> Unit
                in DOCUMENT_WRITE_METHODS -> capabilities += NodeBridgePermissionManifest.FILES_WRITE
                else -> throw IllegalArgumentException("unknown PDF method: $method")
            }
            VIEW_SESSION -> when (name) {
                in VIEW_SESSION_METHODS -> capabilities += NodeBridgePermissionManifest.UI
                else -> throw IllegalArgumentException("unknown PDF method: $method")
            }
            else -> throw IllegalArgumentException("unknown PDF method: $method")
        }
        if (name == "text" && wantsOcr(ocr) || name in OCR_METHODS) capabilities += NodeBridgePermissionManifest.OCR
        return capabilities.toList()
    }

    /**
     * Whether the `ocr` option may run OCR (D19): `true` (pages without a text layer) and `'always'` (every page) do;
     * `false` and absent do not.
     * zh-CN: `ocr` 选项是否可能运行 OCR (D19): `true` (没有文本层的页) 与 `'always'` (全部页) 会; `false` 与缺失不会.
     */
    fun wantsOcr(ocr: Any?): Boolean = when (ocr) {
        is Boolean -> ocr
        is CharSequence -> ocr.toString() == "always"
        else -> false
    }
}
