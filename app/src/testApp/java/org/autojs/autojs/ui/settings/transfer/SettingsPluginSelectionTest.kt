package org.autojs.autojs.ui.settings.transfer

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest
import org.autojs.autojs.core.pref.archive.SettingsArchiveReader
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.autojs.core.pref.archive.SettingsDeviceKey
import org.autojs.autojs.core.pref.archive.SettingsPassword
import org.autojs.autojs.core.pref.archive.SettingsSealedFile
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.plugin.PluginSettingsCollector
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * docs/settings/ROADMAP.md P16.3 (T26, D2 / D25, appendix C Q28 / Q57): the plugin rows of the export wizard start
 * ticked except sensitive ones, unavailable rows cannot be ticked, the remembered selection keeps the unticked plugins
 * that are not sensitive, and the chosen plugins are written to the archive (sensitive ones sealed).
 * zh-CN: ROADMAP P16.3 (T26, D2 / D25, 附录 C Q28 / Q57): 导出向导的插件行默认勾选 (sensitive 除外), 不可用的行不可勾选, 记住的勾选保留
 * 取消勾选的非 sensitive 插件, 选中的插件写入归档 (sensitive 插件加密).
 */
class SettingsPluginSelectionTest {

    private val alpha = "org.autojs.plugin.alpha"
    private val beta = "org.autojs.plugin.beta"
    private val gamma = "org.autojs.plugin.gamma"
    private val delta = "org.autojs.plugin.delta"

    private fun file(packageName: String, entries: Int, sensitive: Boolean = false) =
        SettingsArchiveWriter.PluginFile(packageName, entries, """{"format":1,"settings":{"k":"v"}}""", sensitive)

    // alpha: 3 entries; beta: sensitive; gamma: timed out; delta: busy.
    private val results: List<PluginSettingsCollector.Result> = listOf(
        PluginSettingsCollector.Failed(gamma, "Gamma", PluginSettingsTransferIOException.TIMEOUT),
        PluginSettingsCollector.Collected(beta, "beta", file(beta, 2, sensitive = true)),
        PluginSettingsCollector.Collected(alpha, "Alpha", file(alpha, 3)),
        PluginSettingsCollector.Failed(delta, "Delta", Contract.ERROR_BUSY),
    )

    private val choices = SettingsPluginChoices.export(results)

    @Test
    fun exportRowsAreSortedByLabelAndUnavailableOnesGiveTheirReason() {
        assertEquals(listOf(alpha, beta, delta, gamma), choices.map { it.packageName })
        assertEquals(SettingsPluginChoice(alpha, "Alpha", 3), choices[0])
        assertEquals(SettingsPluginChoice(beta, "beta", 2, sensitive = true), choices[1])
        assertEquals(SettingsPluginChoice.State.UNAVAILABLE, choices[2].state)
        assertEquals(PluginSettingsTransferIOException.Reason.BUSY, choices[2].failure)
        assertEquals(PluginSettingsTransferIOException.Reason.TIMEOUT, choices[3].failure)
        assertFalse(choices[3].isSelectable)
    }

    @Test
    fun sensitivePluginsStartUntickedAndUnavailableOnesCannotBeTicked() {
        assertEquals(listOf(alpha), SettingsPluginSelection.initial(choices, remembered = null))
        assertEquals(listOf(alpha), SettingsPluginSelection.importSelection(choices))
        // Ticking an unavailable row does nothing; "Select all" ticks every row that can be ticked.
        assertEquals(listOf(alpha), SettingsPluginSelection.toggled(listOf(alpha), gamma, choices))
        assertEquals(listOf(alpha, beta), SettingsPluginSelection.all(choices))
        assertEquals(listOf(beta), SettingsPluginSelection.inverted(listOf(alpha), choices))
        assertEquals(emptyList<String>(), SettingsPluginSelection.toggled(listOf(alpha), alpha, choices))
        assertEquals(listOf(alpha, beta), SettingsPluginSelection.normalize(listOf(beta, gamma, alpha, "org.autojs.plugin.gone"), choices))
        // The D2 warning: only a sensitive plugin newly ticked asks, and the sealed files are those of the sensitive ones.
        assertEquals(listOf(beta), SettingsPluginSelection.addsSensitive(listOf(alpha), listOf(alpha, beta), choices))
        assertEquals(emptyList<String>(), SettingsPluginSelection.addsSensitive(listOf(beta), listOf(alpha, beta), choices))
        assertEquals(listOf(beta), SettingsPluginSelection.sensitive(listOf(alpha, beta), choices))
    }

