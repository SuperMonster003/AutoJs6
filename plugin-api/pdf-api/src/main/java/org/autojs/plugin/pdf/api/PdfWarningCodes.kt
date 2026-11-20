package org.autojs.plugin.pdf.api

/**
 * Stable codes of the warnings of a finished operation ([PdfContract.KEY_WARNING_CODES], contract version 2, plugin
 * roadmap Q264 (b), Q300 - Q303). A code names one kind of [PdfContract.KEY_WARNINGS] entry, so a reader can show its
 * own text instead of the English original of the plugin; [ARGS] lists the named arguments of each code, which travel
 * in [PdfContract.KEY_WARNING_ARGS]. The English text stays the source of truth: a reader that finds no code, does not
 * know the code or misses an argument shows the English entry. Later plugin versions may add codes (a reader treats a
 * code it does not know as one without own text); a code never changes its meaning and is never reused. Codes are
 * upper-case ASCII letters, digits and underscores ([isWellFormed]).
 *
 * zh-CN: 操作完成时各条警告的稳定代码 ([PdfContract.KEY_WARNING_CODES], 契约版本 2, 插件路线图 Q264 (b), Q300 - Q303). 一个代码对应
 * [PdfContract.KEY_WARNINGS] 中的一类条目, 读方据此显示自己的文案, 不必显示插件的英文原文; [ARGS] 列出每个代码的命名参数, 参数经
 * [PdfContract.KEY_WARNING_ARGS] 传递. 英文原文仍是准绳: 读方找不到代码, 不认识代码或缺少参数时显示英文条目. 插件后续版本可以新增代码
 * (读方把不认识的代码当作没有自有文案); 代码含义永不改变, 也不复用. 代码由大写 ASCII 字母, 数字与下划线组成 ([isWellFormed]).
 */
object PdfWarningCodes {

    // compress.

    /** `compress`: images that cannot be decoded (JPEG 2000, damaged streams) were kept as they were. Arguments: [ARG_COUNT]. */
    const val IMAGES_UNDECODABLE = "IMAGES_UNDECODABLE"

    /** `compress`: images too large to decode on the device were kept as they were. Arguments: [ARG_COUNT]. */
    const val IMAGES_TOO_LARGE = "IMAGES_TOO_LARGE"

    /**
     * `compress`: object streams were asked for but not used, the output has a classic cross-reference table
     * ([PdfContract.KEY_OBJECT_STREAMS] false, roadmap D65). Arguments: [ARG_REASON] (English diagnostic).
     */
    const val OBJECT_STREAMS_NOT_USED = "OBJECT_STREAMS_NOT_USED"

    /** `compress`: the output is not smaller than the source and was written anyway. Arguments: [ARG_SIZE_BYTES], [ARG_SOURCE_BYTES]. */
    const val OUTPUT_NOT_SMALLER = "OUTPUT_NOT_SMALLER"

    // save, split.

    /** `save`, `split`: the outline of the source is damaged and was dropped. No arguments. */
    const val OUTLINE_DAMAGED = "OUTLINE_DAMAGED"

    /** `save`, `split`: the outline could not be adjusted to the new pages and was dropped. Arguments: [ARG_REASON] (English diagnostic, may be empty). */
    const val OUTLINE_NOT_ADJUSTED = "OUTLINE_NOT_ADJUSTED"

    // encrypt, decrypt.

    /** `encrypt`: no owner password was given; a random one keeps the permissions in force for good. No arguments. */
    const val OWNER_PASSWORD_RANDOM = "OWNER_PASSWORD_RANDOM"

    /** `encrypt`: the user password equals the owner password, so the permissions are not in force. No arguments. */
    const val USER_PASSWORD_IS_OWNER = "USER_PASSWORD_IS_OWNER"

    /** `decrypt`: the input is not encrypted and was copied unchanged. No arguments. */
    const val NOT_ENCRYPTED = "NOT_ENCRYPTED"

