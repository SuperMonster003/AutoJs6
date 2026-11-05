package org.autojs.autojs.core.plugin.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * docs/feedback-680/ROADMAP.md P5.4 (Q26 B): the console finds the missing plugin guide line by its text and links "Install"
 * to the plugin install wizard with the listed plugins selected.
 * zh-CN: docs/feedback-680/ROADMAP.md P5.4 (Q26 B): 控制台按文本找到缺插件引导行, 把 "去安装" 链接到预选所列插件的插件安装向导.
 */
class MissingPluginConsoleLinkTest {

    private val template = "脚本需要的插件不可用: %1\$s. %2\$s"

    private val label = "去安装"

    private val openCv = MissingPluginGuide.official("opencv")

    private val a11y = MissingPluginGuide.official("three.adapt.a11y")

    @Test
    fun findsLabelAndPluginsAfterTimestampPrefix() {
        val line = "脚本需要的插件不可用: OpenCV, 3-Adapt A11y. 去安装"
        val text = "12:34:56.789/W: $line"
        val match = MissingPluginConsoleLink.find(text, template, label)
        assertNotNull(match)
        assertEquals(text.length - label.length, match!!.linkStart)
        assertEquals(text.length, match.linkEnd)
        assertEquals(listOf(openCv, a11y), match.packageNames)
    }

    @Test
    fun keepsPackageNamesAndDropsUnknownTitles() {
        val text = "脚本需要的插件不可用: org.example.plugin.demo, Unknown Plugin. 去安装"
        val match = MissingPluginConsoleLink.find(text, template, label)!!
        assertEquals(listOf("org.example.plugin.demo"), match.packageNames)
    }

    @Test
    fun englishTemplateWithRegexCharacters() {
        val template = "The script needs plugins (not available): %1\$s. %2\$s"
        val text = "The script needs plugins (not available): OpenCV. Install"
        val match = MissingPluginConsoleLink.find(text, template, "Install")!!
        assertEquals(text.length - "Install".length, match.linkStart)
        assertEquals(listOf(openCv), match.packageNames)
    }

    @Test
    fun otherLinesStayPlain() {
        assertNull(MissingPluginConsoleLink.find("hello world", template, label))
        // The label alone is not the guide line. zh-CN: 只有标签不构成引导行.
        assertNull(MissingPluginConsoleLink.find("请先去安装 OpenCV", template, label))
        // A line printed in another language. zh-CN: 以其他语言打印的行.
        assertNull(MissingPluginConsoleLink.find("The script needs plugins that are not available: OpenCV. Install", template, label))
    }

    @Test
    fun templatesWithoutBothPlaceholdersInOrderGetNoLink() {
        val text = "Install: OpenCV"
        assertNull(MissingPluginConsoleLink.find(text, "%2\$s: %1\$s", "Install"))
        assertNull(MissingPluginConsoleLink.find("Missing: OpenCV. Install", "Missing: %1\$s. Install", "Install"))
    }

}
