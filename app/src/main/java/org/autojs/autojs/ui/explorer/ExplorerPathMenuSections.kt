package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerRecentList
import java.util.Locale

/**
 * The sections and rows of the path menu (docs/explorer/ROADMAP.md D5 / D6 / D9, T13), resolved from plain values so
 * that `ExplorerPathMenu` only renders them. Top to bottom: navigation, path actions, favorites (the working directory
 * fixed first), recent items (hidden while "Record recent items" is off, appendix B Q7 (a), and while there are none),
 * storage, access method, hidden files, file extensions, columns (only in a host whose file list follows the column
 * settings, the main file page, D13 / appendix B Q15 (a)), and the "More" row whose rows (Android/data, Android/obb,
 * privileged edit backups, file manager settings) show only while it is expanded. Hosts that pick a file (file chooser,
 * Tasker and widget script pickers) list directories only (appendix B Q2 (a)).
 *
 * zh-CN: 路径菜单的区段与行 (ROADMAP D5 / D6 / D9, T13), 由普通值计算得出, `ExplorerPathMenu` 只负责渲染. 自上而下: 导航行,
 * 路径操作行, 收藏 (工作目录固定在首行), 最近访问 (开关 "记录最近访问" 关闭时隐藏, 附录 B Q7 (a); 没有条目时也隐藏), 存储条目,
 * 访问方式, 隐藏文件, 文件扩展名, 列数 (仅在文件列表读取列数设置的宿主, 即主界面文件页, D13 / 附录 B Q15 (a)), 以及展开行 "更多" (展开时才显示 Android/data, Android/obb, 特权编辑备份, 文件管理器设置).
 * 用于选择文件的宿主 (文件选择对话框, Tasker 与桌面小部件的脚本选择) 只列出目录 (附录 B Q2 (a)).
 */
internal object ExplorerPathMenuSections {

    /** Recent rows shown before "Show all" (D9). zh-CN: 展开前显示的最近访问行数 (D9). */
    const val RECENT_COLLAPSED_COUNT = 5

    enum class Section { NAVIGATION, PATH_ACTIONS, FAVORITES, RECENT, STORAGE, ACCESS_MODE, HIDDEN_FILES, EXTENSIONS, COLUMNS, MORE }

    enum class MoreRow { ANDROID_DATA, ANDROID_OBB, PRIVILEGED_BACKUPS, FILE_MANAGER_SETTINGS }

    /**
     * What the "Show all" row of the recent items offers; null when all of them fit.
     * zh-CN: 最近访问的展开行提供的操作; 全部条目都能显示时为 null.
     */
    enum class RecentToggle { SHOW_ALL, SHOW_LESS }

    /**
     * The state of the path action "Add to favorites" for the current page.
     * zh-CN: 路径操作 "收藏" 对当前页面的状态.
     */
    enum class FavoriteAction {
        ADD,
        REMOVE,

        /** The working directory (fixed in the favorites anyway), an archive or privileged page, or no path. zh-CN: 工作目录 (本就固定在收藏区), 压缩包或特权页面, 或没有路径. */
        UNAVAILABLE,
    }

    /**
     * The input of [resolve]: the stored [favorites] and [recent] items, the paths among the favorites that are known to
     * be missing ([missingFavorites], checked on an IO thread), the switch "Record recent items", whether the recent
     * items and the "More" row are expanded, whether the host lists files ([listsFiles], false for hosts that pick
     * a file), and whether its file list follows the column settings ([showsColumns], the main file page only, D13).
     * zh-CN: [resolve] 的输入: 存储的收藏与最近访问, 收藏中已知不存在的路径 (在 IO 线程检查), 开关 "记录最近访问", 最近访问与
     * "更多" 是否展开, 宿主是否列出文件 (选择文件的宿主为 false), 以及宿主的文件列表是否读取列数设置 (仅主界面文件页, D13).
     */
    data class Input(
        val workingDirectory: String?,
        val favorites: List<ExplorerFavoriteList.Entry>,
        val recent: List<ExplorerRecentList.Entry>,
        val recentHistoryEnabled: Boolean,
        val listsFiles: Boolean,
        val missingFavorites: Set<String> = emptySet(),
        val recentExpanded: Boolean = false,
        val moreExpanded: Boolean = false,
        val showsColumns: Boolean = false,
    )

