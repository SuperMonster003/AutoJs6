package org.autojs.plugin.xlsx.api

/**
 * Operation names (roadmap appendix C.2). They name the method in error details, progress and diagnostics; the [RUN] subset
 * is the closed value set of [XlsxContract.KEY_OP] in an [IXlsxPlugin.run] request.
 *
 * zh-CN: 操作名 (路线图附录 C.2). 用于错误详情, 进度与诊断中指明方法; [RUN] 子集是 [IXlsxPlugin.run] 请求中 [XlsxContract.KEY_OP] 的闭集合.
 */
object XlsxOps {

    const val INFO = "info"
    const val SHEET_INFO = "sheetInfo"
    const val READ_ROWS = "readRows"
    const val STREAM_ROWS = "streamRows"
    const val GET_CELL = "getCell"
    const val FIND = "find"
    const val WRITE_ROWS = "writeRows"
    const val SET_CELLS = "setCells"
    const val SET_STYLES = "setStyles"
    const val SET_SHEET_PROPS = "setSheetProps"
    const val ADD_IMAGE = "addImage"
    const val ADD_RULE = "addRule"
    const val GET_RULES = "getRules"
    const val CLEAR_RULES = "clearRules"
    const val SHEET_OPS = "sheetOps"
    const val ROW_COLUMN_OPS = "rowColumnOps"
    const val RECALC = "recalc"
    const val PLAN_SPLIT = "planSplit"
    const val SPLIT = "split"
    const val SAVE = "save"
    const val CONVERT = "convert"
    const val MERGE = "merge"
    const val DEDUPE = "dedupe"
    const val ENCRYPT = "encrypt"
    const val DECRYPT = "decrypt"
    const val CSV_RECODE = "csvRecode"
    const val SNIFF = "sniff"
    const val OPEN = "open"
    const val CREATE = "create"
    const val CREATE_WRITER = "createWriter"
    const val OPEN_VIEWER = "openViewer"

    /** Every operation name of contract version 1. zh-CN: 契约版本 1 的全部操作名. */
    val ALL: List<String> = listOf(
        INFO,
        SHEET_INFO,
        READ_ROWS,
        STREAM_ROWS,
        GET_CELL,
        FIND,
        WRITE_ROWS,
        SET_CELLS,
        SET_STYLES,
        SET_SHEET_PROPS,
        ADD_IMAGE,
        ADD_RULE,
        GET_RULES,
        CLEAR_RULES,
        SHEET_OPS,
        ROW_COLUMN_OPS,
        RECALC,
        PLAN_SPLIT,
        SPLIT,
        SAVE,
        CONVERT,
        MERGE,
        DEDUPE,
        ENCRYPT,
        DECRYPT,
        CSV_RECODE,
        SNIFF,
        OPEN,
        CREATE,
        CREATE_WRITER,
        OPEN_VIEWER,
    )

    /**
     * Operations of [IXlsxPlugin.run]: they read the inputs and write the outputs without a workbook handle. A split needs
     * its output list first, so it runs on a workbook through `planSplit` and `split` instead.
     * zh-CN: [IXlsxPlugin.run] 的操作: 不经工作簿句柄, 读取输入并写出输出. 拆分需要先得到输出清单, 所以改在工作簿上经 `planSplit` 与 `split` 执行.
     */
    val RUN: Set<String> = linkedSetOf(CONVERT, MERGE, DEDUPE, ENCRYPT, DECRYPT, CSV_RECODE, SNIFF, RECALC)
}
