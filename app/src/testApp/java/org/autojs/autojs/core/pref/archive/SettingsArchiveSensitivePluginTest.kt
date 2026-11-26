package org.autojs.autojs.core.pref.archive

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsArchiveException.Reason
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest.PluginEntry
import org.autojs.autojs.core.pref.archive.SettingsSealedFile.Access
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * docs/settings/ROADMAP.md P16.2 (D25 / T24): the settings file of a sensitive plugin, sealed like the `credentials`
 * category file: the manifest's `plugins[].sensitive` (false when an older manifest has none), the plain and the sealed
 * plugin file written and read back, another device without and with the password, an altered envelope, and the import
 * plan of an archive with a sealed plugin file and no provider (the plugin directory is still `TARGET_MISSING` as a
 * whole, as a 6.8.0 host plans it, and nothing throws).
 *
 * zh-CN: ROADMAP P16.2 (D25 / T24): 敏感插件的设置文件, 与 `credentials` 分类文件一样加密: manifest 的 `plugins[].sensitive` (旧
 * manifest 没有时为 false), 明文与加密插件文件的写读往返, 其他设备不带与带口令的读取, 被改动的信封, 以及含加密插件文件而没有提供方
 * 时的导入计划 (插件目录仍整体计为 `TARGET_MISSING`, 与 6.8.0 宿主的计划相同, 且不抛错).
 */
class SettingsArchiveSensitivePluginTest : DomainKeysTestBase() {

    private val key = SettingsDeviceKey.fromAndroidId("0123456789abcdef")

    private val otherKey = SettingsDeviceKey.fromAndroidId("fedcba9876543210")

    /** The fewest iterations a reader accepts, so that the tests stay fast. */
    private val password = SettingsPassword.of("correct horse", SettingsPassword.MIN_ITERATIONS)!!

    private val wrongPassword = SettingsPassword.of("correct hearse", SettingsPassword.MIN_ITERATIONS)!!

    private val host = SettingsArchiveManifest.Host("org.autojs.autojs6", 5935, "6.8.1")

    private val device = SettingsArchiveManifest.Device("22120RN86C", 33)

    private val secret = """{"format":"autojs6-plugin-settings","formatVersion":1,"packageName":"$SECRET","entries":2,"settings":{"port":8765,"pairingKey":"k-0123456789"}}"""

    private val plain = """{"format":"autojs6-plugin-settings","formatVersion":1,"packageName":"$PLAIN","entries":1,"settings":{"speed":1.5}}"""

    private val snapshot = SettingsSnapshot(
        listOf(
            SettingsSnapshot.Category("appearance", linkedMapOf("default" to linkedMapOf("a" to TypedValue("int", 1)))),
            SettingsSnapshot.Category("credentials", linkedMapOf("github_auth" to linkedMapOf("token" to TypedValue("string", "ghp_secret")))),
        ),
    )

    private val plugins = listOf(
        SettingsArchiveWriter.PluginFile(SECRET, 2, secret, sensitive = true),
        SettingsArchiveWriter.PluginFile(PLAIN, 1, plain),
    )

    private fun archive(password: SettingsPassword? = null, key: SettingsDeviceKey? = this.key, plugins: List<SettingsArchiveWriter.PluginFile> = this.plugins) =
        ByteArrayOutputStream().also { SettingsArchiveWriter.write(it, snapshot, "t", host, device, key = key, plugins = plugins, password = password) }.toByteArray()

    private fun reader(zip: ByteArray, key: SettingsDeviceKey?, password: SettingsPassword? = null) =
        SettingsArchiveReader({ ByteArrayInputStream(zip) }, key = key, password = password)

