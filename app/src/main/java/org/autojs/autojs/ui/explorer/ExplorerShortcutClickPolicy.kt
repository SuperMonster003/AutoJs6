package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction

/**
 * What tapping an entry of the favorites or the recent items does (docs/explorer/ROADMAP.md D17 / T21, appendix B
 * Q24 (a)), from the setting `ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION` shared by both pages and by directories and
 * files: the default action (a directory opens, a file does what a tap on its row in the file list does), going to the
 * file location (the parent directory opens with the entry scrolled to and highlighted), or asking each time with the
 * two choices and "Don't ask again", which stores the choice made.
 *
 * zh-CN: 点按收藏夹或最近访问条目时的行为 (ROADMAP D17 / T21, 附录 B Q24 (a)), 取自两页共用, 文件夹与文件共用的设置
 * `ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION`: 默认行为 (文件夹进入该目录, 文件与在文件列表中点按其行相同), 跳转到文件位置 (打开父
 * 目录, 滚动到该条目并高亮), 或每次询问 (两个选项加 "不再询问", 勾选后记住所选).
 */
internal object ExplorerShortcutClickPolicy {

    enum class Outcome {
        /** The directory opens. zh-CN: 进入该目录. */
        ENTER_DIRECTORY,

        /** The file opens like a tap on its row. zh-CN: 文件按在文件列表中点按其行的方式打开. */
        OPEN_FILE,

        /** The parent directory opens and the entry is highlighted. zh-CN: 打开父目录并高亮该条目. */
        LOCATE,

        /** The question with [choices]. zh-CN: 询问, 选项见 [choices]. */
        ASK,

        /** The path does not exist (any more): only a note. zh-CN: 路径 (已) 不存在: 只给出提示. */
        MISSING,
    }

    /** A choice of the question. zh-CN: 询问框的选项. */
    enum class Choice { DEFAULT, LOCATE }

    /**
     * The outcome of a tap on an entry at [path] with the [action] setting; [missing] entries only note it, and an entry
     * without a parent (the root) cannot be located and takes the default action.
     * zh-CN: 设置为 [action] 时点按 [path] 处条目的结果; 不存在的条目只给出提示, 没有父目录的条目 (根目录) 无法定位, 采用默认行为.
     */
    fun resolve(action: ExplorerShortcutClickAction, path: String, directory: Boolean, missing: Boolean): Outcome {
        if (missing) return Outcome.MISSING
        val default = if (directory) Outcome.ENTER_DIRECTORY else Outcome.OPEN_FILE
        return when (action) {
            ExplorerShortcutClickAction.ASK -> if (parentOf(path) == null) default else Outcome.ASK
            ExplorerShortcutClickAction.DEFAULT -> default
            ExplorerShortcutClickAction.LOCATE -> if (parentOf(path) == null) default else Outcome.LOCATE
        }
    }

    /** The choices of the question, in their order. zh-CN: 询问框的选项, 按显示顺序. */
    val choices: List<Choice> = listOf(Choice.DEFAULT, Choice.LOCATE)

    /** The outcome of [choice] for an entry. zh-CN: 条目选择 [choice] 时的结果. */
    fun outcomeOf(choice: Choice, directory: Boolean): Outcome = when (choice) {
        Choice.DEFAULT -> if (directory) Outcome.ENTER_DIRECTORY else Outcome.OPEN_FILE
        Choice.LOCATE -> Outcome.LOCATE
    }

    /**
     * The setting to store after [choice] was made, or null unless "Don't ask again" ([dontAskAgain]) was checked.
     * zh-CN: 选择 [choice] 后要写入的设置; 未勾选 "不再询问" ([dontAskAgain]) 时为 null.
     */
    fun remembered(choice: Choice, dontAskAgain: Boolean): ExplorerShortcutClickAction? = if (!dontAskAgain) null else when (choice) {
        Choice.DEFAULT -> ExplorerShortcutClickAction.DEFAULT
        Choice.LOCATE -> ExplorerShortcutClickAction.LOCATE
    }

    /** The directory that holds [path] (normalized), or null for the root or an invalid path. zh-CN: [path] 所在的目录 (规范化), 根目录或无效路径为 null. */
    fun parentOf(path: String): String? {
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return null
        if (normalized == "/") return null
        return normalized.substringBeforeLast('/').ifEmpty { "/" }
    }
}
