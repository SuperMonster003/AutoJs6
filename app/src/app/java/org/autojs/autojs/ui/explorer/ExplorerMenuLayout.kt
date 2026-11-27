package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Item
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Node

/**
 * Builds the file and directory menus of the file manager (docs/explorer/ROADMAP.md D20 / D21 / T23): the default
 * template, the user's layout laid over it ([merge]) and the entries to show for one row ([resolve]).
 *
 * Default template: the host items of the first level in their former order ([FIRST_LEVEL]), then one group per plugin
 * (the first-level menu of the plugin, D21; AutoJs4 Runtime first, then by priority), then the preset group "More" at
 * the end ([MORE_ITEMS]: version history, send, open with other apps, customize menu items). The file menu
 * (`menu_script_options.xml`) and the directory menu (`menu_dir_options.xml`) share the template and the layout; each
 * shows the items it has. Ids are the resource names of the menu ids ([ExplorerMenuIds] for plugins and groups).
 *
 * Plain Kotlin without Android types.
 *
 * zh-CN: 构建文件管理器的文件菜单与目录菜单 (docs/explorer/ROADMAP.md D20 / D21 / T23): 默认模板, 叠加在模板上的用户布局 ([merge]),
 * 以及某一行要显示的条目 ([resolve]).
 *
 * 默认模板: 一级菜单的宿主项保持原顺序 ([FIRST_LEVEL]), 之后每个插件一个分组 (插件的一级菜单, D21; AutoJs4 Runtime 在前, 其余按优先级),
 * 最后是预置分组 "更多" ([MORE_ITEMS]: 版本历史, 发送, 用其他应用打开, 自定义菜单项). 文件菜单 (`menu_script_options.xml`) 与目录菜单
 * (`menu_dir_options.xml`) 共用模板与布局, 各自显示自己拥有的项. id 为菜单 id 的资源名 (插件与分组见 [ExplorerMenuIds]).
 *
 * 纯 Kotlin, 不依赖 Android 类型.
 */
object ExplorerMenuLayout {

    /** The item "Customize menu items" (D20). zh-CN: 菜单项 "自定义菜单项" (D20). */
    const val CUSTOMIZE = "action_customize_menu"

    /** "Run with AutoJs4" and "Run with AutoJs4 and compare", held by the host for AutoJs4 Runtime (T24). zh-CN: 宿主为 AutoJs4 Runtime 持有的两项 (T24). */
    const val RUN_WITH_AUTOJS4 = "action_run_with_autojs4"
    const val COMPARE_WITH_AUTOJS4 = "action_compare_with_autojs4"

    /**
     * Host items of the first level, in the order of the former menus (file and directory items merged).
     * zh-CN: 一级菜单的宿主项, 按原菜单的顺序 (文件与目录菜单的项合并).
     */
    @JvmField
    val FIRST_LEVEL: List<String> = listOf(
        "action_info",
        "action_favorite",
        "action_move_to",
        // Shown only with two or more panes, each right after its counterpart (docs/multi-column/ROADMAP.md T13, T56).
        // zh-CN: 仅在两栏及以上时显示, 各自紧跟对应项 (docs/multi-column/ROADMAP.md T13, T56).
        "action_move_to_other_pane",
        "action_copy_to",
        "action_copy_to_other_pane",
        "action_rename",
        "action_delete",
        "action_copy_path",
        "action_timed_task",
        "action_create_shortcut",
        "action_set_as_working_dir",
        "action_build_apk",
        "action_reset",
        "action_edit_by_other_apps",
        "action_run_repeatedly",
        "action_floating_run",
        "action_debug_run",
    )

    /** Items of the preset group "More", in order (D20). zh-CN: 预置分组 "更多" 的项, 按顺序 (D20). */
    @JvmField
    val MORE_ITEMS: List<String> = listOf(
        "action_version_history",
        "action_send",
        "action_open_by_other_apps",
        CUSTOMIZE,
    )

    /** The items of AutoJs4 Runtime (T24). zh-CN: AutoJs4 Runtime 的两项 (T24). */
    @JvmField
    val AUTOJS4_ITEMS: List<String> = listOf(RUN_WITH_AUTOJS4, COMPARE_WITH_AUTOJS4)

    /**
     * The first-level menu of one plugin: its [itemIds] in order (D21).
     * zh-CN: 一个插件的一级菜单: 其中的项按顺序排列 (D21).
     */
    data class PluginGroup(val packageName: String, val itemIds: List<String>) {
        val id: String get() = ExplorerMenuIds.pluginGroup(packageName)
    }

    /**
     * An entry to show: a menu item, or a submenu with its [Submenu.children].
     * zh-CN: 要显示的条目: 菜单项, 或带 [Submenu.children] 的子菜单.
     */
    sealed interface Entry {
        val id: String
    }

    data class MenuItem(override val id: String) : Entry

    /** [title] null: the default title of the group. zh-CN: [title] 为 null 时使用分组的默认标题. */
    data class Submenu(override val id: String, val title: String?, val children: List<Entry>) : Entry

