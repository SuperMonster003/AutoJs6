package org.autojs.autojs.ui.explorer

import android.app.Dialog
import android.view.ViewGroup
import kotlin.math.roundToInt

/**
 * Upper bound of [MAX_WIDTH_DP] for the dialogs of the Explorer refinement (docs/explorer/ROADMAP.md D3 / D7 / T12):
 * directory access, privileged edit backups, renaming a favorite and the file information of a privileged item.
 *
 * Call [apply] after the dialog is shown. It only narrows the window: material-dialogs already sizes a dialog to
 * `md_dialog_max_width` (356dp, 446dp from sw600dp, 496dp from sw720dp, 564dp in sw720dp landscape) or to the
 * window minus its margins, so phones keep their width and only the widest tablet layout is trimmed to the bound.
 * `DialogUtils` keeps its global behavior.
 *
 * zh-CN: 文件管理器精进涉及的对话框的宽度上限 [MAX_WIDTH_DP] (docs/explorer/ROADMAP.md D3 / D7 / T12): 目录访问,
 * 特权编辑备份, 收藏重命名, 特权项的文件信息.
 *
 * 在对话框显示后调用 [apply]. 它只会收窄窗口: material-dialogs 已按 `md_dialog_max_width` (356dp, sw600dp 起 446dp,
 * sw720dp 起 496dp, sw720dp 横屏 564dp) 或窗口宽度减去边距设置对话框宽度, 因此手机宽度不变, 只有最宽的平板布局被收到上限.
 * `DialogUtils` 的全局行为不变.
 */
internal object ExplorerDialogWidth {

    const val MAX_WIDTH_DP = 560

    /**
     * Narrows the window of [dialog] to [MAX_WIDTH_DP] when it is wider. Does nothing for a dialog without a window.
     *
     * zh-CN: [dialog] 的窗口宽于 [MAX_WIDTH_DP] 时将其收窄到上限. 对话框没有窗口时不做任何事.
     */
    @JvmStatic
    fun apply(dialog: Dialog?) {
        val window = dialog?.window ?: return
        val attributes = window.attributes ?: return
        val metrics = dialog.context.resources.displayMetrics
        val available = window.decorView.width.takeIf { it > 0 } ?: metrics.widthPixels
        val capped = cappedWidth(attributes.width, available, (MAX_WIDTH_DP * metrics.density).roundToInt()) ?: return
        attributes.width = capped
        window.attributes = attributes
    }

    /**
     * New window width for a layout width of [width] (pixels, `MATCH_PARENT` or `WRAP_CONTENT`), or null to keep it.
     * `MATCH_PARENT` resolves to [available]; `WRAP_CONTENT` is left alone because its size is not known here.
     *
     * zh-CN: 布局宽度为 [width] (像素, `MATCH_PARENT` 或 `WRAP_CONTENT`) 时的新窗口宽度, 返回 null 表示保持不变.
     * `MATCH_PARENT` 按 [available] 计算; `WRAP_CONTENT` 的实际尺寸在此未知, 不做处理.
     */
    fun cappedWidth(width: Int, available: Int, max: Int): Int? {
        val resolved = when (width) {
            ViewGroup.LayoutParams.MATCH_PARENT -> available
            ViewGroup.LayoutParams.WRAP_CONTENT -> return null
            else -> width
        }
        return max.takeIf { max in 1 until resolved }
    }
}
