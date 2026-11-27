package org.autojs.autojs.core.plugin.agent

import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentActions
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ThreeStoveAgentHostEntryContractTest {
    private val main = sequenceOf(File("src/main"), File("app/src/main"), File("../app/src/main"))
        .first { File(it, "AndroidManifest.xml").isFile }
    private fun parse(file: File) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(file)
    private fun Element.android(name: String) = getAttributeNS("http://schemas.android.com/apk/res/android", name)

    @Test fun exportedAttachReceiverRequiresPluginPermissionAndCannotReceiveBoot() {
        val document = parse(File(main, "AndroidManifest.xml"))
        // The receiver is host-only and declared in the app flavor manifest (docs/inrt-slim/ROADMAP.md P1.3); the queries stay in main.
        // zh-CN: 该接收器只服务宿主, 声明在 app 风味清单中 (docs/inrt-slim/ROADMAP.md P1.3); 查询仍在 main.
        val receivers = parse(File(main.parentFile, "app/AndroidManifest.xml")).getElementsByTagName("receiver")
        val receiver = (0 until receivers.length).map { receivers.item(it) as Element }
            .single { it.android("name").endsWith(".ThreeStoveAgentAttachRequestReceiver") }
        assertEquals("true", receiver.android("exported"))
        assertEquals(ThreeStoveAgentActions.PLUGIN_PERMISSION, receiver.android("permission"))
        val actions = receiver.getElementsByTagName("action")
        assertEquals(listOf(ThreeStoveAgentActions.ACTION_ATTACH_REQUEST),
            (0 until actions.length).map { (actions.item(it) as Element).android("name") })
        val queries = document.getElementsByTagName("queries").item(0) as Element
        val intents = queries.getElementsByTagName("intent")
        assertTrue((0 until intents.length).map { intents.item(it) as Element }.any { intent ->
            val action = intent.getElementsByTagName("action").item(0) as? Element
            val category = intent.getElementsByTagName("category").item(0) as? Element
            action?.android("name") == ThreeStoveAgentActions.SERVICE_ACTION && category?.android("name") == ThreeStoveAgentActions.SERVICE_CATEGORY
        })
    }

    @Test fun allLocalesCoverAgentPromptsAndPreservePlaceholders() {
        val locales = listOf("values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko",
            "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW")
        // The strings of the plugin settings page live in the app flavor with the plugin center (docs/inrt-slim/ROADMAP.md P6.15).
        // zh-CN: 插件设置页的字符串随插件中心在 app 风味中 (docs/inrt-slim/ROADMAP.md P6.15).
        val translated = locales.associateWith { locale ->
            listOf(main, File(main.parentFile, "app")).flatMap { root ->
                val file = File(root, "res/$locale/strings.xml")
                if (!file.isFile) return@flatMap emptyList()
                val nodes = parse(file).getElementsByTagName("string")
                (0 until nodes.length).map { nodes.item(it) as Element }
                    .filter { it.getAttribute("name").contains("three_stove_agent") }
                    .map { it.getAttribute("name") to it.textContent }
            }.toMap()
        }
        val english = translated.getValue("values")
        // The task page and signer prompts, plus the global log line of a plugin request that ended
        // unhandled (feedback-680 P3.2); unavailable states still open Plugin Center instead of a guide.
        // The summary of the "Open plugin settings" row of its plugin settings page (feedback-680 P12.1).
        assertEquals(setOf("prompt_three_stove_agent_launcher_unavailable", "prompt_three_stove_agent_trust",
            "summary_plugin_settings_page_three_stove_agent",
            "text_three_stove_agent_link_unavailable") + ThreeStoveAgentUnavailableReason.entries.map {
            "text_three_stove_agent_unavailable_" + it.name.lowercase()
        }, english.keys)
        assertEquals(english, translated.getValue("values-en"))
        translated.forEach { (locale, values) ->
            assertEquals(locale, english.keys, values.keys)
            values.forEach { (key, value) ->
                assertEquals("$locale/$key", Regex("%[1-9]\\$[ds]").findAll(english.getValue(key)).map { it.value }.toList(),
                    Regex("%[1-9]\\$[ds]").findAll(value).map { it.value }.toList())
                assertTrue("$locale/$key", value.isNotBlank())
                assertFalse("$locale/$key uses the display name 3-Stove Agent", value.contains("Three Stove Agent"))
            }
        }
    }
}
