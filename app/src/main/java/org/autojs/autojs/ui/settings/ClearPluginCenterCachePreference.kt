package org.autojs.autojs.ui.settings

import android.content.Context
import android.text.format.Formatter
import android.util.AttributeSet
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterCache
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Developer options > clear plugin center cache: measures the caches of [PluginCenterCache], lists their usage and
 * clears them after confirmation.
 *
 * zh-CN: 开发者选项 > 清理插件中心缓存: 统计 [PluginCenterCache] 的各项缓存, 列出占用, 确认后清理.
 *
 * Created by Claude (Opus 5.5) on Nov 5, 2026.
 */
class ClearPluginCenterCachePreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    override fun onClick() {
        val context = context
        CoroutineScope(Dispatchers.Main).launch {
            val usages = withContext(Dispatchers.IO) { PluginCenterCache.measure(context) }
            if (isGone(context)) return@launch
            if (usages.sumOf { it.bytes } <= 0L) {
                PluginCenterCache.clearMemoryCaches(context)
                ViewUtils.showToast(context, R.string.text_plugin_center_cache_empty)
                return@launch
            }
            showConfirmation(context, usages)
        }
    }

    private fun showConfirmation(context: Context, usages: List<PluginCenterCache.Usage>) {
        val lines = usages.map { usage ->
            "${context.getString(labelOf(usage.part))}: ${Formatter.formatFileSize(context, usage.bytes)}"
        }
        val keptBytes = usages.sumOf { it.keptBytes }
        val keptLine = if (keptBytes > 0L) {
            listOf("", context.getString(R.string.text_plugin_center_cache_downloads_kept, Formatter.formatFileSize(context, keptBytes)))
        } else {
            emptyList()
        }
        MaterialDialog.Builder(context)
            .title(R.string.text_clear_plugin_center_cache)
            .content(context.getString(R.string.content_clear_plugin_center_cache, (lines + keptLine).joinToString("\n")))
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_caution)
            .onPositive { _, _ -> clear(context) }
            .widgetThemeColor()
            .showAdaptive()
    }

    private fun clear(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            val freed = withContext(Dispatchers.IO) { PluginCenterCache.clear(appContext) }
            ViewUtils.showToast(
                appContext,
                appContext.getString(R.string.text_plugin_center_cache_cleared, Formatter.formatFileSize(appContext, freed)),
            )
        }
    }

    private fun isGone(context: Context) = context.findActivity()?.let { it.isFinishing || it.isDestroyed } == true

    private fun labelOf(part: PluginCenterCache.Part) = when (part) {
        PluginCenterCache.Part.ONLINE_INDEX -> R.string.text_plugin_center_cache_online_index
        PluginCenterCache.Part.INSTALLED_METADATA -> R.string.text_plugin_center_cache_installed_metadata
        PluginCenterCache.Part.DOWNLOADS -> R.string.text_plugin_center_cache_downloads
        PluginCenterCache.Part.IMAGES -> R.string.text_plugin_center_cache_images
    }

}
