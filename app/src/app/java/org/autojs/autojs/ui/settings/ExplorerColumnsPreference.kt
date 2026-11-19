package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.ui.explorer.ExplorerColumnsDialog

/**
 * Settings > File manager > "Columns" (docs/explorer/ROADMAP.md D13 / P4.7): one item for both stored settings
 * (`ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` / `EXPLORER_COLUMNS_LANDSCAPE`), handled as the path menu row "Columns":
 * the summary reads "Auto (portrait 2, landscape 3)" or "Portrait 2, landscape 4" (the automatic counts estimated
 * from the window and the display), and a click opens the same dialog. How the counts and narrow rows work is behind
 * a long click and "Learn more" of the dialog (maintainer, 2026-11-07). The main file page reads the settings again
 * when it comes back.
 *
 * zh-CN: 设置 > 文件管理器 > "列数" (ROADMAP D13 / P4.7): 一个设置项对应两个已保存的设置 (`ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` /
 * `EXPLORER_COLUMNS_LANDSCAPE`), 处理方式与路径菜单 "列数" 行相同: 副标题为 "自动 (竖 2, 横 3)" 或 "竖 2, 横 4" (自动列数按窗口与
 * 显示屏估算), 点按打开同一个对话框. 列数与窄行的说明放在长按与对话框的 "了解更多" 中 (维护者 2026-11-07). 主界面文件页回到前台时
 * 重新读取设置.
 */
class ExplorerColumnsPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    init {
        isPersistent = false
        summaryProvider = SummaryProvider<ExplorerColumnsPreference> { preference ->
            val settings = ExplorerColumnsDialog.settings()
            ExplorerColumnsDialog.summary(preference.context, settings, ExplorerColumnsDialog.estimatedCounts(preference.context, settings))
        }
    }

    override fun onClick() {
        if (handleUnavailableClickIfNeeded()) return
        ExplorerColumnsDialog.show(context) { notifyChanged() }
        super.onClick()
    }
}
