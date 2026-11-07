package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.functions.BiFunction
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteAction
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteRow
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Layout
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.MoreRow
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.RecentRow
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.RecentToggle
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Section
import org.autojs.autojs.ui.settings.PreferencesActivity
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.EnvironmentUtils
import org.autojs.autojs.util.RootUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * A width-constrained, scrollable panel anchored below the path row, also usable in file dialogs. Its sections come
 * from [ExplorerPathMenuSections] (docs/explorer/ROADMAP.md D5 / D6 / D9, T13); this class renders them and keeps the
 * disk off the main thread: storage volumes, the favorites that no longer exist and the pruning of the recent items
 * are read on an IO thread after the panel shows, and the panel is rendered again with the results.
 *
 * zh-CN: 锚在路径行下方的限宽可滚动面板, 文件对话框中同样可用. 区段由 [ExplorerPathMenuSections] 给出 (ROADMAP D5 / D6 / D9,
 * T13), 本类负责渲染, 并且不在主线程读磁盘: 存储卷, 已不存在的收藏以及最近访问的剔除在面板显示后于 IO 线程读取, 完成后重新渲染.
 */
internal class ExplorerPathMenu(
    private val explorer: ExplorerView,
    private val anchor: View,
    private val trigger: View,
) {
    private val context: Context get() = anchor.context
    private var popup: PopupWindow? = null
    private var body: LinearLayout? = null
    private var scroll: ScrollView? = null
    private var panelWidth = 0
    private var panelMaxHeight = 0
    private var loadRequest: Disposable? = null
    private var backupsRequest: Disposable? = null
    private var storageEntries: List<ExplorerStorageEntry>? = null
    private var storageFailed = false
    private var missingFavorites: Set<String> = emptySet()
    private var backupsAvailable: Boolean? = null
    private var recentExpanded = false
    private val foregroundColor get() = themeColor(android.R.attr.textColorPrimary, R.color.text_color_primary)
    private val secondary get() = themeColor(android.R.attr.textColorSecondary, R.color.text_color_primary_alpha_70)
    private val categoryColor get() = context.getColor(R.color.explorer_category_operation_button)
    private val surface get() = context.getColor(R.color.item_background_dark)
    private val accent: Int
        get() {
            val theme = ThemeColorManager.colorPrimary
            return if (ColorUtils.calculateContrast(theme, surface) >= 3.0) theme
            else ColorUtils.blendARGB(theme, foregroundColor, 0.6f)
        }

    val isShowing: Boolean get() = popup?.isShowing == true

    fun toggle() {
        if (isShowing) dismiss() else show()
    }

    fun dismiss() {
        disposeRequests()
        popup?.dismiss()
        popup = null
    }

    private fun disposeRequests() {
        loadRequest?.dispose()
        loadRequest = null
        backupsRequest?.dispose()
        backupsRequest = null
    }

    private fun show() {
        explorer.currentPageState.page ?: return
        if (!anchor.isAttachedToWindow || anchor.width == 0) return
        val frame = Rect().also { anchor.getWindowVisibleDisplayFrame(it) }
        val screen = IntArray(2).also(anchor::getLocationOnScreen)
        val window = IntArray(2).also(anchor::getLocationInWindow)
        // Narrow hosts keep the full-width panel; wide hosts get a 360dp panel below the "More" button, mirrored in
        // RTL (ROADMAP D7 / T11). Height and animation are the same in both.
        // zh-CN: 窄屏宿主保持满宽面板; 宽屏宿主为挂在 "更多" 按钮下方的 360dp 面板, RTL 下镜像 (ROADMAP D7 / T11). 高度与动画两者相同.
        val placement = ExplorerPathMenuPlacement.place(
            anchorX = window[0],
            anchorWidth = anchor.width,
            frameWidth = frame.width(),
            density = context.resources.displayMetrics.density,
            wide = explorer.isWideLayout,
            rtl = anchor.layoutDirection == View.LAYOUT_DIRECTION_RTL,
        ) ?: return
        val width = placement.width
        val availableHeight = frame.bottom - screen[1] - anchor.height - dp(12)
        if (availableHeight <= 0) return
        panelWidth = width
        panelMaxHeight = availableHeight
        storageEntries = null
        storageFailed = false
        missingFavorites = emptySet()
        backupsAvailable = null

        // The path row already identifies the current location. Keep the popup a compact
        // continuation of the file list, without repeating its path or adding a large header.
        val content = column().apply { setPadding(0, dp(4), 0, dp(4)) }
        body = content
        val scrollView = ScrollView(context).apply {
            id = R.id.explorer_menu_panel
            isFillViewport = false
            clipToOutline = true
            background = rounded(surface, 4)
            addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        scroll = scrollView
        render()
        scrollView.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(availableHeight, View.MeasureSpec.AT_MOST))
        val panel = PopupWindow(scrollView, width, scrollView.measuredHeight.coerceAtMost(availableHeight), true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(rounded(surface, 4))
            elevation = dp(3).toFloat()
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            setOnDismissListener {
                disposeRequests()
                popup = null
                body = null
                scroll = null
                trigger.isSelected = false
                trigger.requestFocus()
            }
        }
        popup = panel
        trigger.isSelected = true
        ViewCompat.setAccessibilityPaneTitle(scrollView, context.getString(R.string.text_explorer_path_menu))
        panel.showAtLocation(anchor, Gravity.TOP or Gravity.LEFT, placement.x, window[1] + anchor.height + dp(2))
        scrollView.pivotY = 0f
        scrollView.alpha = 0f
        scrollView.translationY = -dp(8).toFloat()
        scrollView.scaleY = 0.97f
        scrollView.animate().alpha(1f).translationY(0f).scaleY(1f).setDuration(160).setInterpolator(DecelerateInterpolator()).start()
        load(panel)
        if (MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.get()) loadBackupsAvailability()
    }

    // Storage volumes, missing favorites (appendix B Q4 (a): kept and greyed out) and the pruning of the recent items
    // (D9: dropped and written back) touch the disk, so they run on an IO thread (red line 3).
    // zh-CN: 存储卷, 已不存在的收藏 (附录 B Q4 (a): 保留并灰显) 与最近访问的剔除 (D9: 删除并写回) 都要访问磁盘, 在 IO 线程执行 (红线 3).
    private fun load(panel: PopupWindow) {
        val favorites = ExplorerKeys.favorites().entries.map { it.path }
        val pruneRecent = ExplorerKeys.EXPLORER_RECENT_HISTORY.get()
        val viewContext = context
        loadRequest = Single.fromCallable {
            val storage = runCatching { ExplorerStorageCatalog.load(viewContext) }.getOrNull()
            val missing = favorites.filterNot(::pathExists).toSet()
            if (pruneRecent) ExplorerKeys.editRecentItems { list -> list.prune { pathExists(it.path) } }
            Loaded(storage, missing)
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ loaded ->
                if (popup !== panel) return@subscribe
                storageEntries = loaded.storage
                storageFailed = loaded.storage == null
                missingFavorites = loaded.missingFavorites
                refresh()
            }, {
                if (popup !== panel) return@subscribe
                storageFailed = true
                refresh()
            })
    }

    /** Renders the panel again from the stored lists and resizes it. zh-CN: 按存储的列表重新渲染面板并调整大小. */
    private fun refresh() {
        if (!isShowing) return
        render()
        resize()
    }

    private fun render() {
        val content = body ?: return
        val page = explorer.currentPageState.page ?: return
        val workingDirectory = WorkingDirectoryUtils.path
        val favorites = ExplorerKeys.favorites().entries
        val input = ExplorerPathMenuSections.Input(
            workingDirectory = workingDirectory,
            favorites = favorites,
            recent = ExplorerKeys.recentItems().entries,
            recentHistoryEnabled = ExplorerKeys.EXPLORER_RECENT_HISTORY.get(),
            listsFiles = explorer.pathMenuListsFiles,
            missingFavorites = missingFavorites,
            recentExpanded = recentExpanded,
            moreExpanded = MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.get(),
            showsColumns = explorer.followsColumnSettings,
        )
        val layout = ExplorerPathMenuSections.resolve(input)
        content.removeAllViews()
        layout.sections.forEach { section ->
            when (section) {
                Section.NAVIGATION -> content.addView(navigationRow())
                Section.PATH_ACTIONS -> content.addView(pathActionsRow(page, workingDirectory, favorites))
                Section.FAVORITES -> content.addView(favoritesSection(layout))
                Section.RECENT -> content.addView(recentSection(layout, ExplorerPathMenuSections.recentCount(input)))
                Section.STORAGE -> content.addView(storageSection(page))
                Section.ACCESS_MODE -> content.addView(settingRow(R.string.text_explorer_access_mode, explorer.directoryAccessLabel) {
                    dismiss()
                    explorer.showDirectoryAccessOptions()
                })
                Section.HIDDEN_FILES -> content.addView(hiddenFilesSwitch())
                Section.EXTENSIONS -> content.addView(extensionRow())
                Section.COLUMNS -> content.addView(columnsRow())
                Section.MORE -> content.addView(moreSection(page, layout))
            }
            if (section != Section.MORE && section != Section.STORAGE) content.addView(divider())
        }
        if (popup != null && MoreRow.PRIVILEGED_BACKUPS in layout.moreRows) loadBackupsAvailability()
    }

    private fun navigationRow() = actionRow().apply {
        addView(action(R.id.explorer_menu_back, R.string.text_back, R.drawable.ic_explorer_back, explorer.canNavigateBackFromPathMenu()) {
            explorer.goBackFromPathMenu()
        }, weighted())
        addView(action(R.id.explorer_menu_forward, R.string.text_explorer_forward, R.drawable.ic_explorer_forward, explorer.canGoForward()) {
            explorer.goForward()
        }, weighted())
        addView(action(R.id.explorer_menu_up, R.string.text_explorer_up, R.drawable.ic_explorer_up, explorer.canGoUp()) {
            explorer.goUp()
        }, weighted())
        addView(action(R.id.explorer_menu_refresh, R.string.text_refresh, R.drawable.ic_explorer_refresh) {
            explorer.refreshFromPathMenu()
        }, weighted())
    }

    private fun pathActionsRow(page: ExplorerPage, workingDirectory: String, favorites: List<ExplorerFavoriteList.Entry>) = actionRow().apply {
        addView(action(R.id.explorer_menu_home, R.string.text_explorer_home, R.drawable.ic_explorer_home) {
            explorer.navigateToPath(WorkingDirectoryUtils.path)
        }, weighted())
        addView(action(R.id.explorer_menu_copy_path, R.string.text_copy_path, R.drawable.ic_content_copy_black_24dp, page !is ArchiveExplorerPage) {
            ClipboardUtils.setClip(context, page.path)
            ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
        }, weighted())
        addView(action(R.id.explorer_menu_set_home, R.string.text_set_as_working_dir, R.drawable.ic_explorer_set_home, explorer.canSetCurrentAsWorkingDirectory()) {
            ScriptOperations(context, explorer, page).setAsWorkingDir(page.toScriptFile())
        }, weighted())
        // D4 / appendix A: the fourth action adds or removes the current directory; the panel stays open and shows the change.
        // zh-CN: D4 / 附录 A: 第四个动作收藏或取消收藏当前目录; 面板保持打开并显示变化.
        val plain = ExplorerRecentRecordPolicy.kindOf(page) == ExplorerRecentRecordPolicy.Kind.DIRECTORY
        val state = ExplorerPathMenuSections.favoriteActionFor(page.path, plain, workingDirectory, favorites)
        val removes = state == FavoriteAction.REMOVE
        addView(action(
            R.id.explorer_menu_favorite,
            if (removes) R.string.text_remove_from_favorites else R.string.text_add_to_favorites,
            if (removes) R.drawable.ic_explorer_favorite else R.drawable.ic_explorer_favorite_border,
            state != FavoriteAction.UNAVAILABLE,
            dismissOnClick = false,
        ) {
            if (removes) explorer.removeFavorite(page.path) else explorer.addFavorite(page.path, directory = true)
            refresh()
        }, weighted())
    }

    private fun favoritesSection(layout: Layout) = column().apply {
        id = R.id.explorer_menu_favorites
        addView(sectionHeader(R.string.text_explorer_favorites, R.drawable.ic_explorer_favorite))
        layout.favorites.forEachIndexed { index, row ->
            addView(favoriteRow(row, layout.favorites.getOrNull(index - 1)?.takeUnless { it.workingDirectory }))
        }
        if (layout.showFavoritesHint) addView(label(R.string.text_explorer_favorites_empty_hint, 12f).apply {
            setTextColor(secondary)
            minHeight = dp(36)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(6))
        })
    }

    private fun favoriteRow(row: FavoriteRow, previous: FavoriteRow?): View {
        val icon = when {
            row.workingDirectory -> R.drawable.ic_explorer_home
            row.directory -> R.drawable.ic_explorer_folder
            else -> R.drawable.ic_explorer_file
        }
        val parent = displayParent(row.path)
        val second = if (row.missing) context.getString(R.string.text_explorer_favorite_path_missing, parent) else parent
        return entryRow(icon, row.name, second, dimmed = row.missing, highlighted = row.workingDirectory).apply {
            setOnClickListener {
                if (row.missing) {
                    ViewUtils.showToast(context, context.getString(R.string.text_explorer_favorite_path_missing, row.path))
                    return@setOnClickListener
                }
                dismiss()
                if (row.directory) explorer.navigateToPath(row.path) else explorer.openFileShortcut(row.path)
            }
            // The working directory row is fixed (D5): no menu.
            // zh-CN: 工作目录行固定 (D5): 没有菜单.
            if (!row.workingDirectory) setOnLongClickListener { view ->
                showFavoriteMenu(view, row, previous)
                true
            }
        }
    }

    private fun showFavoriteMenu(anchorView: View, row: FavoriteRow, previous: FavoriteRow?) {
        PopupMenu(context, anchorView).apply {
            menu.add(Menu.NONE, MENU_RENAME, 0, R.string.text_rename)
            if (row.canMoveUp && previous != null) menu.add(Menu.NONE, MENU_MOVE_UP, 1, R.string.text_explorer_favorite_move_up)
            menu.add(Menu.NONE, MENU_REMOVE, 2, R.string.text_remove_from_favorites)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_RENAME -> showRenameDialog(row)
                    MENU_MOVE_UP -> {
                        if (previous != null) ExplorerKeys.editFavorites { ExplorerPathMenuSections.moveUpPast(it, row.path, previous.path) }
                        refresh()
                    }
                    MENU_REMOVE -> {
                        explorer.removeFavorite(row.path)
                        refresh()
                    }
                }
                true
            }
        }.show()
    }

    private fun showRenameDialog(row: FavoriteRow) {
        // The input dialog needs the keyboard, which the focusable popup would hold back.
        // zh-CN: 输入对话框需要软键盘, 可获得焦点的弹窗会挡住它, 因此先关闭面板.
        dismiss()
        MaterialDialog.Builder(context)
            .title(R.string.text_rename)
            .input(context.getString(R.string.text_explorer_favorite_rename_hint), row.name, true) { _, input ->
                ExplorerKeys.editFavorites { it.rename(row.path, input.toString()) }
            }
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_confirm)
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    private fun recentSection(layout: Layout, total: Int) = column().apply {
        id = R.id.explorer_menu_recent
        addView(sectionHeader(R.string.text_explorer_recent, R.drawable.ic_explorer_recent).also { header ->
            header.addView(label(R.string.text_clear, 12f).apply {
                setTextColor(categoryColor)
                gravity = Gravity.CENTER
                minWidth = dp(48)
                minHeight = dp(36)
                setPadding(dp(12), 0, dp(12), 0)
                background = ripple()
                isFocusable = true
                setOnClickListener {
                    ExplorerKeys.clearRecentItems()
                    recentExpanded = false
                    refresh()
                }
                buttonRole(this)
            }, LinearLayout.LayoutParams(-2, -2))
        })
        layout.recent.forEach { addView(recentRow(it)) }
        layout.recentToggle?.let { toggle ->
            addView(label(
                if (toggle == RecentToggle.SHOW_ALL) context.getString(R.string.text_explorer_recent_show_all, total)
                else context.getString(R.string.text_explorer_recent_show_less),
                12f,
            ).apply {
                setTextColor(categoryColor)
                gravity = Gravity.CENTER
                minHeight = dp(40)
                background = ripple()
                isFocusable = true
                setOnClickListener {
                    recentExpanded = toggle == RecentToggle.SHOW_ALL
                    refresh()
                }
                buttonRole(this)
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun recentRow(row: RecentRow): View {
        val name = ExplorerFavoriteList.fileNameOf(row.path)
        return entryRow(if (row.directory) R.drawable.ic_explorer_folder else R.drawable.ic_explorer_file, name, displayParent(row.path)).apply {
            setOnClickListener {
                dismiss()
                if (row.directory) explorer.navigateToPath(row.path) else explorer.openFileShortcut(row.path)
            }
            setOnLongClickListener { view ->
                showRecentMenu(view, row)
                true
            }
        }
    }

    private fun showRecentMenu(anchorView: View, row: RecentRow) {
        val favorites = ExplorerKeys.favorites()
        val home = ExplorerFavoriteList.normalizePath(WorkingDirectoryUtils.path)
        PopupMenu(context, anchorView).apply {
            if (row.path !in favorites && row.path != home) menu.add(Menu.NONE, MENU_ADD_FAVORITE, 0, R.string.text_add_to_favorites)
            menu.add(Menu.NONE, MENU_REMOVE, 1, R.string.text_explorer_recent_remove)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_ADD_FAVORITE -> explorer.addFavorite(row.path, row.directory)
                    MENU_REMOVE -> ExplorerKeys.editRecentItems { it.remove(row.path) }
                }
                refresh()
                true
            }
        }.show()
    }

    private fun storageSection(page: ExplorerPage) = column().apply {
        id = R.id.explorer_menu_storage
        val entries = storageEntries
        when {
            entries != null -> {
                val selectedPath = entries.filter { ExplorerPathSegmentBuilder.isSameOrDescendant(page.path, it.path) }
                    .maxByOrNull { it.path.length }?.path
                entries.forEach { entry ->
                    addView(storageRow(entry, entry.path == selectedPath))
                    addView(divider())
                }
            }
            storageFailed -> {
                addView(storageMessage(R.string.text_explorer_storage_unavailable))
                addView(divider())
            }
            else -> {
                addView(storageMessage(R.string.text_loading_with_dots))
                addView(divider())
            }
        }
    }

    private fun hiddenFilesSwitch() = SwitchCompat(context).apply {
        id = R.id.explorer_menu_hidden
        text = context.getString(R.string.text_hidden_files_title)
        setTextColor(foregroundColor)
        textSize = 14f
        minHeight = dp(48)
        setPadding(dp(12), dp(4), dp(12), dp(4))
        switchPadding = dp(12)
        background = ripple()
        isChecked = ExplorerKeys.isHiddenFilesShown
        val checked = intArrayOf(android.R.attr.state_checked)
        thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(accent, secondary))
        trackTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(ColorUtils.setAlphaComponent(accent, 90), ColorUtils.setAlphaComponent(secondary, 55)))
        setOnCheckedChangeListener { _, checkedValue ->
            ExplorerKeys.HIDDEN_FILES.set(context.getString(if (checkedValue) R.string.key_hidden_files_show else R.string.key_hidden_files_not_show))
            explorer.refreshFromPathMenu()
        }
    }

    private fun extensionRow() = settingRow(R.string.text_file_extensions_title, extensionSummary()) {
        showExtensions()
    }.apply {
        id = R.id.explorer_menu_extensions
        contentDescription = "${context.getString(R.string.text_file_extensions_title)}, ${context.resources.getStringArray(R.array.values_file_extensions)[extensionIndex()]}"
    }

    // D13: columns of the file list for portrait and landscape, only in the host that follows the column settings.
    // zh-CN: D13: 文件列表的竖屏 / 横屏列数, 仅在读取列数设置的宿主中显示.
    private fun columnsRow(): LinearLayout {
        val summary = ExplorerPathMenuSections.columnsSummary(
            settings = explorer.columnSettings,
            counts = explorer.columnCounts(),
            texts = ExplorerPathMenuSections.ColumnsTexts(
                auto = context.getString(R.string.text_explorer_columns_summary_auto),
                fixed = context.getString(R.string.text_explorer_columns_summary),
                autoValue = context.getString(R.string.text_explorer_columns_summary_auto_value),
            ),
            locale = context.resources.configuration.locales[0],
        )
        return settingRow(R.string.text_explorer_columns, summary) {
            dismiss()
            ExplorerColumnsDialog.show(explorer)
        }.apply {
            id = R.id.explorer_menu_columns
            contentDescription = "${context.getString(R.string.text_explorer_columns)}, $summary"
        }
    }

    // D6: "More" keeps the rarely used rows, collapsed by default and remembered (T9).
    // zh-CN: D6: "更多" 收纳不常用的行, 默认收起并记住展开状态 (T9).
    private fun moreSection(page: ExplorerPage, layout: Layout) = column().apply {
        val expanded = layout.moreRows.isNotEmpty()
        addView(row().apply {
            id = R.id.explorer_menu_more
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ripple()
            isFocusable = true
            setOnClickListener {
                MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.set(!expanded)
                refresh()
            }
            buttonRole(this)
            addView(label(R.string.text_explorer_more, 14f), weighted())
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_explorer_chevron)
                imageTintList = ColorStateList.valueOf(categoryColor)
                rotation = if (expanded) -90f else 90f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(16), dp(16)))
        })
        if (!expanded) return@apply
        val special = actionRow()
        layout.moreRows.forEach { more ->
            when (more) {
                MoreRow.ANDROID_DATA -> special.addView(androidDirectoryButton("data"), weighted())
                MoreRow.ANDROID_OBB -> {
                    special.addView(androidDirectoryButton("obb"), weighted())
                    addView(divider())
                    addView(special)
                }
                MoreRow.PRIVILEGED_BACKUPS -> {
                    addView(divider())
                    addView(privilegedBackupsRow(page))
                }
                MoreRow.FILE_MANAGER_SETTINGS -> {
                    addView(divider())
                    addView(settingRow(R.string.text_explorer_file_manager_settings, null) {
                        dismiss()
                        PreferencesActivity.launch(context, PreferencesActivity.Category.FILE_MANAGER)
                    }.apply { id = R.id.explorer_menu_file_manager_settings })
                }
            }
        }
    }

    private fun androidDirectoryButton(directory: String) = label("Android/$directory", 12f).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        background = ripple()
        val lock = context.getDrawable(R.drawable.ic_explorer_lock)?.mutate()?.apply {
            setTint(categoryColor)
            setBounds(0, 0, dp(15), dp(15))
        }
        setCompoundDrawablesRelative(lock, null, null, null)
        compoundDrawablePadding = dp(5)
        setPadding(dp(8), dp(4), dp(8), dp(4))
        isFocusable = true
        setOnClickListener {
            dismiss()
            explorer.navigateToPath(File(EnvironmentUtils.externalStorageDirectory, "Android/$directory").path)
        }
        buttonRole(this)
    }

    // D8: named and explained; greyed out with the reason while neither Shizuku nor Root is authorized (no new backups
    // are made then), but still clickable to review older ones.
    // zh-CN: D8: 改名并说明用途; 既没有 Shizuku 授权也没有 Root 时灰显并注明原因 (此时不会产生新备份), 仍可点开查看旧备份.
    private fun privilegedBackupsRow(page: ExplorerPage): View {
        val unavailable = backupsAvailable == false
        val summary = context.getString(R.string.text_privileged_backups_summary) +
            if (unavailable) "\n" + context.getString(R.string.text_privileged_backups_unavailable) else ""
        return row().apply {
            id = R.id.explorer_privileged_backups
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ripple()
            isFocusable = true
            setOnClickListener {
                dismiss()
                PrivilegedBackupUi.show(explorer, directory = page.path.takeUnless { page is ArchiveExplorerPage }, mode = explorer.privilegedAccessMode)
            }
            buttonRole(this)
            val texts = column()
            texts.addView(label(R.string.text_privileged_backups, 14f))
            texts.addView(label(summary, 11f).apply { setTextColor(secondary) })
            texts.alpha = if (unavailable) DIMMED_ALPHA else 1f
            addView(texts, weighted())
            addView(chevron())
            contentDescription = "${context.getString(R.string.text_privileged_backups)}, $summary"
        }
    }

    private fun loadBackupsAvailability() {
        if (backupsAvailable != null || backupsRequest != null) return
        val panel = popup ?: return
        val mode = explorer.privilegedAccessMode
        val shizuku = Single.fromCallable { WrappedShizuku.isOperational() }.subscribeOn(Schedulers.io()).onErrorReturnItem(false)
        // An unanswered su probe is not proof of absence (as in the directory access dialog).
        // zh-CN: su 探测未应答不能证明没有 Root (与目录访问对话框相同).
        val root = Single.fromCallable { RootUtils.isRootAvailable() }.subscribeOn(Schedulers.io())
            .timeout(ROOT_PROBE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS).onErrorReturnItem(true)
        backupsRequest = Single.zip(shizuku, root, BiFunction<Boolean, Boolean, Boolean> { s, r -> mode != null || s || r })
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ available ->
                backupsRequest = null
                if (popup !== panel) return@subscribe
                backupsAvailable = available
                if (!available) refresh()
            }, {
                backupsRequest = null
            })
    }

    private fun resize() {
        val panel = popup ?: return
        val scrollView = scroll ?: return
        scrollView.measure(View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(panelMaxHeight, View.MeasureSpec.AT_MOST))
        panel.update(panelWidth, scrollView.measuredHeight.coerceAtMost(panelMaxHeight))
    }

    private fun storageRow(entry: ExplorerStorageEntry, selected: Boolean): View {
        val line = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ripple(if (selected) context.getColor(R.color.window_background_selected) else Color.TRANSPARENT)
            isSelected = selected
            isFocusable = true
            setOnClickListener {
                dismiss()
                explorer.navigateToPath(entry.path)
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            buttonRole(this)
        }
        line.addView(ImageView(context).apply {
            setImageResource(if (entry.kind == ExplorerStorageKind.REMOVABLE) R.drawable.ic_explorer_sd_card else R.drawable.ic_explorer_storage)
            imageTintList = ColorStateList.valueOf(if (selected) accent else categoryColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(12) })
        val content = column()
        val title = row().apply { gravity = Gravity.CENTER_VERTICAL }
        title.addView(label(entry.title, 14f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, weighted())
        val usage = entry.usage
        if (usage != null) title.addView(label(context.getString(R.string.text_explorer_storage_percent, usage.usedPercent), 11f).apply {
            setTextColor(accent)
            setPadding(dp(8), 0, 0, 0)
        })
        content.addView(title)
        if (usage != null) {
            content.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = usage.usedPercent
                progressTintList = ColorStateList.valueOf(accent)
                progressBackgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(secondary, 35))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1, dp(3)).apply { topMargin = dp(3); bottomMargin = dp(3) })
        }
        content.addView(label(if (usage == null) context.getString(R.string.text_explorer_storage_unavailable) else context.getString(
            R.string.text_explorer_storage_usage,
            Formatter.formatFileSize(context, usage.usedBytes),
            Formatter.formatFileSize(context, usage.availableBytes),
        ), 11f).apply { setTextColor(secondary) })
        line.addView(content, weighted())
        line.contentDescription = listOf(entry.title, entry.path, (content.getChildAt(content.childCount - 1) as TextView).text).joinToString(", ")
        return line
    }

    private fun showExtensions() {
        val keys = context.resources.getStringArray(R.array.keys_file_extensions)
        val values = context.resources.getStringArray(R.array.values_file_extensions)
        MaterialDialog.Builder(context)
            .title(R.string.text_file_extensions_title)
            .items(*values)
            .itemsCallbackSingleChoice(extensionIndex()) { dialog, _, which, _ ->
                if (which in keys.indices) {
                    ExplorerKeys.FILE_EXTENSIONS.set(keys[which])
                    explorer.notifyDataSetChanged()
                    explorer.refreshFromPathMenu()
                }
                dialog.dismiss()
                dismiss()
                true
            }
            .choiceWidgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_confirm)
            .showAdaptive()
    }

    private fun extensionIndex(): Int {
        val keys = context.resources.getStringArray(R.array.keys_file_extensions)
        val value = ExplorerKeys.FILE_EXTENSIONS.storedKeyOrDefault()
        return keys.indexOf(value).takeIf { it >= 0 } ?: keys.indexOf(context.getString(R.string.default_key_file_extensions)).coerceAtLeast(0)
    }

    private fun extensionSummary() = context.getString(when (extensionIndex()) {
        0 -> R.string.text_explorer_extensions_hidden
        1 -> R.string.text_explorer_extensions_visible
        else -> R.string.text_explorer_extensions_except_scripts
    })

    private fun displayParent(path: String) =
        ExplorerPathMenuSections.displayParent(path, EnvironmentUtils.externalStoragePath, context.getString(R.string.term_internal_strorage))

    private fun action(id: Int, title: Int, icon: Int, enabled: Boolean = true, dismissOnClick: Boolean = true, onClick: () -> Unit): View = column().apply {
        this.id = id
        gravity = Gravity.CENTER
        minimumHeight = dp(48)
        setPadding(dp(3), dp(4), dp(3), dp(4))
        background = ripple()
        contentDescription = context.getString(title)
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.32f
        isFocusable = true
        setOnClickListener {
            if (dismissOnClick) dismiss()
            onClick()
        }
        buttonRole(this)
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(categoryColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(20), dp(20)))
        addView(label(title, 12f).apply {
            gravity = Gravity.CENTER
            // Let translated labels and larger system fonts grow the row instead of clipping.
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
    }

    /** A favorite or recent row: icon, name and the shortened parent path. zh-CN: 收藏或最近访问行: 图标, 名称与缩短的上级路径. */
    private fun entryRow(icon: Int, name: String, second: String, dimmed: Boolean = false, highlighted: Boolean = false) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        setPadding(dp(12), dp(4), dp(12), dp(4))
        background = ripple()
        isFocusable = true
        buttonRole(this)
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(if (highlighted) accent else categoryColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })
        val texts = column()
        texts.addView(label(name, 14f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        texts.addView(label(second, 11f).apply {
            setTextColor(secondary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
        })
        addView(texts, weighted())
        if (dimmed) alpha = DIMMED_ALPHA
        contentDescription = "$name, $second"
    }

    private fun sectionHeader(title: Int, icon: Int) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(36)
        addView(label(title, 12f).apply {
            setTextColor(categoryColor)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(2))
            val drawable = context.getDrawable(icon)?.mutate()?.apply {
                setTint(categoryColor)
                setBounds(0, 0, dp(14), dp(14))
            }
            setCompoundDrawablesRelative(drawable, null, null, null)
            compoundDrawablePadding = dp(6)
            ViewCompat.setAccessibilityHeading(this, true)
        }, weighted())
    }

    private fun settingRow(title: Int, summary: String?, action: () -> Unit): LinearLayout = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = ripple()
        isFocusable = true
        setOnClickListener { action() }
        buttonRole(this)
        addView(label(title, 14f), weighted())
        if (summary != null) addView(label(summary, 12f).apply {
            setTextColor(secondary)
            gravity = Gravity.END
            setPadding(dp(8), 0, dp(4), 0)
        }, weighted())
        addView(chevron())
    }

    private fun chevron() = ImageView(context).apply {
        setImageResource(R.drawable.ic_explorer_chevron)
        imageTintList = ColorStateList.valueOf(categoryColor)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
    }

    private fun storageMessage(message: Int) = label(message, 12f).apply {
        setTextColor(secondary)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(56)
        setPadding(dp(12), dp(6), dp(12), dp(6))
    }

    private fun divider() = View(context).apply {
        val value = TypedValue()
        if (context.theme.resolveAttribute(android.R.attr.divider, value, true)) {
            if (value.resourceId != 0) setBackgroundResource(value.resourceId) else setBackgroundColor(value.data)
        } else {
            setBackgroundColor(ColorUtils.setAlphaComponent(foregroundColor, 32))
        }
        // File rows use a physical pixel separator; preserve that density here as well.
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun label(res: Int, size: Float) = label(context.getString(res), size)
    private fun label(value: String, size: Float) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(foregroundColor)
    }
    private fun themeColor(attribute: Int, fallback: Int): Int {
        val values = context.obtainStyledAttributes(intArrayOf(attribute))
        return try {
            values.getColor(0, context.getColor(fallback))
        } finally {
            values.recycle()
        }
    }
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
    private fun actionRow() = row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, dp(4), 0) }
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun ripple(color: Int = Color.TRANSPARENT) = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 35)), rounded(color, 0), rounded(Color.WHITE, 0))
    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).roundToInt()
    private fun buttonRole(view: View) = ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    })

    private class Loaded(val storage: List<ExplorerStorageEntry>?, val missingFavorites: Set<String>)

    private companion object {
        const val MENU_RENAME = 1
        const val MENU_MOVE_UP = 2
        const val MENU_REMOVE = 3
        const val MENU_ADD_FAVORITE = 4
        const val DIMMED_ALPHA = 0.45f
        const val ROOT_PROBE_TIMEOUT_MILLIS = 3000L

        // Paths in other apps' Android/data or Android/obb cannot be checked with standard access on Android 11 and
        // later: an unreadable one is not taken as missing.
        // zh-CN: Android 11 及以上无法以标准访问检查其他应用的 Android/data 或 Android/obb 下的路径: 读不到不视为不存在.
        fun pathExists(path: String): Boolean = File(path).exists() ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && ExplorerStorageCatalog.isAndroidRestrictedPath(path)
    }
}
