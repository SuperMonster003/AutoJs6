package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.pref.SettingsJson

/**
 * The user's layout of the file and directory menus of the file manager (docs/explorer/ROADMAP.md D20 / T23): a tree of
 * menu items and groups (a group is a submenu), stored as the JSON setting `ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION`
 * through [CODEC] (category "File manager", exported with the settings). An empty tree ([DEFAULT]) means the default
 * layout; [ExplorerMenuLayout.merge] lays a stored tree over the default template, so items and plugins added later still
 * show up.
 *
 * Nodes have stable ids ([ExplorerMenuIds]): a host item is the resource name of its menu id (`action_send`), a plugin
 * action is `plugin:<package>/<action id>`, a group starts with `group:`. Nodes whose item is unknown at the moment (an
 * uninstalled plugin, an item a later version removed) stay in the tree and are not shown. The menu has at most
 * [MAX_DEPTH] levels: the first level and two levels of submenus.
 *
 * Decoding is lenient: malformed nodes, repeated ids and nodes beyond [MAX_NODES] are dropped, and a group that would
 * open a fourth level hands its items to its parent. Plain Kotlin without Android types.
 *
 * zh-CN: 文件管理器文件菜单与目录菜单的用户布局 (docs/explorer/ROADMAP.md D20 / T23): 由菜单项与分组 (分组即子菜单) 组成的树, 经 [CODEC]
 * 存为 JSON 设置 `ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION` (分类 "文件管理器", 随设置导出). 空树 ([DEFAULT]) 表示默认布局;
 * [ExplorerMenuLayout.merge] 把保存的树叠加到默认模板上, 之后新增的菜单项与插件仍会出现.
 *
 * 节点使用稳定 id ([ExplorerMenuIds]): 宿主项为菜单 id 的资源名 (`action_send`), 插件动作为 `plugin:<包名>/<动作 id>`, 分组以 `group:`
 * 开头. 当前未知的节点 (已卸载的插件, 后续版本移除的菜单项) 保留在树中但不显示. 菜单最多 [MAX_DEPTH] 级: 一级菜单加两级子菜单.
 *
 * 解码是宽松的: 格式不对的节点, 重复的 id 与超出 [MAX_NODES] 的节点丢弃, 会形成第四级的分组把其中的项交给上一级. 纯 Kotlin, 不依赖 Android 类型.
 */
data class ExplorerMenuCustomization(val nodes: List<Node> = emptyList()) {

    /** Whether this is the default layout (no stored tree). zh-CN: 是否为默认布局 (没有保存的树). */
    val isDefault: Boolean get() = nodes.isEmpty()

    /**
     * A node of the tree: an [Item] or a [Group], hidden from the menu when [hidden].
     * zh-CN: 树的节点: [Item] 或 [Group], [hidden] 时不在菜单中显示.
     */
    sealed interface Node {
        val id: String
        val hidden: Boolean
    }

    /** A menu item. zh-CN: 菜单项. */
    data class Item(override val id: String, override val hidden: Boolean = false) : Node

    /**
     * A group, shown as a submenu titled [title] (null: the default title of the group, such as "More" or the menu name
     * of a plugin).
     * zh-CN: 分组, 显示为标题为 [title] 的子菜单 (null: 分组的默认标题, 例如 "更多" 或插件的一级菜单名).
     */
    data class Group(
        override val id: String,
        val title: String? = null,
        override val hidden: Boolean = false,
        val children: List<Node> = emptyList(),
    ) : Node

