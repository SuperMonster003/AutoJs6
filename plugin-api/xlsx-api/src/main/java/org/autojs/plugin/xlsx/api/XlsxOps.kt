package org.autojs.plugin.xlsx.api

/**
 * Operation names (roadmap appendix C.2). They name the method in error details, progress and diagnostics; the [RUN] subset
 * is the closed value set of [XlsxContract.KEY_OP] in an [IXlsxPlugin.run] request.
 *
 * Contract version 2 (roadmap D243) appended [CONTRACT_2]: a host only uses them with a plugin it negotiated version 2 with
 * and that reports the feature of [featureOf]; otherwise it fails the call with `UNSUPPORTED` without calling the plugin.
 *
 * zh-CN: 操作名 (路线图附录 C.2). 用于错误详情, 进度与诊断中指明方法; [RUN] 子集是 [IXlsxPlugin.run] 请求中 [XlsxContract.KEY_OP] 的闭集合. 契约版本 2
 * (路线图 D243) 追加了 [CONTRACT_2]: 宿主只对协商为版本 2 且声明了 [featureOf] 所给特性的插件使用它们, 否则不调用插件, 直接以 `UNSUPPORTED` 失败.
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

    // Contract version 2. zh-CN: 契约版本 2.

    const val FILL = "fill"
    const val PLAN_RENDER_IMAGE = "planRenderImage"
    const val RENDER_IMAGE = "renderImage"
    const val ADD_CHART = "addChart"
    const val GET_CHARTS = "getCharts"
    const val REMOVE_CHART = "removeChart"
    const val UPDATE_CHART = "updateChart"

    /** Every operation name of contract version 1. zh-CN: 契约版本 1 的全部操作名. */
    val CONTRACT_1: List<String> = listOf(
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
     * Operation names contract version 2 added, in the order of their AIDL methods (`fill` is a run operation only;
     * `planRenderImage` and `renderImage` are both run operations and workbook methods; `addChart` is also a writer method).
     * zh-CN: 契约版本 2 新增的操作名, 按其 AIDL 方法的顺序 (`fill` 只是 run 操作; `planRenderImage` 与 `renderImage` 既是 run 操作也是工作簿方法; `addChart`
     * 也是写入器方法).
     */
    val CONTRACT_2: List<String> = listOf(FILL, ADD_CHART, GET_CHARTS, REMOVE_CHART, UPDATE_CHART, PLAN_RENDER_IMAGE, RENDER_IMAGE)

    /** Every operation name, those of contract version 1 first. zh-CN: 全部操作名, 契约版本 1 的在前. */
    val ALL: List<String> = CONTRACT_1 + CONTRACT_2

    /**
     * Operations of [IXlsxPlugin.run]: they read the inputs and write the outputs without a workbook handle. A split needs
     * its output list first, so it runs on a workbook through `planSplit` and `split` instead. Contract version 2 appended
     * `fill`, `planRenderImage` and `renderImage`.
     * zh-CN: [IXlsxPlugin.run] 的操作: 不经工作簿句柄, 读取输入并写出输出. 拆分需要先得到输出清单, 所以改在工作簿上经 `planSplit` 与 `split` 执行. 契约版本 2
     * 追加了 `fill`, `planRenderImage` 与 `renderImage`.
     */
    val RUN: Set<String> = linkedSetOf(CONVERT, MERGE, DEDUPE, ENCRYPT, DECRYPT, CSV_RECODE, SNIFF, RECALC, FILL, PLAN_RENDER_IMAGE, RENDER_IMAGE)

    /** The contract version that introduced [op], 0 for an unknown name. zh-CN: 引入 [op] 的契约版本, 未知名称为 0. */
    fun contractVersionOf(op: String): Int = when (op) {
        in CONTRACT_1 -> 1
        in CONTRACT_2 -> 2
        else -> 0
    }

    /**
     * The feature (`XlsxContract.FEATURE_*`) a plugin must report before the host uses [op], null for operations of contract
     * version 1; [onWriter] selects the streaming writer `addChart`, which needs `writerCharts` instead of `charts`.
     * zh-CN: 宿主使用 [op] 之前插件必须声明的特性 (`XlsxContract.FEATURE_*`), 契约版本 1 的操作为 null; [onWriter] 表示流式写入器的 `addChart`, 它需要
     * `writerCharts` 而不是 `charts`.
     */
    fun featureOf(op: String, onWriter: Boolean = false): String? = when (op) {
        FILL -> XlsxContract.FEATURE_FILL
        PLAN_RENDER_IMAGE, RENDER_IMAGE -> XlsxContract.FEATURE_RENDER_IMAGE
        ADD_CHART -> if (onWriter) XlsxContract.FEATURE_WRITER_CHARTS else XlsxContract.FEATURE_CHARTS
        GET_CHARTS, REMOVE_CHART, UPDATE_CHART -> XlsxContract.FEATURE_CHARTS
        else -> null
    }
}
