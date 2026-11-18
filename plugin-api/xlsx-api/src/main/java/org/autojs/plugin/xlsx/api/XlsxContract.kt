package org.autojs.plugin.xlsx.api

/**
 * Frozen vocabulary of the spreadsheet contract (versions 1 and 2): Bundle keys, JSON field names, closed value sets and
 * the ceilings both sides enforce (3-Tally Sheet roadmap D29-D35, D47, appendix C; version 2: D243, appendix C.4). The
 * JSON documents and the row-chunk encoding are described in `docs/dev/plugin-xlsx-contract.md`, whose "Contract Version
 * 2" section lists every constant version 2 added. Version 2 only adds: every constant of version 1 keeps its name and
 * value (`XlsxContractV1Snapshot` in the tests), and the host sends no version 2 key or operation to a plugin it
 * negotiated version 1 with.
 *
 * Every request carries [KEY_CONTRACT_VERSION] with the negotiated version (the smaller of the host's [MAX_CONTRACT_VERSION]
 * and the plugin's `XlsxCapabilityKeys.MAX_CONTRACT_VERSION`). A Bundle answer that failed carries [KEY_ERROR_CODE] and
 * [KEY_ERROR_MESSAGE]; a call that does not answer with a Bundle throws `IllegalArgumentException` or `IllegalStateException`
 * whose message is `XlsxErrorCodes.encode(code, detail)`. There is no default operation timeout (roadmap Q6): an operation
 * ends only by completing, by [IXlsxPlugin.cancel], by the script stopping or by the death of the host callback Binder.
 *
 * zh-CN: 表格契约 (版本 1 与 2) 的冻结词汇: Bundle 键, JSON 字段名, 闭集合, 双方都执行的上限 (3-Tally Sheet 路线图 D29-D35, D47, 附录 C; 版本 2: D243,
 * 附录 C.4). JSON 文档与行块编码见 `docs/dev/plugin-xlsx-contract.md`, 其 "Contract Version 2" 一节列出版本 2 新增的全部常量. 版本 2 只做新增: 版本 1
 * 的每个常量名称与值都不变 (测试里的 `XlsxContractV1Snapshot`), 宿主不向协商为版本 1 的插件发送任何版本 2 的键或操作. 每个请求都带 [KEY_CONTRACT_VERSION], 值为协商版本 (宿主 [MAX_CONTRACT_VERSION] 与插件
 * `XlsxCapabilityKeys.MAX_CONTRACT_VERSION` 的较小值). 失败的 Bundle 应答带 [KEY_ERROR_CODE] 与 [KEY_ERROR_MESSAGE]; 不以 Bundle 应答的调用抛出
 * `IllegalArgumentException` 或 `IllegalStateException`, 消息为 `XlsxErrorCodes.encode(code, detail)`. 契约没有默认操作超时 (路线图 Q6): 操作只因完成,
 * [IXlsxPlugin.cancel], 脚本停止或宿主回调 Binder 死亡而结束.
 */
object XlsxContract {

    /**
     * The newest version this vocabulary describes: 2 since 3-Tally Sheet 1.1.0 (roadmap D234, D243). A host still accepts a
     * plugin of version 1 ([MIN_CONTRACT_VERSION]) and keeps to version 1 with it.
     * zh-CN: 本词汇描述的最新版本: 自 3-Tally Sheet 1.1.0 起为 2 (路线图 D234, D243). 宿主仍接受版本 1 ([MIN_CONTRACT_VERSION]) 的插件, 并与其按版本 1 工作.
     */
    const val CONTRACT_VERSION = 2
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = 2

    fun supportsContractVersion(version: Int): Boolean = version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    // Common keys. zh-CN: 通用键.

    /** Int: contract version of the writer (every request and answer). zh-CN: 写入方的契约版本 (每个请求与应答). */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    /** String: optional caller-chosen id echoed back in the answer of the same call. zh-CN: 可选, 调用方自选的 id, 同一调用的应答原样带回. */
    const val KEY_REQUEST_ID = "requestId"

    /** String: an `XlsxErrorCodes` code (failed answers, `onError` bundles). zh-CN: 错误码 (失败应答, `onError`). */
    const val KEY_ERROR_CODE = "errorCode"

    /** String: human-readable detail, at most [MAX_ERROR_MESSAGE_BYTES]. zh-CN: 可读的错误详情, 不超过 [MAX_ERROR_MESSAGE_BYTES]. */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    /** String, optional: class and message of the underlying exception, for diagnostics. zh-CN: 可选, 底层异常的类名与消息, 用于诊断. */
    const val KEY_ERROR_CAUSE = "errorCause"

    /** String, optional: sheet the error refers to. zh-CN: 可选, 错误所在的 sheet. */
    const val KEY_ERROR_SHEET = "errorSheet"

    /** String, optional: A1 cell or range the error refers to. zh-CN: 可选, 错误所在的 A1 单元格或区域. */
    const val KEY_ERROR_REF = "errorRef"

    /** String: operation of an [IXlsxPlugin.run] request, one of [XlsxOps.RUN]. zh-CN: [IXlsxPlugin.run] 请求的操作名, [XlsxOps.RUN] 之一. */
    const val KEY_OP = "op"

    /** Long: id of an asynchronous operation, unique within the plugin process. zh-CN: 异步操作的 id, 在插件进程内唯一. */
    const val KEY_OP_ID = "opId"

    /** String: JSON document of a finished operation (`SheetResult`, sniff result and so on). zh-CN: 已完成操作的 JSON 文档. */
    const val KEY_RESULT = "result"

    /** String: JSON document of a workbook (`SheetFileInfo` plus the open mode). zh-CN: 工作簿的 JSON 文档. */
    const val KEY_INFO = "info"

    /** String: JSON document of one sheet (dimension, merges, freeze, hidden and so on). zh-CN: 单个 sheet 的 JSON 文档. */
    const val KEY_SHEET_INFO = "sheetInfo"

    // Opening and formats. zh-CN: 打开与格式.

    /** String: file name of the source as the host knows it (format detection and messages). zh-CN: 宿主所知的源文件名 (格式判断与消息). */
    const val KEY_DISPLAY_NAME = "displayName"

    /** String array: file names of the inputs of a [IXlsxPlugin.run] request, in input order. zh-CN: run 请求各输入的文件名, 与输入顺序一致. */
    const val KEY_DISPLAY_NAMES = "displayNames"

    /** String: password of an encrypted workbook, or the password to encrypt with. zh-CN: 加密工作簿的密码, 或加密时使用的密码. */
    const val KEY_PASSWORD = "password"

    /** String array: passwords of the inputs of a merge, in input order (null entries for plain inputs). zh-CN: 合并各输入的密码, 与输入顺序一致. */
    const val KEY_PASSWORDS = "passwords"

    /**
     * String: password of the output of a merge (roadmap appendix D Q31 (c), D113, added to contract 1 without a version
     * change). Absent: a workbook output is encrypted with the password of the first input opened with one, with a warning,
     * and a csv or tsv output is plain, with a warning (Q31 (a)); a non-empty string encrypts a workbook output (agile for
     * xlsx and xlsm, RC4 for xls) and fails with `INVALID_ARGUMENT` for a csv or tsv output; a present key with a null value
     * or an empty string writes a plain output without a warning.
     * zh-CN: 合并输出的密码 (路线图附录 D Q31 (c), D113, 不改版本地加入契约 1). 缺省时工作簿输出用第一个带密码打开的输入的密码加密并附警告, csv / tsv 输出为明文并附警告
     * (Q31 (a)); 非空字符串加密工作簿输出 (xlsx 与 xlsm 用 agile, xls 用 RC4), csv / tsv 输出时报 `INVALID_ARGUMENT`; 键存在且值为 null 或空串时输出明文, 不附警告.
     */
    const val KEY_OUTPUT_PASSWORD = "outputPassword"

