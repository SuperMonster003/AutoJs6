package org.autojs.autojs.ui.explorer

import android.content.Context
import android.graphics.Point
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.theme.ThemeColorHelper
import org.autojs.autojs.theme.preference.MaterialDialogPreference
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * The dialog of the column settings (docs/explorer/ROADMAP.md D13 / P4.7), opened from the path menu row "Columns" and
 * from Settings > File manager > "Columns": two groups of single choices, portrait and landscape, each "Auto" or 1 to
 * [ExplorerColumnPolicy.MAX_COLUMNS] columns. A choice is stored ([ExplorerKeys.setColumnsSetting]) and reported at
 * once. The options menu of the title holds "Use default" (both back to "Auto") and "Learn more" (how the counts and
 * narrow rows work), as in the other settings dialogs. Width bound as the other Explorer dialogs ([ExplorerDialogWidth]).
 *
 * zh-CN: 列数设置对话框 (ROADMAP D13 / P4.7), 由路径菜单 "列数" 行与 设置 > 文件管理器 > "列数" 打开: 竖屏与横屏两组单选, 各为
 * "自动" 或 1 到 [ExplorerColumnPolicy.MAX_COLUMNS] 列. 选择后立即写入 ([ExplorerKeys.setColumnsSetting]) 并通知调用方. 标题栏的
 * 选项菜单含 "使用默认值" (两组改回 "自动") 与 "了解更多" (列数与窄行的说明), 与其他设置对话框一致. 宽度上限与其他文件管理器
 * 对话框相同 ([ExplorerDialogWidth]).
 */
internal object ExplorerColumnsDialog {

    fun show(explorer: ExplorerView): MaterialDialog = show(explorer.context) { explorer.reloadColumnSettings() }

    fun show(context: Context, onChanged: () -> Unit): MaterialDialog {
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
                    onChanged()
                }
            }
            groups += group
            content.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val title = context.getString(R.string.text_explorer_columns)
        return MaterialDialog.Builder(context)
            .title(title)
            .customView(content, true)
            .autoDismiss(false)
            .options(
                listOf(
                    MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_use_default)) { _ ->
                        groups.forEach { group -> group.findViewWithTag<RadioButton>(ExplorerColumnPolicy.AUTO)?.let { group.check(it.id) } }
                    },
                    MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_details)) { _ ->
                        MaterialDialogPreference.displayDetailsOptionMenuItemSpecDialog(
                            context = context,
                            dialogTitle = title,
                            longClickPrompt = context.getString(R.string.description_explorer_columns_preference),
                        )
                    },
                ),
            )
            .positiveText(R.string.dialog_button_close)
            .onPositive { dialog, _ -> dialog.dismiss() }
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    /**
     * The stored settings of both orientations.
     *
     * zh-CN: 两个方向已保存的设置.
     */
    fun settings() = ExplorerColumnPolicy.Settings(portrait = ExplorerKeys.columnsSetting(false), landscape = ExplorerKeys.columnsSetting(true))

    /**
     * The summary shared by the path menu row and the settings item: "Auto (portrait 2, landscape 3)" when both are
     * automatic, otherwise "Portrait 2, landscape 4" (an automatic side reads "auto (3)").
     *
     * zh-CN: 路径菜单行与设置项共用的副标题: 两个方向都自动时为 "自动 (竖 2, 横 3)", 否则如 "竖 2, 横 4" (自动的一侧为 "自动 (3)").
     */
    fun summary(context: Context, settings: ExplorerColumnPolicy.Settings, counts: ExplorerColumnPolicy.Counts): String =
        ExplorerPathMenuSections.columnsSummary(
            settings = settings,
            counts = counts,
            texts = ExplorerPathMenuSections.ColumnsTexts(
                auto = context.getString(R.string.text_explorer_columns_summary_auto),
                fixed = context.getString(R.string.text_explorer_columns_summary),
                autoValue = context.getString(R.string.text_explorer_columns_summary_auto_value),
            ),
            locale = context.resources.configuration.locales[0],
        )

    /**
     * Counts of both orientations where no file list is at hand (the settings page): the window width stands for the
     * list width, the other orientation is estimated from the display as in [ExplorerView.columnCounts].
     *
     * zh-CN: 没有文件列表可量时 (设置页) 两个方向的列数: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 同 [ExplorerView.columnCounts].
     */
    fun estimatedCounts(context: Context, settings: ExplorerColumnPolicy.Settings = settings()): ExplorerColumnPolicy.Counts {
        val configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val displaySize = Point(metrics.widthPixels, metrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealSize(size)
        }
        return ExplorerColumnPolicy.counts(
            settings = settings,
            landscapeNow = ExplorerColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp),
            listWidthDp = configuration.screenWidthDp.toFloat(),
            displayWidthDp = displaySize.x / metrics.density,
            displayHeightDp = displaySize.y / metrics.density,
        )
    }
}
