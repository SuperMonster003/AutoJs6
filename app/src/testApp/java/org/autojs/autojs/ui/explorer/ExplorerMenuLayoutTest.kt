package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Node
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout.MenuItem
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout.Submenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/explorer/ROADMAP.md P7.3 / P7.4 (D20 / D21 / T23): the default template of the file and directory menus, the
 * user's layout laid over it (configuration merge, unknown ids, uninstalled plugins) and the entries of one row.
 *
 * zh-CN: ROADMAP P7.3 / P7.4 (D20 / D21 / T23): 文件菜单与目录菜单的默认模板, 叠加在模板上的用户布局 (配置合并, 未知 id, 已卸载插件)
 * 与某一行的条目.
 */
class ExplorerMenuLayoutTest {

    private val more = ExplorerMenuIds.MORE
    private val zip = ExplorerMenuIds.pluginGroup("org.example.zip")
    private val add = ExplorerMenuIds.pluginItem("org.example.zip", "add")
    private val extract = ExplorerMenuIds.pluginItem("org.example.zip", "extract")

    // A small template of the same shape: three items, a plugin group, "More".
    // zh-CN: 形状相同的小模板: 三个项, 一个插件分组, "更多".
    private val template: List<Node> = listOf(
        Item("a"), Item("b"), Item("c"),
        Group(zip, children = listOf(Item(add), Item(extract))),
        Group(more, children = listOf(Item("m1"), Item("m2"))),
    )

    private fun merge(vararg nodes: Node) = ExplorerMenuLayout.merge(ExplorerMenuCustomization(nodes.toList()), template)

    @Test
    fun theTemplateKeepsTheFormerOrderWithPluginsAndMoreAtTheEnd() {
        val nodes = ExplorerMenuLayout.template(
            listOf(
                ExplorerMenuLayout.PluginGroup("io.autojs4", ExplorerMenuLayout.AUTOJS4_ITEMS),
                ExplorerMenuLayout.PluginGroup("org.example.zip", listOf(add, extract, add)),
                ExplorerMenuLayout.PluginGroup("org.example.none", emptyList()),
            ),
        )
        assertEquals(ExplorerMenuLayout.FIRST_LEVEL.map(::Item), nodes.take(ExplorerMenuLayout.FIRST_LEVEL.size))
        assertEquals(
            listOf(
                Group(ExplorerMenuIds.pluginGroup("io.autojs4"), children = ExplorerMenuLayout.AUTOJS4_ITEMS.map(::Item)),
                Group(zip, children = listOf(Item(add), Item(extract))),
                Group(more, children = listOf("action_version_history", "action_send", "action_open_by_other_apps", "action_customize_menu").map(::Item)),
            ),
            nodes.drop(ExplorerMenuLayout.FIRST_LEVEL.size),
        )
        // The three items D20 moves into "More" are no first-level items any more.
        // zh-CN: D20 移入 "更多" 的三项不再是一级项.
        assertTrue(ExplorerMenuLayout.FIRST_LEVEL.none { it in ExplorerMenuLayout.MORE_ITEMS })
    }

    @Test
    fun everyItemOfTheMenuResourcesHasItsPlaceInTheTemplate() {
        val placed = ExplorerMenuLayout.FIRST_LEVEL + ExplorerMenuLayout.MORE_ITEMS + ExplorerMenuLayout.AUTOJS4_ITEMS
        assertEquals(placed.size, placed.toSet().size)
        val declared = listOf("menu_script_options.xml", "menu_dir_options.xml").flatMap { name ->
            Regex("@\\+id/(\\w+)").findAll(menuResource(name).readText()).map { it.groupValues[1] }.toList()
        }.toSet()
        // Each item of the two menus is placed by the template, and the template names no item the menus lack.
        // zh-CN: 两个菜单中的每一项都由模板安排位置, 模板也不包含菜单中没有的项.
        assertEquals(declared, placed.toSet())
        assertTrue("action_install_autojs4_runtime" !in declared)
    }

    @Test
    fun theDefaultLayoutIsTheTemplate() {
        assertEquals(template, ExplorerMenuLayout.merge(ExplorerMenuCustomization.DEFAULT, template))
    }

    @Test
    fun aNewPluginShowsUpAsItsOwnGroupBeforeMore() {
        val merged = merge(Item("b"), Item("a"), Item("c"), Group(more, children = listOf(Item("m2"), Item("m1"))))
        assertEquals(
            listOf(
                Item("b"), Item("a"), Item("c"),
                Group(zip, children = listOf(Item(add), Item(extract))),
                Group(more, children = listOf(Item("m2"), Item("m1"))),
            ),
            merged,
        )
    }

    @Test
    fun aNewActionJoinsTheGroupOfItsPluginWhereverTheUserPutIt() {
        val mine = "group:user:mine"
        val merged = merge(
            Group(mine, "Mine", children = listOf(Group(zip, "Archive", children = listOf(Item(add))))),
            Item("a"), Item("b"), Item("c"),
            Group(more, children = listOf(Item("m1"), Item("m2"))),
        )
        assertEquals(
            Group(mine, "Mine", children = listOf(Group(zip, "Archive", children = listOf(Item(add), Item(extract))))),
            merged.first(),
        )
        assertEquals(5, merged.size)
    }

