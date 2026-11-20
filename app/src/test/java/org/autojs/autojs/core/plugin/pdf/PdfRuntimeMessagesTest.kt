package org.autojs.autojs.core.plugin.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The messages of `strings_runtime_pdf.xml` in the 11 `values` directories (3-Paper PDF roadmap P6.1): the same names
 * and placeholders everywhere, ASCII punctuation, the English directory equal to the default one, and the upgrade hint
 * of contract version 2 (D58) leading with the English fallback of [PdfPeer.defaultUpgradeHint].
 * zh-CN: `strings_runtime_pdf.xml` 在 11 个 `values` 目录中的消息 (3-Paper PDF 路线图 P6.1): 各处名称与占位符一致, 只用 ASCII 标点, 英文目录与默认目录
 * 相同, 契约版本 2 的升级提示 (D58) 以 [PdfPeer.defaultUpgradeHint] 的英文回退开头.
 */
class PdfRuntimeMessagesTest {

    private fun read(directory: File): Map<String, String> {
        // P4.5 moved the strings only the app flavor uses to the same file under src/app/res; each file stays sorted by name.
        val files = listOf(directory, File(APP_RES, directory.name)).map { File(it, FILE) }.filter { it.isFile }
        files.forEach { file -> ENTRY.findAll(file.readText()).map { it.groupValues[1] }.toList().let { assertEquals("$file", it.sorted(), it) } }
        return files.flatMap { ENTRY.findAll(it.readText()).toList() }.sortedBy { it.groupValues[1] }.associate { it.groupValues[1] to it.groupValues[2].replace("\\'", "'") }
    }

    @Test
    fun everyLanguageHasTheSameMessages() {
        val directories = File(RES).listFiles { file -> file.isDirectory && File(file, FILE).isFile }!!.sortedBy { it.name }
        assertEquals(
            listOf("values", "values-ar", "values-en", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW"),
            directories.map { it.name },
        )
        val default = read(File(RES, "values"))
        assertEquals(default.keys.sorted(), default.keys.toList())
        assertTrue(default.keys.toString(), HINT in default)
        directories.forEach { directory ->
            val messages = read(directory)
            assertEquals(directory.name, default.keys, messages.keys)
            messages.forEach { (name, text) ->
                assertEquals("${directory.name} $name", PLACEHOLDER.findAll(default.getValue(name)).map { it.value }.toList(), PLACEHOLDER.findAll(text).map { it.value }.toList())
                val bad = text.filter { it.code > 0x7F && (Character.getType(it) in PUNCTUATION_TYPES || it.code in 0x3000..0x303F || it.code in 0xFF00..0xFFEF) }
                assertTrue("${directory.name} $name: $bad", bad.isEmpty())
            }
            assertTrue(directory.name, messages.getValue(HINT).contains("3-Paper PDF"))
        }
        assertEquals(default, read(File(RES, "values-en")))
    }

    @Test
    fun theUpgradeHintStartsWithTheEnglishFallback() {
        val default = read(File(RES, "values")).getValue(HINT)
        val formatted = default.replace("%1\$s", PdfPeer.pluginVersionFor(2)!!)
        assertEquals("Requires 3-Paper PDF 1.1.0 or later. Update it in Plugin Center, then try again.", formatted)
        assertTrue(formatted.startsWith(PdfPeer.defaultUpgradeHint(2)))
        assertEquals("需要 3-Paper PDF %1\$s 或更高版本. 请在插件中心更新后重试.", read(File(RES, "values-zh")).getValue(HINT))
    }

    private companion object {
        const val RES = "src/main/res"
        const val APP_RES = "src/app/res"
        const val FILE = "strings_runtime_pdf.xml"
        const val HINT = "error_pdf_plugin_version_required"
        val ENTRY = Regex("""<string name="([a-z0-9_]+)">(.*?)</string>""")
        val PLACEHOLDER = Regex("""%\d[$]s""")
        val PUNCTUATION_TYPES = setOf(
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION,
        ).map { it.toInt() }.toSet()
    }
}
