package org.autojs.plugin.xlsx.api

/**
 * Codes of the `warnings` entries of a `result` document (contract version 2, roadmap D243, appendix C.4). A coded warning
 * is the string `CODE: detail` (the shape of `XlsxErrorCodes.encode`), so a host of contract version 1 shows it as the
 * plain sentence it expects; warnings of contract version 1 stay uncoded English sentences, and [decode] answers null for
 * them. Details are short English text (counts, sheet and cell names), never localized by the plugin.
 *
 * zh-CN: `result` 文档中 `warnings` 条目的代码 (契约版本 2, 路线图 D243, 附录 C.4). 带代码的警告是字符串 `CODE: detail` (与 `XlsxErrorCodes.encode`
 * 同形), 契约版本 1 的宿主照常把它当作普通句子显示; 契约版本 1 的警告仍是不带代码的英文句子, [decode] 对其返回 null. 详情是简短的英文 (数量,
 * sheet 与单元格名), 插件不做本地化.
 */
object XlsxWarningCodes {

    /**
     * Reading or writing an ods file dropped content the bridge cannot carry; the detail counts it by kind (roadmap D240,
     * D245), for example `ODS_LOSSY: 3 hyperlinks, 1 data validation`.
     * zh-CN: 读写 ods 文件时丢弃了桥接无法表达的内容; 详情按种类计数 (路线图 D240, D245).
     */
    const val ODS_LOSSY = "ODS_LOSSY"

    /** An ods or Excel formula could not be translated, the cell keeps its cached value (roadmap D245). zh-CN: 公式无法互转, 单元格保留缓存值 (路线图 D245). */
    const val ODS_FORMULA_KEPT_VALUE = "ODS_FORMULA_KEPT_VALUE"

    /**
     * A chart of a type outside `XlsxContract.CHART_TYPES` was kept as it is, read as `other` or drawn as a placeholder
     * (roadmap D235).
     * zh-CN: `XlsxContract.CHART_TYPES` 之外类型的图表被原样保留, 按 `other` 读出或画成占位框 (路线图 D235).
     */
    const val CHART_UNSUPPORTED_TYPE = "CHART_UNSUPPORTED_TYPE"

    /** A template path the data lacks, handled by `missing` `blank` or `keep` (roadmap D238); the detail names the cells. zh-CN: 模板路径在数据中缺失, 按 `missing` 为 `blank` 或 `keep` 处理 (路线图 D238); 详情列出单元格. */
    const val TEMPLATE_MISSING_VALUE = "TEMPLATE_MISSING_VALUE"

    /**
     * A template image could not be placed: its reference has no image input, or the image could not be decoded (roadmap
     * D253); the cell stays as `missing` says.
     * zh-CN: 模板图片无法放置: 其引用没有对应的图片输入, 或图片无法解码 (路线图 D253); 单元格按 `missing` 处理.
     */
    const val TEMPLATE_IMAGE_FAILED = "TEMPLATE_IMAGE_FAILED"

    /** A render drew placeholders for objects it cannot draw (emf / wmf images, unsupported charts; roadmap D250). zh-CN: 渲染时为无法绘制的对象画了占位框 (路线图 D250). */
    const val RENDER_PLACEHOLDER = "RENDER_PLACEHOLDER"

    val ALL: List<String> = listOf(
        ODS_LOSSY,
        ODS_FORMULA_KEPT_VALUE,
        CHART_UNSUPPORTED_TYPE,
        TEMPLATE_MISSING_VALUE,
        TEMPLATE_IMAGE_FAILED,
        RENDER_PLACEHOLDER,
    )

    private const val SEPARATOR = ": "

    fun isKnown(code: String?): Boolean = code != null && code in ALL

    /** `CODE: detail`, or the bare code for a blank detail. zh-CN: `CODE: detail`, 详情为空时只有代码. */
    fun encode(code: String, detail: String? = null): String {
        require(isKnown(code)) { "Unknown xlsx warning code: $code" }
        val text = detail?.trim().orEmpty()
        return if (text.isEmpty()) code else code + SEPARATOR + text
    }

    /** The code and detail of a coded warning; null for an uncoded sentence or an unknown code. zh-CN: 带代码警告的代码与详情; 不带代码的句子或未知代码为 null. */
    fun decode(warning: String?): Pair<String, String>? {
        val text = warning?.trim() ?: return null
        val code = text.substringBefore(SEPARATOR)
        if (!isKnown(code)) return null
        val detail = if (code.length == text.length) "" else text.substring(code.length + SEPARATOR.length)
        return code to detail
    }
}
