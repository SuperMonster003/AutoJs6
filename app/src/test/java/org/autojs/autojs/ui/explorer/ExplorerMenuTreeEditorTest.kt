package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Node
import org.autojs.autojs.ui.explorer.ExplorerMenuTreeEditor.Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P7.4 (D20 / T23): the edits of the page "Customize menu items": rows, dragging, "Move to",
 * hiding and the groups, within three levels; nodes that are not shown keep their place.
 *
 * zh-CN: ROADMAP P7.4 (D20 / T23): 页面 "自定义菜单项" 的编辑: 行, 拖动, "移到", 隐藏与分组, 均在三级之内; 不显示的节点保持原位.
 */
class ExplorerMenuTreeEditorTest {

    private val u1 = "group:user:1"
    private val u2 = "group:user:2"
    private val gone = ExplorerMenuIds.pluginItem("org.example.gone", "x")

    private val tree: List<Node> = listOf(
        Item("a"),
        Group(u1, "One", children = listOf(Item("b"), Item(gone), Group(u2, "Two", children = listOf(Item("c"))))),
        Item("d", hidden = true),
        Group(ExplorerMenuIds.MORE, children = listOf(Item("m"))),
    )
    private val known = setOf("a", "b", "c", "d", "m")

    @Test
    fun rowsListTheKnownNodesDepthFirst() {
        assertEquals(
            listOf(Row(tree[0], 1, null), Row(tree[1], 1, null), Row(Item("b"), 2, u1), Row((tree[1] as Group).children[2], 2, u1),
                Row(Item("c"), 3, u2), Row(tree[2], 1, null), Row(tree[3], 1, null), Row(Item("m"), 2, ExplorerMenuIds.MORE)),
            ExplorerMenuTreeEditor.rows(tree, known),
        )
        // Collapsed groups hide their nodes; a group without known nodes is shown only when it is the user's own.
        // zh-CN: 收起的分组隐藏其节点; 没有已知节点的分组只有用户自建时才显示.
        assertEquals(listOf("a", u1, "d", ExplorerMenuIds.MORE), ExplorerMenuTreeEditor.rows(tree, known, setOf(u1, ExplorerMenuIds.MORE)).map { it.node.id })
        assertEquals(listOf(u1, u2), ExplorerMenuTreeEditor.rows(tree, emptySet()).map { it.node.id })
    }

    @Test
    fun levelsAndHeights() {
        assertEquals(3, ExplorerMenuTreeEditor.depthOf(tree, "c"))
        assertEquals(u2, ExplorerMenuTreeEditor.parentOf(tree, "c"))
        assertNull(ExplorerMenuTreeEditor.parentOf(tree, "a"))
        assertEquals(0, ExplorerMenuTreeEditor.depthOf(tree, "zz"))
        assertEquals(3, ExplorerMenuTreeEditor.height(tree[1]))
        assertEquals(2, ExplorerMenuTreeEditor.height(Group("group:user:empty")))
        // A group with a subgroup cannot go into a group; an item can go to the third level.
        // zh-CN: 含子分组的分组不能放入分组; 项可以放到第三级.
        assertFalse(ExplorerMenuTreeEditor.canPlace(tree, tree[1], ExplorerMenuIds.MORE))
        assertTrue(ExplorerMenuTreeEditor.canPlace(tree, Item("a"), u2))
        assertFalse(ExplorerMenuTreeEditor.canPlace(tree, Group("group:user:new"), u2))
        assertFalse(ExplorerMenuTreeEditor.canPlace(tree, tree[1], u2))
    }

    @Test
    fun droppingBelowAnOpenGroupPutsTheNodeFirstInIt() {
        val moved = ExplorerMenuTreeEditor.moveAfter(tree, "a", ExplorerMenuIds.MORE, into = true)
        assertEquals(listOf("a", "m"), (moved.last() as Group).children.map { it.id })
        // Without "into" (a collapsed group) it follows the group.
        // zh-CN: 不带 into (收起的分组) 时排在分组之后.
        val after = ExplorerMenuTreeEditor.moveAfter(tree, "a", ExplorerMenuIds.MORE, into = false)
        assertEquals(listOf(u1, "d", ExplorerMenuIds.MORE, "a"), after.map { it.id })
    }

