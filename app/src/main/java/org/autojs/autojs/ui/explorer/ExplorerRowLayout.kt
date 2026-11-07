package org.autojs.autojs.ui.explorer

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil

/**
 * The horizontal row of a file or directory entry. Before each measure it tells its view holder the width it got,
 * so the holder can hide parts of a narrow row first ([ExplorerRowCompaction]). Changes of the column count, rotation
 * and split screen all reach the row as a new width, without a rebind.
 *
 * zh-CN: 文件或目录条目的水平行. 每次测量前把得到的宽度告诉视图持有者, 使其先隐藏窄行中的部分 ([ExplorerRowCompaction]).
 * 列数变化, 旋转与分屏都以新宽度到达, 不需要重新绑定.
 */
class ExplorerRowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    var beforeMeasure: ((width: Int) -> Unit)? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            beforeMeasure?.invoke(MeasureSpec.getSize(widthMeasureSpec))
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    internal companion object {

        /**
         * The name keeps at least this width before anything else is weighed (about six characters).
         *
         * zh-CN: 名称至少保留的宽度 (约 6 个字符).
         */
        const val NAME_MINIMUM_DP = 48f

        /**
         * A usual second line decides the layout of every row alike, so rows of one width look the same:
         * a date (all dates have the same length) and a size of 99.9 KiB.
         *
         * zh-CN: 以常见的第二行统一决定同宽各行的布局, 使同宽的行外观一致: 一个日期 (各日期长度相同) 与 99.9 KiB 的大小.
         */
        const val REFERENCE_DATE = 1_767_225_600_000L
        const val REFERENCE_SIZE = 102_297L

        /**
         * The width a child with a fixed layout width takes, its margins included, or 0 when it is gone.
         *
         * zh-CN: 固定宽度的子视图占用的宽度 (含外边距), 不可见 (GONE) 时为 0.
         */
        fun fixedWidth(view: View): Int {
            if (view.visibility == View.GONE) return 0
            return (view.layoutParams?.width ?: 0).coerceAtLeast(0) + horizontalMargins(view)
        }

        fun horizontalMargins(view: View): Int {
            val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return 0
            return params.marginStart + params.marginEnd
        }

        /**
         * The width a single line text needs in full, its paddings included.
         *
         * zh-CN: 单行文本完整显示所需的宽度 (含内边距).
         */
        fun textWidth(view: TextView, text: CharSequence? = view.text): Int {
            val paddings = view.paddingLeft + view.paddingRight
            if (text.isNullOrEmpty()) return paddings
            return ceil(view.paint.measureText(text, 0, text.length)).toInt() + paddings
        }

    }

}
