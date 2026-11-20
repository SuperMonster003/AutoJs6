package org.autojs.autojs.app.tool

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The texts of the debug service entry (`strings_debug_adapter.xml`, 3-Probe P2.3 and Q148 A): the 11 language directories
 * have the same names with the same placeholders, values-en equals the default resource, and only ASCII punctuation is
 * used (COMMON_AGENTS.md); the Arabic texts isolate "3-Probe Debugger" so that it is not read as "Debugger-3".
 * zh-CN: 调试服务入口的文字 (`strings_debug_adapter.xml`, 3-Probe P2.3 与 Q148 A): 11 个语言目录的条目名与占位符相同, values-en 与默认资源
 * 相同, 只用 ASCII 标点 (COMMON_AGENTS.md); 阿拉伯语中 "3-Probe Debugger" 加双向隔离, 以免被显示成 "Debugger-3".
 */
class DebugAdapterStringsTest {

    private val res = File("src/main/res")

    private fun strings(dir: String): Map<String, String> =
        // P4.5 moved the strings only the app flavor uses to the same file under src/app/res.
        listOf(res, File("src/app/res")).map { File(it, "$dir/strings_debug_adapter.xml") }.filter { it.isFile }
            .flatMap { STRING.findAll(it.readText()).toList() }.associate { it.groupValues[1] to it.groupValues[2] }

    @Test
    fun everyLanguageHasTheSameEntries() {
        val default = strings("values")
        assertTrue(default.keys.containsAll(Q148_NAMES))
        assertEquals("values-en equals the default resource", default, strings("values-en"))
        for (dir in DIRS) {
            val texts = strings(dir)
            assertEquals(dir, default.keys, texts.keys)
            for ((name, text) in texts) {
                assertEquals("$dir/$name placeholders", placeholders(default.getValue(name)), placeholders(text))
            }
        }
    }

    @Test
    fun onlyAsciiPunctuationIsUsed() {
        val wrong = (listOf("values") + DIRS).flatMap { dir ->
            strings(dir).filter { (_, text) -> text.any(::isNonAsciiPunctuation) }.map { "$dir/${it.key}" }
        }
        assertTrue(wrong.toString(), wrong.isEmpty())
    }

    @Test
    fun arabicIsolatesThePluginName() {
        val wrong = strings("values-ar").filter { (_, text) -> PLUGIN_NAME.findAll(text).any { !it.isolated(text) } }.keys
        assertTrue(wrong.toString(), wrong.isEmpty())
    }

    private fun MatchResult.isolated(text: String) =
        text.getOrNull(range.first - 1) == '⁨' && text.getOrNull(range.last + 1) == '⁩'

    private fun placeholders(text: String) = PLACEHOLDER.findAll(text).map { it.value }.sorted().toList()

    private fun isNonAsciiPunctuation(c: Char): Boolean {
        if (c.code < 0x80 || c == '·') return false
        if (c == '　' || c in '！'..'･' || c in '←'..'⇿') return true
        return when (Character.getType(c).toByte()) {
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION -> true
            else -> false
        }
    }

    private companion object {
        val DIRS = listOf(
            "values-en", "values-zh", "values-zh-rHK", "values-zh-rTW", "values-ja", "values-ko", "values-fr", "values-es", "values-ru", "values-ar",
        )
        val Q148_NAMES = setOf(
            "debug_adapter_state_stopped_by_system", "debug_adapter_warning_address_blocked", "debug_adapter_warning_background_restricted",
            "debug_adapter_warning_foreground_service", "debug_adapter_warning_relay_port", "debug_adapter_warning_toast",
            "prompt_debug_adapter_keep_running", "prompt_debug_adapter_stopped_by_system",
        )
        val STRING = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""")
        val PLACEHOLDER = Regex("""%\d+\$[sd]""")
        val PLUGIN_NAME = Regex("""3-Probe Debugger""")
    }
}
