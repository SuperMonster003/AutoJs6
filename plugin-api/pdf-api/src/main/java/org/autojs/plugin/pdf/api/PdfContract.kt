package org.autojs.plugin.pdf.api

/**
 * Vocabulary of PDF contract versions 1 and 2 (3-Paper PDF roadmap D27, D28, D58, D59, appendix C): Bundle keys, JSON
 * field names of the documents carried under [KEY_ITEMS] and in the version-2 payload input, closed value sets and the
 * ceilings both sides enforce. Version 1 is frozen; version 2 only appends (roadmap D58). The request and answer keys
 * of every method are listed in `docs/dev/pdf-plugin-protocol-v1.md` (section "Version 2" for the appended ones).
 *
 * The contract sets no default operation timeout (appendix D Q7): long operations end through `IPdfPlugin.cancel`, a
 * stopped script or the death of the callback Binder; [VIEWER_CLAIM_TIMEOUT_MS] only bounds an unclaimed viewer
 * session and [KEY_TIMEOUT] is an explicit option of `fromHtml`.
 *
 * zh-CN: PDF 契约版本 1 与 2 的词汇 (3-Paper PDF 路线图 D27, D28, D58, D59, 附录 C): Bundle 键, [KEY_ITEMS] 与版本 2 的 payload 输入所载
 * JSON 文档的字段名, 封闭取值集合与双方都执行的上限. 版本 1 已冻结, 版本 2 只追加 (路线图 D58). 各方法的请求与应答键见
 * `docs/dev/pdf-plugin-protocol-v1.md` (追加部分在 "Version 2" 一节). 契约不设默认操作超时 (附录 D Q7): 长操作只经 `IPdfPlugin.cancel`,
 * 脚本停止或回调 Binder 死亡结束; [VIEWER_CLAIM_TIMEOUT_MS] 只限制未被认领的查看器会话, [KEY_TIMEOUT] 是 `fromHtml` 的显式选项.
 */
object PdfContract {

    /**
     * The baseline version: what a plugin declares as `pdfContractVersion` and what its `getCapabilities` answer
     * carries. It stays 1 when a plugin implements later versions, which it declares through `pdfMaxContractVersion`
     * instead, so a version-2 plugin stays usable by version-1 hosts (roadmap D58). Requests carry the negotiated
     * version, not this constant.
     * zh-CN: 基线版本: 插件声明为 `pdfContractVersion` 的值, 也是其 `getCapabilities` 应答所带的版本. 插件实现更高版本时它仍为 1, 更高版本经
     * `pdfMaxContractVersion` 声明, 这样实现版本 2 的插件仍可被版本 1 的宿主使用 (路线图 D58). 请求带的是协商出的版本, 不是这个常量.
     */
    const val CONTRACT_VERSION = 1

    /** The first release (3-Paper PDF 1.0.0). zh-CN: 首个发行版 (3-Paper PDF 1.0.0). */
    const val CONTRACT_VERSION_1 = 1

    /**
     * Forms, stamps, text layers, compression, document information and outline editing (3-Paper PDF 1.1.0, roadmap
     * D58; see `PdfOps.V2`).
     * zh-CN: 表单, 印章, 文本层, 压缩, 文档信息与大纲编辑 (3-Paper PDF 1.1.0, 路线图 D58; 见 `PdfOps.V2`).
     */
    const val CONTRACT_VERSION_2 = 2

    const val MIN_CONTRACT_VERSION = CONTRACT_VERSION_1
    const val MAX_CONTRACT_VERSION = CONTRACT_VERSION_2

    fun supportsContractVersion(version: Int): Boolean = version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    // Common keys.

    /**
     * Int: contract version of the writer. The host puts the negotiated version into every bundle it sends; the plugin
     * answers with the version of the request (its own [CONTRACT_VERSION] for `getCapabilities`).
     */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    /** String: optional caller-chosen id echoed back in the answer of the same call. */
    const val KEY_REQUEST_ID = "requestId"

    /** String: one of `PdfOps.RUN_OPS` (`run` request); the operation name in progress bundles. */
    const val KEY_OP = "op"

    /** String: a [PdfErrorCodes] code; present in a Bundle answer only when the call failed. */
    const val KEY_ERROR_CODE = "errorCode"

    /** String: human-readable detail of [KEY_ERROR_CODE] (at most [MAX_ERROR_MESSAGE_BYTES]). */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    /**
     * String array: non-fatal notes of a finished operation (skipped resources, replaced fonts), in English; since
     * version 2 [KEY_WARNING_CODES] and [KEY_WARNING_ARGS] may accompany them.
     */
    const val KEY_WARNINGS = "warnings"

    /**
     * String array, version 2 completions: the [PdfWarningCodes] code of each [KEY_WARNINGS] entry, same length and order
     * (an empty string for an entry without code). The plugin writes it with [KEY_WARNINGS] when the request carries
     * version 2; a reader takes the codes through [PdfWarningCodes.align] and shows the English entry for any warning
     * without a code it knows (plugin roadmap Q264 (b), Q300).
     * zh-CN: 字符串数组, 版本 2 完成包: [KEY_WARNINGS] 每一项的 [PdfWarningCodes] 代码, 长度与顺序相同 (没有代码的项为空字符串). 请求为
     * 版本 2 时插件与 [KEY_WARNINGS] 一起写出; 读方经 [PdfWarningCodes.align] 取代码, 没有可识别代码的警告显示英文条目.
     */
    const val KEY_WARNING_CODES = "warningCodes"

