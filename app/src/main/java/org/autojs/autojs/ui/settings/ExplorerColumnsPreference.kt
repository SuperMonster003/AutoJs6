package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import org.autojs.autojs.theme.preference.MaterialListPreference
import org.autojs.autojs6.R

/**
 * Settings > File manager > "Columns in portrait" / "Columns in landscape" (docs/explorer/ROADMAP.md D13 / P4.7): a
 * list of "Auto" and 1 to 4 columns stored in `ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` / `EXPLORER_COLUMNS_LANDSCAPE`.
 * The summary shows the choice and the note that many columns cut file names short (appendix B Q16 (a)); the main
 * file page reads the settings again when it comes back.
 *
 * zh-CN: 设置 > 文件管理器 > "竖屏列数" / "横屏列数" (ROADMAP D13 / P4.7): "自动" 与 1 到 4 列的列表, 存于
 * `ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` / `EXPLORER_COLUMNS_LANDSCAPE`. 摘要显示所选项与 "列较多时文件名会截断" 的提示
 * (附录 B Q16 (a)); 主界面文件页回到前台时重新读取设置.
 */
class ExplorerColumnsPreference : MaterialListPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    init {
        summaryProvider = SummaryProvider<ExplorerColumnsPreference> { preference ->
            listOfNotNull(preference.entry, preference.context.getString(R.string.text_explorer_columns_compact_hint)).joinToString(separator = "\n")
        }
    }
}
