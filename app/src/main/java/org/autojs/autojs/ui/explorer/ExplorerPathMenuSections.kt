package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerRecentList
import java.util.Locale

/**
 * The sections and rows of the path menu (docs/explorer/ROADMAP.md D6 / D17 / D19, T13 / T19), resolved from plain
 * values so that `ExplorerPathMenu` only renders them. The home page, top to bottom: the buttons in two rows
 * ([ExplorerNavigationLayout], the favorites and the recent items are buttons 8 and 9 since P6.3), storage, access
 * method, hidden files, file extensions, columns (only in a host whose file list follows the column settings, the main
 * file page, D13 / appendix B Q15 (a)), and the "More" row whose rows (Android/data, Android/obb, privileged edit
 * backups, file manager settings) show only while it is expanded. The second-level pages of the favorites and the
 * recent items list their entries ([favoriteRows], [recentRows]); hosts that pick a file (file chooser, Tasker and widget
 * script pickers) list directories only (appendix B Q2 (a)).
 *
 * zh-CN: 路径菜单的区段与行 (ROADMAP D6 / D17 / D19, T13 / T19), 由普通值计算得出, `ExplorerPathMenu` 只负责渲染. 主页自上而下:
 * 两排按钮 ([ExplorerNavigationLayout], P6.3 起收藏夹与最近访问为第 8 / 9 个按钮), 存储条目, 访问方式, 隐藏文件, 文件扩展名, 列数
 * (仅在文件列表读取列数设置的宿主, 即主界面文件页, D13 / 附录 B Q15 (a)), 以及展开行 "更多" (展开时才显示 Android/data,
 * Android/obb, 特权编辑备份, 文件管理器设置). 收藏夹与最近访问的二级页列出各自的条目 ([favoriteRows], [recentRows]); 用于选择文件的
 * 宿主 (文件选择对话框, Tasker 与桌面小部件的脚本选择) 只列出目录 (附录 B Q2 (a)).
 */
internal object ExplorerPathMenuSections {

    enum class Section { NAVIGATION, STORAGE, ACCESS_MODE, HIDDEN_FILES, EXTENSIONS, COLUMNS, MORE }

    enum class MoreRow { ANDROID_DATA, ANDROID_OBB, PRIVILEGED_BACKUPS, FILE_MANAGER_SETTINGS }

    /**
     * The state of the action "Favorite the current directory" of the favorites page menu.
     * zh-CN: 收藏夹页菜单项 "收藏当前目录" 对当前页面的状态.
     */
    enum class FavoriteAction {
        ADD,
        REMOVE,

        /** The working directory (opened by the "Home" button), an archive or privileged page, or no path. zh-CN: 工作目录 (由 "首页" 按钮打开), 压缩包或特权页面, 或没有路径. */
        UNAVAILABLE,
    }

