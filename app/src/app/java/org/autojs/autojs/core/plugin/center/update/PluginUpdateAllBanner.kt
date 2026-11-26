package org.autojs.autojs.core.plugin.center.update

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.format.Formatter
import android.view.ViewStub
import androidx.core.view.isVisible
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterUpdateAllBannerBinding

/**
 * The banner on top of the Plugin Center list (plugin-center P5.3, D8): "N plugins can be updated, X in total" with
 * "Update all", hidden while nothing can be updated. Inflated from [stub] the first time an update shows up, so a list
 * without updates costs no view; rebound only when the numbers, the theme color or the night mode changed (red line 9).
 *
 * zh-CN: 插件中心列表顶部的横幅 (plugin-center P5.3, D8): "N 个插件可更新, 共 X" 与 "全部更新", 没有可更新的插件时隐藏. 第一次出现更新时才从 [stub]
 * 展开, 没有更新的列表不多出视图; 只在数字, 主题色或夜间模式变化时重新绑定 (红线 9).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
internal class PluginUpdateAllBanner(private val stub: ViewStub, private val onUpdateAll: () -> Unit) {

    private var binding: PluginCenterUpdateAllBannerBinding? = null
    private var rendered: Pair<PluginUpdatableSet.Summary, Style>? = null

    private data class Style(val themeColor: Int, val night: Boolean)

    val isShown: Boolean get() = binding?.root?.isVisible == true

    fun render(summary: PluginUpdatableSet.Summary) {
        if (summary.isEmpty) {
            binding?.root?.isVisible = false
            rendered = null
            return
        }
        val banner = binding ?: PluginCenterUpdateAllBannerBinding.bind(stub.inflate()).also {
            binding = it
            it.pluginCenterUpdateAllBannerButton.setOnClickListener { onUpdateAll() }
        }
        banner.root.isVisible = true
        val style = Style(ThemeColorManager.colorPrimary, ViewUtils.isNightModeEnabled)
        if (rendered == summary to style) return
        val context = banner.root.context
        val resources = context.resources
        banner.pluginCenterUpdateAllBannerText.text = when {
            summary.bytes > 0 -> resources.getQuantityString(
                R.plurals.text_plugin_update_all_banner, summary.count, summary.count, Formatter.formatShortFileSize(context, summary.bytes),
            )
            else -> resources.getQuantityString(R.plurals.text_plugin_update_all_banner_without_size, summary.count, summary.count)
        }
        if (rendered?.second != style) {
            val window = context.getColor(R.color.window_background)
            val accent = ColorUtils.adjustColorForContrast(window, style.themeColor, BUTTON_MIN_CONTRAST)
            banner.pluginCenterUpdateAllBannerButton.setTextColor(accent)
            banner.root.background = GradientDrawable().apply {
                cornerRadius = CORNER_RADIUS_DP * resources.displayMetrics.density
                setColor(ColorUtils.applyAlpha(style.themeColor, FILL_ALPHA))
                setStroke((resources.displayMetrics.density + 0.5f).toInt().coerceAtLeast(1), ColorStateList.valueOf(ColorUtils.applyAlpha(style.themeColor, STROKE_ALPHA)))
            }
        }
        rendered = summary to style
    }

    private companion object {
        const val CORNER_RADIUS_DP = 8f
        const val FILL_ALPHA = 0.10
        const val STROKE_ALPHA = 0.30
        const val BUTTON_MIN_CONTRAST = 3.2
    }
}
