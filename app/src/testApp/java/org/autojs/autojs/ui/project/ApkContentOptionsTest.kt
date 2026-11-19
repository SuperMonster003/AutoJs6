package org.autojs.autojs.ui.project

import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3: the "APK contents" section of the build page writes `locales` and the
 * "Runtime DEX compilation" item of `libs` so that a project keeping the defaults keeps its project.json unchanged.
 */
class ApkContentOptionsTest {

    private val tags = listOf("zh-Hans", "zh-Hant-HK", "zh-Hant-TW", "en", "fr", "es", "ja", "ko", "ru", "ar")

    @Test
    fun missingLocalesKeepEveryLanguage() {
        assertEquals(tags.toSet(), ApkContentOptions.checkedLocales(emptyList(), tags))
        assertTrue(ApkContentOptions.keepsEveryLanguage(emptyList(), tags))
    }

    @Test
    fun everyLanguageCheckedWritesNoField() {
        assertEquals(emptyList<String>(), ApkContentOptions.localesToWrite(tags, tags))
        assertEquals(emptyList<String>(), ApkContentOptions.localesToWrite(tags.reversed(), tags))
    }

    @Test
    fun englishIsAlwaysWrittenAndOrderFollowsTheHost() {
        assertEquals(listOf("zh-Hans", "en"), ApkContentOptions.localesToWrite(listOf("zh-Hans"), tags))
        assertEquals(listOf("zh-Hans", "en", "ja"), ApkContentOptions.localesToWrite(listOf("ja", "zh-Hans"), tags))
        assertEquals(listOf("en"), ApkContentOptions.localesToWrite(emptyList(), tags))
        // Every language but English counts as all of them, since English is kept anyway.
        // zh-CN: 除英文外全选也算全部, 因为英文总会保留.
        assertEquals(emptyList<String>(), ApkContentOptions.localesToWrite(tags - "en", tags))
    }

    @Test
    fun projectLocalesAreMatchedIgnoringCaseWithChineseAliases() {
        assertEquals(setOf("zh-Hans", "en"), ApkContentOptions.checkedLocales(listOf("zh-hans"), tags))
        assertEquals(setOf("zh-Hans", "zh-Hant-TW", "en"), ApkContentOptions.checkedLocales(listOf("zh-CN", "zh_TW"), tags))
        assertEquals(setOf("zh-Hant-HK", "en"), ApkContentOptions.checkedLocales(listOf("zh-HK"), tags))
        // Unknown tags are left out, as the plugin ignores them (D14); English stays.
        // zh-CN: 不认识的标签不勾选, 插件也会忽略 (D14); 英文仍保留.
        assertEquals(setOf("en"), ApkContentOptions.checkedLocales(listOf("pt"), tags))
        assertFalse(ApkContentOptions.keepsEveryLanguage(listOf("pt"), tags))
        assertTrue(ApkContentOptions.keepsEveryLanguage(listOf(" "), tags))
    }

    @Test
    fun runtimeDexCompilationIsWrittenAsItsLabel() {
        val label = ApkBuildLibrary.RUNTIME_DEX_COMPILATION.label
        assertEquals("Runtime DEX Compilation", label)
        assertEquals(listOf("OpenCV", label), ApkContentOptions.withRuntimeDexCompilation(listOf("OpenCV"), true))
        assertEquals(listOf("OpenCV", label), ApkContentOptions.withRuntimeDexCompilation(listOf("dex-compiler", "OpenCV"), true))
        assertEquals(listOf("OpenCV"), ApkContentOptions.withRuntimeDexCompilation(listOf("OpenCV", " runtime dex compilation ".trim()), false))
        assertTrue(ApkContentOptions.isRuntimeDexCompilationSelected(listOf(" DexCompiler ")))
        assertTrue(ApkContentOptions.isRuntimeDexCompilationSelected(listOf("RUNTIME_DEX_COMPILATION")))
        assertFalse(ApkContentOptions.isRuntimeDexCompilationSelected(listOf("r8", "d8", "OpenCV")))
        assertFalse(ApkBuildLibrary.RUNTIME_DEX_COMPILATION.enumerable)
    }

    @Test
    fun precheckFindsRuntimeLoadsOutsideSkippedDirectories() {
        val root = Files.createTempDirectory("apk-contents").toFile()
        try {
            File(root, "main.js").writeText("toast('hi')\n")
            File(root, "lib").mkdirs()
            File(root, "lib/loader.js").writeText("let jar = files.path('./x.jar');\nruntime.loadJar (jar);\n")
            File(root, "node_modules/pkg").mkdirs()
            File(root, "node_modules/pkg/index.js").writeText("runtime.loadDex('a.dex')")
            File(root, "build").mkdirs()
            File(root, "build/out.js").writeText("runtime.loadAar('a.aar')")
            File(root, "notes.txt").writeText("runtime.loadJar('a.jar')")
            val found = BuildPrecheck.findRuntimeDexLoads(root)
            assertEquals(listOf(BuildPrecheck.RuntimeDexLoad("lib/loader.js", "loadJar")), found)

            File(root, "excluded").mkdirs()
            File(root, "excluded/x.ts").writeText("loadAar('b.aar')")
            assertEquals(1, BuildPrecheck.findRuntimeDexLoads(root, listOf(File(root, "excluded"))).size)
            assertEquals(2, BuildPrecheck.findRuntimeDexLoads(root).size)
            assertEquals(1, BuildPrecheck.findRuntimeDexLoads(root, limit = 1).size)

            // A single file source is reported by its name.
            // zh-CN: 单文件源以文件名报告.
            assertEquals(listOf(BuildPrecheck.RuntimeDexLoad("loader.js", "loadJar")), BuildPrecheck.findRuntimeDexLoads(File(root, "lib/loader.js")))
            assertEquals(emptyList<BuildPrecheck.RuntimeDexLoad>(), BuildPrecheck.findRuntimeDexLoads(File(root, "main.js")))
        } finally {
            root.deleteRecursively()
        }
    }
}
