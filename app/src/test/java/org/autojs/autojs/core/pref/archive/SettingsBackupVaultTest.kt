package org.autojs.autojs.core.pref.archive

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest.PluginEntry
import org.autojs.autojs.core.pref.archive.SettingsBackupVault.LastOperation
import org.autojs.autojs.core.pref.archive.SettingsBackupVault.Operation
import org.autojs.autojs.core.pref.data.ShortcutDataCodec
import org.autojs.autojs.core.pref.keys.AppearanceKeys
import org.autojs.autojs.core.pref.keys.ConsoleKeys
import org.autojs.autojs.core.pref.keys.CredentialKeys
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.external.shortcut.ShortcutBackupEntry
import org.autojs.autojs.external.shortcut.ShortcutBackupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId
import java.util.zip.ZipFile

/**
 * docs/settings/ROADMAP.md P7.3: the internal backups of [SettingsBackupVault] (T9): five kept for imports and resets
 * together, `last-operation.json`, and an undo that touches the recorded categories only.
 *
 * zh-CN: ROADMAP P7.3: [SettingsBackupVault] 的内部备份 (T9): 导入与恢复默认合计保留 5 份, `last-operation.json`, 撤销只触及记录过的分类.
 */
class SettingsBackupVaultTest : DomainKeysTestBase() {

    @get:Rule
    val folder = TemporaryFolder()

    private val host = SettingsArchiveManifest.Host("org.autojs.autojs6", 5460, "6.8.0")

    private val device = SettingsArchiveManifest.Device("XQ-DQ72", 35)

    /** 2026-10-21 10:00:00 at +08:00, one hour per call. */
    private var now = 1_792_548_000_000L

    private fun vault(directory: File = File(folder.root, SettingsBackupVault.DIRECTORY)) =
        SettingsBackupVault(directory, { now.also { now += HOUR } }, ZONE, key = KEY)

    private fun everything() = SettingsSnapshot.capture(SettingCategory.ALL)

    @Test
    fun theNewestFiveBackupsOfImportsAndResetsAreKept() {
        val vault = vault()
        val written = (0 until 7).map { vault.backup(if (it % 3 == 2) Operation.RESET else Operation.IMPORT, everything(), host, device) }
        assertEquals("auto-import-20261021-100000.zip", written.first().name)
        assertEquals("auto-reset-20261021-120000.zip", written[2].name)
        val kept = vault.backups()
        assertEquals(5, kept.size)
        assertEquals(written.drop(2).reversed().map { it.name }, kept.map { it.name })
        assertFalse(written[0].file.exists())
        assertFalse(written[1].file.exists())
        // Files that are no backups are never pruned.
        listOf("notes.txt", "auto-import-yesterday.zip", "auto-import-20261020-100000.zip.tmp").forEach { File(vault.directory, it).writeText("x") }
        vault.backup(Operation.IMPORT, everything(), host, device)
        assertEquals(5, vault.backups().size)
        assertEquals(8, vault.directory.list()!!.size)
        assertTrue(File(vault.directory, "notes.txt").isFile)
    }

    @Test
    fun backupsOfTheSameSecondAreCountedAndOrdered() {
        val directory = File(folder.root, "same-second")
        val vault = SettingsBackupVault(directory, { now }, ZONE, keep = 2, key = KEY)
        val first = vault.backup(Operation.IMPORT, everything(), host, device)
        val second = vault.backup(Operation.RESET, everything(), host, device)
        val third = vault.backup(Operation.IMPORT, everything(), host, device)
        assertEquals(listOf("auto-import-20261021-100000.zip", "auto-reset-20261021-100000-1.zip", "auto-import-20261021-100000-2.zip"), listOf(first, second, third).map { it.name })
        assertEquals(listOf(third.name, second.name), vault.backups().map { it.name })
        assertThrows(IllegalArgumentException::class.java) { SettingsBackupVault(directory, keep = 0) }
    }

