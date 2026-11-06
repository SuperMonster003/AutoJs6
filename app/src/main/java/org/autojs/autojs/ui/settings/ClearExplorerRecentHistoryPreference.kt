package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Settings > File manager > "Clear recent items" (docs/explorer/ROADMAP.md P2.4, T6): after a confirmation, removes
 * the recent directories and files of the path menu ([ExplorerKeys.clearRecentItems]); the switch "Record recent
 * items" stays as it is. Written after [ClearExplorerPlaybackHistoryPreference].
 *
 * zh-CN: 设置 > 文件管理器 > "清除最近访问" (ROADMAP P2.4, T6): 确认后删除路径菜单中最近访问的目录与文件
 * ([ExplorerKeys.clearRecentItems]); 开关 "记录最近访问" 保持不变. 仿 [ClearExplorerPlaybackHistoryPreference].
 */
class ClearExplorerRecentHistoryPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) :
        super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) :
        super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    override fun onClick() {
        MaterialDialog.Builder(context)
            .title(R.string.text_prompt)
            .content(
                context.getString(
                    R.string.text_confirm_to_clear_the_history_of,
                    context.getString(R.string.text_clear_explorer_recent_history),
                ),
            )
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_caution)
            .onPositive { _, _ ->
                val clearedCount = ExplorerKeys.clearRecentItems()
                ViewUtils.showToast(
                    context,
                    if (clearedCount > 0) R.string.text_history_has_been_cleared else R.string.text_no_history,
                )
            }
            .widgetThemeColor()
            .showAdaptive()
    }
}
