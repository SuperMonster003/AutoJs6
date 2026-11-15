package org.autojs.autojs.ui.companion.apply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/companion/ROADMAP.md P3.1, P4.1 - P4.3: the texts of opening a companion pack (`strings_companion_pack_apply.xml`)
 * exist in all 11 languages with the same placeholders and ASCII punctuation only, values-en equals the default
 * resource, and every `R.string.companion_pack_*` used by the sources of `ui/companion/apply/` and `SetupWizards` is
 * one of them.
 *
 * zh-CN: ROADMAP P3.1, P4.1 - P4.3: 打开伴生包的文字 (`strings_companion_pack_apply.xml`) 在全部 11 种语言中都有, 占位符相同, 只用
 * ASCII 标点, values-en 与默认资源相同; `ui/companion/apply/` 与 `SetupWizards` 源码用到的每个 `R.string.companion_pack_*` 都在其中.
 */
class CompanionPackApplyStringsTest {

    private val res = File("src/main/res")

    @Test
    fun everyLanguageHasEveryTextWithAsciiPunctuation() {
        val default = resources(File(res, "values/$FILE"))
        assertTrue("default texts", default.size >= 50)
        val problems = LANGUAGES.flatMap { dir ->
            val texts = resources(File(res, "$dir/$FILE"))
            val missing = (default.keys - texts.keys).map { "$dir: $it is missing" }
            val extra = (texts.keys - default.keys).map { "$dir: $it is not in the default resource" }
            missing + extra + texts.mapNotNull { (name, text) ->
                when {
                    name !in default -> null
                    placeholders(text) != placeholders(default.getValue(name)) -> "$dir: $name has placeholders ${placeholders(text)}"
                    text.any { it in FULL_WIDTH_PUNCTUATION } -> "$dir: $name uses full-width punctuation"
                    text.isBlank() -> "$dir: $name is blank"
                    dir == "values-en" && text != default.getValue(name) -> "$dir: $name differs from the default resource"
                    else -> null
                }
            }
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    @Test
    fun everyUsedTextExists() {
        val default = resources(File(res, "values/$FILE")).keys
        val sources = File("src/main/java/org/autojs/autojs/ui/companion/apply").listFiles { f -> f.name.endsWith(".kt") }.orEmpty().toList() +
                File("src/main/java/org/autojs/autojs/ui/wizard/SetupWizards.kt") +
                File("src/main/java/org/autojs/autojs/ui/settings/transfer/SettingsTransferFragment.kt")
        val used = sources.flatMap { USED.findAll(it.readText()).map { m -> m.groupValues[1] }.toList() }.toSet()
        assertTrue("used texts", used.size >= 40)
        assertEquals("texts used but not defined", emptySet<String>(), used - default)
        assertEquals("texts defined but not used", emptySet<String>(), default - used)
    }

    private fun placeholders(text: String) = Regex("""%(\d+\$)?[sd]""").findAll(text).map { it.value }.toList().sorted()

    /** `<string name="x">...</string>` entries of one file, with the Android escapes resolved. */
    private fun resources(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).associate { it.groupValues[1] to unescape(it.groupValues[2]) }

    private fun unescape(raw: String): String {
        val text = raw.trim()
        return buildString {
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    append(text[i + 1])
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }
    }

    private companion object {

        const val FILE = "strings_companion_pack_apply.xml"

        val LANGUAGES = listOf("values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW")

        val USED = Regex("""R\.string\.(companion_pack_\w+)""")

        /**
         * Full-width comma, full stop, colon, semicolon, marks, brackets, corner brackets, quotes, enumeration comma, the
         * ellipsis character and the Arabic comma.
         */
        val FULL_WIDTH_PUNCTUATION = listOf(
            0xFF0C, 0x3002, 0xFF1A, 0xFF1B, 0xFF01, 0xFF1F, 0xFF08, 0xFF09, 0x300C, 0x300D, 0x201C, 0x201D, 0x2018, 0x2019, 0x3001, 0x2026, 0x060C,
        ).map { it.toChar() }.toSet()
    }

}
