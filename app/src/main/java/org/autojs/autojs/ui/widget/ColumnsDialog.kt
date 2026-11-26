package org.autojs.autojs.ui.widget

import android.content.Context
import android.graphics.Point
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.VisibleForTesting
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
 * each "Auto" or 1 to [ColumnPolicy.Limits.options] columns (docs/multi-column/ROADMAP.md D1 / T4). The limits come from
 * the real size of the display ([displayLimits]): both groups show the same numbers, a number above the limit of its
 * orientation is disabled, and the checked choice is the value in effect (a stored value above the limit, imported from
 * a larger screen, shows tightened and is kept until a choice is made; a tap on the checked number stores that number,
 * docs/multi-column/ROADMAP.md T16). In landscape the dialog opens scrolled to the group of landscape (T17). The choices
 * wrap to further rows ([WrappingRadioGroup]) and keep `tag = value`. A choice is stored through [Spec.write] and reported at once. The
 * options menu of the title holds "Use default" (both back to "Auto") and "Learn more" ([Spec.details]), as in the other
 * settings dialogs.
 *
 * zh-CN: 一对列数设置 ([ColumnPolicy]) 的对话框, 由 Explorer (路径菜单与 设置 > 文件管理器 的 "列数", docs/explorer/ROADMAP.md
 * D13 / P4.7) 与插件中心 (菜单与设置页的 "列数", docs/plugin-center/ROADMAP.md D19 / T26 / T28) 共用: 竖屏与横屏两组单选, 各为
 * "自动" 或 1 到 [ColumnPolicy.Limits.options] 列 (docs/multi-column/ROADMAP.md D1 / T4). 上限取自显示屏的真实尺寸
 * ([displayLimits]): 两组显示相同的数字, 超过该方向上限的数字灰显, 选中的是生效值 (从更大屏幕导入的超限存储值显示为收紧后的值,
 * 在做出选择之前不改写; 点按选中的数字即写入该数字, docs/multi-column/ROADMAP.md T16). 横屏时对话框打开即滚动到横屏一组 (T17). 选项换行排列 ([WrappingRadioGroup]) 并保持 `tag = 值`. 选择后立即经 [Spec.write] 写入并通知调用方.
 * 标题栏的选项菜单含 "使用默认值" (两组改回 "自动") 与 "了解更多" ([Spec.details]), 与其他设置对话框一致.
 */
internal object ColumnsDialog {

    /**
     * What a host puts into the dialog: the [title], the text of "Learn more" ([details]), the [policy] whose limits the
     * choices follow, how the setting of one orientation is read and written, and how the dialog width is bound
     * ([bindWidth], nothing by default).
     *
     * zh-CN: 宿主提供的内容: 标题 [title], "了解更多" 的文字 [details], 决定选项上限的策略 [policy], 单个方向设置的读写方式,
     * 以及对话框宽度的约束方式 ([bindWidth], 默认不约束).
     */
    class Spec(
        val title: String,
        val details: String,
        val policy: ColumnPolicy,
        val read: (landscape: Boolean) -> Int,
        val write: (landscape: Boolean, columns: Int) -> Unit,
        val bindWidth: (MaterialDialog) -> Unit = {},
    )

    /**
     * One choice of an option group: its [value] (the tag of its button), the [text] shown, the [description] read by
     * accessibility services, whether it can be chosen ([enabled]) and whether it may span several cells ([wide]).
     *
     * zh-CN: 选项组中的一项: 取值 [value] (按钮的 tag), 显示的文字 [text], 无障碍服务朗读的 [description], 能否选择 ([enabled]),
     * 以及能否跨越多个单元格 ([wide]).
     */
    class Option(val value: Int, val text: String, val description: String, val enabled: Boolean = true, val wide: Boolean = false)

    fun show(context: Context, spec: Spec, onChanged: () -> Unit): MaterialDialog {
        val content = createContent(context, spec, displayLimits(context, spec.policy), onChanged)
        val groups = listOf(R.id.explorer_columns_portrait, R.id.explorer_columns_landscape).mapNotNull { content.findViewById<WrappingRadioGroup>(it) }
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
            .also { revealCurrentOrientation(context, content) }
    }

