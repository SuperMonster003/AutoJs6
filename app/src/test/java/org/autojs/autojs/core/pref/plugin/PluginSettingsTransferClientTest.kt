package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.plugin.PluginBindRefusedException
import org.autojs.autojs.core.plugin.isPluginBindRefused
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Reason
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * The host side of the plugin settings transfer protocol (docs/settings/ROADMAP.md D27, T25) against a fake
 * ContentResolver ([PluginSettingsTransferClient.Transport]): extras, results, every error code, the timeout and the
 * checks of the result.
 */
class PluginSettingsTransferClientTest {

    private class FakeResolver(private val answer: (packageName: String, method: String, extras: Map<String, Any>) -> Map<String, Any?>?) :
        PluginSettingsTransferClient.Transport {

        val calls = mutableListOf<Triple<String, String, Map<String, Any>>>()

        override fun call(packageName: String, method: String, extras: Map<String, Any>): Map<String, Any?>? {
            synchronized(calls) { calls.add(Triple(packageName, method, extras)) }
            return answer(packageName, method, extras)
        }
    }

    private fun client(timeoutMillis: Long = Contract.CALL_TIMEOUT_MILLIS, answer: (String, String, Map<String, Any>) -> Map<String, Any?>?) =
        FakeResolver(answer).let { it to PluginSettingsTransferClient(it, HOST, timeoutMillis) }

    private fun failure(block: () -> Unit): PluginSettingsTransferIOException =
        assertThrows(PluginSettingsTransferIOException::class.java) { block() }

    @Test
    fun exportSendsTheExtrasOfTheContractAndReturnsThePayloadAsWritten() {
        val payload = envelope(entries = 2)
        val (resolver, client) = client { _, _, _ -> mapOf(Contract.KEY_PROTOCOL_VERSION to 1, Contract.KEY_PAYLOAD to payload, Contract.KEY_ENTRIES to 2, Contract.KEY_SENSITIVE to true) }
        val exported = client.exportSettings(PLUGIN, Contract.PURPOSE_BACKUP)
        assertEquals(PluginSettingsTransferClient.Exported(payload, 2, true), exported)
        val (packageName, method, extras) = resolver.calls.single()
        assertEquals(PLUGIN, packageName)
        assertEquals(Contract.METHOD_EXPORT_SETTINGS, method)
        assertEquals(
            mapOf(
                Contract.KEY_PROTOCOL_VERSION to 1,
                Contract.KEY_HOST_PACKAGE_NAME to HOST.packageName,
                Contract.KEY_HOST_VERSION_CODE to HOST.versionCode,
                Contract.KEY_PURPOSE to Contract.PURPOSE_BACKUP,
            ),
            extras,
        )
        // Types as the provider reads them: protocolVersion an Int, hostVersionCode a Long.
        assertTrue(extras[Contract.KEY_PROTOCOL_VERSION] is Int)
        assertTrue(extras[Contract.KEY_HOST_VERSION_CODE] is Long)
    }

