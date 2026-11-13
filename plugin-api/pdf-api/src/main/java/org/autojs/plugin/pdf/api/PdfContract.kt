package org.autojs.plugin.pdf.api

/**
 * Frozen vocabulary of PDF contract version 1 (3-Paper PDF roadmap D27, D28, appendix C): Bundle keys, JSON field
 * names of the documents carried under [KEY_ITEMS], closed value sets and the ceilings both sides enforce. The request
 * and answer keys of every method are listed in `docs/dev/pdf-plugin-protocol-v1.md`.
 *
 * Contract version 1 sets no default operation timeout (appendix D Q7): long operations end through
 * `IPdfPlugin.cancel`, a stopped script or the death of the callback Binder; [VIEWER_CLAIM_TIMEOUT_MS] only bounds an
 * unclaimed viewer session and [KEY_TIMEOUT] is an explicit option of `fromHtml`.
 *
 * zh-CN: PDF 契约版本 1 的冻结词汇 (3-Paper PDF 路线图 D27, D28, 附录 C): Bundle 键, [KEY_ITEMS] 所载 JSON 文档的字段名, 封闭取值集合与
 * 双方都执行的上限. 各方法的请求与应答键见 `docs/dev/pdf-plugin-protocol-v1.md`. 契约版本 1 不设默认操作超时 (附录 D Q7): 长操作只经
 * `IPdfPlugin.cancel`, 脚本停止或回调 Binder 死亡结束; [VIEWER_CLAIM_TIMEOUT_MS] 只限制未被认领的查看器会话, [KEY_TIMEOUT] 是
 * `fromHtml` 的显式选项.
 */
object PdfContract {

    /** The newest version this vocabulary describes. */
    const val CONTRACT_VERSION = 1
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = 1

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

    /** String array: non-fatal notes of a finished operation (skipped resources, replaced fonts). */
    const val KEY_WARNINGS = "warnings"

    // Opening.

    /** String: file name of the document as the host knows it (`open`, `openViewer`, `run` options; diagnostics only). */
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

    /** String: a JSON array of objects whose fields are the FIELD_* names (outline, search hits, image and split manifests). */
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
    val STAGES: Set<String> = setOf(STAGE_OPENING, STAGE_PROCESSING, STAGE_WRITING)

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
}