    /**
     * The input of [resolve]: whether the "More" row is expanded and whether the host's file list follows the column
     * settings ([showsColumns], the main file page only, D13).
     * zh-CN: [resolve] 的输入: "更多" 是否展开, 以及宿主的文件列表是否读取列数设置 (仅主界面文件页, D13).
     */
    data class Input(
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
     * The resolved home page: the [sections] in order and the rows of the "More" section ([moreRows], empty while
     * collapsed).
     * zh-CN: 主页的计算结果: 有序的区段与 "更多" 区的行 (收起时为空).
     */
    data class Layout(
        val sections: List<Section>,
        val moreRows: List<MoreRow>,
    )

    /**
     * One entry of a second-level page: [name] is the name shown (a favorite can be renamed), [missing] entries are
     * greyed out (favorites only, appendix B Q4 (a); missing recent items are pruned instead).
     * zh-CN: 二级页的一个条目: [name] 为显示名称 (收藏可重命名), [missing] 的条目灰显 (仅收藏, 附录 B Q4 (a); 最近访问中不存在的条目被
     * 剔除).
     */
    data class ShortcutRow(
        val path: String,
        val name: String,
        val directory: Boolean,
        val pinned: Boolean,
        val missing: Boolean,
    )

    fun resolve(input: Input): Layout {
        val sections = buildList {
            add(Section.NAVIGATION)
            add(Section.STORAGE)
            add(Section.ACCESS_MODE)
            add(Section.HIDDEN_FILES)
            add(Section.EXTENSIONS)
            if (input.showsColumns) add(Section.COLUMNS)
            add(Section.MORE)
        }
        return Layout(
            sections = sections,
            moreRows = if (input.moreExpanded) MoreRow.entries.toList() else emptyList(),
        )
    }

    /**
     * The rows of the favorites page: every stored entry in its order (pinned first; the working directory is no fixed
     * row any more, D17), files left out where the host picks a file, [missing] paths greyed out.
     * zh-CN: 收藏夹页的行: 按顺序列出全部存储的条目 (置顶在前; 工作目录不再是固定行, D17), 选择文件的宿主略去文件, [missing] 中的路径灰显.
     */
    fun favoriteRows(favorites: List<ExplorerFavoriteList.Entry>, listsFiles: Boolean, missing: Set<String> = emptySet()): List<ShortcutRow> =
        favorites.filter { listsFiles || it.directory }
            .map { ShortcutRow(it.path, it.name, it.directory, it.pinned, missing = it.path in missing) }

    /**
     * The rows of the recent items page: none while "Record recent items" is off ([historyEnabled], appendix B Q7 (a)),
     * no directories while "Record folders" is off ([recordsDirectories], D17), files left out where the host picks a
     * file; the working directory is not listed (the "Home" button opens it). The entries stay stored either way.
     * zh-CN: 最近访问页的行: "记录最近访问" 关闭时没有 ([historyEnabled], 附录 B Q7 (a)), "记录文件夹" 关闭时不列目录
     * ([recordsDirectories], D17), 选择文件的宿主略去文件; 不列出工作目录 (由 "首页" 按钮打开). 无论如何条目都保留在存储中.
     */
    fun recentRows(
        recent: List<ExplorerRecentList.Entry>,
        historyEnabled: Boolean,
        recordsDirectories: Boolean,
        listsFiles: Boolean,
        workingDirectory: String?,
    ): List<ShortcutRow> {
        if (!historyEnabled) return emptyList()
        val home = ExplorerFavoriteList.normalizePath(workingDirectory)
        return recent.filter { it.path != home && (if (it.directory) recordsDirectories else listsFiles) }
            .map { ShortcutRow(it.path, ExplorerFavoriteList.fileNameOf(it.path), it.directory, it.pinned, missing = false) }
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
     * The state of "Favorite the current directory" for the page at [pagePath]; [plainDirectory] is false for archive
     * and privileged pages, which cannot be opened again from a favorite with standard access.
     * zh-CN: "收藏当前目录" 对 [pagePath] 页面的状态; 压缩包与特权页面的 [plainDirectory] 为 false (无法以标准访问从收藏重新打开).
     */
    fun favoriteActionFor(pagePath: String?, plainDirectory: Boolean, workingDirectory: String?, favorites: List<ExplorerFavoriteList.Entry>): FavoriteAction {
        val path = ExplorerFavoriteList.normalizePath(pagePath) ?: return FavoriteAction.UNAVAILABLE
        if (!plainDirectory || path == ExplorerFavoriteList.normalizePath(workingDirectory)) return FavoriteAction.UNAVAILABLE
        return if (favorites.any { it.path == path }) FavoriteAction.REMOVE else FavoriteAction.ADD
    }

    /**
     * The parent directory of [path] for the second line of a missing favorite, with the primary storage root shown as
     * [storageTitle] (for example "Internal storage/Scripts"); "/" for a path right below the root.
     * zh-CN: 不存在的收藏第二行显示的上级目录; 主存储根目录显示为 [storageTitle] (例如 "内部存储/Scripts"); 根目录下的路径显示 "/".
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
}
