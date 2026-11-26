package org.autojs.autojs.runtime.memory

import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/feedback-680/ROADMAP.md P29.3: the "runtime not reclaimed" console warning points to "Developer options > Memory
 * diagnostics" in AutoJs6 (unchanged) and names no entry in a packaged app, which has no such page; the packaged app wording
 * exists in all 11 languages with the script as its only placeholder.
 *
 * zh-CN: docs/feedback-680/ROADMAP.md P29.3: "runtime 未被回收" 的控制台警告在 AutoJs6 中指向 "开发者选项 > 内存诊断" (不变), 在没有这个页面的
 * 打包应用中不写入口; 打包应用的说法 11 种语言齐全, 唯一的占位符是脚本.
 */
class UnreclaimedWarningTextTest {

    private val names: Map<Int, String> = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    private fun warning(dir: String, isPackagedApp: Boolean, source: String = "\$remote/main.js"): String {
        val strings = stringsOf(dir)
        val path = listOf("text_settings", "text_developer", "text_developer_options", "text_memory_diagnostics").joinToString(" > ") { strings.getValue(it) }
        return UnreclaimedWarningText.format(isPackagedApp, source, { path.also { check(!isPackagedApp) { "the packaged app reads no entry path" } } }) { id, args ->
            String.format(strings.getValue(names.getValue(id)), *args)
        }
    }

    @Test
    fun theHostWarningPointsToTheMemoryDiagnosticsPage() {
        assertEquals(
            "The runtime of script \$remote/main.js was not reclaimed after it ended, see Settings > Developer > Developer options > Memory diagnostics",
            warning("values", isPackagedApp = false),
        )
        assertEquals("脚本 \$remote/main.js 结束后 runtime 未被回收, 见 设置 > 开发者 > 开发者选项 > 内存诊断", warning("values-zh", isPackagedApp = false))
    }

    @Test
    fun thePackagedAppWarningNamesNoEntry() {
        assertEquals(
            "The runtime of script \$remote/main.js was not reclaimed after it ended, run the same script in AutoJs6 to see its memory diagnostics",
            warning("values", isPackagedApp = true),
        )
        assertEquals("脚本 \$remote/main.js 结束后 runtime 未被回收, 可在 AutoJs6 中运行同一脚本查看内存诊断", warning("values-zh", isPackagedApp = true))
        for (dir in LANGUAGES) {
            val strings = stringsOf(dir)
            val packaged = warning(dir, isPackagedApp = true, source = "main.js")
            val entries = listOf("text_developer_options", "text_memory_diagnostics").map { strings.getValue(it) }
            assertTrue("$dir: $packaged", packaged.contains("main.js") && packaged.contains("AutoJs6"))
            assertFalse("$dir: $packaged", packaged.contains(" > ") || packaged.contains(entries[0]))
            assertTrue("$dir: ${warning(dir, isPackagedApp = false)}", warning(dir, isPackagedApp = false).contains(entries.joinToString(" > ")))
        }
    }

    @Test
    fun theResourcesFollowTheFlavor() {
        assertEquals(R.string.text_memory_runtime_not_reclaimed, UnreclaimedWarningText.resource(false))
        assertEquals(R.string.text_memory_runtime_not_reclaimed_packaged_app, UnreclaimedWarningText.resource(true))
        // MemoryDiagnostics picks the wording by the flavor of the running app.
        // zh-CN: MemoryDiagnostics 按运行中应用的风味选择说法.
        val source = File("src/main/java/org/autojs/autojs/runtime/memory/MemoryDiagnostics.kt").readText()
        assertTrue(source.contains("UnreclaimedWarningText.format(AbstractAutoJs.isInrt, "))
        assertFalse(source.contains("R.string.text_memory_runtime_not_reclaimed"))
    }

    @Test
    fun thePackagedAppWordingExistsInEveryLanguage() {
        val default = stringsOf("values")
        val problems = LANGUAGES.mapNotNull { dir ->
            val text = stringsOf(dir)[PACKAGED] ?: return@mapNotNull "$dir: $PACKAGED is missing"
            when {
                PLACEHOLDER.findAll(text).map { it.value }.toList() != listOf("%1\$s") -> "$dir: $PACKAGED has placeholders ${PLACEHOLDER.findAll(text).map { it.value }.toList()}"
                text.any { it in FULL_WIDTH_PUNCTUATION } -> "$dir: $PACKAGED uses full-width punctuation"
                dir == "values-en" && text != default.getValue(PACKAGED) -> "$dir: $PACKAGED differs from the default resource"
                else -> null
            }
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    /**
     * The strings of [dir] in the shared and the app resources (inrt-slim P4.5 moved the strings only the app flavor uses to src/app/res).
     * zh-CN: [dir] 在共用与 app 资源中的字符串 (inrt-slim P4.5 把只有 app 风味用到的字符串移到了 src/app/res).
     */
    private fun stringsOf(dir: String): Map<String, String> =
        listOf(File("src/main/res"), File("src/app/res")).map { File(it, "$dir/strings.xml") }.filter { it.isFile }.fold(emptyMap()) { all, file -> all + resources(file) }

    private fun resources(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).associate { it.groupValues[1] to unescape(it.groupValues[2]) }

    /** An Android string resource body with its backslash escapes resolved. */
    private fun unescape(raw: String) = Regex("""\\(.)""").replace(raw.trim()) { it.groupValues[1] }

    private companion object {

        const val PACKAGED = "text_memory_runtime_not_reclaimed_packaged_app"

        val LANGUAGES = listOf("values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW")

        val PLACEHOLDER = Regex("%(\\d+\\$)?[sd]")

        /** Full-width comma, full stop, colon, semicolon, marks, brackets, quotes, enumeration comma and the Arabic comma. */
        val FULL_WIDTH_PUNCTUATION = listOf(0xFF0C, 0x3002, 0xFF1A, 0xFF1B, 0xFF01, 0xFF1F, 0xFF08, 0xFF09, 0x201C, 0x201D, 0x2018, 0x2019, 0x3001, 0x060C).map { it.toChar() }.toSet()
    }

}