    /** String: target format, one of [FORMATS]. zh-CN: 目标格式, [FORMATS] 之一. */
    const val KEY_FORMAT = "format"

    /** String, optional: format of the source when the name does not tell it. zh-CN: 可选, 文件名无法判断时源文件的格式. */
    const val KEY_SOURCE_FORMAT = "sourceFormat"

    /** String: open mode, one of [MODES]. zh-CN: 打开模式, [MODES] 之一. */
    const val KEY_MODE = "mode"

    /** String: text encoding of csv / tsv (target encoding of a recode). zh-CN: csv / tsv 的文本编码 (转码时为目标编码). */
    const val KEY_ENCODING = "encoding"

    /** String: source encoding of a recode (absent means detected). zh-CN: 转码的源编码 (缺省为自动探测). */
    const val KEY_SOURCE_ENCODING = "sourceEncoding"

    /** String: one-character csv delimiter. zh-CN: csv 分隔符, 一个字符. */
    const val KEY_DELIMITER = "delimiter"

    /** Boolean: write a byte order mark (csv / tsv). zh-CN: 写入字节顺序标记 (csv / tsv). */
    const val KEY_BOM = "bom"

    /**
     * Boolean: the host can map [android.os.SharedMemory] (API 27+) and accepts chunks in [KEY_CHUNK_MEMORY]; false or absent
     * means chunks travel through descriptors (roadmap D31).
     * zh-CN: 宿主可映射 [android.os.SharedMemory] (API 27+), 接受 [KEY_CHUNK_MEMORY] 里的行块; false 或缺省表示行块走描述符 (路线图 D31).
     */
    const val KEY_SHARED_MEMORY = "sharedMemory"

    // Reading. zh-CN: 读取.

    /** String: sheet name. zh-CN: sheet 名称. */
    const val KEY_SHEET = "sheet"

    /** Int: 1-based sheet index, used when [KEY_SHEET] is absent; both absent means the first visible sheet. zh-CN: 1 基 sheet 序号, [KEY_SHEET] 缺省时使用; 两者都缺省时为第一个可见 sheet. */
    const val KEY_SHEET_INDEX = "sheetIndex"

    /** String: A1 range. zh-CN: A1 区域. */
    const val KEY_RANGE = "range"

    /**
     * Boolean: the first row holds column names (read: rows become objects; merge / dedupe / sort: keep the row). On
     * `writeRows` true writes a header row first; on the writer `addSheet` false writes no header row, so object rows are
     * written by the [KEY_HEADER_NAMES] (column order only) or by the keys of the first object row (absent or true keeps the
     * header row; roadmap appendix D Q12 (b), added to contract 1 without a version change). On `planSplit` by rows or by
     * column, absent or true repeats row 1 as the header atop each output; false treats row 1 as a data row (roadmap
     * appendix D Q30 (b), D112); a split by sheet ignores it.
     * zh-CN: 首行是列名 (读取: 行成为对象; merge / dedupe / sort: 保留该行). 在 `writeRows` 上为 true 时先写表头行; 在写入器 `addSheet` 上为 false 时不写表头行,
     * 对象行按 [KEY_HEADER_NAMES] (只定列序) 或第一个对象行的键写入 (缺省或 true 时保留表头行; 路线图附录 D Q12 (b), 不改版本地加入契约 1). 在按行或按列的
     * `planSplit` 上, 缺省或 true 时第 1 行作为表头在每个输出顶部重复; false 时第 1 行按数据行处理 (路线图附录 D Q30 (b), D112); 按 sheet 拆分时忽略.
     */
    const val KEY_HEADER = "header"

    /**
     * String array: column names written as the first row; with [KEY_HEADER] false (writer `addSheet`) or without it
     * (`writeRows`) they only fix the column order of object rows.
     * zh-CN: 作为首行写入的列名; [KEY_HEADER] 为 false (写入器 `addSheet`) 或缺省 (`writeRows`) 时只固定对象行的列序.
     */
    const val KEY_HEADER_NAMES = "headerNames"

    /** Boolean: answer cells as `CellDetail` objects instead of values. zh-CN: 单元格以 `CellDetail` 对象而不是值应答. */
    const val KEY_CELLS = "cells"

    /** Boolean: answer the displayed text instead of typed values. zh-CN: 应答显示文本而不是类型化的值. */
    const val KEY_FORMATTED = "formatted"

    /** Boolean: keep blank rows. zh-CN: 保留空行. */
    const val KEY_BLANK_ROWS = "blankRows"

    /** Boolean: trim text values. zh-CN: 去掉文本值两端的空白. */
    const val KEY_TRIM = "trim"

    /** Int: largest number of rows (read) or results (find). zh-CN: 最多行数 (读取) 或结果数 (查找). */
    const val KEY_LIMIT = "limit"

    /**
     * Int: 1-based first row (inclusive); on a `writeRows` that carries [WRITE_LAYOUT_KEYS], the first sheet row of the whole
     * write the layout covers.
     * zh-CN: 1 基首行 (含); 在带 [WRITE_LAYOUT_KEYS] 的 `writeRows` 上, 为版式所覆盖的整次写入的首个工作表行.
     */
    const val KEY_FROM = "from"

    /** Int: 1-based last row (inclusive). zh-CN: 1 基末行 (含). */
    const val KEY_TO = "to"

    /** Int: rows per streamed chunk, at most [ROW_CHUNK_ROWS]. zh-CN: 每个流式行块的行数, 不超过 [ROW_CHUNK_ROWS]. */
    const val KEY_BATCH = "batch"

    /** Boolean: parse numeric csv text into numbers. zh-CN: 把 csv 数字文本解析为数字. */
    const val KEY_PARSE_NUMBERS = "parseNumbers"

    /** Boolean: parse `true` / `false` csv text into booleans. zh-CN: 把 csv 的 `true` / `false` 文本解析为布尔值. */
    const val KEY_PARSE_BOOLEANS = "parseBooleans"

    // Row chunks (roadmap D31). zh-CN: 行块 (路线图 D31).

    /** SharedMemory: a chunk mapped read-only by the receiver. zh-CN: 接收方只读映射的行块. */
    const val KEY_CHUNK_MEMORY = "chunkMemory"

    /** ParcelFileDescriptor: a chunk in an unlinked temporary file, read from offset 0 (streamed chunks only). zh-CN: 已解除链接的临时文件中的行块, 从偏移 0 读取 (仅流式行块). */
    const val KEY_CHUNK_FD = "chunkFd"

    /** Int: length in bytes of the UTF-8 JSON chunk. zh-CN: UTF-8 JSON 行块的字节长度. */
    const val KEY_CHUNK_BYTES = "chunkBytes"

    /** Int: 0-based index of the chunk within its operation. zh-CN: 行块在所属操作中的 0 基序号. */
    const val KEY_CHUNK_INDEX = "chunkIndex"

    /** Int: number of chunks of the operation, -1 when unknown. zh-CN: 操作的行块总数, 未知时为 -1. */
    const val KEY_CHUNK_COUNT = "chunkCount"

    /** Int: 1-based sheet row of the first row of a chunk (write: first target row). zh-CN: 行块首行在 sheet 中的 1 基行号 (写入时为目标首行). */
    const val KEY_ROW_START = "rowStart"

    /** Int: rows in the chunk. zh-CN: 行块中的行数. */
    const val KEY_ROW_COUNT = "rowCount"

    /** Boolean: [IXlsxWorkbook.readRows] stopped early; continue from [KEY_NEXT_ROW]. zh-CN: readRows 提前截断, 从 [KEY_NEXT_ROW] 继续. */
    const val KEY_HAS_MORE = "hasMore"

    /** Int: 1-based row to continue from. zh-CN: 继续读取的 1 基行号. */
    const val KEY_NEXT_ROW = "nextRow"

    // Writing and styles (roadmap appendix B.7). zh-CN: 写入与样式 (路线图附录 B.7).

