package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPackException
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackManifest.Warning
import org.autojs.autojs.core.companion.CompanionPackManifestTest.Companion.repoFile
import org.autojs.autojs.core.companion.CompanionPackReader
import org.autojs.autojs.core.companion.CompanionPackTestKit
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.autojs.autojs.core.pref.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/**
 * docs/companion/ROADMAP.md P3.1: the overview of a companion pack (parts, counts, sizes, origin, warnings) and the
 * failure kinds of the failure page, against the pack of the test kit and the sample packs of P1.5 read as the page
 * reads them (`pack.json` first, then the first pass with the package digests).
 *
 * zh-CN: ROADMAP P3.1: 伴生包概览 (各部分, 数量, 体积, 来源, 警告) 与失败页的失败类别, 以测试工具包的伴生包与 P1.5 的样本包按页面的读法
 * (先读 `pack.json`, 再做校验安装包摘要的第一遍) 核对.
 */
class CompanionPackOverviewTest {

    @Test
    fun partsCountsAndSizesOfTheStandardPack() {
        val pack = CompanionPackTestKit.standardPack()
        val o = CompanionPackOverview.of(pack.manifest, HOST)
        val apk = { name: String -> pack.data.getValue(name).size.toLong() }

        assertEquals("standard", o.name)
        assertEquals(CompanionPackTestKit.TIME, o.createdAt)
        assertEquals(CompanionPackOverview.Device("XQ-AT72", 31, listOf("arm64-v8a", "armeabi-v7a", "armeabi")), o.device)
        assertEquals(CompanionPackOverview.Host(HOST, "6.8.1", 6641, apk("host/autojs6-v6.8.1-arm64-v8a.apk")), o.host)

        assertEquals(3, o.plugins.count)
        assertEquals(2, o.plugins.embedded)
        assertEquals(1, o.plugins.manifestOnly)
        val embedded = apk("plugins/${CompanionPackTestKit.INSTALLER}/base.apk") + apk("plugins/${CompanionPackTestKit.ACE}/base.apk")
        assertEquals(embedded, o.plugins.embeddedBytes)
        assertEquals(listOf("3-Setup Installer", "Ace Editor", "Pinyin4j"), o.plugins.items.map { it.title })
        assertNull("listed only", o.plugins.items[2].apkBytes)
        assertEquals("2.49.0", o.plugins.items[1].versionName)

        val settings = requireNotNull(o.settings)
        assertEquals(2, settings.categories)
        assertEquals(0, settings.pluginFolders)
        assertFalse(settings.sealed)
        assertEquals(apk("settings/archive.zip"), settings.bytes)

        assertEquals(CompanionPackOverview.Permissions(2, accessibilityService = true), o.permissions)
        val files = requireNotNull(o.files)
        assertEquals(2, files.count)
        assertEquals(apk("files/projects/demo/main.js") + apk("files/projects/demo/project.json"), files.bytes)

        assertEquals(embedded + apk("host/autojs6-v6.8.1-arm64-v8a.apk") + settings.bytes + files.bytes, o.contentBytes)
        assertFalse(o.isEmpty)
        assertTrue(o.warnings.isEmpty())
    }

    @Test
    fun warningsOfANewerFormatAndOfAnotherHostPackage() {
        val manifest = CompanionPackTestKit.standardPack().manifest
        assertEquals(setOf(Warning.OTHER_HOST_PACKAGE), CompanionPackOverview.of(manifest, "org.autojs.autojs6.inrt").warnings)
        val newer = manifest.copy(formatVersion = 2)
        val o = CompanionPackOverview.of(newer, HOST)
        assertEquals(setOf(Warning.NEWER_FORMAT), o.warnings)
        assertEquals(2, o.formatVersion)
        assertEquals(listOf(Warning.NEWER_FORMAT, Warning.OTHER_HOST_PACKAGE), CompanionPackOverview.of(newer, "other.host").warnings.toList())
    }

    @Test
    fun anEmptyPackAndNamesThatAreBlank() {
        val minimal = CompanionPackManifest(
            createdAt = "2026-11-15T08:30:59.123Z", name = "   ",
            host = CompanionPackManifest.Host(HOST, 6641, "6.8.1"),
            device = CompanionPackManifest.Device("sdk_gphone64_x86_64", 35, listOf("x86_64")),
            plugins = emptyList(),
        )
        val o = CompanionPackOverview.of(minimal, HOST)
        assertEquals("", o.name)
        assertTrue(o.isEmpty)
        assertEquals(0L, o.contentBytes)
        assertNull(o.settings)
        assertNull(o.host.apkBytes)
        // Permissions without any entry and without the accessibility service hold nothing either.
        assertTrue(CompanionPackOverview.of(minimal.copy(permissions = CompanionPackManifest.Permissions(emptyList())), HOST).isEmpty)
        assertFalse(CompanionPackOverview.of(minimal.copy(permissions = CompanionPackManifest.Permissions(emptyList(), true)), HOST).isEmpty)
    }

