package org.autojs.autojs.ui.explorer

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils.setAlphaComponent
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.xmlpull.v1.XmlPullParser
import kotlin.math.roundToInt

/**
 * The check box of the checkable items in the popup menus of the file manager (for example "Record folders" in the
 * "More" menu of the recent items page), in the theme color instead of the fixed accent color (docs/multi-column/ROADMAP.md
 * P7.2, T14): the platform indicator of the popup theme, tinted like the check boxes of the dialogs (the theme color
 * adjusted for contrast with the window background, 2.3 when checked, 1.9 at 60% when not; dimmed when disabled). A
 * popup menu inflates it anew each time it shows (it has no constant state, so the resources do not cache it), so it
 * follows the current theme color. Used through the theme overlay [R.style.ExplorerPopupMenu_ThemeColorCheckBox].
 *
 * It delegates to the indicator instead of extending the platform DrawableWrapper, whose package-private abstract
 * members an app cannot implement.
 *
 * zh-CN: 文件管理器弹出菜单中可勾选项的复选框 (例如最近访问页 "更多" 菜单中的 "记录文件夹"), 使用主题色而不是固定的强调色
 * (docs/multi-column/ROADMAP.md P7.2, T14): 采用弹出菜单主题的平台指示器, 着色方式与对话框的复选框相同 (主题色按窗口背景调整对比度,
 * 勾选时 2.3, 未勾选时 1.9 且 60% 不透明度; 禁用时变淡). 弹出菜单每次显示时重新加载它 (它没有 constant state, 资源不会缓存它),
 * 因此跟随当前主题色. 经主题叠加样式 [R.style.ExplorerPopupMenu_ThemeColorCheckBox] 使用.
 *
 * 它委托给指示器, 而不是继承平台的 DrawableWrapper, 因为后者包内可见的抽象成员无法由应用实现.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class ExplorerThemeColorCheckBoxDrawable : Drawable(), Drawable.Callback {

    /** The tint in use (read by the device test). zh-CN: 当前使用的着色 (供设备测试读取). */
    var colors: ColorStateList? = null
        private set

    private var indicator: Drawable? = null

    override fun inflate(r: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(r, parser, attrs, theme)
        val value = TypedValue()
        val platform = theme
            ?.takeIf { it.resolveAttribute(android.R.attr.listChoiceIndicatorMultiple, value, true) && value.resourceId != 0 }
            ?.let { ResourcesCompat.getDrawable(r, value.resourceId, it) }
            ?: ResourcesCompat.getDrawable(r, androidx.appcompat.R.drawable.abc_btn_check_material, theme)
        val tint = colorsFor(ResourcesCompat.getColor(r, R.color.window_background, theme), ThemeColorManager.colorPrimary)
        colors = tint
        indicator = platform?.mutate()?.also { inner ->
            inner.setTintList(tint)
            inner.callback = this
            inner.state = state
            inner.bounds = bounds
        }
    }

    override fun draw(canvas: Canvas) {
        indicator?.draw(canvas)
    }

    override fun onBoundsChange(bounds: Rect) {
        indicator?.bounds = bounds
    }

    override fun isStateful() = indicator?.isStateful ?: false

    override fun onStateChange(state: IntArray) = indicator?.setState(state) ?: false

    override fun jumpToCurrentState() {
        indicator?.jumpToCurrentState()
    }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        indicator?.setVisible(visible, restart)
        return super.setVisible(visible, restart)
    }

    override fun getIntrinsicWidth() = indicator?.intrinsicWidth ?: -1

    override fun getIntrinsicHeight() = indicator?.intrinsicHeight ?: -1

    override fun getPadding(padding: Rect) = indicator?.getPadding(padding) ?: false

    override fun setHotspot(x: Float, y: Float) {
        indicator?.setHotspot(x, y)
    }

    override fun setHotspotBounds(left: Int, top: Int, right: Int, bottom: Int) {
        indicator?.setHotspotBounds(left, top, right, bottom)
    }

    override fun getAlpha() = indicator?.alpha ?: 0xFF

    override fun setAlpha(alpha: Int) {
        indicator?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        indicator?.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun invalidateDrawable(who: Drawable) = invalidateSelf()

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = scheduleSelf(what, `when`)

    override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)

    companion object {

        private const val DISABLED_ALPHA = 0.38f

        /**
         * The tint for [themeColor] on [background].
         * zh-CN: [themeColor] 在 [background] 上的着色.
         */
        fun colorsFor(background: Int, themeColor: Int): ColorStateList {
            val checked = ColorUtils.adjustColorForContrast(background, themeColor, 2.3)
            val unchecked = ColorUtils.adjustColorForContrast(background, themeColor, 1.9, 0.6)
            fun dimmed(color: Int) = setAlphaComponent(color, (Color.alpha(color) * DISABLED_ALPHA).roundToInt())
            return ColorStateList(
                arrayOf(
                    intArrayOf(-android.R.attr.state_enabled, android.R.attr.state_checked),
                    intArrayOf(-android.R.attr.state_enabled),
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf(),
                ),
                intArrayOf(dimmed(checked), dimmed(unchecked), checked, unchecked),
            )
        }
    }
}