    /** String: JSON `{ header, body, columns: { A: spec } }`. zh-CN: JSON `{ header, body, columns: { A: spec } }`. */
    const val KEY_STYLES = "styles"

    /** String: JSON style spec. zh-CN: JSON 样式规格. */
    const val KEY_STYLE = "style"

    /** Int: id of a style registered in the workbook. zh-CN: 已在工作簿中注册的样式 id. */
    const val KEY_STYLE_ID = "styleId"

    /**
     * String: JSON object of column widths keyed by column letter (`"auto"` for automatic width); on `writeRows` the only key
     * may be [WRITTEN_COLUMNS].
     * zh-CN: 以列字母为键的列宽 JSON 对象 (`"auto"` 为自动列宽); 在 `writeRows` 上唯一的键也可以是 [WRITTEN_COLUMNS].
     */
    const val KEY_COLUMN_WIDTHS = "columnWidths"

    /** String: JSON object of row heights keyed by 1-based row number. zh-CN: 以 1 基行号为键的行高 JSON 对象. */
    const val KEY_ROW_HEIGHTS = "rowHeights"

    /** String: JSON array of A1 ranges to merge. zh-CN: 要合并的 A1 区域 JSON 数组. */
    const val KEY_MERGES = "merges"

    /** String: JSON `{ rows, cols }` of the frozen pane. zh-CN: 冻结窗格的 JSON `{ rows, cols }`. */
    const val KEY_FREEZE = "freeze"

    /** String: A1 range of the auto filter, or [AUTO_FILTER_USED_RANGE]. zh-CN: 自动筛选的 A1 区域, 或 [AUTO_FILTER_USED_RANGE]. */
    const val KEY_AUTO_FILTER = "autoFilter"

    /** String: number format applied to written dates. zh-CN: 写入日期使用的数字格式. */
    const val KEY_DATE_FORMAT = "dateFormat"

    /** Boolean: text starting with `=` is written as a formula. zh-CN: 以 `=` 开头的文本按公式写入. */
    const val KEY_FORMULAS = "formulas"

    /** Boolean: evaluate formulas before saving. zh-CN: 保存前计算公式. */
    const val KEY_EVALUATE = "evaluate"

    /** Boolean: create the file or sheet when an append target does not exist. zh-CN: 追加目标不存在时新建文件或 sheet. */
    const val KEY_CREATE_IF_MISSING = "createIfMissing"

    // Cells. zh-CN: 单元格.

    /** String: A1 cell reference. zh-CN: A1 单元格引用. */
    const val KEY_REF = "ref"

    /** String: JSON of one value, or of a `CellDetail` when [KEY_CELLS] is set (`getCell` answer). zh-CN: 单个值的 JSON, [KEY_CELLS] 时为 `CellDetail` (getCell 应答). */
    const val KEY_VALUE = "value"

    /** String: JSON array of `{ ref, v, f, style }` entries (`setCells`), at most [MAX_DOCUMENT_BYTES]. zh-CN: `{ ref, v, f, style }` 条目的 JSON 数组 (setCells), 不超过 [MAX_DOCUMENT_BYTES]. */
    const val KEY_ENTRIES = "entries"

    // Find. zh-CN: 查找.

    /** String: text or pattern to find. zh-CN: 要查找的文本或模式. */
    const val KEY_KEYWORD = "keyword"

    /** Boolean: [KEY_KEYWORD] is a regular expression. zh-CN: [KEY_KEYWORD] 是正则表达式. */
    const val KEY_REGEX = "regex"

    /** Boolean: match case. zh-CN: 区分大小写. */
    const val KEY_CASE_SENSITIVE = "caseSensitive"

    /** Int: number of results to skip. zh-CN: 跳过的结果数. */
    const val KEY_OFFSET = "offset"

    /** String: JSON array of `{ sheet, ref, row, col, text }` matches. zh-CN: 匹配项 `{ sheet, ref, row, col, text }` 的 JSON 数组. */
    const val KEY_RESULTS = "results"

    // Conditional formats and validations (roadmap D37). zh-CN: 条件格式与数据有效性 (路线图 D37).

    /** String: [RULE_CONDITIONAL_FORMAT] or [RULE_VALIDATION]. zh-CN: [RULE_CONDITIONAL_FORMAT] 或 [RULE_VALIDATION]. */
    const val KEY_RULE_KIND = "ruleKind"

    /** String: JSON rule spec. zh-CN: JSON 规则规格. */
    const val KEY_RULE = "rule"

    /** String: JSON array of `{ range, rule }` entries (`getRules` answer). zh-CN: `{ range, rule }` 条目的 JSON 数组 (getRules 应答). */
    const val KEY_RULES = "rules"

    // Sheet structure. zh-CN: sheet 结构.

    /** String: one of [SHEET_OPS]. zh-CN: [SHEET_OPS] 之一. */
    const val KEY_SHEET_OP = "sheetOp"

    /** String: new sheet name (add / rename / copy, writer `addSheet`). zh-CN: 新的 sheet 名称. */
    const val KEY_NAME = "name"

    /** Int: 1-based target sheet position (add / move). zh-CN: 1 基目标 sheet 位置 (add / move). */
    const val KEY_INDEX = "index"

    /** Boolean: hide the sheet. zh-CN: 隐藏 sheet. */
    const val KEY_HIDDEN = "hidden"

    // Rows and columns. zh-CN: 行与列.

    /** String: one of [ROW_COLUMN_OPS]. zh-CN: [ROW_COLUMN_OPS] 之一. */
    const val KEY_ROW_COLUMN_OP = "rowColumnOp"

    /** Int: 1-based first row or column of an insertion or deletion. zh-CN: 插入或删除的 1 基首行或首列. */
    const val KEY_AT = "at"

    /** Int: number of rows or columns (insert / delete), or rows per output (split by rows). zh-CN: 行数或列数 (插入 / 删除), 或每个输出的行数 (按行拆分). */
    const val KEY_COUNT = "count"

    /** String: column letter (sort, column width, split by column). zh-CN: 列字母 (排序, 列宽, 按列拆分). */
    const val KEY_COLUMN = "column"

    /** Int array: 1-based column numbers (dedupe keys, viewer columns). zh-CN: 1 基列号 (去重键, 查看器显示列). */
    const val KEY_COLUMNS = "columns"

    /** Boolean: sort descending. zh-CN: 降序排序. */
    const val KEY_DESC = "desc"

    /**
     * Boolean: the sorted range starts with a header row that stays in place; on a `writeRows` that carries
     * [WRITE_LAYOUT_KEYS], the row [KEY_FROM] of the write is a header row.
     * zh-CN: 排序区域以表头行开头, 表头不动; 在带 [WRITE_LAYOUT_KEYS] 的 `writeRows` 上, 表示该次写入的 [KEY_FROM] 行是表头行.
     */
    const val KEY_HAS_HEADER = "hasHeader"

    // Sheet properties. zh-CN: sheet 属性.

    /** String: one of [PROPS]. zh-CN: [PROPS] 之一. */
    const val KEY_PROP = "prop"

    /** Double: column width in characters, or image width in pixels. zh-CN: 列宽 (字符数), 或图片宽度 (像素). */
    const val KEY_WIDTH = "width"

    /** Boolean: size the column to its content. zh-CN: 列宽随内容自动调整. */
    const val KEY_AUTO_WIDTH = "autoWidth"

    /** Double: row height in points, or image height in pixels. zh-CN: 行高 (磅), 或图片高度 (像素). */
    const val KEY_HEIGHT = "height"

    /** Int: frozen rows; row count in viewer state. zh-CN: 冻结行数; 查看器状态中的总行数. */
    const val KEY_ROWS = "rows"

    /** Int: frozen columns; column count in viewer state. zh-CN: 冻结列数; 查看器状态中的总列数. */
    const val KEY_COLS = "cols"

    /** String: hyperlink target. zh-CN: 超链接目标. */
    const val KEY_URL = "url"

