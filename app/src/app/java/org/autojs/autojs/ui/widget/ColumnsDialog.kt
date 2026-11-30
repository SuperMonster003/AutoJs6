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
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.theme.dialog.DialogWidgetColors
import org.autojs.autojs.theme.preference.MaterialDialogPreference
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The "Multi-column" dialog (docs/multi-column/ROADMAP.md D2, T4 / T7), shared by the Explorer (the path menu row and
 * Settings > File manager, docs/explorer/ROADMAP.md D13 / P4.7) and the Plugin Center (its menu, the "More" of the
 * Plugins tab and its settings page, docs/plugin-center/ROADMAP.md D19 / T26 / T28): the display mode, three single
 * choices "Tiled" / "Split" / "Split + tiled", and three groups of numbers, portrait and landscape each: "Columns"
 * ("Auto" or 1 to [ColumnPolicy.Limits.options]), "Panes" (1 to the panes the display holds) and "Columns per pane"
 * ("Auto" or a number, as "Columns"). Only the groups the mode reads show ([MultiColumnMode.groups], T19); a host
 * without panes ([Spec.supportsSplit] false) shows neither the modes nor the pane groups, which leaves the dialog of
 * the columns (T4).
 *
 * The limits come from the real size of the display ([displayLimits], D1 / T1 / T5): both rows of a group show the same
 * numbers, a number above the limit of its orientation is disabled, and the checked choice is the value in effect (a
 * stored value above the limit, imported from a larger screen, shows tightened and is kept until a choice is made; a
 * tap on the checked number stores that number, T16). "Columns per pane" follows the panes chosen: a change of "Panes"
 * updates its disabled numbers and checked choice at once. In landscape the dialog opens scrolled to the landscape
 * groups of the mode (T17). The choices wrap to further rows ([WrappingRadioGroup]) and keep `tag = value` (the
 * ordinal for the modes). A choice is stored through [Spec.store] and reported at once. The options menu of the title
 * holds "Use default" (the mode, all three groups and the direction of the pinch back to their defaults,
 * [MultiColumnStore.restoreDefaults], T81) and "Learn more" ([Spec.details]), as in the other settings dialogs.
 *
 * The last row, "When spreading two fingers" (P11.2), holds the two directions of the pinch ([MultiColumnPinchDirection]),
 * one setting for all pages, with a note that pinching in does the opposite and that the pages share it. In the mode
 * "Split", where the pinch adjusts the panes, its choices speak of panes (T82).
 *
 * zh-CN: "多栏显示" 对话框 (docs/multi-column/ROADMAP.md D2, T4 / T7), 由 Explorer (路径菜单行与 设置 > 文件管理器,
 * docs/explorer/ROADMAP.md D13 / P4.7) 与插件中心 (其菜单, 主页插件标签的 "更多" 与其设置页, docs/plugin-center/ROADMAP.md D19 /
 * T26 / T28) 共用: 显示模式为 "平铺" / "分栏" / "分栏 + 平铺" 三个单选, 另有三组数字, 各分竖屏与横屏: "列数" ("自动" 或 1 到
 * [ColumnPolicy.Limits.options]), "分栏数" (1 到显示屏能容纳的栏数), "每栏列数" ("自动" 或数字, 同 "列数"). 只显示当前模式读取的组
 * ([MultiColumnMode.groups], T19); 宿主不支持分栏 ([Spec.supportsSplit] 为假) 时模式与分栏的两组都不显示, 剩下的就是列数对话框
 * (T4).
 *
 * 上限取自显示屏的真实尺寸 ([displayLimits], D1 / T1 / T5): 同一组的两排显示相同的数字, 超过该方向上限的数字灰显, 选中的是生效值
 * (从更大屏幕导入的超限存储值显示为收紧后的值, 在做出选择之前不改写; 点按选中的数字即写入该数字, T16). "每栏列数" 跟随所选的
 * 分栏数: 改变 "分栏数" 后立即更新它的灰显与选中项. 横屏时对话框打开即滚动到当前模式的横屏各组 (T17). 选项换行排列
 * ([WrappingRadioGroup]) 并保持 `tag = 值` (模式为序号). 选择后立即经 [Spec.store] 写入并通知调用方. 标题栏的选项菜单含
 * "使用默认值" (模式, 三组数字与双指缩放方向恢复默认, [MultiColumnStore.restoreDefaults], T81) 与 "了解更多" ([Spec.details]), 与其他
 * 设置对话框一致.
 *
 * 最后一行 "双指张开时" (P11.2) 为双指缩放的两个方向 ([MultiColumnPinchDirection]), 各界面共用一个设置, 下方说明捏合时效果相反且各界面
 * 共用. "分栏" 模式下双指调整的是分栏数, 选项文字随之改为分栏数 (T82).
 */