    /**
     * String array, version 2 completions, next to [KEY_WARNING_CODES]: for each [KEY_WARNINGS] entry a JSON object with
     * the named arguments of its code ([PdfWarningCodes.ARGS]; strings or integers, `{}` without arguments), same length
     * and order. Readers ignore fields they do not know; a reader that misses an argument shows the English entry (Q301).
     * zh-CN: 字符串数组, 版本 2 完成包, 与 [KEY_WARNING_CODES] 并列: [KEY_WARNINGS] 每一项对应一个 JSON 对象, 含其代码的命名参数
     * ([PdfWarningCodes.ARGS]; 字符串或整数, 无参数为 `{}`), 长度与顺序相同. 读方忽略不认识的字段; 缺少参数时显示英文条目.
     */
    const val KEY_WARNING_ARGS = "warningArgs"

    // Opening.

    /**
     * String: file name of the document as the host knows it (`open`, `openViewer`, `run` options; diagnostics, and
     * since version 2 the [PLACEHOLDER_NAME] of `stamp`).
     */
    const val KEY_DISPLAY_NAME = "displayName"

    /** String: password that opens an encrypted input (at most [MAX_PASSWORD_LENGTH] characters). */
    const val KEY_PASSWORD = "password"

    /** String array: one password per input of `merge`, empty for an unencrypted input. */
    const val KEY_PASSWORDS = "passwords"

    /**
     * String array: one display name per input of `merge` (the host sends the file names without a trailing `.pdf`), the
     * title of that input's outline entry when [KEY_OUTLINE] is [OUTLINE_MERGE]. An empty entry or an absent key falls
     * back to the input's document title, then to `Document <n>` (n counted from 1); a length other than the input count
     * is `INVALID_ARGUMENT`.
     * zh-CN: 字符串数组: `merge` 每个输入一个显示名 (宿主发送去掉末尾 `.pdf` 的文件名), [KEY_OUTLINE] 为 [OUTLINE_MERGE] 时作为该输入
     * 书签条目的标题. 空项或缺省时回退为该输入的文档标题, 再回退为 `Document <n>` (n 从 1 计); 长度与输入数不同为 `INVALID_ARGUMENT`.
     */
    const val KEY_DISPLAY_NAMES = "displayNames"

    // Pages.

    /** String: page range `1-3,5,8-` counted from 1; the host turns script arrays into this form. Absent: every page. */
    const val KEY_PAGES = "pages"

    /** Int: one page counted from 1. */
    const val KEY_PAGE = "page"

    // Rendering (roadmap D9, D17, D30).

    /** Int: render resolution; [DEFAULT_DPI] when none of [KEY_DPI], [KEY_SCALE], [KEY_WIDTH], [KEY_HEIGHT] is given. */
    const val KEY_DPI = "dpi"

    /** Double: render scale relative to 72 dpi (1.0 = one pixel per point). */
    const val KEY_SCALE = "scale"

    /** Int: target width in pixels; the height follows the page aspect ratio. Also the width of an answer. */
    const val KEY_WIDTH = "width"

    /** Int: target height in pixels; the width follows the page aspect ratio. Also the height of an answer. */
    const val KEY_HEIGHT = "height"

    /** Boolean: keep the page background transparent (default false: white, roadmap D17). */
    const val KEY_TRANSPARENT = "transparent"

    /** String: [TRANSPORT_SHARED_MEMORY] or [TRANSPORT_FILE]; the preferred transport of a `render` request, the actual one of its answer. */
    const val KEY_TRANSPORT = "transport"

    /** `android.os.SharedMemory`: the read-only pixel region of a `render` answer sent through [TRANSPORT_SHARED_MEMORY]. */
    const val KEY_SHARED_MEMORY = "sharedMemory"

    /** Int: bytes per pixel row of the [KEY_SHARED_MEMORY] region (at least `width * 4`). */
    const val KEY_ROW_BYTES = "rowBytes"

    /** String: an output image format ([RENDER_FORMATS]) or the format of an extracted image ([IMAGE_FORMATS]). */
    const val KEY_FORMAT = "format"

    /** Int from [MIN_QUALITY] to [MAX_QUALITY], or the String [QUALITY_LOSSLESS] (`fromImages` only). */
    const val KEY_QUALITY = "quality"

    // Text, outline and search (roadmap D31).

    /** String: [LAYOUT_READING] (default) or [LAYOUT_RAW] (`getText`). */
    const val KEY_LAYOUT = "layout"

    /** Int: characters of one `getText` answer (at most and by default [MAX_TEXT_CHARS_PER_CALL]). */
    const val KEY_MAX_CHARS = "maxChars"

    /** Int: character offset into the first page of a `getText` request, or entry offset of a paged request. */
    const val KEY_OFFSET = "offset"

    /** Int: entries of one page of `search` ([MAX_SEARCH_HITS]) or `planImages` ([MAX_PLAN_ITEMS]). */
    const val KEY_LIMIT = "limit"

    /** String: search text of [MIN_KEYWORD_LENGTH] to [MAX_KEYWORD_LENGTH] characters (`search`, `openViewer`). */
    const val KEY_KEYWORD = "keyword"

    /** Boolean: match case (`search`; default false). */
    const val KEY_CASE_SENSITIVE = "caseSensitive"

    /** Boolean: match whole words only (`search`; default false). */
    const val KEY_WHOLE_WORD = "wholeWord"

    /** String array: page texts of a `getText` answer, parallel to [KEY_PAGE_NUMBERS]. */
    const val KEY_TEXTS = "texts"

    /** Int array: page numbers of the [KEY_TEXTS] entries. */
    const val KEY_PAGE_NUMBERS = "pageNumbers"

    /** Boolean: whether more text or entries follow the returned chunk or page. */
    const val KEY_HAS_MORE = "hasMore"

    /** Int: page to ask for next when [KEY_HAS_MORE] is true (`getText`). */
    const val KEY_NEXT_PAGE = "nextPage"

    /** Int: [KEY_OFFSET] to ask for next when [KEY_HAS_MORE] is true (`getText`: into [KEY_NEXT_PAGE]; paged lists: entry offset). */
    const val KEY_NEXT_OFFSET = "nextOffset"