    /** String: hyperlink label. zh-CN: 超链接显示文本. */
    const val KEY_LABEL = "label"

    /** String: comment text. zh-CN: 批注内容. */
    const val KEY_TEXT = "text"

    /** String: comment author. zh-CN: 批注作者. */
    const val KEY_AUTHOR = "author"

    /** String: A1 cell of the top-left image anchor. zh-CN: 图片左上锚点的 A1 单元格. */
    const val KEY_ANCHOR_FROM = "anchorFrom"

    /** String: A1 cell of the bottom-right image anchor. zh-CN: 图片右下锚点的 A1 单元格. */
    const val KEY_ANCHOR_TO = "anchorTo"

    // Split, merge, dedupe. zh-CN: 拆分, 合并, 去重.

    /** String: one of [SPLIT_BY]. zh-CN: [SPLIT_BY] 之一. */
    const val KEY_BY = "by"

    /** String: output name pattern with `{name}`, `{index}` and `{value}` placeholders. zh-CN: 输出文件名模式, 占位符 `{name}`, `{index}`, `{value}`. */
    const val KEY_NAME_PATTERN = "namePattern"

    /** String array: output file names of a split plan, in output order. zh-CN: 拆分计划的输出文件名, 与输出顺序一致. */
    const val KEY_PLAN = "plan"

    /** String: id of a split plan, valid until the workbook closes or the next plan. zh-CN: 拆分计划的 id, 在工作簿关闭或下一个计划之前有效. */
    const val KEY_PLAN_ID = "planId"

    /** String: one of [MERGE_MODES]. zh-CN: [MERGE_MODES] 之一. */
    const val KEY_MERGE_MODE = "mergeMode"

    /** String array: sheet names of a sheets-mode merge, in input order. zh-CN: 按 sheet 合并时各输入的 sheet 名称, 与输入顺序一致. */
    const val KEY_SHEET_NAMES = "sheetNames"

    /** String: one of [KEEPS]. zh-CN: [KEEPS] 之一. */
    const val KEY_KEEP = "keep"

    /** Int: rows removed by a dedupe. zh-CN: 去重删除的行数. */
    const val KEY_REMOVED = "removed"

    // Viewer sessions (roadmap D12, D32). zh-CN: 查看器会话 (路线图 D12, D32).

    /** String: viewer title. zh-CN: 查看器标题. */
    const val KEY_TITLE = "title"

    /**
     * Boolean or one of [SELECTABLES] (roadmap appendix D Q35 (a), D111, added to contract 1 without a version change): what
     * the user can select, reported through `onSelect`; true means [SELECTABLE_ROW], false and absent [SELECTABLE_NONE].
     * zh-CN: 布尔值或 [SELECTABLES] 之一 (路线图附录 D Q35 (a), D111, 不改版本地加入契约 1): 用户可选中的对象, 经 `onSelect` 回报; true 等于 [SELECTABLE_ROW],
     * false 与缺省等于 [SELECTABLE_NONE].
     */
    const val KEY_SELECTABLE = "selectable"

    /**
     * String: token of the visible viewer session an `openViewer` takes over (roadmap appendix D Q36 (b), D114, added to
     * contract 1 without a version change; only for a plugin with [FEATURE_VIEWER_REPLACE]). When it is the current session,
     * claimed and visible, the new session goes to that viewer at once (claimed, no Activity start) and the old one closes
     * with [REASON_REPLACED] while the viewer stays; otherwise `openViewer` fails with `SESSION_CLOSED` and changes no session.
     * zh-CN: `openViewer` 要接管的可见查看器会话的令牌 (路线图附录 D Q36 (b), D114, 不改版本地加入契约 1; 仅用于具备 [FEATURE_VIEWER_REPLACE] 的插件). 它是
     * 当前会话, 已被领取且可见时, 新会话立即交给该查看器 (视为已领取, 不启动 Activity), 旧会话以 [REASON_REPLACED] 关闭, 查看器保留; 否则 `openViewer` 以
     * `SESSION_CLOSED` 失败, 不改动任何会话.
     */
    const val KEY_REPLACE_TOKEN = "replaceToken"

    /**
     * String: JSON array of viewer column specs `[{key, title, width, align}]` (roadmap Q21 (a)); `key` is a property name of
     * object rows, or a column letter / 1-based number; `align` is `left`, `center` or `right`. Takes precedence over [KEY_COLUMNS].
     * zh-CN: 查看器列规格的 JSON 数组 `[{key, title, width, align}]` (路线图 Q21 (a)); `key` 是对象行的属性名, 或列字母 / 1 基列号; `align` 为 `left`,
     * `center` 或 `right`. 优先于 [KEY_COLUMNS].
     */
    const val KEY_COLUMN_SPECS = "columnSpecs"

    /** String: [SOURCE_FILE] or [SOURCE_ROWS]. zh-CN: [SOURCE_FILE] 或 [SOURCE_ROWS]. */
    const val KEY_SOURCE_KIND = "sourceKind"

    /** String: session token, the only extra of the viewer intent. zh-CN: 会话令牌, 查看器 Intent 的唯一 extra. */
    const val KEY_TOKEN = "token"

    /** Boolean: also finish the viewer Activity when closing the session. zh-CN: 关闭会话时同时结束查看器 Activity. */
    const val KEY_FINISH = "finish"

    /** Boolean: the viewer Activity has claimed the session and is in the foreground. zh-CN: 查看器 Activity 已领取会话且在前台. */
    const val KEY_VISIBLE = "visible"

    /** Int: 1-based row. zh-CN: 1 基行号. */
    const val KEY_ROW = "row"

    /** Int: 1-based column. zh-CN: 1 基列号. */
    const val KEY_COL = "col"

    /** String: JSON array of the values of the selected row. zh-CN: 选中行各值的 JSON 数组. */
    const val KEY_VALUES = "values"

    /** String: one of [REASONS]. zh-CN: [REASONS] 之一. */
    const val KEY_REASON = "reason"

    // Progress (roadmap D47). zh-CN: 进度 (路线图 D47).

    /** Int: 0-100, or -1 when unknown. zh-CN: 0-100, 未知时为 -1. */
    const val KEY_PERCENT = "percent"

    /** String: plugin-defined stage name, for display only. zh-CN: 插件定义的阶段名, 仅用于显示. */
    const val KEY_STAGE = "stage"

    /** Long: units done. zh-CN: 已完成的数量. */
    const val KEY_CURRENT = "current"

    /** Long: units in total, or -1 when unknown. zh-CN: 总数量, 未知时为 -1. */
    const val KEY_TOTAL = "total"

    // Contract version 2: template fill (roadmap D238, D253). zh-CN: 契约版本 2: 模板填充 (路线图 D238, D253).

    /**
     * String: the data of a `fill` as a JSON object (script values as in row chunks, dates as `{"$d": epochMillis}`), inline
     * when its UTF-8 form is at most [MAX_DOCUMENT_BYTES]. Absent: the data travels as the second input of the run, a UTF-8
     * JSON object read from offset 0 to the end, at most [MAX_INPUT_DOCUMENT_BYTES].
     * zh-CN: `fill` 的数据, JSON 对象 (脚本值的编码同行块, 日期为 `{"$d": epochMillis}`), UTF-8 形式不超过 [MAX_DOCUMENT_BYTES] 时随请求发送. 缺省时数据作为
     * run 的第二个输入, 是从偏移 0 读到末尾的 UTF-8 JSON 对象, 不超过 [MAX_INPUT_DOCUMENT_BYTES].
     */
    const val KEY_DATA = "data"

    /**
     * String array: the image references of a `fill` (each string exactly as it appears in the data, as a plain value or
     * as the `path` of an image object), one per image input and in input order; the image inputs follow the template and
     * the data input. At most [MAX_FILL_IMAGES] entries.
     * zh-CN: `fill` 的图片引用 (每个字符串与数据中的写法完全一致, 可以是普通值, 也可以是图片对象的 `path`), 每个图片输入一项, 与输入顺序一致; 图片输入排在模板与数据输入之后.
     * 至多 [MAX_FILL_IMAGES] 项.
     */
    const val KEY_IMAGES = "images"

