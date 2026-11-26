package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import org.autojs.autojs.core.plugin.center.PluginCenterColumns
import org.autojs.autojs.theme.preference.MaterialPreference

/**
 * Plugin Center settings > Show > "Multi-column" (docs/plugin-center/ROADMAP.md D19 / P9.2, docs/multi-column/ROADMAP.md
 * T7): one item for all multi-column settings of the plugin lists (`PluginCenterKeys.MULTI_COLUMN`), handled as the
 * menu item "Multi-column" of the plugin lists and as Settings > File manager > "Multi-column"
 * ([ExplorerColumnsPreference]): the summary reads "Auto (portrait 1, landscape 2)" or "Portrait 2, landscape 4" when
 * tiled (the numbers estimated from the window and the display), a click opens the same dialog, and how the counts
 * work is behind a long click and "Learn more". The plugin lists read the settings again when they come back.
 *
 * zh-CN: 插件中心设置 > 显示 > "多栏显示" (docs/plugin-center/ROADMAP.md D19 / P9.2, docs/multi-column/ROADMAP.md T7): 一个设置项
 * 对应插件列表的全部多栏显示设置 (`PluginCenterKeys.MULTI_COLUMN`), 处理方式与插件列表菜单的 "多栏显示" 以及 设置 > 文件管理器 >
 * "多栏显示" ([ExplorerColumnsPreference]) 相同: 平铺时副标题为 "自动 (竖 1, 横 2)" 或 "竖 2, 横 4" (数字按窗口与显示屏估算), 点按
 * 打开同一个对话框, 列数的说明放在长按与 "了解更多" 中. 插件列表回到前台时重新读取设置.
 */
class PluginCenterColumnsPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    init {
        isPersistent = false
        longClickPrompt = PluginCenterColumns.details(context)
        summaryProvider = SummaryProvider<PluginCenterColumnsPreference> { preference -> PluginCenterColumns.summary(preference.context) }
    }

    override fun onClick() {
        if (handleUnavailableClickIfNeeded()) return
        PluginCenterColumns.showDialog(context) { notifyChanged() }
        super.onClick()
    }
}
