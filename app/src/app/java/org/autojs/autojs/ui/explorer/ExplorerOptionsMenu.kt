package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.res.Resources
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.Menu
import android.view.View
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ExplorerHostEngineActionPolicy
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R

/**
 * Arranges the file and directory menus of the file manager after [ExplorerMenuLayout] (docs/explorer/ROADMAP.md D20 /
 * D21 / T23 / T24): the menu arrives inflated from `menu_script_options.xml` / `menu_dir_options.xml` with the items
 * that do not apply to the row already removed; [arrange] takes the remaining host items, adds the plugin actions of the
 * row and lays everything out after the user's layout, groups as submenus. Host items keep their menu ids, so the click
 * handling stays as it was; plugin actions get generated ids ([Arranged.pluginActions]).
 *
 * zh-CN: 按 [ExplorerMenuLayout] 排列文件管理器的文件菜单与目录菜单 (docs/explorer/ROADMAP.md D20 / D21 / T23 / T24): 菜单由
 * `menu_script_options.xml` / `menu_dir_options.xml` 加载, 不适用于该行的项已经移除; [arrange] 取剩余的宿主项, 加入该行的插件动作,
 * 按用户布局排列, 分组为子菜单. 宿主项保持原菜单 id, 点击处理不变; 插件动作使用生成的 id ([Arranged.pluginActions]).
 */
internal object ExplorerOptionsMenu {

    private const val LOG_TAG = "ExplorerOptionsMenu"

    /** The minimum contrast of the submenu header titles (text, WCAG AA). zh-CN: 子菜单标题的最低对比度 (文字, WCAG AA). */
    const val HEADER_TITLE_CONTRAST = 4.5

    /**
     * The result of [arrange]: the plugin action of each generated menu id.
     * zh-CN: [arrange] 的结果: 每个生成的菜单 id 对应的插件动作.
     */
    class Arranged(val pluginActions: Map<Int, ResolvedExplorerAction>)

    /**
     * Lays out [menu]: the items whose ids are in [leading] stay at the top as they are (the buttons a narrow row
     * collapsed, appendix B Q17); the other items of the menu and [pluginActions] (the actions of this row) follow the
     * menu layout. [allPluginActions] are the file menu actions of every plugin, for a layout that does not depend on the
     * row.
     * zh-CN: 排列 [menu]: id 在 [leading] 中的项保持原样留在顶部 (窄行收起的按钮, 附录 B Q17); 菜单的其他项与 [pluginActions]
     * (该行的插件动作) 按菜单布局排列. [allPluginActions] 为全部插件的文件菜单动作, 使布局不依赖具体的行.
     */
    fun arrange(
        context: Context,
        menu: Menu,
        leading: Set<Int>,
        pluginActions: List<ResolvedExplorerAction>,
        allPluginActions: List<ResolvedExplorerAction>,
    ): Arranged {
        val resources = context.resources
        val hostItems = LinkedHashMap<String, Pair<Int, CharSequence?>>()
        (0 until menu.size()).map(menu::getItem).filter { it.itemId !in leading }.forEach { item ->
            val name = entryName(resources, item.itemId) ?: return@forEach
            hostItems[name] = item.itemId to item.title
        }
        hostItems.values.forEach { (id, _) -> menu.removeItem(id) }

        val autoJs4 = autoJs4Group(context, allPluginActions)
        val actionsById = LinkedHashMap<String, ResolvedExplorerAction>()
        pluginActions.forEach { actionsById.putIfAbsent(idOf(it), it) }
        val template = ExplorerMenuLayout.template(listOfNotNull(autoJs4) + pluginGroups(allPluginActions + pluginActions))
        val tree = ExplorerMenuLayout.merge(ExplorerKeys.menuCustomization(), template)
        val entries = ExplorerMenuLayout.resolve(tree, hostItems.keys + actionsById.keys)

        val groupTitles = HashMap<String, String>()
        (allPluginActions + pluginActions).forEach { groupTitles.putIfAbsent(ExplorerMenuIds.pluginGroup(it.packageName), it.menuGroupTitle) }
        autoJs4?.let { groupTitles[it.id] = context.getString(R.string.text_autojs4) }
        groupTitles[ExplorerMenuIds.MORE] = context.getString(R.string.text_explorer_menu_more)

        val generated = HashMap<Int, ResolvedExplorerAction>()
        fun add(target: Menu, list: List<ExplorerMenuLayout.Entry>) {
            list.forEach { entry ->
                when (entry) {
                    is ExplorerMenuLayout.MenuItem -> {
                        hostItems[entry.id]?.let { (id, title) -> target.add(Menu.NONE, id, Menu.NONE, title) }
                            ?: actionsById[entry.id]?.let { action ->
                                val id = View.generateViewId()
                                target.add(Menu.NONE, id, Menu.NONE, action.menuTitle)
                                generated[id] = action
                            }
                    }
                    is ExplorerMenuLayout.Submenu -> {
                        val title = entry.title ?: groupTitles[entry.id] ?: entry.id
                        val submenu = target.addSubMenu(Menu.NONE, View.generateViewId(), Menu.NONE, title)
                        submenu.setHeaderTitle(headerTitle(context, title))
                        add(submenu, entry.children)
                    }
                }
            }
        }
        // A host item the template does not place (a new item of the menu resources) still shows, at the end.
        // zh-CN: 模板未安排位置的宿主项 (菜单资源中新增的项) 仍然显示, 位于末尾.
        val unplaced = hostItems.keys.filter { ExplorerMenuTreeEditor.find(tree, it) == null }.map(ExplorerMenuLayout::MenuItem)
        add(menu, entries + unplaced)
        return Arranged(generated)
    }

