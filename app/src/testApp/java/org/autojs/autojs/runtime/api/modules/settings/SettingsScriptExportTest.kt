package org.autojs.autojs.runtime.api.modules.settings

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest
import org.autojs.autojs.core.pref.archive.SettingsArchiveReader
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException
import org.autojs.autojs.runtime.api.modules.settings.SettingsScriptExport.PluginExports
import org.autojs.autojs.runtime.api.modules.settings.SettingsScriptExport.Skip
import org.autojs.autojs.runtime.api.modules.settings.SettingsScriptExport.SkipReason
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Undefined
import java.io.File
import java.io.IOException
import java.time.ZoneOffset

/**
 * docs/settings/ROADMAP.md P12.1: the arguments of `settings.export(path?, categories?)`, the file it writes and the
 * archive, which is the archive of the export wizard without credentials (T15 / R6); P17.2: the plugin categories
 * `plugin:<package name>` (T28), sensitive and unavailable plugins left out.
 * zh-CN: ROADMAP P12.1: `settings.export(path?, categories?)` 的参数, 写入的文件与归档; 归档与导出向导相同, 但不含凭据 (T15 / R6);
 * P17.2: 插件分类 `plugin:<包名>` (T28), 敏感与不可用的插件略去.
 */
class SettingsScriptExportTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val host = SettingsArchiveManifest.Host("org.autojs.autojs6", 5781, "6.8.0")

    private val device = SettingsArchiveManifest.Device("OPD2413", 35)

    @Test
    fun pathIsNullishOrANonBlankString() {
        assertNull(SettingsScriptExport.pathOf(null))
        assertNull(SettingsScriptExport.pathOf(Undefined.instance))
        assertEquals("out/a.zip", SettingsScriptExport.pathOf("out/a.zip"))
        assertEquals("out/", SettingsScriptExport.pathOf(StringBuilder("out/")))
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.pathOf("") }
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.pathOf("  ") }
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.pathOf(1) }
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.pathOf(true) }
    }

    @Test
    fun categoriesAreNullishAStringOrAnArrayOfStrings() {
        assertNull(SettingsScriptExport.categoryIds(null))
        assertNull(SettingsScriptExport.categoryIds(Undefined.instance))
        assertEquals(listOf("appearance"), SettingsScriptExport.categoryIds("appearance"))
        assertEquals(listOf("appearance", "general"), SettingsScriptExport.categoryIds(NativeArray(arrayOf<Any?>("appearance", "general"))))
        assertEquals(listOf("appearance", "general"), SettingsScriptExport.categoryIds(listOf("appearance", "general")))
        assertEquals(listOf("appearance"), SettingsScriptExport.categoryIds(arrayOf("appearance")))
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.categoryIds(NativeArray(0)) }
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.categoryIds(emptyList<String>()) }
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.categoryIds(1) }
        val element = assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.categoryIds(listOf("appearance", 1)) }
        assertTrue(element.message!!, element.message!!.contains("categories[1]"))
    }

    @Test
    fun theDefaultCategoriesAreThoseOfTheWizardAndTheAutomaticBackups() {
        val selection = SettingsScriptExport.select(null)
        assertEquals(SettingsScriptExport.DEFAULT_CATEGORIES, selection.categories)
        assertEquals(SettingsAutoBackup.CATEGORIES, selection.categories)
        assertTrue(selection.skipped.isEmpty())
        assertTrue(SettingCategory.DATA_SHORTCUTS in selection.categories)
        assertTrue(SettingCategory.DATA_COLOR_LIBRARY in selection.categories)
        listOf(SettingCategory.CREDENTIALS, SettingCategory.DEVELOPER, SettingCategory.OTHER).forEach { assertFalse(it.id, it in selection.categories) }
    }

    @Test
    fun selectionKeepsPageOrderOnceEachAndSkipsCredentials() {
        val selection = SettingsScriptExport.select(listOf("other", "credentials", "appearance", "appearance"))
        assertEquals(listOf(SettingCategory.APPEARANCE, SettingCategory.OTHER), selection.categories)
        assertEquals(listOf(Skip("credentials", SkipReason.SENSITIVE)), selection.skipped)
        val unknown = assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.select(listOf("appearance", "nope")) }
        assertTrue(unknown.message!!, unknown.message!!.contains("\"nope\"") && unknown.message!!.contains("data_color_library"))
        assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.select(listOf("credentials")) }
    }

    @Test
    fun targetDefaultsToTheBackupDirectoryAndNeverReplacesADefaultName() {
        val wd = temp.newFolder("wd")
        val now = 1_761_080_400_000L // 2025-10-21T21:00:00Z
        val first = SettingsScriptExport.target(null, wd, now, ZoneOffset.UTC)
        assertEquals(File(wd, "backups/settings/autojs6-settings-20251021-210000.zip"), first)
        first.parentFile!!.mkdirs()
        first.writeText("x")
        assertEquals(File(wd, "backups/settings/autojs6-settings-20251021-210000-1.zip"), SettingsScriptExport.target(null, wd, now, ZoneOffset.UTC))
        val out = File(wd, "out")
        assertEquals(File(out, "autojs6-settings-20251021-210000.zip"), SettingsScriptExport.target("${out.path}/", wd, now, ZoneOffset.UTC))
        out.mkdirs()
        assertEquals(File(out, "autojs6-settings-20251021-210000.zip"), SettingsScriptExport.target(out.path, wd, now, ZoneOffset.UTC))
        // A named file is that file, replaced when it exists.
        assertEquals(first, SettingsScriptExport.target(first.path, wd, now, ZoneOffset.UTC))
    }

    @Test
    fun writesTheWizardArchiveWithoutCredentialsAndReportsTheSkippedCategories() {
        val selection = SettingsScriptExport.select(listOf("credentials", "appearance", "data_shortcuts", "data_color_library"))
        val snapshot = SettingsSnapshot(
            listOf(
                SettingsSnapshot.Category("appearance", linkedMapOf("default" to linkedMapOf("a" to TypedValue("int", 1), "b" to TypedValue("bool", true)))),
                SettingsSnapshot.Category("credentials", linkedMapOf("github_auth" to linkedMapOf("token" to TypedValue("string", "secret")))),
            ),
            unexportable = listOf("default:nan_float"),
        )
        val shortcuts = byteArrayOf(1, 2, 3)
        val data = listOf(SettingsArchiveWriter.DataFile("data_shortcuts", 1, "shortcuts.zip", shortcuts))
        val file = File(temp.newFolder("out"), "settings.zip").apply { writeText("old") }

        val result = SettingsScriptExport.write(file, selection, snapshot, data, 1_761_080_400_000L, host, device)

        assertEquals(file.absoluteFile, result.file)
        assertEquals(listOf("appearance", "data_shortcuts"), result.categories)
        assertEquals(3, result.entries)
        assertEquals(1, result.unexportable)
        assertEquals(listOf(Skip("credentials", SkipReason.SENSITIVE), Skip("data_color_library", SkipReason.EMPTY)), result.skipped)
        val reader = SettingsArchiveReader({ file.inputStream() })
        val manifest = reader.manifest()
        assertEquals(listOf("appearance"), manifest.categories.map { it.id })
        assertTrue(manifest.categories.none { it.sensitive })
        assertEquals(listOf("data_shortcuts"), manifest.data.map { it.id })
        assertEquals("6.8.0", manifest.host.versionName)
        assertEquals(TypedValue("int", 1), reader.category("appearance").category.stores.getValue("default").getValue("a"))
        assertArrayEquals(shortcuts, reader.data(manifest.data.single().file))
        assertEquals(listOf("settings.zip"), file.parentFile!!.list()!!.toList())
    }

    @Test
    fun aFailedWriteLeavesNoTemporaryFile() {
        val directory = temp.newFolder("out")
        val blocked = File(directory, "settings.zip").apply { mkdirs(); File(this, "inner").writeText("x") }
        val selection = SettingsScriptExport.select(listOf("appearance"))
        val snapshot = SettingsSnapshot(listOf(SettingsSnapshot.Category("appearance", emptyMap())))
        assertThrows(IOException::class.java) { SettingsScriptExport.write(blocked, selection, snapshot, emptyList(), 0L, host, device) }
        assertEquals(listOf("settings.zip"), directory.list()!!.toList())
    }

    @Test
    fun everyCategoryIsCountedInPageOrder() {
        val snapshot = SettingsSnapshot(
            listOf(SettingsSnapshot.Category("general", linkedMapOf("default" to linkedMapOf("a" to TypedValue("int", 1), "b" to TypedValue("int", 2))))),
        )
        val data = listOf(SettingsArchiveWriter.DataFile("data_color_library", 4, "color-library.json", byteArrayOf(0)))
        val entries = SettingsScriptExport.entries(snapshot, data)
        assertEquals(SettingCategory.ALL, entries.map { it.first })
        val counts = entries.associate { it.first.id to it.second }
        assertEquals(2, counts["general"])
        assertEquals(4, counts["data_color_library"])
        assertEquals(0, counts["data_shortcuts"])
        assertEquals(0, counts["appearance"])
    }

    @Test
    fun pluginIdsAreKnownWhenTheyNameAPackage() {
        assertEquals("plugin:org.autojs.plugin.a", SettingsScriptExport.pluginId("org.autojs.plugin.a"))
        assertEquals("org.autojs.plugin.a", SettingsScriptExport.pluginPackageOf("plugin:org.autojs.plugin.a"))
        listOf("plugin:", "plugin:nodots", "plugin:org.autojs plugin", "plugin:1org.a", "Plugin:org.a.b", "org.a.b", "appearance").forEach {
            assertNull(it, SettingsScriptExport.pluginPackageOf(it))
        }
        assertTrue(SettingsScriptExport.isKnownId("appearance"))
        assertTrue(SettingsScriptExport.isKnownId("plugin:org.autojs.plugin.a"))
        assertFalse(SettingsScriptExport.isKnownId("plugin:nodots"))
        assertFalse(SettingsScriptExport.isKnownId("nope"))
    }

    @Test
    fun selectionTakesPluginsOnceEachSortedAndNeverByDefault() {
        assertTrue(SettingsScriptExport.select(null).plugins.isEmpty())
        val selection = SettingsScriptExport.select(listOf("plugin:$B", "appearance", "plugin:$A", "plugin:$B"))
        assertEquals(listOf(SettingCategory.APPEARANCE), selection.categories)
        assertEquals(listOf(A, B), selection.plugins)
        assertTrue(selection.skipped.isEmpty())
        // Plugins alone, or with credentials, are something to export (whether the plugin exists is decided by the export).
        assertEquals(listOf(A), SettingsScriptExport.select(listOf("plugin:$A")).plugins)
        val withCredentials = SettingsScriptExport.select(listOf("credentials", "plugin:$A"))
        assertTrue(withCredentials.categories.isEmpty())
        assertEquals(listOf(Skip("credentials", SkipReason.SENSITIVE)), withCredentials.skipped)
        val unknown = assertThrows(IllegalArgumentException::class.java) { SettingsScriptExport.select(listOf("plugin:nodots")) }
        assertTrue(unknown.message!!, unknown.message!!.contains("\"plugin:nodots\"") && unknown.message!!.contains("plugin:<package name>"))
    }

    @Test
    fun pluginExportsLeaveOutSensitiveAndUnavailablePlugins() {
        val good = FakeProvider(A, "Alpha", PluginSettingsProvider.Exported("""{"a":1}""", 2))
        val sensitive = FakeProvider(B, "Beta", PluginSettingsProvider.Exported("""{"token":"x"}""", 1, sensitive = true))
        val timeout = FakeProvider(C, "Gamma", error = PluginSettingsTransferIOException(C, PluginSettingsTransferIOException.TIMEOUT))
        val broken = FakeProvider(D, "Delta", error = IllegalStateException("boom"))
        val providers = listOf(good, sensitive, timeout, broken).associateBy { it.packageName }
        val exports = SettingsScriptExport.exportPlugins(listOf(A, B, C, D, MISSING), providers::get)

        assertEquals(listOf(A), exports.files.map { it.packageName })
        assertEquals("""{"a":1}""", exports.files.single().text)
        assertEquals(2, exports.files.single().entries)
        assertFalse(exports.files.single().sensitive)
        assertEquals(
            listOf(
                Skip("plugin:$B", SkipReason.SENSITIVE),
                Skip("plugin:$C", SkipReason.UNAVAILABLE),
                Skip("plugin:$D", SkipReason.UNAVAILABLE),
                Skip("plugin:$MISSING", SkipReason.UNAVAILABLE),
            ),
            exports.skipped,
        )
        assertEquals(mapOf(C to "TIMEOUT", D to "FAILED", MISSING to "UNAVAILABLE"), exports.errors)
        // Every provider is asked once, for the purpose of a script export (T23).
        listOf(good, sensitive, timeout, broken).forEach { assertEquals(it.packageName, listOf("export"), it.purposes) }
        assertEquals(PluginExports.NONE, SettingsScriptExport.exportPlugins(emptyList()) { error("not asked") })
    }

    @Test
    fun writesTheRequestedPluginFilesAfterTheCategories() {
        val selection = SettingsScriptExport.select(listOf("plugin:$B", "plugin:$A", "appearance"))
        val snapshot = SettingsSnapshot(listOf(SettingsSnapshot.Category("appearance", linkedMapOf("default" to linkedMapOf("a" to TypedValue("int", 1))))))
        val plugins = SettingsScriptExport.exportPlugins(selection.plugins) {
            if (it == A) FakeProvider(A, "Alpha", PluginSettingsProvider.Exported("""{"a":1}""", 3)) else null
        }
        val file = File(temp.newFolder("out"), "settings.zip")

        val result = SettingsScriptExport.write(file, selection, snapshot, emptyList(), 1_761_080_400_000L, host, device, plugins)

        assertEquals(listOf("appearance", "plugin:$A"), result.categories)
        assertEquals(4, result.entries)
        assertEquals(listOf(Skip("plugin:$B", SkipReason.UNAVAILABLE)), result.skipped)
        val reader = SettingsArchiveReader({ file.inputStream() })
        val manifest = reader.manifest()
        assertEquals(listOf("appearance"), manifest.categories.map { it.id })
        assertEquals(listOf(A), manifest.plugins.map { it.id })
        assertEquals(3, manifest.plugins.single().entries)
        assertFalse(manifest.plugins.single().sensitive)
        assertEquals("""{"a":1}""", reader.plugin(A))
    }

    @Test
    fun anArchiveIsWrittenWhenEveryRequestedPluginIsLeftOut() {
        val selection = SettingsScriptExport.select(listOf("plugin:$A"))
        val plugins = SettingsScriptExport.exportPlugins(selection.plugins) {
            FakeProvider(A, "Alpha", PluginSettingsProvider.Exported("{}", 1, sensitive = true))
        }
        val file = File(temp.newFolder("out"), "settings.zip")

        val result = SettingsScriptExport.write(file, selection, SettingsSnapshot(emptyList()), emptyList(), 0L, host, device, plugins)

        assertTrue(file.isFile)
        assertTrue(result.categories.isEmpty())
        assertEquals(0, result.entries)
        assertEquals(listOf(Skip("plugin:$A", SkipReason.SENSITIVE)), result.skipped)
        val manifest = SettingsArchiveReader({ file.inputStream() }).manifest()
        assertTrue(manifest.categories.isEmpty() && manifest.data.isEmpty() && manifest.plugins.isEmpty())
    }

    @Test
    fun pluginCategoriesAreSortedAndUnavailableOnesCarryTheReason() {
        val providers = listOf(
            FakeProvider(C, "Gamma", error = IllegalStateException("boom")),
            FakeProvider(A, "Alpha", PluginSettingsProvider.Exported("{}", 5)),
            FakeProvider(B, "Beta", error = PluginSettingsTransferIOException(B, PluginSettingsTransferIOException.DENIED)),
            FakeProvider(D, "Delta", PluginSettingsProvider.Exported("{}", 2, sensitive = true)),
        )
        val categories = SettingsScriptExport.pluginCategories(providers)

        assertEquals(listOf("plugin:$A", "plugin:$B", "plugin:$D", "plugin:$C"), categories.map { it.id })
        assertEquals(listOf(true, false, true, false), categories.map { it.available })
        assertEquals(listOf(null, PluginSettingsTransferIOException.Reason.DENIED, null, PluginSettingsTransferIOException.Reason.FAILED), categories.map { it.reason })
        assertEquals(listOf(5, 0, 2, 0), categories.map { it.entries })
        assertEquals(listOf(false, false, true, false), categories.map { it.sensitive })
        providers.forEach { assertEquals(it.packageName, listOf("export"), it.purposes) }

        val available = Settings.pluginItem(categories[0])
        assertEquals(
            listOf("id", "title", "kind", "label", "entries", "defaultSelected", "sensitive", "available"),
            available.keys.toList(),
        )
        assertEquals("plugin", available["kind"])
        assertEquals("Alpha", available["label"])
        assertEquals("Alpha", available["title"])
        assertEquals(false, available["defaultSelected"])
        assertEquals(true, available["available"])
        val denied = Settings.pluginItem(categories[1])
        assertEquals(false, denied["available"])
        assertEquals("denied", denied["reason"])
        assertEquals(true, Settings.pluginItem(categories[2])["sensitive"])
        assertEquals("failed", Settings.pluginItem(categories[3])["reason"])
    }

    private class FakeProvider(
        override val packageName: String,
        override val label: String,
        private val exported: PluginSettingsProvider.Exported? = null,
        private val error: Exception? = null,
    ) : PluginSettingsProvider {

        val purposes = mutableListOf<String>()

        override fun exportSettings(): PluginSettingsProvider.Exported = exportSettings("export")

        override fun exportSettings(purpose: String): PluginSettingsProvider.Exported {
            purposes += purpose
            error?.let { throw it }
            return exported!!
        }

        override fun importSettings(text: String) = PluginSettingsProvider.Imported(0, 0)
    }

    private companion object {
        const val A = "org.autojs.plugin.alpha"
        const val B = "org.autojs.plugin.beta"
        const val C = "org.autojs.plugin.gamma"
        const val D = "org.autojs.plugin.delta"
        const val MISSING = "org.autojs.plugin.missing"
    }
}