    /**
     * The default template with [pluginGroups] in the order given (the caller puts AutoJs4 Runtime first, then the
     * plugins by priority); plugin groups without items are left out.
     * zh-CN: 默认模板, [pluginGroups] 按给定顺序 (调用方把 AutoJs4 Runtime 放在最前, 其余按优先级); 没有项的插件分组不加入.
     */
    @JvmStatic
    fun template(pluginGroups: List<PluginGroup>): List<Node> = buildList {
        FIRST_LEVEL.forEach { add(Item(it)) }
        pluginGroups.filter { it.itemIds.isNotEmpty() }.distinctBy { it.packageName }.forEach { group ->
            add(Group(group.id, children = group.itemIds.distinct().map(::Item)))
        }
        add(Group(ExplorerMenuIds.MORE, children = MORE_ITEMS.map(::Item)))
    }

    /**
     * [customization] laid over [template]: the stored tree as it is, plus each template node it does not mention, placed
     * where the template puts it (after its preceding sibling, inside the same group when the group is still there). A
     * new plugin thus shows up as its own group before "More", a new action of a plugin at the end of the plugin's group.
     * Nodes of the stored tree that the template lacks stay (see [resolve]).
     * zh-CN: 把 [customization] 叠加到 [template]: 保存的树保持原样, 其中未提到的模板节点按模板的位置放入 (放在模板中的前一个兄弟之后,
     * 所属分组仍在时放在该分组内). 因此新插件作为自己的分组出现在 "更多" 之前, 插件的新动作出现在该插件分组的末尾. 模板没有的保存节点保留 (见 [resolve]).
     */
    @JvmStatic
    fun merge(customization: ExplorerMenuCustomization, template: List<Node>): List<Node> {
        if (customization.isDefault) return template
        val tree = MutableTree(customization.nodes)
        fun visit(nodes: List<Node>, parentId: String?) {
            var previous: String? = null
            nodes.forEach { node ->
                if (tree.contains(node.id)) {
                    if (node is Group) visit(node.children, node.id)
                } else {
                    tree.without(node)?.let { missing -> tree.insertAfterSibling(missing, parentId, previous) }
                }
                if (tree.contains(node.id)) previous = node.id
            }
        }
        visit(template, null)
        return tree.toNodes()
    }

    /**
     * The entries to show for one row: [tree] without hidden nodes, items not in [available] and groups left empty.
     * zh-CN: 某一行要显示的条目: [tree] 去掉隐藏的节点, 不在 [available] 中的项与因此变空的分组.
     */
    @JvmStatic
    fun resolve(tree: List<Node>, available: Set<String>): List<Entry> = tree.mapNotNull { node ->
        when {
            node.hidden -> null
            node is Item -> MenuItem(node.id).takeIf { node.id in available }
            node is Group -> resolve(node.children, available).takeIf { it.isNotEmpty() }?.let { Submenu(node.id, node.title, it) }
            else -> null
        }
    }

    /**
     * The ids of the items in [entries], depth first. zh-CN: [entries] 中各项的 id, 深度优先.
     */
    @JvmStatic
    fun itemIds(entries: List<Entry>): List<String> = entries.flatMap { entry ->
        when (entry) {
            is MenuItem -> listOf(entry.id)
            is Submenu -> itemIds(entry.children)
        }
    }

    /** A mutable copy of a tree for [merge]. zh-CN: 供 [merge] 使用的可变树. */
    private class MutableTree(nodes: List<Node>) {

        private class Slot(var node: Node, val children: MutableList<Slot>?, var parent: Slot?)

        private val root = Slot(Group(""), ArrayList(), null)
        private val index = HashMap<String, Slot>()

        init {
            nodes.forEach { add(root, it) }
        }

        private fun add(parent: Slot, node: Node, at: Int = parent.children!!.size): Slot {
            val slot = Slot(node, if (node is Group) ArrayList() else null, parent)
            parent.children!!.add(at, slot)
            index[node.id] = slot
            if (node is Group) node.children.forEach { add(slot, it) }
            return slot
        }

        fun contains(id: String) = id in index

        /** [node] without the nodes this tree has already, or null when nothing is left. */
        fun without(node: Node): Node? = when (node) {
            is Item -> node.takeUnless { contains(it.id) }
            is Group -> if (contains(node.id)) null else node.children.mapNotNull(::without).takeIf { it.isNotEmpty() }
                ?.let { node.copy(children = it) }
        }

        fun insertAfterSibling(node: Node, parentId: String?, previousId: String?) {
            val parent = parentId?.let(index::get)?.takeIf { it.children != null } ?: root
            val children = parent.children!!
            val previous = previousId?.let(index::get)
            val at = when {
                previous == null -> 0
                // The preceding sibling, or the node holding it, inside the same parent.
                // zh-CN: 同一父节点中的前一个兄弟, 或包含它的节点.
                else -> generateSequence(previous) { it.parent }.firstOrNull { it.parent === parent }
                    ?.let { children.indexOf(it) + 1 } ?: children.size
            }
            add(parent, node, at)
        }

        fun toNodes(): List<Node> = root.children!!.map(::toNode)

        private fun toNode(slot: Slot): Node = when (val node = slot.node) {
            is Item -> node
            is Group -> node.copy(children = slot.children!!.map(::toNode))
        }
    }
}
