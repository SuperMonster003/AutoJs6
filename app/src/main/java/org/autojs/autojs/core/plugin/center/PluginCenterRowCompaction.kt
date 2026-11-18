package org.autojs.autojs.core.plugin.center

/**
 * What a narrow Plugin Center cell leaves out (docs/plugin-center/ROADMAP.md appendix A Q92, T49), as the narrow columns
 * of the file explorer do (D19). A cell narrower than [NARROW_BELOW_DP] (a phone of 360dp with 2 fixed columns has cells
 * of 180dp) keeps the title, the version and author lines, the description and "More", and leaves out:
 * - the plugin icon, whose width goes to the texts;
 * - the main action cell (enable switch / download button): its action becomes the first item of "More";
 * - the "Updatable" badge: the two version lines with the new version highlighted say the same ("Downloaded" and
 *   "Reinstall required" stay, nothing else in the cell says them);
 * - the "New" and "Enabling failed" badges: the title says them, as in every cell, in the theme color or the caution
 *   color ([PluginCenterTitleColors]).
 * A plugin that is not installed shows a small download mark before its version instead of the download button (Q95).
 * The version and author lines are shortened with an ellipsis where they do not fit. Independent of the width, the
 * "Update" button shows only on the line of the new version, beside the whole version text, and is left out when it does
 * not fit there (it no longer wraps to a line of its own). The fixed column counts apply as set.
 *
 * All widths are in the same unit (pixels on a device, any unit in tests).
 *
 * zh-CN: 较窄的插件中心单元格省略的内容 (docs/plugin-center/ROADMAP.md 附录 A Q92, T49), 与文件管理器的窄列做法一致 (D19). 单元格窄于
 * [NARROW_BELOW_DP] (360dp 宽的手机固定 2 列时单元格为 180dp) 时保留标题, 版本行与作者行, 描述与 "更多", 省略:
 * - 插件图标, 其宽度让给文字;
 * - 主操作格 (启用开关 / 下载按钮): 其操作成为 "更多" 菜单的第一项;
 * - "可更新" 提示: 新旧版本两行 (新版本高亮) 已表达同样的信息 ("已下载" 与 "需要重新安装" 保留, 单元格中没有其他地方表达它们);
 * - "新安装" 与 "启用失败" 提示: 与所有单元格一样由标题表达, 取主题色或警示色 ([PluginCenterTitleColors]).
 * 未安装的插件以版本号前的小下载标记代替下载按钮 (Q95).
 * 版本行与作者行放不下时以省略号截断. 与宽度无关, "更新" 按钮只显示在新版本行中完整版本文字的后面, 放不下时不显示 (不再换到单独一行).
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
     * Whether a cell of [width] px is narrow; a width not known yet (0) is not.
     * zh-CN: 宽 [width] px 的单元格是否为窄单元格; 尚未得知宽度 (0) 时不是.
     */
    fun narrow(width: Int, density: Float): Boolean = width > 0 && width < NARROW_BELOW_DP * density

    /**
     * Whether the "Update" button fits on the line of the new version: the whole version text, the gap and the button in
     * [available]. A width not known yet (negative) lets it show; the next measure decides.
     * zh-CN: "更新" 按钮能否放在新版本行: 完整的版本文字, 间距与按钮都在 [available] 之内. 尚未得知宽度 (负数) 时显示, 由下一次测量决定.
     */
    fun updateButtonFits(available: Int, text: Int, gap: Int, button: Int): Boolean =
        available < 0 || text + gap + button <= available
}