    @Test
    fun aBackupHoldsEveryCategoryCredentialsAndOtherIncluded() {
        val token = CredentialKeys.GITHUB_TOKEN
        store(token.store).edit { put(token.name, "ghp_secret") }
        store.edit {
            put(MiscStateKeys.FIND_OR_REPLACE_USING_REGEX.name, true)
            put(AppearanceKeys.NIGHT_MODE_ENABLED.name, true)
        }
        val backup = vault().backup(Operation.IMPORT, everything(), host, device)
        val reader = SettingsArchiveReader({ backup.file.inputStream() }, key = KEY)
        val manifest = reader.manifest()
        assertEquals(SettingCategory.ALL.filterNot { it.isData }.map { it.id }, manifest.categories.map { it.id })
        assertTrue(manifest.categories.single { it.id == "credentials" }.sensitive)
        assertEquals("ghp_secret", reader.category("credentials").category.stores.getValue(token.store.name).getValue(token.name).value)
        assertEquals(true, reader.category("other").category.stores.getValue("default").getValue(MiscStateKeys.FIND_OR_REPLACE_USING_REGEX.name).value)
        assertEquals("2026-10-21T10:00:00+08:00", manifest.exportedAt)
        // The credentials are sealed for the device key (D23): not readable without it, not in plain text.
        val sealed = ZipFile(backup.file).use { zip -> zip.getInputStream(zip.getEntry("categories/credentials.json")).readBytes().toString(Charsets.UTF_8) }
        assertTrue(SettingsSealedFile.isSealed(SettingsJson.parse(sealed)))
        assertFalse(sealed.contains("ghp_secret") || sealed.contains(token.name))
        assertTrue(SettingsArchiveReader({ backup.file.inputStream() }).isLocked("credentials"))
        assertEquals(
            SettingsArchiveException.Reason.LOCKED,
            assertThrows(SettingsArchiveException::class.java) { SettingsArchiveReader({ backup.file.inputStream() }).category("credentials") }.reason,
        )
        assertEquals(emptyList<String>(), backup.omitted)
    }

    @Test
    fun withoutTheDeviceKeyTheCredentialsAreLeftOutAndNotUndone() {
        val token = CredentialKeys.GITHUB_TOKEN
        store(token.store).edit { put(token.name, "ghp_secret") }
        store.edit { put(AppearanceKeys.NIGHT_MODE_ENABLED.name, false) }
        // No device key (ANDROID_ID unavailable, appendix C Q39): the backup leaves the credentials out, never in plain text.
        val vault = SettingsBackupVault(File(folder.root, "no-key"), { now }, ZONE)
        val backup = vault.backup(Operation.IMPORT, everything(), host, device)
        assertEquals(listOf("credentials"), backup.omitted)
        val manifest = SettingsArchiveReader({ backup.file.inputStream() }).manifest()
        assertEquals(SettingCategory.ALL.filterNot { it.isData || it.sensitive }.map { it.id }, manifest.categories.map { it.id })
        ZipFile(backup.file).use { zip -> assertNull(zip.getEntry("categories/credentials.json")) }
        // The import changed both; the undo restores the appearance only.
        store(token.store).edit { put(token.name, "ghp_imported") }
        store.edit { put(AppearanceKeys.NIGHT_MODE_ENABLED.name, true) }
        vault.record(LastOperation(Operation.IMPORT, now, backup.name, listOf("appearance", "credentials")))
        val undo = vault.undoPlan(ImportEnvironment())!!
        assertEquals(listOf("appearance"), undo.plan.categories)
        assertEquals(listOf(AppearanceKeys.NIGHT_MODE_ENABLED.name to false), undo.plan.puts.map { it.name to it.value })
    }

