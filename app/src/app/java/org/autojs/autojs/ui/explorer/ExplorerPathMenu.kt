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
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.functions.BiFunction
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.explorer.ExplorerNavigationLayout.Button as NavigationButton
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Action
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Outcome
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Page
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.Layout
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.MoreRow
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
 * from [ExplorerPathMenuSections] (docs/explorer/ROADMAP.md D5 / D6 / D9 / D19, T13 / T22); this class renders them
 * and keeps the disk off the main thread: storage volumes, the favorites that no longer exist and the pruning of the
 * recent items are read on an IO thread after the panel shows, and the panel is rendered again with the results.
 *
 * The panel outlives the dialogs it opens (D14 / D16, T19, [ExplorerPathMenuPage]): actions that change the current
 * path close it, actions that open a dialog or the settings page keep it, and it renders again when its window gets the
 * focus back, so that it shows the new state with "More", the scroll position and the page as they were. The favorites
 * and the recent items open as second-level pages inside the same panel ([ExplorerShortcutPageView], D17).
 *
 * zh-CN: 锚在路径行下方的限宽可滚动面板, 文件对话框中同样可用. 区段由 [ExplorerPathMenuSections] 给出 (ROADMAP D5 / D6 / D9 /
 * D19, T13 / T22), 本类负责渲染, 并且不在主线程读磁盘: 存储卷, 已不存在的收藏以及最近访问的剔除在面板显示后于 IO 线程读取, 完成后
 * 重新渲染.
 *
 * 面板在其打开的对话框之后仍然保留 (D14 / D16, T19, [ExplorerPathMenuPage]): 改变当前路径的操作收起面板, 打开对话框或设置页的操作
 * 保留面板, 面板窗口重新获得焦点时重新渲染, 以显示新的状态, 同时 "更多" 的展开, 滚动位置与所在页保持不变. 收藏夹与最近访问作为
 * 同一面板内的二级页打开 ([ExplorerShortcutPageView], D17).
 */
