package org.autojs.autojs.ui.edit.theme

import org.autojs.autojs.model.editor.EditorTheme
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The line the debugger stopped at stays readable in every theme of the native editor (3-Probe Debugger Q226 A, T293): its
 * background is the amber of the Ace page (#FFD600) mixed into the theme background, the text keeps a contrast of 4.5:1, and
 * a syntax color readable on the background (4.5:1) stays at 3:1 or more. The band differs from the background and from the
 * highlight of the current line.
 * zh-CN: 调试停下的行在原生编辑器的每个主题里都可读 (3-Probe Debugger Q226 A, T293): 其背景是 Ace 页面的琥珀色 (#FFD600) 混入主题背景, 正文对比度保持
 * 4.5:1, 在背景上可读 (4.5:1) 的语法色保持 3:1 以上. 该底色与背景及当前行高亮都不同.
 */
class EditorStopLineColorsTest {

    private val themes = File("src/main/assets-app/editor/theme").listFiles { file -> file.name.endsWith(".json") }!!.sortedBy { it.name }

    @Test
    fun theStopLineKeepsTheTextReadable() {
        assertTrue(themes.size >= 2)
        themes.forEach { file ->
            val theme = EditorTheme.fromJson(file.readText())
            val colors = theme.editorColors
            val background = rgb(colors.editorBackground)
            val band = rgb(colors.debuggingLineBackground)
            val name = file.name
            assertNotEquals(name, background, band)
            assertNotEquals(name, rgb(colors.lineHighlightBackground), band)
            assertTrue("$name: an amber band", band[0] >= band[2] && band[1] >= band[2])
            val text = contrast(rgb(colors.editorForeground), band)
            assertTrue("$name: text %.2f".format(text), text >= 4.5)
            theme.tokenColors.orEmpty().forEach { token ->
                val foreground = token.settings?.foreground ?: return@forEach
                val color = rgb(foreground)
                if (contrast(color, background) < 4.5) return@forEach
                val onBand = contrast(color, band)
                assertTrue("$name: ${token.scope} $foreground %.2f".format(onBand), onBand >= 3.0)
            }
        }
    }

    private fun rgb(color: String): List<Int> {
        val hex = color.removePrefix("#")
        // #RRGGBB, or #RRGGBBAA as in the themes of VS Code. zh-CN: #RRGGBB, 或 VS Code 主题里的 #RRGGBBAA.
        return listOf(0, 2, 4).map { hex.substring(it, it + 2).toInt(16) }
    }

    private fun luminance(rgb: List<Int>): Double {
        val (r, g, b) = rgb.map { value ->
            val c = value / 255.0
            if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: List<Int>, b: List<Int>): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

}
