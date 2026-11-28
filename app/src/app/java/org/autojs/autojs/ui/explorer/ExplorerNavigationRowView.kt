package org.autojs.autojs.ui.explorer

import android.annotation.SuppressLint
import android.content.Context
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.children
import org.autojs.autojs6.R
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One row of buttons at the top of the path menu, laid out by [ExplorerNavigationLayout] (docs/explorer/ROADMAP.md
 * D19 / T22, appendix B Q34): every button is centered on the center the layout gives it, mirrored in RTL; in an
 * [ExplorerNavigationLayout.Distribution.EQUAL] row it is as wide as its share, in an
 * [ExplorerNavigationLayout.Distribution.ALIGNED_ENDS] row as wide as its content (at most the room around its center, at
 * least 48dp when that room allows). All buttons of a row are as high as the highest one, so that their texts, which
 * start at the top of a text area of a fixed number of lines, share the baseline of their first line. The texts of a row
 * of several lines shrink together, a little, where a word would not fit its button (multi-column P7.1, see
 * [ExplorerNavigationLayout.labelScale]) or a text would need more lines than the row has (T62, see
 * [ExplorerNavigationLayout.lineFitScale]).
 *
 * zh-CN: 路径菜单顶部的一排按钮, 按 [ExplorerNavigationLayout] 排列 (ROADMAP D19 / T22, 附录 B Q34): 每个按钮以布局给出的中心
 * 居中, RTL 下镜像; 等分排中按钮宽度为等分宽度, 首尾对齐排中按钮取内容宽度 (不超过其中心两侧可用的空间, 空间允许时不小于 48dp).
 * 同一排的按钮高度一致 (取最高者), 文字从固定行数的文字区顶部排起, 因此第一行文字基线一致. 多行一排中有单词放不下其按钮时, 整排文字
 * 一起略微缩小 (multi-column P7.1, 见 [ExplorerNavigationLayout.labelScale]); 有文字需要的行数多于该排行数时也是如此 (T62, 见
 * [ExplorerNavigationLayout.lineFitScale]).
 */
@SuppressLint("ViewConstructor")
internal class ExplorerNavigationRowView(
    context: Context,
    val row: ExplorerNavigationLayout.Row,
) : ViewGroup(context) {

    private val minButtonWidth = (resources.displayMetrics.density * MIN_BUTTON_DP).roundToInt()

    /** The text sizes (px) the texts were created with. zh-CN: 各文字创建时的字号 (px). */
    private val createdTextSizes = HashMap<TextView, Float>()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val buttons = children.filter { it.visibility != GONE }.toList()
        val limits = ExplorerNavigationLayout.maxButtonWidths(row, inner)
        val equal = row.distribution == ExplorerNavigationLayout.Distribution.EQUAL
        if (row.lines > 1) fitTexts(buttons, limits)
        var height = 0
        buttons.forEachIndexed { index, button ->
            val limit = limits.getOrElse(index) { 0 }
            button.measure(MeasureSpec.makeMeasureSpec(limit, if (equal) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            height = maxOf(height, button.measuredHeight)
        }
        buttons.forEachIndexed { index, button ->
            val limit = limits.getOrElse(index) { 0 }
            val buttonWidth = if (equal) limit else button.measuredWidth.coerceIn(min(minButtonWidth, limit), limit)
            button.measure(MeasureSpec.makeMeasureSpec(buttonWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(width, height + paddingTop + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val buttons = children.filter { it.visibility != GONE }.toList()
        val inner = (r - l - paddingLeft - paddingRight).coerceAtLeast(0)
        val offsets = ExplorerNavigationLayout.offsets(row, buttons.map(View::getMeasuredWidth), inner, layoutDirection == LAYOUT_DIRECTION_RTL)
        buttons.forEachIndexed { index, button ->
            val x = paddingLeft + offsets.getOrElse(index) { 0 }
            button.layout(x, paddingTop, x + button.measuredWidth, paddingTop + button.measuredHeight)
        }
    }

    override fun shouldDelayChildPressedState() = false

    /**
     * Scales the texts of [buttons] by [ExplorerNavigationLayout.labelScale] for buttons at most [limits] wide, so that
     * no word is broken in the middle (multi-column P7.1). The scale is taken from the sizes the texts were created
     * with, so measuring again gives the same sizes.
     * zh-CN: 按 [ExplorerNavigationLayout.labelScale] 缩放 [buttons] 的文字 (按钮宽度不超过 [limits]), 使单词不从中间断开
     * (multi-column P7.1). 比例按文字创建时的字号计算, 因此再次测量得到相同的字号.
     */
    private fun fitTexts(buttons: List<View>, limits: List<Int>) {
        val texts = buttons.mapNotNull { it.findViewById<TextView>(R.id.explorer_menu_button_text) }
        if (texts.isEmpty() || texts.size != buttons.size) return
        val sizes = texts.map { text -> createdTextSizes.getOrPut(text) { text.textSize } }
        val widestRuns = texts.mapIndexed { index, text -> widestRun(text, sizes[index]) }
        val rooms = buttons.mapIndexed { index, button ->
            limits.getOrElse(index) { 0 } - button.paddingLeft - button.paddingRight - texts[index].totalPaddingLeft - texts[index].totalPaddingRight
        }
        // A text that needs more lines than the row has shrinks the row too (T62). zh-CN: 需要的行数多于该排行数的文字同样使整排缩小 (T62).
        val scale = ExplorerNavigationLayout.lineFitScale(ExplorerNavigationLayout.labelScale(widestRuns, rooms)) { candidate ->
            texts.indices.all { index -> lineCount(texts[index], sizes[index] * candidate, rooms[index]) <= row.lines }
        }
        texts.forEachIndexed { index, text ->
            val size = sizes[index] * scale
            if (abs(text.textSize - size) > 0.01f) text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
    }

    /**
     * The width at [size] px of the widest run of the text of [view] that cannot be broken across lines.
     * zh-CN: [view] 的文字中不能跨行断开的最宽片段在 [size] px 下的宽度.
     */
    private fun widestRun(view: TextView, size: Float): Float {
        val text = view.text.toString()
        val paint = TextPaint(view.paint).apply { textSize = size }
        val breaks = BreakIterator.getLineInstance(view.textLocale).apply { setText(text) }
        var widest = 0f
        var start = breaks.first()
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            var visibleEnd = end
            while (visibleEnd > start && Character.isWhitespace(text[visibleEnd - 1])) visibleEnd--
            if (visibleEnd > start) widest = maxOf(widest, paint.measureText(text, start, visibleEnd))
            start = end
            end = breaks.next()
        }
        return widest
    }

    /**
     * The lines the text of [view] takes at [size] px in [room] px, broken as the view breaks it.
     * zh-CN: [view] 的文字以 [size] px 排在 [room] px 宽度内时的行数, 断行方式与该视图相同.
     */
    private fun lineCount(view: TextView, size: Float, room: Int): Int {
        if (room <= 0) return Int.MAX_VALUE
        val text = view.text
        val paint = TextPaint(view.paint).apply { textSize = size }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, room)
            .setBreakStrategy(view.breakStrategy)
            .setHyphenationFrequency(view.hyphenationFrequency)
            .setIncludePad(view.includeFontPadding)
            .setLineSpacing(view.lineSpacingExtra, view.lineSpacingMultiplier)
            .build()
            .lineCount
    }

    private companion object {
        const val MIN_BUTTON_DP = 48
    }
}