internal class ExplorerPathMenu(
    private val explorer: ExplorerView,
    private val anchor: View,
    private val trigger: View,
) : ExplorerShortcutPageView.Host {
    private val context: Context get() = anchor.context
    private var popup: PopupWindow? = null
    private var root: FrameLayout? = null
    private var body: LinearLayout? = null
    private var scroll: ScrollView? = null
    private var shortcutPage: ExplorerShortcutPageView? = null
    private val state = ExplorerPathMenuPage()
    private var dismissOutcome = Outcome.DISMISS
    private var lostFocus = false
    private var panelWidth = 0
    private var panelMaxHeight = 0
    private var loadRequest: Disposable? = null
    private var backupsRequest: Disposable? = null
    private var storageEntries: List<ExplorerStorageEntry>? = null
    private var storageFailed = false
    private var backupsAvailable: Boolean? = null

    override var missingFavorites: Set<String> = emptySet()
        private set

    override val foregroundColor get() = themeColor(android.R.attr.textColorPrimary, R.color.text_color_primary)
    override val secondaryColor get() = themeColor(android.R.attr.textColorSecondary, R.color.text_color_primary_alpha_70)
    override val categoryColor get() = context.getColor(R.color.explorer_category_operation_button)
    private val surface get() = context.getColor(R.color.item_background_dark)
    override val accentColor: Int
        get() {
            val theme = ThemeColorManager.colorPrimary
            return if (ColorUtils.calculateContrast(theme, surface) >= 3.0) theme
            else ColorUtils.blendARGB(theme, foregroundColor, 0.6f)
        }

    val isShowing: Boolean get() = popup?.isShowing == true

    fun toggle() {
        if (isShowing) dismiss() else show()
    }

    fun dismiss() = dismiss(Outcome.DISMISS)

    private fun dismiss(outcome: Outcome) {
        dismissOutcome = outcome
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

    /**
     * Runs [block] with the effect of [action] on the panel (T19): closed first, kept, or closed now to open again in the
     * same state after an input dialog ([resume]).
     * zh-CN: 以 [action] 对面板的影响执行 [block] (T19): 先收起, 保留, 或现在收起并在输入对话框之后按原状态重新打开 ([resume]).
     */
    override fun run(action: Action, block: () -> Unit) {
        when (state.outcomeOf(action)) {
            Outcome.KEEP -> block()
            Outcome.DISMISS -> {
                dismiss()
                block()
            }
            Outcome.SUSPEND -> {
                saveScroll()
                dismiss(Outcome.SUSPEND)
                block()
            }
        }
    }

    /**
     * Opens the panel again in the state it was closed in for an input dialog; nothing when it was not.
     * zh-CN: 按为输入对话框收起时的状态重新打开面板; 并非如此收起时不做任何事.
     */
    fun resume() {
        if (state.isSuspended && !isShowing) show()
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
        state.resume()
        panelWidth = width
        panelMaxHeight = availableHeight
        storageEntries = null
        storageFailed = false
        missingFavorites = emptySet()
        backupsAvailable = null
        lostFocus = false

        // The path row already identifies the current location. Keep the popup a compact
        // continuation of the file list, without repeating its path or adding a large header.
        val container = FrameLayout(context).apply {
            id = R.id.explorer_menu_panel
            clipToOutline = true
            background = rounded(surface, 4)
        }
        root = container
        val content = column().apply { setPadding(0, dp(4), 0, dp(4)) }
        body = content
        val scrollView = ScrollView(context).apply {
            id = R.id.explorer_menu_home_page
            isFillViewport = false
            addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        scroll = scrollView
        container.addView(scrollView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        render()
        showPage(state.page)
        container.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(availableHeight, View.MeasureSpec.AT_MOST))
        val panel = PopupWindow(container, width, container.measuredHeight.coerceAtMost(availableHeight), true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(rounded(surface, 4))
            elevation = dp(3).toFloat()
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            setOnDismissListener {
                val outcome = dismissOutcome
                dismissOutcome = Outcome.DISMISS
                if (outcome == Outcome.SUSPEND) saveScroll()
                state.onDismissed(outcome)
                disposeRequests()
                container.viewTreeObserver.takeIf { it.isAlive }?.removeOnWindowFocusChangeListener(focusListener)
                popup = null
                root = null
                body = null
                scroll = null
                shortcutPage = null
                trigger.isSelected = false
                trigger.requestFocus()
            }
        }
        popup = panel
        trigger.isSelected = true
        container.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        panel.showAtLocation(anchor, Gravity.TOP or Gravity.LEFT, placement.x, window[1] + anchor.height + dp(2))
        restoreScroll()
        container.pivotY = 0f
        container.alpha = 0f
        container.translationY = -dp(8).toFloat()
        container.scaleY = 0.97f
        container.animate().alpha(1f).translationY(0f).scaleY(1f).setDuration(160).setInterpolator(DecelerateInterpolator()).start()
        load(panel)
        if (MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.get()) loadBackupsAvailability()
    }

    // A dialog, a menu or another screen opened from the panel takes the focus; when it comes back, the panel shows what
    // changed meanwhile (access method, extensions, columns, working directory, settings, favorites) as it was (T19).
    // zh-CN: 从面板打开的对话框, 菜单或其他界面会取走焦点; 焦点回来时, 面板按原样显示期间发生的变化 (访问方式, 扩展名, 列数,
    // 工作目录, 设置, 收藏) (T19).
    private val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        if (!hasFocus) {
            lostFocus = true
        } else if (lostFocus && isShowing) {
            lostFocus = false
            refresh()
            shortcutPage?.reload()
        }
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
                shortcutPage?.reload()
            }, {
                if (popup !== panel) return@subscribe
                storageFailed = true
                refresh()
            })
    }

    /**
     * Renders the home page again from the stored lists, keeping its scroll position, and resizes the panel.
     * zh-CN: 按存储的列表重新渲染主页并保持其滚动位置, 然后调整面板大小.
     */
    private fun refresh() {
        if (!isShowing) return
        val scrollView = scroll
        val y = scrollView?.scrollY ?: 0
        render()
        resize()
        scrollView?.post { if (scroll === scrollView && state.page == Page.HOME) scrollView.scrollTo(0, y) }
    }

    override fun contentChanged() = resize()

    override fun back() {
        saveScroll()
        if (!state.back()) return
        showPage(Page.HOME)
        resize()
        restoreScroll()
    }

    private fun openPage(page: Page) {
        saveScroll()
        if (!state.open(page)) return
        showPage(page)
        resize()
    }

    /** Shows [page] in the panel. zh-CN: 在面板中显示 [page]. */
    private fun showPage(page: Page) {
        val container = root ?: return
        shortcutPage?.let(container::removeView)
        shortcutPage = null
        scroll?.isVisible = page == Page.HOME
        if (page != Page.HOME) {
            val view = ExplorerShortcutPageView(context, explorer, page, this)
            container.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            shortcutPage = view
        }
        ViewCompat.setAccessibilityPaneTitle(
            container,
            context.getString(
                when (page) {
                    Page.HOME -> R.string.text_explorer_path_menu
                    Page.FAVORITES -> R.string.text_explorer_favorites
                    Page.RECENT -> R.string.text_explorer_recent
                },
            ),
        )
    }

    private fun saveScroll() {
        if (state.page == Page.HOME) scroll?.let { state.saveScroll(it.scrollY) } else shortcutPage?.let { state.saveScroll(it.scrollOffset) }
    }

    private fun restoreScroll() {
        val y = state.scrollY
        if (y <= 0) return
        if (state.page == Page.HOME) scroll?.let { view -> view.post { view.scrollTo(0, y) } } else shortcutPage?.restoreScroll(y)
    }

    private fun render() {
        val content = body ?: return
        val page = explorer.currentPageState.page ?: return
        val input = ExplorerPathMenuSections.Input(
            moreExpanded = MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.get(),
            showsColumns = explorer.followsColumnSettings,
        )
        val layout = ExplorerPathMenuSections.resolve(input)
        content.removeAllViews()
        layout.sections.forEach { section ->
            when (section) {
                Section.NAVIGATION -> navigationRows(page).forEach(content::addView)
                Section.STORAGE -> content.addView(storageSection(page))
                Section.ACCESS_MODE -> content.addView(settingRow(R.string.text_explorer_access_mode, explorer.directoryAccessLabel) {
                    run(Action.DIALOG) { explorer.showDirectoryAccessOptions() }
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

    // D19 / T22: two rows of buttons, laid out by ExplorerNavigationLayout; the visible texts are short, TalkBack reads
    // the full names.
    // zh-CN: D19 / T22: 两排按钮, 按 ExplorerNavigationLayout 排列; 可见文字为简称, TalkBack 朗读完整名称.
    private fun navigationRows(page: ExplorerPage): List<View> = ExplorerNavigationLayout.rows.map { row ->
        ExplorerNavigationRowView(context, row).apply {
            setPadding(dp(4), dp(2), dp(4), dp(2))
            row.buttons.forEach { button -> addView(navigationButton(button, row, page)) }
        }
    }

    private fun navigationButton(button: NavigationButton, row: ExplorerNavigationLayout.Row, page: ExplorerPage): View = when (button) {
        NavigationButton.BACK -> navigationButton(
            R.id.explorer_menu_back, row, R.string.text_explorer_nav_back, R.string.text_back, R.drawable.ic_explorer_back,
            explorer.canNavigateBackFromPathMenu(), Action.NAVIGATE,
        ) { explorer.goBackFromPathMenu() }
        NavigationButton.FORWARD -> navigationButton(
            R.id.explorer_menu_forward, row, R.string.text_explorer_nav_forward, R.string.text_explorer_forward, R.drawable.ic_explorer_forward,
            explorer.canGoForward(), Action.NAVIGATE,
        ) { explorer.goForward() }
        NavigationButton.HOME -> navigationButton(
            R.id.explorer_menu_home, row, R.string.text_explorer_nav_home, R.string.text_explorer_home, R.drawable.ic_explorer_home,
            true, Action.NAVIGATE,
        ) { explorer.navigateToPath(WorkingDirectoryUtils.path) }
        NavigationButton.UP -> navigationButton(
            R.id.explorer_menu_up, row, R.string.text_explorer_nav_up, R.string.text_explorer_up, R.drawable.ic_explorer_up,
            explorer.canGoUp(), Action.NAVIGATE,
        ) { explorer.goUp() }
        NavigationButton.REFRESH -> navigationButton(
            R.id.explorer_menu_refresh, row, R.string.text_explorer_nav_refresh, R.string.text_refresh, R.drawable.ic_explorer_refresh,
            true, Action.NAVIGATE,
        ) { explorer.refreshFromPathMenu() }
        NavigationButton.COPY_PATH -> navigationButton(
            R.id.explorer_menu_copy_path, row, R.string.text_explorer_nav_copy_path, R.string.text_copy_path, R.drawable.ic_content_copy_black_24dp,
            page !is ArchiveExplorerPage, Action.COPY_PATH,
        ) {
            ClipboardUtils.setClip(context, page.path)
            ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
        }
        NavigationButton.SET_WORKING_DIRECTORY -> navigationButton(
            R.id.explorer_menu_set_home, row, R.string.text_explorer_nav_set_working_dir, R.string.text_set_as_working_dir, R.drawable.ic_explorer_set_home,
            explorer.canSetCurrentAsWorkingDirectory(), Action.DIALOG,
        ) { ScriptOperations(context, explorer, page).setAsWorkingDir(page.toScriptFile()) }
        // multi-column D5 / P7.1: "Remove from favorites" once added, disabled where the page cannot be added (the
        // working directory, a page inside an archive, a privileged page); the panel stays and shows the new state.
        // zh-CN: multi-column D5 / P7.1: 已收藏时为 "取消收藏", 不可收藏的页面 (工作目录, 压缩包内, 特权页面) 禁用; 面板保持打开并
        // 显示新的状态.
        NavigationButton.ADD_FAVORITE -> ExplorerFavoriteToggle.actionFor(page).let { favoriteAction ->
            navigationButton(
                R.id.explorer_menu_add_favorite, row, ExplorerFavoriteToggle.navigationLabelOf(favoriteAction),
                ExplorerFavoriteToggle.descriptionOf(favoriteAction), ExplorerFavoriteToggle.iconOf(favoriteAction),
                favoriteAction != ExplorerPathMenuSections.FavoriteAction.UNAVAILABLE, Action.IN_PANEL,
            ) { if (ExplorerFavoriteToggle.toggle(explorer, page)) refresh() }
        }
        NavigationButton.FAVORITES -> navigationButton(
            R.id.explorer_menu_favorites, row, R.string.text_explorer_favorites, R.string.text_explorer_favorites, R.drawable.ic_explorer_favorite,
            true, Action.IN_PANEL,
        ) { openPage(Page.FAVORITES) }
        NavigationButton.RECENT -> navigationButton(
            R.id.explorer_menu_recent, row, R.string.text_explorer_recent, R.string.text_explorer_recent, R.drawable.ic_explorer_recent,
            true, Action.IN_PANEL,
        ) { openPage(Page.RECENT) }
    }

    /**
     * A button of [row]: a fixed 24dp icon over a text area of the row's lines whose text starts at the top (D19).
     * zh-CN: [row] 的一个按钮: 固定 24dp 的图标, 下方为该排行数的文字区, 文字从顶部排起 (D19).
     */
    private fun navigationButton(
        id: Int, row: ExplorerNavigationLayout.Row, text: Int, description: Int, icon: Int,
        enabled: Boolean, action: Action, block: () -> Unit,
    ): View = column().apply {
        this.id = id
        gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
        minimumHeight = dp(48)
        setPadding(dp(4), dp(6), dp(4), dp(6))
        background = ripple()
        contentDescription = context.getString(description)
        isEnabled = enabled
        alpha = if (enabled) 1f else DISABLED_ALPHA
        isFocusable = true
        setOnClickListener { run(action, block) }
        buttonRole(this)
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(categoryColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(ExplorerNavigationLayout.ICON_DP), dp(ExplorerNavigationLayout.ICON_DP)))
        addView(label(text, 12f).apply {
            this.id = R.id.explorer_menu_button_text
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            includeFontPadding = false
            if (row.lines == 1) isSingleLine = true else setLines(row.lines)
            // multi-column P7.1: two lines of about the same length ("Set as / working dir"), not a full first line and a
            // lone word or character on the second, now that the second row holds five buttons.
            // zh-CN: multi-column P7.1: 第二排有 5 个按钮后, 两行长度大致相同 ("设为工 / 作目录"), 而不是第一行排满, 第二行只剩
            // 一个词或一个字.
            breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // WRAP_CONTENT, not MATCH_PARENT: a vertical LinearLayout measured AT_MOST (the buttons of the second row)
            // leaves MATCH_PARENT children out of its own width, which made those buttons as narrow as their icons.
            // zh-CN: 用 WRAP_CONTENT 而非 MATCH_PARENT: 按 AT_MOST 测量的竖向 LinearLayout (第二排按钮) 计算自身宽度时不计
            // MATCH_PARENT 子视图, 会使这些按钮只有图标那么窄.
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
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
        thumbTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(accentColor, secondaryColor))
        trackTintList = ColorStateList(arrayOf(checked, intArrayOf()), intArrayOf(ColorUtils.setAlphaComponent(accentColor, 90), ColorUtils.setAlphaComponent(secondaryColor, 55)))
        setOnCheckedChangeListener { _, checkedValue ->
            run(Action.IN_PANEL) {
                ExplorerKeys.HIDDEN_FILES.set(context.getString(if (checkedValue) R.string.key_hidden_files_show else R.string.key_hidden_files_not_show))
                explorer.refreshFromPathMenu()
                explorer.notifyDisplaySettingsChanged()
            }
        }
    }

    private fun extensionRow() = settingRow(R.string.text_file_extensions_title, extensionSummary()) {
        run(Action.DIALOG) { showExtensions() }
    }.apply {
        id = R.id.explorer_menu_extensions
        contentDescription = "${context.getString(R.string.text_file_extensions_title)}, ${context.resources.getStringArray(R.array.values_file_extensions)[extensionIndex()]}"
    }

    // D13 / docs/multi-column/ROADMAP.md T7: "Multi-column" of the file list (the mode and its numbers for portrait and
    // landscape), only in the host that follows the column settings.
    // zh-CN: D13 / docs/multi-column/ROADMAP.md T7: 文件列表的 "多栏显示" (模式及其竖屏 / 横屏数字), 仅在读取列数设置的宿主中显示.
    private fun columnsRow(): LinearLayout {
        val summary = ExplorerColumnsDialog.summary(context, explorer.columnSettings, explorer.columnCounts())
        return settingRow(R.string.text_multi_column, summary) {
            run(Action.DIALOG) { ExplorerColumnsDialog.show(explorer) }
        }.apply {
            id = R.id.explorer_menu_columns
            contentDescription = "${context.getString(R.string.text_multi_column)}, $summary"
        }
    }

    // D6: "More" keeps the rarely used rows, collapsed by default and remembered (T9); expanding it scrolls to the end
    // so that its rows are in view (D14).
    // zh-CN: D6: "更多" 收纳不常用的行, 默认收起并记住展开状态 (T9); 展开后滚动到末尾, 让展开的行可见 (D14).
    private fun moreSection(page: ExplorerPage, layout: Layout) = column().apply {
        val expanded = layout.moreRows.isNotEmpty()
        addView(row().apply {
            id = R.id.explorer_menu_more
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ripple()
            isFocusable = true
            setOnClickListener { run(Action.IN_PANEL) { toggleMore(!expanded) } }
            buttonRole(this)
            addView(label(R.string.text_explorer_more, 14f), weighted())
            addView(ImageView(context).apply {
                // The chevron is auto-mirrored; in RTL the mirrored arrow points left, and the same rotation would turn
                // it up when collapsed. Up and down do not depend on the direction, so the arrow is drawn left to right.
                // zh-CN: 箭头图标会自动镜像; RTL 下镜像后指向左, 同样的旋转在收起时会指向上. 上下与方向无关, 所以按从左到右绘制.
                layoutDirection = View.LAYOUT_DIRECTION_LTR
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
                        run(Action.SETTINGS) { PreferencesActivity.launch(context, PreferencesActivity.Category.FILE_MANAGER) }
                    }.apply { id = R.id.explorer_menu_file_manager_settings })
                }
            }
        }
    }

    private fun toggleMore(expand: Boolean) {
        MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED.set(expand)
        val scrollView = scroll ?: return
        val content = body ?: return
        val y = scrollView.scrollY
        render()
        resize()
        when (state.scrollAfterMore(expand)) {
            ExplorerPathMenuPage.Scroll.END -> content.doOnNextLayout {
                scrollView.post { if (scroll === scrollView) scrollView.smoothScrollTo(0, content.height) }
            }
            ExplorerPathMenuPage.Scroll.KEEP -> scrollView.post { if (scroll === scrollView) scrollView.scrollTo(0, y) }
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
            run(Action.NAVIGATE) { explorer.navigateToPath(File(EnvironmentUtils.externalStorageDirectory, "Android/$directory").path) }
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
                run(Action.DIALOG) {
                    PrivilegedBackupUi.show(explorer, directory = page.path.takeUnless { page is ArchiveExplorerPage }, mode = explorer.privilegedAccessMode)
                }
            }
            buttonRole(this)
            val texts = column()
            texts.addView(label(R.string.text_privileged_backups, 14f))
            texts.addView(label(summary, 11f).apply { setTextColor(secondaryColor) })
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
        val container = root ?: return
        container.measure(View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(panelMaxHeight, View.MeasureSpec.AT_MOST))
        panel.update(panelWidth, container.measuredHeight.coerceAtMost(panelMaxHeight))
    }

    private fun storageRow(entry: ExplorerStorageEntry, selected: Boolean): View {
        val line = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = ripple(if (selected) context.getColor(R.color.window_background_selected) else Color.TRANSPARENT)
            isSelected = selected
            isFocusable = true
            setOnClickListener { run(Action.NAVIGATE) { explorer.navigateToPath(entry.path) } }
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            buttonRole(this)
        }
        line.addView(ImageView(context).apply {
            setImageResource(if (entry.kind == ExplorerStorageKind.REMOVABLE) R.drawable.ic_explorer_sd_card else R.drawable.ic_explorer_storage)
            imageTintList = ColorStateList.valueOf(if (selected) accentColor else categoryColor)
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
            setTextColor(accentColor)
            setPadding(dp(8), 0, 0, 0)
        })
        content.addView(title)
        if (usage != null) {
            content.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = usage.usedPercent
                progressTintList = ColorStateList.valueOf(accentColor)
                progressBackgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(secondaryColor, 35))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1, dp(3)).apply { topMargin = dp(3); bottomMargin = dp(3) })
        }
        content.addView(label(if (usage == null) context.getString(R.string.text_explorer_storage_unavailable) else context.getString(
            R.string.text_explorer_storage_usage,
            Formatter.formatFileSize(context, usage.usedBytes),
            Formatter.formatFileSize(context, usage.availableBytes),
        ), 11f).apply { setTextColor(secondaryColor) })
        line.addView(content, weighted())
        line.contentDescription = listOf(entry.title, entry.path, (content.getChildAt(content.childCount - 1) as TextView).text).joinToString(", ")
        return line
    }

    // The choice applies at once; the panel stays and shows the new summary when the dialog closes (T19).
    // zh-CN: 选择立即生效; 面板保留, 对话框关闭后显示新的摘要 (T19).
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
                    explorer.notifyDisplaySettingsChanged()
                }
                dialog.dismiss()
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
            setTextColor(secondaryColor)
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
        setTextColor(secondaryColor)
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
    private fun ripple(color: Int = Color.TRANSPARENT) = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accentColor, 35)), rounded(color, 0), rounded(Color.WHITE, 0))
    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).roundToInt()
    private fun buttonRole(view: View) = ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    })

    private class Loaded(val storage: List<ExplorerStorageEntry>?, val missingFavorites: Set<String>)

    private companion object {
        const val DIMMED_ALPHA = 0.45f
        const val DISABLED_ALPHA = 0.32f
        const val ROOT_PROBE_TIMEOUT_MILLIS = 3000L

        // Paths in other apps' Android/data or Android/obb cannot be checked with standard access on Android 11 and
        // later: an unreadable one is not taken as missing.
        // zh-CN: Android 11 及以上无法以标准访问检查其他应用的 Android/data 或 Android/obb 下的路径: 读不到不视为不存在.
        fun pathExists(path: String): Boolean = File(path).exists() ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && ExplorerStorageCatalog.isAndroidRestrictedPath(path)
    }
}
