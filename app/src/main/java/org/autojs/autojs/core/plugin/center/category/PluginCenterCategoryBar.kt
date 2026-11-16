package org.autojs.autojs.core.plugin.center.category

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Draws the category chips into [container] (inside [scrollView]) and reports clicks. Chip views are reused across
 * renders and only rebound when their chip, the theme color or the night mode changed, so a list snapshot costs at most
 * a few text updates (plugin-center roadmap red line 9).
 *
 * zh-CN: 把分类标签绘制到 [container] (位于 [scrollView] 中) 并报告点击. 标签视图在多次渲染间复用,
 * 只在标签本身, 主题色或夜间模式变化时重新绑定, 因此一次列表快照最多带来少量文字更新 (plugin-center roadmap 红线 9).
 */
internal class PluginCenterCategoryBar(
    private val scrollView: HorizontalScrollView,
    private val container: LinearLayout,
    private val onChipClick: (PluginInstallWizardCategory?) -> Unit,
) {

    private val context = container.context
    private val chipViews = ArrayList<TextView>()
    private var renderedChips: List<PluginCenterCategoryChip>? = null
    private var renderedStyle: Style? = null
    private lateinit var currentPalette: Palette

    fun render(chips: List<PluginCenterCategoryChip>) {
        scrollView.isVisible = true
        val style = Style(ThemeColorManager.colorPrimary, ViewUtils.isNightModeEnabled)
        val previous = renderedChips
        if (previous == chips && style == renderedStyle) return
        val palette = if (style == renderedStyle) null else Palette.of(context, style)
        chips.forEachIndexed { index, chip ->
            val view = chipViews.getOrNull(index) ?: createChipView().also { chipViews += it; container.addView(it) }
            view.isVisible = true
            if (palette != null || previous?.getOrNull(index) != chip) bindChip(view, chip, palette ?: currentPalette)
        }
        for (index in chips.size until chipViews.size) chipViews[index].isVisible = false
        if (palette != null) currentPalette = palette
        renderedStyle = style
        renderedChips = chips

        val selectedIndex = chips.indexOfFirst { it.isSelected }
        val previousSelected = previous?.firstOrNull { it.isSelected }?.category
        if (selectedIndex >= 0 && (previous == null || previousSelected != chips[selectedIndex].category)) {
            reveal(chipViews[selectedIndex], immediately = previous == null)
        }
    }

    private fun createChipView(): TextView = AppCompatTextView(context).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(CHIP_SPACING_DP)
        }
        minHeight = dp(CHIP_MIN_HEIGHT_DP)
        gravity = Gravity.CENTER
        setPaddingRelative(dp(CHIP_PADDING_HORIZONTAL_DP), 0, dp(CHIP_PADDING_HORIZONTAL_DP), 0)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, CHIP_TEXT_SIZE_SP)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        isClickable = true
        isFocusable = true
        setOnClickListener { view -> (view.tag as? PluginCenterCategoryChip)?.let { onChipClick(it.category) } }
    }

    private fun bindChip(view: TextView, chip: PluginCenterCategoryChip, palette: Palette) {
        view.tag = chip
        val title = context.getString(chip.category?.titleRes ?: R.string.text_all)
        val textColor = if (chip.isSelected) palette.selectedText else palette.text
        val countColor = if (chip.isSelected) palette.selectedCount else palette.count
        view.text = when (val count = chip.count) {
            null -> title
            else -> SpannableStringBuilder(title).append(' ').append(count.toString(), ForegroundColorSpan(countColor), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        view.setTextColor(textColor)
        view.background = if (chip.isSelected) palette.selectedBackground() else palette.background()
        view.isSelected = chip.isSelected
        view.contentDescription = when (val count = chip.count) {
            null -> title
            else -> context.resources.getQuantityString(R.plurals.text_plugin_center_category_chip_description, count, title, count)
        }
    }

    private fun reveal(view: TextView, immediately: Boolean) {
        view.doOnPreDraw {
            if (!view.isAttachedToWindow || !view.isVisible) return@doOnPreDraw
            val margin = dp(CHIP_SPACING_DP)
            scrollView.requestChildRectangleOnScreen(container, Rect(view.left - margin, view.top, view.right + margin, view.bottom), immediately)
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density + 0.5f).toInt()

    private data class Style(val themeColor: Int, val night: Boolean)

    private class Palette(
        val text: Int,
        val count: Int,
        val selectedText: Int,
        val selectedCount: Int,
        private val stroke: Int,
        private val selectedFill: Int,
        private val ripple: Int,
        private val radius: Float,
        private val strokeWidth: Int,
        private val pillInset: Int,
    ) {
        fun background() = withRipple(shape().apply { setColor(Color.TRANSPARENT); setStroke(strokeWidth, stroke) })
        fun selectedBackground() = withRipple(shape().apply { setColor(selectedFill) })

        private fun shape() = GradientDrawable().apply { cornerRadius = radius }

        // The pill is drawn [pillInset] inside the top and the bottom of the 32dp chip, which stays the touch area (Q56).
        // zh-CN: 胶囊绘制在 32dp 标签上下各内缩 [pillInset] 处, 标签本身仍是可点范围 (Q56).
        private fun withRipple(content: GradientDrawable) =
            InsetDrawable(RippleDrawable(ColorStateList.valueOf(ripple), content, shape().apply { setColor(Color.WHITE) }), 0, pillInset, 0, pillInset)

        companion object {
            private fun withAlpha(color: Int, alpha: Int) = (alpha shl 24) or (color and 0x00FFFFFF)

            fun of(context: android.content.Context, style: Style): Palette {
                val window = context.getColor(R.color.window_background)
                // The chip fill stays the theme color, darkened or lightened only as far as needed to stand out from the page.
                // zh-CN: 标签填充色保持为主题色, 仅在需要与页面区分时适度加深或提亮.
                val fill = ColorUtils.adjustColorForContrast(window, style.themeColor, SELECTED_FILL_MIN_CONTRAST)
                val onFill = if (ColorUtils.isLuminanceLight(fill)) Color.BLACK else Color.WHITE
                val density = context.resources.displayMetrics.density
                return Palette(
                    text = context.getColor(R.color.text_color_primary_alpha_70),
                    count = context.getColor(R.color.text_color_primary_alpha_40),
                    selectedText = withAlpha(onFill, 0xDE),
                    selectedCount = withAlpha(onFill, 0x99),
                    stroke = context.getColor(R.color.text_color_primary_alpha_20),
                    selectedFill = fill,
                    ripple = context.getColor(R.color.text_color_primary_alpha_20),
                    radius = CHIP_MIN_HEIGHT_DP * density / 2f,
                    strokeWidth = (density + 0.5f).toInt().coerceAtLeast(1),
                    pillInset = ((CHIP_MIN_HEIGHT_DP - CHIP_PILL_HEIGHT_DP) * density / 2f + 0.5f).toInt(),
                )
            }
        }
    }

    private companion object {
        /** The touch height of a chip; the pill drawn inside is [CHIP_PILL_HEIGHT_DP] high (plugin-center P8, appendix A Q56). */
        const val CHIP_MIN_HEIGHT_DP = 32
        const val CHIP_PILL_HEIGHT_DP = 24
        const val CHIP_PADDING_HORIZONTAL_DP = 10
        const val CHIP_SPACING_DP = 8
        const val CHIP_TEXT_SIZE_SP = 13f
        const val SELECTED_FILL_MIN_CONTRAST = 1.6
    }

}