    /**
     * In landscape, scrolls the group of landscape (with its header) into view: on a phone in landscape the dialog is
     * taller than the screen, and the group that applies now would follow the portrait one below the fold
     * (docs/multi-column/ROADMAP.md T17). The content is laid out again when [Spec.bindWidth] narrows the dialog after it
     * shows, so every layout at a new width scrolls again; a scroll by the user lays nothing out and stays.
     *
     * zh-CN: 横屏时把横屏一组 (连同标题) 滚动到可见: 手机横屏时对话框比屏幕高, 当前生效的这一组排在竖屏一组之后, 会落在可见区域
     * 以下 (docs/multi-column/ROADMAP.md T17). 对话框显示后 [Spec.bindWidth] 收窄宽度会让内容重新布局, 因此每次宽度变化后的布局都
     * 重新滚动; 用户自己的滚动不引起布局, 会保持.
     */
    private fun revealCurrentOrientation(context: Context, content: LinearLayout) {
        val configuration = context.resources.configuration
        if (!ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp)) return
        val group = content.findViewById<View>(R.id.explorer_columns_landscape) ?: return
        val header = content.getChildAt(content.indexOfChild(group) - 1) ?: group
        val reveal = Runnable {
            group.requestRectangleOnScreen(Rect(0, header.top - group.top, group.width, group.height), true)
        }
        content.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) content.post(reveal)
        }
        if (content.isLaidOut) content.post(reveal)
    }

    /**
     * The content of the dialog for the given [limits]: a header and a [WrappingRadioGroup] (ids
     * `explorer_columns_portrait` / `explorer_columns_landscape`) per orientation, "Auto" and 1 to
     * [ColumnPolicy.Limits.options], the numbers above the limit of the orientation disabled.
     *
     * zh-CN: 给定上限 [limits] 时对话框的内容: 每个方向一个标题与一个 [WrappingRadioGroup] (id 为 `explorer_columns_portrait` /
     * `explorer_columns_landscape`), 含 "自动" 与 1 到 [ColumnPolicy.Limits.options], 超过该方向上限的数字灰显.
     */
    @VisibleForTesting
    fun createContent(context: Context, spec: Spec, limits: ColumnPolicy.Limits, onChanged: () -> Unit): LinearLayout {
        val locale = context.resources.configuration.locales[0]
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        listOf(false, true).forEach { landscape ->
            val limit = limits.forOrientation(landscape)
            val options = listOf(
                Option(
                    value = ColumnPolicy.AUTO,
                    text = context.getString(R.string.entry_explorer_columns_auto),
                    description = context.getString(R.string.entry_explorer_columns_auto),
                    wide = true,
                ),
            ) + (1..limits.options).map { value ->
                Option(
                    value = value,
                    text = String.format(locale, "%d", value),
                    description = context.resources.getQuantityString(R.plurals.text_n_columns, value, value),
                    enabled = value <= limit,
                )
            }
            addOptionGroup(
                content = content,
                id = if (landscape) R.id.explorer_columns_landscape else R.id.explorer_columns_portrait,
                header = context.getString(if (landscape) R.string.text_explorer_columns_landscape else R.string.text_explorer_columns_portrait),
                options = options,
                checked = limits.effective(spec.read(landscape), landscape),
                first = !landscape,
            ) { value ->
                if (value != spec.read(landscape)) {
                    spec.write(landscape, value)
                    onChanged()
                }
            }
        }
        return content
    }

    /**
     * Adds a header and a group of single choices to [content]: [options] wrap to further rows ([singleRow] keeps them
     * in one), each button tagged with its value, the one of [checked] checked. [onPick] gets a value chosen by the
     * user (or by "Use default"), not the initial check; a tap on the checked choice reports it as well (T16: a tightened
     * value is stored then), so one tap may report a value twice and [onPick] ignores a value that is already stored.
     * Shared by the groups of the dialog (more follow with the display modes, docs/multi-column/ROADMAP.md P2).
     *
     * zh-CN: 向 [content] 添加一个标题与一组单选: [options] 换行排列 ([singleRow] 为真时保持一行), 每个按钮的 tag 为其取值, 选中
     * [checked] 对应的一项. [onPick] 收到用户 (或 "使用默认值") 选择的值, 初始选中不触发; 点按已选中的一项同样上报 (T16: 此时写入
     * 收紧后的值), 因此一次点按可能上报两次, [onPick] 对已存储的值不做处理. 由对话框的各组共用 (显示模式落地后还有更多组,
     * docs/multi-column/ROADMAP.md P2).
     */
    fun addOptionGroup(
        content: LinearLayout,
        @IdRes id: Int,
        header: String,
        options: List<Option>,
        checked: Int,
        first: Boolean = false,
        singleRow: Boolean = false,
        onPick: (Int) -> Unit,
    ): WrappingRadioGroup {
        val context = content.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        val tint = ThemeColorHelper.getThemeColorStateList(context)
        val primary = context.getColor(R.color.day_night)
        content.addView(TextView(context).apply {
            text = header
            textSize = 14f
            setTextColor(primary)
            setPadding(0, dp(if (first) 4 else 12), 0, dp(2))
        })
        val group = WrappingRadioGroup(context).apply {
            this.id = id
            this.singleRow = singleRow
            horizontalSpacing = dp(4)
            options.forEach { option ->
                addView(RadioButton(context).apply {
                    this.id = View.generateViewId()
                    tag = option.value
                    text = option.text
                    contentDescription = option.description
                    textSize = 14f
                    setTextColor(primary)
                    buttonTintList = tint
                    minHeight = dp(48)
                    maxLines = 1
                    isEnabled = option.enabled
                    // A disabled choice keeps its place but reads as unavailable.
                    // zh-CN: 灰显的选项保留位置, 但以不可用的样式显示.
                    alpha = if (option.enabled) 1f else 0.38f
                    // A tap on the checked choice changes no check, so it is reported here (T16).
                    // zh-CN: 点按已选中的一项不改变选中状态, 因此在这里上报 (T16).
                    setOnClickListener { if (isChecked) onPick(option.value) }
                }, WrappingRadioGroup.LayoutParams(wide = option.wide))
            }
            findViewWithTag<RadioButton>(checked)?.let { check(it.id) }
            setOnCheckedChangeListener { group, checkedId ->
                val value = group.findViewById<View>(checkedId)?.tag as? Int ?: return@setOnCheckedChangeListener
                onPick(value)
            }
        }
        content.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return group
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
     * The limits of the dialog for [policy]: from the real size of the display (system bars included), the short side
     * for portrait and the long side for landscape (docs/multi-column/ROADMAP.md T1).
     *
     * zh-CN: [policy] 下对话框的上限: 取显示屏的真实尺寸 (含系统栏), 短边为竖屏, 长边为横屏 (docs/multi-column/ROADMAP.md T1).
     */
    fun displayLimits(context: Context, policy: ColumnPolicy): ColumnPolicy.Limits {
        val (width, height) = realDisplaySizeDp(context)
        return policy.limits(width, height)
    }

    /**
     * Counts of both orientations where no list is at hand (a settings page): the window width stands for the list
     * width, the other orientation is estimated from the display as the lists do.
     *
     * zh-CN: 没有列表可量时 (设置页) 两个方向的列数: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 与列表的做法相同.
     */
    fun estimatedCounts(context: Context, policy: ColumnPolicy, settings: ColumnPolicy.Settings): ColumnPolicy.Counts {
        val configuration = context.resources.configuration
        val (width, height) = realDisplaySizeDp(context)
        return policy.counts(
            settings = settings,
            landscapeNow = ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp),
            listWidthDp = configuration.screenWidthDp.toFloat(),
            displayWidthDp = width,
            displayHeightDp = height,
        )
    }

    /**
     * The real size of the display of [context] in the current orientation, in dp (system bars included).
     *
     * zh-CN: [context] 所在显示屏在当前方向上的真实尺寸, 单位 dp (含系统栏).
     */
    private fun realDisplaySizeDp(context: Context): Pair<Float, Float> {
        val metrics = context.resources.displayMetrics
        val size = Point(metrics.widthPixels, metrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealSize(size)
        }
        return size.x / metrics.density to size.y / metrics.density
    }
}