    /**
     * String: a JSON array of objects whose fields are the FIELD_* names (outline, search hits, image and split
     * manifests; since version 2 the form fields of `getFormFields`).
     */
    const val KEY_ITEMS = "items"

    // Page operations (roadmap D32).

    /** String array: one page range per output part (`planSplit`, `split`). */
    const val KEY_RANGES = "ranges"

    /** Int: pages per output part (`planSplit`, `split`; exclusive with [KEY_RANGES]). */
    const val KEY_EVERY = "every"

    /** Int array: new page order counted from 1 (`save`). */
    const val KEY_ORDER = "order"

    /** Int: clockwise rotation, a multiple of 90 (`save`). */
    const val KEY_DEGREES = "degrees"

    /** String: page range [KEY_DEGREES] applies to (`save`; absent: every page). */
    const val KEY_ROTATE_PAGES = "rotatePages"

    /** String: page range to remove (`save`). */
    const val KEY_DELETE_PAGES = "deletePages"

    /** String: [OUTLINE_MERGE] (default) or [OUTLINE_NONE] (`merge`). */
    const val KEY_OUTLINE = "outline"

    /** Int: position counted from 0 (`extractImage`: the image index inside its page; manifests: the entry index). */
    const val KEY_INDEX = "index"

    // Generation (roadmap D8, D18, D22).

    /** String [PAGE_SIZE_FIT], [PAGE_SIZE_A4] or [PAGE_SIZE_LETTER], or a float array `[width, height]` in points. */
    const val KEY_PAGE_SIZE = "pageSize"

    /** String: [FIT_CONTAIN] (default) or [FIT_COVER] (`fromImages`). */
    const val KEY_FIT = "fit"

    /** Float: page margin in points (`fromImages`, `fromText`, `fromHtml`). */
    const val KEY_MARGIN = "margin"

    /** String: [ORIENTATION_AUTO] (default), [ORIENTATION_PORTRAIT] or [ORIENTATION_LANDSCAPE] (`fromImages`). */
    const val KEY_ORIENTATION = "orientation"

    /** Float: font size in points (`fromText`). */
    const val KEY_FONT_SIZE = "fontSize"

    /** Float: line spacing multiplier (`fromText`). */
    const val KEY_LINE_SPACING = "lineSpacing"

    /** String: document title (`fromText` request; `getInfo` answer). */
    const val KEY_TITLE = "title"

    /** String: base URL of relative references (`fromHtml`); remote URLs are never loaded (roadmap D8). */
    const val KEY_BASE_URL = "baseUrl"

    /** Long: milliseconds `fromHtml` waits for the page to load; absent: no timeout (appendix D Q7). */
    const val KEY_TIMEOUT = "timeout"

    /**
     * Boolean: run the page's JavaScript while `fromHtml` loads it; absent: [DEFAULT_JAVA_SCRIPT] (appendix D Q35, Q61).
     * Remote URLs stay blocked either way (roadmap D8).
     * zh-CN: 布尔: `fromHtml` 加载页面时是否执行其中的 JavaScript; 缺省为 [DEFAULT_JAVA_SCRIPT] (附录 D Q35, Q61). 无论取值, 远程 URL
     * 都不加载 (路线图 D8).
     */
    const val KEY_JAVA_SCRIPT = "javaScript"

    /** Value of an absent [KEY_JAVA_SCRIPT]. */
    const val DEFAULT_JAVA_SCRIPT = true

    // Encryption (roadmap D12, D34).

    const val KEY_USER_PASSWORD = "userPassword"
    const val KEY_OWNER_PASSWORD = "ownerPassword"

    /** String array: granted PERMISSION_* names (`encrypt` request; `getInfo` answer). */
    const val KEY_PERMISSIONS = "permissions"

    /** Int: [ENCRYPTION_KEY_LENGTH_128] or [ENCRYPTION_KEY_LENGTH_256] (default) (`encrypt`). */
    const val KEY_KEY_LENGTH = "keyLength"

    // Document information (`getInfo` answer, roadmap appendix B.4).

    const val KEY_PAGE_COUNT = "pageCount"

    /** Float array: width of every page in points (crop box, before [KEY_PAGE_ROTATIONS]). */
    const val KEY_PAGE_WIDTHS = "pageWidths"

    /** Float array: height of every page in points (crop box, before [KEY_PAGE_ROTATIONS]). */
    const val KEY_PAGE_HEIGHTS = "pageHeights"

    /** Int array: rotation of every page in degrees (0, 90, 180 or 270). */
    const val KEY_PAGE_ROTATIONS = "pageRotations"

    const val KEY_AUTHOR = "author"
    const val KEY_SUBJECT = "subject"
    const val KEY_KEYWORDS = "keywords"
    const val KEY_CREATOR = "creator"
    const val KEY_PRODUCER = "producer"

    /** String: ISO 8601 date and time with offset, absent when the document has none. */
    const val KEY_CREATION_DATE = "creationDate"

    /** String: ISO 8601 date and time with offset, absent when the document has none. */
    const val KEY_MODIFICATION_DATE = "modificationDate"

    /** String: version of the PDF header, for example `1.7`. */
    const val KEY_PDF_VERSION = "pdfVersion"

    /** Boolean: whether the document is encrypted. */
    const val KEY_ENCRYPTED = "encrypted"

    /** Long: size of a file in bytes (`getInfo`, written outputs, the [TRANSPORT_FILE] render answer). */
    const val KEY_SIZE_BYTES = "sizeBytes"

    // Progress (`IPdfProgressCallback`, roadmap D11).

    /** Int: id of a cancellable operation, greater than 0. */
    const val KEY_OP_ID = "opId"

    /** Int: 0 to 100. */
    const val KEY_PERCENT = "percent"

    /** String: one of the STAGE_* names. */
    const val KEY_STAGE = "stage"

    /** Int: pages, inputs or parts done so far. */
    const val KEY_CURRENT = "current"