    /** String: one of [MISSINGS], what a `fill` does with a path the data lacks (default [MISSING_BLANK]). zh-CN: [MISSINGS] 之一, `fill` 遇到数据中缺失的路径时的处理 (默认 [MISSING_BLANK]). */
    const val KEY_MISSING = "missing"

    // Contract version 2: render to image (roadmap D237, D252). zh-CN: 契约版本 2: 表格转图片 (路线图 D237, D252).

    /**
     * Double: pixels per dp of the rendered sheet, [MIN_RENDER_SCALE] to [MAX_RENDER_SCALE] (default 1). zh-CN: 渲染时每 dp 的像素数, [MIN_RENDER_SCALE] 到
     * [MAX_RENDER_SCALE] (默认 1).
     */
    const val KEY_SCALE = "scale"

    /** Boolean: draw the column letters and row numbers (script option `headers`, default false). zh-CN: 绘制列字母与行号 (脚本选项 `headers`, 默认 false). */
    const val KEY_HEADINGS = "headings"

    /** Boolean: draw the grid lines (default true). zh-CN: 绘制网格线 (默认 true). */
    const val KEY_GRID_LINES = "gridLines"

    /** String: background color `#RRGGBB` or `#AARRGGBB` (default `#FFFFFF`). zh-CN: 背景色 `#RRGGBB` 或 `#AARRGGBB` (默认 `#FFFFFF`). */
    const val KEY_BACKGROUND = "background"

    /** String: one of [IMAGE_FORMATS] (script option `format`, default [IMAGE_FORMAT_PNG]). zh-CN: [IMAGE_FORMATS] 之一 (脚本选项 `format`, 默认 [IMAGE_FORMAT_PNG]). */
    const val KEY_IMAGE_FORMAT = "imageFormat"

    /** Int: 0-100, quality of a jpg or webp image (default [DEFAULT_RENDER_QUALITY]). zh-CN: 0-100, jpg 或 webp 图片的质量 (默认 [DEFAULT_RENDER_QUALITY]). */
    const val KEY_QUALITY = "quality"

    /** Boolean: cut a render that exceeds the ceilings into pages by rows (script option `pages`). zh-CN: 超出上限的渲染按行切成多页 (脚本选项 `pages`). */
    const val KEY_PAGES = "pages"

    /** Int: largest number of data rows per page (with [KEY_PAGES]). zh-CN: 每页最多的数据行数 (配合 [KEY_PAGES]). */
    const val KEY_MAX_ROWS = "maxRows"

    /** Int: largest page height in pixels (with [KEY_PAGES]; never above [MAX_RENDER_SIDE]). zh-CN: 每页的最大像素高度 (配合 [KEY_PAGES]; 不超过 [MAX_RENDER_SIDE]). */
    const val KEY_MAX_HEIGHT = "maxHeight"

    /**
     * Int: the first rows of the range repeated atop every page after the first (with [KEY_PAGES]); absent means the frozen
     * rows that lie in the range, 0 none.
     * zh-CN: 区域开头在第一页之后的每页顶部重复的行数 (配合 [KEY_PAGES]); 缺省为位于区域内的冻结行数, 0 表示不重复.
     */
    const val KEY_REPEAT_ROWS = "repeatRows"

    /** String: file name of the output the script named, the stem of the page names of a plan (`report.png` -> `report-1.png`). zh-CN: 脚本给出的输出文件名, 分页清单页名的主名. */
    const val KEY_OUTPUT_NAME = "outputName"

    /**
     * String: JSON array of the pages of a render plan, `[{"index", "name", "range", "width", "height"}]` in output order
     * (`planRenderImage` answer). zh-CN: 渲染清单各页的 JSON 数组 `[{"index", "name", "range", "width", "height"}]`, 与输出顺序一致 (`planRenderImage` 应答).
     */
    const val KEY_RENDER_PLAN = "renderPlan"

    /**
     * Double: in a `LIMIT_EXCEEDED` error of `planRenderImage` or `renderImage`, the largest scale at which the render fits
     * one image (absent when even [MIN_RENDER_SCALE] does not fit).
     * zh-CN: 在 `planRenderImage` 或 `renderImage` 的 `LIMIT_EXCEEDED` 错误中, 渲染能放进单张图片的最大 scale (连 [MIN_RENDER_SCALE] 都放不下时缺省).
     */
    const val KEY_MAX_SCALE = "maxScale"

    // Contract version 2: charts (roadmap D236, D248). zh-CN: 契约版本 2: 图表 (路线图 D236, D248).

    /** String: JSON chart spec (roadmap appendix B.9; on `updateChart` the keys to change). zh-CN: JSON 图表规格 (路线图附录 B.9; 在 `updateChart` 上为要修改的键). */
    const val KEY_CHART = "chart"

    /** String: JSON array of `ChartInfo` documents of a sheet (`getCharts` answer). zh-CN: sheet 的 `ChartInfo` 文档的 JSON 数组 (`getCharts` 应答). */
    const val KEY_CHARTS = "charts"

    // Closed value sets. zh-CN: 闭集合.

    const val FORMAT_XLSX = "xlsx"
    const val FORMAT_XLSM = "xlsm"
    const val FORMAT_XLS = "xls"
    const val FORMAT_CSV = "csv"
    const val FORMAT_TSV = "tsv"

    /**
     * OpenDocument spreadsheet (contract version 2, roadmap D233, D245): readable and writable when the plugin lists it in
     * `xlsxFormatsRead` / `xlsxFormatsWrite`; never a target of `createWriter`.
     * zh-CN: OpenDocument 电子表格 (契约版本 2, 路线图 D233, D245): 插件在 `xlsxFormatsRead` / `xlsxFormatsWrite` 中列出时可读可写; 不能作为 `createWriter` 的目标.
     */
    const val FORMAT_ODS = "ods"

    /** Formats of contract version 1 first, then [FORMAT_ODS]. zh-CN: 先是契约版本 1 的格式, 然后是 [FORMAT_ODS]. */
    val FORMATS: Set<String> = linkedSetOf(FORMAT_XLSX, FORMAT_XLSM, FORMAT_XLS, FORMAT_CSV, FORMAT_TSV, FORMAT_ODS)

    /** Let the plugin pick [MODE_FULL] or [MODE_STREAM] by size (roadmap D7). zh-CN: 由插件按大小选择 [MODE_FULL] 或 [MODE_STREAM] (路线图 D7). */
    const val MODE_AUTO = "auto"
    const val MODE_FULL = "full"
    const val MODE_STREAM = "stream"

    val MODES: Set<String> = linkedSetOf(MODE_AUTO, MODE_FULL, MODE_STREAM)

    /** The user closed the viewer. zh-CN: 用户关闭了查看器. */
    const val REASON_CLOSED = "closed"

    /** A newer viewer session replaced this one. zh-CN: 更新的查看器会话取代了本会话. */
    const val REASON_REPLACED = "replaced"

    /** No Activity claimed the session within [VIEWER_CLAIM_TIMEOUT_MS]. zh-CN: 在 [VIEWER_CLAIM_TIMEOUT_MS] 内没有 Activity 领取会话. */
    const val REASON_TIMEOUT = "timeout"

    /** The host closed the session. zh-CN: 宿主关闭了会话. */
    const val REASON_FINISHED = "finished"

    val REASONS: Set<String> = linkedSetOf(REASON_CLOSED, REASON_REPLACED, REASON_TIMEOUT, REASON_FINISHED)

    const val SOURCE_FILE = "file"
    const val SOURCE_ROWS = "rows"

    val SOURCE_KINDS: Set<String> = linkedSetOf(SOURCE_FILE, SOURCE_ROWS)