    private fun entries(zip: ByteArray): Map<String, String> = LinkedHashMap<String, String>().apply {
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                put(entry.name, input.readBytes().toString(Charsets.UTF_8))
            }
        }
    }

    private fun rezip(files: Map<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun reasonOf(block: () -> Unit): Reason = assertThrows(SettingsArchiveException::class.java) { block() }.reason

    @Test
    fun plainAndSealedPluginFilesReadBackWhatWasWritten() {
        val zip = archive()
        val files = entries(zip)
        assertEquals(
            listOf("manifest.json", "categories/appearance.json", "categories/credentials.json", "plugins/$SECRET/settings.json", "plugins/$PLAIN/settings.json"),
            files.keys.toList(),
        )
        // The sensitive plugin file is an envelope named by the package name, with nothing of the document in sight.
        val sealed = SettingsJson.parse(files.getValue("plugins/$SECRET/settings.json")) as Map<*, *>
        assertTrue(SettingsSealedFile.isSealed(sealed))
        assertEquals(listOf("id", "sealed"), sealed.keys.toList())
        assertEquals(SECRET, sealed["id"])
        assertFalse(files.getValue("plugins/$SECRET/settings.json").let { it.contains("pairingKey") || it.contains("k-0123456789") || it.contains("8765") })
        assertEquals(listOf("device"), ((sealed["sealed"] as Map<*, *>)["slots"] as List<*>).map { (it as Map<*, *>)["kind"] })
        // The plain one is written as it is.
        assertEquals(plain, files.getValue("plugins/$PLAIN/settings.json"))

        val here = reader(zip, key)
        val manifest = here.manifest()
        assertEquals(listOf(PluginEntry(SECRET, 2, true), PluginEntry(PLAIN, 1, false)), manifest.plugins)
        val root = SettingsJson.parse(files.getValue("manifest.json")) as Map<*, *>
        assertEquals(
            listOf(mapOf("id" to SECRET, "entries" to 2, "sensitive" to true), mapOf("id" to PLAIN, "entries" to 1, "sensitive" to false)),
            root["plugins"],
        )
        assertEquals(manifest, SettingsArchiveManifest.fromText(manifest.toText()))
        assertEquals(secret, here.plugin(SECRET))
        assertEquals(plain, here.plugin(PLAIN))
        assertEquals(Access.DEVICE, here.pluginAccess(SECRET))
        assertEquals(Access.PLAIN, here.pluginAccess(PLAIN))
        assertFalse(here.isPluginLocked(SECRET))
        assertFalse(here.isPluginLocked(PLAIN))
        // The categories are as before.
        assertEquals(snapshot.categories, snapshot.categories.map { here.category(it.id).category })

        // A plugin file that is not JSON is not an envelope: it is given as it is, and its provider refuses it.
        val odd = archive(plugins = listOf(SettingsArchiveWriter.PluginFile(PLAIN, 1, "not json")))
        assertEquals("not json", reader(odd, key).plugin(PLAIN))
        assertEquals(Access.PLAIN, reader(odd, null).pluginAccess(PLAIN))
        assertEquals(Reason.MISSING_FILE, reasonOf { reader(odd, key).pluginAccess(SECRET) })
    }

    @Test
    fun aSealedPluginFileNeedsTheDeviceKey() {
        val out = ByteArrayOutputStream()
        assertThrows(IllegalArgumentException::class.java) {
            SettingsArchiveWriter.write(out, SettingsSnapshot(emptyList()), "t", host, device, plugins = plugins)
        }
        // Refused before anything is written; the plain plugin files alone need no key.
        assertEquals(0, out.size())
        val plainOnly = ByteArrayOutputStream().also {
            SettingsArchiveWriter.write(it, SettingsSnapshot(emptyList()), "t", host, device, plugins = listOf(plugins[1]))
        }.toByteArray()
        assertEquals(plain, reader(plainOnly, null).plugin(PLAIN))
        assertEquals(listOf(PluginEntry(PLAIN, 1)), reader(plainOnly, null).manifest().plugins)
    }

    @Test
    fun anotherDeviceWithoutThePasswordFindsThePluginLockedLikeTheCredentials() {
        val zip = archive()
        listOf(reader(zip, otherKey), reader(zip, null), reader(zip, otherKey, password)).forEach { there ->
            assertEquals(Access.LOCKED, there.access("credentials"))
            assertEquals(Access.LOCKED, there.pluginAccess(SECRET))
            assertTrue(there.isLocked("credentials"))
            assertTrue(there.isPluginLocked(SECRET))
            assertEquals(Reason.LOCKED, reasonOf { there.category("credentials") })
            assertEquals(Reason.LOCKED, reasonOf { there.plugin(SECRET) })
            assertFalse(there.checkPassword("credentials", password))
            assertFalse(there.checkPluginPassword(SECRET, password))
            // The plain plugin and the other categories read as on the device of the export.
            assertEquals(plain, there.plugin(PLAIN))
            assertFalse(there.isPluginLocked(PLAIN))
            assertEquals(snapshot.categories[0], there.category("appearance").category)
            // The manifest is read alike, sensitive flag and all.
            assertEquals(listOf(PluginEntry(SECRET, 2, true), PluginEntry(PLAIN, 1, false)), there.manifest().plugins)
        }
    }

    @Test
    fun anotherDeviceOpensThePluginWithThePasswordLikeTheCredentials() {
        val zip = archive(password)
        val sealed = SettingsJson.parse(entries(zip).getValue("plugins/$SECRET/settings.json")) as Map<*, *>
        assertEquals(listOf("device", "password"), ((sealed["sealed"] as Map<*, *>)["slots"] as List<*>).map { (it as Map<*, *>)["kind"] })

        // This device reads it without the password.
        assertEquals(secret, reader(zip, key).plugin(SECRET))
        assertEquals(Access.DEVICE, reader(zip, key).pluginAccess(SECRET))

        // Another device is asked for the password; a wrong one is told apart and leaves the plugin locked.
        val there = reader(zip, otherKey)
        assertEquals(Access.PASSWORD, there.access("credentials"))
        assertEquals(Access.PASSWORD, there.pluginAccess(SECRET))
        assertTrue(there.isPluginLocked(SECRET))
        assertEquals(Reason.LOCKED, reasonOf { there.plugin(SECRET) })
        assertFalse(there.checkPluginPassword(SECRET, wrongPassword))
        assertFalse(there.checkPluginPassword(PLAIN, password))
        assertTrue(there.checkPluginPassword(SECRET, password))
        val unlocked = there.withPassword(password)
        assertFalse(unlocked.isPluginLocked(SECRET))
        assertEquals(secret, unlocked.plugin(SECRET))
        assertEquals(snapshot.categories[1], unlocked.category("credentials").category)
        assertEquals(Reason.LOCKED, reasonOf { there.withPassword(wrongPassword).plugin(SECRET) })
    }

    @Test
    fun thePasswordSlotsOfOneExportShareOneSaltAndOlderArchivesStillOpen() {
        // Appendix C Q69: the credentials and the sensitive plugin of one export share the salt, so the export derives
        // the slot key once; the content keys, nonces and associated data still differ per file.
        val writing = SettingsPassword.of("correct horse", SettingsPassword.MIN_ITERATIONS)!!
        val zip = archive(writing)
        assertEquals(1, writing.derivedKeys)
        val files = entries(zip)
        fun passwordSlot(name: String) = ((SettingsJson.parse(files.getValue(name)) as Map<*, *>)["sealed"] as Map<*, *>)
            .let { sealed -> sealed to ((sealed["slots"] as List<*>).single { (it as Map<*, *>)["kind"] == "password" } as Map<*, *>) }
        val (credentials, credentialsSlot) = passwordSlot("categories/credentials.json")
        val (plugin, pluginSlot) = passwordSlot("plugins/$SECRET/settings.json")
        assertEquals(credentialsSlot["salt"], pluginSlot["salt"])
        assertFalse(credentialsSlot["nonce"] == pluginSlot["nonce"] || credentialsSlot["key"] == pluginSlot["key"] || credentials["nonce"] == plugin["nonce"])
        // Another export draws another salt.
        val (_, again) = entries(archive(writing)).let { other ->
            ((SettingsJson.parse(other.getValue("categories/credentials.json")) as Map<*, *>)["sealed"] as Map<*, *>).let { it to (it["slots"] as List<*>)[1] as Map<*, *> }
        }
        assertFalse(again["salt"] == credentialsSlot["salt"])

        // Another device checks and reads both files with one derivation.
        val reading = SettingsPassword.of("correct horse", SettingsPassword.MIN_ITERATIONS)!!
        val there = reader(zip, otherKey)
        assertTrue(there.checkPassword("credentials", reading))
        assertTrue(there.checkPluginPassword(SECRET, reading))
        val unlocked = there.withPassword(reading)
        assertEquals(secret, unlocked.plugin(SECRET))
        assertEquals(snapshot.categories[1], unlocked.category("credentials").category)
        assertEquals(1, reading.derivedKeys)

        // An archive written before Q69 (a salt per file) opens as before, deriving once per file.
        val older = rezip(
            files + mapOf(
                "categories/credentials.json" to SettingsSealedFile.seal("credentials", SettingsSnapshotCodec.categoryText(snapshot.categories[1]), key, writing),
                "plugins/$SECRET/settings.json" to SettingsSealedFile.seal(SECRET, secret, key, writing),
            ),
        )
        val late = SettingsPassword.of("correct horse", SettingsPassword.MIN_ITERATIONS)!!
        val olderThere = reader(older, otherKey).withPassword(late)
        assertEquals(secret, olderThere.plugin(SECRET))
        assertEquals(snapshot.categories[1], olderThere.category("credentials").category)
        assertEquals(2, late.derivedKeys)
        assertThrows(IllegalArgumentException::class.java) { SettingsSealedFile.seal(SECRET, secret, key, writing, ByteArray(8)) }
    }

    @Test
    fun anAlteredSealedPluginFileIsInvalid() {
        val files = entries(archive())
        val name = "plugins/$SECRET/settings.json"
        val envelope = SettingsJson.parse(files.getValue(name)) as Map<*, *>

        fun withFile(text: String) = reader(rezip(files + (name to text)), key)

        // The data altered.
        val sealed = LinkedHashMap<Any?, Any?>(envelope["sealed"] as Map<*, *>)
        val data = sealed["data"] as String
        sealed["data"] = (if (data[0] == 'A') "B" else "A") + data.substring(1)
        assertEquals(Reason.INVALID_FILE, reasonOf { withFile(SettingsJson.stringify(linkedMapOf("id" to SECRET, "sealed" to sealed))).plugin(SECRET) })
        // An envelope that names another plugin, or the credentials envelope put in its place, does not pass for it.
        val renamed = LinkedHashMap<Any?, Any?>(envelope).also { it["id"] = PLAIN }
        assertEquals(Reason.INVALID_FILE, reasonOf { withFile(SettingsJson.stringify(renamed)).plugin(SECRET) })
        assertEquals(Reason.INVALID_FILE, reasonOf { withFile(files.getValue("categories/credentials.json")).plugin(SECRET) })
        // The envelope of one plugin moved to the directory of another: the associated data differs.
        val moved = reader(rezip(files + ("plugins/$PLAIN/settings.json" to SettingsJson.stringify(renamed))), key)
        assertEquals(Reason.INVALID_FILE, reasonOf { moved.plugin(PLAIN) })
        // A sealing version this host does not know.
        val newer = LinkedHashMap<Any?, Any?>(envelope["sealed"] as Map<*, *>).also { it["version"] = 2 }
        assertEquals(Reason.INVALID_FILE, reasonOf { withFile(SettingsJson.stringify(linkedMapOf("id" to SECRET, "sealed" to newer))).plugin(SECRET) })
    }

    @Test
    fun anOlderManifestHasNoSensitivePlugins() {
        val valid = SettingsJson.parse(SettingsArchiveManifest("t", host, device, emptyList()).toText()) as Map<*, *>
        fun manifestOf(plugins: Any?) = SettingsJson.stringify(LinkedHashMap<Any?, Any?>(valid).also { it["plugins"] = plugins })

        // Written by P13.1 to P16.1 (and by the 6.8.0 host): no sensitive field, which reads as false.
        assertEquals(listOf(PluginEntry(SECRET, 2, false)), SettingsArchiveManifest.fromText(manifestOf(listOf(mapOf("id" to SECRET, "entries" to 2)))).plugins)
        assertEquals(listOf(PluginEntry(SECRET, 2, false)), SettingsArchiveManifest.fromText(manifestOf(listOf(mapOf("id" to SECRET, "entries" to 2, "sensitive" to null)))).plugins)
        assertEquals(PluginEntry(SECRET, 2), PluginEntry(SECRET, 2, false))
        // Unknown fields of an entry are ignored, as the 6.8.0 host ignores sensitive.
        assertEquals(
            listOf(PluginEntry(SECRET, 2, true)),
            SettingsArchiveManifest.fromText(manifestOf(listOf(mapOf("id" to SECRET, "entries" to 2, "sensitive" to true, "future" to 1)))).plugins,
        )
        // A sensitive field that is not a boolean is refused like any malformed field.
        listOf<Any>("true", 1, emptyMap<String, Any>()).forEach { value ->
            val text = manifestOf(listOf(mapOf("id" to SECRET, "entries" to 2, "sensitive" to value)))
            assertEquals(text, Reason.INVALID_MANIFEST, assertThrows(SettingsArchiveException::class.java) { SettingsArchiveManifest.fromText(text) }.reason)
        }
    }

    @Test
    fun withoutAProviderASealedPluginDirectoryIsStillTargetMissingAsAWhole() {
        val zip = archive()
        listOf(reader(zip, key), reader(zip, otherKey), reader(zip, null)).forEach { reader ->
            val manifest = reader.manifest()
            // The plan reads the manifest only: the sealed file, locked or not, is not opened, and nothing throws.
            val plan = SettingsImportPlanner.plan(
                reader.categories(listOf("appearance"), manifest), listOf("appearance"), ImportEnvironment(installedPlugins = setOf(SECRET)),
                plugins = manifest.plugins, providers = emptyList(),
            )
            assertEquals(emptyList<String>(), plan.plugins)
            assertEquals(
                listOf(
                    ImportPlan.Skip(ImportPlan.PLUGINS, SECRET, null, SkipReason.TARGET_MISSING, "no settings provider"),
                    ImportPlan.Skip(ImportPlan.PLUGINS, PLAIN, null, SkipReason.TARGET_MISSING, "not installed"),
                ),
                plan.skips.filter { it.category == ImportPlan.PLUGINS },
            )
            assertEquals(2, plan.skipCounts[SkipReason.TARGET_MISSING])
            assertEquals(listOf("appearance"), plan.categories)
        }
        // The plan of a 6.8.0 host: its manifest reader keeps id and entries only (git show v6.8.0, SettingsArchiveManifest.fromJson).
        val old = reader(zip, null).manifest().plugins.map { PluginEntry(it.id, it.entries) }
        val plan = SettingsImportPlanner.plan(emptyList(), emptyList(), ImportEnvironment(), plugins = old, providers = emptyList())
        assertEquals(listOf(SkipReason.TARGET_MISSING, SkipReason.TARGET_MISSING), plan.skips.map { it.reason })
    }

    /**
     * Writes the sample archive that `tools/settings/archive_inspect.py` is checked against (P16.2): a sensitive plugin
     * sealed with a device and a password slot, a plain plugin and the credentials, as `build/tmp/settings-samples/`
     * `sensitive-plugin.zip` of the module (a build output, not kept).
     * zh-CN: 写出供 `tools/settings/archive_inspect.py` 核对的样例归档 (P16.2): 带设备槽与口令槽的敏感插件, 明文插件与凭据, 位于模块的
     * `build/tmp/settings-samples/sensitive-plugin.zip` (构建产物, 不保留).
     */
    @Test
    fun writesTheSampleForArchiveInspect() {
        val zip = archive(password)
        val file = java.io.File("build/tmp/settings-samples/sensitive-plugin.zip")
        file.parentFile.mkdirs()
        file.writeBytes(zip)
        assertEquals(listOf(PluginEntry(SECRET, 2, true), PluginEntry(PLAIN, 1, false)), reader(file.readBytes(), key).manifest().plugins)
    }

    companion object {

        private const val SECRET = "org.autojs.autojs6.plugin.mcp.server"

        private const val PLAIN = "org.autojs.plugin.three.macaw.speech"
    }
}
