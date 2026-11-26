package org.autojs.autojs.ui.log

import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.TextViewCompat
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.ThemeColorMutable
import org.autojs.autojs.util.ViewUtils

/**
 * The colors of the multi-select bar (the action mode) of the log page, after the theme color like the toolbar it covers
 * (docs/multi-column/ROADMAP.md P7.4, T14): a solid background in the theme color, without the bottom line in the accent
 * color that the AppCompat bar background draws, and the title, the close button and the action buttons in the day or
 * night color by the luminance of the theme color (as ThemeColorToolbar). It registers with [ThemeColorManager] (which
 * keeps a weak reference, so the page holds it), so the colors follow a theme color change while the bar shows. The bar
 * adds its title and buttons as the mode starts and its title changes, so the colors are applied again on each layout of
 * the bar (a no-op when nothing changed).
 *
 * zh-CN: 日志页多选栏 (action mode) 的颜色, 与它覆盖的工具栏一样跟随主题色 (docs/multi-column/ROADMAP.md P7.4, T14): 背景为纯色的主题色,
 * 不带 AppCompat 栏背景绘制的强调色底线; 标题, 关闭按钮与操作按钮按主题色亮度使用日间或夜间颜色 (与 ThemeColorToolbar 相同).
 * 它向 [ThemeColorManager] 登记 (后者持有弱引用, 因此由页面持有它), 多选栏显示期间主题色改变时颜色随之改变. 多选栏在模式开始与标题改变时
 * 才加入标题与按钮, 因此每次多选栏布局时重新应用颜色 (没有变化时不做任何事).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal class LogActionModeBarColors : ThemeColorMutable {

    private var bar: View? = null

    private val relayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> apply() }

    init {
        ThemeColorManager.add(this)
    }

    /**
     * Colors [bar] (the action mode bar of the page) until [detach].
     * zh-CN: 为 [bar] (页面的 action mode 栏) 着色, 直到 [detach].
     */
    fun attach(bar: View) {
        if (this.bar !== bar) {
            detach()
            this.bar = bar
            bar.addOnLayoutChangeListener(relayoutListener)
        }
        apply()
    }

    fun detach() {
        bar?.removeOnLayoutChangeListener(relayoutListener)
        bar = null
    }

    override fun setThemeColor(color: ThemeColor?) = apply()

    private fun apply() {
        val bar = bar ?: return
        val background = ThemeColorManager.colorPrimary
        val foreground = ViewUtils.getDayOrNightColorByLuminance(bar.context, background)
        if ((bar.background as? ColorDrawable)?.color != background) {
            bar.background = ColorDrawable(background)
        }
        val tint = ColorStateList.valueOf(foreground)
        descendants(bar).forEach { view ->
            when (view) {
                is TextView -> {
                    if (view.currentTextColor != foreground) view.setTextColor(foreground)
                    if (TextViewCompat.getCompoundDrawableTintList(view)?.defaultColor != foreground) {
                        TextViewCompat.setCompoundDrawableTintList(view, tint)
                    }
                }
                is ImageView -> if (ImageViewCompat.getImageTintList(view)?.defaultColor != foreground) {
                    ImageViewCompat.setImageTintList(view, tint)
                }
            }
        }
    }

    private fun descendants(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) (0 until root.childCount).forEach { yieldAll(descendants(root.getChildAt(it))) }
    }
}
