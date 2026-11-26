package org.autojs.autojs.ui.explorer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.snackbar.Snackbar
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Action
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Page
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.ShortcutRow
import org.autojs.autojs.ui.explorer.ExplorerShortcutClickPolicy.Outcome
import org.autojs.autojs.ui.widget.BindableViewHolder
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.EnvironmentUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import java.io.File
import kotlin.math.roundToInt

/**
 * The second-level page of the favorites or the recent items inside the path menu panel (docs/explorer/ROADMAP.md D17,
 * T19 / T20 / T21, appendix B Q21 (a) / Q23 (a) / Q24 (a)): a header with "Back", the title and an overflow menu (usage,
 * tap action, favorite or unfavorite the current directory or "Record folders", clear), and the entries drawn by the
 * view holders of the file list, so that they show the same buttons and "More" menu. A tap goes through
 * [ExplorerShortcutClickPolicy]; a long press starts a drag that reorders the entries within their group; swiping toward
 * the end pins (or unpins) an entry, swiping toward the start removes it, mirrored in RTL, and a Snackbar offers to undo
 * either for 5 s, as it does after "Clear". Pinned entries carry a bar on their start edge. Missing favorites (appendix B
 * Q4 (a)) are plain greyed rows.
 *
 * zh-CN: 路径菜单面板内的收藏夹或最近访问二级页 (ROADMAP D17, T19 / T20 / T21, 附录 B Q21 (a) / Q23 (a) / Q24 (a)): 顶部为 "返回",
 * 标题与溢出菜单 (使用说明, 点击行为, 收藏 / 取消收藏当前目录或 "记录文件夹", 清空), 条目由文件列表的 ViewHolder 绘制, 因此控制按钮
 * 与 "更多" 菜单与文件列表一致. 点按经 [ExplorerShortcutClickPolicy] 处理; 长按开始拖动, 在所属组内排序; 向结尾方向滑动置顶 (或
 * 取消置顶), 向开头方向滑动移除, RTL 下镜像, 二者以及 "清空" 之后都可在 Snackbar 中于 5 秒内撤销. 置顶条目的起始边缘有一条色带.
 * 不存在的收藏 (附录 B Q4 (a)) 为普通的灰显行.
 */
