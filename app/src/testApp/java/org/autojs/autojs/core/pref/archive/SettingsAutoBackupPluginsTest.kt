package org.autojs.autojs.core.pref.archive

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest.PluginEntry
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup.Mechanism
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup.Outcome
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup.PluginOutcome
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup.Plugins
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * docs/settings/ROADMAP.md P17.1 (D30 / T29): the periodic backup holds the settings of every discovered plugin asked
 * with the purpose `backup`, a failed plugin or discovery never stops it, sensitive documents are left out (R6), the
 * backup log names each plugin without a value, and the change and the operation backups never call the plugins.
 *
 * zh-CN: ROADMAP P17.1 (D30 / T29): 周期备份以 `backup` 用途包含每个已发现插件的设置, 单个插件或发现失败都不阻断备份, 敏感文档被略去 (R6),
 * 备份日志逐个记录插件且不含任何值, 变更后备份与操作后备份从不调用插件.
 */
class SettingsAutoBackupPluginsTest : DomainKeysTestBase() {

    @get:Rule
    val folder = TemporaryFolder()

    private val host = SettingsArchiveManifest.Host("org.autojs.autojs6", 5460, "6.8.1")

    private val device = SettingsArchiveManifest.Device("22120RN86C", 34)

    private class FakeProvider(
        override val packageName: String,
        private val entries: Int = 1,
        private val sensitive: Boolean = false,
        private val failure: Exception? = null,
    ) : PluginSettingsProvider {

        override val label: String
            get() = packageName

        val purposes: MutableList<String> = Collections.synchronizedList(mutableListOf())

        val text = """{"format":1,"settings":{"secret-value-of-$packageName":true}}"""

        override fun exportSettings() = exportSettings(Contract.PURPOSE_EXPORT)

        override fun exportSettings(purpose: String): PluginSettingsProvider.Exported {
            purposes += purpose
            failure?.let { throw it }
            return PluginSettingsProvider.Exported(text, entries, sensitive)
        }

        override fun importSettings(text: String) = PluginSettingsProvider.Imported(0, 0)
    }

    private fun auto() = SettingsAutoBackup(SettingsAutoBackup.directoryIn(folder.root), { START }, ZoneId.of("Asia/Shanghai"))

    private fun snapshot() = SettingsSnapshot.capture(SettingsAutoBackup.CATEGORIES)

    @Test
    fun theFailureOfAPluginDoesNotStopThePeriodicBackup() {
        val speech = FakeProvider("org.autojs.plugin.speech", entries = 3)
        val busy = FakeProvider("org.autojs.plugin.busy", failure = PluginSettingsTransferIOException("org.autojs.plugin.busy", Contract.ERROR_BUSY, "busy"))
        val timeout = FakeProvider("org.autojs.plugin.slow", failure = PluginSettingsTransferIOException("org.autojs.plugin.slow", PluginSettingsTransferIOException.TIMEOUT))
        val broken = FakeProvider("org.autojs.plugin.broken", failure = IllegalStateException("boom"))
        val secret = FakeProvider("org.autojs.plugin.secret", entries = 2, sensitive = true)
        val empty = FakeProvider("org.autojs.plugin.empty", entries = 0)
        val providers = listOf(speech, busy, timeout, broken, secret, empty)

        val plugins = SettingsAutoBackup.pluginsFor(Mechanism.PERIODIC) { providers }
        providers.forEach { assertEquals(it.packageName, listOf(Contract.PURPOSE_BACKUP), it.purposes) }
        assertEquals(
            listOf(
                PluginOutcome.Written::class, PluginOutcome.Failed::class, PluginOutcome.Failed::class,
                PluginOutcome.Failed::class, PluginOutcome.Sensitive::class, PluginOutcome.Written::class,
            ),
            plugins.outcomes.map { it::class },
        )
        assertEquals(providers.map { it.packageName }, plugins.outcomes.map { it.packageName })
        assertEquals(
            listOf(Contract.ERROR_BUSY, PluginSettingsTransferIOException.TIMEOUT, Contract.ERROR_FAILED),
            plugins.outcomes.filterIsInstance<PluginOutcome.Failed>().map { it.code },
        )
        assertNull(plugins.discoveryError)

        val outcome = auto().tryWrite(Mechanism.PERIODIC, snapshot(), host, device, plugins = plugins.files)
        assertTrue(outcome.toString(), outcome is Outcome.Written)
        val reader = SettingsArchiveReader({ (outcome as Outcome.Written).backup.file.inputStream() })
        assertEquals(listOf(PluginEntry(speech.packageName, 3), PluginEntry(empty.packageName, 0)), reader.manifest().plugins)
        assertEquals(speech.text, reader.plugin(speech.packageName))
        assertEquals(empty.text, reader.plugin(empty.packageName))
    }

