package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackManifest.Blob
import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.CompanionPackManifest.Warning
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.OFFICIAL
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.autojs.autojs.core.pref.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/companion/ROADMAP.md P1.1: `pack.json` ([CompanionPackManifest]) through `SettingsJson` (T2): every required
 * field missing, wrong types, duplicate keys, unknown fields ignored, the warning of a higher `formatVersion`, the
 * values the format refuses, and the text byte for byte as the example of docs/companion/pack-format-v1.md.
 *
 * zh-CN: ROADMAP P1.1: 经 `SettingsJson` 编解码 `pack.json` (T2): 每个必填字段缺失, 类型错误, 重复键, 忽略未知字段, 更高
 * `formatVersion` 的警告, 格式拒绝的值, 以及与 pack-format-v1.md 示例逐字节一致的文本.
 */
class CompanionPackManifestTest {

    private val text = standardPack().manifest.toText()

    @Test
    fun encodesTheExampleOfTheFormatDocument() {
        // A checkout with core.autocrlf=true has the document with CRLF line ends; the example is compared with LF ones.
        val doc = repoFile("docs/companion/pack-format-v1.md").readText(Charsets.UTF_8).replace("\r\n", "\n")
        val section = doc.substring(doc.indexOf("### 3.1"))
        val start = section.indexOf("```json\n") + "```json\n".length
        val example = section.substring(start, section.indexOf("\n```", start))
        assertEquals(example, exampleManifest().toText())
        // The example also decodes to the same manifest.
        assertEquals(exampleManifest(), CompanionPackManifest.fromText(example))
    }

    @Test
    fun roundTrips() {
        val manifest = standardPack().manifest
        assertEquals(manifest, CompanionPackManifest.fromText(manifest.toText()))
        val minimal = CompanionPackManifest(
            "2026-11-14T21:00:00Z", "", CompanionPackManifest.Host(HOST, 1, "6.8.1"), CompanionPackManifest.Device("m", 24, emptyList()), emptyList(),
        )
        assertEquals(minimal, CompanionPackManifest.fromText(minimal.toText()))
        assertTrue(minimal.toText().contains("\"settings\": null"))
    }

    @Test
    fun everyRequiredFieldMissingIsRefused() {
        val required = listOf(
            "format", "formatVersion", "createdAt", "host", "device", "plugins",
            "host.packageName", "host.versionCode", "host.versionName",
            "host.apk.file", "host.apk.sha256", "host.apk.sizeBytes",
            "device.model", "device.sdk", "device.abis",
            "plugins[1].packageName", "plugins[1].title", "plugins[1].versionCode", "plugins[1].versionName",
            "plugins[1].apk.file", "plugins[1].apk.sha256", "plugins[1].apk.sizeBytes",
            "settings.file", "settings.sha256", "settings.sizeBytes", "settings.categories", "settings.plugins", "settings.sealed", "settings.passwordSlot",
            "permissions.entries",
            "files.entries", "files.entries[0].path", "files.entries[0].sizeBytes", "files.entries[0].sha256",
        )
        required.forEach { path ->
            val e = failure { it.deleteAt(path) }
            assertEquals(path, Reason.INVALID_MANIFEST, e.reason)
            assertTrue("$path: ${e.message}", e.message!!.contains("$path is missing"))
            // null counts as missing.
            assertTrue(path, failure { it.setAt(path, null) }.message!!.contains("$path is missing"))
        }
    }

    @Test
    fun optionalFieldsHaveDefaults() {
        val optional = listOf(
            "name", "host.abis", "host.signerSha256", "host.apk", "plugins[1].abis", "plugins[1].minSdk", "plugins[1].requiresHostVersion",
            "plugins[1].signerSha256", "plugins[1].apk", "settings", "permissions", "permissions.accessibilityService", "files", "files.policyHint",
        )
        optional.forEach { path -> decode { it.deleteAt(path) } }
        val m = decode { json ->
            listOf("name", "host.abis", "plugins[1].apk", "plugins[1].abis", "permissions.accessibilityService", "files.policyHint").forEach { json.deleteAt(it) }
        }
        assertEquals("", m.name)
        assertEquals(emptyList<String>(), m.host.abis)
        assertEquals(null, m.plugins[1].apk)
        assertEquals(emptyList<String>(), m.plugins[1].abis)
        assertFalse(m.permissions!!.accessibilityService)
        assertEquals(FilePolicy.SKIP, m.files!!.policyHint)
        // A hint the version does not know reads as skip.
        assertEquals(FilePolicy.SKIP, decode { it.setAt("files.policyHint", "ask") }.files!!.policyHint)
        assertEquals(FilePolicy.OVERWRITE, decode { it.setAt("files.policyHint", "overwrite") }.files!!.policyHint)
    }