@SuppressLint("ViewConstructor")
internal class ExplorerShortcutPageView(
    context: Context,
    private val explorer: ExplorerView,
    val page: Page,
    private val host: Host,
) : LinearLayout(context) {

    /** What the page needs from the panel. zh-CN: 页面需要面板提供的内容. */
    interface Host {
        /** Runs [block] with the effect of [action] on the panel (ExplorerPathMenuPage.outcomeOf). zh-CN: 以 [action] 对面板的影响执行 [block]. */
        fun run(action: Action, block: () -> Unit)

        fun back()

        /** The page changed its height. zh-CN: 页面高度有变化. */
        fun contentChanged()

        /** Favorites known to be missing (checked on an IO thread). zh-CN: 已知不存在的收藏 (在 IO 线程检查). */
        val missingFavorites: Set<String>

        val foregroundColor: Int
        val secondaryColor: Int
        val categoryColor: Int
        val accentColor: Int
    }

    private val isFavorites = page == Page.FAVORITES
    private var rows: List<ShortcutRow> = emptyList()
    private val adapter = Adapter()
    private val list = RecyclerView(context)
    private val emptyHint = TextView(context)
    private val touchHelper = ItemTouchHelper(TouchCallback())
    private val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL

    init {
        orientation = VERTICAL
        id = R.id.explorer_menu_shortcut_page
        addView(header(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(View(context).apply {
            setBackgroundColor(ColorUtils.setAlphaComponent(host.foregroundColor, 32))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(LayoutParams.MATCH_PARENT, 1))
        list.apply {
            id = R.id.explorer_shortcut_list
            layoutManager = LinearLayoutManager(context)
            adapter = this@ExplorerShortcutPageView.adapter
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
            addItemDecoration(PinnedDecoration())
            setPadding(0, dp(2), 0, dp(2))
            clipToPadding = false
        }
        touchHelper.attachToRecyclerView(list)
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(emptyHint.apply {
            id = R.id.explorer_shortcut_empty
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(host.secondaryColor)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(56)
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        reload()
    }

    /** Reads the stored list again and shows it. zh-CN: 重新读取存储的列表并显示. */
    @SuppressLint("NotifyDataSetChanged")
    fun reload() {
        rows = readRows()
        adapter.notifyDataSetChanged()
        list.isVisible = rows.isNotEmpty()
        emptyHint.isVisible = rows.isEmpty()
        emptyHint.text = context.getString(
            when {
                isFavorites -> R.string.text_explorer_favorites_empty_hint
                !ExplorerKeys.EXPLORER_RECENT_HISTORY.get() -> R.string.text_explorer_recent_disabled_hint
                else -> R.string.text_explorer_recent_empty_hint
            },
        )
        host.contentChanged()
    }

    /** The scroll offset of the list (px). zh-CN: 列表的滚动偏移 (像素). */
    val scrollOffset: Int get() = list.computeVerticalScrollOffset()

    fun restoreScroll(offset: Int) {
        if (offset > 0) list.post { list.scrollBy(0, offset) }
    }

    private fun readRows(): List<ShortcutRow> = if (isFavorites) {
        ExplorerPathMenuSections.favoriteRows(ExplorerKeys.favorites().entries, explorer.pathMenuListsFiles, host.missingFavorites)
    } else {
        ExplorerPathMenuSections.recentRows(
            recent = ExplorerKeys.recentItems().entries,
            historyEnabled = ExplorerKeys.EXPLORER_RECENT_HISTORY.get(),
            recordsDirectories = ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.get(),
            listsFiles = explorer.pathMenuListsFiles,
            workingDirectory = WorkingDirectoryUtils.path,
        )
    }

    private fun header() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        addView(iconButton(R.id.explorer_shortcut_back, R.drawable.ic_explorer_back, R.string.text_back) { host.back() }, LayoutParams(dp(48), dp(48)))
        addView(TextView(context).apply {
            id = R.id.explorer_shortcut_title
            text = context.getString(if (isFavorites) R.string.text_explorer_favorites else R.string.text_explorer_recent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(host.foregroundColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            ViewCompat.setAccessibilityHeading(this, true)
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        lateinit var overflow: View
        overflow = iconButton(R.id.explorer_shortcut_overflow, R.drawable.ic_more_vert_24dp, R.string.text_more) { showOverflowMenu(overflow) }
        addView(overflow, LayoutParams(dp(48), dp(48)))
    }

    private fun iconButton(id: Int, icon: Int, description: Int, onClick: () -> Unit) = ImageView(context).apply {
        this.id = id
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(host.categoryColor)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = context.getString(description)
        val value = TypedValue()
        if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) setBackgroundResource(value.resourceId)
        isFocusable = true
        setOnClickListener { onClick() }
    }

    // The overflow menu (D17): usage, tap action, favorite the current directory (favorites) or "Record folders"
    // (recent items), clear.
    // zh-CN: 溢出菜单 (D17): 使用说明, 点击行为, 收藏当前目录 (收藏夹) 或 "记录文件夹" (最近访问), 清空.
    private fun showOverflowMenu(anchor: View) {
        val pageOfExplorer = explorer.currentPageState.page
        val favoriteAction = ExplorerFavoriteToggle.actionFor(pageOfExplorer)
        // multi-column P7.2: the check box of "Record folders" in the theme color, not the fixed accent color.
        // zh-CN: multi-column P7.2: "记录文件夹" 的复选框使用主题色, 而不是固定的强调色.
        PopupMenu(ContextThemeWrapper(context, R.style.ExplorerPopupMenu_ThemeColorCheckBox), anchor).apply {
            menu.add(Menu.NONE, MENU_USAGE, 0, R.string.text_usage_instructions)
            menu.add(Menu.NONE, MENU_CLICK_ACTION, 1, R.string.text_explorer_click_action)
            if (isFavorites) {
                menu.add(
                    Menu.NONE, MENU_FAVORITE_CURRENT, 2,
                    if (favoriteAction == ExplorerPathMenuSections.FavoriteAction.REMOVE) R.string.text_explorer_unfavorite_current else R.string.text_explorer_favorite_current,
                ).isEnabled = favoriteAction != ExplorerPathMenuSections.FavoriteAction.UNAVAILABLE
            } else {
                menu.add(Menu.NONE, MENU_RECORD_DIRECTORIES, 2, R.string.text_explorer_recent_records_directories).apply {
                    isCheckable = true
                    isChecked = ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.get()
                    isEnabled = ExplorerKeys.EXPLORER_RECENT_HISTORY.get()
                }
            }
            menu.add(Menu.NONE, MENU_CLEAR, 3, R.string.text_clear).isEnabled = rows.isNotEmpty()
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_USAGE -> host.run(Action.DIALOG) { showUsage() }
                    MENU_CLICK_ACTION -> host.run(Action.DIALOG) { showClickActionSetting() }
                    MENU_FAVORITE_CURRENT -> host.run(Action.IN_PANEL) {
                        if (ExplorerFavoriteToggle.toggle(explorer, pageOfExplorer)) reload()
                    }
                    MENU_RECORD_DIRECTORIES -> host.run(Action.IN_PANEL) {
                        ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.set(!ExplorerKeys.EXPLORER_RECENT_RECORDS_DIRECTORIES.get())
                        reload()
                    }
                    MENU_CLEAR -> host.run(Action.IN_PANEL) { clear() }
                }
                true
            }
        }.show()
    }

    private fun showUsage() {
        MaterialDialog.Builder(context)
            .title(if (isFavorites) R.string.text_explorer_favorites else R.string.text_explorer_recent)
            .content(if (isFavorites) R.string.text_explorer_shortcut_usage_favorites else R.string.text_explorer_shortcut_usage_recent)
            .positiveText(R.string.dialog_button_dismiss)
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    private fun showClickActionSetting() {
        MaterialDialog.Builder(context)
            .title(R.string.text_explorer_click_action)
            .items(*context.resources.getStringArray(R.array.values_explorer_shortcut_click_action))
            .itemsCallbackSingleChoice(ExplorerKeys.shortcutClickAction().ordinal) { _, _, which, _ ->
                ExplorerShortcutClickAction.entries.getOrNull(which)?.let(ExplorerKeys::setShortcutClickAction)
                true
            }
            .choiceWidgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_confirm)
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    private fun clear() {
        val removed = editWithUndo(if (isFavorites) R.string.text_explorer_favorites_cleared else R.string.text_explorer_recent_cleared, null) {
            if (isFavorites) ExplorerKeys.editFavorites { it.clear() } else ExplorerKeys.editRecentItems { it.clear() }
        }
        if (!removed) reload()
    }

    // A tap (D17 / T21): the setting decides, asking with "Don't ask again" by default.
    // zh-CN: 点按 (D17 / T21): 由设置决定, 默认询问并可勾选 "不再询问".
    private fun onEntryClick(row: ShortcutRow) {
        perform(row, ExplorerShortcutClickPolicy.resolve(ExplorerKeys.shortcutClickAction(), row.path, row.directory, row.missing))
    }

    private fun perform(row: ShortcutRow, outcome: Outcome) {
        when (outcome) {
            Outcome.ENTER_DIRECTORY -> host.run(Action.NAVIGATE) { explorer.navigateToPath(row.path) }
            Outcome.OPEN_FILE -> host.run(Action.OPEN_FILE) { explorer.openFileShortcut(row.path) }
            Outcome.LOCATE -> host.run(Action.NAVIGATE) { explorer.locateShortcut(row.path) }
            Outcome.ASK -> host.run(Action.DIALOG) { ask(row) }
            Outcome.MISSING -> ViewUtils.showToast(context, context.getString(R.string.text_explorer_favorite_path_missing, row.path))
        }
    }

    private fun ask(row: ShortcutRow) {
        val choices = ExplorerShortcutClickPolicy.choices
        val labels = choices.map { choice ->
            context.getString(
                when (choice) {
                    ExplorerShortcutClickPolicy.Choice.DEFAULT -> if (row.directory) R.string.text_explorer_click_action_open_folder else R.string.text_explorer_click_action_open_file
                    ExplorerShortcutClickPolicy.Choice.LOCATE -> R.string.entry_explorer_shortcut_click_action_locate
                },
            )
        }
        MaterialDialog.Builder(context)
            .title(row.name)
            .content(R.string.text_explorer_click_action_ask_hint)
            .items(labels)
            .checkBoxPromptRes(R.string.text_explorer_click_action_dont_ask_again, false, null)
            // multi-column P7.2 (Q6 (a)): "Don't ask again" in the theme color. zh-CN: multi-column P7.2 (Q6 (a)): "不再询问" 使用主题色.
            .widgetThemeColor()
            .itemsCallback { dialog, _, which, _ ->
                val choice = choices.getOrNull(which) ?: return@itemsCallback
                ExplorerShortcutClickPolicy.remembered(choice, dialog.isPromptCheckBoxChecked)?.let(ExplorerKeys::setShortcutClickAction)
                dialog.dismiss()
                perform(row, ExplorerShortcutClickPolicy.outcomeOf(choice, row.directory))
            }
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    // Swiping (D17 / T20, appendix B Q23 (a)): toward the end pins or unpins, toward the start removes; both undoable.
    // zh-CN: 滑动 (D17 / T20, 附录 B Q23 (a)): 向结尾方向置顶或取消置顶, 向开头方向移除; 都可撤销.
    private fun swipeEntry(row: ShortcutRow, towardEnd: Boolean) {
        val changed = when {
            towardEnd -> editWithUndo(if (row.pinned) R.string.text_explorer_shortcut_unpinned else R.string.text_explorer_shortcut_pinned, row.name) {
                if (isFavorites) ExplorerKeys.editFavorites { it.setPinned(row.path, !row.pinned) } else ExplorerKeys.editRecentItems { it.setPinned(row.path, !row.pinned) }
            }
            else -> editWithUndo(R.string.text_explorer_shortcut_removed, row.name) {
                if (isFavorites) ExplorerKeys.editFavorites { it.remove(row.path) } else ExplorerKeys.editRecentItems { it.remove(row.path) }
            }
        }
        if (!changed) reload()
    }

    /**
     * Runs [change] on the stored list, shows the page again and offers to undo it for 5 s by writing back the entries
     * as they were before; false when nothing changed.
     * zh-CN: 对存储的列表执行 [change], 重新显示页面, 并在 5 秒内提供撤销 (写回变更前的条目); 没有变化时返回 false.
     */
    private fun editWithUndo(message: Int, name: String?, change: () -> Boolean): Boolean {
        val favoritesBefore = if (isFavorites) ExplorerKeys.favorites().entries else null
        val recentBefore = if (isFavorites) null else ExplorerKeys.recentItems().entries
        if (!change()) return false
        reload()
        val text = if (name == null) context.getString(message) else context.getString(message, name)
        try {
            Snackbar.make(this, text, UNDO_MILLIS).setAction(R.string.text_undo) {
                favoritesBefore?.let { before -> ExplorerKeys.editFavorites { it.reset(before) } }
                recentBefore?.let { before -> ExplorerKeys.editRecentItems { it.reset(before) } }
                if (isAttachedToWindow) reload()
            }.show()
        } catch (_: IllegalStateException) {
            ViewUtils.showToast(context, text)
        }
        return true
    }

    // Dragging (D17 / T20): positions of the page map to the stored list by path, which also holds entries the page
    // leaves out (files in a host that picks a file, folders while "Record folders" is off).
    // zh-CN: 拖动 (D17 / T20): 页面位置按路径对应到存储的列表, 后者还含有页面未列出的条目 (选择文件的宿主中的文件, "记录文件夹"
    // 关闭时的文件夹).
    private fun moveEntry(from: Int, to: Int): Boolean {
        val moving = rows.getOrNull(from) ?: return false
        val target = rows.getOrNull(to) ?: return false
        if (isFavorites) {
            ExplorerKeys.editFavorites { list ->
                val paths = list.entries.map { it.path }
                list.move(paths.indexOf(moving.path), paths.indexOf(target.path))
            }
        } else {
            ExplorerKeys.editRecentItems { list ->
                val paths = list.entries.map { it.path }
                list.move(paths.indexOf(moving.path), paths.indexOf(target.path))
            }
        }
        val updated = readRows()
        if (updated.getOrNull(to)?.path != moving.path) return false
        rows = updated
        adapter.notifyItemMoved(from, to)
        return true
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = rows[position].let { row ->
            when {
                row.missing -> TYPE_MISSING
                row.directory -> TYPE_DIRECTORY
                else -> TYPE_FILE
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val holder = when (viewType) {
                TYPE_MISSING -> MissingHolder(parent)
                else -> explorer.createShortcutViewHolder(parent, directory = viewType == TYPE_DIRECTORY)
            }
            // The row of the file list holder (R.id.item) or the missing row itself: a tap goes through the tap action,
            // a long press starts a drag instead of the selection mode of the file list.
            // zh-CN: 文件列表 ViewHolder 的行 (R.id.item) 或不存在条目的行本身: 点按按点击行为处理, 长按开始拖动, 而非文件列表的多选.
            val target = holder.itemView.findViewById<View>(R.id.item) ?: holder.itemView
            target.setOnClickListener { rows.getOrNull(holder.bindingAdapterPosition)?.let(::onEntryClick) }
            target.setOnLongClickListener {
                touchHelper.startDrag(holder)
                true
            }
            return holder
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            when (holder) {
                is MissingHolder -> holder.bind(row)
                is BindableViewHolder<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    (holder as BindableViewHolder<Any>).bind(
                        if (row.directory) ExplorerDirPage.createRoot(row.path) else ExplorerFileItem(File(row.path), ExplorerDirPage.createRoot(File(row.path).parent ?: "/")),
                        position,
                    )
                }
            }
            bindAccessibilityActions(holder, row)
        }

        override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
            super.onViewRecycled(holder)
            (holder as? BindableViewHolder<*>)?.onViewRecycled()
        }
    }

    // Swiping is a gesture only; TalkBack users pin and remove through custom actions of the row.
    // zh-CN: 滑动只是手势; TalkBack 用户通过行的自定义操作置顶与移除.
    private fun bindAccessibilityActions(holder: RecyclerView.ViewHolder, row: ShortcutRow) {
        val view = holder.itemView
        @Suppress("UNCHECKED_CAST")
        (view.getTag(R.id.explorer_shortcut_list) as? List<Int>)?.forEach { ViewCompat.removeAccessibilityAction(view, it) }
        val pin = ViewCompat.addAccessibilityAction(view, context.getString(if (row.pinned) R.string.text_explorer_unpin else R.string.text_explorer_pin)) { _, _ ->
            swipeEntry(row, towardEnd = true)
            true
        }
        val remove = ViewCompat.addAccessibilityAction(view, context.getString(R.string.text_explorer_remove)) { _, _ ->
            swipeEntry(row, towardEnd = false)
            true
        }
        view.setTag(R.id.explorer_shortcut_list, listOf(pin, remove))
    }

    private inner class MissingHolder(parent: ViewGroup) : RecyclerView.ViewHolder(LinearLayout(parent.context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56)
        setPadding(dp(16), dp(6), dp(16), dp(6))
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val value = TypedValue()
        if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) setBackgroundResource(value.resourceId)
        isFocusable = true
    }) {
        private val icon = ImageView(parent.context)
        private val name = TextView(parent.context)
        private val second = TextView(parent.context)

        init {
            val row = itemView as LinearLayout
            row.addView(icon.apply {
                imageTintList = ColorStateList.valueOf(host.categoryColor)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(16) })
            val texts = LinearLayout(parent.context).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(name.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(host.foregroundColor)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            texts.addView(second.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(host.secondaryColor)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
            })
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.alpha = DIMMED_ALPHA
        }

        fun bind(row: ShortcutRow) {
            icon.setImageResource(if (row.directory) R.drawable.ic_explorer_folder else R.drawable.ic_explorer_file)
            name.text = row.name
            val parent = ExplorerPathMenuSections.displayParent(row.path, EnvironmentUtils.externalStoragePath, context.getString(R.string.term_internal_strorage))
            second.text = context.getString(R.string.text_explorer_favorite_path_missing, parent)
            itemView.contentDescription = "${row.name}, ${second.text}"
        }
    }

    private inner class TouchCallback : ItemTouchHelper.Callback() {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
        }
        private val pinIcon by lazy { ContextCompat.getDrawable(context, R.drawable.ic_explorer_pin)?.mutate()?.apply { setTint(Color.WHITE) } }
        private val removeIcon by lazy { ContextCompat.getDrawable(context, R.drawable.ic_delete_black_24dp)?.mutate()?.apply { setTint(Color.WHITE) } }

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
            makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, ItemTouchHelper.START or ItemTouchHelper.END)

        // Drags start from the long press of the row (the row handles its own long clicks).
        // zh-CN: 拖动由行的长按开始 (行自行处理长按).
        override fun isLongPressDragEnabled(): Boolean = false

        override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float = SWIPE_THRESHOLD

        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean =
            moveEntry(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
            val row = rows.getOrNull(viewHolder.bindingAdapterPosition) ?: return reload()
            swipeEntry(row, towardEnd = direction == ItemTouchHelper.END)
        }

        override fun onChildDraw(c: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean) {
            if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0f) {
                val row = rows.getOrNull(viewHolder.bindingAdapterPosition)
                val towardEnd = ExplorerPathMenuPage.isTowardEnd(dX, rtl)
                val view = viewHolder.itemView
                val bounds = if (dX > 0) Rect(view.left, view.top, view.left + dX.roundToInt(), view.bottom) else Rect(view.right + dX.roundToInt(), view.top, view.right, view.bottom)
                paint.color = if (towardEnd) host.accentColor else REMOVE_COLOR
                c.drawRect(bounds, paint)
                val icon = if (towardEnd) pinIcon else removeIcon
                val label = context.getString(
                    when {
                        !towardEnd -> R.string.text_explorer_remove
                        row?.pinned == true -> R.string.text_explorer_unpin
                        else -> R.string.text_explorer_pin
                    },
                )
                val size = dp(20)
                val margin = dp(16)
                val top = view.top + (view.height - size) / 2
                val textWidth = textPaint.measureText(label)
                val baseline = view.top + view.height / 2f - (textPaint.descent() + textPaint.ascent()) / 2
                c.save()
                c.clipRect(bounds)
                if (dX > 0) {
                    icon?.setBounds(view.left + margin, top, view.left + margin + size, top + size)
                    icon?.draw(c)
                    c.drawText(label, (view.left + margin + size + dp(8)).toFloat(), baseline, textPaint)
                } else {
                    icon?.setBounds(view.right - margin - size, top, view.right - margin, top + size)
                    icon?.draw(c)
                    c.drawText(label, view.right - margin - size - dp(8) - textWidth, baseline, textPaint)
                }
                c.restore()
            }
            super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.alpha = if (viewHolder is MissingHolder) DIMMED_ALPHA else 1f
        }

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) viewHolder?.itemView?.alpha = DRAGGED_ALPHA
        }
    }

    // A bar on the start edge of pinned rows (D17).
    // zh-CN: 置顶行起始边缘的色带 (D17).
    private inner class PinnedDecoration : RecyclerView.ItemDecoration() {

        private val paint = Paint().apply { color = host.accentColor }

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            for (index in 0 until parent.childCount) {
                val child = parent.getChildAt(index)
                val row = rows.getOrNull(parent.getChildAdapterPosition(child)) ?: continue
                if (!row.pinned) continue
                val width = dp(3)
                val left = if (rtl) child.right - width + child.translationX else child.left + child.translationX
                c.drawRect(left, child.top + child.translationY, left + width, child.bottom + child.translationY, paint)
            }
        }
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()

    private companion object {
        const val TYPE_FILE = 0
        const val TYPE_DIRECTORY = 1
        const val TYPE_MISSING = 2
        const val MENU_USAGE = 1
        const val MENU_CLICK_ACTION = 2
        const val MENU_FAVORITE_CURRENT = 3
        const val MENU_RECORD_DIRECTORIES = 4
        const val MENU_CLEAR = 5
        const val UNDO_MILLIS = 5000
        const val SWIPE_THRESHOLD = 0.5f
        const val DIMMED_ALPHA = 0.45f
        const val DRAGGED_ALPHA = 0.85f
        const val REMOVE_COLOR = 0xFFD32F2F.toInt()
    }
}