    @Test
    fun theBackupLogNamesEveryPluginWithoutAValue() {
        val providers = listOf(
            FakeProvider("org.autojs.plugin.speech", entries = 3),
            FakeProvider("org.autojs.plugin.secret", sensitive = true),
            FakeProvider("org.autojs.plugin.busy", failure = PluginSettingsTransferIOException("org.autojs.plugin.busy", Contract.ERROR_BUSY, "secret-value-in-message")),
        )
        val lines = SettingsAutoBackup.pluginsFor(Mechanism.PERIODIC) { providers }.logLines
        assertEquals(
            listOf(
                "plugin org.autojs.plugin.speech: written, 3 entries",
                "plugin org.autojs.plugin.secret: left out, sensitive",
                "plugin org.autojs.plugin.busy: failed, ${Contract.ERROR_BUSY}",
            ),
            lines,
        )
        lines.forEach { assertFalse(it, it.contains("secret-value")) }
    }

    @Test
    fun aDiscoveryThatFailsDoesNotStopTheBackup() {
        val plugins = SettingsAutoBackup.pluginsFor(Mechanism.PERIODIC) { throw SecurityException("no package visibility") }
        assertTrue(plugins.outcomes.isEmpty())
        assertEquals("java.lang.SecurityException: no package visibility", plugins.discoveryError)
        assertEquals(listOf("plugins: discovery failed, java.lang.SecurityException: no package visibility"), plugins.logLines)
        val outcome = auto().tryWrite(Mechanism.PERIODIC, snapshot(), host, device, plugins = plugins.files)
        assertTrue(outcome.toString(), outcome is Outcome.Written)
        val reader = SettingsArchiveReader({ (outcome as Outcome.Written).backup.file.inputStream() })
        assertTrue(reader.manifest().plugins.isEmpty())
    }

    @Test
    fun theChangeAndTheOperationBackupsNeverCallThePlugins() {
        val calls = AtomicInteger()
        val provider = FakeProvider("org.autojs.plugin.speech")
        val providers = { calls.incrementAndGet(); listOf<PluginSettingsProvider>(provider) }
        assertSame(Plugins.NONE, SettingsAutoBackup.pluginsFor(Mechanism.CHANGE, providers))
        assertSame(Plugins.NONE, SettingsAutoBackup.pluginsFor(Mechanism.OPERATION, providers))
        assertEquals(0, calls.get())
        assertTrue(provider.purposes.isEmpty())
        assertTrue(Plugins.NONE.logLines.isEmpty())
        // The periodic backup lists the plugins once.
        SettingsAutoBackup.pluginsFor(Mechanism.PERIODIC, providers)
        assertEquals(1, calls.get())
        // A backup without plugins writes no plugin directory.
        val backup = auto().write(Mechanism.CHANGE, snapshot(), host, device)
        assertTrue(SettingsArchiveReader({ backup.file.inputStream() }).manifest().plugins.isEmpty())
    }

    @Test
    fun sensitiveAndRepeatedPluginFilesGivenToTheBackupAreLeftOut() {
        val files = listOf(
            SettingsArchiveWriter.PluginFile("org.autojs.plugin.secret", 1, """{"token":"secret-value"}""", sensitive = true),
            SettingsArchiveWriter.PluginFile("org.autojs.plugin.speech", 2, """{"a":1}"""),
            SettingsArchiveWriter.PluginFile("org.autojs.plugin.speech", 5, """{"b":2}"""),
        )
        val backup = auto().write(Mechanism.PERIODIC, snapshot(), host, device, plugins = files)
        val reader = SettingsArchiveReader({ backup.file.inputStream() })
        assertEquals(listOf(PluginEntry("org.autojs.plugin.speech", 2)), reader.manifest().plugins)
        assertEquals("""{"a":1}""", reader.plugin("org.autojs.plugin.speech"))
        assertFalse(backup.file.readBytes().toString(Charsets.ISO_8859_1).contains("secret-value"))
    }

    private companion object {
        /** 2026-11-05 10:00:00 at +08:00. */
        const val START = 1793844000000L
    }
}