    companion object {

        /** Levels of the menu: the first level and two levels of submenus (D20). zh-CN: 菜单级数: 一级菜单加两级子菜单 (D20). */
        const val MAX_DEPTH = 3

        /** Nodes a stored tree keeps at most. zh-CN: 保存的树最多保留的节点数. */
        const val MAX_NODES = 512

        /** Characters a group title keeps at most. zh-CN: 分组标题最多保留的字符数. */
        const val MAX_TITLE_LENGTH = 64

        /** Format version written with the tree. zh-CN: 随树写入的格式版本. */
        const val VERSION = 1

        @JvmField
        val DEFAULT = ExplorerMenuCustomization()

        private const val KEY_VERSION = "version"
        private const val KEY_NODES = "nodes"
        private const val KEY_ID = "id"
        private const val KEY_TITLE = "title"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_CHILDREN = "children"

        /**
         * The JSON form: {"version": 1, "nodes": [...]}, each node {"id", "hidden"?, "title"? and "children"? (groups)}.
         * Decoding throws [SettingsJson.SettingsJsonException] only when the value is neither an object nor an array (the
         * settings import counts that as an invalid value); an array is taken as the nodes.
         * zh-CN: JSON 形式: {"version": 1, "nodes": [...]}, 每个节点 {"id", "hidden"?, "title"? 与 "children"? (分组)}. 只有值既不是对象
         * 也不是数组时解码才抛 [SettingsJson.SettingsJsonException] (设置导入计为无效值); 数组视为节点列表.
         */
        @JvmField
        val CODEC: SettingsJson.Codec<ExplorerMenuCustomization> = object : SettingsJson.Codec<ExplorerMenuCustomization> {

            override fun encode(value: ExplorerMenuCustomization): Any = linkedMapOf<String, Any?>(
                KEY_VERSION to VERSION,
                KEY_NODES to value.nodes.map(::encodeNode),
            )

            override fun decode(json: Any?): ExplorerMenuCustomization {
                val nodes = when (json) {
                    is Map<*, *> -> json[KEY_NODES] as? List<*> ?: emptyList<Any?>()
                    is List<*> -> json
                    else -> throw SettingsJson.SettingsJsonException("Expected a menu customization object, got ${json?.javaClass?.name}")
                }
                return ExplorerMenuCustomization(normalize(nodes.mapNotNull(::decodeNode)))
            }
        }

        private fun encodeNode(node: Node): Map<String, Any?> = linkedMapOf<String, Any?>(KEY_ID to node.id).apply {
            if (node.hidden) put(KEY_HIDDEN, true)
            if (node is Group) {
                node.title?.let { put(KEY_TITLE, it) }
                put(KEY_CHILDREN, node.children.map(::encodeNode))
            }
        }

        private fun decodeNode(json: Any?): Node? {
            val map = json as? Map<*, *> ?: return null
            val id = (map[KEY_ID] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val hidden = map[KEY_HIDDEN] as? Boolean ?: false
            if (!ExplorerMenuIds.isGroup(id)) return Item(id, hidden)
            val children = (map[KEY_CHILDREN] as? List<*>).orEmpty().mapNotNull(::decodeNode)
            return Group(id, normalizeTitle(map[KEY_TITLE] as? String), hidden, children)
        }

        /**
         * A group title as stored: control characters removed, trimmed, at most [MAX_TITLE_LENGTH] characters; null when
         * nothing is left.
         * zh-CN: 存储时的分组标题: 去掉控制字符, 去掉首尾空白, 最多 [MAX_TITLE_LENGTH] 个字符; 什么都不剩时为 null.
         */
        @JvmStatic
        fun normalizeTitle(title: String?): String? = title
            ?.replace(Regex("[\\p{Cc}\\p{Cf}]+"), " ")
            ?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.take(MAX_TITLE_LENGTH)
            ?.takeIf { it.isNotEmpty() }

        /**
         * [nodes] with repeated ids and nodes beyond [MAX_NODES] dropped (the first one wins) and every group within
         * [MAX_DEPTH] levels: a group that would open a fourth level is replaced by the items it holds.
         * zh-CN: 去掉重复 id 与超出 [MAX_NODES] 的节点 (保留首个), 并使每个分组都在 [MAX_DEPTH] 级之内: 会形成第四级的分组由其中的项取代.
         */
        @JvmStatic
        fun normalize(nodes: List<Node>): List<Node> {
            val seen = HashSet<String>()
            fun walk(list: List<Node>, depth: Int): List<Node> = list.flatMap { node ->
                when (node) {
                    is Item -> if (seen.size < MAX_NODES && seen.add(node.id)) listOf(node) else emptyList()
                    is Group -> when {
                        // A group at the last level would hold a fourth level: keep its items in place of it.
                        // zh-CN: 位于最后一级的分组会包含第四级: 用其中的项取代它.
                        depth >= MAX_DEPTH -> walk(node.children, depth)
                        seen.size < MAX_NODES && seen.add(node.id) -> listOf(node.copy(children = walk(node.children, depth + 1)))
                        else -> walk(node.children, depth)
                    }
                }
            }
            return walk(nodes, 1)
        }
    }
}

/**
 * Stable ids of the nodes of [ExplorerMenuCustomization].
 * zh-CN: [ExplorerMenuCustomization] 节点的稳定 id.
 */
object ExplorerMenuIds {

    const val GROUP_PREFIX = "group:"

    /** The preset group "More" (D20). zh-CN: 预置分组 "更多" (D20). */
    const val MORE = "group:more"

    const val PLUGIN_GROUP_PREFIX = "group:plugin:"
    const val USER_GROUP_PREFIX = "group:user:"
    const val PLUGIN_ITEM_PREFIX = "plugin:"

    @JvmStatic
    fun isGroup(id: String) = id.startsWith(GROUP_PREFIX)

    @JvmStatic
    fun isUserGroup(id: String) = id.startsWith(USER_GROUP_PREFIX)

    /** The item of action [actionId] of plugin [packageName]. zh-CN: 插件 [packageName] 的动作 [actionId] 对应的菜单项. */
    @JvmStatic
    fun pluginItem(packageName: String, actionId: String) = "$PLUGIN_ITEM_PREFIX$packageName/$actionId"

    /** The first-level menu of plugin [packageName] (D21). zh-CN: 插件 [packageName] 的一级菜单 (D21). */
    @JvmStatic
    fun pluginGroup(packageName: String) = "$PLUGIN_GROUP_PREFIX$packageName"

    /** A new group the user creates, [token] unique within the tree. zh-CN: 用户新建的分组, [token] 在树中唯一. */
    @JvmStatic
    fun userGroup(token: String) = "$USER_GROUP_PREFIX$token"

    /** The package of a plugin item or plugin group id, or null. zh-CN: 插件项或插件分组 id 中的包名, 不是时为 null. */
    @JvmStatic
    fun packageOf(id: String): String? = when {
        id.startsWith(PLUGIN_GROUP_PREFIX) -> id.removePrefix(PLUGIN_GROUP_PREFIX)
        id.startsWith(PLUGIN_ITEM_PREFIX) -> id.removePrefix(PLUGIN_ITEM_PREFIX).substringBefore('/', "")
        else -> null
    }?.takeIf { it.isNotEmpty() }
}
