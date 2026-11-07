package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P7.4 (D20 / T23): the JSON form of the menu layout, its lenient decoding and the stable ids.
 *
 * zh-CN: ROADMAP P7.4 (D20 / T23): 菜单布局的 JSON 形式, 宽松解码与稳定 id.
 */
class ExplorerMenuCustomizationTest {

    private val codec = ExplorerMenuCustomization.CODEC

    private fun decode(text: String) = codec.decode(SettingsJson.parse(text))

    private fun encode(value: ExplorerMenuCustomization) = SettingsJson.stringify(codec.encode(value))

    @Test
    fun theDefaultIsTheEmptyTree() {
        assertTrue(ExplorerMenuCustomization.DEFAULT.isDefault)
        assertEquals("{\"version\":1,\"nodes\":[]}", encode(ExplorerMenuCustomization.DEFAULT))
        assertEquals(ExplorerMenuCustomization.DEFAULT, decode("{\"version\":1,\"nodes\":[]}"))
    }

    @Test
    fun aTreeSurvivesTheRoundTrip() {
        val tree = ExplorerMenuCustomization(
            listOf(
                Item("action_rename"),
                Item("action_info", hidden = true),
                Group(
                    "group:user:a", "Tools", children = listOf(
                        Item("plugin:org.example.zip/compress"),
                        Group(ExplorerMenuIds.MORE, hidden = true, children = listOf(Item("action_send"))),
                    ),
                ),
            ),
        )
        val text = encode(tree)
        assertEquals(
            "{\"version\":1,\"nodes\":[{\"id\":\"action_rename\"},{\"id\":\"action_info\",\"hidden\":true}," +
                "{\"id\":\"group:user:a\",\"title\":\"Tools\",\"children\":[{\"id\":\"plugin:org.example.zip/compress\"}," +
                "{\"id\":\"group:more\",\"hidden\":true,\"children\":[{\"id\":\"action_send\"}]}]}]}",
            text,
        )
        assertEquals(tree, decode(text))
    }

    @Test
    fun decodingIsLenient() {
        // Malformed nodes and a repeated id are dropped (the first one wins), an array is taken as the nodes, a blank
        // title reads as the default title.
        val decoded = decode(
            "[{\"id\": \" action_send \"}, {\"title\": \"x\"}, 3, {\"id\": \"action_send\", \"hidden\": true}," +
                " {\"id\": \"group:user:b\", \"title\": \"  \", \"hidden\": \"yes\"}]",
        )
        assertEquals(listOf(Item("action_send"), Group("group:user:b")), decoded.nodes)
        // Neither an object nor an array: the settings import counts it as an invalid value.
        val error = runCatching { decode("\"action_send\"") }.exceptionOrNull()
        assertTrue(error is SettingsJson.SettingsJsonException)
    }

    @Test
    fun groupsStayWithinThreeLevels() {
        // A group at the third level would open a fourth: its items take its place.
        val decoded = decode(
            "{\"nodes\": [{\"id\": \"group:user:a\", \"children\": [{\"id\": \"group:user:b\", \"children\": [" +
                "{\"id\": \"group:user:c\", \"children\": [{\"id\": \"action_send\"}, {\"id\": \"action_info\"}]}, {\"id\": \"action_rename\"}]}]}]}",
        )
        assertEquals(
            listOf(Group("group:user:a", children = listOf(Group("group:user:b", children = listOf(Item("action_send"), Item("action_info"), Item("action_rename")))))),
            decoded.nodes,
        )
    }

    @Test
    fun titlesAreNormalized() {
        assertEquals("A B", ExplorerMenuCustomization.normalizeTitle(" A\n\tB "))
        assertNull(ExplorerMenuCustomization.normalizeTitle(" \u200B "))
        assertEquals(ExplorerMenuCustomization.MAX_TITLE_LENGTH, ExplorerMenuCustomization.normalizeTitle("x".repeat(100))!!.length)
    }

    @Test
    fun idsNameTheirPlugin() {
        assertEquals("plugin:org.example.zip/add", ExplorerMenuIds.pluginItem("org.example.zip", "add"))
        assertEquals("group:plugin:org.example.zip", ExplorerMenuIds.pluginGroup("org.example.zip"))
        assertEquals("org.example.zip", ExplorerMenuIds.packageOf("plugin:org.example.zip/a/b"))
        assertEquals("org.example.zip", ExplorerMenuIds.packageOf("group:plugin:org.example.zip"))
        assertNull(ExplorerMenuIds.packageOf("action_send"))
        assertNull(ExplorerMenuIds.packageOf(ExplorerMenuIds.MORE))
        assertTrue(ExplorerMenuIds.isGroup(ExplorerMenuIds.MORE))
        assertTrue(ExplorerMenuIds.isUserGroup(ExplorerMenuIds.userGroup("k")))
    }
}
