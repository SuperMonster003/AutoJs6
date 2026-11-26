package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil

/**
 * The line of the new version in a Plugin Center row: the version text and, after it, the "Update" button (appendix A
 * Q92, T49). Before each measure it checks whether the whole text, the gap and the button fit into its width; when they
 * do not, the button is gone and the text takes the line, shortened with an ellipsis if need be. The button never wraps
 * to a line of its own (it used to, T33). The first child is the text, the second the button.
 *
 * zh-CN: 插件中心列表行的新版本行: 版本文字与其后的 "更新" 按钮 (附录 A Q92, T49). 每次测量前检查完整文字, 间距与按钮能否放进其宽度;
 * 放不下时按钮不显示, 文字占用整行, 必要时以省略号截断. 按钮不再换到单独一行 (原为 T33 的做法). 第一个子视图为文字, 第二个为按钮.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
class PluginCenterUpdateLine @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    /** Whether the button got its place at the last measure; tests read it. zh-CN: 上次测量时按钮是否放得下; 供测试读取. */
    var buttonFits: Boolean = true
        private set

    /**
     * Whether the button may show at all; a narrow cell shows no "Update" button (T104).
     * zh-CN: 是否允许显示按钮; 窄单元格不显示 "更新" 按钮 (T104).
     */
    var buttonAllowed: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /**
     * Whether a button that fits keeps its place without showing: while plugins are selected a tap on the cell toggles it,
     * so the cell shows no buttons (plugin-center P25).
     * zh-CN: 放得下的按钮是否只保留位置而不显示: 选择插件期间点按单元格切换其选择, 因此单元格不显示按钮 (plugin-center P25).
     */
    var buttonHidden: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val text = getChildAt(0) as? TextView
        val button = getChildAt(1)
        if (text != null && button != null) {
            buttonFits = if (!buttonAllowed) false else if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) true else {
                val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                button.measure(unspecified, unspecified)
                PluginCenterRowCompaction.updateButtonFits(
                    available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight,
                    text = textWidth(text),
                    gap = horizontalMargins(text) + horizontalMargins(button),
                    button = button.measuredWidth,
                )
            }
            val visibility = when {
                !buttonFits -> View.GONE
                buttonHidden -> View.INVISIBLE
                else -> View.VISIBLE
            }
            if (button.visibility != visibility) button.visibility = visibility
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun textWidth(view: TextView): Int {
        val content = view.text
        val paddings = view.paddingLeft + view.paddingRight
        if (content.isNullOrEmpty()) return paddings
        return ceil(view.paint.measureText(content, 0, content.length)).toInt() + paddings
    }

    private fun horizontalMargins(view: View): Int {
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return 0
        return params.marginStart + params.marginEnd
    }
}
