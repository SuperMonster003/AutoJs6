package org.autojs.autojs.ui.companion.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The texts of the export wizard of a companion pack (`strings_companion_export.xml`, ROADMAP P2.4): all 11 resource
 * directories of the host have the same names and placeholders, use ASCII punctuation only, the English directory equals
 * the default one, and every text is used by the wizard or the settings page.
 * zh-CN: 伴生包导出向导的文案 (`strings_companion_export.xml`, ROADMAP P2.4): 宿主全部 11 个资源目录的名称与占位符一致, 只用 ASCII 标点,
 * 英文目录与默认目录一致, 每条文案都被向导或设置页使用.
 */
class CompanionExportMessagesTest {

    private fun read(directory: File): Map<String, String> {
        val text = File(directory, FILE).readText()
        return ENTRY.findAll(text).associate { it.groupValues[1] to unescape(it.groupValues[2]) }
    }

    private fun unescape(value: String) = value.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("&lt;", "<").replace("&amp;", "&")

    @Test
    fun everyLanguageHasTheSameTexts() {
        val directories = File(RES).listFiles { file -> file.isDirectory && File(file, FILE).isFile }!!.sortedBy { it.name }
        assertEquals(
            listOf("values", "values-ar", "values-en", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW"),
            directories.map { it.name },
        )
        val default = read(File(RES, "values"))
        assertEquals(default.keys.sorted(), default.keys.toList())
        directories.forEach { directory ->
            val texts = read(directory)
            assertEquals(directory.name, default.keys, texts.keys)
            texts.forEach { (name, text) ->
                assertTrue("${directory.name} $name is empty", text.isNotBlank())
                assertEquals("${directory.name} $name", placeholders(default.getValue(name)), placeholders(text))
                val bad = text.filter { it.code > 0x7F && (Character.getType(it) in PUNCTUATION_TYPES || it.code in 0x3000..0x303F || it.code in 0xFF00..0xFFEF) }
                assertTrue("${directory.name} $name: $bad", bad.isEmpty())
                assertTrue("${directory.name} $name has an unescaped apostrophe", !Regex("""(?<!\\)'""").containsMatchIn(rawOf(directory, name)))
            }
        }
        assertEquals(default, read(File(RES, "values-en")))
    }

    @Test
    fun everyTextIsUsed() {
        val sources = (File(SOURCES).walkTopDown().filter { it.isFile && it.extension == "kt" } + File(SETTINGS_PAGE)).joinToString("\n") { it.readText() } +
            File(LAYOUTS).listFiles { f -> f.name.startsWith("dialog_companion_export") || f.name.startsWith("item_companion_export") }!!.joinToString("\n") { it.readText() }
        val unused = read(File(RES, "values")).keys.filter { name -> !sources.contains("R.string.$name") && !sources.contains("@string/$name") }
        assertEquals(emptyList<String>(), unused)
    }

    private fun placeholders(text: String) = PLACEHOLDER.findAll(text).map { it.value }.sorted().toList()

    private fun rawOf(directory: File, name: String): String =
        ENTRY.findAll(File(directory, FILE).readText()).first { it.groupValues[1] == name }.groupValues[2]

    companion object {
        const val RES = "src/main/res"
        const val FILE = "strings_companion_export.xml"
        const val SOURCES = "src/main/java/org/autojs/autojs/ui/companion/export"
        const val SETTINGS_PAGE = "src/main/java/org/autojs/autojs/ui/settings/transfer/SettingsTransferFragment.kt"
        const val LAYOUTS = "src/main/res/layout"
        val ENTRY = Regex("""<string name="([a-z0-9_]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        val PLACEHOLDER = Regex("""%\d+\$[sd]""")
        val PUNCTUATION_TYPES = setOf(
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION,
        ).map { it.toInt() }.toSet()
    }
}
