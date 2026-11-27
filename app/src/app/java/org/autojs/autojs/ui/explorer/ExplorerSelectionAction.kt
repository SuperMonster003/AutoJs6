package org.autojs.autojs.ui.explorer

import androidx.annotation.DrawableRes

/**
 * How prominently the selection toolbar offers a multi-selection action.
 * zh-CN: 选择工具栏展示多选操作的重要级别.
 */
internal enum class ExplorerSelectionActionLevel {
    /**
     * A labeled button in the toolbar, such as "Copy to" or "Delete". Primary actions beyond the
     * toolbar's button slots move to the top of "More".
     * zh-CN: 工具栏中带文字的按钮, 如 "复制到" 或 "删除". 超出按钮位数量的主要操作移至 "更多" 的顶部.
     */
    PRIMARY,

    /**
     * Listed under "More", such as "Copy path" or plugin actions after the first one.
     * zh-CN: 列于 "更多" 之中, 如 "复制路径" 或第一个之后的插件操作.
     */
    SECONDARY,
}

/**
 * Groups the actions under "More", which separates the groups with dividers.
 * zh-CN: "更多" 中的操作分组, 各组之间以分隔线隔开.
 */
internal enum class ExplorerSelectionActionGroup {
    HOST,
    PLUGIN,
}

/**
 * One multi-selection action. [ExplorerView] decides which actions apply to the current selection,
 * and [ExplorerSelectionToolbarController] places them by [level].
 * zh-CN: 一个多选操作. [ExplorerView] 决定哪些操作适用于当前选择, [ExplorerSelectionToolbarController] 按 [level] 放置它们.
 */
internal class ExplorerSelectionAction(
    /** Stable across renders, so the same button view is reused while the selection changes. */
    val key: String,
    val label: CharSequence,
    /** Required for [ExplorerSelectionActionLevel.PRIMARY]; "More" lists labels only. */
    @DrawableRes val iconRes: Int?,
    /** Optical inset for glyphs that look larger than their neighbours in the 22dp icon box. */
    val iconPaddingDp: Float = 0F,
    val level: ExplorerSelectionActionLevel,
    val group: ExplorerSelectionActionGroup = ExplorerSelectionActionGroup.HOST,
    val enabled: Boolean = true,
    /**
     * When set, a disabled toolbar button stays tappable, dimmed, and a tap runs this instead of [onClick] to say why it
     * is disabled ("Copy to other pane" with a restricted target pane, docs/multi-column/ROADMAP.md T50).
     * zh-CN: 设置后, 禁用的工具栏按钮仍可点按 (变暗显示), 点按时运行此项而不是 [onClick], 说明不可用的原因 (目标栏受限时的
     * "复制到另一栏", docs/multi-column/ROADMAP.md T50).
     */
    val onDisabledClick: (() -> Unit)? = null,
    val onLongClick: (() -> Boolean)? = null,
    val onClick: () -> Unit,
) {
    init {
        require(level != ExplorerSelectionActionLevel.PRIMARY || iconRes != null) {
            "Primary selection action \"$key\" needs an icon"
        }
    }

    companion object {

        /**
         * A plugin action of the selection toolbar (docs/explorer/ROADMAP.md appendix B Q44): every one goes under
         * "More", flat and by its menu title, so the toolbar keeps its fixed buttons (exit, copy to, move to, delete,
         * more) whatever plugins match the selection.
         * zh-CN: 多选工具栏中的插件动作 (ROADMAP 附录 B Q44): 全部以菜单标题平铺在 "更多" 中, 无论有哪些插件匹配所选项,
         * 工具栏都保持固定的按钮 (退出, 复制到, 移动到, 删除, 更多).
         */
        /**
         * The labels of plugin actions listed flat under "More", for pairs of (menu title, menu name of the plugin):
         * the menu title, followed by the plugin's menu name in parentheses when another listed action has the same
         * title (two archive plugins both offering "Compress...", appendix B Q35).
         * zh-CN: 平铺在 "更多" 中的插件动作的文字, 输入为 (菜单标题, 插件的菜单名) 对: 菜单标题; 与其他动作同名时在括号中附上插件的
         * 菜单名 (两个压缩插件都提供 "压缩...", 附录 B Q35).
         */
        fun pluginLabels(titles: List<Pair<String, String>>): List<String> {
            val counts = titles.groupingBy { it.first }.eachCount()
            return titles.map { (title, plugin) -> if ((counts[title] ?: 0) > 1 && plugin.isNotBlank()) "$title ($plugin)" else title }
        }

        fun plugin(key: String, menuTitle: CharSequence, onClick: () -> Unit) = ExplorerSelectionAction(
            key = key,
            label = menuTitle,
            iconRes = null,
            level = ExplorerSelectionActionLevel.SECONDARY,
            group = ExplorerSelectionActionGroup.PLUGIN,
            onClick = onClick,
        )
    }
}

/**
 * Splits the actions into toolbar buttons and the "More" list.
 * zh-CN: 将操作拆分为工具栏按钮与 "更多" 列表.
 */
internal data class ExplorerSelectionActionLayout(
    val buttons: List<ExplorerSelectionAction>,
    val overflow: List<ExplorerSelectionAction>,
) {
    companion object {

        fun of(actions: List<ExplorerSelectionAction>, maxButtons: Int): ExplorerSelectionActionLayout {
            val (primary, secondary) = actions.partition { it.level == ExplorerSelectionActionLevel.PRIMARY }
            val buttons = primary.take(maxButtons)
            // A stable sort keeps the given order inside each group, with demoted primary actions first.
            // zh-CN: 稳定排序保持各组内的原有顺序, 被降级的主要操作排在前面.
            val overflow = (primary.drop(maxButtons) + secondary).sortedBy { it.group.ordinal }
            return ExplorerSelectionActionLayout(buttons, overflow)
        }

    }
}