    // fillForm.

    /**
     * `fillForm` with [PdfContract.KEY_IGNORE_MISSING]: names that match no form field were ignored. Arguments: [ARG_COUNT]
     * (all such names), [ARG_NAMES] (the first [PdfContract.MAX_LISTED_UNKNOWN_FIELDS] in single quotes, joined by ", "),
     * [ARG_MORE] (the names not listed, 0 when all are).
     */
    const val FIELDS_IGNORED = "FIELDS_IGNORED"

    /** `fillForm`: the form has JavaScript actions (format, validation, calculation) that were not run. No arguments. */
    const val FORM_SCRIPTS_NOT_RUN = "FORM_SCRIPTS_NOT_RUN"

    /** `fillForm`: signed signature fields no longer validate in the rewritten copy. Arguments: [ARG_COUNT]. */
    const val SIGNATURES_INVALIDATED = "SIGNATURES_INVALIDATED"

    /** `fillForm`: the static XFA form data was removed, so readers show the AcroForm values. No arguments. */
    const val XFA_REMOVED = "XFA_REMOVED"

    // fromHtml, fromText, fromImages.

    /** `fromHtml`: remote resources were not loaded. Arguments: [ARG_COUNT]. */
    const val REMOTE_RESOURCES_BLOCKED = "REMOTE_RESOURCES_BLOCKED"

    /** `fromText`, `fromHtml`: page size "fit" has no image to fit, A4 was used. Arguments: [ARG_OP] (the operation name). */
    const val FIT_PAGE_SIZE_USED_A4 = "FIT_PAGE_SIZE_USED_A4"

    /**
     * `fromImages`: an image above [PdfContract.MAX_RENDER_PIXELS] was decoded at a lower size (one warning per image).
     * Arguments: [ARG_IMAGE] (counted from 1), [ARG_WIDTH], [ARG_HEIGHT], [ARG_DECODED_WIDTH], [ARG_DECODED_HEIGHT], [ARG_MAX_PIXELS].
     */
    const val IMAGE_DOWNSAMPLED = "IMAGE_DOWNSAMPLED"

    // setInfo, addTextLayer.

    /** `setInfo`: the XMP metadata could not be parsed and was removed. No arguments. */
    const val XMP_REMOVED = "XMP_REMOVED"

    /**
     * `addTextLayer` (and the host's searchable PDF built on it): distinct characters outside the Basic Multilingual Plane
     * beyond the first [ARG_LIMIT] were written as U+FFFD. Arguments: [ARG_COUNT], [ARG_LIMIT].
     */
    const val CHARACTERS_REPLACED = "CHARACTERS_REPLACED"

    // Argument names: JSON fields of a [PdfContract.KEY_WARNING_ARGS] entry. Integers unless noted.

    /** Integer: how many items the warning concerns. */
    const val ARG_COUNT = "count"

    /** String: English diagnostic of the plugin (not localized), possibly empty. */
    const val ARG_REASON = "reason"

    /** Integer: size of the output in bytes. */
    const val ARG_SIZE_BYTES = "sizeBytes"

    /** Integer: size of the source in bytes. */
    const val ARG_SOURCE_BYTES = "sourceBytes"

    /** String: the listed field names, each in single quotes, joined by ", ". */
    const val ARG_NAMES = "names"

    /** Integer: items beyond the listed ones (0 when none). */
    const val ARG_MORE = "more"

    /** String: an operation name of [PdfOps]. */
    const val ARG_OP = "op"

    /** Integer: position of the image among the inputs, counted from 1. */
    const val ARG_IMAGE = "image"

    /** Integer: width of the image in pixels. */
    const val ARG_WIDTH = "width"

    /** Integer: height of the image in pixels. */
    const val ARG_HEIGHT = "height"

    /** Integer: width the image was decoded at. */
    const val ARG_DECODED_WIDTH = "decodedWidth"

