package org.autojs.autojs.ui.explorer

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.theme.ThemeColorHelper
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * The dialog of the path menu row "Columns" (docs/explorer/ROADMAP.md D13 / P4.7, appendix B Q13 (a)): two groups of
 * single choices, portrait and landscape, each "Auto" or 1 to [ExplorerColumnPolicy.MAX_COLUMNS] columns. A choice is
 * stored ([ExplorerKeys.setColumnsSetting]) and applied to the list at once; "Use default" puts both back to "Auto".
 * The note below the groups says that many columns cut file names short (appendix B Q16 (a)). Width bound as the
 * other Explorer dialogs ([ExplorerDialogWidth]).
 *
 * zh-CN: 路径菜单 "列数" 行的对话框 (ROADMAP D13 / P4.7, 附录 B Q13 (a)): 竖屏与横屏两组单选, 各为 "自动" 或 1 到
 * [ExplorerColumnPolicy.MAX_COLUMNS] 列. 选择后立即写入 ([ExplorerKeys.setColumnsSetting]) 并重排列表; "使用默认" 把两组都改回
 * "自动". 两组下方提示列较多时文件名会截断 (附录 B Q16 (a)). 宽度上限与其他文件管理器对话框相同 ([ExplorerDialogWidth]).
 */
internal object ExplorerColumnsDialog {

    fun show(explorer: ExplorerView): MaterialDialog {
        val context = explorer.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        val locale = context.resources.configuration.locales[0]
        val tint = ThemeColorHelper.getThemeColorStateList(context)
        val primary = context.getColor(R.color.day_night)
        val entries = context.resources.getStringArray(R.array.values_explorer_columns)
        val groups = ArrayList<RadioGroup>()
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listOf(false, true).forEach { landscape ->
            content.addView(TextView(context).apply {
                text = context.getString(if (landscape) R.string.text_explorer_columns_landscape else R.string.text_explorer_columns_portrait)
                textSize = 14f
                setTextColor(primary)
                setPadding(0, dp(if (landscape) 12 else 4), 0, dp(2))
            })
            val group = RadioGroup(context).apply {
                id = if (landscape) R.id.explorer_columns_landscape else R.id.explorer_columns_portrait
                orientation = RadioGroup.HORIZONTAL
                (ExplorerColumnPolicy.AUTO..ExplorerColumnPolicy.MAX_COLUMNS).forEach { value ->
                    val auto = value == ExplorerColumnPolicy.AUTO
                    addView(RadioButton(context).apply {
                        id = View.generateViewId()
                        tag = value
                        // "Auto" takes the width it needs (a longer word in some languages), the numbers share the rest.
                        // zh-CN: "自动" 按所需宽度显示 (部分语言的词较长), 数字平分其余宽度.
                        text = if (auto) entries[value] else String.format(locale, "%d", value)
                        contentDescription = entries[value]
                        textSize = 14f
                        setTextColor(primary)
                        buttonTintList = tint
                        minHeight = dp(48)
                        maxLines = 1
                    }, if (auto) {
                        RadioGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
                    } else {
                        RadioGroup.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                }
                findViewWithTag<RadioButton>(ExplorerKeys.columnsSetting(landscape))?.let { check(it.id) }
                setOnCheckedChangeListener { radioGroup, checkedId ->
                    val value = radioGroup.findViewById<View>(checkedId)?.tag as? Int ?: return@setOnCheckedChangeListener
                    if (value == ExplorerKeys.columnsSetting(landscape)) return@setOnCheckedChangeListener
                    ExplorerKeys.setColumnsSetting(landscape, value)
                    explorer.reloadColumnSettings()
                }
            }
            groups += group
            content.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        content.addView(TextView(context).apply {
            text = context.getString(R.string.text_explorer_columns_compact_hint)
            textSize = 12f
            setTextColor(context.getColor(R.color.day_night_alpha_60))
            setPadding(0, dp(12), 0, 0)
        })
        return MaterialDialog.Builder(context)
            .title(R.string.text_explorer_columns)
            .customView(content, true)
            .autoDismiss(false)
            .neutralText(R.string.dialog_button_use_default)
            .onNeutral { _, _ ->
                groups.forEach { group -> group.findViewWithTag<RadioButton>(ExplorerColumnPolicy.AUTO)?.let { group.check(it.id) } }
            }
            .positiveText(R.string.dialog_button_close)
            .onPositive { dialog, _ -> dialog.dismiss() }
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }
}