    @Test
    fun theRememberedSelectionKeepsUntickedPluginsButNeverSensitiveOnes() {
        // Unticking alpha and ticking beta (sensitive) remembers alpha as unticked and nothing about beta.
        val remembered = SettingsPluginSelection.toRemember(listOf("appearance", "credentials"), listOf(beta), choices, previous = null)
        assertEquals(listOf("appearance", SettingsPluginSelection.EXCLUDED_PREFIX + alpha), remembered)
        assertEquals(listOf("appearance"), SettingsCategorySelection.initial(remembered))
        assertEquals(emptyList<String>(), SettingsPluginSelection.initial(choices, remembered))
        // A plugin discovered later starts ticked; beta (sensitive) still starts unticked.
        val later = choices + SettingsPluginChoice("org.autojs.plugin.epsilon", "Epsilon", 1)
        assertEquals(listOf("org.autojs.plugin.epsilon"), SettingsPluginSelection.initial(later, remembered))
        // Ticking alpha again forgets it; a plugin unticked before and unavailable now (gamma) stays remembered.
        val previous = listOf("appearance", SettingsPluginSelection.EXCLUDED_PREFIX + alpha, SettingsPluginSelection.EXCLUDED_PREFIX + gamma)
        assertEquals(
            listOf("appearance", SettingsPluginSelection.EXCLUDED_PREFIX + gamma),
            SettingsPluginSelection.toRemember(listOf("appearance"), listOf(alpha), choices, previous),
        )
        // A plugin remembered as unticked that is sensitive now is no longer remembered.
        assertEquals(listOf("appearance"), SettingsPluginSelection.toRemember(listOf("appearance"), listOf(alpha), choices, listOf(SettingsPluginSelection.EXCLUDED_PREFIX + beta)))
        // Without plugin rows the earlier plugin choices stay as they were.
        assertEquals(previous, SettingsPluginSelection.toRemember(listOf("appearance"), emptyList(), null, previous))
        assertEquals(setOf(alpha, gamma), SettingsPluginSelection.excluded(previous + SettingsPluginSelection.EXCLUDED_PREFIX))
    }

    @Test
    fun importRowsComeFromTheManifest() {
        val manifest = SettingsArchiveManifest(
            "2026-11-05T10:00:00+08:00",
            SettingsArchiveManifest.Host("org.autojs.autojs6", 5935, "6.8.1"),
            SettingsArchiveManifest.Device("OPD2413", 35),
            emptyList(),
            plugins = listOf(
                SettingsArchiveManifest.PluginEntry(alpha, 3),
                SettingsArchiveManifest.PluginEntry(beta, 2, sensitive = true),
                SettingsArchiveManifest.PluginEntry(gamma, 1, sensitive = true),
            ),
        )
        val rows = SettingsPluginChoices.import(manifest, mapOf(alpha to "Alpha", beta to "Beta", gamma to "Gamma"), locked = listOf(gamma), password = emptyList())
        assertEquals(listOf(alpha, beta, gamma), rows.map { it.packageName })
        assertEquals(SettingsPluginChoice.State.LOCKED, rows[2].state)
        assertEquals(listOf(alpha), SettingsPluginSelection.importSelection(rows))
        val missing = SettingsPluginChoices.import(manifest, mapOf(beta to "Beta"), locked = listOf(gamma), password = listOf(gamma))
        assertEquals(listOf(true, false, true), missing.sortedBy { it.packageName }.map { it.missing })
        assertEquals(SettingsPluginChoice.State.PASSWORD, missing.single { it.packageName == gamma }.state)
        // A plugin without a provider here takes the name the device knows it by, else its package name (P16.4).
        val named = SettingsPluginChoices.import(manifest, mapOf(beta to "Beta"), names = { if (it == alpha) "Alpha" else it })
        assertEquals(listOf("Alpha", "Beta", gamma), named.map { it.label })
        assertEquals(listOf(true, false, true), named.map { it.missing })
    }