    /**
     * The templates of the summary of the "Columns" row: [auto] for both orientations on "auto" (portrait and landscape
     * counts as `%1$d` / `%2$d`), [fixed] otherwise (the two values as `%1$s` / `%2$s`), where an orientation on "auto"
     * shows [autoValue] (its count as `%1$d`).
     * zh-CN: "列数" 行副标题的模板: 两个方向都为 "自动" 时用 [auto] (竖屏与横屏列数为 `%1$d` / `%2$d`), 否则用 [fixed] (两个值为
     * `%1$s` / `%2$s`), 其中为 "自动" 的方向显示 [autoValue] (列数为 `%1$d`).
     */
    data class ColumnsTexts(val auto: String, val fixed: String, val autoValue: String)

    /**
     * One favorite row; the [workingDirectory] row is fixed (no long-press menu), [missing] rows are greyed out
     * (appendix B Q4 (a)) and [canMoveUp] is false for the first row below the working directory.
     * zh-CN: 一行收藏; 工作目录行固定 (没有长按菜单), 不存在的行灰显 (附录 B Q4 (a)), 工作目录下方的第一行不能上移.
     */
    data class FavoriteRow(
        val path: String,
        val name: String,
        val directory: Boolean,
        val workingDirectory: Boolean,
        val missing: Boolean,
        val canMoveUp: Boolean,
    )

    data class RecentRow(val path: String, val directory: Boolean)

    /**
     * The resolved menu: the [sections] in order, the [favorites] rows (the working directory first), whether the
     * favorites show the empty hint, the [recent] rows shown, the toggle below them, and the rows of the "More" section
     * ([moreRows], empty while collapsed).
     * zh-CN: 计算结果: 有序的区段, 收藏行 (工作目录在首行), 收藏区是否显示空提示, 显示的最近访问行与其下方的展开行, 以及 "更多"
     * 区的行 (收起时为空).
     */
    data class Layout(
        val sections: List<Section>,
        val favorites: List<FavoriteRow>,
        val showFavoritesHint: Boolean,
        val recent: List<RecentRow>,
        val recentToggle: RecentToggle?,
        val moreRows: List<MoreRow>,
    )

    fun resolve(input: Input): Layout {
        val home = ExplorerFavoriteList.normalizePath(input.workingDirectory)
        val favorites = ArrayList<FavoriteRow>()
        if (home != null) {
            favorites += FavoriteRow(home, ExplorerFavoriteList.fileNameOf(home), directory = true, workingDirectory = true, missing = false, canMoveUp = false)
        }
        ExplorerFavoriteList(input.favorites).visibleEntries(home)
            .filter { input.listsFiles || it.directory }
            .forEachIndexed { index, entry ->
                favorites += FavoriteRow(entry.path, entry.name, entry.directory, workingDirectory = false, missing = entry.path in input.missingFavorites, canMoveUp = index > 0)
            }
        val recentAll = if (input.recentHistoryEnabled) visibleRecent(input.recent, home, input.listsFiles) else emptyList()
        val overflow = recentAll.size > RECENT_COLLAPSED_COUNT
        val recent = if (overflow && !input.recentExpanded) recentAll.take(RECENT_COLLAPSED_COUNT) else recentAll
        val toggle = when {
            !overflow -> null
            input.recentExpanded -> RecentToggle.SHOW_LESS
            else -> RecentToggle.SHOW_ALL
        }
        val sections = buildList {
            add(Section.NAVIGATION)
            add(Section.PATH_ACTIONS)
            add(Section.FAVORITES)
            if (recentAll.isNotEmpty()) add(Section.RECENT)
            add(Section.STORAGE)
            add(Section.ACCESS_MODE)
            add(Section.HIDDEN_FILES)
            add(Section.EXTENSIONS)
            if (input.showsColumns) add(Section.COLUMNS)
            add(Section.MORE)
        }
        return Layout(
            sections = sections,
            favorites = favorites,
            showFavoritesHint = favorites.none { !it.workingDirectory },
            recent = recent,
            recentToggle = toggle,
            moreRows = if (input.moreExpanded) MoreRow.entries.toList() else emptyList(),
        )
    }