internal object ColumnsDialog {

    /**
     * What a host puts into the dialog: the [title], the text of "Learn more" ([details]), the [policy] whose limits the
     * choices follow, the [store] of the settings, whether the page can show panes ([supportsSplit], T4) and how the
     * dialog width is bound ([bindWidth], nothing by default).
     *
     * zh-CN: 宿主提供的内容: 标题 [title], "了解更多" 的文字 [details], 决定选项上限的策略 [policy], 设置的存储 [store], 该界面能否
     * 分栏显示 ([supportsSplit], T4), 以及对话框宽度的约束方式 ([bindWidth], 默认不约束).
     */
    class Spec(
        val title: String,
        val details: String,
        val policy: MultiColumnPolicy,
        val store: MultiColumnStore,
        val supportsSplit: Boolean,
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
        val (width, height) = realDisplaySizeDp(context)
        val content = Content(context, spec, { settings -> spec.policy.limits(width, height, settings) }, onChanged)
        return MaterialDialog.Builder(context)
            .title(spec.title)
            .customView(content.view, true)
            .autoDismiss(false)
            .options(
                listOf(
                    MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_use_default)) { _ ->
                        content.restoreDefaults()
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
     * In landscape, scrolls the landscape groups of the mode (from the header of the first to the end of the last) into
     * view: on a phone in landscape the dialog is taller than the screen, and the groups that apply now would follow the
     * portrait ones below the fold (docs/multi-column/ROADMAP.md T17). When they do not fit, the header of the first one
     * comes first. The content is laid out again when [Spec.bindWidth] narrows the dialog after it shows, so every layout
     * at a new width scrolls again; a scroll by the user lays nothing out and stays.
     *
     * zh-CN: 横屏时把当前模式的横屏各组 (从第一组的标题到最后一组的末尾) 滚动到可见: 手机横屏时对话框比屏幕高, 当前生效的各组排在
     * 竖屏各组之后, 会落在可见区域以下 (docs/multi-column/ROADMAP.md T17). 放不下时第一组的标题在前. 对话框显示后 [Spec.bindWidth]
     * 收窄宽度会让内容重新布局, 因此每次宽度变化后的布局都重新滚动; 用户自己的滚动不引起布局, 会保持.
     */
    private fun revealCurrentOrientation(context: Context, content: Content) {
        val configuration = context.resources.configuration
        if (!ColumnPolicy.isLandscape(configuration.screenWidthDp, configuration.screenHeightDp)) return
        val view = content.view
        val reveal = Runnable {
            val groups = content.mode.groups.mapNotNull { content.group(it, landscape = true) }
            val first = groups.firstOrNull() ?: return@Runnable
            val header = content.header(first) ?: first
            first.requestRectangleOnScreen(Rect(0, header.top - first.top, first.width, groups.last().bottom - first.top), true)
        }
        view.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) view.post(reveal)
        }
        if (view.isLaidOut) view.post(reveal)
    }

