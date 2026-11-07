package org.autojs.autojs.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.theme.widget.ThemeColorSwitch
import org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Group
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization.Node
import org.autojs.autojs.ui.explorer.ExplorerMenuIds
import org.autojs.autojs.ui.explorer.ExplorerMenuLayout
import org.autojs.autojs.ui.explorer.ExplorerMenuTreeEditor
import org.autojs.autojs.ui.explorer.ExplorerOptionsMenu
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * The page "Customize menu items" (docs/explorer/ROADMAP.md D20 / T23, P7.4): the file and directory menus as one tree.
 * Long press and drag sorts a row (dropped right below an open group it becomes the first node of that group), the
 * switch shows or hides a node, the more button moves, renames or deletes; groups are submenus within three levels.
 * Plugin actions name their plugin and show its icon. Every edit is stored at once ([ExplorerKeys.setMenuCustomization]);
 * the options menu adds a group, restores the default layout or shows the usage.
 *
 * zh-CN: 页面 "自定义菜单项" (docs/explorer/ROADMAP.md D20 / T23, P7.4): 文件菜单与目录菜单的同一棵树. 长按拖动排序 (放在展开分组的
 * 标题正下方即成为该分组的第一个节点), 开关控制显隐, 更多按钮用于移动, 重命名与删除; 分组即子菜单, 最多三级. 插件动作标注来源插件
 * 并显示其图标. 每次编辑立即保存 ([ExplorerKeys.setMenuCustomization]); 选项菜单可新建分组, 恢复默认布局或查看使用说明.
 */
class ExplorerMenuCustomizationFragment : Fragment() {

