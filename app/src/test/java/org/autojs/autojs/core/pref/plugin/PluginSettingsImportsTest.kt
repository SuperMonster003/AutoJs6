package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.archive.ImportEnvironment
import org.autojs.autojs.core.pref.archive.ImportPlan
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsArchiveException
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest.PluginEntry
import org.autojs.autojs.core.pref.archive.SettingsImportPlanner
import org.autojs.autojs.core.pref.deploy.DeploymentPlanner
import org.autojs.autojs.core.pref.deploy.PluginStates
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/settings/ROADMAP.md P16.4 (D29 / D32, T29): the envelope check of a plugin document before it is handed over
 * ([PluginSettingsEnvelope]), the import plan that runs it ([SettingsImportPlanner] with documents), and the import of
 * the planned plugins one after another ([PluginSettingsImports]): each failure becomes its code without stopping the
 * others, and a plugin whose pre-import backup failed is not called.
 *
 * zh-CN: ROADMAP P16.4 (D29 / D32, T29): 插件文档交出前的信封校验 ([PluginSettingsEnvelope]), 执行该校验的导入计划
 * (带文档的 [SettingsImportPlanner]), 以及逐个导入计划中的插件 ([PluginSettingsImports]): 每个失败转为其错误码且不影响其他插件,
 * 导入前备份失败的插件不被调用.
 */
class PluginSettingsImportsTest : DomainKeysTestBase() {

    private class FakeProvider(
        override val packageName: String,
        override val label: String = packageName,
        private val failure: Exception? = null,
        private val imported: PluginSettingsProvider.Imported = PluginSettingsProvider.Imported(2, 1),
    ) : PluginSettingsProvider {

        val texts: MutableList<String> = mutableListOf()

        val purposes: MutableList<String> = mutableListOf()

        override fun exportSettings() = PluginSettingsProvider.Exported(document(packageName), 1)

        override fun importSettings(text: String, purpose: String): PluginSettingsProvider.Imported {
            purposes += purpose
            return importSettings(text)
        }

        override fun importSettings(text: String): PluginSettingsProvider.Imported {
            texts += text
            failure?.let { throw it }
            return imported
        }
    }

    @Test
    fun theEnvelopeAcceptsTheDocumentsOfThisFormat() {
        assertNull(PluginSettingsEnvelope.check(SAMPLE, document(SAMPLE)))
        // JSON may give the version as a whole Double.
        assertNull(PluginSettingsEnvelope.check(SAMPLE, document(SAMPLE, version = "1.0")))
    }

    @Test
    fun theEnvelopeRejectsWhatIsNotADocumentOfThisPlugin() {
        fun detail(text: String) = PluginSettingsEnvelope.check(SAMPLE, text)?.also { assertEquals(SkipReason.INVALID_VALUE, it.reason) }?.detail
        assertEquals("not one JSON object", detail("[]"))
        assertEquals("not one JSON object", detail("not json"))
        assertEquals("not one JSON object", detail(""))
        assertEquals("another format", detail("""{"format":"other","formatVersion":1,"packageName":"$SAMPLE"}"""))
        assertEquals("another format", detail("""{"formatVersion":1,"packageName":"$SAMPLE"}"""))
        assertEquals("another package", detail(document(OTHER)))
        assertEquals("another package", detail("""{"format":"${Contract.PAYLOAD_FORMAT}","formatVersion":1}"""))
        for (version in listOf("0", "-1", "\"1\"", "1.5", "null", "true")) {
            assertEquals(version, "no valid formatVersion", detail(document(SAMPLE, version = version)))
        }
        assertEquals("no valid formatVersion", detail("""{"format":"${Contract.PAYLOAD_FORMAT}","packageName":"$SAMPLE"}"""))
    }

    @Test
    fun aNewerFormatVersionIsNewerFormat() {
        val newer = Contract.PAYLOAD_FORMAT_VERSION + 1
        assertEquals(
            PluginSettingsEnvelope.Rejection(SkipReason.NEWER_FORMAT, "formatVersion $newer"),
            PluginSettingsEnvelope.check(SAMPLE, document(SAMPLE, version = "$newer")),
        )
    }