    const val RULE_CONDITIONAL_FORMAT = "conditionalFormat"
    const val RULE_VALIDATION = "validation"

    val RULE_KINDS: Set<String> = linkedSetOf(RULE_CONDITIONAL_FORMAT, RULE_VALIDATION)

    const val SHEET_OP_ADD = "add"
    const val SHEET_OP_REMOVE = "remove"
    const val SHEET_OP_RENAME = "rename"
    const val SHEET_OP_COPY = "copy"
    const val SHEET_OP_MOVE = "move"
    const val SHEET_OP_SET_HIDDEN = "setHidden"

    val SHEET_OPS: Set<String> = linkedSetOf(SHEET_OP_ADD, SHEET_OP_REMOVE, SHEET_OP_RENAME, SHEET_OP_COPY, SHEET_OP_MOVE, SHEET_OP_SET_HIDDEN)

    const val ROW_COLUMN_OP_INSERT_ROWS = "insertRows"
    const val ROW_COLUMN_OP_DELETE_ROWS = "deleteRows"
    const val ROW_COLUMN_OP_INSERT_COLUMNS = "insertColumns"
    const val ROW_COLUMN_OP_DELETE_COLUMNS = "deleteColumns"
    const val ROW_COLUMN_OP_CLEAR = "clear"
    const val ROW_COLUMN_OP_SORT = "sort"

    val ROW_COLUMN_OPS: Set<String> = linkedSetOf(
        ROW_COLUMN_OP_INSERT_ROWS,
        ROW_COLUMN_OP_DELETE_ROWS,
        ROW_COLUMN_OP_INSERT_COLUMNS,
        ROW_COLUMN_OP_DELETE_COLUMNS,
        ROW_COLUMN_OP_CLEAR,
        ROW_COLUMN_OP_SORT,
    )

    const val PROP_COLUMN_WIDTH = "columnWidth"
    const val PROP_ROW_HEIGHT = "rowHeight"
    const val PROP_MERGE = "merge"
    const val PROP_UNMERGE = "unmerge"
    const val PROP_FREEZE = "freeze"
    const val PROP_AUTO_FILTER = "autoFilter"
    const val PROP_HYPERLINK = "hyperlink"
    const val PROP_COMMENT = "comment"

    val PROPS: Set<String> = linkedSetOf(
        PROP_COLUMN_WIDTH,
        PROP_ROW_HEIGHT,
        PROP_MERGE,
        PROP_UNMERGE,
        PROP_FREEZE,
        PROP_AUTO_FILTER,
        PROP_HYPERLINK,
        PROP_COMMENT,
    )

    const val SPLIT_BY_SHEET = "sheet"
    const val SPLIT_BY_ROWS = "rows"
    const val SPLIT_BY_COLUMN = "column"

    val SPLIT_BY: Set<String> = linkedSetOf(SPLIT_BY_SHEET, SPLIT_BY_ROWS, SPLIT_BY_COLUMN)

    const val MERGE_MODE_SHEETS = "sheets"
    const val MERGE_MODE_ROWS = "rows"

    val MERGE_MODES: Set<String> = linkedSetOf(MERGE_MODE_SHEETS, MERGE_MODE_ROWS)

    const val KEEP_FIRST = "first"
    const val KEEP_LAST = "last"

    val KEEPS: Set<String> = linkedSetOf(KEEP_FIRST, KEEP_LAST)

    /** [KEY_SELECTABLE]: rows (also `true`). zh-CN: [KEY_SELECTABLE]: 选行 (等于 `true`). */
    const val SELECTABLE_ROW = "row"

    /** [KEY_SELECTABLE]: cells, `onSelect` carries the column. zh-CN: [KEY_SELECTABLE]: 选单元格, `onSelect` 带列号. */
    const val SELECTABLE_CELL = "cell"

    /** [KEY_SELECTABLE]: nothing (also `false`). zh-CN: [KEY_SELECTABLE]: 不可选 (等于 `false`). */
    const val SELECTABLE_NONE = "none"

    val SELECTABLES: Set<String> = linkedSetOf(SELECTABLE_ROW, SELECTABLE_CELL, SELECTABLE_NONE)

    /** [KEY_AUTO_FILTER] value: the range of the rows just written. zh-CN: [KEY_AUTO_FILTER] 取值: 刚写入的行所占区域. */
    const val AUTO_FILTER_USED_RANGE = "*"

    /**
     * [KEY_COLUMN_WIDTHS] key on `writeRows`: every column of the written block (`{"*": "auto"}`, the script value `'auto'`).
     * zh-CN: `writeRows` 上 [KEY_COLUMN_WIDTHS] 的键: 写入区块的每一列 (`{"*": "auto"}`, 即脚本值 `'auto'`).
     */
    const val WRITTEN_COLUMNS = "*"

    /**
     * Optional layout keys of `writeRows` (roadmap appendix D Q22 (b), added to contract 1 without a version change like
     * [KEY_COLUMN_SPECS]). The host sends them, with [KEY_FROM] and [KEY_HAS_HEADER], only on the last chunk of a sheet's
     * write; after writing that chunk the plugin applies them to the written block (rows [KEY_FROM] to the last row written,
     * columns 1 to the last used column of the sheet): `styles.body` to the rows below a header row, each `styles.columns`
     * entry to its column, `styles.header` to the header row, each overlaid on the existing cell style as `setStyles` with a
     * `range` does; then column widths, row heights, merges, freeze and the auto filter as `setSheetProps` applies them.
     * zh-CN: `writeRows` 的可选版式键 (路线图附录 D Q22 (b), 与 [KEY_COLUMN_SPECS] 一样追加到契约 1, 不改版本). 宿主只在一个 sheet 的最后一块随
     * [KEY_FROM] 与 [KEY_HAS_HEADER] 发送; 插件写完该块后应用到写入区块 ([KEY_FROM] 行到最后写入的行, 第 1 列到 sheet 最后使用的列): `styles.body`
     * 用于表头行以下的行, `styles.columns` 的每项用于其列, `styles.header` 用于表头行, 都像带 `range` 的 `setStyles` 那样叠加到单元格现有样式之上;
     * 然后按 `setSheetProps` 的方式应用列宽, 行高, 合并, 冻结与自动筛选.
     */
    val WRITE_LAYOUT_KEYS: Set<String> = linkedSetOf(KEY_STYLES, KEY_COLUMN_WIDTHS, KEY_ROW_HEIGHTS, KEY_MERGES, KEY_FREEZE, KEY_AUTO_FILTER)

    // Closed value sets of contract version 2. zh-CN: 契约版本 2 的闭集合.

    /** [KEY_MISSING]: write nothing (a lone placeholder leaves the cell blank). zh-CN: [KEY_MISSING]: 不写内容 (单独的占位符使单元格为空). */
    const val MISSING_BLANK = "blank"

    /** [KEY_MISSING]: keep the placeholder text. zh-CN: [KEY_MISSING]: 保留占位符原文. */
    const val MISSING_KEEP = "keep"

    /** [KEY_MISSING]: fail with `INVALID_ARGUMENT` naming the sheet and cell. zh-CN: [KEY_MISSING]: 以 `INVALID_ARGUMENT` 失败并指出 sheet 与单元格. */
    const val MISSING_ERROR = "error"

    val MISSINGS: Set<String> = linkedSetOf(MISSING_BLANK, MISSING_KEEP, MISSING_ERROR)

    /** `fit` of a template image object (roadmap appendix B.10): scale into the cell rectangle keeping the ratio. zh-CN: 模板图片对象的 `fit`: 保持比例缩放进单元格矩形. */
    const val IMAGE_FIT_CONTAIN = "contain"

    /** `fit`: cover the cell rectangle keeping the ratio, cropping the overflow. zh-CN: `fit`: 保持比例铺满单元格矩形, 裁去溢出部分. */
    const val IMAGE_FIT_COVER = "cover"

