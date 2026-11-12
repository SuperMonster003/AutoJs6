package org.autojs.plugin.pdf.api

/**
 * Operation names of the PDF contract (roadmap appendix C.2). [RUN_OPS] are the values of [PdfContract.KEY_OP] that
 * [IPdfPlugin.run] accepts; the other names identify the Binder method of the same name and appear in progress
 * bundles, diagnostics and the protocol document. Later contract versions may only append names.
 *
 * zh-CN: PDF 契约的操作名 (路线图附录 C.2). [RUN_OPS] 是 [IPdfPlugin.run] 接受的 [PdfContract.KEY_OP] 取值; 其余名称对应同名 Binder 方法,
 * 出现在进度包, 诊断与协议文档里. 后续契约版本只能追加.
 */
object PdfOps {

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

    /** Every operation of contract version 1, in the order of roadmap appendix C.2. */
    val ALL: List<String> = listOf(
        INFO, OUTLINE, TEXT, SEARCH, RENDER, RENDER_TO_FILE, PLAN_IMAGES, EXTRACT_IMAGE,
        MERGE, PLAN_SPLIT, SPLIT, SAVE, FROM_IMAGES, FROM_TEXT, FROM_HTML, ENCRYPT, DECRYPT, OPEN_VIEWER,
    )

    /** Values of [PdfContract.KEY_OP] accepted by [IPdfPlugin.run]. */
    val RUN_OPS: List<String> = listOf(MERGE, FROM_IMAGES, FROM_TEXT, FROM_HTML, ENCRYPT, DECRYPT)

    /** Operations that report through [IPdfProgressCallback] and can be cancelled with [IPdfPlugin.cancel]. */
    val CANCELLABLE: List<String> = RUN_OPS + listOf(SPLIT, SAVE)

    fun isRunOp(op: String?): Boolean = op != null && op in RUN_OPS
}
