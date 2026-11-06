package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerItem
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem

/**
 * Which visits an `ExplorerView` records as recent items (docs/explorer/ROADMAP.md D9, T7 / T8, appendix B Q3 (b)).
 * Only views whose host turned on `recordsRecentItems` record: the main file page and the floating script list, which
 * share one list; file choosers and the Tasker and widget script pickers do not. A directory is recorded when its page
 * was loaded, if it is a plain directory page (not an archive page or a privileged item), not the working directory
 * (fixed in the favorites) and not the page recorded last by the same view (an in-place refresh writes nothing). A
 * file is recorded when it is opened from its row (single click, run, edit or preview button) or from the path menu,
 * unless it is an archive entry or a privileged item. The switch "Record recent items" is checked by
 * `ExplorerKeys.recordRecentItem`.
 *
 * zh-CN: `ExplorerView` 把哪些访问记为最近访问 (ROADMAP D9, T7 / T8, 附录 B Q3 (b)). 只有宿主打开了 `recordsRecentItems` 的视图才
 * 记录: 主界面文件页与悬浮窗脚本列表, 两者共用同一份列表; 文件选择对话框与 Tasker / 桌面小部件的脚本选择不记录. 目录在页面加载
 * 成功后记录, 条件是普通目录页 (不是压缩包页或特权项), 不是工作目录 (已固定在收藏区), 也不是该视图上一次记录的页面 (原地刷新
 * 不写入). 文件在从文件行 (单击, 运行, 编辑或预览按钮) 或路径菜单打开时记录, 压缩包条目与特权项除外. 开关 "记录最近访问" 由
 * `ExplorerKeys.recordRecentItem` 检查.
 */
internal object ExplorerRecentRecordPolicy {

    enum class Kind {
        /** A plain directory page (`ExplorerDirPage` and its subclasses). zh-CN: 普通目录页. */
        DIRECTORY,

        /** A plain file. zh-CN: 普通文件. */
        FILE,

        /** An entry or a page inside an opened archive (synthetic paths). zh-CN: 已打开压缩包内的条目或页面 (合成路径). */
        ARCHIVE,

        /** A file or directory read through Shizuku or Root. zh-CN: 经 Shizuku 或 Root 读取的文件或目录. */
        PRIVILEGED,

        /** Any other page (for example a page of a plugin provider). zh-CN: 其他页面 (例如插件提供的页面). */
        OTHER,
    }

    fun kindOf(item: ExplorerItem?): Kind = when (item) {
        null -> Kind.OTHER
        is PrivilegedExplorerItem -> Kind.PRIVILEGED
        is ArchiveExplorerItem -> Kind.ARCHIVE
        is ExplorerDirPage -> Kind.DIRECTORY
        is ExplorerPage -> Kind.OTHER
        else -> Kind.FILE
    }

    /**
     * The normalized path to record after the page at [path] of [kind] was loaded, or null.
     * zh-CN: [kind] 类型的 [path] 页面加载成功后要记录的规范化路径; 不记录时为 null.
     */
    fun directoryToRecord(recordsRecentItems: Boolean, kind: Kind, path: String?, workingDirectory: String?, lastRecorded: String?): String? {
        if (!recordsRecentItems || kind != Kind.DIRECTORY) return null
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return null
        if (normalized == ExplorerFavoriteList.normalizePath(workingDirectory) || normalized == lastRecorded) return null
        return normalized
    }

    /**
     * The normalized path to record when the item at [path] of [kind] was opened, or null.
     * zh-CN: 打开 [kind] 类型的 [path] 条目时要记录的规范化路径; 不记录时为 null.
     */
    fun fileToRecord(recordsRecentItems: Boolean, kind: Kind, path: String?): String? {
        if (!recordsRecentItems || kind != Kind.FILE) return null
        return ExplorerFavoriteList.normalizePath(path)
    }
}