    /** Int: pages, inputs or parts in total. */
    const val KEY_TOTAL = "total"

    // Viewer sessions (roadmap D21, D23, D35).

    /** String: random session token minted by `openViewer`, the only extra of the viewer launch. */
    const val KEY_TOKEN = "token"

    /** String: one of the REASON_* names (`IPdfViewerCallback.onClosed`). */
    const val KEY_REASON = "reason"

    /** Float: zoom factor of the viewer (`getState`). */
    const val KEY_ZOOM = "zoom"

    /** Boolean: whether the viewer Activity of the session is resumed (`getState`). */
    const val KEY_VISIBLE = "visible"

    // Version 2 (roadmap D58, D59, appendix C.4). Absent Boolean keys mean false unless noted.

    /**
     * Int, optional `getInfo` answer key of version 2: terminal AcroForm fields, the entries `getFormFields` lists (0
     * without a form).
     * zh-CN: 整数, 版本 2 的 `getInfo` 可选应答键: AcroForm 终端字段数, 即 `getFormFields` 列出的条目数 (没有表单时为 0).
     */
    const val KEY_FORM_FIELD_COUNT = "formFieldCount"

    /** String, optional `getInfo` answer key of version 2: [XFA_STATIC] or [XFA_DYNAMIC]; absent without XFA. */
    const val KEY_XFA = "xfa"

    /** Boolean (`fillForm`): skip names the form does not have and list them in [KEY_WARNINGS] instead of failing (roadmap D56). */
    const val KEY_IGNORE_MISSING = "ignoreMissing"

    /** Boolean (`addTextLayer`): also write layers on pages that already carry text (roadmap D63). */
    const val KEY_FORCE = "force"

    /** Int (`compress`): resolution images are resampled down to, [MIN_IMAGE_DPI] to [MAX_IMAGE_DPI]; absent: [DEFAULT_IMAGE_DPI]. */
    const val KEY_IMAGE_DPI = "imageDpi"

    /** Int (`compress`): JPEG quality of recompressed images, [MIN_QUALITY] to [MAX_QUALITY]; absent: [DEFAULT_IMAGE_QUALITY]. */
    const val KEY_IMAGE_QUALITY = "imageQuality"

    /** Boolean (`compress`): drop XMP metadata, the document information except `producer`, and page thumbnails. */
    const val KEY_REMOVE_METADATA = "removeMetadata"

    /**
     * Boolean: `compress` request, write object streams and a cross-reference stream (absent: [DEFAULT_OBJECT_STREAMS]);
     * `compress` completion, whether the output was written that way (false after the fallback to the classic writer,
     * roadmap D65).
     * zh-CN: 布尔: `compress` 请求中表示写对象流与交叉引用流 (缺省为 [DEFAULT_OBJECT_STREAMS]); `compress` 完成包中表示输出是否以此写出
     * (回落到经典写法后为 false, 路线图 D65).
     */
    const val KEY_OBJECT_STREAMS = "objectStreams"

    /** Int (`stamp`): image inputs that follow the payload, at most [MAX_STAMP_IMAGES]; absent: 0. */
    const val KEY_IMAGE_COUNT = "imageCount"

    /** Boolean (`stamp`): the last input is a TrueType or OpenType font for every text stamp. */
    const val KEY_HAS_FONT = "hasFont"

    /** Int, `fillForm` completion: fields whose value was set. */
    const val KEY_FILLED = "filled"

    /** Int, `addTextLayer` completion: pages that received a text layer. */
    const val KEY_LAYER_PAGES = "layerPages"

    /** Int, `addTextLayer` completion: pages of the payload left alone because they already carry text and [KEY_FORCE] was false. */
    const val KEY_SKIPPED_PAGES = "skippedPages"

    /** Int, `addTextLayer` completion: lines written. */
    const val KEY_LINES = "lines"

    /** Long, `compress` completion: size of the source file in bytes (compare with [KEY_SIZE_BYTES], roadmap D57). */
    const val KEY_SOURCE_BYTES = "sourceBytes"

    /** Int, `compress` completion: distinct image XObjects found on the pages. */
    const val KEY_IMAGES_TOTAL = "imagesTotal"

    /** Int, `compress` completion: images resampled or re-encoded into a smaller stream. */
    const val KEY_IMAGES_RECOMPRESSED = "imagesRecompressed"

    /** Int, `compress` completion: images kept as they were (not above `imageDpi`, not smaller once re-encoded, or not decodable). */
    const val KEY_IMAGES_SKIPPED = "imagesSkipped"

    // JSON field names of the [KEY_ITEMS] documents.

    /** Outline: entry title. */
    const val FIELD_TITLE = "title"

    /** Outline, search hit, image entry: page counted from 1 (outline: 0 when the entry has no page destination). */
    const val FIELD_PAGE = "page"

    /** Outline: depth counted from 0; the flat list is in document order, so the host rebuilds the tree from it. */
    const val FIELD_LEVEL = "level"

    /** Search hit: array of `[left, top, right, bottom]` in points from the top-left corner of the displayed page. */
    const val FIELD_RECTS = "rects"

    /** Search hit: text around the match. */
    const val FIELD_CONTEXT = "context"

    /** Image and split entries: position counted from 0 (image: inside its page; split: the part). */
    const val FIELD_INDEX = "index"

    const val FIELD_WIDTH = "width"
    const val FIELD_HEIGHT = "height"

    /** Image entry: [FORMAT_JPEG] (exported as is) or [FORMAT_PNG] (decoded, roadmap D33). */
    const val FIELD_FORMAT = "format"

    /** Split entry: page range of the part. */
    const val FIELD_PAGES = "pages"

    /** Split entry and split result: pages of the part. */
    const val FIELD_PAGE_COUNT = "pageCount"

    /** Split result: bytes written to the part. */
    const val FIELD_SIZE_BYTES = "sizeBytes"

    // Version 2: form field entries of `getFormFields` (roadmap D62).

