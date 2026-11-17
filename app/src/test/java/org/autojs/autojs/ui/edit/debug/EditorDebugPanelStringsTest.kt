package org.autojs.autojs.ui.edit.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The texts of the debug panel (3-Probe Debugger ROADMAP P8.5) exist in all eleven values directories with the same names
 * and placeholders, and use ASCII punctuation (COMMON_AGENTS.md).
 * zh-CN: 调试面板的文案 (3-Probe Debugger ROADMAP P8.5) 在全部 11 个 values 目录中都有, 名称与占位符一致, 且使用 ASCII 标点 (COMMON_AGENTS.md).
 */
class EditorDebugPanelStringsTest {

    private val directories = listOf(
        "values", "values-en", "values-zh", "values-zh-rHK", "values-zh-rTW", "values-ja",
        "values-ko", "values-fr", "values-es", "values-ru", "values-ar",
    )
    private val placeholder = Regex("%\\d+\\$[sd]")
    private val fullWidth = Regex("[\\u3000-\\u303F\\uFF01-\\uFF0F\\uFF1A-\\uFF20\\uFF3B-\\uFF40\\uFF5B-\\uFF65\\u2018\\u2019\\u201C\\u201D\\u2026\\u060C\\u061B\\u061F]")

    private fun read(directory: String): Map<String, String> {
        val file = File("src/main/res/$directory/strings_editor_debug_panel.xml")
        assertTrue("$file", file.isFile)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to node.textContent
        }
    }

    @Test
    fun everyDirectoryHasEveryText() {
        val source = read("values")
        assertTrue(source.size >= 70)
        directories.forEach { directory ->
            val texts = read(directory)
            assertEquals(directory, source.keys, texts.keys)
            texts.forEach { (name, text) ->
                assertTrue("$directory $name", text.isNotBlank())
                assertEquals("$directory $name", placeholder.findAll(source.getValue(name)).map { it.value }.toSet(), placeholder.findAll(text).map { it.value }.toSet())
                assertTrue("$directory $name: $text", !fullWidth.containsMatchIn(text))
            }
        }
    }

}