    @Test
    fun droppingBelowAnItemFollowsItInItsGroup() {
        val moved = ExplorerMenuTreeEditor.moveAfter(tree, "m", "b", into = false)
        // The hidden node of an uninstalled plugin keeps its place behind "b".
        // zh-CN: 已卸载插件的隐藏节点保持在 "b" 之后的位置.
        assertEquals(listOf("b", "m", gone, u2), (moved[1] as Group).children.map { it.id })
        assertEquals(emptyList<Node>(), (moved.last() as Group).children)
        assertEquals(listOf("a"), ExplorerMenuTreeEditor.moveAfter(listOf(Item("a")), "a", null, into = false).map { it.id })
    }

    @Test
    fun aDropThatWouldOpenAFourthLevelGoesUp() {
        // Group u1 (three levels) dropped below "c" (third level): it lands on the first level after the group holding "c".
        // zh-CN: 分组 u1 (三级) 放在 "c" (第三级) 之下: 落到一级菜单, 排在包含 "c" 的分组之后.
        val flat = listOf(Item("a"), Group("group:user:3", children = listOf(Group(u2, children = listOf(Item("c"))))), Group(u1, children = listOf(Group("group:user:4", children = listOf(Item("b"))))))
        val moved = ExplorerMenuTreeEditor.moveAfter(flat, u1, "c", into = false)
        assertEquals(listOf("a", "group:user:3", u1), moved.map { it.id })
        // A group dropped into a group as its first node when it fits.
        // zh-CN: 能容纳时分组作为第一个节点放入另一分组.
        val small = listOf(Group(u1, children = listOf(Item("b"))), Group(u2, children = listOf(Item("c"))))
        assertEquals(listOf(u2, "b"), (ExplorerMenuTreeEditor.moveAfter(small, u2, u1, into = true).single() as Group).children.map { it.id })
    }

    @Test
    fun moveToOffersTheGroupsThatFit() {
        assertEquals(listOf(u2, ExplorerMenuIds.MORE), ExplorerMenuTreeEditor.targets(tree, "b", known).map { it.id })
        assertEquals(listOf(ExplorerMenuIds.MORE), ExplorerMenuTreeEditor.targets(tree, u2, known).map { it.id })
        assertEquals(emptyList<String>(), ExplorerMenuTreeEditor.targets(tree, u1, known).map { it.id })
        val moved = ExplorerMenuTreeEditor.moveInto(tree, "c", null)!!
        assertEquals(listOf("a", u1, "d", ExplorerMenuIds.MORE, "c"), moved.map { it.id })
        assertNull(ExplorerMenuTreeEditor.moveInto(tree, u1, ExplorerMenuIds.MORE))
    }

    @Test
    fun hidingRenamingAndGroups() {
        assertTrue(ExplorerMenuTreeEditor.find(ExplorerMenuTreeEditor.setHidden(tree, "c", true), "c")!!.hidden)
        assertFalse(ExplorerMenuTreeEditor.find(ExplorerMenuTreeEditor.setHidden(tree, "d", false), "d")!!.hidden)
        assertTrue(ExplorerMenuTreeEditor.find(ExplorerMenuTreeEditor.setHidden(tree, u1, true), u1)!!.hidden)
        assertEquals("New name", (ExplorerMenuTreeEditor.find(ExplorerMenuTreeEditor.rename(tree, u2, " New\nname "), u2) as Group).title)
        assertNull((ExplorerMenuTreeEditor.find(ExplorerMenuTreeEditor.rename(tree, u2, null), u2) as Group).title)

        // Deleting a group hands its nodes to its parent, in place.
        // zh-CN: 删除分组时其节点原位交给父分组.
        val deleted = ExplorerMenuTreeEditor.deleteGroup(tree, u1)
        assertEquals(listOf("a", "b", gone, u2, "d", ExplorerMenuIds.MORE), deleted.map { it.id })

        val id = ExplorerMenuTreeEditor.newGroupId(tree, 1L)
        assertTrue(ExplorerMenuIds.isUserGroup(id))
        assertEquals("group:user:1", ExplorerMenuIds.userGroup("1"))
        // "group:user:1" and "group:user:2" are taken, so the next one is used.
        // zh-CN: "group:user:1" 与 "group:user:2" 已被占用, 因此使用下一个.
        assertEquals("group:user:3", id)
        val added = ExplorerMenuTreeEditor.addGroup(tree, Group(id, "New"), u1)!!
        assertEquals(id, (added[1] as Group).children.last().id)
        assertNull(ExplorerMenuTreeEditor.addGroup(tree, Group("group:user:x", "Deep"), u2))
        assertNull(ExplorerMenuTreeEditor.addGroup(tree, Group(u2, "Again"), null))
    }
}