    /** Form field: fully qualified name, the key of the `fillForm` [FIELD_VALUES] object. */
    const val FIELD_NAME = "name"

    /** Form field: one of [FORM_FIELD_TYPES]; stamp item: one of [STAMP_TYPES]. */
    const val FIELD_TYPE = "type"

    /**
     * Form field: current value; String or null for `text`, `radio` (export value) and `combo`, Boolean for `checkbox`,
     * String array for `list`, null for `button` and `signature`.
     */
    const val FIELD_VALUE = "value"

    /** Form field: default value, typed like [FIELD_VALUE]. */
    const val FIELD_DEFAULT_VALUE = "defaultValue"

    /** Form field: choices of `radio`, `combo` and `list`, an array of `{ value, label }` objects (export value, shown text). */
    const val FIELD_OPTIONS = "options"

    /** Form field: alternate (user-facing) name, absent when there is none; option: shown text. */
    const val FIELD_LABEL = "label"

    const val FIELD_READ_ONLY = "readOnly"
    const val FIELD_REQUIRED = "required"

    /** Form field (`text`): multi-line input. */
    const val FIELD_MULTILINE = "multiline"

    /** Form field (`text`): password input (a flag of the field, not [KEY_PASSWORD]). */
    const val FIELD_PASSWORD = "password"

    /** Form field (`text`): maximum length, absent when unbounded. */
    const val FIELD_MAX_LENGTH = "maxLength"

    /** Form field (`list`): several values may be selected. */
    const val FIELD_MULTI_SELECT = "multiSelect"

    /** Form field: rectangle of its first widget (`[left, top, right, bottom]` in points, displayed page); widget: its rectangle. */
    const val FIELD_RECT = "rect"

    /** Form field: every widget as `{ page, rect }`. */
    const val FIELD_WIDGETS = "widgets"

    /** Form field (`signature`): whether it holds a signature. */
    const val FIELD_SIGNED = "signed"

    // Version 2: the payload input (roadmap D59, D61 - D63, D66).

    /** fillForm payload: object from field name to value (String, Boolean, String array, or null for the default value). */
    const val FIELD_VALUES = "values"

    /** fillForm payload: true (every field), false, or an array of field names to flatten after filling. */
    const val FIELD_FLATTEN = "flatten"

    /** stamp and setOutline payloads: the array of stamp items or of top-level outline entries. */
    const val FIELD_ITEMS = "items"

    /** Stamp item (`text`): text with the PLACEHOLDER_* tokens; text layer line: recognized text. */
    const val FIELD_TEXT = "text"

    /** Stamp item (`image`): index of the image input counted from 0 (below [KEY_IMAGE_COUNT]). */
    const val FIELD_IMAGE = "image"

    /** Stamp item: a POSITION_* name, or `[x, y]` in points from the top-left corner of the displayed page. */
    const val FIELD_POSITION = "position"

    const val FIELD_OFFSET_X = "offsetX"
    const val FIELD_OFFSET_Y = "offsetY"

    /** Stamp item: degrees, counterclockwise on the displayed page. */
    const val FIELD_ROTATION = "rotation"

    /** Stamp item: 0 to 1. */
    const val FIELD_OPACITY = "opacity"

    /** Stamp item: points. */
    const val FIELD_FONT_SIZE = "fontSize"

    /** Stamp item: `#RRGGBB` or `#AARRGGBB`. */
    const val FIELD_COLOR = "color"

    const val FIELD_BOLD = "bold"
    const val FIELD_ITALIC = "italic"

    /** Stamp item: repeat over the whole page. */
    const val FIELD_TILE = "tile"

    const val FIELD_GAP_X = "gapX"
    const val FIELD_GAP_Y = "gapY"

    /** Stamp item: [LAYER_OVER] or [LAYER_UNDER]. */
    const val FIELD_LAYER = "layer"

    /** Stamp item (`image`): factor on the image size at 72 dpi (one pixel per point). */
    const val FIELD_SCALE = "scale"

    /** Stamp item: distance in points from the page edge for the POSITION_* names. */
    const val FIELD_MARGIN = "margin"

    /**
     * Stamp item (`text`, plugin roadmap appendix D Q211): integer added to the physical page number that
     * [PLACEHOLDER_PAGE] shows, from -[MAX_PAGE_OFFSET] to [MAX_PAGE_OFFSET]; absent: 0. [PLACEHOLDER_TOTAL] stays the
     * page count, and a sum below 1 is shown as it is (`0`, `-1`). A value that is not an integer in that range is
     * `INVALID_ARGUMENT` on any item; image items carry no placeholders, so the value does nothing there.
     */
    const val FIELD_PAGE_OFFSET = "pageOffset"

    /** addTextLayer payload: array of `{ page, width, height, lines }`. */
    const val FIELD_LAYERS = "layers"

    /** Text layer: array of `{ text, bounds }`. */
    const val FIELD_LINES = "lines"

    /** Text layer line: `[left, top, right, bottom]` in pixels of the `width` x `height` image of the displayed page. */
    const val FIELD_BOUNDS = "bounds"

    /** setInfo payload: object with the keys title, author, subject, keywords and creator (null clears, absent keeps). */
    const val FIELD_INFO = "info"

    const val FIELD_AUTHOR = "author"
    const val FIELD_SUBJECT = "subject"
    const val FIELD_KEYWORDS = "keywords"
    const val FIELD_CREATOR = "creator"

    /** Outline entry of setOutline: nested entries. */
    const val FIELD_CHILDREN = "children"

    // Closed value sets.

    const val TRANSPORT_SHARED_MEMORY = "sharedMemory"
    const val TRANSPORT_FILE = "file"
    val TRANSPORTS: Set<String> = setOf(TRANSPORT_SHARED_MEMORY, TRANSPORT_FILE)

    const val FORMAT_PNG = "png"
    const val FORMAT_JPEG = "jpeg"
    const val FORMAT_WEBP = "webp"