    @Test
    fun theLastOperationIsRecordedAndReadBack() {
        val vault = vault()
        assertNull(vault.lastOperation())
        assertFalse(vault.canUndo())
        val backup = vault.backup(Operation.IMPORT, everything(), host, device)
        val record = LastOperation(Operation.IMPORT, now, backup.name, listOf("appearance", "console"), listOf("data_shortcuts"))
        vault.record(record)
        assertEquals(record, vault.lastOperation())
        assertTrue(vault.canUndo())
        val text = File(vault.directory, SettingsBackupVault.LAST_OPERATION).readText()
        assertTrue(text, text.startsWith("{\n  \"operation\": \"import\",\n  \"time\": "))
        // A record that is not readable is no record.
        listOf("", "[]", "{\"operation\": \"merge\", \"time\": 1, \"backup\": \"auto-import-20261021-100000.zip\", \"categories\": []}",
            "{\"operation\": \"import\", \"time\": 1, \"backup\": \"../x.zip\", \"categories\": []}",
            "{\"operation\": \"import\", \"time\": 1, \"backup\": \"auto-import-20261021-100000.zip\", \"categories\": [\"General\"]}").forEach {
            File(vault.directory, SettingsBackupVault.LAST_OPERATION).writeText(it)
            assertNull(it, vault.lastOperation())
        }
        // A record whose backup has been pruned cannot be undone.
        vault.record(record.copy(backup = "auto-import-20200101-000000.zip"))
        assertFalse(vault.canUndo())
        assertEquals(
            SettingsArchiveException.Reason.MISSING_FILE,
            assertThrows(SettingsArchiveException::class.java) { vault.undoPlan(ImportEnvironment()) }.reason,
        )
        vault.clearLastOperation()
        assertNull(vault.lastOperation())
        assertNull(vault.undoPlan(ImportEnvironment()))
    }

    @Test
    fun anUndoTouchesTheRecordedCategoriesOnly() {
        val timeVisible = ConsoleKeys.LOG_ACTIVITY_TIME_VISIBLE
        store.edit {
            put(AppearanceKeys.NIGHT_MODE_ENABLED.name, false)
            put(timeVisible.name, true)
        }
        val vault = vault()
        val backup = vault.backup(Operation.IMPORT, everything(), host, device)
        // The import changed appearance; console changed afterwards, by hand.
        store.edit {
            put(AppearanceKeys.NIGHT_MODE_ENABLED.name, true)
            put(AppearanceKeys.THEME_COLOR_PRIMARY.name, 9)
            put(timeVisible.name, false)
        }
        vault.record(LastOperation(Operation.IMPORT, now, backup.name, listOf("appearance"), listOf("data_color_library")))
        val undo = vault.undoPlan(ImportEnvironment())!!
        assertEquals(listOf("appearance"), undo.plan.categories)
        assertEquals(listOf(AppearanceKeys.NIGHT_MODE_ENABLED.name to false), undo.plan.puts.map { it.name to it.value })
        assertEquals(listOf(AppearanceKeys.THEME_COLOR_PRIMARY.name), undo.plan.removes.map { it.name })
        assertTrue((undo.plan.puts + undo.plan.removes.map { ImportPlan.Put(it.category, it.store, it.name, 0, it.effect) }).none { it.name == timeVisible.name })
        assertEquals(listOf("data_color_library"), undo.dataNotUndone)
        assertEquals(Operation.IMPORT, undo.operation.operation)
    }

    @Test
    fun anUndoWritesDeploymentKeysWithoutAskingAgain() {
        store.edit { put(ExplorerKeys.WORKING_DIRECTORY.name, "Scripts/Old") }
        val vault = vault()
        val backup = vault.backup(Operation.RESET, everything(), host, device)
        store.edit { remove(ExplorerKeys.WORKING_DIRECTORY.name) }
        vault.record(LastOperation(Operation.RESET, now, backup.name, listOf("explorer", "future_category")))
        // The directory does not exist (any more): the undo still writes the key, with no deployment item.
        val plan = vault.undoPlan(ImportEnvironment())!!.plan
        assertEquals(listOf("explorer"), plan.categories)
        assertEquals(listOf(ExplorerKeys.WORKING_DIRECTORY.name to "Scripts/Old"), plan.puts.map { it.name to it.value })
        assertEquals(emptyList<ImportPlan.Deployment>(), plan.deployments)
    }

