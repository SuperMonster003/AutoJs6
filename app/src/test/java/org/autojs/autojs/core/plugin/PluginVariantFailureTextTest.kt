package org.autojs.autojs.core.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * "No available enabled ... plugin variants found" with an unreachable plugin: a label ending with " plugin" does not
 * repeat it, and the service with its connection error replaces the final period (docs/feedback-680/ROADMAP.md P9.5, Q52 B).
 * zh-CN: 有插件连不上时的 "未找到可用且已启用的 ... 插件变体": 以 " plugin" 结尾的标签不再重复, 服务与连接错误取代句末句号
 * (docs/feedback-680/ROADMAP.md P9.5, Q52 B).
 */
class PluginVariantFailureTextTest {

    private val resources = sequenceOf(File("src/main/res"), File("app/src/main/res"), File("../app/src/main/res"))
        .first { File(it, "values/strings.xml").isFile }

    @Test
    fun aLabelEndingWithPluginDropsIt() {
        assertEquals("Pinyin", PluginVariantFailureText.variantsLabel("Pinyin plugin"))
        assertEquals("APK Builder Template", PluginVariantFailureText.variantsLabel("APK Builder Template plugin"))
        assertEquals("OpenCC", PluginVariantFailureText.variantsLabel("OpenCC Plugin "))
    }

    @Test
    fun aLabelWithoutThePluginSuffixStays() {
        assertEquals("Barcode", PluginVariantFailureText.variantsLabel("Barcode"))
        assertEquals("Paddle OCR", PluginVariantFailureText.variantsLabel("Paddle OCR"))
        assertEquals("plugin", PluginVariantFailureText.variantsLabel("plugin"))
        assertEquals("Pluginless", PluginVariantFailureText.variantsLabel("Pluginless"))
    }

    @Test
    fun theConnectionErrorReplacesTheFinalPeriod() {
        val error = IllegalStateException("Timed out binding the plugin service")
        assertEquals(
            "No available enabled Pinyin plugin variants found (*): org.example.pinyin/org.example.pinyin.Service: Timed out binding the plugin service",
            PluginVariantFailureText.withConnectionError(
                "No available enabled Pinyin plugin variants found (*).", "org.example.pinyin", "org.example.pinyin.Service", error,
            ),
        )
        val silent = IllegalStateException()
        assertEquals(
            "Sentence: a/a.B: $silent",
            PluginVariantFailureText.withConnectionError("Sentence", "a", "a.B", silent),
        )
    }

    @Test
    fun everyTranslationReadsWithoutARepeatedPluginOrAPeriodBeforeTheColon() {
        val templates = resources.listFiles { dir -> dir.isDirectory && dir.name.startsWith("values") }!!
            .mapNotNull { dir -> template(File(dir, "strings.xml"))?.let { dir.name to it } }
            .toMap()
        assertEquals(11, templates.size)
        val error = IllegalStateException("boom")
        templates.forEach { (dir, template) ->
            listOf("Pinyin plugin", "Barcode").forEach { label ->
                val sentence = String.format(Locale.ROOT, template, PluginVariantFailureText.variantsLabel(label), "*")
                val message = PluginVariantFailureText.withConnectionError(sentence, "p", "p.S", error)
                assertTrue("$dir / $label: $message", message.endsWith("(*): p/p.S: boom"))
                // The label adds no "plugin" of its own: the message says it as often as the template does.
                assertEquals("$dir / $label: $message", pluginWords(template), pluginWords(message))
            }
        }
        val english = String.format(Locale.ROOT, templates.getValue("values"), PluginVariantFailureText.variantsLabel("Pinyin plugin"), "*")
        assertEquals("No available enabled Pinyin plugin variants found (*): p/p.S: boom", PluginVariantFailureText.withConnectionError(english, "p", "p.S", error))
        val chinese = String.format(Locale.ROOT, templates.getValue("values-zh"), PluginVariantFailureText.variantsLabel("Pinyin plugin"), "*")
        assertEquals("未找到可用且已启用的 Pinyin 插件变体 (*): p/p.S: boom", PluginVariantFailureText.withConnectionError(chinese, "p", "p.S", error))
        val barcode = String.format(Locale.ROOT, templates.getValue("values-en"), PluginVariantFailureText.variantsLabel("Barcode"), "*")
        assertEquals("No available enabled Barcode plugin variants found (*): p/p.S: boom", PluginVariantFailureText.withConnectionError(barcode, "p", "p.S", error))
    }

    private fun pluginWords(text: String) = Regex("plugin", RegexOption.IGNORE_CASE).findAll(text).count()

    private fun template(file: File): String? {
        if (!file.isFile) return null
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .firstOrNull { it.getAttribute("name") == "error_no_available_enabled_plugin_variants_found" }
            ?.textContent
    }
}
