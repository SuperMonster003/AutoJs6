package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * docs/settings/ROADMAP.md P16.3 (D30, T23 / T26): the collector calls every provider with the purpose, keeps their
 * order, turns each failure into its code without stopping the others, and calls several plugins at a time.
 * zh-CN: ROADMAP P16.3 (D30, T23 / T26): 收集器以给定用途调用每个提供方, 保持顺序, 每个失败转为其错误码且不影响其他插件, 同时调用若干个插件.
 */
class PluginSettingsCollectorTest {

    private class FakeProvider(
        override val packageName: String,
        override val label: String = packageName,
        private val entries: Int = 1,
        private val sensitive: Boolean = false,
        private val failure: Exception? = null,
        private val onCall: () -> Unit = {},
    ) : PluginSettingsProvider {

        val purposes: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override fun exportSettings() = exportSettings(Contract.PURPOSE_EXPORT)

        override fun exportSettings(purpose: String): PluginSettingsProvider.Exported {
            purposes += purpose
            onCall()
            failure?.let { throw it }
            return PluginSettingsProvider.Exported("""{"format":1,"settings":{}}""", entries, sensitive)
        }

        override fun importSettings(text: String) = PluginSettingsProvider.Imported(0, 0)
    }

    @Test
    fun keepsTheOrderAndTurnsFailuresIntoCodes() {
        val ok = FakeProvider("org.autojs.plugin.a", "Alpha", entries = 3)
        val secret = FakeProvider("org.autojs.plugin.b", "Beta", entries = 2, sensitive = true)
        val busy = FakeProvider("org.autojs.plugin.c", "Gamma", failure = PluginSettingsTransferIOException("org.autojs.plugin.c", Contract.ERROR_BUSY, "busy"))
        val timeout = FakeProvider("org.autojs.plugin.d", failure = PluginSettingsTransferIOException("org.autojs.plugin.d", PluginSettingsTransferIOException.TIMEOUT))
        val broken = FakeProvider("org.autojs.plugin.e", " ", failure = IllegalStateException("boom"))
        val results = PluginSettingsCollector.collect(listOf(ok, secret, busy, timeout, broken), Contract.PURPOSE_BACKUP)

        assertEquals(listOf("org.autojs.plugin.a", "org.autojs.plugin.b", "org.autojs.plugin.c", "org.autojs.plugin.d", "org.autojs.plugin.e"), results.map { it.packageName })
        assertEquals(listOf(Contract.PURPOSE_BACKUP), ok.purposes)
        val files = PluginSettingsCollector.files(results)
        assertEquals(listOf(3 to false, 2 to true), files.map { it.entries to it.sensitive })
        val failures = PluginSettingsCollector.failures(results)
        assertEquals(listOf(Contract.ERROR_BUSY, PluginSettingsTransferIOException.TIMEOUT, Contract.ERROR_FAILED), failures.map { it.code })
        assertEquals(
            listOf(PluginSettingsTransferIOException.Reason.BUSY, PluginSettingsTransferIOException.Reason.TIMEOUT, PluginSettingsTransferIOException.Reason.FAILED),
            failures.map { it.reason },
        )
        // A blank label falls back to the package name.
        assertEquals("org.autojs.plugin.e", failures.last().label)
        assertEquals("Gamma", failures.first().label)
    }

    @Test
    fun callsEachPackageOnceAndRefusesAnUnknownPurpose() {
        val first = FakeProvider("org.autojs.plugin.a")
        val second = FakeProvider("org.autojs.plugin.a")
        val results = PluginSettingsCollector.collect(listOf(first, second), Contract.PURPOSE_EXPORT)
        assertEquals(1, results.size)
        assertEquals(listOf(Contract.PURPOSE_EXPORT), first.purposes)
        assertTrue(second.purposes.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { PluginSettingsCollector.collect(listOf(first), "import") }
        assertTrue(PluginSettingsCollector.collect(emptyList(), Contract.PURPOSE_EXPORT).isEmpty())
    }

    @Test
    fun callsSeveralPluginsAtATime() {
        val started = CountDownLatch(PluginSettingsCollector.MAX_PARALLELISM)
        val running = AtomicInteger()
        val peak = AtomicInteger()
        val providers = (1..6).map { index ->
            FakeProvider("org.autojs.plugin.p$index", onCall = {
                peak.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                started.countDown()
                // Each of the first calls waits until four of them run at the same time.
                started.await(5, TimeUnit.SECONDS)
                running.decrementAndGet()
            })
        }
        val results = PluginSettingsCollector.collect(providers, Contract.PURPOSE_EXPORT)
        assertEquals(providers.map { it.packageName }, results.map { it.packageName })
        assertTrue(results.all { it is PluginSettingsCollector.Collected })
        assertEquals(PluginSettingsCollector.MAX_PARALLELISM, peak.get())
    }
}