    @Test
    fun anImportBacksUpItsDataCategoriesAndRecordsTheEntriesItAdded() {
        val vault = vault()
        val shortcuts = ShortcutDataCodec.encode(ShortcutBackupState(listOf(ShortcutBackupEntry("copy-1", "A", "Script A", "script", "/sdcard/scripts/a.js", icon = null))), now)
        val backup = vault.backup(Operation.IMPORT, everything(), host, device, listOf(shortcuts))
        val reader = SettingsArchiveReader({ backup.file.inputStream() }, key = KEY)
        val entry = reader.manifest().data.single()
        assertEquals("data_shortcuts" to 1, entry.id to entry.entries)
        assertEquals(shortcuts.bytes.toList(), reader.data(entry.file).toList())

        val added = mapOf("data_shortcuts" to listOf("copy-2"), "data_color_library" to listOf("12", "13"))
        val record = LastOperation(Operation.IMPORT, now, backup.name, listOf("appearance"), listOf("data_shortcuts", "data_color_library"), added)
        vault.record(record)
        assertEquals(record, vault.lastOperation())
        val undo = vault.undoPlan(ImportEnvironment())!!
        assertEquals(emptyList<String>(), undo.dataNotUndone)
        assertEquals(added, undo.operation.added)
        // A category without its added entries is not undone; an empty list is known, nothing was added.
        assertEquals(listOf("data_color_library"), record.copy(added = mapOf("data_shortcuts" to emptyList())).dataNotUndone)

        // A record written before P10.3 has no added entries: its data categories are not undone.
        val file = File(vault.directory, SettingsBackupVault.LAST_OPERATION)
        val old = "{\"operation\": \"import\", \"time\": 1, \"backup\": \"${backup.name}\", \"categories\": [\"appearance\"], \"data\": [\"data_shortcuts\"]}"
        file.writeText(old)
        assertNull(vault.lastOperation()!!.added)
        assertEquals(listOf("data_shortcuts"), vault.undoPlan(ImportEnvironment())!!.dataNotUndone)
        // Added entries of a category the record does not hold, or of the wrong shape, make the record unreadable.
        listOf("{\"data_color_library\": []}", "{\"data_shortcuts\": \"copy-1\"}", "{\"data_shortcuts\": [1]}", "[]").forEach {
            file.writeText(old.dropLast(1) + ", \"added\": $it}")
            assertNull(it, vault.lastOperation())
        }
    }

    @Test
    fun anImportBacksUpThePluginsAndUndoHandsBackTheRecordedOnes() {
        // P16.4 (D30, T9): the backup before an import holds the plugins, the sensitive one sealed like the credentials.
        val vault = vault()
        val plugins = listOf(
            SettingsArchiveWriter.PluginFile(SAMPLE, 2, pluginDocument(SAMPLE)),
            SettingsArchiveWriter.PluginFile(SECRET, 1, pluginDocument(SECRET), sensitive = true),
            SettingsArchiveWriter.PluginFile(OTHER, 1, pluginDocument(OTHER)),
        )
        val backup = vault.backup(Operation.IMPORT, everything(), host, device, plugins = plugins)
        assertEquals(emptyList<String>(), backup.omittedPlugins)
        val manifest = SettingsArchiveReader({ backup.file.inputStream() }, key = KEY).manifest()
        assertEquals(listOf(PluginEntry(SAMPLE, 2), PluginEntry(SECRET, 1, sensitive = true), PluginEntry(OTHER, 1)), manifest.plugins)
        val stranger = SettingsArchiveReader({ backup.file.inputStream() })
        assertFalse(stranger.isPluginLocked(SAMPLE))
        assertTrue(stranger.isPluginLocked(SECRET))

        // Only the plugins the import changed are recorded and handed back; a plugin without a provider is skipped.
        val record = LastOperation(Operation.IMPORT, now, backup.name, listOf("appearance"), plugins = listOf(SAMPLE, SECRET, ABSENT))
        vault.record(record)
        assertEquals(record, vault.lastOperation())
        val providers = listOf(SAMPLE, OTHER).map(::provider)
        val undo = vault.undoPlan(ImportEnvironment(installedPlugins = setOf(SAMPLE, SECRET, OTHER)), providers = providers)!!
        assertEquals(listOf(SAMPLE), undo.plan.plugins)
        assertEquals(mapOf(SAMPLE to pluginDocument(SAMPLE)), undo.pluginDocuments)
        assertEquals(
            listOf(ImportPlan.Skip(ImportPlan.PLUGINS, SECRET, null, ImportPlan.SkipReason.TARGET_MISSING, "no settings provider")),
            undo.plan.skips.filter { it.category == ImportPlan.PLUGINS },
        )
        // With its provider the sealed plugin is handed back too, opened with the device key.
        val all = vault.undoPlan(ImportEnvironment(installedPlugins = setOf(SAMPLE, SECRET)), providers = listOf(SAMPLE, SECRET).map(::provider))!!
        assertEquals(mapOf(SAMPLE to pluginDocument(SAMPLE), SECRET to pluginDocument(SECRET)), all.pluginDocuments)
        // A record without plugins hands none back, whatever the backup holds.
        vault.record(record.copy(plugins = emptyList()))
        assertEquals(emptyMap<String, String>(), vault.undoPlan(ImportEnvironment(installedPlugins = setOf(SAMPLE)), providers = providers)!!.pluginDocuments)
    }

