package org.autojs.autojs.ui.explorer

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import androidx.annotation.ColorInt
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * The mark of the active pane while the file page shows several (docs/multi-column/ROADMAP.md P5.2, T32): the path row
 * of that pane takes a light tint of the theme color with a line of it at the bottom. The line keeps a contrast of at
 * least [MIN_LINE_CONTRAST] against the window background (a light theme color would vanish on a light page), the tint
 * is the line at [TINT_ALPHA].
 *
 * zh-CN: 文件页显示多栏时活动栏的标记 (docs/multi-column/ROADMAP.md P5.2, T32): 该栏的路径行带主题色的浅底色, 底部有一条主题色线.
 * 线与窗口背景的对比度不低于 [MIN_LINE_CONTRAST] (浅色主题色在浅色页面上会看不见), 底色为该线颜色的 [TINT_ALPHA] 不透明度.
 */
internal object ExplorerActivePaneMark {

    /** The least contrast of the line against the window background. zh-CN: 线与窗口背景的最低对比度. */
    const val MIN_LINE_CONTRAST = 3.0

    /** The opacity of the tint. zh-CN: 底色的不透明度. */
    const val TINT_ALPHA = 0.12

    /** The height of the line. zh-CN: 线的高度. */
    const val LINE_HEIGHT_DP = 2F

    /** The color of the line for [themeColor] on [background]. zh-CN: [background] 上 [themeColor] 对应的线的颜色. */
    @ColorInt
    fun lineColor(@ColorInt background: Int, @ColorInt themeColor: Int): Int =
        ColorUtils.adjustColorForContrast(background, themeColor, MIN_LINE_CONTRAST)

    /** The background of the path row of the active pane. zh-CN: 活动栏路径行的背景. */
    fun drawable(context: Context, @ColorInt themeColor: Int): Drawable {
        val line = lineColor(context.getColor(R.color.window_background), themeColor)
        val lineHeight = (LINE_HEIGHT_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        return LayerDrawable(arrayOf(ColorDrawable(ColorUtils.applyAlpha(line, TINT_ALPHA)), ColorDrawable(line))).apply {
            setLayerGravity(1, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
            setLayerHeight(1, lineHeight)
        }
    }
}