    /** Formats of `renderToFile`. */
    val RENDER_FORMATS: Set<String> = setOf(FORMAT_PNG, FORMAT_JPEG, FORMAT_WEBP)

    /** Formats of extracted images (roadmap D33). */
    val IMAGE_FORMATS: Set<String> = setOf(FORMAT_JPEG, FORMAT_PNG)

    const val QUALITY_LOSSLESS = "lossless"
    const val MIN_QUALITY = 1
    const val MAX_QUALITY = 100
    const val DEFAULT_QUALITY = 90

    /** Text in reading order (PDFBox sorted by position). */
    const val LAYOUT_READING = "reading"

    /** Text in content stream order. */
    const val LAYOUT_RAW = "raw"
    val LAYOUTS: Set<String> = setOf(LAYOUT_READING, LAYOUT_RAW)

    const val OUTLINE_MERGE = "merge"
    const val OUTLINE_NONE = "none"
    val OUTLINE_MODES: Set<String> = setOf(OUTLINE_MERGE, OUTLINE_NONE)

    const val PAGE_SIZE_FIT = "fit"
    const val PAGE_SIZE_A4 = "A4"
    const val PAGE_SIZE_LETTER = "Letter"
    val PAGE_SIZES: Set<String> = setOf(PAGE_SIZE_FIT, PAGE_SIZE_A4, PAGE_SIZE_LETTER)

    const val FIT_CONTAIN = "contain"
    const val FIT_COVER = "cover"
    val FITS: Set<String> = setOf(FIT_CONTAIN, FIT_COVER)

    const val ORIENTATION_AUTO = "auto"
    const val ORIENTATION_PORTRAIT = "portrait"
    const val ORIENTATION_LANDSCAPE = "landscape"
    val ORIENTATIONS: Set<String> = setOf(ORIENTATION_AUTO, ORIENTATION_PORTRAIT, ORIENTATION_LANDSCAPE)

    const val PERMISSION_PRINT = "print"
    const val PERMISSION_COPY = "copy"
    const val PERMISSION_MODIFY = "modify"
    const val PERMISSION_ANNOTATE = "annotate"
    const val PERMISSION_FILL_FORMS = "fillForms"
    const val PERMISSION_EXTRACT_FOR_ACCESSIBILITY = "extractForAccessibility"
    const val PERMISSION_ASSEMBLE = "assemble"
    const val PERMISSION_PRINT_HIGH_QUALITY = "printHighQuality"
    val PERMISSIONS: Set<String> = setOf(
        PERMISSION_PRINT,
        PERMISSION_COPY,
        PERMISSION_MODIFY,
        PERMISSION_ANNOTATE,
        PERMISSION_FILL_FORMS,
        PERMISSION_EXTRACT_FOR_ACCESSIBILITY,
        PERMISSION_ASSEMBLE,
        PERMISSION_PRINT_HIGH_QUALITY,
    )

    const val ENCRYPTION_KEY_LENGTH_128 = 128
    const val ENCRYPTION_KEY_LENGTH_256 = 256
    val ENCRYPTION_KEY_LENGTHS: Set<Int> = setOf(ENCRYPTION_KEY_LENGTH_128, ENCRYPTION_KEY_LENGTH_256)
    const val DEFAULT_ENCRYPTION_KEY_LENGTH = ENCRYPTION_KEY_LENGTH_256

    const val STAGE_OPENING = "opening"
    const val STAGE_PROCESSING = "processing"
    const val STAGE_WRITING = "writing"

    /** Version 2: `compress` reloads and renders the object stream output before it completes (roadmap D65). */
    const val STAGE_VERIFYING = "verifying"
    val STAGES: Set<String> = setOf(STAGE_OPENING, STAGE_PROCESSING, STAGE_WRITING, STAGE_VERIFYING)

    /** The user or the system closed the viewer. */
    const val REASON_CLOSED = "closed"

    /** Another `openViewer` replaced the session. */
    const val REASON_REPLACED = "replaced"

    /** No viewer Activity claimed the session within [VIEWER_CLAIM_TIMEOUT_MS]. */
    const val REASON_TIMEOUT = "timeout"

    /** The host closed the session with `finish = true`, which also finished the viewer Activity. */
    const val REASON_FINISHED = "finished"
    val REASONS: Set<String> = setOf(REASON_CLOSED, REASON_REPLACED, REASON_TIMEOUT, REASON_FINISHED)

    /** `render` can answer through `SharedMemory` (API 27 and newer). */
    const val FEATURE_RENDER_SHARED_MEMORY = "render.sharedMemory"

    /** `fromHtml` is usable on this device (appendix D Q5). */
    const val FEATURE_GENERATE_HTML = "generate.html"

    /** `encrypt` supports AES-256. */
    const val FEATURE_CRYPTO_AES256 = "crypto.aes256"

    /** `openViewer` and the viewer Activity are available. */
    const val FEATURE_VIEWER = "viewer"
    val FEATURES: Set<String> = setOf(FEATURE_RENDER_SHARED_MEMORY, FEATURE_GENERATE_HTML, FEATURE_CRYPTO_AES256, FEATURE_VIEWER)

    // Version 2 value sets (roadmap D55, D61, D62).

    const val FORM_FIELD_TEXT = "text"
    const val FORM_FIELD_CHECKBOX = "checkbox"
    const val FORM_FIELD_RADIO = "radio"
    const val FORM_FIELD_COMBO = "combo"
    const val FORM_FIELD_LIST = "list"
    const val FORM_FIELD_BUTTON = "button"
    const val FORM_FIELD_SIGNATURE = "signature"
    val FORM_FIELD_TYPES: Set<String> = setOf(
        FORM_FIELD_TEXT,
        FORM_FIELD_CHECKBOX,
        FORM_FIELD_RADIO,
        FORM_FIELD_COMBO,
        FORM_FIELD_LIST,
        FORM_FIELD_BUTTON,
        FORM_FIELD_SIGNATURE,
    )

