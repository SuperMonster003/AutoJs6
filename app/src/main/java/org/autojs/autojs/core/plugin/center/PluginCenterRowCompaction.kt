package org.autojs.autojs.core.plugin.center

/**
 * What a narrower Plugin Center cell leaves out (docs/plugin-center/ROADMAP.md appendix A Q92, T49, section 9 Q209, T104,
 * T111), as the narrow columns of the file explorer do (D19). There are three widths ([Width]):
 * - [Width.WIDE] (from [COMPACT_BELOW_DP]): the whole row.
 * - [Width.COMPACT] (below [COMPACT_BELOW_DP], for example the 320dp cells of 4 columns on a 1280dp tablet): the large
 *   plugin icon gives its width to the texts and a small one stands before the title (T112); the rest as in a wide cell.
 * - [Width.NARROW] (below [NARROW_BELOW_DP]; a phone of 360dp with 2 fixed columns has cells of 180dp): also
 *   - the main action cell (enable switch / download button): its action is the first item of "More", and a plugin that is
 *     not installed or a download in progress shows its button as a state icon at the end of the title (T104);
 *   - every state text: the badges ("Updatable", "Downloaded", "Reinstall required", "New", "Enabling failed"), the line
 *     of the download progress and state, the "Update" button. The title says the state in its color
 *     ([PluginCenterTitleColors]), an outlined warning at the end of the title an enabling or a download that failed;
 *   - the release dates in the version lines (Q203, T103).
 * The version and author lines are shortened with an ellipsis where they still do not fit. Independent of the width, the
 * "Update" button shows only on the line of the new version, beside the whole version text, and is left out when it does
 * not fit there (it no longer wraps to a line of its own). The fixed column counts apply as set.
 *
 * All widths are in the same unit (pixels on a device, any unit in tests).
 *
 * zh-CN: 较窄的插件中心单元格省略的内容 (docs/plugin-center/ROADMAP.md 附录 A Q92, T49, 第 9 节 Q209, T104, T111), 与文件管理器的窄列做法一致
 * (D19). 宽度分三档 ([Width]):
 * - [Width.WIDE] (不窄于 [COMPACT_BELOW_DP]): 完整的行.
 * - [Width.COMPACT] (窄于 [COMPACT_BELOW_DP], 例如 1280dp 平板 4 列时的 320dp 单元格): 大插件图标把宽度让给文字, 标题前显示小图标 (T112);
 *   其余同宽单元格.
 * - [Width.NARROW] (窄于 [NARROW_BELOW_DP]; 360dp 宽的手机固定 2 列时单元格为 180dp): 另外省略
 *   - 主操作格 (启用开关 / 下载按钮): 其操作是 "更多" 菜单的第一项; 未安装的插件或进行中的下载在标题末尾以状态图标显示其按钮 (T104);
 *   - 所有状态文字: 提示 ("可更新", "已下载", "需要重新安装", "新安装", "启用失败"), 下载进度与状态行, "更新" 按钮. 标题以颜色表达状态
 *     ([PluginCenterTitleColors]), 启用或下载失败时标题末尾显示描边的警告图标;
 *   - 版本行中的发布日期 (Q203, T103).
 * 仍放不下的版本行与作者行以省略号截断. 与宽度无关, "更新" 按钮只显示在新版本行中完整版本文字的后面, 放不下时不显示 (不再换到单独一行).
 * 固定列数照设置生效.
 *
 * 所有宽度使用同一单位 (设备上为像素, 测试中可用任意单位).
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
internal object PluginCenterRowCompaction {

    /**
     * A cell narrower than this (dp) is narrow: 180dp cells (a phone of 360dp in portrait with 2 fixed columns) keep about
     * 125dp for the version lines instead of nothing; 300dp cells and wider stay as they are.
     * zh-CN: 单元格窄于此值 (dp) 时为窄单元格: 180dp 的单元格 (360dp 宽的手机竖屏固定 2 列) 的版本行由几乎为零变为约 125dp; 300dp 及以上不变.
     */
    const val NARROW_BELOW_DP = 260

    /**
     * A cell narrower than this (dp) leaves out the large icon (Q209, T111): the 320dp cells of 2, 3 or 4 automatic columns
     * just above a step (640, 960, 1280dp) get about 76dp more for the texts, where the new version and the "Update" button
     * did not fit; phones in one column (360dp and wider) and 400dp cells keep it.
     * zh-CN: 单元格窄于此值 (dp) 时省略大图标 (Q209, T111): 自动列数刚好跨过一档 (640, 960, 1280dp) 时的 320dp 单元格, 文字多出约 76dp,
     * 原先放不下新版本与 "更新" 按钮; 单列的手机 (360dp 及以上) 与 400dp 单元格保留大图标.
     */
    const val COMPACT_BELOW_DP = 340

    /** The three widths of a cell. zh-CN: 单元格的三档宽度. */
    enum class Width { WIDE, COMPACT, NARROW }

    /**
     * The width class of a cell of [width] px; a width not known yet (0) is wide.
     * zh-CN: 宽 [width] px 的单元格的宽度档; 尚未得知宽度 (0) 时为宽.
     */
    fun widthOf(width: Int, density: Float): Width = when {
        width <= 0 -> Width.WIDE
        width < NARROW_BELOW_DP * density -> Width.NARROW
        width < COMPACT_BELOW_DP * density -> Width.COMPACT
        else -> Width.WIDE
    }

    /**
     * Whether a cell of [width] px is narrow; a width not known yet (0) is not.
     * zh-CN: 宽 [width] px 的单元格是否为窄单元格; 尚未得知宽度 (0) 时不是.
     */
    fun narrow(width: Int, density: Float): Boolean = widthOf(width, density) == Width.NARROW

    /**
     * Whether the "Update" button fits on the line of the new version: the whole version text, the gap and the button in
     * [available]. A width not known yet (negative) lets it show; the next measure decides.
     * zh-CN: "更新" 按钮能否放在新版本行: 完整的版本文字, 间距与按钮都在 [available] 之内. 尚未得知宽度 (负数) 时显示, 由下一次测量决定.
     */
    fun updateButtonFits(available: Int, text: Int, gap: Int, button: Int): Boolean =
        available < 0 || text + gap + button <= available

    /**
     * The version line of a cell: "1.1.0 (14) | 2026-11-07", or "1.1.0 (14)" in a narrow cell, where the date was cut off
     * anyway (Q203, T103; the details still show it).
     * zh-CN: 单元格的版本行: "1.1.0 (14) | 2026-11-07", 窄单元格中为 "1.1.0 (14)", 反正日期在那里会被截掉 (Q203, T103; 详情中仍显示).
     */
    fun versionSummary(versionName: String, versionCode: Long?, versionDate: String?, narrow: Boolean): String =
        PluginVersionSummaryFormatter.format(versionName, versionCode, versionDate.takeUnless { narrow })
}
