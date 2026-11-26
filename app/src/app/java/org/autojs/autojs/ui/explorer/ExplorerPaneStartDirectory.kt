package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.util.WorkingDirectoryUtils
import java.io.File

/**
 * The directory a pane of the main file page opens after a cold start (docs/multi-column/ROADMAP.md P5.4, appendix A
 * Q2): pane 0 always opens the working directory; panes 1 and up follow "Start directory of panes 2 and up"
 * ([ExplorerKeys.EXPLORER_PANE_START_DIRECTORY]): the working directory, the last directory of the pane
 * ([ExplorerViewStateStore.lastPaneDirectories]) or the custom directory of the pane ([ExplorerKeys.paneStartDirectories]).
 * A pane without a directory there, or whose directory is gone or cannot be read, opens the working directory.
 *
 * zh-CN: 主界面文件页的一栏冷启动后打开的目录 (docs/multi-column/ROADMAP.md P5.4, 附录 A Q2): 第 0 栏总是打开工作目录; 第 1 栏起按
 * "第 2 栏起的启动目录" ([ExplorerKeys.EXPLORER_PANE_START_DIRECTORY]): 工作目录, 该栏上次的目录
 * ([ExplorerViewStateStore.lastPaneDirectories]) 或该栏的自定义目录 ([ExplorerKeys.paneStartDirectories]). 该处没有目录, 或目录已不存在,
 * 无法读取时, 打开工作目录.
 */
internal object ExplorerPaneStartDirectory {

    /** The directory pane [pane] (0 being the first) opens after a cold start. zh-CN: 第 [pane] 栏 (0 为第一栏) 冷启动后打开的目录. */
    fun forPane(pane: Int): String = resolve(
        choice = ExplorerKeys.paneStartDirectory(),
        pane = pane,
        custom = ExplorerKeys.paneStartDirectories(),
        last = ExplorerViewStateStore.lastPaneDirectories(),
        workingDirectory = WorkingDirectoryUtils.path,
        usable = ::usable,
    )

    /**
     * The directory pane [pane] opens for [choice], given the custom directories [custom] and the last directories [last]
     * (item i for pane i + 1, "" for none) and whether a directory is [usable].
     * zh-CN: 按 [choice] 第 [pane] 栏打开的目录; [custom] 为自定义目录, [last] 为上次的目录 (第 i 项属于第 i + 1 栏, 没有为 ""),
     * [usable] 判断目录能否使用.
     */
    fun resolve(
        choice: PaneStartDirectory,
        pane: Int,
        custom: List<String>,
        last: List<String>,
        workingDirectory: String,
        usable: (String) -> Boolean,
    ): String {
        if (pane < 1) return workingDirectory
        val directory = when (choice) {
            PaneStartDirectory.WORKING -> return workingDirectory
            PaneStartDirectory.LAST -> last.getOrNull(pane - 1)
            PaneStartDirectory.CUSTOM -> custom.getOrNull(pane - 1)
        }
        return directory?.takeIf { it.isNotEmpty() && usable(it) } ?: workingDirectory
    }

    /** Whether [path] is a directory that can be read. zh-CN: [path] 是否为可读取的目录. */
    fun usable(path: String): Boolean = File(path).let { it.isDirectory && it.canRead() }

    /**
     * [directories] (item i for pane i + 1) with [path] for pane [pane] (1 and up), filled with "" up to it and without
     * the trailing "" items.
     * zh-CN: 把 [directories] (第 i 项属于第 i + 1 栏) 中第 [pane] 栏 (1 起) 的目录设为 [path], 不足处以 "" 补齐, 并去掉末尾的 "".
     */
    fun withDirectory(directories: List<String>, pane: Int, path: String): List<String> {
        if (pane < 1) return directories
        val result = directories.toMutableList()
        while (result.size < pane) result += ""
        result[pane - 1] = path
        return result.dropLastWhile { it.isEmpty() }
    }
}
