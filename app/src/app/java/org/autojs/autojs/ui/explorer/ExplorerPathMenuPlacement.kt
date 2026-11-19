package org.autojs.autojs.ui.explorer

/**
 * Width and horizontal position of the path menu panel (docs/explorer/ROADMAP.md D7 / T11).
 *
 * On a narrow host the panel keeps its previous geometry: the path row width minus [EDGE_INSET_DP] on each side,
 * starting [EDGE_INSET_DP] from the row's left edge. On a wide host ([ExplorerColumnPolicy.isWide]) it is at most
 * [WIDE_WIDTH_DP] wide and hangs below the "More" button: its end edge sits [EDGE_INSET_DP] inside the row's end
 * edge, which is the right edge in LTR and the left edge in RTL. Both cases also stay [EDGE_INSET_DP] inside the
 * visible window frame. All values are pixels in window coordinates; the panel is shown with an absolute
 * `Gravity.LEFT`, so the returned x is never mirrored by the window.
 *
 * zh-CN: 路径菜单面板的宽度与水平位置 (docs/explorer/ROADMAP.md D7 / T11).
 *
 * 窄屏宿主保持原有几何: 宽度为路径行宽减去两侧各 [EDGE_INSET_DP], 从路径行左边缘向内 [EDGE_INSET_DP] 处开始.
 * 宽屏宿主 ([ExplorerColumnPolicy.isWide]) 宽度不超过 [WIDE_WIDTH_DP], 挂在 "更多" 按钮下方: 面板末端距路径行末端
 * [EDGE_INSET_DP], LTR 下是右边缘, RTL 下是左边缘. 两种情况都不超出可见窗口区域两侧各 [EDGE_INSET_DP].
 * 所有值都是窗口坐标中的像素; 面板以绝对的 `Gravity.LEFT` 显示, 因此返回的 x 不会再被窗口镜像.
 */
internal object ExplorerPathMenuPlacement {

    const val WIDE_WIDTH_DP = 360

    const val EDGE_INSET_DP = 8

    data class Placement(val x: Int, val width: Int)

    /**
     * Places the panel below a path row at [anchorX] (window x of its left edge) that is [anchorWidth] wide, inside a
     * visible frame [frameWidth] wide. [density] converts the dp constants; [wide] and [rtl] describe the host.
     * Returns null when there is no room for a panel.
     *
     * zh-CN: 计算路径行 (左边缘窗口 x 为 [anchorX], 宽 [anchorWidth]) 下方面板的位置, 可见窗口区域宽 [frameWidth].
     * [density] 用于换算 dp 常量; [wide] 与 [rtl] 描述宿主. 放不下面板时返回 null.
     */
    fun place(anchorX: Int, anchorWidth: Int, frameWidth: Int, density: Float, wide: Boolean, rtl: Boolean): Placement? {
        val inset = px(EDGE_INSET_DP, density)
        val fitted = (anchorWidth - inset * 2).coerceAtMost(frameWidth - inset * 2)
        if (!wide) return Placement(anchorX + inset, fitted).takeIf { fitted > 0 }
        val width = fitted.coerceAtMost(px(WIDE_WIDTH_DP, density))
        if (width <= 0) return null
        val x = if (rtl) anchorX + inset else anchorX + anchorWidth - inset - width
        return Placement(x, width)
    }

    private fun px(dp: Int, density: Float) = Math.round(dp * density)
}
