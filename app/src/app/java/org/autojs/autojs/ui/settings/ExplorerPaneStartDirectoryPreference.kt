package org.autojs.autojs.ui.settings

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.theme.dialog.DialogWidgetColors
import org.autojs.autojs.theme.preference.MaterialDialogPreference
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.ui.explorer.ExplorerColumnsDialog
import org.autojs.autojs.ui.explorer.ExplorerDialogWidth
import org.autojs.autojs.ui.explorer.ExplorerPaneStartDirectory
import org.autojs.autojs.ui.filechooser.FileChooserDialogBuilder
import org.autojs.autojs.ui.widget.ColumnsDialog
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.EnvironmentUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import kotlin.math.roundToInt

/**
 * Settings > File manager > "Start directory of panes 2 and up" (docs/multi-column/ROADMAP.md P5.4, appendix A Q2): the
 * directories panes 2 and up of the main file page open after a cold start, the working directory (the default), the
 * last directory of each pane or a custom directory per pane ([ExplorerKeys.EXPLORER_PANE_START_DIRECTORY],
 * [ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES]). The dialog lists one row per pane from pane 2 up to the most panes
 * the display holds while "Custom directory" is chosen; a row opens a folder chooser, its button clears the directory.
 * Nothing is stored before "OK".
 *
 * zh-CN: 设置 > 文件管理器 > "第 2 栏起的启动目录" (docs/multi-column/ROADMAP.md P5.4, 附录 A Q2): 主界面文件页冷启动后第 2 栏起各栏
 * 打开的目录, 可选工作目录 (默认), 各栏上次的目录, 或每栏一个自定义目录 ([ExplorerKeys.EXPLORER_PANE_START_DIRECTORY],
 * [ExplorerKeys.EXPLORER_PANE_START_DIRECTORIES]). 选择 "自定义目录" 时, 对话框从第 2 栏起每栏列出一行, 直到显示屏能容纳的最多栏数;
 * 点按一行打开文件夹选择器, 行尾按钮清除该栏的目录. 点按 "确定" 之前不写入.
 */
class ExplorerPaneStartDirectoryPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    init {
        isPersistent = false
        summaryProvider = SummaryProvider<ExplorerPaneStartDirectoryPreference> { preference ->
            preference.context.getString(entryOf(ExplorerKeys.paneStartDirectory()))
        }
    }

    override fun onClick() {
        if (handleUnavailableClickIfNeeded()) return
        show(prefContext) { notifyChanged() }
        super.onClick()
    }

    /**
     * The content of the dialog: a [RadioGroup] whose buttons carry their [PaneStartDirectory] as `tag`, and below it the
     * rows of the panes (container tag [ROWS_TAG]; each row tagged with its pane number from 2, its clear button tagged
     * [CLEAR_TAG]), shown while [choice] is [PaneStartDirectory.CUSTOM].
     * zh-CN: 对话框的内容: 一个 [RadioGroup], 各按钮以其 [PaneStartDirectory] 为 `tag`; 其下是各栏的行 (容器 tag 为 [ROWS_TAG]; 每行以
     * 栏号 (从 2 起) 为 tag, 清除按钮的 tag 为 [CLEAR_TAG]), 仅当 [choice] 为 [PaneStartDirectory.CUSTOM] 时显示.
     */
    @VisibleForTesting
    internal class Content(private val context: Context, choice: PaneStartDirectory, directories: List<String>, rowCount: Int) {

        val view: LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        /** The choice the dialog shows. zh-CN: 对话框显示的选项. */
        var choice: PaneStartDirectory = choice
            private set

        private val paths = MutableList(maxOf(rowCount, directories.size)) { directories.getOrElse(it) { "" } }

        /** The custom directories the dialog shows (item i for pane i + 2). zh-CN: 对话框显示的自定义目录 (第 i 项属于第 i + 2 栏). */
        val directories: List<String>
            get() = paths.dropLastWhile { it.isEmpty() }

        private val density = context.resources.displayMetrics.density
        private val primary = context.getColor(R.color.day_night)
        private val group: RadioGroup
        private val rows: LinearLayout
        private val pathViews = ArrayList<TextView>()
        private val clearViews = ArrayList<View>()

        init {
            val tint = DialogWidgetColors.choiceColors(context)
            group = RadioGroup(context).apply {
                PaneStartDirectory.entries.forEach { entry ->
                    addView(RadioButton(context).apply {
                        id = View.generateViewId()
                        tag = entry
                        text = context.getString(entryOf(entry))
                        textSize = 14f
                        setTextColor(primary)
                        buttonTintList = tint
                        minHeight = dp(48)
                    }, RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                check(findViewWithTag<RadioButton>(choice).id)
                setOnCheckedChangeListener { group, checkedId ->
                    (group.findViewById<View>(checkedId)?.tag as? PaneStartDirectory)?.let(::pick)
                }
            }
            view.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            rows = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = ROWS_TAG
                setPadding(0, dp(4), 0, 0)
            }
            paths.indices.forEach { index -> rows.addView(createRow(index)) }
            view.addView(rows, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            rows.isVisible = choice == PaneStartDirectory.CUSTOM
        }

        /** Shows [choice] (a tap on its button). zh-CN: 显示选项 [choice] (点按其按钮时). */
        fun pick(choice: PaneStartDirectory) {
            this.choice = choice
            rows.isVisible = choice == PaneStartDirectory.CUSTOM
            if (group.findViewWithTag<RadioButton>(choice)?.isChecked == false) group.check(group.findViewWithTag<RadioButton>(choice).id)
        }

        /** Sets the directory of the row [index] (pane [index] + 2), "" to clear it. zh-CN: 设置第 [index] 行 (第 [index] + 2 栏) 的目录, "" 为清除. */
        fun setDirectory(index: Int, path: String) {
            paths[index] = path
            updateRow(index)
        }

        /** "Use default": the working directory, no custom directories. zh-CN: "使用默认值": 工作目录, 没有自定义目录. */
        fun restoreDefaults() {
            paths.indices.forEach { setDirectory(it, "") }
            pick(PaneStartDirectory.WORKING)
        }

        private fun createRow(index: Int): View {
            val label = context.getString(R.string.text_explorer_pane_number, index + 2)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(56)
                tag = index + 2
                isClickable = true
                isFocusable = true
                selectableBackground(android.R.attr.selectableItemBackground)?.let { setBackgroundResource(it) }
                setOnClickListener { choose(index, label) }
            }
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(context).apply {
                text = label
                textSize = 14f
                setTextColor(primary)
            })
            val path = TextView(context).apply {
                textSize = 12f
                setTextColor(primary)
                alpha = 0.7f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.MIDDLE
                textDirection = View.TEXT_DIRECTION_LTR
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            }
            texts.addView(path, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val clear = ImageView(context).apply {
                tag = CLEAR_TAG
                setImageResource(R.drawable.ic_close_black_24dp)
                imageTintList = android.content.res.ColorStateList.valueOf(primary)
                contentDescription = context.getString(R.string.text_clear) + " " + label
                scaleType = ImageView.ScaleType.CENTER
                selectableBackground(android.R.attr.selectableItemBackgroundBorderless)?.let { setBackgroundResource(it) }
                setOnClickListener { setDirectory(index, "") }
            }
            row.addView(clear, LinearLayout.LayoutParams(dp(48), dp(48)))
            pathViews += path
            clearViews += clear
            updateRow(index)
            return row
        }

        private fun updateRow(index: Int) {
            val path = paths[index]
            pathViews.getOrNull(index)?.text = path.ifEmpty { context.getString(R.string.text_explorer_pane_start_directory_unset) }
            clearViews.getOrNull(index)?.isVisible = path.isNotEmpty()
        }

        private fun choose(index: Int, title: String) {
            val root = EnvironmentUtils.externalStoragePath
            val initial = paths[index].takeIf { (it == root || it.startsWith("$root/")) && ExplorerPaneStartDirectory.usable(it) }
            FileChooserDialogBuilder(context)
                .title(title)
                .dir(root, initial ?: WorkingDirectoryUtils.path)
                .chooseDir()
                .singleChoice { file -> setDirectory(index, file.path) }
                .show()
        }

        private fun selectableBackground(attr: Int): Int? {
            val value = TypedValue()
            if (!context.theme.resolveAttribute(attr, value, true) || value.resourceId == 0) return null
            return value.resourceId
        }

        private fun dp(value: Int) = (value * density).roundToInt()
    }

    companion object {

        /** Tag of the container of the pane rows. zh-CN: 各栏行容器的 tag. */
        internal const val ROWS_TAG = "explorer_pane_start_directory_rows"

        /** Tag of the clear button of a pane row. zh-CN: 栏行清除按钮的 tag. */
        internal const val CLEAR_TAG = "explorer_pane_start_directory_clear"

        @StringRes
        internal fun entryOf(choice: PaneStartDirectory): Int = when (choice) {
            PaneStartDirectory.WORKING -> R.string.entry_explorer_pane_start_directory_working
            PaneStartDirectory.LAST -> R.string.entry_explorer_pane_start_directory_last
            PaneStartDirectory.CUSTOM -> R.string.entry_explorer_pane_start_directory_custom
        }

        /**
         * The number of pane rows: one per pane from pane 2 up to the most panes the display holds in either orientation,
         * at least one, and as many as there are stored directories.
         * zh-CN: 栏行的数量: 从第 2 栏起每栏一行, 直到显示屏任一方向能容纳的最多栏数; 至少一行, 且不少于已存的目录数.
         */
        internal fun rowCount(context: Context, stored: List<String>): Int =
            maxOf(ColumnsDialog.displayLimits(context, ExplorerColumnsDialog.policy, ExplorerColumnsDialog.settings()).panes.options - 1, 1, stored.size)

        /**
         * Shows the dialog; "OK" stores the choice and the custom directories and calls [onChanged].
         * zh-CN: 显示对话框; "确定" 写入选项与自定义目录并调用 [onChanged].
         */
        @VisibleForTesting
        internal fun show(context: Context, onChanged: () -> Unit): MaterialDialog {
            val stored = ExplorerKeys.paneStartDirectories()
            val content = Content(context, ExplorerKeys.paneStartDirectory(), stored, rowCount(context, stored))
            val title = context.getString(R.string.text_explorer_pane_start_directory)
            return MaterialDialog.Builder(context)
                .title(title)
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
                                dialogTitle = title,
                                longClickPrompt = context.getString(R.string.description_explorer_pane_start_directory_preference),
                            )
                        },
                    ),
                )
                .negativeText(R.string.dialog_button_cancel)
                .onNegative { dialog, _ -> dialog.dismiss() }
                .positiveText(R.string.dialog_button_confirm)
                .onPositive { dialog, _ ->
                    ExplorerKeys.setPaneStartDirectory(content.choice)
                    ExplorerKeys.setPaneStartDirectories(content.directories)
                    dialog.dismiss()
                    onChanged()
                }
                .showAdaptive()
                .also(ExplorerDialogWidth::apply)
        }
    }
}