    @Test
    fun timesAndAndroidReleases() {
        assertEquals("2026-11-14 21:00", CompanionPackOverview.displayTime("2026-11-14T21:00:00+08:00"))
        assertEquals("2026-11-15 08:30", CompanionPackOverview.displayTime("2026-11-15T08:30:59.123Z"))
        assertEquals("not a time", CompanionPackOverview.displayTime("not a time"))
        assertEquals("Android 7.0 (API 24)", CompanionPackOverview.androidText(24))
        assertEquals("Android 12L (API 32)", CompanionPackOverview.androidText(32))
        assertEquals("Android 15 (API 35)", CompanionPackOverview.androidText(35))
        assertEquals("API 99", CompanionPackOverview.androidText(99))
    }

    @Test
    fun everyReasonHasAFailureKind() {
        val kinds = CompanionPackException.Reason.entries.associateWith { CompanionPackFailure.kindOf(it) }
        assertEquals(CompanionPackFailure.Kind.NOT_A_PACK, kinds[CompanionPackException.Reason.NOT_A_ZIP])
        assertEquals(CompanionPackFailure.Kind.NOT_A_PACK, kinds[CompanionPackException.Reason.MANIFEST_NOT_FIRST])
        assertEquals(CompanionPackFailure.Kind.INCOMPLETE, kinds[CompanionPackException.Reason.TRUNCATED])
        assertEquals(CompanionPackFailure.Kind.INVALID_MANIFEST, kinds[CompanionPackException.Reason.INVALID_MANIFEST])
        assertEquals(CompanionPackFailure.Kind.UNREADABLE, kinds[CompanionPackException.Reason.IO_ERROR])
        assertEquals("only the two codes of another kind of file", 2, kinds.values.count { it == CompanionPackFailure.Kind.NOT_A_PACK })
        // Every kind but NOT_A_PACK is a pack that the page explains.
        assertEquals(CompanionPackFailure.Kind.entries.toSet(), kinds.values.toSet())

        val other = CompanionPackFailure.of(IllegalStateException("boom"))
        assertEquals(CompanionPackFailure.Kind.UNREADABLE, other.kind)
        assertEquals("IO_ERROR", other.code)
        assertEquals("IllegalStateException: boom", other.detail)
        val coded = CompanionPackFailure.of(CompanionPackException(CompanionPackException.Reason.HASH_MISMATCH, "files/x.js has another SHA-256", "files/x.js") as Throwable)
        assertEquals(CompanionPackFailure.Kind.DAMAGED, coded.kind)
        assertEquals("HASH_MISMATCH", coded.code)
        assertFalse(coded.isNotAPack)
    }

    /**
     * Every sample of P1.5 read as the page reads it: the valid ones give an overview (the newer format with its
     * warning), the malformed ones the failure kind of their expected code.
     */
    @Test
    fun theSamplePacksAsThePageShowsThem() {
        val expected = repoFile("tools/companion/samples/expected.json")
        val samples = SettingsJson.parseMap(expected.readText(Charsets.UTF_8))["samples"] as List<*>
        val dir = tempDir("overview-samples")
        var overviews = 0
        samples.forEach { sample ->
            sample as Map<*, *>
            val file = File(expected.parentFile, sample["file"] as String)
            val code = sample["expect"] as String
            val reader = CompanionPackReader({ FileInputStream(file) })
            val result = try {
                val manifest = reader.manifest()
                val overview = CompanionPackOverview.of(manifest, HOST)
                reader.verify(File(dir, "settings.zip"), hashPackages = true)
                overview
            } catch (e: CompanionPackException) {
                CompanionPackFailure.of(e)
            }
            if (code == "PASS") {
                overviews++
                val overview = result as CompanionPackOverview
                when (file.name) {
                    "valid-newer-format.aj6pack" -> assertEquals(file.name, setOf(Warning.NEWER_FORMAT), overview.warnings)
                    "valid-minimal.aj6pack" -> assertTrue(file.name, overview.isEmpty)
                    "valid-full.aj6pack" -> {
                        assertTrue(file.name, overview.plugins.embedded > 0 && overview.plugins.manifestOnly > 0)
                        assertTrue(file.name, overview.settings != null && overview.permissions != null && overview.files != null && overview.host.apkBytes != null)
                    }
                }
            } else {
                val failure = result as CompanionPackFailure
                assertEquals(file.name, code, failure.code)
                assertEquals(file.name, CompanionPackFailure.kindOf(CompanionPackException.Reason.valueOf(code)), failure.kind)
                assertEquals(file.name, code == "NOT_A_ZIP" || code == "MANIFEST_NOT_FIRST", failure.isNotAPack)
            }
        }
        assertEquals(3, overviews)
        println("companion overview: ${samples.size} samples, $overviews overviews, ${samples.size - overviews} failure pages")
    }
}