    /** `fit`: stretch to the cell rectangle. zh-CN: `fit`: 拉伸到单元格矩形. */
    const val IMAGE_FIT_STRETCH = "stretch"

    val IMAGE_FITS: Set<String> = linkedSetOf(IMAGE_FIT_CONTAIN, IMAGE_FIT_COVER, IMAGE_FIT_STRETCH)

    const val IMAGE_FORMAT_PNG = "png"
    const val IMAGE_FORMAT_JPG = "jpg"
    const val IMAGE_FORMAT_WEBP = "webp"

    val IMAGE_FORMATS: Set<String> = linkedSetOf(IMAGE_FORMAT_PNG, IMAGE_FORMAT_JPG, IMAGE_FORMAT_WEBP)

    /**
     * Keys that fix the pages of a render (roadmap D252): a `renderImage` with [KEY_PLAN_ID] carries the same values of them
     * as the `planRenderImage` that answered the plan, else it fails with `INVALID_ARGUMENT`. [KEY_SOURCE_KIND],
     * [KEY_HEADER], [KEY_COLUMNS], [KEY_COLUMN_SPECS] and [KEY_TITLE] only apply to a rows source.
     * zh-CN: 决定渲染分页的键 (路线图 D252): 带 [KEY_PLAN_ID] 的 `renderImage` 须带有与给出该清单的 `planRenderImage` 相同的取值, 否则以 `INVALID_ARGUMENT` 失败.
     * [KEY_SOURCE_KIND], [KEY_HEADER], [KEY_COLUMNS], [KEY_COLUMN_SPECS] 与 [KEY_TITLE] 只用于行数组来源.
     */
    val RENDER_LAYOUT_KEYS: Set<String> = linkedSetOf(
        KEY_SHEET,
        KEY_SHEET_INDEX,
        KEY_RANGE,
        KEY_SCALE,
        KEY_HEADINGS,
        KEY_PAGES,
        KEY_MAX_ROWS,
        KEY_MAX_HEIGHT,
        KEY_REPEAT_ROWS,
        KEY_OUTPUT_NAME,
        KEY_SOURCE_KIND,
        KEY_HEADER,
        KEY_COLUMNS,
        KEY_COLUMN_SPECS,
        KEY_TITLE,
    )

    /** Vertical columns (script `column`, Excel "column"). zh-CN: 纵向柱形图 (脚本 `column`, Excel 的 "柱形图"). */
    const val CHART_TYPE_COLUMN = "column"

    /** Horizontal bars (script `bar`, Excel "bar"). zh-CN: 横向条形图 (脚本 `bar`, Excel 的 "条形图"). */
    const val CHART_TYPE_BAR = "bar"
    const val CHART_TYPE_LINE = "line"
    const val CHART_TYPE_PIE = "pie"
    const val CHART_TYPE_DOUGHNUT = "doughnut"
    const val CHART_TYPE_AREA = "area"
    const val CHART_TYPE_SCATTER = "scatter"
    const val CHART_TYPE_RADAR = "radar"
    const val CHART_TYPE_BUBBLE = "bubble"

    /** Chart types a spec may name (roadmap D235, D248). zh-CN: 图表规格可用的类型 (路线图 D235, D248). */
    val CHART_TYPES: Set<String> = linkedSetOf(
        CHART_TYPE_COLUMN,
        CHART_TYPE_BAR,
        CHART_TYPE_LINE,
        CHART_TYPE_PIE,
        CHART_TYPE_DOUGHNUT,
        CHART_TYPE_AREA,
        CHART_TYPE_SCATTER,
        CHART_TYPE_RADAR,
        CHART_TYPE_BUBBLE,
    )

    /**
     * `type` of a `ChartInfo` for a chart outside [CHART_TYPES] (stock, surface, a combination the model cannot carry and so
     * on), with `supported` false; never valid in a spec.
     * zh-CN: [CHART_TYPES] 之外的图表 (股价图, 曲面图, 模型无法表达的组合等) 在 `ChartInfo` 中的 `type`, 此时 `supported` 为 false; 不能用于规格.
     */
    const val CHART_TYPE_OTHER = "other"

    const val CHART_LEGEND_RIGHT = "right"
    const val CHART_LEGEND_TOP = "top"
    const val CHART_LEGEND_BOTTOM = "bottom"
    const val CHART_LEGEND_LEFT = "left"

    /** Legend positions of a spec; `false` hides the legend. zh-CN: 规格的图例位置; `false` 隐藏图例. */
    val CHART_LEGENDS: Set<String> = linkedSetOf(CHART_LEGEND_RIGHT, CHART_LEGEND_TOP, CHART_LEGEND_BOTTOM, CHART_LEGEND_LEFT)

    /** `stacked` of a spec besides `false` and `true`: percent stacking. zh-CN: 规格的 `stacked` 在 `false` 与 `true` 之外的取值: 百分比堆叠. */
    const val CHART_STACKED_PERCENT = "percent"

    // Cell types of `CellDetail.t` (roadmap appendix B.6). zh-CN: `CellDetail.t` 的单元格类型.

    const val CELL_TYPE_NUMBER = "n"
    const val CELL_TYPE_STRING = "s"
    const val CELL_TYPE_BOOLEAN = "b"
    const val CELL_TYPE_DATE = "d"
    const val CELL_TYPE_ERROR = "e"
    const val CELL_TYPE_BLANK = "z"

    val CELL_TYPES: Set<String> = linkedSetOf(CELL_TYPE_NUMBER, CELL_TYPE_STRING, CELL_TYPE_BOOLEAN, CELL_TYPE_DATE, CELL_TYPE_ERROR, CELL_TYPE_BLANK)

    // Optional features (`XlsxCapabilityKeys.FEATURES`). zh-CN: 可选特性.

    const val FEATURE_ENCRYPTION_AGILE = "encryptionAgile"
    const val FEATURE_ENCRYPTION_RC4 = "encryptionRc4"
    const val FEATURE_FORMULA_EVALUATION = "formulaEvaluation"
    const val FEATURE_CONDITIONAL_FORMATS = "conditionalFormats"
    const val FEATURE_VALIDATIONS = "validations"
    const val FEATURE_IMAGES = "images"
    const val FEATURE_VIEWER = "viewer"
    const val FEATURE_STREAM_WRITE = "streamWrite"

    /**
     * `openViewer` honours [KEY_REPLACE_TOKEN] (roadmap appendix D Q36 (b), D114); the host takes over a visible viewer only
     * when the plugin reports it.
     * zh-CN: `openViewer` 支持 [KEY_REPLACE_TOKEN] (路线图附录 D Q36 (b), D114); 插件声明它时宿主才接管可见的查看器.
     */
    const val FEATURE_VIEWER_REPLACE = "viewerReplace"

    /** The `fill` run operation (contract version 2, roadmap D238, D253). zh-CN: `fill` run 操作 (契约版本 2, 路线图 D238, D253). */
    const val FEATURE_FILL = "fill"

    /**
     * `planRenderImage` and `renderImage`, both as run operations and on a workbook (contract version 2, roadmap D237, D252).
     * zh-CN: `planRenderImage` 与 `renderImage`, 包括 run 操作与工作簿上的方法 (契约版本 2, 路线图 D237, D252).
     */
    const val FEATURE_RENDER_IMAGE = "renderImage"

    /** `addChart`, `getCharts`, `removeChart` and `updateChart` of a workbook (contract version 2, roadmap D236). zh-CN: 工作簿的四个图表方法 (契约版本 2, 路线图 D236). */
    const val FEATURE_CHARTS = "charts"

    /** `addChart` of a streaming writer (contract version 2, roadmap D236, D251). zh-CN: 流式写入器的 `addChart` (契约版本 2, 路线图 D236, D251). */
    const val FEATURE_WRITER_CHARTS = "writerCharts"

