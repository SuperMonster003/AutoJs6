package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Companion.MAX_DEPTH
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Node

/**
 * The edits of the page "Customize menu items" (docs/explorer/ROADMAP.md D20 / T23) on a menu tree: rows to show, moving
 * (dragging and "Move to"), hiding, and creating, renaming and deleting groups, all within [MAX_DEPTH] levels. Every edit
 * returns a new tree; nodes that are not shown (unknown items, see [rows]) keep their place. Plain Kotlin without Android
 * types.
 *
 * zh-CN: 页面 "自定义菜单项" (docs/explorer/ROADMAP.md D20 / T23) 对菜单树的编辑: 要显示的行, 移动 (拖动与 "移到"), 隐藏, 以及分组的新建,
 * 重命名与删除, 均在 [MAX_DEPTH] 级之内. 每次编辑返回新树; 不显示的节点 (未知的项, 见 [rows]) 保持原位. 纯 Kotlin, 不依赖 Android 类型.
 */
object ExplorerMenuTreeEditor {

    /**
     * One row of the page: [node] at [depth] (1 = the first level) inside group [parentId] (null = the first level).
     * zh-CN: 页面中的一行: 位于 [depth] 级 (1 = 一级菜单), 在分组 [parentId] 内 (null = 一级菜单) 的 [node].
     */
    data class Row(val node: Node, val depth: Int, val parentId: String?)

    /**
     * The rows to show: items in [known] and the groups that are the user's own or hold a shown node, depth first; the
     * children of [collapsed] groups are left out.
     * zh-CN: 要显示的行: [known] 中的项, 以及用户自建或包含可显示节点的分组, 深度优先; [collapsed] 分组的子节点不列出.
     */
    @JvmStatic
    fun rows(tree: List<Node>, known: Set<String>, collapsed: Set<String> = emptySet()): List<Row> {
        val rows = ArrayList<Row>()
        fun walk(nodes: List<Node>, depth: Int, parentId: String?) {
            nodes.filter { isShown(it, known) }.forEach { node ->
                rows += Row(node, depth, parentId)
                if (node is Group && node.id !in collapsed) walk(node.children, depth + 1, node.id)
            }
        }
        walk(tree, 1, null)
        return rows
    }

    /** Whether [node] has a row ([rows]). zh-CN: [node] 是否有对应的行 ([rows]). */
    @JvmStatic
    fun isShown(node: Node, known: Set<String>): Boolean = when (node) {
        is Item -> node.id in known
        is Group -> ExplorerMenuIds.isUserGroup(node.id) || node.children.any { isShown(it, known) }
    }

    @JvmStatic
    fun find(tree: List<Node>, id: String): Node? {
        tree.forEach { node ->
            if (node.id == id) return node
            if (node is Group) find(node.children, id)?.let { return it }
        }
        return null
    }

    /** The group holding [id], null for the first level or when [id] is not in [tree]. zh-CN: 包含 [id] 的分组, 一级或不在树中时为 null. */
    @JvmStatic
    fun parentOf(tree: List<Node>, id: String): String? {
        fun walk(nodes: List<Node>, parent: String?): String? {
            nodes.forEach { node ->
                if (node.id == id) return parent
                if (node is Group) walk(node.children, node.id)?.let { return it }
            }
            return null
        }
        return walk(tree, null)
    }

    /** The level of [id] (1 = the first level), 0 when it is not in [tree]. zh-CN: [id] 所在级 (1 = 一级), 不在树中时为 0. */
    @JvmStatic
    fun depthOf(tree: List<Node>, id: String): Int {
        fun walk(nodes: List<Node>, depth: Int): Int {
            nodes.forEach { node ->
                if (node.id == id) return depth
                if (node is Group) walk(node.children, depth + 1).takeIf { it > 0 }?.let { return it }
            }
            return 0
        }
        return walk(tree, 1)
    }

    /**
     * Levels [node] takes: 1 for an item, a group its own level and at least one for its items.
     * zh-CN: [node] 占用的级数: 项为 1, 分组为自身一级加至少一级子项.
     */
    @JvmStatic
    fun height(node: Node): Int = when (node) {
        is Item -> 1
        is Group -> 1 + (node.children.maxOfOrNull(::height) ?: 1)
    }

    /**
     * Whether [node] can go into group [parentId] (null = the first level) within [MAX_DEPTH] levels, and not into
     * itself.
     * zh-CN: [node] 能否放入分组 [parentId] (null = 一级菜单) 而不超过 [MAX_DEPTH] 级, 且不放入自身.
     */
    @JvmStatic
    fun canPlace(tree: List<Node>, node: Node, parentId: String?): Boolean {
        if (parentId == null) return height(node) <= MAX_DEPTH
        if (parentId == node.id || (node is Group && find(node.children, parentId) != null)) return false
        val parent = find(tree, parentId) as? Group ?: return false
        return depthOf(tree, parent.id) + height(node) <= MAX_DEPTH
    }

    /** [tree] without node [id]. zh-CN: 去掉节点 [id] 后的 [tree]. */
    @JvmStatic
    fun remove(tree: List<Node>, id: String): List<Node> = tree.mapNotNull { node ->
        when {
            node.id == id -> null
            node is Group -> node.copy(children = remove(node.children, id))
            else -> node
        }
    }

    /** [tree] with [node] at [index] of group [parentId] (null = the first level). zh-CN: 把 [node] 放到分组 [parentId] 的 [index] 处. */
    @JvmStatic
    fun insert(tree: List<Node>, parentId: String?, index: Int, node: Node): List<Node> {
        if (parentId == null) return tree.toMutableList().apply { add(index.coerceIn(0, size), node) }
        return tree.map { child ->
            when {
                child !is Group -> child
                child.id == parentId -> child.copy(children = child.children.toMutableList().apply { add(index.coerceIn(0, size), node) })
                else -> child.copy(children = insert(child.children, parentId, index, node))
            }
        }
    }