    /**
     * The content of the dialog ([view]) for [spec], with the limits of given settings from [limitsOf] (the display of
     * the dialog, a fixed size in tests): a header and a [WrappingRadioGroup] for the modes (id `multi_column_mode`,
     * tag = ordinal, only when the host can show panes) and for each group and orientation (ids
     * `explorer_columns_portrait` / `_landscape`, `multi_column_panes_portrait` / `_landscape`,
     * `multi_column_pane_columns_portrait` / `_landscape`, tag = value; the portrait groups first, then the landscape
     * ones), the groups the mode does not read hidden with their headers (T19), and last the direction of the pinch (id
     * `multi_column_pinch_direction`, tag = ordinal) with its note below. A choice is stored and reported through
     * [onChanged] (the direction is only stored: no layout follows it, the next pinch reads it); refreshing the checks
     * after "Use default" or a change of "Panes" stores nothing.
     *
     * zh-CN: [spec] 对应的对话框内容 ([view]), 给定设置下的上限由 [limitsOf] 计算 (对话框所在的显示屏, 测试中为固定尺寸): 模式一个
     * 标题与一个 [WrappingRadioGroup] (id 为 `multi_column_mode`, tag = 序号, 仅宿主能分栏时), 每组每个方向各一个 (id 为
     * `explorer_columns_portrait` / `_landscape`, `multi_column_panes_portrait` / `_landscape`,
     * `multi_column_pane_columns_portrait` / `_landscape`, tag = 取值; 先竖屏各组, 再横屏各组), 当前模式不读取的组连同标题隐藏
     * (T19), 最后是双指缩放的方向 (id 为 `multi_column_pinch_direction`, tag = 序号) 及其下方的说明. 选择后写入并经
     * [onChanged] 通知 (方向只写入: 没有排列跟随它, 下一次缩放时读取); "使用默认值" 或 "分栏数" 改变后刷新选中项时不写入.
     */
    @VisibleForTesting
    class Content(
        context: Context,
        private val spec: Spec,
        private val limitsOf: (MultiColumnPolicy.Settings) -> MultiColumnPolicy.Limits,
        private val onChanged: () -> Unit,
    ) {

        val view: LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        private val store = spec.store
        private val groups = LinkedHashMap<Pair<MultiColumnGroup, Boolean>, WrappingRadioGroup>()
        private val modeGroup: WrappingRadioGroup?
        private val pinchDirectionGroup: WrappingRadioGroup

        // Set while the checks follow the store (after "Use default" or a change of "Panes"): nothing is stored then.
        // zh-CN: 选中项跟随存储刷新时 ("使用默认值" 或 "分栏数" 改变后) 置位, 此时不写入.
        private var refreshing = false

        /** The mode the dialog shows: the mode in effect ([MultiColumnMode.effective]). zh-CN: 对话框显示的模式, 即生效的模式. */
        val mode: MultiColumnMode
            get() = MultiColumnMode.effective(store.mode(), spec.supportsSplit)

        init {
            val locale = context.resources.configuration.locales[0]
            val limits = limitsOf(store.settings())
            val modes = MultiColumnMode.available(spec.supportsSplit)
            modeGroup = modes.takeIf { it.size > 1 }?.let {
                addOptionGroup(
                    content = view,
                    id = R.id.multi_column_mode,
                    header = context.getString(R.string.text_multi_column_mode),
                    options = modes.map { mode -> context.getString(modeText(mode)).let { Option(mode.ordinal, it, it) } },
                    checked = mode.ordinal,
                    first = true,
                ) { ordinal -> pickMode(MultiColumnMode.entries[ordinal]) }
            }
            // The portrait groups first, then the landscape ones, so the groups of one orientation stay together (T17).
            // zh-CN: 先竖屏各组, 再横屏各组, 同一方向的组排在一起 (T17).
            listOf(false, true).forEach { landscape ->
                MultiColumnGroup.entries.forEach { group ->
                    groups[group to landscape] = addOptionGroup(
                        content = view,
                        id = idOf(group, landscape),
                        header = context.getString(headerOf(group, landscape)),
                        options = options(context, locale, group, landscape, limits),
                        checked = limits.effective(group, store.read(group, landscape), landscape),
                        first = modeGroup == null && group == MultiColumnGroup.COLUMNS && !landscape,
                    ) { value -> pick(group, landscape, value) }
                }
            }
            pinchDirectionGroup = addOptionGroup(
                content = view,
                id = R.id.multi_column_pinch_direction,
                header = context.getString(R.string.text_multi_column_pinch_direction),
                options = MultiColumnPinchDirection.entries.map { direction ->
                    context.getString(pinchDirectionText(direction, mode)).let { Option(direction.ordinal, it, it) }
                },
                checked = store.pinchDirection().ordinal,
                multiline = true,
            ) { ordinal -> pickPinchDirection(MultiColumnPinchDirection.entries[ordinal]) }
            addNote(view, context.getString(R.string.text_multi_column_pinch_direction_note))
            updateVisibility()
        }

        /** The option group of [group] for [landscape] or portrait. zh-CN: 该组该方向的选项组. */
        fun group(group: MultiColumnGroup, landscape: Boolean): WrappingRadioGroup? = groups[group to landscape]

        /** The option group of the modes, null for a host without panes. zh-CN: 模式的选项组, 宿主不支持分栏时为 null. */
        fun modeGroup(): WrappingRadioGroup? = modeGroup

        /** The option group of the direction of the pinch. zh-CN: 双指缩放方向的选项组. */
        fun pinchDirectionGroup(): WrappingRadioGroup = pinchDirectionGroup

        /** The header shown above [group]. zh-CN: [group] 上方的标题. */
        fun header(group: View): View? = view.getChildAt(view.indexOfChild(group) - 1)

        /**
         * "Use default": the mode, the three groups and the direction of the pinch back to their defaults
         * ([MultiColumnStore.restoreDefaults], T81), the checks and the visible groups following them.
         *
         * zh-CN: "使用默认值": 模式, 三组数字与双指缩放方向恢复默认 ([MultiColumnStore.restoreDefaults], T81), 选中项与显示的组随之
         * 更新.
         */
        fun restoreDefaults() {
            store.restoreDefaults()
            refresh()
            onChanged()
        }

        private fun pickMode(mode: MultiColumnMode) {
            if (refreshing || mode == store.mode()) return
            store.setMode(mode)
            updateVisibility()
            onChanged()
        }

        private fun pick(group: MultiColumnGroup, landscape: Boolean, value: Int) {
            if (refreshing || value == store.read(group, landscape)) return
            store.write(group, landscape, value)
            // The limit of "Columns per pane" depends on the panes chosen.
            // zh-CN: "每栏列数" 的上限取决于所选的分栏数.
            if (group == MultiColumnGroup.PANES) refresh()
            onChanged()
        }

        // No layout follows the direction, the next pinch reads it: nothing to report.
        // zh-CN: 没有排列跟随方向, 下一次缩放时读取: 不需要通知.
        private fun pickPinchDirection(direction: MultiColumnPinchDirection) {
            if (refreshing || direction == store.pinchDirection()) return
            store.setPinchDirection(direction)
        }

        // The checks, the disabled numbers and the visible groups follow the store again; the buttons stay.
        // zh-CN: 选中项, 灰显的数字与显示的组重新跟随存储; 按钮本身不变.
        private fun refresh() {
            refreshing = true
            try {
                val limits = limitsOf(store.settings())
                modeGroup?.let { group -> group.findViewWithTag<RadioButton>(mode.ordinal)?.let { group.check(it.id) } }
                pinchDirectionGroup.findViewWithTag<RadioButton>(store.pinchDirection().ordinal)?.let { pinchDirectionGroup.check(it.id) }
                groups.forEach { (key, radioGroup) ->
                    val (group, landscape) = key
                    val limit = limits.forGroup(group).forOrientation(landscape)
                    for (index in 0 until radioGroup.childCount) {
                        val button = radioGroup.getChildAt(index) as? RadioButton ?: continue
                        val value = button.tag as? Int ?: continue
                        setAvailable(button, value == ColumnPolicy.AUTO || value <= limit)
                    }
                    radioGroup.findViewWithTag<RadioButton>(limits.effective(group, store.read(group, landscape), landscape))?.let {
                        radioGroup.check(it.id)
                    }
                }
            } finally {
                refreshing = false
            }
            updateVisibility()
        }

        private fun updateVisibility() {
            val shown = mode.groups
            groups.forEach { (key, radioGroup) ->
                val visible = key.first in shown
                radioGroup.isVisible = visible
                header(radioGroup)?.isVisible = visible
            }
            // The pinch adjusts the panes in the mode "Split", otherwise columns (T82).
            // zh-CN: "分栏" 模式下双指调整分栏数, 其他模式调整列数 (T82).
            MultiColumnPinchDirection.entries.forEach { direction ->
                val text = view.context.getString(pinchDirectionText(direction, mode))
                pinchDirectionGroup.findViewWithTag<RadioButton>(direction.ordinal)?.let { button ->
                    button.text = text
                    button.contentDescription = text
                }
            }
        }

        private fun options(context: Context, locale: Locale, group: MultiColumnGroup, landscape: Boolean, limits: MultiColumnPolicy.Limits): List<Option> {
            val limit = limits.forGroup(group).forOrientation(landscape)
            // "Columns per pane" offers the numbers of "Columns" (one pane holds at most those): its limit moves with the
            // panes, the buttons stay.
            // zh-CN: "每栏列数" 提供与 "列数" 相同的数字 (一栏最多容纳这么多): 它的上限随分栏数变化, 按钮保持不变.
            val count = if (group == MultiColumnGroup.PANES) limits.panes.options else limits.columns.options
            val plurals = if (group == MultiColumnGroup.PANES) R.plurals.text_n_panes else R.plurals.text_n_columns
            val auto = context.getString(R.string.entry_explorer_columns_auto)
            return listOfNotNull(
                Option(value = ColumnPolicy.AUTO, text = auto, description = auto, wide = true).takeIf { group.allowsAuto },
            ) + (1..count).map { value ->
                Option(
                    value = value,
                    text = String.format(locale, "%d", value),
                    description = context.resources.getQuantityString(plurals, value, value),
                    enabled = value <= limit,
                )
            }
        }
    }