    /**
     * Opening and writing password-protected ods files (contract version 2, roadmap D241, D247); without it an encrypted ods
     * fails with `UNSUPPORTED`.
     * zh-CN: 打开与写出带密码的 ods 文件 (契约版本 2, 路线图 D241, D247); 不具备时加密的 ods 报 `UNSUPPORTED`.
     */
    const val FEATURE_ODS_ENCRYPTION = "odsEncryption"

    /** Features of contract version 1 first, then those of version 2. zh-CN: 先是契约版本 1 的特性, 然后是版本 2 的. */
    val FEATURES: Set<String> = linkedSetOf(
        FEATURE_ENCRYPTION_AGILE,
        FEATURE_ENCRYPTION_RC4,
        FEATURE_FORMULA_EVALUATION,
        FEATURE_CONDITIONAL_FORMATS,
        FEATURE_VALIDATIONS,
        FEATURE_IMAGES,
        FEATURE_VIEWER,
        FEATURE_STREAM_WRITE,
        FEATURE_VIEWER_REPLACE,
        FEATURE_FILL,
        FEATURE_RENDER_IMAGE,
        FEATURE_CHARTS,
        FEATURE_WRITER_CHARTS,
        FEATURE_ODS_ENCRYPTION,
    )

    // JSON fields of row chunks and cell documents. zh-CN: 行块与单元格文档的 JSON 字段.

    /**
     * Key of the only member of a date value `{ "$d": epochMillis }`. The plugin reads a date cell in the device default time
     * zone (1904 date system per the workbook flag) and writes the instant back the same way; the host turns it into
     * `Date(epochMillis)` without any time zone arithmetic (roadmap Q7).
     * zh-CN: 日期值 `{ "$d": epochMillis }` 的唯一成员键. 插件按设备默认时区读取日期单元格 (1904 日期系统按工作簿标志), 写入时同样换算; 宿主直接得到
     * `Date(epochMillis)`, 不做时区换算 (路线图 Q7).
     */
    const val FIELD_DATE = "\$d"
    const val FIELD_VALUE = "v"
    const val FIELD_FORMULA = "f"
    const val FIELD_TYPE = "t"
    const val FIELD_TEXT = "text"
    const val FIELD_STYLE = "style"
    const val FIELD_REF = "ref"
    const val FIELD_MERGED = "merged"

    // Ceilings. zh-CN: 上限.

    /** Open workbooks and writers per script, enforced by the host (roadmap D22). zh-CN: 每个脚本同时打开的工作簿与写入器, 由宿主执行 (路线图 D22). */
    const val MAX_OPEN_WORKBOOKS = 16

    /** Open workbook, writer and viewer handles in the plugin process; beyond it the plugin answers `TOO_MANY_HANDLES`. zh-CN: 插件进程内同时打开的句柄上限; 超出时插件报 `TOO_MANY_HANDLES`. */
    const val MAX_PLUGIN_HANDLES = 64

    /** Operations the plugin runs at once; further ones queue (roadmap D22). zh-CN: 插件同时执行的操作数, 其余排队 (路线图 D22). */
    const val MAX_CONCURRENT_OPERATIONS = 2

    /** Cells of a fully loaded workbook; beyond it reads answer `LIMIT_EXCEEDED` (roadmap D7). zh-CN: 整载工作簿的单元格上限, 超出时读取报 `LIMIT_EXCEEDED` (路线图 D7). */
    const val MAX_CELLS_FULL_LOAD = 1_000_000L

    /** Rows of one chunk. zh-CN: 单个行块的行数上限. */
    const val ROW_CHUNK_ROWS = 1000

    /** Target size of one chunk; a chunk closes before the row that would cross it, and a single larger row travels alone. zh-CN: 单个行块的目标大小; 越过它的那一行放进下一个块, 单独一行超过它时独占一块. */
    const val ROW_CHUNK_BYTES = 512 * 1024

    /** Largest chunk, that is the largest single row; beyond it the sender reports `LIMIT_EXCEEDED`. zh-CN: 行块的绝对上限, 即单行的最大大小; 超出时发送方报 `LIMIT_EXCEEDED`. */
    const val MAX_CHUNK_BYTES = 32 * 1024 * 1024

    /** Streamed chunks sent but not yet acknowledged through [IXlsxWorkbook.ackRows]. zh-CN: 已发送但尚未经 ackRows 确认的流式行块上限. */
    const val ROW_STREAM_WINDOW = 4

    /** Largest options or request Bundle, measured as the parcel size. zh-CN: 选项或请求 Bundle 的上限, 按 parcel 大小计. */
    const val MAX_OPTIONS_BYTES = 64 * 1024

    /** Largest JSON document carried inline in a Bundle (entries, rules, results, info). zh-CN: 直接放在 Bundle 里的 JSON 文档上限. */
    const val MAX_DOCUMENT_BYTES = 256 * 1024

    /** Longest [KEY_ERROR_MESSAGE] either side keeps; longer text is truncated. zh-CN: 双方保留的 [KEY_ERROR_MESSAGE] 最大长度, 更长的截断. */
    const val MAX_ERROR_MESSAGE_BYTES = 4 * 1024

    const val DEFAULT_FIND_LIMIT = 100
    const val MAX_FIND_RESULTS = 1000

    /** Outputs of one split. zh-CN: 单次拆分的输出数上限. */
    const val MAX_SPLIT_OUTPUTS = 256

    /** Inputs of one merge. zh-CN: 单次合并的输入数上限. */
    const val MAX_MERGE_INPUTS = 64

    /** Excel limit of a sheet name. zh-CN: Excel 的 sheet 名称长度上限. */
    const val MAX_SHEET_NAME_CHARS = 31

    const val MAX_ROWS_XLSX = 1_048_576
    const val MAX_COLUMNS_XLSX = 16_384
    const val MAX_ROWS_XLS = 65_536
    const val MAX_COLUMNS_XLS = 256

    /** Time the plugin keeps an unclaimed viewer session before closing it with [REASON_TIMEOUT]. zh-CN: 插件保留未领取查看器会话的时长, 超时以 [REASON_TIMEOUT] 关闭. */
    const val VIEWER_CLAIM_TIMEOUT_MS = 60_000L

    /** Smallest interval between two progress callbacks of one operation. zh-CN: 同一操作两次进度回调的最小间隔. */
    const val PROGRESS_THROTTLE_MS = 100L

    // Ceilings of contract version 2. zh-CN: 契约版本 2 的上限.

    /**
     * Largest JSON document carried in an input descriptor: the data of a `fill` beyond [MAX_DOCUMENT_BYTES] and the rows of
     * a render from a rows source (roadmap D253).
     * zh-CN: 经输入描述符传递的 JSON 文档上限: 超过 [MAX_DOCUMENT_BYTES] 的 `fill` 数据, 以及行数组来源渲染的行 (路线图 D253).
     */
    const val MAX_INPUT_DOCUMENT_BYTES = 64 * 1024 * 1024

    /** Image inputs of one `fill`. zh-CN: 单次 `fill` 的图片输入数上限. */
    const val MAX_FILL_IMAGES = 64

    /** Nesting of the blocks of a template. zh-CN: 模板中块的嵌套层数上限. */
    const val MAX_FILL_DEPTH = 4

    /** Pixels of one rendered image. zh-CN: 单张渲染图片的像素数上限. */
    const val MAX_RENDER_PIXELS = 16_000_000L

    /** Width or height of one rendered image in pixels. zh-CN: 单张渲染图片的宽或高的像素上限. */
    const val MAX_RENDER_SIDE = 16_384

    /** Pages of one paged render. zh-CN: 单次分页渲染的页数上限. */
    const val MAX_RENDER_PAGES = 200

    const val MIN_RENDER_SCALE = 0.25
    const val MAX_RENDER_SCALE = 4.0
    const val DEFAULT_RENDER_QUALITY = 90

    /** Series of one chart (the Excel limit). zh-CN: 单个图表的系列数上限 (Excel 的上限). */
    const val MAX_CHART_SERIES = 255
}