    @Test
    fun theChosenPluginsAreWrittenAndSensitiveOnesSealed() {
        val key = SettingsDeviceKey.fromAndroidId("0123456789abcdef")
        val snapshot = SettingsSnapshot(listOf(SettingsSnapshot.Category("appearance", linkedMapOf("default" to linkedMapOf("a" to TypedValue("int", 1))))))
        val host = SettingsArchiveManifest.Host("org.autojs.autojs6", 5935, "6.8.1")
        val device = SettingsArchiveManifest.Device("OPD2413", 35)
        val files = PluginSettingsCollector.files(results)
        // A sensitive plugin needs the device key, like the credentials.
        assertThrows(IllegalArgumentException::class.java) { SettingsExporter.write(ByteArrayOutputStream(), snapshot, 0L, host, device, plugins = files) }
        val out = ByteArrayOutputStream()
        val password = SettingsPassword.of("correct horse", SettingsPassword.MIN_ITERATIONS)!!
        val manifest = SettingsExporter.write(out, snapshot, 1_762_300_000_000L, host, device, key = key, password = password, plugins = files)
        // In the order of the results.
        assertEquals(listOf(beta to true, alpha to false), manifest.plugins.map { it.id to it.sensitive })
        val bytes = out.toByteArray()
        val here = SettingsArchiveReader({ ByteArrayInputStream(bytes) }, key = key)
        assertEquals("""{"format":1,"settings":{"k":"v"}}""", here.plugin(beta))
        val elsewhere = SettingsArchiveReader({ ByteArrayInputStream(bytes) }, key = SettingsDeviceKey.fromAndroidId("fedcba9876543210"))
        assertEquals(SettingsSealedFile.Access.PASSWORD, elsewhere.pluginAccess(beta))
        assertEquals(SettingsSealedFile.Access.PLAIN, elsewhere.pluginAccess(alpha))

        // The done page: written plugins with their entries, failed ones with their code, a selected plugin without a
        // result as unavailable; sorted by label.
        val exports = SettingsExporter.pluginExports(listOf(alpha, beta, gamma, "org.autojs.plugin.gone"), results)
        assertEquals(
            listOf(
                SettingsWizardState.PluginExport(alpha, "Alpha", 3),
                SettingsWizardState.PluginExport(beta, "beta", 2, sensitive = true),
                SettingsWizardState.PluginExport(gamma, "Gamma", code = PluginSettingsTransferIOException.TIMEOUT),
                SettingsWizardState.PluginExport("org.autojs.plugin.gone", "org.autojs.plugin.gone", code = PluginSettingsTransferIOException.UNAVAILABLE),
            ),
            exports,
        )
    }

    @Test
    fun onlyTheSelectedProvidersAreCalled() {
        val called = mutableListOf<String>()
        fun provider(pkg: String) = object : PluginSettingsProvider {
            override val packageName = pkg
            override fun exportSettings(): PluginSettingsProvider.Exported {
                called += pkg
                return PluginSettingsProvider.Exported("""{"format":1,"settings":{}}""", 0)
            }

            override fun importSettings(text: String) = PluginSettingsProvider.Imported(0, 0)
        }
        assertTrue(SettingsExporter.collectPlugins(emptyList(), listOf(provider(alpha))).isEmpty())
        val collected = SettingsExporter.collectPlugins(listOf(beta), listOf(provider(alpha), provider(beta)))
        assertEquals(listOf(beta), collected.map { it.packageName })
        assertEquals(listOf(beta), called)
        assertEquals("""{"format":1,"settings":{}}""", (collected.single() as PluginSettingsCollector.Collected).file.text)
    }

    @Test
    fun theWizardStateKeepsThePluginFields() {
        val state = SettingsWizardState(
            kind = SettingsWizardState.Kind.EXPORT,
            step = SettingsWizardState.Step.PICK_CATEGORIES,
            selected = listOf("appearance"),
            plugins = listOf(alpha, beta),
            pluginsConfirmed = listOf(beta),
            sealedPlugins = listOf(beta),
            pluginExports = listOf(
                SettingsWizardState.PluginExport(alpha, "Alpha", 3),
                SettingsWizardState.PluginExport(gamma, "Gamma", code = PluginSettingsTransferIOException.TIMEOUT),
            ),
        )
        assertEquals(state, SettingsWizardState.fromText(state.toText()))
        // Before the plugin rows are loaded the selection is unknown (null), not empty.
        val fresh = SettingsExportWizard.initialState(null)
        assertNull(fresh.plugins)
        assertNull(SettingsWizardState.fromText(fresh.toText())!!.plugins)
        assertEquals(emptyList<String>(), fresh.selectedPlugins)
    }
}
