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
        assertEquals(1, PdfContract.CONTRACT_VERSION)
        assertEquals(1, PdfContract.MIN_CONTRACT_VERSION)
        assertEquals(1, PdfContract.MAX_CONTRACT_VERSION)
        assertTrue(PdfContract.CONTRACT_VERSION in PdfContract.MIN_CONTRACT_VERSION..PdfContract.MAX_CONTRACT_VERSION)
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
            setOf("title", "page", "level", "rects", "context", "index", "width", "height", "format", "pages", "pageCount", "sizeBytes"),
            fields.values.toSet(),
        )
        // A field that carries the same value as a Bundle key uses the same name, so scripts see one spelling.
        assertEquals(PdfContract.KEY_PAGE, PdfContract.FIELD_PAGE)
        assertEquals(PdfContract.KEY_INDEX, PdfContract.FIELD_INDEX)
        assertEquals(PdfContract.KEY_PAGES, PdfContract.FIELD_PAGES)
        assertEquals(PdfContract.KEY_PAGE_COUNT, PdfContract.FIELD_PAGE_COUNT)
        assertEquals(PdfContract.KEY_SIZE_BYTES, PdfContract.FIELD_SIZE_BYTES)
        assertEquals(PdfContract.KEY_FORMAT, PdfContract.FIELD_FORMAT)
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
        assertEquals(setOf("opening", "processing", "writing"), PdfContract.STAGES)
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
            PdfOps.ALL,
        )
        assertEquals(PdfOps.ALL.size, PdfOps.ALL.toSet().size)
        assertEquals(constantsOf(PdfOps::class.java, "").values.toSet(), PdfOps.ALL.toSet())
        assertEquals(listOf("merge", "fromImages", "fromText", "fromHtml", "encrypt", "decrypt"), PdfOps.RUN_OPS)
        assertTrue(PdfOps.ALL.containsAll(PdfOps.CANCELLABLE))
        assertTrue(PdfOps.CANCELLABLE.containsAll(PdfOps.RUN_OPS))
        assertEquals(setOf(PdfOps.SPLIT, PdfOps.SAVE), PdfOps.CANCELLABLE.toSet() - PdfOps.RUN_OPS.toSet())
        assertTrue(PdfOps.isRunOp(PdfOps.MERGE))
        assertFalse(PdfOps.isRunOp(PdfOps.SPLIT))
        assertFalse(PdfOps.isRunOp(null))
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

        // Contract version 1 has no default operation timeout (appendix D Q7).
        val timeouts = PdfContract::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.name.endsWith("_TIMEOUT_MS") }
            .map { it.name }
        assertEquals(listOf("VIEWER_CLAIM_TIMEOUT_MS"), timeouts)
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

    private fun constants(prefix: String): Map<String, String> = constantsOf(PdfContract::class.java, prefix)

    private fun constantsOf(type: Class<*>, prefix: String): Map<String, String> {
        return type.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith(prefix) }
            .filter { it.name != "INSTANCE" && it.name != "SEPARATOR" }
            .associate { field -> field.name to (field.apply { isAccessible = true }.get(null) as String) }
    }
}
