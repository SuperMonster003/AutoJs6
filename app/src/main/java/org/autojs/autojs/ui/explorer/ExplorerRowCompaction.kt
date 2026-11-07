package org.autojs.autojs.ui.explorer

/**
 * Decides which parts of a file or directory row stay visible when the row is narrow, for example with
 * four columns on a phone in portrait (appendix B Q17 (b) of docs/explorer/ROADMAP.md).
 *
 * The inline action buttons (view, install, run, edit, info) go first: they move to the top of the more menu.
 * After that the parts hide by priority, the lowest first: the icon on the left, the modified date, the size.
 * The name always stays (truncated in the middle when it does not fit).
 *
 * All widths are in the same unit (pixels on a device, any unit in tests).
 *
 * zh-CN:
 *
 * 决定文件或目录行较窄时哪些部分保持可见, 例如手机竖屏 4 列 (docs/explorer/ROADMAP.md 附录 B Q17 (b)).
 *
 * 行内操作按钮 (查看, 安装, 运行, 编辑, 信息) 最先收起, 移到更多菜单的顶部. 之后按优先级从低到高隐藏:
 * 左侧图标, 修改日期, 文件大小. 文件名始终保留 (放不下时在中间截断).
 *
 * 所有宽度使用同一单位 (设备上为像素, 测试中可用任意单位).
 */
internal object ExplorerRowCompaction {

    /**
     * The widths a row is made of.
     *
     * @param row the width of the row, its own paddings included
     * @param fixed the parts that always stay: paddings, margins of the text column and the more button
     * @param icon the icon on the left with its margins, taken away when the icon hides
     * @param iconlessGap the start margin the text column gets once the icon hides
     * @param actions the inline action buttons that are visible now, 0 when there are none
     * @param textMinimum the width the text column needs: the full second line of a usual row, at least a few characters of the name
     *
     * zh-CN: 行的组成宽度. row 为行宽 (含自身内边距); fixed 为始终保留的部分 (内边距, 文本列外边距, 更多按钮); icon 为左侧图标及其外边距;
     * iconlessGap 为图标隐藏后文本列的起始外边距; actions 为当前可见的行内操作按钮总宽 (没有时为 0); textMinimum 为文本列所需宽度
     * (常见行的完整第二行, 至少容纳名称的几个字符).
     */
    data class Widths(
        val row: Int,
        val fixed: Int,
        val icon: Int,
        val iconlessGap: Int,
        val actions: Int,
        val textMinimum: Int,
    )

    data class Layout(val actionsCollapsed: Boolean, val iconHidden: Boolean, val textWidth: Int) {
        companion object {
            val FULL = Layout(actionsCollapsed = false, iconHidden = false, textWidth = Int.MAX_VALUE)
        }
    }

    data class SecondLine(val dateShown: Boolean, val sizeShown: Boolean)

    fun resolve(widths: Widths): Layout {
        // Not measured yet (0) or no room for anything: keep the row as it is, the next measure decides.
        // zh-CN: 尚未测量 (0) 时保持原样, 由下一次测量决定.
        if (widths.row <= 0) return Layout.FULL
        fun text(collapsed: Boolean, hidden: Boolean) = widths.row - widths.fixed -
                (if (hidden) widths.iconlessGap else widths.icon) -
                (if (collapsed) 0 else widths.actions.coerceAtLeast(0))

        text(collapsed = false, hidden = false).let { if (it >= widths.textMinimum) return Layout(false, false, it) }
        val collapsed = widths.actions > 0
        text(collapsed, hidden = false).let { if (it >= widths.textMinimum) return Layout(collapsed, false, it) }
        return Layout(collapsed, iconHidden = true, textWidth = text(collapsed, hidden = true))
    }

    /**
     * The second line under the name: the size wins over the date, and a part that does not fit in full hides.
     *
     * zh-CN: 名称下方的第二行: 大小优先于日期, 放不下完整内容的部分隐藏.
     */
    fun secondLine(available: Int, date: Int, separator: Int, size: Int): SecondLine {
        if (date + separator + size <= available) return SecondLine(dateShown = true, sizeShown = true)
        if (size <= available) return SecondLine(dateShown = false, sizeShown = true)
        return SecondLine(dateShown = false, sizeShown = false)
    }

    /**
     * A directory row has the date alone on its second line.
     *
     * zh-CN: 目录行的第二行只有日期.
     */
    fun dateShown(available: Int, date: Int) = date <= available

    /**
     * A directory row whose icon hid narrows its more button from [regular] to [compact], the width of the button of
     * the file rows (appendix B Q18 (b)); the text column gains the difference.
     *
     * zh-CN: 图标已隐藏的目录行把更多按钮由 [regular] 收窄到 [compact] (与文件行的按钮同宽, 附录 B Q18 (b)); 文本列获得差值.
     */
    fun narrowMore(layout: Layout, regular: Int, compact: Int): Layout =
        if (layout.iconHidden && compact < regular) layout.copy(textWidth = layout.textWidth + regular - compact) else layout

}
