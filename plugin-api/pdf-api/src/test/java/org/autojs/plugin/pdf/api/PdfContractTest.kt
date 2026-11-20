package org.autojs.plugin.pdf.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class PdfContractTest {

    @Test
    fun identityAndDiscoveryLiteralsAreStable() {
        assertEquals(PluginActions.INFO, PdfActions.INFO)
        assertEquals("org.autojs.plugin.PDF", PdfActions.SERVICE_ACTION)
        assertEquals("pdf", PdfActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", PdfActions.PLUGIN_PERMISSION)
        assertEquals("org.autojs.plugin.PDF_VIEWER_OPEN", PdfActions.VIEWER_ACTIVITY_ACTION)
        assertEquals("org.autojs.plugin.pdf.extra.SESSION_TOKEN", PdfActions.EXTRA_SESSION_TOKEN)
        assertEquals("org.autojs.plugin.PDF_PACKAGED", PdfActions.PACKAGED_SERVICE_ACTION)
        assertEquals("org.autojs.plugin.pdf.permission.RUNTIME", PdfActions.PACKAGED_PERMISSION)
        assertEquals("org.autojs.plugin.PDF_PACKAGED_VIEWER_OPEN", PdfActions.PACKAGED_VIEWER_ACTIVITY_ACTION)

        assertEquals("three-paper-pdf", PdfIds.PLUGIN_ID)
        assertEquals("pdf", PdfIds.ENGINE)
        assertEquals("pdf", PdfIds.CATEGORY)
        assertEquals(PdfActions.SERVICE_CATEGORY, PdfIds.CATEGORY)
        assertEquals("default", PdfIds.VARIANT_DEFAULT)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.paper.pdf", PdfIds.OFFICIAL_PACKAGE)
        assertEquals(6641L, PdfIds.REQUIRED_HOST_VERSION_CODE)

        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, PdfCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals("pdfContractVersion", PdfCapabilityKeys.CONTRACT_VERSION)
        assertEquals("pdfMaxContractVersion", PdfCapabilityKeys.MAX_CONTRACT_VERSION)
        assertEquals("pdfFeatures", PdfCapabilityKeys.FEATURES)
        assertEquals("pdfMaxOpenDocuments", PdfCapabilityKeys.MAX_OPEN_DOCUMENTS)
        assertEquals("pdfMaxRenderPixels", PdfCapabilityKeys.MAX_RENDER_PIXELS)
        assertEquals("pdfRenderConcurrency", PdfCapabilityKeys.RENDER_CONCURRENCY)
        assertEquals("pdfPdfboxVersion", PdfCapabilityKeys.PDFBOX_VERSION)
        val capabilityKeys = constantsOf(PdfCapabilityKeys::class.java, "")
        assertEquals(capabilityKeys.size, capabilityKeys.values.toSet().size)
    }

    @Test
    fun contractVersionRangeIncludesItsBoundsAndRejectsNeighbours() {
        // The baseline stays 1 so that a plugin built against version 2 still declares pdfContractVersion 1 (D58).
        // zh-CN: 基线保持为 1, 按版本 2 构建的插件仍声明 pdfContractVersion 1 (D58).
        assertEquals(1, PdfContract.CONTRACT_VERSION)
        assertEquals(1, PdfContract.CONTRACT_VERSION_1)
        assertEquals(2, PdfContract.CONTRACT_VERSION_2)
        assertEquals(PdfContract.CONTRACT_VERSION_1, PdfContract.MIN_CONTRACT_VERSION)
        assertEquals(PdfContract.CONTRACT_VERSION_2, PdfContract.MAX_CONTRACT_VERSION)
        assertEquals(PdfContract.MIN_CONTRACT_VERSION, PdfContract.CONTRACT_VERSION)
        assertTrue(PdfContract.CONTRACT_VERSION in PdfContract.MIN_CONTRACT_VERSION..PdfContract.MAX_CONTRACT_VERSION)
        assertTrue(PdfContract.supportsContractVersion(PdfContract.CONTRACT_VERSION_2))
        assertTrue(PdfContract.supportsContractVersion(PdfContract.MIN_CONTRACT_VERSION))
        assertTrue(PdfContract.supportsContractVersion(PdfContract.MAX_CONTRACT_VERSION))
        assertFalse(PdfContract.supportsContractVersion(PdfContract.MIN_CONTRACT_VERSION - 1))
        assertFalse(PdfContract.supportsContractVersion(PdfContract.MAX_CONTRACT_VERSION + 1))
    }

    @Test
    fun bundleKeysAreUniqueAndMatchTheProtocolDocument() {
        val keys = constants("KEY_")
        assertEquals(keys.size, keys.values.toSet().size)
        assertEquals(
            listOf(
                // Common.
                "contractVersion", "requestId", "op", "errorCode", "errorMessage", "warnings",
                // Opening.
                "displayName", "password", "passwords", "displayNames",
                // Pages and rendering.
                "pages", "page", "dpi", "scale", "width", "height", "transparent", "transport", "sharedMemory",
                "rowBytes", "format", "quality",
                // Text, outline and search.
                "layout", "maxChars", "offset", "limit", "keyword", "caseSensitive", "wholeWord", "texts",
                "pageNumbers", "hasMore", "nextPage", "nextOffset", "items",
                // Page operations.
                "ranges", "every", "order", "degrees", "rotatePages", "deletePages", "outline", "index",
                // Generation.
                "pageSize", "fit", "margin", "orientation", "fontSize", "lineSpacing", "title", "baseUrl", "timeout",
                "javaScript",
                // Encryption.
                "userPassword", "ownerPassword", "permissions", "keyLength",
                // Document information.
                "pageCount", "pageWidths", "pageHeights", "pageRotations", "author", "subject", "keywords", "creator",
                "producer", "creationDate", "modificationDate", "pdfVersion", "encrypted", "sizeBytes",
                // Progress.
                "opId", "percent", "stage", "current", "total",
                // Viewer sessions.
                "token", "reason", "zoom", "visible",
                // Version 2: getInfo answer, request options, completion keys (appendix C.4).
                "formFieldCount", "xfa",
                "ignoreMissing", "force", "imageDpi", "imageQuality", "removeMetadata", "objectStreams", "imageCount", "hasFont",
                "filled", "layerPages", "skippedPages", "lines", "sourceBytes", "imagesTotal", "imagesRecompressed", "imagesSkipped",
                // Version 2: warning codes and arguments (Q264 (b), Q300).
                "warningCodes", "warningArgs",
            ).sorted(),
            keys.values.sorted(),
        )
        assertEquals("contractVersion", PdfContract.KEY_CONTRACT_VERSION)
        assertEquals("errorCode", PdfContract.KEY_ERROR_CODE)
        assertEquals("errorMessage", PdfContract.KEY_ERROR_MESSAGE)
        assertEquals("token", PdfContract.KEY_TOKEN)
        assertEquals("keyLength", PdfContract.KEY_KEY_LENGTH)
        assertEquals("displayNames", PdfContract.KEY_DISPLAY_NAMES)
        assertEquals("javaScript", PdfContract.KEY_JAVA_SCRIPT)
        // Q61 = A: fromHtml runs the page's JavaScript unless asked not to. zh-CN: 未要求关闭时 fromHtml 执行页面 JavaScript.
        assertTrue(PdfContract.DEFAULT_JAVA_SCRIPT)
    }

    @Test
    fun jsonFieldNamesAreUniqueAndShareTheKeyNamesTheyMirror() {
        val fields = constants("FIELD_")
        assertEquals(fields.size, fields.values.toSet().size)
        assertEquals(
            setOf(
                "title", "page", "level", "rects", "context", "index", "width", "height", "format", "pages", "pageCount", "sizeBytes",
                // Version 2: form field entries (D62).
                "name", "type", "value", "defaultValue", "options", "label", "readOnly", "required", "multiline", "password",
                "maxLength", "multiSelect", "rect", "widgets", "signed",
                // Version 2: payloads (D59, D61, D63, D66).
                "values", "flatten", "items", "text", "image", "position", "offsetX", "offsetY", "rotation", "opacity", "fontSize",
                "color", "bold", "italic", "tile", "gapX", "gapY", "layer", "scale", "margin", "layers", "lines", "bounds", "info",
                "author", "subject", "keywords", "creator", "children",
                // Version 2: the page offset of text stamps (appendix D Q211).
                "pageOffset",
            ),
            fields.values.toSet(),
        )
        // A field that carries the same value as a Bundle key uses the same name, so scripts see one spelling.
        assertEquals(PdfContract.KEY_PAGE, PdfContract.FIELD_PAGE)
        assertEquals(PdfContract.KEY_INDEX, PdfContract.FIELD_INDEX)
        assertEquals(PdfContract.KEY_PAGES, PdfContract.FIELD_PAGES)
        assertEquals(PdfContract.KEY_PAGE_COUNT, PdfContract.FIELD_PAGE_COUNT)
        assertEquals(PdfContract.KEY_SIZE_BYTES, PdfContract.FIELD_SIZE_BYTES)
        assertEquals(PdfContract.KEY_FORMAT, PdfContract.FIELD_FORMAT)
        assertEquals(PdfContract.KEY_ITEMS, PdfContract.FIELD_ITEMS)
        assertEquals(PdfContract.KEY_FONT_SIZE, PdfContract.FIELD_FONT_SIZE)
        assertEquals(PdfContract.KEY_SCALE, PdfContract.FIELD_SCALE)
        assertEquals(PdfContract.KEY_MARGIN, PdfContract.FIELD_MARGIN)
        assertEquals(PdfContract.KEY_TITLE, PdfContract.FIELD_TITLE)
        assertEquals(PdfContract.KEY_AUTHOR, PdfContract.FIELD_AUTHOR)
        assertEquals(PdfContract.KEY_SUBJECT, PdfContract.FIELD_SUBJECT)
        assertEquals(PdfContract.KEY_KEYWORDS, PdfContract.FIELD_KEYWORDS)
        assertEquals(PdfContract.KEY_CREATOR, PdfContract.FIELD_CREATOR)
        // The setOutline entries reuse the names of the getOutline items, so a script can pass pdf.outline() back (D66).
        // zh-CN: setOutline 的条目沿用 getOutline 条目的字段名, 脚本可以把 pdf.outline() 的结果传回 (D66).
        assertEquals("title", PdfContract.FIELD_TITLE)
        assertEquals("page", PdfContract.FIELD_PAGE)
    }

    @Test
    fun closedValueSetsAreFrozen() {
        assertEquals(setOf("sharedMemory", "file"), PdfContract.TRANSPORTS)
        assertEquals(setOf("png", "jpeg", "webp"), PdfContract.RENDER_FORMATS)
        assertEquals(setOf("jpeg", "png"), PdfContract.IMAGE_FORMATS)
        assertTrue(PdfContract.RENDER_FORMATS.containsAll(PdfContract.IMAGE_FORMATS))
        assertEquals(setOf("reading", "raw"), PdfContract.LAYOUTS)
        assertEquals(setOf("merge", "none"), PdfContract.OUTLINE_MODES)
        assertEquals(setOf("fit", "A4", "Letter"), PdfContract.PAGE_SIZES)
        assertEquals(setOf("contain", "cover"), PdfContract.FITS)
        assertEquals(setOf("auto", "portrait", "landscape"), PdfContract.ORIENTATIONS)
        assertEquals(
            setOf("print", "copy", "modify", "annotate", "fillForms", "extractForAccessibility", "assemble", "printHighQuality"),
            PdfContract.PERMISSIONS,
        )
        assertEquals(setOf(128, 256), PdfContract.ENCRYPTION_KEY_LENGTHS)
        assertEquals(256, PdfContract.DEFAULT_ENCRYPTION_KEY_LENGTH)
        assertTrue(PdfContract.DEFAULT_ENCRYPTION_KEY_LENGTH in PdfContract.ENCRYPTION_KEY_LENGTHS)
        assertEquals(setOf("opening", "processing", "writing", "verifying"), PdfContract.STAGES)
        assertEquals(setOf("closed", "replaced", "timeout", "finished"), PdfContract.REASONS)
        assertEquals(setOf("render.sharedMemory", "generate.html", "crypto.aes256", "viewer"), PdfContract.FEATURES)

        assertEquals(constants("TRANSPORT_").values.toSet(), PdfContract.TRANSPORTS)
        assertEquals(constants("FORMAT_").values.toSet(), PdfContract.RENDER_FORMATS)
        assertEquals(constants("LAYOUT_").values.toSet(), PdfContract.LAYOUTS)
        assertEquals(constants("OUTLINE_").values.toSet(), PdfContract.OUTLINE_MODES)
        assertEquals(constants("PAGE_SIZE_").values.toSet(), PdfContract.PAGE_SIZES)
        assertEquals(constants("FIT_").values.toSet(), PdfContract.FITS)
        assertEquals(constants("ORIENTATION_").values.toSet(), PdfContract.ORIENTATIONS)
        assertEquals(constants("PERMISSION_").values.toSet(), PdfContract.PERMISSIONS)
        assertEquals(constants("STAGE_").values.toSet(), PdfContract.STAGES)
        assertEquals(constants("REASON_").values.toSet(), PdfContract.REASONS)
        assertEquals(constants("FEATURE_").values.toSet(), PdfContract.FEATURES)

        // Version 2 (D55, D61, D62). zh-CN: 版本 2.
        assertEquals(setOf("text", "checkbox", "radio", "combo", "list", "button", "signature"), PdfContract.FORM_FIELD_TYPES)
        assertEquals(constants("FORM_FIELD_").values.toSet(), PdfContract.FORM_FIELD_TYPES)
        assertEquals(PdfContract.FORM_FIELD_TYPES - setOf("button", "signature"), PdfContract.FILLABLE_FORM_FIELD_TYPES)
        assertEquals(setOf("static", "dynamic"), PdfContract.XFA_KINDS)
        assertEquals(constants("XFA_").values.toSet(), PdfContract.XFA_KINDS)
        assertEquals(setOf("text", "image"), PdfContract.STAMP_TYPES)
        assertEquals(constants("STAMP_").values.toSet(), PdfContract.STAMP_TYPES)
        assertEquals(setOf("over", "under"), PdfContract.LAYERS)
        assertEquals(constants("LAYER_").values.toSet(), PdfContract.LAYERS)
        assertEquals(
            listOf(
                "top-left", "top-center", "top-right", "center-left", "center", "center-right", "bottom-left", "bottom-center",
                "bottom-right",
            ),
            PdfContract.POSITIONS.toList(),
        )
        assertEquals(constants("POSITION_").values.toSet(), PdfContract.POSITIONS)
        assertEquals(setOf("{page}", "{total}", "{date}", "{name}"), PdfContract.PLACEHOLDERS)
        assertEquals(constants("PLACEHOLDER_").values.toSet(), PdfContract.PLACEHOLDERS)
        assertEquals(constants("COMPRESS_PRESET_").values.toSet(), PdfContract.COMPRESS_PRESETS.map { it.name }.toSet())

        assertTrue(PdfContract.isKnownTransport(PdfContract.TRANSPORT_FILE))
        assertFalse(PdfContract.isKnownTransport(null))
        assertFalse(PdfContract.isKnownTransport("ashmem"))
        listOf(0, 90, 180, 270, 360, -90, 450).forEach { assertTrue("$it", PdfContract.isValidDegrees(it)) }
        listOf(1, 45, 89, 91, -45).forEach { assertFalse("$it", PdfContract.isValidDegrees(it)) }

        assertEquals("lossless", PdfContract.QUALITY_LOSSLESS)
        assertTrue(PdfContract.DEFAULT_QUALITY in PdfContract.MIN_QUALITY..PdfContract.MAX_QUALITY)
    }

    @Test
    fun operationNamesAreUniqueAndPartitioned() {
        assertEquals(
            listOf(
                "info", "outline", "text", "search", "render", "renderToFile", "planImages", "extractImage",
                "merge", "planSplit", "split", "save", "fromImages", "fromText", "fromHtml", "encrypt", "decrypt", "openViewer",
            ),
            PdfOps.V1,
        )
        assertEquals(listOf("formFields", "fillForm", "stamp", "addTextLayer", "compress", "setInfo", "setOutline"), PdfOps.V2)
        // Version 2 only appends. zh-CN: 版本 2 只追加.
        assertEquals(PdfOps.V1 + PdfOps.V2, PdfOps.ALL)
        assertEquals(PdfOps.ALL.size, PdfOps.ALL.toSet().size)
        assertEquals(constantsOf(PdfOps::class.java, "").values.toSet(), PdfOps.ALL.toSet())
        assertEquals(listOf("merge", "fromImages", "fromText", "fromHtml", "encrypt", "decrypt"), PdfOps.RUN_OPS_V1)
        assertEquals(listOf("fillForm", "stamp", "addTextLayer", "compress", "setInfo", "setOutline"), PdfOps.RUN_OPS_V2)
        assertEquals(PdfOps.RUN_OPS_V1 + PdfOps.RUN_OPS_V2, PdfOps.RUN_OPS)
        assertTrue(PdfOps.V1.containsAll(PdfOps.RUN_OPS_V1))
        assertTrue(PdfOps.V2.containsAll(PdfOps.RUN_OPS_V2))
        assertEquals(listOf(PdfOps.FORM_FIELDS), PdfOps.V2 - PdfOps.RUN_OPS_V2.toSet())
        assertEquals(PdfOps.RUN_OPS_V2 - PdfOps.COMPRESS, PdfOps.PAYLOAD_OPS)
        assertTrue(PdfOps.ALL.containsAll(PdfOps.CANCELLABLE))
        assertTrue(PdfOps.CANCELLABLE.containsAll(PdfOps.RUN_OPS))
        assertEquals(setOf(PdfOps.SPLIT, PdfOps.SAVE), PdfOps.CANCELLABLE.toSet() - PdfOps.RUN_OPS.toSet())
        assertTrue(PdfOps.isRunOp(PdfOps.MERGE))
        assertTrue(PdfOps.isRunOp(PdfOps.COMPRESS))
        assertFalse(PdfOps.isRunOp(PdfOps.SPLIT))
        assertFalse(PdfOps.isRunOp(PdfOps.FORM_FIELDS))
        assertFalse(PdfOps.isRunOp(null))
        assertTrue(PdfOps.isPayloadOp(PdfOps.STAMP))
        assertFalse(PdfOps.isPayloadOp(PdfOps.COMPRESS))
        assertFalse(PdfOps.isPayloadOp(PdfOps.MERGE))
        assertFalse(PdfOps.isPayloadOp(null))
    }

    @Test
    fun everyOperationBelongsToTheVersionThatIntroducedIt() {
        PdfOps.V1.forEach { op -> assertEquals(op, 1, PdfOps.versionOf(op)) }
        PdfOps.V2.forEach { op -> assertEquals(op, 2, PdfOps.versionOf(op)) }
        assertEquals(0, PdfOps.versionOf(null))
        assertEquals(0, PdfOps.versionOf("watermark"))
        assertEquals(0, PdfOps.versionOf(""))

        // A version-1 peer may use exactly the version-1 names, a version-2 peer every name. zh-CN: 版本 1 的对端只能用版本 1 的名称.
        assertEquals(PdfOps.V1, PdfOps.availableIn(1))
        assertEquals(PdfOps.ALL, PdfOps.availableIn(2))
        assertEquals(PdfOps.ALL, PdfOps.availableIn(3))
        assertEquals(emptyList<String>(), PdfOps.availableIn(0))
        assertTrue(PdfOps.isAvailable(PdfOps.MERGE, 1))
        assertTrue(PdfOps.isAvailable(PdfOps.MERGE, 2))
        assertFalse(PdfOps.isAvailable(PdfOps.COMPRESS, 1))
        assertTrue(PdfOps.isAvailable(PdfOps.COMPRESS, 2))
        assertFalse(PdfOps.isAvailable(PdfOps.FORM_FIELDS, 1))
        assertTrue(PdfOps.isAvailable(PdfOps.FORM_FIELDS, 2))
        assertFalse(PdfOps.isAvailable("watermark", 2))
        assertFalse(PdfOps.isAvailable(null, 2))
        assertEquals(PdfOps.RUN_OPS_V1, PdfOps.RUN_OPS.filter { PdfOps.isAvailable(it, 1) })
    }

    @Test
    fun ceilingsAreLayered() {
        assertEquals(144, PdfContract.DEFAULT_DPI)
        assertEquals(16_000_000L, PdfContract.MAX_RENDER_PIXELS)
        assertEquals(4, PdfContract.BYTES_PER_PIXEL)
        assertEquals(8, PdfContract.MAX_OPEN_DOCUMENTS)
        assertEquals(262_144, PdfContract.MAX_TEXT_CHARS_PER_CALL)
        assertEquals(256, PdfContract.MAX_KEYWORD_LENGTH)
        assertEquals(127, PdfContract.MAX_PASSWORD_LENGTH)
        assertEquals(250L, PdfContract.PROGRESS_THROTTLE_MS)
        assertEquals(60_000L, PdfContract.VIEWER_CLAIM_TIMEOUT_MS)

        val ceilings = listOf(
            PdfContract.DEFAULT_DPI.toLong(),
            PdfContract.MIN_DPI.toLong(),
            PdfContract.MAX_DPI.toLong(),
            PdfContract.MAX_RENDER_PIXELS,
            PdfContract.MAX_RENDER_FILE_BYTES,
            PdfContract.MAX_OPEN_DOCUMENTS.toLong(),
            PdfContract.MAX_DOCUMENTS_PER_HOST.toLong(),
            PdfContract.MAX_TEXT_CHARS_PER_CALL.toLong(),
            PdfContract.MIN_KEYWORD_LENGTH.toLong(),
            PdfContract.MAX_KEYWORD_LENGTH.toLong(),
            PdfContract.DEFAULT_SEARCH_LIMIT.toLong(),
            PdfContract.MAX_SEARCH_HITS.toLong(),
            PdfContract.DEFAULT_PLAN_LIMIT.toLong(),
            PdfContract.MAX_PLAN_ITEMS.toLong(),
            PdfContract.MAX_RUN_INPUTS.toLong(),
            PdfContract.MAX_SPLIT_OUTPUTS.toLong(),
            PdfContract.MAX_TEXT_INPUT_BYTES,
            PdfContract.MAX_PASSWORD_LENGTH.toLong(),
            PdfContract.MAX_OPTIONS_BYTES.toLong(),
            PdfContract.MAX_ANSWER_BYTES.toLong(),
            PdfContract.MAX_EVENT_BYTES.toLong(),
            PdfContract.MAX_ERROR_MESSAGE_BYTES.toLong(),
            PdfContract.PROGRESS_THROTTLE_MS,
            PdfContract.VIEWER_CLAIM_TIMEOUT_MS,
        )
        ceilings.forEach { value -> assertTrue("ceiling $value must be positive", value > 0L) }

        assertTrue(PdfContract.DEFAULT_DPI in PdfContract.MIN_DPI..PdfContract.MAX_DPI)
        // An A4 page at the default resolution stays well inside the pixel ceiling (roadmap D17).
        assertTrue(1190L * 1684L <= PdfContract.MAX_RENDER_PIXELS)
        // The largest bitmap still fits an int-sized SharedMemory region.
        assertTrue(PdfContract.MAX_RENDER_PIXELS * PdfContract.BYTES_PER_PIXEL <= Int.MAX_VALUE)
        assertTrue(PdfContract.MAX_OPEN_DOCUMENTS <= PdfContract.MAX_DOCUMENTS_PER_HOST)
        // One getText answer, two bytes per UTF-16 char, fits a Bundle answer below the Binder buffer.
        assertTrue(PdfContract.MAX_TEXT_CHARS_PER_CALL * 2L < PdfContract.MAX_ANSWER_BYTES)
        assertTrue(PdfContract.MAX_ANSWER_BYTES < 1024 * 1024)
        assertTrue(PdfContract.MIN_KEYWORD_LENGTH <= PdfContract.MAX_KEYWORD_LENGTH)
        assertTrue(PdfContract.DEFAULT_SEARCH_LIMIT <= PdfContract.MAX_SEARCH_HITS)
        assertTrue(PdfContract.DEFAULT_PLAN_LIMIT <= PdfContract.MAX_PLAN_ITEMS)
        assertTrue(PdfContract.MAX_ERROR_MESSAGE_BYTES < PdfContract.MAX_EVENT_BYTES)
        assertTrue(PdfContract.MAX_EVENT_BYTES < PdfContract.MAX_OPTIONS_BYTES)
        assertTrue(PdfContract.MAX_OPTIONS_BYTES < PdfContract.MAX_ANSWER_BYTES)
        // Passwords of every merge input fit one request bundle (UTF-16, plus array overhead).
        assertTrue(PdfContract.MAX_PASSWORD_LENGTH * 2L * 100 < PdfContract.MAX_OPTIONS_BYTES)
        assertTrue(PdfContract.PROGRESS_THROTTLE_MS < PdfContract.VIEWER_CLAIM_TIMEOUT_MS)

        // Version 2 (appendix C.4). zh-CN: 版本 2.
        assertEquals(1, PdfContract.PAYLOAD_INPUT_INDEX)
        assertEquals(16L * 1024 * 1024, PdfContract.MAX_PAYLOAD_BYTES)
        assertEquals(500, PdfContract.DEFAULT_FORM_FIELD_LIMIT)
        assertEquals(500, PdfContract.MAX_FORM_FIELD_ITEMS)
        assertEquals(5, PdfContract.MAX_LISTED_UNKNOWN_FIELDS)
        assertEquals(64, PdfContract.MAX_STAMP_ITEMS)
        assertEquals(16, PdfContract.MAX_STAMP_IMAGES)
        assertEquals(4096, PdfContract.MAX_STAMP_TEXT_LENGTH)
        assertEquals(36f, PdfContract.DEFAULT_STAMP_MARGIN)
        assertEquals(72f, PdfContract.DEFAULT_STAMP_TILE_GAP)
        assertEquals(1_000_000, PdfContract.MAX_PAGE_OFFSET)
        assertEquals(200_000, PdfContract.MAX_TEXT_LAYER_LINES)
        assertEquals(10_000, PdfContract.MAX_OUTLINE_ITEMS)
        assertEquals(32, PdfContract.MAX_OUTLINE_DEPTH)
        assertEquals(32_767, PdfContract.MAX_INFO_VALUE_LENGTH)
        assertEquals(36, PdfContract.MIN_IMAGE_DPI)
        assertEquals(1200, PdfContract.MAX_IMAGE_DPI)
        assertTrue(PdfContract.DEFAULT_FORM_FIELD_LIMIT <= PdfContract.MAX_FORM_FIELD_ITEMS)
        // The payload is an input file, so it may exceed every Bundle ceiling; it is bounded like the text of fromText.
        // zh-CN: payload 是输入文件, 可以超过所有 Bundle 上限; 与 fromText 的文本同一上限.
        assertEquals(PdfContract.MAX_TEXT_INPUT_BYTES, PdfContract.MAX_PAYLOAD_BYTES)
        assertTrue(PdfContract.MAX_PAYLOAD_BYTES > PdfContract.MAX_ANSWER_BYTES)
        // A stamp request (source, payload, every image, a font) stays within the input count of run.
        // zh-CN: stamp 请求 (源, payload, 全部图片, 字体) 不超过 run 的输入数上限.
        assertTrue(2 + PdfContract.MAX_STAMP_IMAGES + 1 <= PdfContract.MAX_RUN_INPUTS)
        assertTrue(PdfContract.MAX_STAMP_IMAGES <= PdfContract.MAX_STAMP_ITEMS)
        assertTrue(PdfContract.MAX_OUTLINE_DEPTH <= PdfContract.MAX_OUTLINE_ITEMS)
        listOf(PdfContract.DEFAULT_IMAGE_DPI, PdfContract.COMPRESS_LOW_IMAGE_DPI, PdfContract.COMPRESS_HIGH_IMAGE_DPI).forEach { dpi ->
            assertTrue("$dpi", dpi in PdfContract.MIN_IMAGE_DPI..PdfContract.MAX_IMAGE_DPI)
        }
        assertTrue(PdfContract.DEFAULT_OBJECT_STREAMS)

        // Contract version 1 has no default operation timeout (appendix D Q7).
        val timeouts = PdfContract::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.name.endsWith("_TIMEOUT_MS") }
            .map { it.name }
        assertEquals(listOf("VIEWER_CLAIM_TIMEOUT_MS"), timeouts)
    }

    @Test
    fun compressPresetsMatchDecisionD55() {
        assertEquals(
            listOf(
                PdfContract.CompressPreset("low", 96, 60),
                PdfContract.CompressPreset("medium", 150, 75),
                PdfContract.CompressPreset("high", 220, 85),
            ),
            PdfContract.COMPRESS_PRESETS,
        )
        // The default preset is the default pair of numbers. zh-CN: 默认预设即默认的一组数值.
        val medium = PdfContract.compressPreset(PdfContract.DEFAULT_COMPRESS_PRESET)
        assertEquals(PdfContract.DEFAULT_IMAGE_DPI, medium?.imageDpi)
        assertEquals(PdfContract.DEFAULT_IMAGE_QUALITY, medium?.imageQuality)
        assertEquals(96, PdfContract.compressPreset("low")?.imageDpi)
        assertEquals(85, PdfContract.compressPreset("high")?.imageQuality)
        assertNull(PdfContract.compressPreset("ultra"))
        assertNull(PdfContract.compressPreset(null))
        // From the smallest output to the best images: resolution and quality grow. zh-CN: 从输出最小到图片最好, 分辨率与质量递增.
        PdfContract.COMPRESS_PRESETS.zipWithNext().forEach { (smaller, larger) ->
            assertTrue(smaller.imageDpi < larger.imageDpi)
            assertTrue(smaller.imageQuality < larger.imageQuality)
        }
        PdfContract.COMPRESS_PRESETS.forEach { preset ->
            assertTrue(preset.name, preset.imageQuality in PdfContract.MIN_QUALITY..PdfContract.MAX_QUALITY)
        }
    }

    @Test
    fun errorCodesMatchAppendixC3Snapshot() {
        assertEquals(
            listOf(
                "PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE",
                "INVALID_ARGUMENT", "FILE_NOT_FOUND", "INVALID_PDF", "PASSWORD_REQUIRED", "WRONG_PASSWORD",
                "PERMISSION_DENIED", "PAGE_OUT_OF_RANGE", "LIMIT_EXCEEDED", "SESSION_CLOSED", "UI_REQUIRES_FOREGROUND",
                "OCR_UNAVAILABLE", "STORAGE_PERMISSION_DENIED", "CANCELLED", "TIMEOUT", "UNSUPPORTED", "IO_ERROR",
                "INTERNAL",
            ),
            PdfErrorCodes.ALL,
        )
        assertEquals(PdfErrorCodes.ALL.size, PdfErrorCodes.ALL.toSet().size)
        val declared = constantsOf(PdfErrorCodes::class.java, "")
        assertEquals(declared.values.toSet(), PdfErrorCodes.ALL.toSet())
        PdfErrorCodes.ALL.forEach { code ->
            assertEquals(code, code.uppercase())
            assertTrue(code, PdfErrorCodes.isKnown(code))
        }
        assertFalse(PdfErrorCodes.isKnown(null))
        assertFalse(PdfErrorCodes.isKnown("NOT_A_CODE"))
        assertEquals(setOf("PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE"), PdfErrorCodes.HOST_ONLY)
        assertTrue(PdfErrorCodes.HOST_ONLY.all(PdfErrorCodes::isKnown))
    }

    @Test
    fun exceptionMessagesRoundTripThroughEncodeAndDecode() {
        assertEquals("PAGE_OUT_OF_RANGE: 12 > 10", PdfErrorCodes.encode(PdfErrorCodes.PAGE_OUT_OF_RANGE, "12 > 10"))
        assertEquals("SESSION_CLOSED", PdfErrorCodes.encode(PdfErrorCodes.SESSION_CLOSED))
        assertEquals("SESSION_CLOSED", PdfErrorCodes.encode(PdfErrorCodes.SESSION_CLOSED, "  "))
        assertEquals("PAGE_OUT_OF_RANGE" to "12 > 10", PdfErrorCodes.decode("PAGE_OUT_OF_RANGE: 12 > 10"))
        assertEquals("SESSION_CLOSED" to "", PdfErrorCodes.decode("SESSION_CLOSED"))
        assertEquals("INVALID_ARGUMENT" to "a: b: c", PdfErrorCodes.decode(" INVALID_ARGUMENT: a: b: c "))
        assertNull(PdfErrorCodes.decode(null))
        assertNull(PdfErrorCodes.decode(""))
        assertNull(PdfErrorCodes.decode("Something went wrong"))
        assertNull(PdfErrorCodes.decode("SESSION_CLOSED_LATER: x"))
        PdfErrorCodes.ALL.forEach { code ->
            assertEquals(code to "detail", PdfErrorCodes.decode(PdfErrorCodes.encode(code, "detail")))
        }
        val failure = runCatching { PdfErrorCodes.encode("NOT_A_CODE", "x") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun warningCodesAreStableAndMatchTheProtocolDocument() {
        assertEquals("warningCodes", PdfContract.KEY_WARNING_CODES)
        assertEquals("warningArgs", PdfContract.KEY_WARNING_ARGS)
        // The code table of the protocol document ("Warning codes"), in its order. zh-CN: 协议文档代码表, 顺序一致.
        val table = linkedMapOf(
            "IMAGES_UNDECODABLE" to listOf("count"),
            "IMAGES_TOO_LARGE" to listOf("count"),
            "OBJECT_STREAMS_NOT_USED" to listOf("reason"),
            "OUTPUT_NOT_SMALLER" to listOf("sizeBytes", "sourceBytes"),
            "OUTLINE_DAMAGED" to emptyList(),
            "OUTLINE_NOT_ADJUSTED" to listOf("reason"),
            "OWNER_PASSWORD_RANDOM" to emptyList(),
            "USER_PASSWORD_IS_OWNER" to emptyList(),
            "NOT_ENCRYPTED" to emptyList(),
            "FIELDS_IGNORED" to listOf("count", "names", "more"),
            "FORM_SCRIPTS_NOT_RUN" to emptyList(),
            "SIGNATURES_INVALIDATED" to listOf("count"),
            "XFA_REMOVED" to emptyList(),
            "REMOTE_RESOURCES_BLOCKED" to listOf("count"),
            "FIT_PAGE_SIZE_USED_A4" to listOf("op"),
            "IMAGE_DOWNSAMPLED" to listOf("image", "width", "height", "decodedWidth", "decodedHeight", "maxPixels"),
            "XMP_REMOVED" to emptyList(),
            "CHARACTERS_REPLACED" to listOf("count", "limit"),
        )
        assertEquals(table.entries.toList(), PdfWarningCodes.ARGS.entries.toList())
        assertEquals(table.keys.toList(), PdfWarningCodes.ALL)
        val declared = constantsOf(PdfWarningCodes::class.java, "")
        val codes = declared.filterKeys { !it.startsWith("ARG_") }
        assertEquals(codes.keys, codes.values.toSet())
        assertEquals(codes.values.toSet(), PdfWarningCodes.ALL.toSet())
        val args = declared.filterKeys { it.startsWith("ARG_") }.values
        assertEquals(args.size, args.toSet().size)
        assertEquals(args.toSet(), PdfWarningCodes.ARGS.values.flatten().toSet())
        assertTrue(args.containsAll(PdfWarningCodes.STRING_ARGS))
        assertEquals(setOf("reason", "names", "op"), PdfWarningCodes.STRING_ARGS)
        PdfWarningCodes.ALL.forEach { code ->
            assertTrue(code, PdfWarningCodes.isKnown(code))
            assertTrue(code, PdfWarningCodes.isWellFormed(code))
        }
        assertFalse(PdfWarningCodes.isKnown(null))
        assertFalse(PdfWarningCodes.isKnown("NEWER_PLUGIN_CODE"))
        assertTrue(PdfWarningCodes.isWellFormed("NEWER_PLUGIN_CODE"))
        listOf(null, "", "images_undecodable", "1CODE", "_CODE", "CODE-2", "CODE 2", "CÓDIGO", "A".repeat(PdfWarningCodes.MAX_CODE_LENGTH + 1)).forEach {
            assertFalse(it.toString(), PdfWarningCodes.isWellFormed(it))
        }
        assertTrue(PdfWarningCodes.isWellFormed("A".repeat(PdfWarningCodes.MAX_CODE_LENGTH)))
    }

    @Test
    fun warningCodesAlignWithTheWarningsOrFallBack() {
        val codes = arrayOf<String?>(PdfWarningCodes.NOT_ENCRYPTED, "", null, "NEWER_PLUGIN_CODE", "not a code")
        assertEquals(listOf(PdfWarningCodes.NOT_ENCRYPTED, null, null, "NEWER_PLUGIN_CODE", null), PdfWarningCodes.align(codes, 5))
        // Plugin 1.0.x (no codes) and arrays of another length: every warning without code. zh-CN: 1.0.x 与长度不符时全部没有代码.
        assertEquals(listOf(null, null), PdfWarningCodes.align(null, 2))
        assertEquals(listOf(null, null, null), PdfWarningCodes.align(arrayOf(PdfWarningCodes.XMP_REMOVED), 3))
        assertEquals(emptyList<String?>(), PdfWarningCodes.align(arrayOf(PdfWarningCodes.XMP_REMOVED), 0))
        assertEquals(emptyList<String?>(), PdfWarningCodes.align(null, 0))
    }

    private fun constants(prefix: String): Map<String, String> = constantsOf(PdfContract::class.java, prefix)

    private fun constantsOf(type: Class<*>, prefix: String): Map<String, String> {
        return type.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith(prefix) }
            .filter { it.name != "INSTANCE" && it.name != "SEPARATOR" }
            .associate { field -> field.name to (field.apply { isAccessible = true }.get(null) as String) }
    }
}
