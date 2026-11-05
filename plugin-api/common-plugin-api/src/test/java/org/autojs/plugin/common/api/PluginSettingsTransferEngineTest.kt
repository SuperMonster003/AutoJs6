package org.autojs.plugin.common.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.autojs.plugin.common.api.PluginSettingsTransferEngine.CallExtras
import org.autojs.plugin.common.api.PluginSettingsTransferEngine.CallResult

/**
 * The provider logic of [PluginSettingsTransferProvider] without Android: caller check, protocol version, envelope,
 * size limit, error codes and the restart decision (docs/settings/ROADMAP.md P15.2).
 */
class PluginSettingsTransferEngineTest {

    private val logged = ArrayList<Pair<String, Throwable>>()
    private val requests = ArrayList<PluginSettingsTransferProvider.Request>()
    private val imports = ArrayList<Triple<JSONObject, PluginSettingsTransferProvider.Source, PluginSettingsTransferProvider.Request>>()

    private var exported: () -> PluginSettingsTransferProvider.Exported = {
        PluginSettingsTransferProvider.Exported(JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "int").put("v", 3))), 1)
    }
    private var imported: () -> PluginSettingsTransferProvider.Imported = { PluginSettingsTransferProvider.Imported(2, 1, restartNeeded = true) }

    private val engine = PluginSettingsTransferEngine(
        identity = { PluginSettingsTransferEngine.Identity(PLUGIN, 15L, "1.5.0") },
        exporter = { request -> requests.add(request); exported() },
        importer = { settings, source, request -> imports.add(Triple(settings, source, request)); imported() },
        now = { 1_762_329_600_000L }, // 2025-11-05T08:00:00Z
        timeZone = TimeZone.getTimeZone("GMT+08:00"),
        log = { message, throwable -> logged.add(message to throwable) },
    )

    private fun export(extras: CallExtras = CallExtras(protocolVersion = 1, hostPackageName = HOST, hostVersionCode = 5935L, purpose = Contract.PURPOSE_EXPORT)) =
        engine.call(Contract.METHOD_EXPORT_SETTINGS, HOST, true, extras)!!

    private fun import(payload: String?, purpose: String? = null) =
        engine.call(Contract.METHOD_IMPORT_SETTINGS, HOST, true, CallExtras(protocolVersion = 1, hostPackageName = HOST, hostVersionCode = 5935L, purpose = purpose, payload = payload))!!

    private fun document(
        format: Any? = Contract.PAYLOAD_FORMAT,
        formatVersion: Any? = 1,
        packageName: Any? = PLUGIN,
        settings: Any? = JSONObject(),
    ) = JSONObject().apply {
        format?.let { put("format", it) }
        formatVersion?.let { put("formatVersion", it) }
        packageName?.let { put("packageName", it) }
        put("versionCode", 12)
        put("versionName", "1.2.0")
        put("exportedAt", "2026-10-20T15:30:00+08:00")
        put("entries", 0)
        settings?.let { put("settings", it) }
    }.toString()

    @Test
    fun callersWithoutPackageNameOrPermissionAreDenied() {
        assertThrows(SecurityException::class.java) { engine.call(Contract.METHOD_EXPORT_SETTINGS, null, true, CallExtras(protocolVersion = 1)) }
        assertThrows(SecurityException::class.java) { engine.call(Contract.METHOD_EXPORT_SETTINGS, "", true, CallExtras(protocolVersion = 1)) }
        assertThrows(SecurityException::class.java) { engine.call(Contract.METHOD_EXPORT_SETTINGS, HOST, false, CallExtras(protocolVersion = 1)) }
        // The caller is checked before the method: an unknown method is denied too.
        assertThrows(SecurityException::class.java) { engine.call("query", HOST, false, CallExtras()) }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun unknownMethodsHaveNoResult() {
        assertNull(engine.call("query", HOST, true, CallExtras(protocolVersion = 1)))
    }

    @Test
    fun unsupportedProtocolVersions() {
        listOf(null, 0, 2, -1).forEach { version ->
            val result = engine.call(Contract.METHOD_EXPORT_SETTINGS, HOST, true, CallExtras(protocolVersion = version))!!
            assertEquals(CallResult(error = Contract.ERROR_UNSUPPORTED_PROTOCOL), result)
            val imported = engine.call(Contract.METHOD_IMPORT_SETTINGS, HOST, true, CallExtras(protocolVersion = version, payload = document()))!!
            assertEquals(Contract.ERROR_UNSUPPORTED_PROTOCOL, imported.error)
            assertEquals(1, imported.protocolVersion)
        }
        assertTrue(requests.isEmpty() && imports.isEmpty())
    }

    @Test
    fun exportBuildsTheEnvelope() {
        exported = { PluginSettingsTransferProvider.Exported(JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "string").put("v", "x"))), 1, sensitive = true) }
        val result = export()
        assertNull(result.error)
        assertEquals(1, result.protocolVersion)
        assertEquals(1, result.entries)
        assertEquals(true, result.sensitive)
        val document = JSONObject(result.payload!!)
        assertEquals("autojs6-plugin-settings", document.getString("format"))
        assertEquals(1, document.getInt("formatVersion"))
        assertEquals(PLUGIN, document.getString("packageName"))
        assertEquals(15L, document.getLong("versionCode"))
        assertEquals("1.5.0", document.getString("versionName"))
        assertEquals("2025-11-05T16:00:00+08:00", document.getString("exportedAt"))
        assertEquals(1, document.getInt("entries"))
        assertEquals("x", document.getJSONObject("settings").getJSONObject("default").getJSONObject("k").getString("v"))
        assertEquals(setOf("format", "formatVersion", "packageName", "versionCode", "versionName", "exportedAt", "entries", "settings"), document.keyNames())
        val request = requests.single()
        assertEquals(HOST, request.hostPackageName)
        assertEquals(5935L, request.hostVersionCode)
        assertEquals(Contract.PURPOSE_EXPORT, request.purpose)
    }

    @Test
    fun exportPassesThePurposeAndFallsBackToTheCallingPackage() {
        export(CallExtras(protocolVersion = 1, purpose = Contract.PURPOSE_BACKUP))
        val request = requests.single()
        assertEquals(Contract.PURPOSE_BACKUP, request.purpose)
        assertEquals(HOST, request.hostPackageName)
        assertEquals(0L, request.hostVersionCode)
    }

    @Test
    fun exportOverTheLimitIsTooLarge() {
        val big = "x".repeat(Contract.MAX_PAYLOAD_BYTES)
        exported = { PluginSettingsTransferProvider.Exported(JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "string").put("v", big))), 1) }
        assertEquals(CallResult(error = Contract.ERROR_TOO_LARGE), export())
    }

    @Test
    fun theLimitCountsUtf8BytesOfTheWholeDocument() {
        fun exportWith(value: String): CallResult {
            exported = { PluginSettingsTransferProvider.Exported(JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "string").put("v", value))), 1) }
            return export()
        }
        val base = exportWith("").payload!!.toByteArray(Charsets.UTF_8).size
        // "é" is 2 bytes in UTF-8: a document of exactly the limit passes, one byte more is too large.
        val room = Contract.MAX_PAYLOAD_BYTES - base
        val exact = "x".repeat(room % 2) + "é".repeat(room / 2)
        val result = exportWith(exact)
        assertNull(result.error)
        assertEquals(Contract.MAX_PAYLOAD_BYTES, result.payload!!.toByteArray(Charsets.UTF_8).size)
        assertEquals(CallResult(error = Contract.ERROR_TOO_LARGE), exportWith(exact + "x"))
        // The same document imports back; one byte more does not.
        imported = { PluginSettingsTransferProvider.Imported(1, 0) }
        assertNull(import(result.payload).error)
        assertEquals(CallResult(error = Contract.ERROR_TOO_LARGE), import(result.payload + " "))
    }

    @Test
    fun exportErrorsMapToCodes() {
        Contract.run { listOf(ERROR_BUSY, ERROR_NEWER_FORMAT, ERROR_TOO_LARGE, ERROR_FAILED) }.forEach { code ->
            exported = { throw PluginSettingsTransferException(code) }
            assertEquals(CallResult(error = code), export())
        }
        exported = { throw IllegalStateException("broken") }
        assertEquals(CallResult(error = Contract.ERROR_FAILED), export())
        exported = { throw JSONException("broken") }
        assertEquals(CallResult(error = Contract.ERROR_FAILED), export())
        assertTrue(logged.last().second is JSONException)
    }

    @Test
    fun securityExceptionsOfThePluginReachTheCaller() {
        exported = { throw SecurityException("no") }
        assertThrows(SecurityException::class.java) { export() }
        imported = { throw SecurityException("no") }
        assertThrows(SecurityException::class.java) { import(document()) }
    }

    @Test
    fun importHandsTheSettingsAndTheSource() {
        val settings = JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "int").put("v", 4)))
        val result = import(document(settings = settings))
        assertEquals(CallResult(written = 2, skipped = 1, restartNeeded = true), result)
        val (taken, source, request) = imports.single()
        assertEquals(settings.toString(), taken.toString())
        assertEquals(PLUGIN, source.packageName)
        assertEquals(12L, source.versionCode)
        assertEquals("1.2.0", source.versionName)
        assertEquals("2026-10-20T15:30:00+08:00", source.exportedAt)
        assertEquals(HOST, request.hostPackageName)
        // No purpose (a host before 6.8.1) is an import (common-plugin-api 1.1.1).
        assertEquals(Contract.PURPOSE_IMPORT, request.purpose)
        assertFalse(request.isUndo)
    }

    @Test
    fun theImportPurposeIsImportOrUndo() {
        // Appendix C Q70 of the host settings roadmap: "Undo last import" says so; any other value reads as an import.
        listOf(Contract.PURPOSE_UNDO to true, Contract.PURPOSE_IMPORT to false, Contract.PURPOSE_EXPORT to false, Contract.PURPOSE_BACKUP to false, "sync" to false)
            .forEach { (purpose, undo) ->
                imports.clear()
                assertEquals(CallResult(written = 2, skipped = 1, restartNeeded = true), import(document(), purpose))
                val request = imports.single().third
                assertEquals(purpose, undo, request.isUndo)
                assertEquals(purpose, if (undo) Contract.PURPOSE_UNDO else Contract.PURPOSE_IMPORT, request.purpose)
            }
    }

    @Test
    fun importRejectsInvalidDocuments() {
        listOf(
            null,
            "",
            "not json",
            "[]",
            document(format = null),
            document(format = "autojs6-settings"),
            document(formatVersion = null),
            document(formatVersion = "1"),
            document(formatVersion = 0),
            document(formatVersion = 1.5),
            document(packageName = null),
            document(packageName = "org.autojs.plugin.other"),
            document(settings = null),
            document(settings = JSONArray()),
            document(settings = "{}"),
        ).forEach { payload ->
            assertEquals("payload $payload", CallResult(error = Contract.ERROR_INVALID_PAYLOAD), import(payload))
        }
        assertTrue(imports.isEmpty())
    }

    @Test
    fun importOfANewerFormatIsRefused() {
        assertEquals(CallResult(error = Contract.ERROR_NEWER_FORMAT), import(document(formatVersion = 2)))
        // A newer format may change the other members of the envelope as well.
        assertEquals(CallResult(error = Contract.ERROR_NEWER_FORMAT), import(document(formatVersion = 2, packageName = null, settings = null)))
        assertTrue(imports.isEmpty())
    }

    @Test
    fun importOverTheLimitIsTooLarge() {
        val settings = JSONObject().put("default", JSONObject().put("k", JSONObject().put("t", "string").put("v", "x".repeat(Contract.MAX_PAYLOAD_BYTES))))
        assertEquals(CallResult(error = Contract.ERROR_TOO_LARGE), import(document(settings = settings)))
        assertTrue(imports.isEmpty())
    }

    @Test
    fun importErrorsMapToCodes() {
        imported = { throw PluginSettingsTransferException(Contract.ERROR_NEWER_FORMAT) }
        assertEquals(CallResult(error = Contract.ERROR_NEWER_FORMAT), import(document()))
        imported = { throw PluginSettingsTransferException(Contract.ERROR_BUSY) }
        assertEquals(CallResult(error = Contract.ERROR_BUSY), import(document()))
        imported = { throw JSONException("missing member") }
        assertEquals(CallResult(error = Contract.ERROR_INVALID_PAYLOAD), import(document()))
        imported = { throw java.io.IOException("commit failed") }
        assertEquals(CallResult(error = Contract.ERROR_FAILED), import(document()))
        assertTrue(logged.last().second is java.io.IOException)
    }

    @Test
    fun exportedDocumentsImportBack() {
        val result = export()
        imported = { PluginSettingsTransferProvider.Imported(1, 0) }
        assertEquals(CallResult(written = 1, skipped = 0, restartNeeded = false), import(result.payload))
        assertEquals(JSONObject(result.payload!!).getJSONObject("settings").toString(), imports.single().first.toString())
        assertEquals(15L, imports.single().second.versionCode)
    }

    @Test
    fun restartFollowsTheOptionAndTheResult() {
        val restart = CallResult(written = 1, skipped = 0, restartNeeded = true)
        assertTrue(engine.shouldRestart(restart, restartProcessAfterImport = true))
        assertFalse(engine.shouldRestart(restart, restartProcessAfterImport = false))
        assertFalse(engine.shouldRestart(restart.copy(restartNeeded = false), restartProcessAfterImport = true))
        assertFalse(engine.shouldRestart(CallResult(error = Contract.ERROR_FAILED), restartProcessAfterImport = true))
    }

    @Test
    fun resultsCheckTheirCounts() {
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsTransferProvider.Exported(JSONObject(), -1) }
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsTransferProvider.Imported(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsTransferProvider.Imported(0, -1) }
        imported = { PluginSettingsTransferProvider.Imported(-1, 0) }
        assertEquals(CallResult(error = Contract.ERROR_FAILED), import(document()))
    }

    @Test
    fun exceptionCodesAreTheContractCodes() {
        assertEquals(6, PluginSettingsTransferException.CODES.size)
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsTransferException("SOMETHING") }
        val exception = PluginSettingsTransferException(Contract.ERROR_BUSY)
        assertEquals(Contract.ERROR_BUSY, exception.message)
        assertSame(Contract.ERROR_BUSY, exception.code)
    }

    @Test
    fun integralNumbers() {
        assertEquals(3L, PluginSettingsTransferEngine.integralOrNull(3))
        assertEquals(3L, PluginSettingsTransferEngine.integralOrNull(3.0))
        assertEquals(3L, PluginSettingsTransferEngine.integralOrNull(java.math.BigDecimal("3.0")))
        assertNull(PluginSettingsTransferEngine.integralOrNull(3.5))
        assertNull(PluginSettingsTransferEngine.integralOrNull(java.math.BigDecimal("3.5")))
        assertNull(PluginSettingsTransferEngine.integralOrNull(java.math.BigInteger("99999999999999999999")))
        assertNull(PluginSettingsTransferEngine.integralOrNull("3"))
        assertNull(PluginSettingsTransferEngine.finiteFloatOrNull(Double.NaN))
        assertNull(PluginSettingsTransferEngine.finiteFloatOrNull(1e300))
        assertEquals(0.5f, PluginSettingsTransferEngine.finiteFloatOrNull(java.math.BigDecimal("0.5")))
    }

    private companion object {
        const val HOST = "org.autojs.autojs6"
        const val PLUGIN = "org.autojs.plugin.sample"
    }
}