    @Test
    fun anExportWithoutSensitiveIsNotSensitive() {
        val (_, client) = client { _, _, _ -> mapOf(Contract.KEY_PAYLOAD to envelope(), Contract.KEY_ENTRIES to 0) }
        assertFalse(client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT).sensitive)
    }

    @Test
    fun importSendsThePayloadAndReturnsWhatThePluginDid() {
        val payload = envelope(entries = 3)
        val (resolver, client) = client { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 2, Contract.KEY_SKIPPED to 1, Contract.KEY_RESTART_NEEDED to true) }
        assertEquals(PluginSettingsTransferClient.Imported(2, 1, true), client.importSettings(PLUGIN, payload))
        val (_, method, extras) = resolver.calls.single()
        assertEquals(Contract.METHOD_IMPORT_SETTINGS, method)
        assertEquals(payload, extras[Contract.KEY_PAYLOAD])
        // Since common-plugin-api 1.1.1 an import says why (appendix C Q70); a plugin of 1.1.0 ignores it.
        assertEquals(Contract.PURPOSE_IMPORT, extras[Contract.KEY_PURPOSE])

        val (_, quiet) = client { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 0, Contract.KEY_SKIPPED to 0) }
        assertEquals(PluginSettingsTransferClient.Imported(0, 0, false), quiet.importSettings(PLUGIN, payload))
    }

    @Test
    fun everyErrorCodeOfTheContractIsAnIOExceptionWithTheCode() {
        PluginSettingsTransferIOException.CONTRACT_CODES.forEach { code ->
            val (_, client) = client { _, _, _ -> mapOf(Contract.KEY_PROTOCOL_VERSION to 1, Contract.KEY_ERROR to code) }
            listOf(
                failure { client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) },
                failure { client.importSettings(PLUGIN, envelope()) },
            ).forEach { failure ->
                assertEquals(code, failure.code)
                assertEquals(PLUGIN, failure.packageName)
                assertEquals(code, if (code == Contract.ERROR_BUSY) Reason.BUSY else Reason.FAILED, failure.reason)
            }
        }
        assertEquals(6, PluginSettingsTransferIOException.CONTRACT_CODES.size)
    }

    @Test
    fun anUnknownErrorCodeIsAFailure() {
        val (_, client) = client { _, _, _ -> mapOf(Contract.KEY_ERROR to "SOMETHING_NEW", Contract.KEY_PAYLOAD to envelope(), Contract.KEY_ENTRIES to 0) }
        val failure = failure { client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }
        assertEquals(Contract.ERROR_FAILED, failure.code)
        assertTrue(failure.message!!.contains("SOMETHING_NEW"))
    }

    @Test
    fun aCallWithoutAResultWithinTheTimeoutIsTIMEOUT() {
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val (_, client) = client(timeoutMillis = 200) { _, _, _ ->
            try {
                // A binder call ignores interrupts: the fake keeps waiting like one.
                var released = false
                while (!released) released = try { release.await(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { false }
                mapOf(Contract.KEY_PAYLOAD to envelope(), Contract.KEY_ENTRIES to 0)
            } finally {
                finished.countDown()
            }
        }
        try {
            val started = System.nanoTime()
            val failure = failure { client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }
            val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            assertEquals(PluginSettingsTransferIOException.TIMEOUT, failure.code)
            assertEquals(Reason.TIMEOUT, failure.reason)
            assertTrue("waited $elapsedMillis ms", elapsedMillis in 150..3000)
            assertEquals(1L, finished.count)
            // The stuck call does not hold up the next one.
            val (_, next) = client(timeoutMillis = 200) { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 1, Contract.KEY_SKIPPED to 0) }
            assertEquals(1, next.importSettings(PLUGIN, envelope()).written)
        } finally {
            release.countDown()
        }
        assertTrue(finished.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun theDefaultTimeoutIsTenSeconds() {
        assertEquals(10_000L, Contract.CALL_TIMEOUT_MILLIS)
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsTransferClient({ _, _, _ -> null }, HOST, 0) }
    }

    @Test
    fun aSecurityExceptionIsDENIED() {
        val (_, client) = client { _, _, _ -> throw SecurityException("org.autojs.permission.PLUGIN required") }
        val failure = failure { client.importSettings(PLUGIN, envelope()) }
        assertEquals(PluginSettingsTransferIOException.DENIED, failure.code)
        assertEquals(Reason.DENIED, failure.reason)
        assertTrue(failure.cause is SecurityException)
    }

    @Test
    fun noResultOrAFailedCallIsUNAVAILABLE() {
        val (_, empty) = client { _, _, _ -> null }
        val (_, unknown) = client { _, _, _ -> throw IllegalArgumentException("Unknown URI content://$PLUGIN.autojs6.settings") }
        listOf(
            failure { empty.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) },
            failure { unknown.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) },
        ).forEach {
            assertEquals(PluginSettingsTransferIOException.UNAVAILABLE, it.code)
            assertEquals(Reason.FAILED, it.reason)
        }
    }

    /** A [PluginSettingsTransferClient.WakingTransport.Retry] like PluginAutoWake's: on a refusal it wakes once (when it may) and calls again. */
    private class FakeWake(private val mayWake: Boolean) : PluginSettingsTransferClient.WakingTransport.Retry {

        val wakes = mutableListOf<String>()

        override fun run(packageName: String, call: () -> Map<String, Any?>?): Map<String, Any?>? = try {
            call()
        } catch (refused: Throwable) {
            if (!refused.isPluginBindRefused() || !mayWake) throw refused
            synchronized(wakes) { wakes.add(packageName) }
            call()
        }
    }

    private fun wakingClient(wake: FakeWake, answer: (String, String, Map<String, Any>) -> Map<String, Any?>?) =
        FakeResolver(answer).let { it to PluginSettingsTransferClient(PluginSettingsTransferClient.WakingTransport(it, wake), HOST) }

    @Test
    fun aProviderTheSystemRefusedToStartIsCalledAgainAfterAWake() {
        // ColorOS: no provider while the process is not running; "Unknown authority" since API 29, "Unknown URI" before.
        listOf("Unknown authority $PLUGIN.autojs6.settings", "Unknown URI content://$PLUGIN.autojs6.settings").forEach { message ->
            val wake = FakeWake(mayWake = true)
            val (resolver, client) = wakingClient(wake) { packageName, _, _ ->
                if (wake.wakes.isEmpty()) throw IllegalArgumentException(message)
                mapOf(Contract.KEY_PAYLOAD to envelope(entries = 2, packageName = packageName), Contract.KEY_ENTRIES to 2)
            }
            assertEquals(2, client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT).entries)
            assertEquals(listOf(PLUGIN), wake.wakes)
            assertEquals(2, resolver.calls.size)
        }
    }

    @Test
    fun aRefusalTheWakeDoesNotResolveIsUNAVAILABLE() {
        val refuse: (String, String, Map<String, Any>) -> Map<String, Any?>? = { _, _, _ -> throw IllegalArgumentException("Unknown authority $PLUGIN.autojs6.settings") }
        val notWoken = FakeWake(mayWake = false)
        val stillRefused = FakeWake(mayWake = true)
        listOf(
            failure { wakingClient(notWoken, refuse).second.importSettings(PLUGIN, envelope()) },
            failure { wakingClient(stillRefused, refuse).second.importSettings(PLUGIN, envelope()) },
        ).forEach {
            assertEquals(PluginSettingsTransferIOException.UNAVAILABLE, it.code)
            assertEquals(Reason.FAILED, it.reason)
            assertTrue(it.cause is PluginBindRefusedException)
            assertTrue(it.cause!!.cause is IllegalArgumentException)
        }
        assertTrue(notWoken.wakes.isEmpty())
        assertEquals(listOf(PLUGIN), stillRefused.wakes)
    }

    @Test
    fun otherFailuresAreNoRefusalAndWakeNothing() {
        val wake = FakeWake(mayWake = true)
        val (_, unsupported) = wakingClient(wake) { _, _, _ -> throw IllegalArgumentException("Unsupported extra purpose: java.lang.Object") }
        val (_, denied) = wakingClient(wake) { _, _, _ -> throw SecurityException("org.autojs.permission.PLUGIN required") }
        val (_, empty) = wakingClient(wake) { _, _, _ -> null }
        assertEquals(PluginSettingsTransferIOException.UNAVAILABLE, failure { unsupported.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
        assertEquals(PluginSettingsTransferIOException.DENIED, failure { denied.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
        assertEquals(PluginSettingsTransferIOException.UNAVAILABLE, failure { empty.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
        assertTrue(wake.wakes.isEmpty())
        assertFalse(PluginSettingsTransferClient.WakingTransport.isNoProvider(IllegalArgumentException("Unsupported extra x")))
        assertFalse(PluginSettingsTransferClient.WakingTransport.isNoProvider(IllegalArgumentException()))
    }

    @Test
    fun anExportResultOutsideTheContractIsINVALID_RESULT() {
        val good = mapOf<String, Any?>(Contract.KEY_PAYLOAD to envelope(), Contract.KEY_ENTRIES to 1)
        listOf(
            good - Contract.KEY_PAYLOAD,
            good + (Contract.KEY_PAYLOAD to 5),
            good + (Contract.KEY_PAYLOAD to "not json"),
            good + (Contract.KEY_PAYLOAD to "[]"),
            good + (Contract.KEY_PAYLOAD to envelope() + " trailing"),
            good + (Contract.KEY_PAYLOAD to envelope(format = "other")),
            good + (Contract.KEY_PAYLOAD to envelope(packageName = "org.autojs.plugin.other")),
            good + (Contract.KEY_PAYLOAD to envelope(formatVersion = 0)),
            good + (Contract.KEY_PAYLOAD to envelope(formatVersion = "1")),
            good + (Contract.KEY_PAYLOAD to envelope(settings = JSONObject.NULL)),
            good - Contract.KEY_ENTRIES,
            good + (Contract.KEY_ENTRIES to -1),
            good + (Contract.KEY_ENTRIES to 1L),
            good + (Contract.KEY_SENSITIVE to "true"),
        ).forEach { result ->
            val (_, client) = client { _, _, _ -> result }
            assertEquals(result.toString(), PluginSettingsTransferIOException.INVALID_RESULT, failure { client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
        }
        // A newer formatVersion is the plugin's own business: the host keeps the document.
        val (_, newer) = client { _, _, _ -> good + (Contract.KEY_PAYLOAD to envelope(formatVersion = 7)) }
        assertNotNull(newer.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT))
    }

    @Test
    fun anImportResultOutsideTheContractIsINVALID_RESULT() {
        val good = mapOf<String, Any?>(Contract.KEY_WRITTEN to 1, Contract.KEY_SKIPPED to 0)
        listOf(
            good - Contract.KEY_WRITTEN,
            good - Contract.KEY_SKIPPED,
            good + (Contract.KEY_WRITTEN to -1),
            good + (Contract.KEY_SKIPPED to "0"),
            good + (Contract.KEY_RESTART_NEEDED to 1),
        ).forEach { result ->
            val (_, client) = client { _, _, _ -> result }
            assertEquals(result.toString(), PluginSettingsTransferIOException.INVALID_RESULT, failure { client.importSettings(PLUGIN, envelope()) }.code)
        }
    }

    @Test
    fun payloadsOverTheLimitAreTOO_LARGE() {
        val oversized = envelope(filler = "x".repeat(Contract.MAX_PAYLOAD_BYTES))
        val (exportResolver, exportClient) = client { _, _, _ -> mapOf(Contract.KEY_PAYLOAD to oversized, Contract.KEY_ENTRIES to 1) }
        assertEquals(Contract.ERROR_TOO_LARGE, failure { exportClient.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
        assertEquals(1, exportResolver.calls.size)

        // An import over the limit never reaches the plugin.
        val (importResolver, importClient) = client { _, _, _ -> fail("called"); null }
        assertEquals(Contract.ERROR_TOO_LARGE, failure { importClient.importSettings(PLUGIN, oversized) }.code)
        assertTrue(importResolver.calls.isEmpty())

        // The limit counts UTF-8 bytes: 2 bytes per "é".
        val base = envelope(filler = "")
        val atLimit = envelope(filler = "é".repeat((Contract.MAX_PAYLOAD_BYTES - base.length) / 2))
        assertTrue(atLimit.toByteArray(Charsets.UTF_8).size <= Contract.MAX_PAYLOAD_BYTES)
        val (_, accepting) = client { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 1, Contract.KEY_SKIPPED to 0) }
        assertEquals(1, accepting.importSettings(PLUGIN, atLimit).written)
        assertEquals(Contract.ERROR_TOO_LARGE, failure { accepting.importSettings(PLUGIN, atLimit + "éé") }.code)
    }

    @Test
    fun thePurposeIsExportOrBackup() {
        val (resolver, client) = client { _, _, _ -> mapOf(Contract.KEY_PAYLOAD to envelope(), Contract.KEY_ENTRIES to 0) }
        assertThrows(IllegalArgumentException::class.java) { client.exportSettings(PLUGIN, "sync") }
        assertTrue(resolver.calls.isEmpty())
    }

    @Test
    fun theImportPurposeIsImportOrUndo() {
        val (resolver, client) = client { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 1, Contract.KEY_SKIPPED to 0) }
        client.importSettings(PLUGIN, envelope(), purpose = Contract.PURPOSE_UNDO)
        assertEquals(Contract.PURPOSE_UNDO, resolver.calls.single().third[Contract.KEY_PURPOSE])
        listOf(Contract.PURPOSE_EXPORT, Contract.PURPOSE_BACKUP, "sync").forEach { purpose ->
            assertThrows(IllegalArgumentException::class.java) { client.importSettings(PLUGIN, envelope(), purpose = purpose) }
        }
        assertEquals(1, resolver.calls.size)
    }

    @Test
    fun anInterruptedWaitIsINTERRUPTEDAndKeepsTheFlag() {
        val release = CountDownLatch(1)
        val (_, client) = client { _, _, _ ->
            release.await(5, TimeUnit.SECONDS)
            null
        }
        Thread.currentThread().interrupt()
        try {
            assertEquals(PluginSettingsTransferIOException.INTERRUPTED, failure { client.exportSettings(PLUGIN, Contract.PURPOSE_EXPORT) }.code)
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
            release.countDown()
        }
    }

    @Test
    fun theProtocolVersionOfThePluginIsSent() {
        val (resolver, client) = client { _, _, _ -> mapOf(Contract.KEY_WRITTEN to 0, Contract.KEY_SKIPPED to 0) }
        client.importSettings(PLUGIN, envelope(), protocolVersion = 1)
        assertEquals(1, resolver.calls.single().third[Contract.KEY_PROTOCOL_VERSION])
    }

    companion object {

        const val PLUGIN = "org.autojs.plugin.sample"

        val HOST = PluginSettingsTransferClient.Host("org.autojs.autojs6", 5960L)

        fun envelope(
            entries: Int = 1,
            format: String = Contract.PAYLOAD_FORMAT,
            packageName: String = PLUGIN,
            formatVersion: Any = Contract.PAYLOAD_FORMAT_VERSION,
            settings: Any = JSONObject().put("main", JSONObject().put("enabled", JSONObject().put("t", "bool").put("v", true))),
            filler: String? = null,
        ): String = JSONObject()
            .put(Contract.PAYLOAD_KEY_FORMAT, format)
            .put(Contract.PAYLOAD_KEY_FORMAT_VERSION, formatVersion)
            .put(Contract.PAYLOAD_KEY_PACKAGE_NAME, packageName)
            .put(Contract.PAYLOAD_KEY_VERSION_CODE, 20)
            .put(Contract.PAYLOAD_KEY_VERSION_NAME, "2.0.0")
            .put(Contract.PAYLOAD_KEY_EXPORTED_AT, "2026-11-05T13:00:00+08:00")
            .put(Contract.PAYLOAD_KEY_ENTRIES, entries)
            .put(Contract.PAYLOAD_KEY_SETTINGS, settings)
            .apply { filler?.let { put("filler", it) } }
            .toString()
    }
}