    /** The id of the option group of [group] for [landscape] or portrait. zh-CN: 该组该方向的选项组的 id. */
    @IdRes
    fun idOf(group: MultiColumnGroup, landscape: Boolean): Int = when (group) {
        MultiColumnGroup.COLUMNS -> if (landscape) R.id.explorer_columns_landscape else R.id.explorer_columns_portrait
        MultiColumnGroup.PANES -> if (landscape) R.id.multi_column_panes_landscape else R.id.multi_column_panes_portrait
        MultiColumnGroup.PANE_COLUMNS -> if (landscape) R.id.multi_column_pane_columns_landscape else R.id.multi_column_pane_columns_portrait
    }

    /** The header of [group] for [landscape] or portrait. zh-CN: 该组该方向的标题. */
    @StringRes
    fun headerOf(group: MultiColumnGroup, landscape: Boolean): Int = when (group) {
        MultiColumnGroup.COLUMNS -> if (landscape) R.string.text_explorer_columns_landscape else R.string.text_explorer_columns_portrait
        MultiColumnGroup.PANES -> if (landscape) R.string.text_multi_column_panes_landscape else R.string.text_multi_column_panes_portrait
        MultiColumnGroup.PANE_COLUMNS -> if (landscape) R.string.text_multi_column_pane_columns_landscape else R.string.text_multi_column_pane_columns_portrait
    }

