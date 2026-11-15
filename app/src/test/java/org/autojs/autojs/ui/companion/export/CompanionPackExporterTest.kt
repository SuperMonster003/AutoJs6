package org.autojs.autojs.ui.companion.export

import org.autojs.autojs.core.companion.CompanionFileSelection
import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackTestKit
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.OFFICIAL
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.CompanionPackWriter
import org.autojs.autojs.core.companion.CompanionPermissionCollector
import org.autojs.autojs.core.companion.CompanionPluginCollector
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Failure
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Mode
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.SettingsPart
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * The pack the export wizard writes (ROADMAP P2.4 / P2.5): the draft of the state carries the ticked plugins in their
 * order (embedded ones with their installed package, the others manifest-only, one no longer installed left out), the
 * settings archive of the settings step, the permission profile, the ticked files and the AutoJs6 package when ticked;
 * the pack written from it reads back; the done page counts each part; the estimate is close to the written size; and
 * the failures of the writer map to the reasons the page explains.
 * zh-CN: 导出向导写出的伴生包 (ROADMAP P2.4 / P2.5): 由状态构造的待写内容按顺序带上已勾选的插件 (内嵌的带已安装的安装包, 其余仅清单, 已卸载的
 * 略去), 设置步骤的设置归档, 权限配置, 勾选的文件, 以及勾选时的 AutoJs6 安装包; 写出的包可以读回; 完成页按各部分计数; 预计大小接近写出的大小;
 * 写入器的失败映射为页面说明的原因.
 */
class CompanionPackExporterTest {

    private val device = CompanionPackManifest.Device("XQ-AT72", 31, listOf("arm64-v8a", "armeabi-v7a"))

    private fun apk(dir: File, name: String, seed: Long, size: Int) = File(dir, name).apply { writeBytes(CompanionPackTestKit.fakeApk(seed, size)) }

    private fun installed(packageName: String, title: String, apk: File?, splits: Int = 0) = CompanionPluginCollector.Installed(
        packageName = packageName,
        title = title,
        versionCode = 20,
        versionName = "1.2.0",
        signerSha256 = listOf(OFFICIAL),
        isPlugin = true,
        apkPath = apk?.path,
        apkSizeBytes = apk?.length() ?: 0,
        splitCount = splits,
        abis = listOf("arm64-v8a"),
        minSdk = 24,
        requiresHostVersion = 6641,
    )

    private class Fixture(val facts: CompanionExportFacts, val state: CompanionPackExportState, val files: CompanionFileSelection.Result, val dir: File)

    private fun fixture(name: String): Fixture {
        val dir = CompanionPackTestKit.tempDir("exporter-$name")
        val split = "io.github.supermonster003.autojs6.plugin.split.demo"
        val plugins = CompanionPluginCollector.collect(
            listOf(
                installed(ACE, "Ace Editor", apk(dir, "ace.apk", 3, 900)),
                installed(INSTALLER, "3-Setup Installer", apk(dir, "installer.apk", 2, 500)),
                installed(PINYIN, "Pinyin4j", apk(dir, "pinyin.apk", 4, 400)),
                installed(split, "Split Demo", apk(dir, "split.apk", 5, 300), splits = 2),
            ),
            HOST,
            setOf(OFFICIAL),
        )
        val hostApk = apk(dir, "host.apk", 1, 700)
        val host = CompanionExportSources.HostApk(HOST, 6641, "6.8.1 beta", hostApk.path, hostApk.length(), false, listOf("arm64-v8a"), listOf(OFFICIAL))
        val rows = PermissionWizardEntry.entries.map { CompanionPermissionCollector.Row(it.id, true, false) }
        val facts = CompanionExportFacts(plugins, host, rows, accessibility = true)
        val settings = File(dir, "settings.zip").apply { writeBytes(CompanionPackTestKit.settingsArchive(2)) }
        val work = File(dir, "Scripts").apply { mkdirs() }
        File(work, "projects/demo").mkdirs()
        File(work, "projects/demo/main.js").writeText("console.log('hello');\n".repeat(30))
        File(work, "projects/demo/project.json").writeText("""{"name": "demo"}""")
        File(work, "projects/demo/.idea").mkdirs()
        File(work, "projects/demo/.idea/x.xml").writeText("<x/>")
        val files = CompanionFileSelection.resolve(CompanionFileSelection.FileNode(work), listOf("projects/demo"))
        val state = CompanionPackExportState(
            step = CompanionPackExportState.Step.WRITE,
            plugins = linkedMapOf(INSTALLER to Mode.EMBED, ACE to Mode.EMBED, "gone.plugin.x" to Mode.EMBED, PINYIN to Mode.MANIFEST, split to Mode.EMBED),
            settingsPart = SettingsPart(settings.path, settings.length(), 2, 0, sealed = false, passwordSlot = false),
            permissions = listOf("shizuku", "post_notifications"),
            accessibility = true,
            files = listOf("projects/demo"),
            filesCount = files.count,
            filesBytes = files.bytes,
            includeHost = true,
            name = "  测试机标准环境  ",
        )
        return Fixture(facts, state, files, dir)
    }