    private fun indexIn(tree: List<Node>, parentId: String?, id: String): Int {
        val siblings = if (parentId == null) tree else (find(tree, parentId) as? Group)?.children.orEmpty()
        return siblings.indexOfFirst { it.id == id }
    }

    /**
     * Drops node [id] after the row of [anchorId] (null: at the top). With [into] and a group anchor that can hold the
     * node, it becomes the first node of that group; otherwise it follows the anchor in the anchor's group, or in the
     * nearest enclosing group that keeps it within [MAX_DEPTH] levels.
     * zh-CN: 把节点 [id] 放到 [anchorId] 所在行之后 (null: 放在最前). [into] 且锚点是能容纳该节点的分组时, 它成为该分组的第一个节点;
     * 否则排在锚点之后 (同一分组内), 或排在不超过 [MAX_DEPTH] 级的最近外层分组中.
     */
    @JvmStatic
    fun moveAfter(tree: List<Node>, id: String, anchorId: String?, into: Boolean): List<Node> {
        val node = find(tree, id) ?: return tree
        if (anchorId == id) return tree
        val rest = remove(tree, id)
        if (anchorId == null) return insert(rest, null, 0, node)
        // An anchor inside the moved group has no place left.
        // zh-CN: 位于被移动分组内部的锚点已无位置可言.
        val anchor = find(rest, anchorId) ?: return tree
        if (into && anchor is Group && canPlace(rest, node, anchor.id)) return insert(rest, anchor.id, 0, node)
        var sibling = anchor.id
        while (true) {
            val parent = parentOf(rest, sibling)
            if (parent == null || canPlace(rest, node, parent)) {
                return insert(rest, parent, indexIn(rest, parent, sibling) + 1, node)
            }
            sibling = parent
        }
    }

    /**
     * Moves node [id] to the end of group [groupId] (null = the first level); null when it cannot go there.
     * zh-CN: 把节点 [id] 移到分组 [groupId] (null = 一级菜单) 的末尾; 不能放入时为 null.
     */
    @JvmStatic
    fun moveInto(tree: List<Node>, id: String, groupId: String?): List<Node>? {
        val node = find(tree, id) ?: return null
        val rest = remove(tree, id)
        if (!canPlace(rest, node, groupId)) return null
        val size = if (groupId == null) rest.size else (find(rest, groupId) as Group).children.size
        return insert(rest, groupId, size, node)
    }

    /**
     * The groups node [id] can be moved into ([moveInto]) besides the first level, depth first.
     * zh-CN: 节点 [id] 除一级菜单外可移入 ([moveInto]) 的分组, 深度优先.
     */
    @JvmStatic
    fun targets(tree: List<Node>, id: String, known: Set<String>): List<Group> {
        val node = find(tree, id) ?: return emptyList()
        val rest = remove(tree, id)
        return rows(rest, known).mapNotNull { it.node as? Group }.filter { it.id != parentOf(tree, id) && canPlace(rest, node, it.id) }
    }

    @JvmStatic
    fun setHidden(tree: List<Node>, id: String, hidden: Boolean): List<Node> = tree.map { node ->
        when {
            node.id == id -> when (node) {
                is Item -> node.copy(hidden = hidden)
                is Group -> node.copy(hidden = hidden)
            }
            node is Group -> node.copy(children = setHidden(node.children, id, hidden))
            else -> node
        }
    }

    /**
     * [tree] with a new empty group at the end of group [parentId] (null = the first level), or null when it cannot go
     * there.
     * zh-CN: 在分组 [parentId] (null = 一级菜单) 末尾新建一个空分组; 不能放入时为 null.
     */
    @JvmStatic
    fun addGroup(tree: List<Node>, group: Group, parentId: String?): List<Node>? {
        if (find(tree, group.id) != null || !canPlace(tree, group, parentId)) return null
        val size = if (parentId == null) tree.size else (find(tree, parentId) as Group).children.size
        return insert(tree, parentId, size, group)
    }

    /** [tree] with group [id] titled [title] (null: its default title). zh-CN: 把分组 [id] 的标题改为 [title] (null: 默认标题). */
    @JvmStatic
    fun rename(tree: List<Node>, id: String, title: String?): List<Node> = tree.map { node ->
        when {
            node !is Group -> node
            node.id == id -> node.copy(title = ExplorerMenuCustomization.normalizeTitle(title))
            else -> node.copy(children = rename(node.children, id, title))
        }
    }

    /**
     * [tree] without group [id]; its nodes take its place in its parent, so no item is lost.
     * zh-CN: 删除分组 [id]; 其中的节点在父分组中占据它的位置, 不丢失任何项.
     */
    @JvmStatic
    fun deleteGroup(tree: List<Node>, id: String): List<Node> = tree.flatMap { node ->
        when {
            node.id == id && node is Group -> node.children
            node is Group -> listOf(node.copy(children = deleteGroup(node.children, id)))
            else -> listOf(node)
        }
    }

    /** A user group id not used in [tree]. zh-CN: [tree] 中未使用的用户分组 id. */
    @JvmStatic
    fun newGroupId(tree: List<Node>, seed: Long): String {
        var n = seed and Long.MAX_VALUE
        while (true) {
            val id = ExplorerMenuIds.userGroup(n.toString(36))
            if (find(tree, id) == null) return id
            n++
        }
    }
}
