package org.autojs.autojs.ui.widget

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
import org.autojs.autojs.theme.ThemeColorHelper
import org.autojs.autojs.theme.preference.MaterialDialogPreference
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * The dialog of a pair of column settings ([ColumnPolicy]), shared by the Explorer ("Columns" of the path menu and of
 * Settings > File manager, docs/explorer/ROADMAP.md D13 / P4.7) and the Plugin Center ("Columns" of its menu and of its
 * settings page, docs/plugin-center/ROADMAP.md D19 / T26 / T28): two groups of single choices, portrait and landscape,
 * each "Auto" or 1 to [OPTIONS_MAX] columns. A choice is stored through [Spec.write] and reported at once.
 * The options menu of the title holds "Use default" (both back to "Auto") and "Learn more" ([Spec.details]), as in the
 * other settings dialogs.
 *
 * zh-CN: 一对列数设置 ([ColumnPolicy]) 的对话框, 由 Explorer (路径菜单与 设置 > 文件管理器 的 "列数", docs/explorer/ROADMAP.md
 * D13 / P4.7) 与插件中心 (菜单与设置页的 "列数", docs/plugin-center/ROADMAP.md D19 / T26 / T28) 共用: 竖屏与横屏两组单选, 各为
 * "自动" 或 1 到 [OPTIONS_MAX] 列. 选择后立即经 [Spec.write] 写入并通知调用方. 标题栏的选项菜单含 "使用默认值" (两组
 * 改回 "自动") 与 "了解更多" ([Spec.details]), 与其他设置对话框一致.
 */
internal object ColumnsDialog {

    // The options shown until the dialog follows the limits of the display (docs/multi-column/ROADMAP.md P1.3).
    // zh-CN: 对话框改为跟随显示屏上限 (docs/multi-column/ROADMAP.md P1.3) 之前显示的选项.
    private const val OPTIONS_MAX = 4

    /**
     * What a host puts into the dialog: the [title], the text of "Learn more" ([details]), how the setting of one
     * orientation is read and written, and how the dialog width is bound ([bindWidth], nothing by default).
     *
     * zh-CN: 宿主提供的内容: 标题 [title], "了解更多" 的文字 [details], 单个方向设置的读写方式, 以及对话框宽度的约束方式 ([bindWidth],
     * 默认不约束).
     */
    class Spec(
        val title: String,
        val details: String,
        val read: (landscape: Boolean) -> Int,
        val write: (landscape: Boolean, columns: Int) -> Unit,
        val bindWidth: (MaterialDialog) -> Unit = {},
    )

    fun show(context: Context, spec: Spec, onChanged: () -> Unit): MaterialDialog {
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
                (ColumnPolicy.AUTO..OPTIONS_MAX).forEach { value ->
                    val auto = value == ColumnPolicy.AUTO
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
                findViewWithTag<RadioButton>(spec.read(landscape))?.let { check(it.id) }
                setOnCheckedChangeListener { radioGroup, checkedId ->
                    val value = radioGroup.findViewById<View>(checkedId)?.tag as? Int ?: return@setOnCheckedChangeListener
                    if (value == spec.read(landscape)) return@setOnCheckedChangeListener
                    spec.write(landscape, value)
                    onChanged()
                }
            }
            groups += group
            content.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return MaterialDialog.Builder(context)
            .title(spec.title)
            .customView(content, true)
            .autoDismiss(false)
            .options(
                listOf(
                    MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_use_default)) { _ ->
                        groups.forEach { group -> group.findViewWithTag<RadioButton>(ColumnPolicy.AUTO)?.let { group.check(it.id) } }
                    },
                    MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_details)) { _ ->
                        MaterialDialogPreference.displayDetailsOptionMenuItemSpecDialog(
                            context = context,
                            dialogTitle = spec.title,
                            longClickPrompt = spec.details,
                        )
                    },
                ),
            )
            .positiveText(R.string.dialog_button_close)
            .onPositive { dialog, _ -> dialog.dismiss() }
            .showAdaptive()
            .also(spec.bindWidth)
    }

    /**
     * The summary shared by the menu rows and the settings items: "Auto (portrait 2, landscape 3)" when both are
     * automatic, otherwise "Portrait 2, landscape 4" (an automatic side reads "auto (3)").
     *
     * zh-CN: 菜单行与设置项共用的副标题: 两个方向都自动时为 "自动 (竖 2, 横 3)", 否则如 "竖 2, 横 4" (自动的一侧为 "自动 (3)").
     */
    fun summary(context: Context, settings: ColumnPolicy.Settings, counts: ColumnPolicy.Counts): String = ColumnPolicy.summary(
        settings = settings,
        counts = counts,
        auto = context.getString(R.string.text_explorer_columns_summary_auto),
        fixed = context.getString(R.string.text_explorer_columns_summary),
        autoValue = context.getString(R.string.text_explorer_columns_summary_auto_value),
        locale = context.resources.configuration.locales[0],
    )

    /**
     * Counts of both orientations where no list is at hand (a settings page): the window width stands for the list
     * width, the other orientation is estimated from the display as the lists do.
     *
     * zh-CN: 没有列表可量时 (设置页) 两个方向的列数: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 与列表的做法相同.
     */
    fun estimatedCounts(context: Context, policy: ColumnPolicy, settings: ColumnPolicy.Settings): ColumnPolicy.Counts {
        val configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val displaySize = Point(metrics.widthPixels, metrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealSize(size)
        }
        return policy.counts(
            settings = settings,
            landscapeNow = ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp),
            listWidthDp = configuration.screenWidthDp.toFloat(),
            displayWidthDp = displaySize.x / metrics.density,
            displayHeightDp = displaySize.y / metrics.density,
        )
    }
}