    @Test
    fun thePlanChecksTheDocumentsBeforeTheProviders() {
        val newer = "org.autojs.plugin.newer"
        val foreign = "org.autojs.plugin.foreign"
        val locked = "org.autojs.plugin.locked"
        val texts = mapOf(SAMPLE to document(SAMPLE), newer to document(newer, version = "${Contract.PAYLOAD_FORMAT_VERSION + 1}"), foreign to document(OTHER))
        val plan = SettingsImportPlanner.plan(
            emptyList(), emptyList(), ImportEnvironment(installedPlugins = setOf(SAMPLE, newer, foreign, locked)),
            plugins = listOf(PluginEntry(SAMPLE, 1), PluginEntry(newer, 1), PluginEntry(foreign, 1), PluginEntry(locked, 1), PluginEntry(ABSENT, 1)),
            providers = listOf(SAMPLE, newer, foreign, locked, ABSENT).map { FakeProvider(it) },
            documents = { id ->
                if (id == locked) throw SettingsArchiveException(SettingsArchiveException.Reason.LOCKED, "sealed")
                texts[id] ?: document(id)
            },
        )
        assertEquals(listOf(SAMPLE), plan.plugins)
        assertEquals(
            listOf(
                ImportPlan.Skip(ImportPlan.PLUGINS, newer, null, SkipReason.NEWER_FORMAT, "formatVersion ${Contract.PAYLOAD_FORMAT_VERSION + 1}"),
                ImportPlan.Skip(ImportPlan.PLUGINS, foreign, null, SkipReason.INVALID_VALUE, "another package"),
                ImportPlan.Skip(ImportPlan.PLUGINS, locked, null, SkipReason.INVALID_VALUE, "LOCKED"),
                ImportPlan.Skip(ImportPlan.PLUGINS, ABSENT, null, SkipReason.TARGET_MISSING, "not installed"),
            ),
            plan.skips,
        )
        // A rejected directory needs no deployment item: only the one not installed may be installed (D29).
        assertEquals(emptyList<ImportPlan.Deployment>(), plan.deployments)
        val deployed = DeploymentPlanner.withPlugins(plan) { PluginStates.State.NOT_INSTALLED }
        assertEquals(listOf(DeploymentPlanner.pluginDeployment(DeploymentKind.INSTALL_PLUGIN, ABSENT)), deployed.deployments)
        assertEquals(plan.skips.dropLast(1), deployed.skips)
    }

