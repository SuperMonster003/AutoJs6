package org.autojs.plugin.xlsx.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class XlsxContractTest {

    @Test
    fun identityAndDiscoveryLiteralsAreStable() {
        assertEquals(PluginActions.INFO, XlsxActions.INFO)
        assertEquals("org.autojs.plugin.XLSX", XlsxActions.SERVICE_ACTION)
        assertEquals("xlsx", XlsxActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", XlsxActions.PLUGIN_PERMISSION)
        assertEquals("org.autojs.plugin.XLSX_VIEWER_OPEN", XlsxActions.VIEWER_ACTIVITY_ACTION)
        assertEquals("org.autojs.plugin.xlsx.extra.SESSION_TOKEN", XlsxActions.EXTRA_SESSION_TOKEN)
        assertEquals("org.autojs.plugin.XLSX_PACKAGED", XlsxActions.PACKAGED_SERVICE_ACTION)
        assertEquals("org.autojs.plugin.xlsx.permission.RUNTIME", XlsxActions.PACKAGED_PERMISSION)
        assertEquals("org.autojs.plugin.XLSX_PACKAGED_VIEWER_OPEN", XlsxActions.PACKAGED_VIEWER_ACTIVITY_ACTION)
        val actions = listOf(
            XlsxActions.SERVICE_ACTION, XlsxActions.VIEWER_ACTIVITY_ACTION, XlsxActions.PACKAGED_SERVICE_ACTION, XlsxActions.PACKAGED_VIEWER_ACTIVITY_ACTION,
        )
        assertEquals(actions.size, actions.toSet().size)
        assertTrue(XlsxActions.PACKAGED_PERMISSION != XlsxActions.PLUGIN_PERMISSION)

        assertEquals("three-tally-sheet", XlsxIds.PLUGIN_ID)
        assertEquals("xlsx", XlsxIds.ENGINE)
        assertEquals("default", XlsxIds.VARIANT_DEFAULT)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.tally.sheet", XlsxIds.DEFAULT_PACKAGE_NAME)
        assertEquals(6641L, XlsxIds.REQUIRED_HOST_VERSION_CODE)

        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, XlsxCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals("xlsxContractVersion", XlsxCapabilityKeys.CONTRACT_VERSION)
        assertEquals("xlsxMaxContractVersion", XlsxCapabilityKeys.MAX_CONTRACT_VERSION)
        assertEquals("xlsxFeatures", XlsxCapabilityKeys.FEATURES)
        assertEquals("xlsxFormatsRead", XlsxCapabilityKeys.FORMATS_READ)
        assertEquals("xlsxFormatsWrite", XlsxCapabilityKeys.FORMATS_WRITE)
        assertEquals("xlsxSharedMemory", XlsxCapabilityKeys.SHARED_MEMORY)
        assertEquals("xlsxMaxCellsFullLoad", XlsxCapabilityKeys.MAX_CELLS_FULL_LOAD)
        assertEquals("xlsxPoiVersion", XlsxCapabilityKeys.POI_VERSION)
        val capabilityKeys = constantsOf(XlsxCapabilityKeys::class.java, "")
        assertEquals(capabilityKeys.size, capabilityKeys.values.toSet().size)
    }

    @Test
    fun contractVersionRangeIncludesItsBoundsAndRejectsNeighbours() {
        assertEquals(1, XlsxContract.CONTRACT_VERSION)
        assertEquals(1, XlsxContract.MIN_CONTRACT_VERSION)
        assertEquals(1, XlsxContract.MAX_CONTRACT_VERSION)
        assertTrue(XlsxContract.supportsContractVersion(XlsxContract.MIN_CONTRACT_VERSION))
        assertTrue(XlsxContract.supportsContractVersion(XlsxContract.CONTRACT_VERSION))
        assertTrue(XlsxContract.supportsContractVersion(XlsxContract.MAX_CONTRACT_VERSION))
        assertFalse(XlsxContract.supportsContractVersion(XlsxContract.MIN_CONTRACT_VERSION - 1))
        assertFalse(XlsxContract.supportsContractVersion(XlsxContract.MAX_CONTRACT_VERSION + 1))
    }

    @Test
    fun bundleKeysAreUniqueAndFrozen() {
        val keys = constants("KEY_")
        assertEquals(keys.size, keys.values.toSet().size)
        assertEquals(
            listOf(
                "contractVersion", "requestId", "errorCode", "errorMessage", "errorCause", "errorSheet", "errorRef",
                "op", "opId", "result", "info", "sheetInfo",
                "displayName", "displayNames", "password", "passwords", "outputPassword", "format", "sourceFormat", "mode", "encoding",
                "sourceEncoding", "delimiter", "bom", "sharedMemory",
                "sheet", "sheetIndex", "range", "header", "headerNames", "cells", "formatted", "blankRows", "trim",
                "limit", "from", "to", "batch", "parseNumbers", "parseBooleans",
                "chunkMemory", "chunkFd", "chunkBytes", "chunkIndex", "chunkCount", "rowStart", "rowCount", "hasMore",
                "nextRow",
                "styles", "style", "styleId", "columnWidths", "rowHeights", "merges", "freeze", "autoFilter",
                "dateFormat", "formulas", "evaluate", "createIfMissing",
                "ref", "value", "entries",
                "keyword", "regex", "caseSensitive", "offset", "results",
                "ruleKind", "rule", "rules",
                "sheetOp", "name", "index", "hidden",
                "rowColumnOp", "at", "count", "column", "columns", "desc", "hasHeader",
                "prop", "width", "autoWidth", "height", "rows", "cols", "url", "label", "text", "author",
                "anchorFrom", "anchorTo",
                "by", "namePattern", "plan", "planId", "mergeMode", "sheetNames", "keep", "removed",
                "title", "selectable", "replaceToken", "columnSpecs", "sourceKind", "token", "finish", "visible", "row", "col", "values", "reason",
                "percent", "stage", "current", "total",
            ).sorted(),
            keys.values.sorted(),
        )
        assertEquals("contractVersion", XlsxContract.KEY_CONTRACT_VERSION)
        assertEquals("errorCode", XlsxContract.KEY_ERROR_CODE)
        assertEquals("errorMessage", XlsxContract.KEY_ERROR_MESSAGE)
        assertEquals("opId", XlsxContract.KEY_OP_ID)
        assertEquals("sharedMemory", XlsxContract.KEY_SHARED_MEMORY)
        assertEquals("chunkMemory", XlsxContract.KEY_CHUNK_MEMORY)
    }

    @Test
    fun closedValueSetsAreFrozen() {
        assertEquals(listOf("xlsx", "xlsm", "xls", "csv", "tsv"), XlsxContract.FORMATS.toList())
        assertEquals(listOf("auto", "full", "stream"), XlsxContract.MODES.toList())
        assertEquals(listOf("closed", "replaced", "timeout", "finished"), XlsxContract.REASONS.toList())
        assertEquals(listOf("file", "rows"), XlsxContract.SOURCE_KINDS.toList())
        assertEquals(listOf("conditionalFormat", "validation"), XlsxContract.RULE_KINDS.toList())
        assertEquals(listOf("add", "remove", "rename", "copy", "move", "setHidden"), XlsxContract.SHEET_OPS.toList())
        assertEquals(
            listOf("insertRows", "deleteRows", "insertColumns", "deleteColumns", "clear", "sort"),
            XlsxContract.ROW_COLUMN_OPS.toList(),
        )
        assertEquals(
            listOf("columnWidth", "rowHeight", "merge", "unmerge", "freeze", "autoFilter", "hyperlink", "comment"),
            XlsxContract.PROPS.toList(),
        )
        assertEquals(listOf("sheet", "rows", "column"), XlsxContract.SPLIT_BY.toList())
        assertEquals(listOf("sheets", "rows"), XlsxContract.MERGE_MODES.toList())
        assertEquals(listOf("first", "last"), XlsxContract.KEEPS.toList())
        assertEquals(listOf("row", "cell", "none"), XlsxContract.SELECTABLES.toList())
        assertEquals(listOf("n", "s", "b", "d", "e", "z"), XlsxContract.CELL_TYPES.toList())
        assertEquals(
            listOf(
                "encryptionAgile", "encryptionRc4", "formulaEvaluation", "conditionalFormats", "validations", "images",
                "viewer", "streamWrite", "viewerReplace",
            ),
            XlsxContract.FEATURES.toList(),
        )

        assertEquals(constants("FORMAT_").values.toSet(), XlsxContract.FORMATS)
        assertEquals(constants("MODE_").values.toSet(), XlsxContract.MODES)
        assertEquals(constants("REASON_").values.toSet(), XlsxContract.REASONS)
        assertEquals(constants("SOURCE_").values.toSet(), XlsxContract.SOURCE_KINDS)
        assertEquals(constants("RULE_").values.toSet(), XlsxContract.RULE_KINDS)
        assertEquals(constants("SHEET_OP_").values.toSet(), XlsxContract.SHEET_OPS)
        assertEquals(constants("ROW_COLUMN_OP_").values.toSet(), XlsxContract.ROW_COLUMN_OPS)
        assertEquals(constants("PROP_").values.toSet(), XlsxContract.PROPS)
        assertEquals(constants("SPLIT_BY_").values.toSet(), XlsxContract.SPLIT_BY)
        assertEquals(constants("MERGE_MODE_").values.toSet(), XlsxContract.MERGE_MODES)
        assertEquals(constants("KEEP_").values.toSet(), XlsxContract.KEEPS)
        assertEquals(constants("SELECTABLE_").values.toSet(), XlsxContract.SELECTABLES)
        assertEquals(constants("CELL_TYPE_").values.toSet(), XlsxContract.CELL_TYPES)
        assertEquals(constants("FEATURE_").values.toSet(), XlsxContract.FEATURES)
        assertEquals("*", XlsxContract.AUTO_FILTER_USED_RANGE)
        assertEquals("*", XlsxContract.WRITTEN_COLUMNS)
        assertEquals(
            listOf("styles", "columnWidths", "rowHeights", "merges", "freeze", "autoFilter"),
            XlsxContract.WRITE_LAYOUT_KEYS.toList(),
        )
    }

    @Test
    fun jsonFieldNamesAreUniqueAndTheDateMarkerIsFrozen() {
        val fields = constants("FIELD_")
        assertEquals(fields.size, fields.values.toSet().size)
        assertEquals("$" + "d", XlsxContract.FIELD_DATE)
        assertEquals(2, XlsxContract.FIELD_DATE.length)
        assertEquals(listOf("v", "f", "t", "text", "style", "ref", "merged").sorted(), (fields.values - XlsxContract.FIELD_DATE).sorted())
    }

    @Test
    fun ceilingsMatchTheRoadmapAndAreLayered() {
        assertEquals(16, XlsxContract.MAX_OPEN_WORKBOOKS)
        assertEquals(64, XlsxContract.MAX_PLUGIN_HANDLES)
        assertEquals(2, XlsxContract.MAX_CONCURRENT_OPERATIONS)
        assertEquals(1_000_000L, XlsxContract.MAX_CELLS_FULL_LOAD)
        assertEquals(1000, XlsxContract.ROW_CHUNK_ROWS)
        assertEquals(524_288, XlsxContract.ROW_CHUNK_BYTES)
        assertEquals(32 * 1024 * 1024, XlsxContract.MAX_CHUNK_BYTES)
        assertEquals(4, XlsxContract.ROW_STREAM_WINDOW)
        assertEquals(64 * 1024, XlsxContract.MAX_OPTIONS_BYTES)
        assertEquals(256 * 1024, XlsxContract.MAX_DOCUMENT_BYTES)
        assertEquals(4 * 1024, XlsxContract.MAX_ERROR_MESSAGE_BYTES)
        assertEquals(60_000L, XlsxContract.VIEWER_CLAIM_TIMEOUT_MS)
        assertEquals(100L, XlsxContract.PROGRESS_THROTTLE_MS)
        assertEquals(31, XlsxContract.MAX_SHEET_NAME_CHARS)
        assertEquals(1_048_576, XlsxContract.MAX_ROWS_XLSX)
        assertEquals(16_384, XlsxContract.MAX_COLUMNS_XLSX)
        assertEquals(65_536, XlsxContract.MAX_ROWS_XLS)
        assertEquals(256, XlsxContract.MAX_COLUMNS_XLS)

        assertTrue(XlsxContract.MAX_OPEN_WORKBOOKS <= XlsxContract.MAX_PLUGIN_HANDLES)
        assertTrue(XlsxContract.ROW_CHUNK_BYTES < XlsxContract.MAX_CHUNK_BYTES)
        assertTrue(XlsxContract.MAX_OPTIONS_BYTES < XlsxContract.MAX_DOCUMENT_BYTES)
        assertTrue(XlsxContract.DEFAULT_FIND_LIMIT <= XlsxContract.MAX_FIND_RESULTS)
        assertTrue(XlsxContract.ROW_STREAM_WINDOW >= 1)
        assertTrue(XlsxContract.MAX_ROWS_XLS < XlsxContract.MAX_ROWS_XLSX)
        assertTrue(XlsxContract.MAX_COLUMNS_XLS < XlsxContract.MAX_COLUMNS_XLSX)
    }

    @Test
    fun theContractDeclaresNoDefaultOperationTimeout() {
        // Roadmap Q6 (a): operations end only by completing, cancel, script stop or callback death.
        val timeouts = XlsxContract::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.name.contains("TIMEOUT") }
            .map { it.name }
            .sorted()
        assertEquals(listOf("REASON_TIMEOUT", "VIEWER_CLAIM_TIMEOUT_MS"), timeouts)
    }

    @Test
    fun operationNamesAreUniqueAndRunIsASubset() {
        assertEquals(XlsxOps.ALL.size, XlsxOps.ALL.toSet().size)
        assertEquals(constantsOf(XlsxOps::class.java, "").values.toSet(), XlsxOps.ALL.toSet())
        assertTrue(XlsxOps.ALL.containsAll(XlsxOps.RUN))
        assertEquals(
            listOf("convert", "merge", "dedupe", "encrypt", "decrypt", "csvRecode", "sniff", "recalc"),
            XlsxOps.RUN.toList(),
        )
        assertFalse(XlsxOps.SPLIT in XlsxOps.RUN)
    }

    @Test
    fun errorCodesMatchAppendixC3Snapshot() {
        assertEquals(
            listOf(
                "PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE", "INVALID_ARGUMENT", "FILE_NOT_FOUND",
                "INVALID_FILE", "UNSUPPORTED_FORMAT", "PASSWORD_REQUIRED", "WRONG_PASSWORD", "SHEET_NOT_FOUND",
                "RANGE_INVALID", "LIMIT_EXCEEDED", "TOO_MANY_HANDLES", "READ_ONLY", "FORMULA_ERROR", "SESSION_CLOSED",
                "UI_REQUIRES_FOREGROUND", "STORAGE_PERMISSION_DENIED", "CANCELLED", "TIMEOUT", "UNSUPPORTED", "IO_ERROR",
                "INTERNAL",
            ),
            XlsxErrorCodes.ALL,
        )
        assertEquals(XlsxErrorCodes.ALL.size, XlsxErrorCodes.ALL.toSet().size)
        val declared = constantsOf(XlsxErrorCodes::class.java, "")
        assertEquals(declared.values.toSet(), XlsxErrorCodes.ALL.toSet())
        XlsxErrorCodes.ALL.forEach { code ->
            assertEquals(code, code.uppercase())
            assertTrue(code, XlsxErrorCodes.isKnown(code))
        }
        assertFalse(XlsxErrorCodes.isKnown(null))
        assertFalse(XlsxErrorCodes.isKnown("NOT_A_CODE"))
        assertTrue(XlsxErrorCodes.HOST_ONLY.all(XlsxErrorCodes::isKnown))
        assertEquals(
            setOf("PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE", "UI_REQUIRES_FOREGROUND"),
            XlsxErrorCodes.HOST_ONLY,
        )
    }

    @Test
    fun exceptionMessagesRoundTripThroughEncodeAndDecode() {
        assertEquals("SHEET_NOT_FOUND: Sheet9", XlsxErrorCodes.encode(XlsxErrorCodes.SHEET_NOT_FOUND, "Sheet9"))
        assertEquals("SESSION_CLOSED", XlsxErrorCodes.encode(XlsxErrorCodes.SESSION_CLOSED))
        assertEquals("SESSION_CLOSED", XlsxErrorCodes.encode(XlsxErrorCodes.SESSION_CLOSED, "  "))
        assertEquals("SHEET_NOT_FOUND" to "Sheet9", XlsxErrorCodes.decode("SHEET_NOT_FOUND: Sheet9"))
        assertEquals("SESSION_CLOSED" to "", XlsxErrorCodes.decode("SESSION_CLOSED"))
        assertEquals("INVALID_ARGUMENT" to "a: b: c", XlsxErrorCodes.decode(" INVALID_ARGUMENT: a: b: c "))
        assertNull(XlsxErrorCodes.decode(null))
        assertNull(XlsxErrorCodes.decode(""))
        assertNull(XlsxErrorCodes.decode("Something went wrong"))
        assertNull(XlsxErrorCodes.decode("SESSION_CLOSED_LATER: x"))
        val failure = runCatching { XlsxErrorCodes.encode("NOT_A_CODE", "x") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private fun constants(prefix: String): Map<String, String> = constantsOf(XlsxContract::class.java, prefix)

    private fun constantsOf(type: Class<*>, prefix: String): Map<String, String> {
        return type.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith(prefix) }
            .filter { it.name != "INSTANCE" && it.name != "SEPARATOR" }
            .associate { field -> field.name to (field.apply { isAccessible = true }.get(null) as String) }
    }
}