    /** The name of [mode] (T7). zh-CN: [mode] 的名称 (T7). */
    @StringRes
    fun modeText(mode: MultiColumnMode): Int = when (mode) {
        MultiColumnMode.TILED -> R.string.entry_multi_column_mode_tiled
        MultiColumnMode.SPLIT -> R.string.entry_multi_column_mode_split
        MultiColumnMode.SPLIT_TILED -> R.string.entry_multi_column_mode_split_tiled
    }

    /**
     * The text of [direction] in [mode] (P11.2): the number the pinch adjusts is that of the panes in the mode "Split",
     * of the columns otherwise (T82).
     *
     * zh-CN: [direction] 在 [mode] 下的文字 (P11.2): 双指调整的数字在 "分栏" 模式下是分栏数, 其他模式下是列数 (T82).
     */
    @StringRes
    fun pinchDirectionText(direction: MultiColumnPinchDirection, mode: MultiColumnMode): Int {
        val panes = mode.scaleGroup == MultiColumnGroup.PANES
        return when (direction) {
            MultiColumnPinchDirection.ENLARGE_ITEMS -> if (panes) R.string.entry_multi_column_pinch_direction_enlarge_items_panes else R.string.entry_multi_column_pinch_direction_enlarge_items
            MultiColumnPinchDirection.MORE_COLUMNS -> if (panes) R.string.entry_multi_column_pinch_direction_more_panes else R.string.entry_multi_column_pinch_direction_more_columns
        }
    }