    @Test
    fun wrongTypesAreRefused() {
        val cases = listOf(
            "formatVersion" to "1",
            "formatVersion" to 1.0,
            "createdAt" to 20261114,
            "name" to 5,
            "host" to "org.autojs.autojs6",
            "host.versionCode" to "6641",
            "host.versionCode" to 6641.5,
            "host.abis" to "arm64-v8a",
            "host.apk" to "host/a.apk",
            "device.sdk" to true,
            "device.abis[0]" to 64,
            "plugins" to mapOf("a" to 1),
            "plugins[1]" to "ace",
            "plugins[1].versionCode" to "393",
            "plugins[1].versionCode" to 393.0,
            "plugins[1].minSdk" to "24",
            "plugins[1].signerSha256" to OFFICIAL,
            "settings.sealed" to "yes",
            "settings.categories" to 2.5,
            "permissions.entries" to mapOf<String, Any>(),
            "permissions.accessibilityService" to 1,
            "files.entries[0]" to listOf("x"),
            "files.entries[0].sizeBytes" to "10",
        )
        cases.forEach { (path, value) ->
            val e = failure { it.setAt(path, value) }
            assertEquals("$path = $value", Reason.INVALID_MANIFEST, e.reason)
            assertTrue("$path: ${e.message}", e.message!!.contains("$path is ") && e.message!!.contains("expected"))
        }
        assertEquals(Reason.INVALID_MANIFEST, reason("[]"))
        assertEquals(Reason.INVALID_MANIFEST, reason("\"pack\""))
    }

    @Test
    fun duplicateKeysAndMalformedTextAreRefused() {
        val duplicate = text.replaceFirst("\"name\": \"standard\",", "\"name\": \"standard\",\n  \"name\": \"again\",")
        val e = assertFailure { CompanionPackManifest.fromText(duplicate) }
        assertEquals(Reason.INVALID_MANIFEST, e.reason)
        assertTrue(e.message, e.message!!.contains("Duplicate key \"name\""))
        // A duplicate key inside a plugin as well.
        assertEquals(Reason.INVALID_MANIFEST, reason(text.replaceFirst("\"title\": \"Ace Editor\",", "\"title\": \"Ace Editor\",\n      \"title\": \"Ace\",")))
        assertEquals(Reason.INVALID_MANIFEST, reason(text.dropLast(1)))
        assertEquals(Reason.INVALID_MANIFEST, reason(text + "x"))
        assertEquals(Reason.INVALID_MANIFEST, reason(text.replace("\"format\"", "format")))
        assertEquals(Reason.INVALID_MANIFEST, reason(""))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val m = decode { json ->
            json["comment"] = "from a newer exporter"
            json.at("host")["channel"] = "github"
            json.at("plugins[1]")["category"] = mapOf("id" to "editor")
            json.at("plugins[1].apk")["compressedSize"] = 1
            json.at("settings")["note"] = null
            json.at("files.entries[0]")["mode"] = 420
            json.at("files")["totalBytes"] = 99
        }
        assertEquals(standardPack().manifest, m)
    }

    @Test
    fun aHigherFormatVersionAndAnotherHostWarn() {
        val newer = decode { it["formatVersion"] = 2 }
        assertEquals(2, newer.formatVersion)
        assertTrue(newer.isNewerFormat)
        assertEquals(setOf(Warning.NEWER_FORMAT), newer.warnings(HOST))
        assertEquals(setOf(Warning.NEWER_FORMAT, Warning.OTHER_HOST_PACKAGE), newer.warnings("org.autojs.autojs6.inrt"))
        assertEquals(emptySet<Warning>(), standardPack().manifest.warnings(HOST))
        // A newer version with fields of its own still reads.
        decode { it["formatVersion"] = 7; it["signature"] = mapOf("alg" to "x") }
    }