    @Test
    fun aNewItemFollowsItsPredecessorAlsoWhenThatWasMovedIntoAGroup() {
        val mine = "group:user:mine"
        val merged = merge(
            Group(mine, "Mine", children = listOf(Item("b"))),
            Item("a"),
            Group(zip, children = listOf(Item(add), Item(extract))),
            Group(more, children = listOf(Item("m1"), Item("m2"))),
        )
        assertEquals(listOf(mine, "c", "a", zip, more), merged.map { it.id })
    }

    @Test
    fun theCrossPaneItemsFollowTheirCounterpartsInALayoutSavedBeforeThem() {
        // docs/multi-column/ROADMAP.md T56 / T57: a layout saved before P6.2, with "Copy to" moved into a group of the user.
        // zh-CN: docs/multi-column/ROADMAP.md T56 / T57: P6.2 之前保存的布局, 其中 "复制到" 被移入用户分组.
        val crossPane = setOf("action_copy_to_other_pane", "action_move_to_other_pane")
        val real = ExplorerMenuLayout.template(emptyList())
        assertEquals(1, ExplorerMenuLayout.FIRST_LEVEL.indexOf("action_copy_to_other_pane") - ExplorerMenuLayout.FIRST_LEVEL.indexOf("action_copy_to"))
        assertEquals(1, ExplorerMenuLayout.FIRST_LEVEL.indexOf("action_move_to_other_pane") - ExplorerMenuLayout.FIRST_LEVEL.indexOf("action_move_to"))
        val mine = "group:user:mine"
        val saved = listOf<Node>(Group(mine, "Mine", children = listOf(Item("action_copy_to")))) +
            real.filter { it.id != "action_copy_to" && it.id !in crossPane }
        val merged = ExplorerMenuLayout.merge(ExplorerMenuCustomization(saved), real)
        // The group of the user stays as it is; the new item follows the group that holds its counterpart, as any new
        // item does (aNewItemFollowsItsPredecessorAlsoWhenThatWasMovedIntoAGroup).
        // zh-CN: 用户的分组保持原样; 新项跟在包含其对应项的分组之后, 与其他新项相同 (aNewItemFollowsItsPredecessorAlsoWhenThatWasMovedIntoAGroup).
        assertEquals(Group(mine, "Mine", children = listOf(Item("action_copy_to"))), merged.first())
        val ids = merged.map { it.id }
        assertEquals(listOf(mine, "action_copy_to_other_pane"), ids.take(2))
        assertEquals(ids.indexOf("action_move_to") + 1, ids.indexOf("action_move_to_other_pane"))
        assertEquals(1, ids.count { it == "action_copy_to_other_pane" })
    }

    @Test
    fun unknownIdsAndUninstalledPluginsStayButDoNotShow() {
        val gone = ExplorerMenuIds.pluginItem("org.example.gone", "x")
        val goneGroup = ExplorerMenuIds.pluginGroup("org.example.gone")
        val merged = merge(
            Item("action_removed_later"),
            Group(goneGroup, children = listOf(Item(gone))),
            Item("a"), Item("b", hidden = true), Item("c"),
            Group(zip, children = listOf(Item(add), Item(extract))),
            Group(more, children = listOf(Item("m1"), Item("m2"))),
        )
        // The stored nodes stay (the layout comes back when the plugin is installed again).
        // zh-CN: 保存的节点保留 (重新安装插件后布局恢复).
        assertEquals(listOf("action_removed_later", goneGroup, "a", "b", "c", zip, more), merged.map { it.id })
        val available = setOf("a", "b", "c", add, "m1", "m2")
        assertEquals(
            listOf(MenuItem("a"), MenuItem("c"), Submenu(zip, null, listOf(MenuItem(add))), Submenu(more, null, listOf(MenuItem("m1"), MenuItem("m2")))),
            ExplorerMenuLayout.resolve(merged, available),
        )
    }

    @Test
    fun aRowShowsWhatItHasAndDropsEmptyOrHiddenGroups() {
        val mine = "group:user:mine"
        val tree = listOf(
            Item("a"),
            Group(mine, "Mine", children = listOf(Item("b"), Group(zip, children = listOf(Item(add))))),
            Group(more, hidden = true, children = listOf(Item("m1"))),
        )
        assertEquals(
            listOf(MenuItem("a"), Submenu(mine, "Mine", listOf(MenuItem("b"), Submenu(zip, null, listOf(MenuItem(add)))))),
            ExplorerMenuLayout.resolve(tree, setOf("a", "b", add, "m1")),
        )
        // A directory row without "b" and the plugin action: the group is left empty and goes away.
        // zh-CN: 没有 "b" 与插件动作的目录行: 分组变空并消失.
        assertEquals(listOf(MenuItem("a")), ExplorerMenuLayout.resolve(tree, setOf("a", "m1")))
        assertEquals(listOf("a", "b", add), ExplorerMenuLayout.itemIds(ExplorerMenuLayout.resolve(tree, setOf("a", "b", add))))
    }

    private fun menuResource(name: String): File = listOf("src/main/res/menu", "app/src/main/res/menu", "src/app/res/menu", "app/src/app/res/menu")
        .map { File(it, name) }
        .first { it.isFile }
}