    /** Form field types `fillForm` accepts values for (`button` and `signature` are `INVALID_ARGUMENT`). */
    val FILLABLE_FORM_FIELD_TYPES: Set<String> = setOf(FORM_FIELD_TEXT, FORM_FIELD_CHECKBOX, FORM_FIELD_RADIO, FORM_FIELD_COMBO, FORM_FIELD_LIST)

    /** XFA that has an AcroForm equivalent: `fillForm` fills the AcroForm and removes the XFA. */
    const val XFA_STATIC = "static"

    /** XFA without a reliable AcroForm equivalent: `fillForm` is `UNSUPPORTED`. */
    const val XFA_DYNAMIC = "dynamic"
    val XFA_KINDS: Set<String> = setOf(XFA_STATIC, XFA_DYNAMIC)

    const val STAMP_TEXT = "text"
    const val STAMP_IMAGE = "image"
    val STAMP_TYPES: Set<String> = setOf(STAMP_TEXT, STAMP_IMAGE)

    /** Above the page content (default). */
    const val LAYER_OVER = "over"

    /** Below the page content: invisible behind opaque content such as a full-page scan. */
    const val LAYER_UNDER = "under"
    val LAYERS: Set<String> = setOf(LAYER_OVER, LAYER_UNDER)

    const val POSITION_TOP_LEFT = "top-left"
    const val POSITION_TOP_CENTER = "top-center"
    const val POSITION_TOP_RIGHT = "top-right"
    const val POSITION_CENTER_LEFT = "center-left"
    const val POSITION_CENTER = "center"
    const val POSITION_CENTER_RIGHT = "center-right"
    const val POSITION_BOTTOM_LEFT = "bottom-left"
    const val POSITION_BOTTOM_CENTER = "bottom-center"
    const val POSITION_BOTTOM_RIGHT = "bottom-right"

    /** The nine named stamp positions, row by row from the top-left corner of the displayed page. */
    val POSITIONS: Set<String> = linkedSetOf(
        POSITION_TOP_LEFT,
        POSITION_TOP_CENTER,
        POSITION_TOP_RIGHT,
        POSITION_CENTER_LEFT,
        POSITION_CENTER,
        POSITION_CENTER_RIGHT,
        POSITION_BOTTOM_LEFT,
        POSITION_BOTTOM_CENTER,
        POSITION_BOTTOM_RIGHT,
    )

    /** Page number counted from 1, plus the item's [FIELD_PAGE_OFFSET]. */
    const val PLACEHOLDER_PAGE = "{page}"

    /** Page count of the document. */
    const val PLACEHOLDER_TOTAL = "{total}"

    /** ISO date (`yyyy-MM-dd`) in the device time zone when the operation starts. */
    const val PLACEHOLDER_DATE = "{date}"

    /** [KEY_DISPLAY_NAME] without a trailing `.pdf` (any case); empty when the request has none. */
    const val PLACEHOLDER_NAME = "{name}"
    val PLACEHOLDERS: Set<String> = setOf(PLACEHOLDER_PAGE, PLACEHOLDER_TOTAL, PLACEHOLDER_DATE, PLACEHOLDER_NAME)

    /**
     * One `compress` preset (roadmap D55): a script and interface shortcut for a pair of [KEY_IMAGE_DPI] and
     * [KEY_IMAGE_QUALITY]; the contract itself only carries the numbers, and explicit numbers override a preset.
     * zh-CN: 一个 `compress` 预设 (路线图 D55): 脚本与界面层对 [KEY_IMAGE_DPI] 与 [KEY_IMAGE_QUALITY] 一组取值的简写; 契约本身只带数值,
     * 显式给出的数值覆盖预设.
     */
    data class CompressPreset(val name: String, val imageDpi: Int, val imageQuality: Int)

    const val COMPRESS_PRESET_LOW = "low"
    const val COMPRESS_PRESET_MEDIUM = "medium"
    const val COMPRESS_PRESET_HIGH = "high"
    const val DEFAULT_COMPRESS_PRESET = COMPRESS_PRESET_MEDIUM

    const val COMPRESS_LOW_IMAGE_DPI = 96
    const val COMPRESS_LOW_IMAGE_QUALITY = 60
    const val COMPRESS_HIGH_IMAGE_DPI = 220
    const val COMPRESS_HIGH_IMAGE_QUALITY = 85

    /** Value of an absent [KEY_IMAGE_DPI], the `medium` preset. */
    const val DEFAULT_IMAGE_DPI = 150

    /** Value of an absent [KEY_IMAGE_QUALITY], the `medium` preset. */
    const val DEFAULT_IMAGE_QUALITY = 75

    /** Value of an absent [KEY_OBJECT_STREAMS] in a `compress` request. */
    const val DEFAULT_OBJECT_STREAMS = true

    /** The three presets from the smallest output to the best images. zh-CN: 三档预设, 从输出最小到图片最好. */
    val COMPRESS_PRESETS: List<CompressPreset> = listOf(
        CompressPreset(COMPRESS_PRESET_LOW, COMPRESS_LOW_IMAGE_DPI, COMPRESS_LOW_IMAGE_QUALITY),
        CompressPreset(COMPRESS_PRESET_MEDIUM, DEFAULT_IMAGE_DPI, DEFAULT_IMAGE_QUALITY),
        CompressPreset(COMPRESS_PRESET_HIGH, COMPRESS_HIGH_IMAGE_DPI, COMPRESS_HIGH_IMAGE_QUALITY),
    )

    /** The preset named [name], or null for an unknown name. zh-CN: 名为 [name] 的预设; 未知名称为 null. */
    fun compressPreset(name: String?): CompressPreset? = COMPRESS_PRESETS.firstOrNull { it.name == name }