    @Test
    fun valuesTheFormatRefuses() {
        val cases = listOf<Pair<String, (MutableMap<String, Any?>) -> Unit>>(
            "format" to { it["format"] = "autojs6-settings" },
            "formatVersion" to { it["formatVersion"] = 0 },
            "createdAt" to { it["createdAt"] = "2026-11-14 21:00" },
            "createdAt" to { it["createdAt"] = "2026-11-14T21:00:00" },
            "host.packageName" to { it.setAt("host.packageName", "autojs6") },
            "host.versionCode" to { it.setAt("host.versionCode", 0) },
            "host.apk.file" to { it.setAt("host.apk.file", "plugins/$ACE/base.apk") },
            "host.apk.sha256" to { it.setAt("host.apk.sha256", OFFICIAL.uppercase()) },
            "host.apk.sizeBytes" to { it.setAt("host.apk.sizeBytes", -1) },
            "host.signerSha256[0]" to { it.setAt("host.signerSha256", listOf("31a681fc")) },
            "device.abis[0]" to { it.setAt("device.abis", listOf("arm64 v8a")) },
            "device.sdk" to { it.setAt("device.sdk", 0) },
            "plugins lists" to { it.at("plugins[1]")["packageName"] = INSTALLER; it.at("plugins[1]")["apk"] = null },
            "plugins[1].packageName" to { it.setAt("plugins[1].packageName", "ace") },
            "plugins[1].apk.file" to { it.setAt("plugins[1].apk.file", "plugins/$PINYIN/base.apk") },
            "plugins[1].apk.file" to { it.setAt("plugins[1].apk.file", "plugins/$ACE/base.zip") },
            "plugins[1].minSdk" to { it.setAt("plugins[1].minSdk", 0) },
            "plugins[1].requiresHostVersion" to { it.setAt("plugins[1].requiresHostVersion", -1) },
            "settings.file" to { it.setAt("settings.file", "settings/other.zip") },
            "settings.categories" to { it.setAt("settings.categories", -1) },
            "permissions.entries[0]" to { it.setAt("permissions.entries", listOf("Post Notifications")) },
            "permissions.entries" to { it.setAt("permissions.entries", listOf("usage_stats", "usage_stats")) },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "../main.js") },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "/sdcard/main.js") },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "projects\\main.js") },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "projects//main.js") },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "projects/main.js/") },
            "files.entries[0].path" to { it.setAt("files.entries[0].path", "projects/a:b.js") },
            "files.entries" to { it.setAt("files.entries[1].path", "Projects/Demo/Main.js") },
            "files.entries" to { it.setAt("files.entries[1].path", "projects/demo/main.js/x.js") },
            "files.entries" to { it.setAt("files.entries[1].path", "projects") },
        )
        cases.forEach { (path, change) ->
            val e = failure(change)
            assertEquals(path, Reason.INVALID_MANIFEST, e.reason)
            assertTrue("$path: ${e.message}", e.message!!.contains(path))
        }
        // Non-ASCII paths are fine, the limits are in UTF-8 bytes.
        decode { it.setAt("files.entries[0].path", "项目/演示/主程序.js") }
        assertEquals(Reason.INVALID_MANIFEST, failure { it.setAt("files.entries[0].path", "a/" + "演".repeat(86)) }.reason)
        decode { it.setAt("files.entries[0].path", "a/" + "演".repeat(85)) }
    }

    @Test
    fun sizesBeyondTheLimitsAreTooLarge() {
        val settings = failure { it.setAt("settings.sizeBytes", CompanionPack.MAX_SETTINGS_BYTES + 1) }
        assertEquals(Reason.TOO_LARGE, settings.reason)
        assertTrue(settings.message, settings.message!!.contains("settings.sizeBytes"))
        decode { it.setAt("settings.sizeBytes", CompanionPack.MAX_SETTINGS_BYTES) }
        assertEquals(Reason.TOO_LARGE, failure { it.setAt("plugins[1].apk.sizeBytes", CompanionPack.MAX_PACK_BYTES + 1) }.reason)
        // Each entry fits, the sum does not.
        val sum = failure { it.setAt("plugins[1].apk.sizeBytes", CompanionPack.MAX_PACK_BYTES - 100) }
        assertEquals(Reason.TOO_LARGE, sum.reason)
        assertTrue(sum.message, sum.message!!.contains("add up to"))
    }

    @Test
    fun theListedEntriesFollowTheOrderOfTheFormat() {
        val listed = standardPack().manifest.listed.map { it.name to it.kind }
        assertEquals(
            listOf(
                CompanionPack.SETTINGS to CompanionPack.EntryKind.SETTINGS,
                "host/autojs6-v6.8.1-arm64-v8a.apk" to CompanionPack.EntryKind.HOST_APK,
                "plugins/$INSTALLER/base.apk" to CompanionPack.EntryKind.PLUGIN_APK,
                "plugins/$ACE/base.apk" to CompanionPack.EntryKind.PLUGIN_APK,
                "files/projects/demo/main.js" to CompanionPack.EntryKind.FILE,
                "files/projects/demo/project.json" to CompanionPack.EntryKind.FILE,
            ),
            listed,
        )
    }

    @Test
    fun entryNamesOfTheFormat() {
        val valid = listOf(
            "pack.json", "settings/archive.zip", "host/autojs6-v6.8.1-arm64-v8a.apk", "plugins/$ACE/base.apk", "plugins/$ACE/split_x+1.apk",
            "files/a.js", "files/projects/demo/main.js", "files/.hidden/x", "files/项目/主程序.js",
        )
        valid.forEach { assertTrue(it, CompanionPack.kindOf(it) != null) }
        val invalid = listOf(
            "", "/", "pack.JSON", "settings/archive.zip/", "settings/", "host/", "host/a.zip", "host/sub/a.apk", "host/.apk",
            "plugins/base.apk", "plugins/ace/base.apk", "plugins/$ACE/", "plugins/$ACE/sub/base.apk", "plugins/$ACE/base.APK",
            "files/", "files/../x.js", "files/a/../x.js", "files/./x.js", "files//x.js", "files/a/", "/files/a.js", "files\\a.js", "files/a\\b.js",
            "files/a\u0000.js", "files/a\u007f.js", "files/a?.js", "files/a|b", "readme.txt", "../pack.json", "C:/files/a.js",
        )
        invalid.forEach { assertEquals(it, null, CompanionPack.kindOf(it)) }
    }

    // ----------------------------------------------------------------------------------------------------- helpers

    private fun exampleManifest(): CompanionPackManifest {
        val p = "io.github.supermonster003.autojs6.plugin."
        return CompanionPackManifest(
            createdAt = "2026-11-14T21:00:00+08:00",
            name = "测试机标准环境",
            host = CompanionPackManifest.Host(
                HOST, 6641, "6.8.1", listOf("arm64-v8a"), listOf(OFFICIAL),
                Blob("host/autojs6-v6.8.1-arm64-v8a.apk", "4740ae6347b0172c01254ff55bae5aff5199f4446e7f6d643d40185b3f475145", 37748736),
            ),
            device = CompanionPackManifest.Device("XQ-AT72", 31, listOf("arm64-v8a", "armeabi-v7a", "armeabi")),
            plugins = listOf(
                CompanionPackManifest.Plugin(
                    "${p}three.setup.installer", "3-Setup Installer", 149, "1.2.2", emptyList(), 24, null, listOf(OFFICIAL),
                    Blob("plugins/${p}three.setup.installer/base.apk", "647e20d167ad5e4e9830ce7933cb434344650aa6ca63f66cd45740792c5342a3", 2232335),
                ),
                CompanionPackManifest.Plugin(
                    "${p}ace.editor", "Ace Editor", 393, "2.49.0", listOf("arm64-v8a"), 24, 5352, listOf(OFFICIAL),
                    Blob("plugins/${p}ace.editor/base.apk", "06b139fa293e4f930680d191c914213adb2e80d274b7bdeedd3b02bf0a65af9a", 18130684),
                ),
                CompanionPackManifest.Plugin("${p}pinyin4j", "Pinyin4j", 40, "1.4.0", emptyList(), null, null, listOf(OFFICIAL), null),
            ),
            settings = CompanionPackManifest.Settings(
                Blob(CompanionPack.SETTINGS, "cde0fb0dec1400c54a0f7e7eafa73624c53e4da258bbd34b3380a0defeba95c1", 20480), 24, 2, sealed = true, passwordSlot = true,
            ),
            permissions = CompanionPackManifest.Permissions(
                listOf("post_notifications", "all_files_access", "ignore_battery_optimizations", "display_over_other_apps"), accessibilityService = true,
            ),
            files = CompanionPackManifest.Files(
                listOf(
                    CompanionPackManifest.FileEntry("projects/demo/main.js", 1024, "58417e0f781b6656949d37258c8b9052ed266e2eb7a5163cad7b0863e6b2916a"),
                    CompanionPackManifest.FileEntry("projects/demo/project.json", 256, "7680eb66f8e7b2155dfc25c4aa16a606a8fd3decb988265f218f3e11a8afa2be"),
                ),
                FilePolicy.SKIP,
            ),
        )
    }

    private fun json(): MutableMap<String, Any?> = SettingsJson.parseMap(text)

    private fun decode(change: (MutableMap<String, Any?>) -> Unit): CompanionPackManifest =
        CompanionPackManifest.fromText(SettingsJson.stringify(json().also(change), indent = 2))

    private fun failure(change: (MutableMap<String, Any?>) -> Unit): CompanionPackException = assertFailure { decode(change) }

    private fun reason(text: String): Reason = assertFailure { CompanionPackManifest.fromText(text) }.reason

    private fun assertFailure(block: () -> Unit): CompanionPackException = try {
        block()
        throw AssertionError("Expected a CompanionPackException")
    } catch (e: CompanionPackException) {
        e
    }

    companion object {

        /** The file at [path] of the repository, found from the working directory of the tests upwards. */
        fun repoFile(path: String): File = generateSequence(File(requireNotNull(System.getProperty("user.dir"))).canonicalFile) { it.parentFile }
            .map { File(it, path) }
            .firstOrNull { it.isFile }
            ?: throw AssertionError("$path not found above ${System.getProperty("user.dir")}")

        /** The container (object or array) at [path], e.g. `plugins[1].apk`. */
        @Suppress("UNCHECKED_CAST")
        fun MutableMap<String, Any?>.at(path: String): MutableMap<String, Any?> = resolve(this, path) as MutableMap<String, Any?>

        fun MutableMap<String, Any?>.setAt(path: String, value: Any?) {
            val (parent, last) = split(path)
            assign(resolve(this, parent), last, value)
        }

        fun MutableMap<String, Any?>.deleteAt(path: String) {
            val (parent, last) = split(path)
            @Suppress("UNCHECKED_CAST")
            (resolve(this, parent) as MutableMap<String, Any?>).remove(last)
        }

        private fun split(path: String): Pair<String, String> {
            val dot = path.lastIndexOf('.')
            if (path.endsWith("]") && path.lastIndexOf('[') > dot) return path.substring(0, path.lastIndexOf('[')) to path.substring(path.lastIndexOf('['))
            return (if (dot < 0) "" else path.substring(0, dot)) to path.substring(dot + 1)
        }

        @Suppress("UNCHECKED_CAST")
        private fun assign(container: Any?, key: String, value: Any?) {
            if (key.startsWith("[")) (container as MutableList<Any?>)[key.removeSurrounding("[", "]").toInt()] = value
            else (container as MutableMap<String, Any?>)[key] = value
        }

        @Suppress("UNCHECKED_CAST")
        private fun resolve(root: Any?, path: String): Any? {
            if (path.isEmpty()) return root
            var node = root
            Regex("""([^.\[]+)|\[(\d+)]""").findAll(path).forEach { m ->
                node = if (m.groupValues[1].isNotEmpty()) (node as Map<String, Any?>)[m.groupValues[1]] else (node as List<Any?>)[m.groupValues[2].toInt()]
            }
            return node
        }
    }
}