    @Test
    fun theDraftCarriesWhatIsTicked() {
        val f = fixture("draft")
        val draft = CompanionPackExporter.draft(f.state, f.facts, CompanionPackTestKit.TIME, device, f.files)
        assertEquals("测试机标准环境", draft.name)
        assertEquals(listOf(INSTALLER, ACE, PINYIN, "io.github.supermonster003.autojs6.plugin.split.demo"), draft.plugins.map { it.info.packageName })
        assertEquals(listOf(true, true, false, false), draft.plugins.map { it.apk != null })
        assertEquals(CompanionPackExporter.PLUGIN_APK, draft.plugins.first().apk!!.fileName)
        assertEquals("autojs6-v6.8.1-beta.apk", draft.hostApk!!.fileName)
        assertEquals(CompanionPackManifest.Permissions(listOf("post_notifications", "shizuku"), true), draft.permissions)
        assertEquals(listOf("projects/demo/main.js", "projects/demo/project.json"), draft.files!!.entries.map { it.path })
        assertEquals(2, draft.settings!!.categories)
        // Nothing ticked but the name: no AutoJs6 package, no settings, no profile, no files.
        val bare = CompanionPackExporter.draft(CompanionPackExportState(plugins = emptyMap()), f.facts, CompanionPackTestKit.TIME, device, null)
        assertNull(bare.hostApk)
        assertNull(bare.settings)
        assertNull(bare.permissions)
        assertNull(bare.files)
        assertTrue(bare.plugins.isEmpty())
        // A split AutoJs6 cannot be carried.
        val split = f.facts.copy(host = f.facts.host.copy(split = true))
        assertNull(CompanionPackExporter.draft(f.state, split, CompanionPackTestKit.TIME, device, f.files).hostApk)
    }

    @Test
    fun theWrittenPackReadsBackAndTheDonePageCountsEachPart() {
        val f = fixture("write")
        val draft = CompanionPackExporter.draft(f.state, f.facts, CompanionPackTestKit.TIME, device, f.files)
        val out = File(f.dir, "autojs6-companion-20261115-120000.aj6pack")
        val result = CompanionPackWriter().write(draft, out) as CompanionPackWriter.Result.Written
        val verified = CompanionPackTestKit.readerOf(out.readBytes()).verify(File(f.dir, "settings-copy.zip"), hashPackages = true)
        assertEquals(result.manifest, verified.manifest)
        assertEquals(out.length(), result.bytes)
        assertEquals("autojs6-v6.8.1-beta.apk", verified.manifest.host.apk!!.file.substringAfterLast('/'))
        val written = CompanionPackExporter.written(out.name, result.bytes, result.manifest)
        assertEquals(
            CompanionPackExportState.Written(out.name, out.length(), 2, 2, 2, 0, 2, true, 2, f.files.bytes, true),
            written,
        )
        // The estimate errs upwards, by little.
        val estimate = f.facts.estimate(f.state)
        assertTrue("estimate $estimate < written ${result.bytes}", estimate >= result.bytes)
        assertTrue("estimate $estimate far above written ${result.bytes}", estimate - result.bytes < 8192)
        assertEquals(CompanionPack.defaultFileName("20261115-120000"), out.name)
    }

    @Test
    fun theEstimateFollowsTheTicks() {
        val f = fixture("estimate")
        val all = f.facts.estimate(f.state)
        val noHost = f.facts.estimate(f.state.copy(includeHost = false))
        val manifestOnly = f.facts.estimate(f.state.copy(plugins = f.state.plugins!!.mapValues { Mode.MANIFEST }))
        assertTrue(all - noHost >= 700)
        assertTrue(all - manifestOnly >= 900 + 500)
        // A split plugin ticked to embed counts as manifest-only, a plugin no longer installed not at all.
        val split = "io.github.supermonster003.autojs6.plugin.split.demo"
        assertEquals(
            f.facts.estimate(f.state.copy(plugins = linkedMapOf(split to Mode.EMBED, "gone.plugin.x" to Mode.EMBED))),
            f.facts.estimate(f.state.copy(plugins = linkedMapOf(split to Mode.MANIFEST))),
        )
        assertTrue(f.facts.estimate(f.state.copy(plugins = linkedMapOf(split to Mode.MANIFEST))) > f.facts.estimate(f.state.copy(plugins = emptyMap())))
    }

    @Test
    fun failuresOfTheWriterMapToTheReasonsThePageExplains() {
        fun failed(reason: Reason, cause: Throwable? = null) = CompanionPackWriter.Result.Failed(reason, "m", null, true, cause)
        assertEquals(Failure.CANCELLED, CompanionPackExporter.failureOf(failed(Reason.CANCELLED)))
        assertEquals(Failure.TOO_LARGE, CompanionPackExporter.failureOf(failed(Reason.TOO_LARGE)))
        assertEquals(Failure.SOURCE_CHANGED, CompanionPackExporter.failureOf(failed(Reason.SOURCE_CHANGED)))
        assertEquals(Failure.INVALID, CompanionPackExporter.failureOf(failed(Reason.INVALID_MANIFEST)))
        assertEquals(Failure.IO, CompanionPackExporter.failureOf(failed(Reason.IO_ERROR, IOException("Broken pipe"))))
        val full = IOException("write failed", IOException("write failed: ENOSPC (No space left on device)"))
        assertEquals(Failure.NO_SPACE, CompanionPackExporter.failureOf(failed(Reason.IO_ERROR, full)))
        assertTrue(CompanionPackExporter.isNoSpace(IOException("No space left on device")))
        assertFalse(CompanionPackExporter.isNoSpace(null))
        assertFalse(CompanionPackExporter.isNoSpace(IOException("EACCES")))
    }

    @Test
    fun theNameOfTheAutoJs6PackageFitsTheFormat() {
        assertEquals("autojs6-v6.8.1.apk", CompanionPackExporter.hostApkName("6.8.1"))
        assertEquals("autojs6-v6.8.1-Beta-2-.apk", CompanionPackExporter.hostApkName("6.8.1 Beta/2 "))
        listOf("6.8.1", "6.8.1 Beta/2 ", "x".repeat(200), "版本").forEach {
            assertTrue(it, CompanionPack.isApkFileName(CompanionPackExporter.hostApkName(it)))
        }
    }
}