    /**
     * Adds a header and a group of single choices to [content]: [options] wrap to further rows ([singleRow] keeps them
     * in one), each button tagged with its value, the one of [checked] checked; a text longer than a row takes further
     * lines with [multiline], otherwise it has one line. [onPick] gets a value chosen by the
     * user (or by "Use default"), not the initial check; a tap on the checked choice reports it as well (T16: a tightened
     * value is stored then), so one tap may report a value twice and [onPick] ignores a value that is already stored.
     * Shared by the groups of the dialog.
     *
     * zh-CN: 向 [content] 添加一个标题与一组单选: [options] 换行排列 ([singleRow] 为真时保持一行), 每个按钮的 tag 为其取值, 选中
     * [checked] 对应的一项; [multiline] 为真时比一行长的文字占多行, 否则只有一行. [onPick] 收到用户 (或 "使用默认值") 选择的值, 初始
     * 选中不触发; 点按已选中的一项同样上报 (T16: 此时写入收紧后的值), 因此一次点按可能上报两次, [onPick] 对已存储的值不做处理. 由对话框
     * 的各组共用.
     */
    fun addOptionGroup(
        content: LinearLayout,
        @IdRes id: Int,
        header: String,
        options: List<Option>,
        checked: Int,
        first: Boolean = false,
        singleRow: Boolean = false,
        multiline: Boolean = false,
        onPick: (Int) -> Unit,
    ): WrappingRadioGroup {
        val context = content.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        val tint = DialogWidgetColors.choiceColors(context)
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
                    if (!multiline) maxLines = 1
                    setAvailable(this, option.enabled)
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

    // A short explanation below an option group. zh-CN: 选项组下方的简短说明.
    private fun addNote(content: LinearLayout, text: String) {
        val context = content.context
        val density = context.resources.displayMetrics.density
        content.addView(TextView(context).apply {
            this.text = text
            textSize = 12f
            setTextColor(context.getColor(R.color.day_night))
            alpha = 0.7f
            setPadding(0, (2 * density).roundToInt(), 0, (4 * density).roundToInt())
        })
    }

    // A disabled choice keeps its place but reads as unavailable.
    // zh-CN: 灰显的选项保留位置, 但以不可用的样式显示.
    private fun setAvailable(button: RadioButton, available: Boolean) {
        button.isEnabled = available
        button.alpha = if (available) 1f else 0.38f
    }

    /**
     * The summary shared by the menu rows and the settings items, for the mode in effect (T7): tiled reads "Auto
     * (portrait 2, landscape 3)" when both are automatic, otherwise "Portrait 2, landscape 4" (an automatic side reads
     * "auto (3)"); split reads "Split: portrait 2, landscape 2"; split and tiled reads "Split + tiled: portrait 2 x 1,
     * landscape 2 x 2" (panes x columns per pane). All numbers are those of [counts].
     *
     * zh-CN: 菜单行与设置项共用的副标题, 按生效模式 (T7): 平铺时两个方向都自动为 "自动 (竖 2, 横 3)", 否则如 "竖 2, 横 4" (自动的
     * 一侧为 "自动 (3)"); 分栏为 "分栏: 竖 2, 横 2"; 分栏 + 平铺为 "分栏 + 平铺: 竖 2 x 1, 横 2 x 2" (分栏数 x 每栏列数). 数字都取自
     * [counts].
     */
    fun summary(context: Context, settings: MultiColumnPolicy.Settings, supportsSplit: Boolean, counts: MultiColumnPolicy.Counts): String =
        MultiColumnPolicy.summary(
            settings = settings,
            supportsSplit = supportsSplit,
            counts = counts,
            tiledAuto = context.getString(R.string.text_explorer_columns_summary_auto),
            tiledFixed = context.getString(R.string.text_explorer_columns_summary),
            tiledAutoValue = context.getString(R.string.text_explorer_columns_summary_auto_value),
            split = context.getString(R.string.text_multi_column_summary_split),
            splitTiled = context.getString(R.string.text_multi_column_summary_split_tiled),
            locale = context.resources.configuration.locales[0],
        )

    /**
     * The limits of the dialog for [policy] and [settings]: from the real size of the display (system bars included),
     * the short side for portrait and the long side for landscape (docs/multi-column/ROADMAP.md T1 / T5).
     *
     * zh-CN: [policy] 与 [settings] 下对话框的上限: 取显示屏的真实尺寸 (含系统栏), 短边为竖屏, 长边为横屏
     * (docs/multi-column/ROADMAP.md T1 / T5).
     */
    fun displayLimits(context: Context, policy: MultiColumnPolicy, settings: MultiColumnPolicy.Settings = MultiColumnPolicy.Settings()): MultiColumnPolicy.Limits {
        val (width, height) = realDisplaySizeDp(context)
        return policy.limits(width, height, settings)
    }

    /**
     * Layouts of both orientations where no list is at hand (a settings page): the window width stands for the list
     * width, the other orientation is estimated from the display as the lists do.
     *
     * zh-CN: 没有列表可量时 (设置页) 两个方向的排版: 以窗口宽度代替列表宽度, 另一方向按显示屏尺寸估算, 与列表的做法相同.
     */
    fun estimatedCounts(context: Context, policy: MultiColumnPolicy, settings: MultiColumnPolicy.Settings, supportsSplit: Boolean): MultiColumnPolicy.Counts {
        val configuration = context.resources.configuration
        val (width, height) = realDisplaySizeDp(context)
        return policy.counts(
            settings = settings,
            supportsSplit = supportsSplit,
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
    fun realDisplaySizeDp(context: Context): Pair<Float, Float> {
        val metrics = context.resources.displayMetrics
        val size = Point(metrics.widthPixels, metrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealSize(size)
        }
        return size.x / metrics.density to size.y / metrics.density
    }
}