    @Test
    fun theLastOperationListsItsPluginsOnlyWhenItHasAny() {
        val vault = vault()
        val backup = vault.backup(Operation.IMPORT, everything(), host, device)
        val file = File(vault.directory, SettingsBackupVault.LAST_OPERATION)
        vault.record(LastOperation(Operation.IMPORT, 1, backup.name, listOf("appearance")))
        assertFalse((SettingsJson.parse(file.readText()) as Map<*, *>).containsKey("plugins"))
        val record = LastOperation(Operation.IMPORT, 1, backup.name, listOf("appearance"), plugins = listOf(SAMPLE, OTHER))
        vault.record(record)
        assertEquals(listOf(SAMPLE, OTHER), (SettingsJson.parse(file.readText()) as Map<*, *>)["plugins"])
        assertEquals(record, vault.lastOperation())
        // A plugins field of the wrong shape, or with an entry that is no package name, makes the record unreadable.
        val base = "{\"operation\": \"import\", \"time\": 1, \"backup\": \"${backup.name}\", \"categories\": [\"appearance\"]"
        listOf("\"$SAMPLE\"", "[1]", "[\"$SAMPLE\", \"not a package\"]", "{}").forEach {
            file.writeText("$base, \"plugins\": $it}")
            assertNull(it, vault.lastOperation())
        }
        file.writeText("$base, \"plugins\": []}")
        assertEquals(emptyList<String>(), vault.lastOperation()!!.plugins)
    }

    @Test
    fun withoutTheDeviceKeyTheSensitivePluginsAreLeftOut() {
        // Like the credentials (appendix C Q39 / Q63): the backup omits them and says so.
        val vault = SettingsBackupVault(File(folder.root, "no-key"), { now }, ZONE)
        val backup = vault.backup(
            Operation.IMPORT, everything(), host, device,
            plugins = listOf(SettingsArchiveWriter.PluginFile(SAMPLE, 1, pluginDocument(SAMPLE)), SettingsArchiveWriter.PluginFile(SECRET, 1, pluginDocument(SECRET), sensitive = true)),
        )
        assertEquals(listOf(SECRET), backup.omittedPlugins)
        assertEquals(listOf(PluginEntry(SAMPLE, 1)), SettingsArchiveReader({ backup.file.inputStream() }).manifest().plugins)
    }

    private fun provider(packageName: String) = object : PluginSettingsProvider {
        override val packageName = packageName
        override fun exportSettings() = PluginSettingsProvider.Exported(pluginDocument(packageName), 1)
        override fun importSettings(text: String) = PluginSettingsProvider.Imported(1, 0)
    }

    private companion object {
        const val SAMPLE = "org.autojs.plugin.sample"
        const val SECRET = "org.autojs.plugin.secret"
        const val OTHER = "org.autojs.plugin.other"
        const val ABSENT = "org.autojs.plugin.absent"

        fun pluginDocument(packageName: String) =
            "{\"format\":\"autojs6-plugin-settings\",\"formatVersion\":1,\"packageName\":\"$packageName\",\"settings\":{}}"

        const val HOUR = 3_600_000L
        val ZONE: ZoneId = ZoneId.of("+08:00")
        val KEY = SettingsDeviceKey.ofBytes(ByteArray(32) { (it * 7).toByte() })
    }
}