    /** Integer: height the image was decoded at. */
    const val ARG_DECODED_HEIGHT = "decodedHeight"

    /** Integer: the pixel ceiling that was exceeded. */
    const val ARG_MAX_PIXELS = "maxPixels"

    /** Integer: the ceiling the count lies beyond. */
    const val ARG_LIMIT = "limit"

    /** Longest code a reader accepts as well formed. */
    const val MAX_CODE_LENGTH = 64

    /** Named arguments of every code of this contract, in the order of the protocol document. */
    val ARGS: Map<String, List<String>> = linkedMapOf(
        IMAGES_UNDECODABLE to listOf(ARG_COUNT),
        IMAGES_TOO_LARGE to listOf(ARG_COUNT),
        OBJECT_STREAMS_NOT_USED to listOf(ARG_REASON),
        OUTPUT_NOT_SMALLER to listOf(ARG_SIZE_BYTES, ARG_SOURCE_BYTES),
        OUTLINE_DAMAGED to emptyList(),
        OUTLINE_NOT_ADJUSTED to listOf(ARG_REASON),
        OWNER_PASSWORD_RANDOM to emptyList(),
        USER_PASSWORD_IS_OWNER to emptyList(),
        NOT_ENCRYPTED to emptyList(),
        FIELDS_IGNORED to listOf(ARG_COUNT, ARG_NAMES, ARG_MORE),
        FORM_SCRIPTS_NOT_RUN to emptyList(),
        SIGNATURES_INVALIDATED to listOf(ARG_COUNT),
        XFA_REMOVED to emptyList(),
        REMOTE_RESOURCES_BLOCKED to listOf(ARG_COUNT),
        FIT_PAGE_SIZE_USED_A4 to listOf(ARG_OP),
        IMAGE_DOWNSAMPLED to listOf(ARG_IMAGE, ARG_WIDTH, ARG_HEIGHT, ARG_DECODED_WIDTH, ARG_DECODED_HEIGHT, ARG_MAX_PIXELS),
        XMP_REMOVED to emptyList(),
        CHARACTERS_REPLACED to listOf(ARG_COUNT, ARG_LIMIT),
    )

    /** Every code of this contract. */
    val ALL: List<String> = ARGS.keys.toList()

    /** Arguments whose JSON value is a string; every other argument is an integer. */
    val STRING_ARGS: Set<String> = setOf(ARG_REASON, ARG_NAMES, ARG_OP)

    private val WELL_FORMED = Regex("[A-Z][A-Z0-9_]*")

    fun isKnown(code: String?): Boolean = code != null && code in ARGS

    /** Whether [code] has the shape of a code (a newer plugin may send codes this contract does not list). */
    fun isWellFormed(code: String?): Boolean = code != null && code.length <= MAX_CODE_LENGTH && WELL_FORMED.matches(code)

    /**
     * The codes of [warningCount] warnings as a reader sees them: entry `i` is the code of warning `i`, or null when the
     * code array is absent, its length differs from [warningCount] (every entry null then), or the entry is empty or not
     * [isWellFormed]. Well-formed codes this contract does not know pass, so scripts see what a newer plugin sent; a reader
     * that renders text checks [isKnown] and otherwise shows the English warning.
     *
     * zh-CN: 读方看到的 [warningCount] 条警告的代码: 第 `i` 项是第 `i` 条警告的代码; 代码数组缺失, 长度与 [warningCount] 不同 (此时全部为
     * null), 或该项为空, 不符合 [isWellFormed] 时为 null. 本契约不认识但格式正确的代码照样通过, 让脚本看到较新插件发来的代码; 显示文案的
     * 读方另查 [isKnown], 不认识时显示英文警告.
     */
    fun align(codes: Array<String?>?, warningCount: Int): List<String?> {
        if (codes == null || codes.size != warningCount) return List(warningCount) { null }
        return codes.map { code -> code?.takeIf(::isWellFormed) }
    }
}