    fun isKnownTransport(value: String?): Boolean = value != null && value in TRANSPORTS

    fun isValidDegrees(degrees: Int): Boolean = degrees % 90 == 0

    // Defaults and ceilings.

    /** Render resolution when a request names no size (roadmap D17: A4 is about 1190 x 1684 pixels). */
    const val DEFAULT_DPI = 144
    const val MIN_DPI = 1
    const val MAX_DPI = 2400

    /** Largest rendered bitmap (roadmap D17); larger requests fail with `LIMIT_EXCEEDED`. */
    const val MAX_RENDER_PIXELS = 16_000_000L

    /** Bytes per pixel of the ARGB_8888 bitmaps of `render` (roadmap D30). */
    const val BYTES_PER_PIXEL = 4

    /** Largest PNG the plugin writes to the fallback descriptor of `render` ([TRANSPORT_FILE]). */
    const val MAX_RENDER_FILE_BYTES = 96L * 1024 * 1024

    /** Documents one script may keep open (roadmap D10); enforced by the host. */
    const val MAX_OPEN_DOCUMENTS = 8

    /** Documents the plugin keeps open for one host process at a time; enforced by the plugin. */
    const val MAX_DOCUMENTS_PER_HOST = 32

    /** Characters of one `getText` answer; also the default when the request omits [KEY_MAX_CHARS]. */
    const val MAX_TEXT_CHARS_PER_CALL = 262_144

    const val MIN_KEYWORD_LENGTH = 1
    const val MAX_KEYWORD_LENGTH = 256
    const val DEFAULT_SEARCH_LIMIT = 100

    /** Hits of one `search` page. */
    const val MAX_SEARCH_HITS = 1000

    const val DEFAULT_PLAN_LIMIT = 500

    /** Entries of one `planImages` page. */
    const val MAX_PLAN_ITEMS = 1000

    /** Inputs of one `run` request (`merge`, `fromImages`). */
    const val MAX_RUN_INPUTS = 1000

    /** Parts of one `planSplit` or `split` request. */
    const val MAX_SPLIT_OUTPUTS = 1000

    /** Largest UTF-8 text or HTML input of `fromText` and `fromHtml`. */
    const val MAX_TEXT_INPUT_BYTES = 16L * 1024 * 1024

    /** Longest password; PDF keeps at most 127 bytes of an AES-256 password. */
    const val MAX_PASSWORD_LENGTH = 127

    /** Largest options or request bundle, measured as the parcel size. */
    const val MAX_OPTIONS_BYTES = 64 * 1024

    /** Largest Bundle answer, measured as the parcel size (below the 1 MiB Binder transaction buffer). */
    const val MAX_ANSWER_BYTES = 768 * 1024

    /** Largest progress, completion or viewer event bundle, measured as the parcel size. */
    const val MAX_EVENT_BYTES = 16 * 1024

    /** Longest [KEY_ERROR_MESSAGE] either side keeps; longer text is truncated. */
    const val MAX_ERROR_MESSAGE_BYTES = 4 * 1024

    /** Smallest interval between two `onProgress` calls of one operation. */
    const val PROGRESS_THROTTLE_MS = 250L

    /** Time the plugin keeps an unclaimed viewer session before closing it with [REASON_TIMEOUT]. */
    const val VIEWER_CLAIM_TIMEOUT_MS = 60_000L

    // Version 2 defaults and ceilings (roadmap D55, D56, D59, D61 - D66, appendix C.4).

    /** Position of the UTF-8 JSON payload among the inputs of a `PdfOps.PAYLOAD_OPS` operation (after the source). */
    const val PAYLOAD_INPUT_INDEX = 1

    /** Largest payload input (roadmap D59); a larger one is `LIMIT_EXCEEDED`. */
    const val MAX_PAYLOAD_BYTES = 16L * 1024 * 1024

    /** Entries of one `getFormFields` page when the request omits [KEY_LIMIT] (or gives 0). */
    const val DEFAULT_FORM_FIELD_LIMIT = 500

    /** Entries of one `getFormFields` page at most; the plugin may answer fewer to stay below [MAX_ANSWER_BYTES]. */
    const val MAX_FORM_FIELD_ITEMS = 500

    /** Unknown field names one `fillForm` error message or warning lists at most (roadmap D56). */
    const val MAX_LISTED_UNKNOWN_FIELDS = 5

    /** Items of one `stamp` payload. */
    const val MAX_STAMP_ITEMS = 64

    /** Image inputs of one `stamp` request. */
    const val MAX_STAMP_IMAGES = 16

    /** Characters of one text stamp before the placeholders are replaced. */
    const val MAX_STAMP_TEXT_LENGTH = 4096

    /** Value of an absent stamp [FIELD_MARGIN], in points (half an inch). */
    const val DEFAULT_STAMP_MARGIN = 36f

    /** Value of an absent stamp [FIELD_GAP_X] or [FIELD_GAP_Y] of a tiled stamp, in points (one inch). */
    const val DEFAULT_STAMP_TILE_GAP = 72f

    /** Absolute value of a stamp [FIELD_PAGE_OFFSET] at most (appendix D Q211). */
    const val MAX_PAGE_OFFSET = 1_000_000

    /** Lines of one `addTextLayer` payload, summed over its pages (roadmap D63). */
    const val MAX_TEXT_LAYER_LINES = 200_000

    /** Entries of one `setOutline` payload, counted over every level (roadmap D66). */
    const val MAX_OUTLINE_ITEMS = 10_000

    /** Depth of one `setOutline` payload, top-level entries counting as depth 1 (roadmap D66). */
    const val MAX_OUTLINE_DEPTH = 32

    /** Characters of one `setInfo` value (the PDF 1.7 implementation limit of a string, 32,767 bytes). */
    const val MAX_INFO_VALUE_LENGTH = 32_767

    const val MIN_IMAGE_DPI = 36
    const val MAX_IMAGE_DPI = 1200
}