    /**
     * The plugin groups of the default template from [actions] (in their order: by priority, then package and id),
     * one per package in the order of its first action; a package with the AutoJs4 commands (AutoJs4 Runtime 1.1.0 and
     * later, P8.2) comes first, where the host put its own AutoJs4 group before (other host engine actions, such as
     * 3-Paper PDF's, leave their package where it is).
     * zh-CN: 由 [actions] (其顺序: 按优先级, 再按包名与 id) 得到默认模板的插件分组, 每个包一个, 按其第一个动作的顺序; 含 AutoJs4 命令的包
     * (AutoJs4 Runtime 1.1.0 及以后, P8.2) 排在最前, 即宿主自己的 AutoJs4 分组原来的位置 (其他宿主引擎动作, 例如 3-Paper PDF 的, 不改变其包的位置).
     */
    fun pluginGroups(actions: List<ResolvedExplorerAction>): List<ExplorerMenuLayout.PluginGroup> =
        actions.groupBy { it.packageName }.entries
            .sortedByDescending { (_, list) -> list.any { ExplorerHostEngineActionPolicy.isAutoJs4Command(it.descriptor) } }
            .map { (packageName, list) -> ExplorerMenuLayout.PluginGroup(packageName, list.map(::idOf).distinct()) }

    /**
     * The header title of a submenu (a plugin group, "AutoJs4", "More"): [title] in [headerTitleColor], as a span, since
     * the platform header takes its color from the popup theme, not from the theme color (docs/multi-column/ROADMAP.md
     * P7.3, T14). The menu is built each time it opens, so the color follows the current theme color and day or night.
     * zh-CN: 子菜单的标题 (插件分组, "AutoJs4", "更多"): 以 span 形式把 [title] 设为 [headerTitleColor], 因为平台的标题颜色来自弹出菜单主题,
     * 而不是主题色 (docs/multi-column/ROADMAP.md P7.3, T14). 菜单每次打开时重新构建, 因此颜色跟随当前主题色与日夜模式.
     */
    fun headerTitle(context: Context, title: CharSequence): CharSequence = SpannableString(title).apply {
        setSpan(ForegroundColorSpan(headerTitleColor(context)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /**
     * The theme color adjusted for a contrast of at least [HEADER_TITLE_CONTRAST] with the background of the popup menus
     * of [context] (`android:colorBackgroundFloating`, the window background when the theme lacks it) and with the
     * window background. The popup background of AppCompat multiplies the floating color with a 9-patch, so it draws a
     * little darker than that color: #FAFAFA over a white floating color in day mode, the window background of day mode,
     * where an amber theme color adjusted for white only reached a contrast of 4.36.
     * zh-CN: 主题色按 [context] 中弹出菜单的背景 (`android:colorBackgroundFloating`, 主题没有该属性时为窗口背景) 与窗口背景调整到至少
     * [HEADER_TITLE_CONTRAST] 的对比度. AppCompat 的弹出菜单背景是浮层颜色与 9-patch 相乘, 画出来比该颜色略深: 日间浮层为白色时画出
     * #FAFAFA, 即日间的窗口背景, 只按白色调整的琥珀色主题色在其上对比度只有 4.36.
     */
    fun headerTitleColor(context: Context): Int {
        val window = context.getColor(R.color.window_background)
        val attributes = context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackgroundFloating))
        val floating = try {
            attributes.getColor(0, window)
        } finally {
            attributes.recycle()
        }
        val color = ColorUtils.adjustThemeColorForContrast(floating, HEADER_TITLE_CONTRAST)
        return ColorUtils.adjustColorForContrast(window, color, HEADER_TITLE_CONTRAST)
    }

    /** The stable id of [action] (D20). zh-CN: [action] 的稳定 id (D20). */
    fun idOf(action: ResolvedExplorerAction) = ExplorerMenuIds.pluginItem(action.packageName, action.descriptor.id)

    /**
     * The group of AutoJs4 Runtime held by the host (the shim of T24): its two items under the first-level menu
     * "AutoJs4"; null while the plugin is not installed (D20), and null when [fileMenuActions] (the file menu actions of
     * the view, by default those of the main file manager) include the plugin's own declarations of the two items
     * (AutoJs4 Runtime 1.1.0 and later, P8.2), which then form its group like any plugin's ([isAutoJs4Shown]).
     * zh-CN: 宿主持有的 AutoJs4 Runtime 分组 (T24 的 shim): 两项位于一级菜单 "AutoJs4" 中; 插件未安装时为 null (D20); [fileMenuActions]
     * (视图的文件菜单动作, 默认为主文件管理器的) 含有插件自己声明的这两项时 (AutoJs4 Runtime 1.1.0 及以后, P8.2) 也为 null, 此时它们与其他插件一样组成分组.
     */
    fun autoJs4Group(
        context: Context,
        fileMenuActions: List<ResolvedExplorerAction> = ExplorerActionRegistry.fileMenuActions(),
    ): ExplorerMenuLayout.PluginGroup? {
        val packageName = AutoJs4RuntimePluginUi.installedPackage(context) ?: return null
        val source = ExplorerHostEngineActionPolicy.autoJs4Source(installed = true, fileMenuActions.map { it.descriptor })
        return if (source == ExplorerHostEngineActionPolicy.AutoJs4Source.SHIM) {
            ExplorerMenuLayout.PluginGroup(packageName, ExplorerMenuLayout.AUTOJS4_ITEMS)
        } else {
            null
        }
    }

    /**
     * Whether the host's own AutoJs4 items show in a menu whose view has [fileMenuActions]: AutoJs4 Runtime installed
     * ([installed]) and not declaring the items itself (P8.2), so the items show once, from one source.
     * zh-CN: 视图的文件菜单动作为 [fileMenuActions] 时, 菜单是否显示宿主自己的 AutoJs4 项: 已安装 AutoJs4 Runtime ([installed]) 且它没有
     * 自己声明这两项 (P8.2), 因此这些项只显示一份, 来自一个来源.
     */
    fun isAutoJs4Shown(installed: Boolean, fileMenuActions: List<ResolvedExplorerAction>): Boolean =
        ExplorerHostEngineActionPolicy.autoJs4Source(installed, fileMenuActions.map { it.descriptor }) ==
            ExplorerHostEngineActionPolicy.AutoJs4Source.SHIM

    private fun entryName(resources: Resources, id: Int): String? = try {
        resources.getResourceEntryName(id)
    } catch (e: Resources.NotFoundException) {
        Log.w(LOG_TAG, "Menu item without a resource name: $id", e)
        null
    }
}
