package org.autojs.plugin.pdf.api

/**
 * Operation names of the PDF contract (roadmap appendix C.2, C.4). [RUN_OPS] are the values of [PdfContract.KEY_OP]
 * that [IPdfPlugin.run] accepts; the other names identify the Binder method of the same name and appear in progress
 * bundles, diagnostics and the protocol document. Later contract versions may only append names; [versionOf] tells
 * the version that introduced a name and [isAvailable] whether a negotiated version may use it.
 *
 * zh-CN: PDF 契约的操作名 (路线图附录 C.2, C.4). [RUN_OPS] 是 [IPdfPlugin.run] 接受的 [PdfContract.KEY_OP] 取值; 其余名称对应同名 Binder
 * 方法, 出现在进度包, 诊断与协议文档里. 后续契约版本只能追加; [versionOf] 给出引入某个名称的版本, [isAvailable] 判断协商出的版本能否使用它.
 */
object PdfOps {

    // Contract version 1.

    // IPdfDocument (the object layer and the one-shot helpers that open and close a document themselves).

    const val INFO = "info"
    const val OUTLINE = "outline"
    const val TEXT = "text"
    const val SEARCH = "search"
    const val RENDER = "render"
    const val RENDER_TO_FILE = "renderToFile"
    const val PLAN_IMAGES = "planImages"
    const val EXTRACT_IMAGE = "extractImage"

    // IPdfPlugin.run (one or more inputs, one output, progress through IPdfProgressCallback).

    const val MERGE = "merge"

    // IPdfDocument (two-step output and the combined page operations, progress through IPdfProgressCallback).

    const val PLAN_SPLIT = "planSplit"
    const val SPLIT = "split"

    /** Extract, delete, reorder and rotate pages in one pass (script `extract`, `delete`, `reorder`, `rotate`, `save`). */
    const val SAVE = "save"

    // IPdfPlugin.run.

    const val FROM_IMAGES = "fromImages"
    const val FROM_TEXT = "fromText"
    const val FROM_HTML = "fromHtml"
    const val ENCRYPT = "encrypt"
    const val DECRYPT = "decrypt"

    // IPdfPlugin.openViewer.

    const val OPEN_VIEWER = "openViewer"

    // Contract version 2 (3-Paper PDF 1.1.0, roadmap D58).

    /** `IPdfDocument.getFormFields`: the AcroForm fields of an open document (roadmap D62). */
    const val FORM_FIELDS = "formFields"

    /** IPdfPlugin.run: fill (and optionally flatten) form fields; inputs `[source, payload]` (roadmap D56, D62). */
    const val FILL_FORM = "fillForm"

    /** IPdfPlugin.run: text and image stamps (watermark, page numbers, header, footer); inputs `[source, payload, images..., font?]` (roadmap D60, D61). */
    const val STAMP = "stamp"

    /** IPdfPlugin.run: invisible text layers from recognized lines; inputs `[source, payload]` (roadmap D54, D63). */
    const val ADD_TEXT_LAYER = "addTextLayer"

    /** IPdfPlugin.run: image resampling, stream compression and object streams; inputs `[source]` (roadmap D55, D57, D64, D65). */
    const val COMPRESS = "compress"

    /** IPdfPlugin.run: document information (title, author, subject, keywords, creator); inputs `[source, payload]` (roadmap D66). */
    const val SET_INFO = "setInfo"

    /** IPdfPlugin.run: replaces or clears the outline; inputs `[source, payload]` (roadmap D66). */
    const val SET_OUTLINE = "setOutline"

    /** The operations of contract version 1, in the order of roadmap appendix C.2. */
    val V1: List<String> = listOf(
        INFO, OUTLINE, TEXT, SEARCH, RENDER, RENDER_TO_FILE, PLAN_IMAGES, EXTRACT_IMAGE,
        MERGE, PLAN_SPLIT, SPLIT, SAVE, FROM_IMAGES, FROM_TEXT, FROM_HTML, ENCRYPT, DECRYPT, OPEN_VIEWER,
    )

    /** The operations contract version 2 appends, in the order of roadmap appendix C.4. */
    val V2: List<String> = listOf(FORM_FIELDS, FILL_FORM, STAMP, ADD_TEXT_LAYER, COMPRESS, SET_INFO, SET_OUTLINE)

    /** Every operation of every contract version this vocabulary describes: [V1] followed by [V2]. */
    val ALL: List<String> = V1 + V2

    /** Values of [PdfContract.KEY_OP] accepted by [IPdfPlugin.run] in contract version 1. */
    val RUN_OPS_V1: List<String> = listOf(MERGE, FROM_IMAGES, FROM_TEXT, FROM_HTML, ENCRYPT, DECRYPT)

    /** Values of [PdfContract.KEY_OP] that contract version 2 appends. */
    val RUN_OPS_V2: List<String> = listOf(FILL_FORM, STAMP, ADD_TEXT_LAYER, COMPRESS, SET_INFO, SET_OUTLINE)

    /** Values of [PdfContract.KEY_OP] accepted by [IPdfPlugin.run] in some contract version; check [isAvailable] before sending one. */
    val RUN_OPS: List<String> = RUN_OPS_V1 + RUN_OPS_V2

    /**
     * Run operations whose second input is the UTF-8 JSON payload (roadmap D59, [PdfContract.PAYLOAD_INPUT_INDEX]);
     * `compress` takes only its source.
     */
    val PAYLOAD_OPS: List<String> = listOf(FILL_FORM, STAMP, ADD_TEXT_LAYER, SET_INFO, SET_OUTLINE)

    /** Operations that report through [IPdfProgressCallback] and can be cancelled with [IPdfPlugin.cancel]. */
    val CANCELLABLE: List<String> = RUN_OPS + listOf(SPLIT, SAVE)

    fun isRunOp(op: String?): Boolean = op != null && op in RUN_OPS

    fun isPayloadOp(op: String?): Boolean = op != null && op in PAYLOAD_OPS

    /**
     * The contract version that introduced [op]: 1, 2, or 0 for a name no version knows.
     * zh-CN: 引入 [op] 的契约版本: 1, 2; 任何版本都不认识的名称为 0.
     */
    fun versionOf(op: String?): Int = when (op) {
        null -> 0
        in V1 -> PdfContract.CONTRACT_VERSION_1
        in V2 -> PdfContract.CONTRACT_VERSION_2
        else -> 0
    }

    /**
     * Whether a peer that negotiated [contractVersion] may use [op]: the name is known and was introduced at or below
     * that version. The host never sends an operation this answers false for; a plugin answers such a request with
     * `UNSUPPORTED`.
     * zh-CN: 协商出 [contractVersion] 的对端能否使用 [op]: 名称已知且引入版本不高于该版本. 对此返回 false 的操作宿主从不发送; 插件收到这样的请求时答
     * `UNSUPPORTED`.
     */
    fun isAvailable(op: String?, contractVersion: Int): Boolean {
        val introduced = versionOf(op)
        return introduced > 0 && introduced <= contractVersion
    }

    /** The operations a peer that negotiated [contractVersion] may use, in [ALL] order. zh-CN: 协商出 [contractVersion] 的对端可用的操作, 按 [ALL] 的顺序. */
    fun availableIn(contractVersion: Int): List<String> = ALL.filter { isAvailable(it, contractVersion) }
}