    private var template: List<Node> = emptyList()
    private var tree: List<Node> = emptyList()
    private var known: Set<String> = emptySet()
    private var autoJs4Package: String? = null
    private val titles = HashMap<String, CharSequence>()
    private val pluginNames = HashMap<String, String>()
    private val collapsed = HashSet<String>()
    private val rows = ArrayList<ExplorerMenuTreeEditor.Row>()
    private val adapter = RowAdapter()
    private var loaded = false

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menu.add(Menu.NONE, R.id.explorer_menu_customization_new_group, 1, R.string.text_explorer_menu_new_group)
            menu.add(Menu.NONE, R.id.explorer_menu_customization_use_default, 2, R.string.dialog_button_use_default)
            menu.add(Menu.NONE, R.id.explorer_menu_customization_usage, 3, R.string.text_usage_instructions)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            if (!loaded) return false
            when (menuItem.itemId) {
                R.id.explorer_menu_customization_new_group -> newGroup(null)
                R.id.explorer_menu_customization_use_default -> confirmUseDefault()
                R.id.explorer_menu_customization_usage -> MaterialDialog.Builder(requireContext())
                    .title(R.string.text_usage_instructions)
                    .content(R.string.text_explorer_menu_customization_usage)
                    .positiveText(R.string.dialog_button_close)
                    .showAdaptive()
                else -> return false
            }
            return true
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_explorer_menu_customization, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val list = view.findViewById<RecyclerView>(R.id.explorer_menu_customization_list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        ItemTouchHelper(DragCallback()).attachToRecyclerView(list)
        requireActivity().addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)
        load()
    }

    override fun onResume() {
        super.onResume()
        // The layout may have changed elsewhere (a settings import) while the page was in the background.
        // zh-CN: 页面在后台时布局可能已在别处改变 (设置导入).
        if (loaded) {
            tree = ExplorerMenuLayout.merge(ExplorerKeys.menuCustomization(), template)
            refreshRows()
        }
    }

    private fun load() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val (actions, autoJs4) = withContext(Dispatchers.IO) {
                // A failed refresh keeps the actions known so far.
                // zh-CN: 刷新失败时沿用已知的动作.
                runCatching { ExplorerActionRegistry.refresh(appContext) }
                ExplorerActionRegistry.fileMenuActions() to ExplorerOptionsMenu.autoJs4Group(appContext)
            }
            prepare(actions, autoJs4)
        }
    }

    private fun prepare(actions: List<ResolvedExplorerAction>, autoJs4: ExplorerMenuLayout.PluginGroup?) {
        val context = context ?: return
        titles.clear()
        pluginNames.clear()
        titles.putAll(hostTitles(context))
        actions.forEach { action ->
            titles[ExplorerOptionsMenu.idOf(action)] = action.menuTitle
            titles.putIfAbsent(ExplorerMenuIds.pluginGroup(action.packageName), action.menuGroupTitle)
            pluginNames.putIfAbsent(action.packageName, action.pluginTitle)
        }
        autoJs4Package = autoJs4?.packageName
        autoJs4?.let {
            titles[it.id] = context.getString(R.string.text_autojs4)
            pluginNames[it.packageName] = AutoJs4RuntimePluginUi.DISPLAY_NAME
        }
        titles[ExplorerMenuIds.MORE] = context.getString(R.string.text_explorer_menu_more)
        template = ExplorerMenuLayout.template(listOfNotNull(autoJs4) + ExplorerOptionsMenu.pluginGroups(actions))
        known = buildSet {
            addAll(ExplorerMenuLayout.FIRST_LEVEL)
            addAll(ExplorerMenuLayout.MORE_ITEMS)
            if (autoJs4 != null) addAll(ExplorerMenuLayout.AUTOJS4_ITEMS)
            actions.forEach { add(ExplorerOptionsMenu.idOf(it)) }
        }
        tree = ExplorerMenuLayout.merge(ExplorerKeys.menuCustomization(), template)
        loaded = true
        refreshRows()
    }

    /** Titles of the host items of both menus, by the resource names of their ids. zh-CN: 两个菜单中宿主项的标题, 以其 id 的资源名为键. */
    private fun hostTitles(context: Context): Map<String, CharSequence> {
        val menu = PopupMenu(context, View(context)).menu
        MenuInflater(context).inflate(R.menu.menu_script_options, menu)
        MenuInflater(context).inflate(R.menu.menu_dir_options, menu)
        val result = LinkedHashMap<String, CharSequence>()
        (0 until menu.size()).map(menu::getItem).forEach { item ->
            runCatching { context.resources.getResourceEntryName(item.itemId) }.getOrNull()?.let { name ->
                item.title?.let { result.putIfAbsent(name, it) }
            }
        }
        return result
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun refreshRows() {
        rows.clear()
        rows.addAll(ExplorerMenuTreeEditor.rows(tree, known, collapsed))
        adapter.notifyDataSetChanged()
    }

    private fun commit(next: List<Node>) {
        tree = next
        ExplorerKeys.setMenuCustomization(if (next == template) ExplorerMenuCustomization.DEFAULT else ExplorerMenuCustomization(next))
        refreshRows()
    }

    private fun titleOf(node: Node): CharSequence = (node as? Group)?.title ?: titles[node.id] ?: node.id

    /** The plugin a node comes from (a plugin action, a plugin group or an AutoJs4 item), or null. zh-CN: 节点来源的插件包名, 没有时为 null. */
    private fun packageOf(node: Node): String? = ExplorerMenuIds.packageOf(node.id)
        ?: autoJs4Package?.takeIf { node.id in ExplorerMenuLayout.AUTOJS4_ITEMS }

    private fun pathOf(id: String): String {
        val names = ArrayList<CharSequence>()
        var current: String? = id
        while (current != null) {
            ExplorerMenuTreeEditor.find(tree, current)?.let { names.add(0, titleOf(it)) }
            current = ExplorerMenuTreeEditor.parentOf(tree, current)
        }
        return names.joinToString(" > ")
    }

    private fun showRowMenu(row: ExplorerMenuTreeEditor.Row, anchor: View) {
        val node = row.node
        val popup = PopupMenu(requireContext(), anchor)
        val menu = popup.menu
        if (node is Group) {
            menu.add(Menu.NONE, R.id.explorer_menu_customization_rename, 1, R.string.text_rename)
            if (row.depth < ExplorerMenuCustomization.MAX_DEPTH - 1) {
                menu.add(Menu.NONE, R.id.explorer_menu_customization_new_group, 2, R.string.text_explorer_menu_new_group)
            }
        }
        menu.add(Menu.NONE, R.id.explorer_menu_customization_move_to, 3, R.string.text_move_to)
        if (node is Group) menu.add(Menu.NONE, R.id.explorer_menu_customization_delete, 4, R.string.text_delete)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.explorer_menu_customization_rename -> rename(node as Group)
                R.id.explorer_menu_customization_new_group -> newGroup(node.id)
                R.id.explorer_menu_customization_move_to -> moveTo(node)
                R.id.explorer_menu_customization_delete -> confirmDelete(node as Group)
            }
            true
        }
        popup.show()
    }

    private fun moveTo(node: Node) {
        val targets = ArrayList<Pair<String?, String>>()
        if (ExplorerMenuTreeEditor.parentOf(tree, node.id) != null) {
            targets += null to getString(R.string.text_explorer_menu_first_level)
        }
        ExplorerMenuTreeEditor.targets(tree, node.id, known).forEach { targets += it.id to pathOf(it.id) }
        if (targets.isEmpty()) {
            ViewUtils.showToast(requireContext(), R.string.text_explorer_menu_too_deep)
            return
        }
        MaterialDialog.Builder(requireContext())
            .title(R.string.text_move_to)
            .items(targets.map { it.second })
            .itemsCallback { _, _, index, _ ->
                val next = ExplorerMenuTreeEditor.moveInto(tree, node.id, targets[index].first)
                if (next == null) ViewUtils.showToast(requireContext(), R.string.text_explorer_menu_too_deep) else commit(next)
            }
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
    }

    private fun newGroup(parentId: String?) {
        MaterialDialog.Builder(requireContext())
            .title(R.string.text_explorer_menu_new_group)
            .input(getString(R.string.text_explorer_menu_group_name), null, false) { _, input ->
                val title = ExplorerMenuCustomization.normalizeTitle(input.toString()) ?: return@input
                val group = Group(ExplorerMenuTreeEditor.newGroupId(tree, System.currentTimeMillis()), title)
                val next = ExplorerMenuTreeEditor.addGroup(tree, group, parentId)
                if (next == null) {
                    ViewUtils.showToast(requireContext(), R.string.text_explorer_menu_too_deep)
                } else {
                    parentId?.let(collapsed::remove)
                    commit(next)
                }
            }
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
    }

    private fun rename(group: Group) {
        MaterialDialog.Builder(requireContext())
            .title(R.string.text_rename)
            .input(getString(R.string.text_explorer_menu_group_name), titleOf(group), false) { _, input ->
                val title = ExplorerMenuCustomization.normalizeTitle(input.toString()) ?: return@input
                // The default title of a preset or plugin group is stored as no title, so it follows the language.
                // zh-CN: 预置分组或插件分组的默认标题存为空, 以便跟随语言.
                commit(ExplorerMenuTreeEditor.rename(tree, group.id, title.takeUnless { it == titles[group.id]?.toString() }))
            }
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
    }

    private fun confirmDelete(group: Group) {
        MaterialDialog.Builder(requireContext())
            .title(R.string.text_delete)
            .content(getString(R.string.text_explorer_menu_delete_group_confirm, titleOf(group)))
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_confirm)
            .onPositive { _, _ ->
                collapsed.remove(group.id)
                commit(ExplorerMenuTreeEditor.deleteGroup(tree, group.id))
            }
            .showAdaptive()
    }

    private fun confirmUseDefault() {
        MaterialDialog.Builder(requireContext())
            .title(R.string.dialog_button_use_default)
            .content(R.string.text_explorer_menu_use_default_confirm)
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_confirm)
            .onPositive { _, _ ->
                collapsed.clear()
                commit(template)
            }
            .showAdaptive()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private inner class RowAdapter : RecyclerView.Adapter<RowHolder>() {
        override fun getItemCount() = rows.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            RowHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_explorer_menu_customization, parent, false))

        override fun onBindViewHolder(holder: RowHolder, position: Int) = holder.bind(rows[position])
    }

    private inner class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon = view.findViewById<ImageView>(R.id.icon)
        private val title = view.findViewById<TextView>(R.id.title)
        private val subtitle = view.findViewById<TextView>(R.id.subtitle)
        private val expand = view.findViewById<ImageView>(R.id.expand)
        private val shown = view.findViewById<ThemeColorSwitch>(R.id.shown)
        private val more = view.findViewById<ImageView>(R.id.more)

        fun bind(row: ExplorerMenuTreeEditor.Row) {
            val node = row.node
            val context = itemView.context
            itemView.setPaddingRelative(dp(8 + INDENT_DP * (row.depth - 1)), 0, dp(4), 0)
            itemView.tag = node.id
            title.text = titleOf(node)
            title.alpha = if (node.hidden) 0.5f else 1f
            val packageName = packageOf(node)
            subtitle.text = when {
                packageName != null -> context.getString(R.string.text_explorer_menu_source, pluginNames[packageName] ?: packageName)
                node.id == ExplorerMenuIds.MORE -> context.getString(R.string.text_explorer_menu_preset_group)
                node is Group -> context.getString(R.string.text_explorer_menu_user_group)
                else -> null
            }
            subtitle.isVisible = subtitle.text.isNotEmpty()
            val pluginIcon = packageName?.let { name ->
                try {
                    context.packageManager.getApplicationIcon(name)
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
            when {
                pluginIcon != null -> {
                    icon.imageTintList = null
                    icon.setImageDrawable(pluginIcon)
                    icon.isVisible = true
                }
                node is Group -> {
                    icon.setImageResource(R.drawable.ic_explorer_folder)
                    icon.imageTintList = context.getColorStateList(R.color.text_color_primary_alpha_70)
                    icon.isVisible = true
                }
                else -> icon.isVisible = false
            }
            expand.isVisible = node is Group
            expand.rotation = if (node.id in collapsed) 0f else 90f
            shown.setOnCheckedChangeListener(null)
            shown.isChecked = !node.hidden
            shown.contentDescription = context.getString(R.string.text_explorer_menu_show_in_menu) + ": " + title.text
            shown.setOnCheckedChangeListener { _, checked -> commit(ExplorerMenuTreeEditor.setHidden(tree, node.id, !checked)) }
            more.setOnClickListener { showRowMenu(row, it) }
            itemView.setOnClickListener {
                if (node is Group) {
                    if (!collapsed.remove(node.id)) collapsed.add(node.id)
                    refreshRows()
                } else {
                    showRowMenu(row, more)
                }
            }
        }
    }

    /**
     * Long press and drag: a group moves with its nodes (they hide while it is dragged); the drop goes through
     * [ExplorerMenuTreeEditor.moveAfter] with the row above as the anchor.
     * zh-CN: 长按拖动: 分组连同其节点一起移动 (拖动期间隐藏其节点); 放下时以上方一行为锚点经 [ExplorerMenuTreeEditor.moveAfter] 处理.
     */
    private inner class DragCallback : ItemTouchHelper.Callback() {

        private var draggedId: String? = null
        private var startPosition = -1
        private var collapsedForDrag = false

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) =
            makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

        override fun isLongPressDragEnabled() = true

        override fun isItemViewSwipeEnabled() = false

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || viewHolder == null) return
            val position = viewHolder.bindingAdapterPosition
            val row = rows.getOrNull(position) ?: return
            draggedId = row.node.id
            startPosition = position
            if (row.node is Group && row.node.id !in collapsed) {
                var count = 0
                while (position + 1 + count < rows.size && rows[position + 1 + count].depth > row.depth) count++
                if (count > 0) {
                    repeat(count) { rows.removeAt(position + 1) }
                    adapter.notifyItemRangeRemoved(position + 1, count)
                }
                collapsed.add(row.node.id)
                collapsedForDrag = true
            }
        }

        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from !in rows.indices || to !in rows.indices) return false
            rows.add(to, rows.removeAt(from))
            adapter.notifyItemMoved(from, to)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            val id = draggedId ?: return
            draggedId = null
            if (collapsedForDrag) {
                collapsed.remove(id)
                collapsedForDrag = false
            }
            val position = rows.indexOfFirst { it.node.id == id }
            if (position == startPosition || position < 0) {
                recyclerView.post { refreshRows() }
                return
            }
            val anchor = rows.getOrNull(position - 1)
            val into = anchor != null && anchor.node is Group && anchor.node.id !in collapsed
            val node = ExplorerMenuTreeEditor.find(tree, id)
            if (into && node != null && !ExplorerMenuTreeEditor.canPlace(ExplorerMenuTreeEditor.remove(tree, id), node, anchor!!.node.id)) {
                ViewUtils.showToast(requireContext(), R.string.text_explorer_menu_too_deep)
            }
            val next = ExplorerMenuTreeEditor.moveAfter(tree, id, anchor?.node?.id, into)
            // Outside of the drag callback: the list may not change while RecyclerView is still settling the drop.
            // zh-CN: 在拖动回调之外更新: RecyclerView 仍在处理放下时列表不能改变.
            recyclerView.post { if (next != tree) commit(next) else refreshRows() }
        }
    }

    private companion object {
        const val INDENT_DP = 24
    }
}