    /**
     * The summary of the "Columns" row (D13, appendix B Q13 (a)): "Auto (portrait 2, landscape 3)" with the counts in
     * use when both orientations are on "auto", else the two settings such as "Portrait 2, landscape 4", an
     * orientation on "auto" as "auto (3)". Numbers are formatted for [locale].
     * zh-CN: "列数" 行的副标题 (D13, 附录 B Q13 (a)): 两个方向都为 "自动" 时显示 "自动 (竖 2, 横 3)" 及实际列数, 否则显示两个设置,
     * 例如 "竖 2, 横 4", 其中为 "自动" 的方向显示为 "自动 (3)". 数字按 [locale] 格式化.
     */
    fun columnsSummary(settings: ExplorerColumnPolicy.Settings, counts: ExplorerColumnPolicy.Counts, texts: ColumnsTexts, locale: Locale): String {
        if (settings.isAuto) return String.format(locale, texts.auto, counts.portrait, counts.landscape)
        fun value(landscape: Boolean, count: Int): String = when (val setting = settings.forOrientation(landscape)) {
            ExplorerColumnPolicy.AUTO -> String.format(locale, texts.autoValue, count)
            else -> String.format(locale, "%d", setting)
        }
        return String.format(locale, texts.fixed, value(false, counts.portrait), value(true, counts.landscape))
    }

    /**
     * The number of recent rows the host can show (the size of the list behind the "Show all" row).
     * zh-CN: 宿主可显示的最近访问行数 (展开行背后的列表长度).
     */
    fun recentCount(input: Input): Int =
        if (input.recentHistoryEnabled) visibleRecent(input.recent, ExplorerFavoriteList.normalizePath(input.workingDirectory), input.listsFiles).size else 0

    /**
     * The state of the path action "Add to favorites" for the page at [pagePath]; [plainDirectory] is false for archive
     * and privileged pages, which cannot be opened again from a favorite with standard access.
     * zh-CN: 路径操作 "收藏" 对 [pagePath] 页面的状态; 压缩包与特权页面的 [plainDirectory] 为 false (无法以标准访问从收藏重新打开).
     */
    fun favoriteActionFor(pagePath: String?, plainDirectory: Boolean, workingDirectory: String?, favorites: List<ExplorerFavoriteList.Entry>): FavoriteAction {
        val path = ExplorerFavoriteList.normalizePath(pagePath) ?: return FavoriteAction.UNAVAILABLE
        if (!plainDirectory || path == ExplorerFavoriteList.normalizePath(workingDirectory)) return FavoriteAction.UNAVAILABLE
        return if (favorites.any { it.path == path }) FavoriteAction.REMOVE else FavoriteAction.ADD
    }

    /**
     * Moves the favorite [path] up until it is above [previousPath], the row shown right above it. The rows shown can
     * leave out stored entries (the working directory, file entries in a host that picks a file), so one step of
     * [ExplorerFavoriteList.moveUp] may not change what the menu shows. False when nothing moved.
     * zh-CN: 把收藏 [path] 上移到 [previousPath] (菜单中紧邻其上方的行) 之上. 菜单显示的行可能略去了部分存储条目 (工作目录, 选择文件的
     * 宿主中的文件条目), 因此 [ExplorerFavoriteList.moveUp] 一步可能不改变菜单所见. 没有移动时返回 false.
     */
    fun moveUpPast(list: ExplorerFavoriteList, path: String, previousPath: String): Boolean {
        val target = ExplorerFavoriteList.normalizePath(path) ?: return false
        val previous = ExplorerFavoriteList.normalizePath(previousPath) ?: return false
        var moved = false
        while (true) {
            val entries = list.entries
            val index = entries.indexOfFirst { it.path == target }
            val above = entries.indexOfFirst { it.path == previous }
            if (index < 0 || above < 0 || index < above || !list.moveUp(target)) return moved
            moved = true
        }
    }

    /**
     * The parent directory of [path] for the second line of a favorite or recent row, with the primary storage root
     * shown as [storageTitle] (for example "Internal storage/Scripts"); "/" for a path right below the root.
     * zh-CN: 收藏或最近访问行第二行显示的上级目录; 主存储根目录显示为 [storageTitle] (例如 "内部存储/Scripts"); 根目录下的路径显示 "/".
     */
    fun displayParent(path: String, storageRoot: String?, storageTitle: String): String {
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return path
        val parent = normalized.substringBeforeLast('/').ifEmpty { "/" }
        val root = ExplorerFavoriteList.normalizePath(storageRoot) ?: return parent
        return when {
            parent == root -> storageTitle
            root != "/" && parent.startsWith("$root/") -> storageTitle + parent.substring(root.length)
            else -> parent
        }
    }

    // The working directory is fixed in the favorites, and hosts that pick a file list directories only.
    // zh-CN: 工作目录已固定在收藏区; 选择文件的宿主只列出目录.
    private fun visibleRecent(recent: List<ExplorerRecentList.Entry>, home: String?, listsFiles: Boolean): List<RecentRow> =
        recent.filter { it.path != home && (listsFiles || it.directory) }.map { RecentRow(it.path, it.directory) }
}