    @Test
    fun theImportKeepsTheOrderAndTurnsFailuresIntoCodes() {
        val ok = FakeProvider(SAMPLE, "Sample", imported = PluginSettingsProvider.Imported(3, 1, restartNeeded = true))
        val timeout = FakeProvider("org.autojs.plugin.timeout", failure = PluginSettingsTransferIOException("org.autojs.plugin.timeout", PluginSettingsTransferIOException.TIMEOUT, "slow"))
        val busy = FakeProvider("org.autojs.plugin.busy", "Busy", failure = PluginSettingsTransferIOException("org.autojs.plugin.busy", Contract.ERROR_BUSY))
        val broken = FakeProvider("org.autojs.plugin.broken", failure = IllegalStateException("boom"))
        val newer = FakeProvider("org.autojs.plugin.newer")
        val missing = FakeProvider("org.autojs.plugin.missing")
        val skipped = FakeProvider("org.autojs.plugin.skipped", "Skipped")
        val providers = listOf(ok, timeout, busy, broken, newer, missing, skipped).associateBy { it.packageName }
        val notBackedUp = mapOf(skipped.packageName to PluginSettingsCollector.Failed(skipped.packageName, "Skipped", Contract.ERROR_BUSY, "busy"))
        val results = PluginSettingsImports.run(
            listOf(SAMPLE, timeout.packageName, busy.packageName, broken.packageName, newer.packageName, missing.packageName, skipped.packageName, ABSENT, SAMPLE),
            { providers[it] },
            { id ->
                when (id) {
                    newer.packageName -> document(id, version = "${Contract.PAYLOAD_FORMAT_VERSION + 1}")
                    missing.packageName -> throw SettingsArchiveException(SettingsArchiveException.Reason.MISSING_FILE, "gone")
                    else -> document(id)
                }
            },
            notBackedUp,
        )
        assertEquals(
            listOf(
                PluginSettingsImports.Imported(SAMPLE, "Sample", 3, 1, restartNeeded = true),
                PluginSettingsImports.Failed(timeout.packageName, timeout.packageName, PluginSettingsTransferIOException.TIMEOUT, "org.autojs.plugin.timeout: TIMEOUT: slow"),
                PluginSettingsImports.Failed(busy.packageName, "Busy", Contract.ERROR_BUSY, "org.autojs.plugin.busy: BUSY"),
                PluginSettingsImports.Failed(broken.packageName, broken.packageName, Contract.ERROR_FAILED, "java.lang.IllegalStateException: boom"),
                PluginSettingsImports.Failed(newer.packageName, newer.packageName, Contract.ERROR_NEWER_FORMAT, "formatVersion ${Contract.PAYLOAD_FORMAT_VERSION + 1}"),
                PluginSettingsImports.Failed(missing.packageName, missing.packageName, Contract.ERROR_INVALID_PAYLOAD, "MISSING_FILE"),
                PluginSettingsImports.Failed(skipped.packageName, "Skipped", Contract.ERROR_BUSY, "busy", notBackedUp = true),
                PluginSettingsImports.Failed(ABSENT, ABSENT, PluginSettingsTransferIOException.UNAVAILABLE, "no settings provider"),
            ),
            results,
        )
        // Each plugin is called once with its own document; the rejected ones and the one not backed up are not called (T29).
        assertEquals(listOf(document(SAMPLE)), ok.texts)
        assertEquals(listOf(Contract.PURPOSE_IMPORT), ok.purposes)
        assertEquals(1, timeout.texts.size)
        assertEquals(emptyList<String>(), newer.texts)
        assertEquals(emptyList<String>(), missing.texts)
        assertEquals(emptyList<String>(), skipped.texts)
        assertEquals(listOf(results[0]), PluginSettingsImports.imported(results))
        assertEquals(PluginSettingsTransferIOException.Reason.TIMEOUT, (results[1] as PluginSettingsImports.Failed).reason)
        assertEquals(PluginSettingsTransferIOException.Reason.BUSY, (results[2] as PluginSettingsImports.Failed).reason)
        assertEquals(PluginSettingsTransferIOException.Reason.FAILED, (results[3] as PluginSettingsImports.Failed).reason)
        assertFalse(Thread.currentThread().isInterrupted)
    }

    @Test
    fun anUndoHandsTheBackupWithTheUndoPurpose() {
        // "Undo last import" says so, so that a plugin may take back what it refuses from an archive (appendix C Q70).
        val provider = FakeProvider(SAMPLE)
        val results = PluginSettingsImports.run(listOf(SAMPLE), { provider }, { document(it) }, purpose = Contract.PURPOSE_UNDO)
        assertEquals(listOf(PluginSettingsImports.Imported(SAMPLE, SAMPLE, 2, 1, restartNeeded = false)), results)
        assertEquals(listOf(Contract.PURPOSE_UNDO), provider.purposes)
    }

    @Test
    fun anInterruptionStopsTheRestAndIsKept() {
        val interrupted = FakeProvider(SAMPLE, failure = PluginSettingsTransferIOException(SAMPLE, PluginSettingsTransferIOException.INTERRUPTED))
        val next = FakeProvider(OTHER)
        try {
            val results = PluginSettingsImports.run(listOf(SAMPLE, OTHER), { listOf(interrupted, next).find { p -> p.packageName == it } }, { document(it) })
            assertEquals(
                listOf(
                    PluginSettingsImports.Failed(SAMPLE, SAMPLE, PluginSettingsTransferIOException.INTERRUPTED, "$SAMPLE: INTERRUPTED"),
                    PluginSettingsImports.Failed(OTHER, OTHER, PluginSettingsTransferIOException.INTERRUPTED),
                ),
                results,
            )
            assertEquals(emptyList<String>(), next.texts)
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    companion object {

        private const val SAMPLE = "org.autojs.plugin.sample"

        private const val OTHER = "org.autojs.plugin.other"

        private const val ABSENT = "org.autojs.plugin.absent"

        private fun document(packageName: String, version: String = "${Contract.PAYLOAD_FORMAT_VERSION}"): String =
            """{"format":"${Contract.PAYLOAD_FORMAT}","formatVersion":$version,"packageName":"$packageName","settings":{}}"""
    }
}
