package org.autojs.autojs.ui.explorer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerFileItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerProvider
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveSessionConnection
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.event.BackCompat
import org.autojs.autojs.util.DialogUtils
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerChangeEvent
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerDirectoryAccessException
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.model.explorer.ExplorerSamplePage
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.model.explorer.PrivilegedExplorerAccess
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.widget.ThemeColorSwipeRefreshLayout
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.explorer.ExplorerProjectToolbar.OnOperateListener
import org.autojs.autojs.ui.viewmodel.ExplorerItemManager
import org.autojs.autojs.ui.widget.BindableViewHolder
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnPinch
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs.ui.widget.PlaceKeepingGridLayoutManager
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.EnvironmentUtils.externalStoragePath
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.showSnack
import org.autojs.autojs.util.WorkingDirectoryAutoCreatePolicy
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs.util.WorkingDirectoryUtils.path
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ExplorerViewBinding
import org.greenrobot.eventbus.Subscribe
import java.io.File
import java.util.Objects
import java.util.concurrent.Callable

private data class ArchiveNavigationState(
    val provider: ArchiveExplorerProvider,
    val previousExplorer: Explorer,
    val previousRootPath: String?,
    val previousPageState: ExplorerView.ExplorerPageState,
    val previousHistory: List<ExplorerView.ExplorerPageState>,
    val previousForwardHistory: List<ExplorerView.ExplorerPageState>,
    val sourceParentSegments: List<ExplorerPathSegment>,
    // What opened the session, for "Reopen archive" of the directory access panel (3-Tally Sheet Q287 (a)).
    // zh-CN: 打开该会话的请求, 供目录访问面板的 "重新打开压缩包" 使用 (3-Tally Sheet Q287 (a)).
    val openRequest: ExplorerArchiveOpenRequest,
)

/**
 * Created by Stardust on Aug 21, 2017.
 * Transformed by SuperMonster003 on Nov 23, 2024.
 * Modified by JetBrains AI Assistant (GPT-5.2) as of Feb 3, 2026.
 * Modified by SuperMonster003 as of Feb 3, 2026.
 */
@SuppressLint("CheckResult", "NonConstantResourceId", "NotifyDataSetChanged")
open class ExplorerView : ThemeColorSwipeRefreshLayout,
    SwipeRefreshLayout.OnRefreshListener,
    PopupMenu.OnMenuItemClickListener {

    private var binding: ExplorerViewBinding? = null

    @JvmField
    internal var isProjectRecognitionEnabled = true

    @JvmField
    var onItemClickListener: OnItemClickListener? = null

    @JvmField
    var selectedItem: ExplorerItem? = null

    @JvmField
    var currentPageState: ExplorerPageState = ExplorerPageState()

    @JvmField
    var explorerItemManager: ExplorerItemManager = ExplorerItemManager(context)

    @JvmField
    var isDirSortMenuShowing = false

    val currentPage: ExplorerPage
        get() = currentPageState.page!!

    val currentDirectory: ScriptFile
        get() = currentPage.toScriptFile()

    private val isInSelectionMode: Boolean
        get() = mSelection.isActive

    var explorerItemListView: RecyclerView? = null
        private set

    private lateinit var mProjectToolbar: ExplorerProjectToolbar

    private var mExplorer: Explorer? = null
    private var mExplorerRootPath: String? = null
    private var mPathMenu: ExplorerPathMenu? = null
    private val mDirectoryAccessUi = ExplorerDirectoryAccessUi(this)
    private val mPrivilegedOperations = PrivilegedExplorerOperationsController(this)
    private var mDirectoryAccessMode: PrivilegedAccessMode? = null
    private var mDirectoryAccessFailed = false
    private var mDirectoryNavigationPending = false
    private var mAccessErrorPanel: ExplorerAccessErrorPolicy.Panel? = null
    private var mAutoCreateAttemptedPath: String? = null
    private var mAutoCreateRequest: Disposable? = null

    /**
     * Whether this view records recent items (docs/explorer/ROADMAP.md T7 / T8, appendix B Q3 (b)): the main file page
     * and the floating script list turn it on and share one list; file choosers and the Tasker and widget script
     * pickers leave it off (the default). The switch "Record recent items" still applies.
     * zh-CN: 此视图是否记录最近访问 (ROADMAP T7 / T8, 附录 B Q3 (b)): 主界面文件页与悬浮窗脚本列表打开, 两者共用同一份列表;
     * 文件选择对话框与 Tasker / 桌面小部件的脚本选择保持关闭 (默认). 开关 "记录最近访问" 仍然生效.
     */
    var recordsRecentItems = false

    /**
     * Whether the path menu lists file favorites and recent files, which open like a click on their row (appendix B
     * Q2 (a)); hosts that pick a file leave it off (the default) and list directories only.
     * zh-CN: 路径菜单是否列出收藏与最近访问中的文件 (点开等同单击文件行, 附录 B Q2 (a)); 选择文件的宿主保持关闭 (默认), 只列出目录.
     */
    var pathMenuListsFiles = false

    /**
     * Whether the file list follows the column settings for portrait and landscape (docs/explorer/ROADMAP.md D13 /
     * T17, appendix B Q15 (a)) and the path menu offers the row "Columns": only the main file page turns it on; file
     * choosers, the floating script list and the Tasker and widget script pickers keep the automatic count (the
     * default). Settings changed elsewhere apply on [reloadColumnSettings].
     * zh-CN: 文件列表是否读取竖屏 / 横屏列数设置, 路径菜单是否提供 "列数" 行 (ROADMAP D13 / T17, 附录 B Q15 (a)): 仅主界面文件页打开;
     * 文件选择对话框, 悬浮窗脚本列表与 Tasker / 桌面小部件的脚本选择保持自动列数 (默认). 在别处修改的设置经 [reloadColumnSettings] 生效.
     */
    var followsColumnSettings = false
        set(value) {
            field = value
            updateColumns()
            updateMultiColumnPinch()
        }

    /**
     * Views of the host that the floating bar of the multi-column settings keeps above while they show: the main file
     * page gives the floating button of the home page (docs/multi-column/ROADMAP.md T9).
     *
     * zh-CN: 宿主中多栏显示浮动条在其显示期间要避让到其上方的视图: 主界面文件页给出主页的悬浮按钮 (docs/multi-column/ROADMAP.md T9).
     */
    var multiColumnObstacles: () -> List<View?> = { emptyList() }

    /**
     * The page holding this list among its panes (docs/multi-column/ROADMAP.md P5.1, T11): when set, the orientation,
     * the column setting and the pinch with its floating bar come from it and this view keeps none of its own; the
     * column count is still worked out from the width of this view. The main file page sets it on every pane; other
     * hosts leave it null and lay the list out by themselves.
     *
     * zh-CN: 在多栏页面中持有此列表的容器 (docs/multi-column/ROADMAP.md P5.1, T11): 设置后横竖判定, 列数设置, 缩放及浮动条都由它提供,
     * 此视图不再自建; 列数仍按此视图自身的宽度计算. 主界面文件页为每一栏设置; 其他宿主保持 null, 自行排列列表.
     */
    internal var columnHost: ExplorerColumnHost? = null
        set(value) {
            if (field === value) return
            field = value
            mMultiColumnPinch?.detach()
            mMultiColumnPinch = null
            mPreviewColumnSetting = null
            updateColumns()
            updateMultiColumnPinch()
        }

    /**
     * The index of this view among the panes of its page, 0 for the first or the only one (P5.1): the slot its state is
     * stored in ([ExplorerViewStateStore]); only pane 0 reports the privileged operations interrupted in an earlier run.
     *
     * zh-CN: 此视图在所在页面各栏中的序号, 第 1 栏或唯一一栏为 0 (P5.1): 决定状态存储在哪一格 ([ExplorerViewStateStore]);
     * 只有第 1 栏报告上次运行中被中断的特权操作.
     */
    internal var paneIndex = 0
        set(value) {
            field = value
            mPrivilegedOperations.reportsInterruptedOperations = value == 0
        }

    // The pinch of the list and its floating bar, on the main file page only (docs/multi-column/ROADMAP.md P3.2), and the
    // column setting a pinch or the bar lays the list out with before it is stored.
    // zh-CN: 列表的双指缩放及其浮动条, 仅主界面文件页 (docs/multi-column/ROADMAP.md P3.2); 以及缩放或浮动条在写入之前用来排列列表的列数设置.
    private var mMultiColumnPinch: MultiColumnPinch? = null
    private var mPreviewColumnSetting: Int? = null
    private var mSelectionToolbarShown = false

    /**
     * The pinch of the list and its floating bar, the one of the [columnHost] when there is one; tests read it.
     * zh-CN: 列表的双指缩放及其浮动条, 有 [columnHost] 时为它的; 供测试读取.
     */
    internal val multiColumnPinchForTest: MultiColumnPinch?
        get() = columnHost?.let { host -> host.pinch().takeIf { followsColumnSettings } } ?: mMultiColumnPinch

    // "Go to file location" (D17 / T21): the entry to scroll to and highlight once its parent directory is listed.
    // zh-CN: "跳转到文件位置" (D17 / T21): 父目录列出后要滚动到并高亮的条目.
    private var mPendingLocate: String? = null
    private val mItemHighlighter = ExplorerItemHighlighter()

    // The directory recorded last, so that refreshing the same page writes nothing (T8).
    // zh-CN: 上一次记录的目录, 原地刷新同一页面时不再写入 (T8).
    private var mLastRecordedDirectory: String? = null

    /** The error panel asks for storage access (D2); regaining focus with the access granted reloads the page. */
    internal val isAwaitingStoragePermission: Boolean
        get() = mAccessErrorPanel?.state == ExplorerAccessErrorPolicy.State.PERMISSION_REQUIRED

    val privilegedAccessMode: PrivilegedAccessMode?
        get() = mDirectoryAccessMode

    fun configurePrivilegedAccess(mode: PrivilegedAccessMode?) = setDirectoryAccessMode(mode)

    internal fun openPrivilegedFile(item: ExplorerItem) = mPrivilegedOperations.open(item)
    internal fun showPrivilegedFileMenu(anchor: View, item: ExplorerItem) = mPrivilegedOperations.showMenu(anchor, item)
    internal fun clearPrivilegedSelection() = clearSelection()

    internal val directoryAccessLabel: String
        get() = context.getString(when (mDirectoryAccessMode) {
            PrivilegedAccessMode.ROOT -> R.string.text_explorer_access_root
            PrivilegedAccessMode.SHIZUKU -> R.string.text_explorer_access_shizuku
            null -> R.string.text_explorer_access_normal
        })

    private val directoryOperationsBlocked: Boolean
        get() = mArchiveNavigationState != null || currentPageState.page is PrivilegedExplorerItem ||
            mDirectoryAccessFailed || mDirectoryNavigationPending

    /**
     * Whether creating and importing in the current directory is blocked (an archive, a privileged page, a failed or
     * pending load); the main file page hides its floating button for the active pane meanwhile.
     * zh-CN: 当前目录是否不能新建与导入 (压缩包, 特权页面, 加载失败或进行中); 主界面文件页据此为活动栏隐藏悬浮按钮.
     */
    internal val isDirectoryOperationsBlocked: Boolean
        get() = directoryOperationsBlocked

    /**
     * The directory this view stands in for a pane opened next to it (P5.1): the directory holding the archive while
     * browsing one, null on a privileged page or with privileged access.
     * zh-CN: 在其旁边新开一栏时所取的目录 (P5.1): 浏览压缩包时为压缩包所在目录; 特权页面或特权访问时为 null.
     */
    internal val persistentDirectoryPath: String?
        get() {
            if (mDirectoryAccessMode != null) return null
            val page = (mArchiveNavigationState?.previousPageState ?: currentPageState).page ?: return null
            return page.path.takeUnless { page is PrivilegedExplorerItem || it.isEmpty() }
        }

    /**
     * Opens [directory] as on a cold start of the page, with the storage root as its root (P5.1).
     * zh-CN: 像页面冷启动一样打开 [directory], 以存储根目录为根 (P5.1).
     */
    internal fun openDirectory(directory: String) = setExplorer(externalStoragePath, directory)

    private val mExplorerAdapter = ExplorerAdapter(
        itemManager = { explorerItemManager },
        pageState = { currentPageState },
        viewHolderFactory = { inflater, parent, viewType ->
            onCreateViewHolder(inflater, parent, viewType)
        },
    )
    private var mFilter: ((ExplorerItem) -> Boolean)? = null
    private val mSelection = ExplorerSelectionController(::isItemSelectable)
    private lateinit var mSelectionToolbar: ExplorerSelectionToolbarController

    private var mOnItemOperateListener: OnItemOperateListener? = null
    private var mOnSelectionToolbarStateChangeListener: OnSelectionToolbarStateChangeListener? = null
    private val mPluginActions by lazy(LazyThreadSafetyMode.NONE) {
        ExplorerPluginActionController { provider, surface, entryPoint, item, action ->
            mArchiveCoordinator.openArchive(provider, surface, entryPoint, item, action)
        }
    }
    private val mBuiltInActions by lazy(LazyThreadSafetyMode.NONE) {
        ExplorerBuiltInActionHandler(object : ExplorerBuiltInActionHost {
            override val context: Context
                get() = this@ExplorerView.context
            override val explorerView: ExplorerView
                get() = this@ExplorerView
            override val currentPage: ExplorerPage
                get() = this@ExplorerView.currentPage
            override val selectedItem: ExplorerItem?
                get() = this@ExplorerView.selectedItem

            override fun showError(error: Throwable, titleRes: Int) {
                showErrorDialog(error, titleRes)
            }

            override fun notifyItemOperated() {
                this@ExplorerView.notifyItemOperated()
            }

            override fun hideHostDialog() {
                mRequestHostDialogHide?.run()
            }

            override fun resetSucceeded() {
                this@ExplorerView.resetSucceeded()
            }

            override fun resetFailed() {
                this@ExplorerView.resetFailed()
            }
        })
    }
    private var mArchiveNavigationState: ArchiveNavigationState? = null
    private val mArchiveCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        ExplorerArchiveCoordinator(
            object : ExplorerArchiveCoordinatorHost {
                override val archiveContext: Context
                    get() = context

                override val archiveLifecycleOwner
                    get() = findViewTreeLifecycleOwner()

                override fun setArchiveBusy(busy: Boolean) {
                    isRefreshing = busy
                }

                override fun postArchiveUi(action: () -> Unit) {
                    post { action() }
                }

                override fun onArchiveOpened(connection: ExplorerArchiveSessionConnection, request: ExplorerArchiveOpenRequest) {
                    enterArchiveNavigation(connection, request)
                }

                override fun isArchiveProviderActive(provider: ArchiveExplorerProvider): Boolean {
                    return mArchiveNavigationState?.provider === provider
                }

                override fun cancelExplorerRefresh() {
                    mRefreshDisposable?.dispose()
                    mRefreshDisposable = null
                }

                override fun applyArchiveReindex(result: ExplorerArchiveReindexResult) {
                    applyArchiveReindexResult(result)
                }

                override fun refreshArchivePage() {
                    refreshCurrentPage()
                }

                override fun openMaterializedArchiveEntry(
                    file: File,
                    displayName: String,
                    action: ExplorerPrimaryAction?,
                ) {
                    openMaterializedArchiveEntryResult(file, displayName, action)
                }

                override fun onArchiveWorkflowStateChanged() {
                    updateArchiveWorkflowState()
                }
            },
        )
    }
    private val mExplorerItemViewHost = object : ExplorerItemViewHost {
        override val context: Context
            get() = this@ExplorerView.context

        override val explorerView: ExplorerView
            get() = this@ExplorerView

        override val actionIconTint: ColorStateList
            get() = mActionIconTint

        override val isInSelectionMode: Boolean
            get() = this@ExplorerView.isInSelectionMode

        override val pluginActionProvider: ExplorerPluginActionProvider?
            get() = mPluginActions.provider

        override val pluginActionSurface: ExplorerSurface
            get() = mPluginActions.surface

        override fun selectItem(item: ExplorerItem) {
            selectedItem = item
        }

        override fun enterSelectionMode(item: ExplorerItem): Boolean {
            return this@ExplorerView.enterSelectionMode(item)
        }

        override fun blockListScrollUntilTouchRelease() {
            this@ExplorerView.blockListScrollUntilTouchRelease()
        }

        override fun toggleItemSelection(item: ExplorerItem) {
            this@ExplorerView.toggleItemSelection(item)
        }

        override fun isItemSelected(item: ExplorerItem): Boolean {
            return this@ExplorerView.isItemSelected(item)
        }

        override fun selectPluginAction(
            item: ExplorerItem,
            actions: List<ResolvedExplorerAction>,
        ): ResolvedExplorerAction? = this@ExplorerView.selectPluginAction(item, actions)

        override fun openArchiveEntry(item: ArchiveExplorerFileItem, action: ExplorerPrimaryAction?) {
            this@ExplorerView.openArchiveEntry(item, action)
        }

        override fun notifyItemOperated(item: ExplorerItem) {
            selectedItem = item
            this@ExplorerView.notifyItemOperated()
        }

        override fun launchOfficialMediaOrShowGuidance(
            entryPoint: ExplorerActionEntryPoint,
            item: ExplorerItem,
            preResolvedAction: ResolvedExplorerAction?,
        ): Boolean = this@ExplorerView.launchOfficialMediaOrShowGuidance(
            entryPoint,
            item,
            preResolvedAction,
        )

        override fun launchDocumentPreviewerOrShowGuidance(
            entryPoint: ExplorerActionEntryPoint,
            item: ExplorerItem,
            preResolvedAction: ResolvedExplorerAction?,
        ): Boolean = this@ExplorerView.launchDocumentPreviewerOrShowGuidance(
            entryPoint,
            item,
            preResolvedAction,
        )

        override fun resolvePluginAction(
            entryPoint: ExplorerActionEntryPoint,
            item: ExplorerItem,
        ): ResolvedExplorerAction? = this@ExplorerView.resolvePluginAction(entryPoint, item)

        override fun launchPluginAction(
            entryPoint: ExplorerActionEntryPoint,
            pluginAction: ResolvedExplorerAction,
            item: ExplorerItem,
        ): Boolean = this@ExplorerView.launchPluginAction(entryPoint, pluginAction, item)

        override fun dispatchHostItemClick(itemView: View, item: ExplorerItem) {
            selectedItem = item
            onItemClickListener?.let { listener ->
                listener.onItemClick(itemView, item)
                this@ExplorerView.notifyItemOperated()
            }
        }

        override fun hideHostDialog() {
            mRequestHostDialogHide?.run()
        }

        override fun showHostDialog() {
            mRequestHostDialogShow?.run()
        }

        override fun onBuiltInMenuItem(item: MenuItem): Boolean {
            return this@ExplorerView.onMenuItemClick(item)
        }

        override fun dispatchPluginAction(
            context: Context,
            surface: ExplorerSurface,
            entryPoint: ExplorerActionEntryPoint,
            items: List<ExplorerItem>,
            action: ResolvedExplorerAction,
        ): Result<Unit> = this@ExplorerView.dispatchPluginAction(
            context,
            surface,
            entryPoint,
            items,
            action,
        )
    }
    private val mExplorerPageViewHost = object : ExplorerPageViewHost {
        override val context: Context
            get() = this@ExplorerView.context

        override val explorerView: ExplorerView
            get() = this@ExplorerView

        override val actionIconTint: ColorStateList
            get() = mActionIconTint

        override val isInSelectionMode: Boolean
            get() = this@ExplorerView.isInSelectionMode

        override val isProjectRecognitionEnabled: Boolean
            get() = this@ExplorerView.isProjectRecognitionEnabled

        override val isProjectEditable: Boolean
            get() = !mProjectRunnableOnly

        override val pluginActionProvider: ExplorerPluginActionProvider?
            get() = mPluginActions.provider

        override val pluginActionSurface: ExplorerSurface
            get() = mPluginActions.surface

        override val currentPage: ExplorerPage
            get() = this@ExplorerView.currentPage

        override fun selectItem(item: ExplorerItem) {
            selectedItem = item
        }

        override fun enterSelectionMode(item: ExplorerItem): Boolean {
            return this@ExplorerView.enterSelectionMode(item)
        }

        override fun blockListScrollUntilTouchRelease() {
            this@ExplorerView.blockListScrollUntilTouchRelease()
        }

        override fun isItemSelected(item: ExplorerItem): Boolean {
            return this@ExplorerView.isItemSelected(item)
        }

        override fun toggleItemSelection(item: ExplorerItem) {
            this@ExplorerView.toggleItemSelection(item)
        }

        override fun enterDirectChildPage(page: ExplorerPage) {
            this@ExplorerView.enterDirectChildPage(page)
        }

        override fun dispatchPluginAction(
            context: Context,
            surface: ExplorerSurface,
            entryPoint: ExplorerActionEntryPoint,
            items: List<ExplorerItem>,
            action: ResolvedExplorerAction,
        ): Result<Unit> = this@ExplorerView.dispatchPluginAction(
            context,
            surface,
            entryPoint,
            items,
            action,
        )

        override fun notifyItemOperated(item: ExplorerItem) {
            selectedItem = item
            this@ExplorerView.notifyItemOperated()
        }

        override fun hideHostDialog() {
            mRequestHostDialogHide?.run()
        }

        override fun showErrorDialog(error: Throwable, titleRes: Int) {
            this@ExplorerView.showErrorDialog(error, titleRes)
        }

        override fun resetSucceeded() {
            this@ExplorerView.resetSucceeded()
        }

        override fun resetFailed() {
            this@ExplorerView.resetFailed()
        }

        override fun onBuiltInMenuItem(item: MenuItem): Boolean {
            return this@ExplorerView.onMenuItemClick(item)
        }
    }
    private val mExplorerCategoryViewHost = object : ExplorerCategoryViewHost {
        override val context: Context
            get() = this@ExplorerView.context

        override val chevronIconTint: ColorStateList
            get() = mChevronIconTint

        override val itemManager: ExplorerItemManager
            get() = explorerItemManager

        override val pageState: ExplorerPageState
            get() = currentPageState

        override var isDirSortMenuShowing: Boolean
            get() = this@ExplorerView.isDirSortMenuShowing
            set(value) {
                this@ExplorerView.isDirSortMenuShowing = value
            }

        override fun sort(sortType: Int, isDir: Boolean, isSortedAscending: Boolean) {
            this@ExplorerView.sort(sortType, isDir, isSortedAscending)
        }

        override fun canGoUp(): Boolean = this@ExplorerView.canGoUp()

        override fun goUp() {
            this@ExplorerView.goUp()
        }

        override fun notifyDataSetChanged() {
            this@ExplorerView.notifyDataSetChanged()
        }
    }
    private var mOnArchiveModeStateChangeListener: ((Boolean) -> Unit)? = null

    private val mNavigationHistory = ExplorerNavigationHistory<ExplorerPageState>()
    private var mDirectorySpanSize = 2

    // Columns of the file list, recomputed from the list width (ROADMAP D7 / T10, ExplorerColumnPolicy).
    // zh-CN: 文件列表的列数, 按列表宽度重新计算 (ROADMAP D7 / T10, ExplorerColumnPolicy).
    private var mColumns = 1
    private var mGridLayoutManager: PlaceKeepingGridLayoutManager? = null

    // Keep only one refresh chain running to avoid concurrent updates.
    // zh-CN: 只允许一个刷新链路运行, 避免并发更新导致竞态问题.
    private var mRefreshDisposable: Disposable? = null

    // True after a page navigation or state restore; the next refresh then repopulates fully
    // and anchors the recorded scroll position. In-place refreshes keep the live position.
    // zh-CN: 页面导航或状态恢复后为 true, 下一次刷新全量填充并锚定记录的滚动位置;
    // 原地刷新则保持当前滚动位置不变.
    private var mApplyPageStateScrollOnRefresh = false

    // Metadata fingerprints (path -> lastModified/size mix) captured by the latest refresh,
    // used to diff the next refresh so unchanged rows are not rebound.
    // zh-CN: 最近一次刷新采集的元数据指纹 (path -> lastModified/size 混合值),
    // 用于与下一次刷新做差量比较, 未变化的行不再重新绑定.
    private var mRefreshMetaByPath: Map<String, Long> = emptyMap()

    // Unify action icon tint to match day/night theme, especially for overlay dialogs.
    // zh-CN: 统一操作图标着色以匹配日/夜主题, 尤其用于 overlay 对话框场景.
    private val mActionIconTint by lazy {
        ColorStateList.valueOf(context.getColor(R.color.explorer_file_operation_button))
    }

    private val mChevronIconTint by lazy {
        ColorStateList.valueOf(context.getColor(R.color.explorer_category_operation_button))
    }

    // Request host dialog to hide/show without losing state.
    // zh-CN: 请求宿主对话框隐藏/显示且不丢失状态.
    private var mRequestHostDialogHide: Runnable? = null
    private var mRequestHostDialogShow: Runnable? = null

    constructor(context: Context) : super(context) {
        init(context)
    }

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        init(context)
    }

    // Set hide callback from Java callers (e.g. CircularMenu).
    // zh-CN: 提供给 Java 调用方 (例如 CircularMenu) 设置 hide 回调.
    fun setRequestHostDialogHide(runnable: Runnable?) {
        mRequestHostDialogHide = runnable
    }

    // Set show callback from Java callers (e.g. CircularMenu).
    // zh-CN: 提供给 Java 调用方 (例如 CircularMenu) 设置 show 回调.
    fun setRequestHostDialogShow(runnable: Runnable?) {
        mRequestHostDialogShow = runnable
    }

    private fun init(context: Context) {
        ExplorerViewBinding.inflate(LayoutInflater.from(context), this, true).also { binding ->
            this.binding = binding
            binding.explorerItemList.also {
                this.explorerItemListView = it
                it.adapter = mExplorerAdapter
                it.setHasFixedSize(true)
                it.layoutManager = PlaceKeepingGridLayoutManager(this.context, ExplorerColumnPolicy.spanCount(mColumns)).also { manager ->
                    manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                        // Files take one column, directories the host's span size, categories the whole row.
                        // zh-CN: 文件占一列, 目录占宿主设定的格数, 分类占满整行.
                        override fun getSpanSize(position: Int) = ExplorerColumnPolicy.spanSize(
                            row = mExplorerAdapter.rowAtOrNull(position),
                            columns = mColumns,
                            directorySpanSize = mDirectorySpanSize,
                        )
                    }
                    mGridLayoutManager = manager
                }
            }
            binding.projectToolbar.also {
                mProjectToolbar = it
            }
            binding.explorerPathBar.setOnParentPathClickListener(::navigateToPath)
            binding.explorerPathBar.setOnPathLongClickListener(::copyPathFromPathBar)
            binding.explorerItemList.addItemDecoration(LocateHighlightDecoration())
            mPathMenu = ExplorerPathMenu(this, binding.explorerPathRow, binding.explorerPathMore)
            binding.explorerPathMore.setOnClickListener { mPathMenu?.toggle() }
            binding.explorerAccessNotice.setOnClickListener { showDirectoryAccessOptions() }
            binding.explorerAccessPrimary.setOnClickListener { mAccessErrorPanel?.let { runAccessErrorAction(it.primary) } }
            binding.explorerAccessSecondary.setOnClickListener { mAccessErrorPanel?.let { runAccessErrorAction(it.secondary) } }
            binding.archiveFilenameEncoding.setOnClickListener {
                showArchiveFilenameEncodingDialog()
            }
            binding.archiveCreateDirectory.setOnClickListener {
                showArchiveCreateDirectoryDialog()
            }
            binding.archiveAddEntries.setOnClickListener {
                showArchiveAddEntriesDialog()
            }
            binding.archiveExtractCurrent.setOnClickListener { extractCurrentArchiveFolder() }
            mSelectionToolbar = ExplorerSelectionToolbarController(
                context = context,
                binding = binding,
                recyclerView = binding.explorerItemList,
                isSelectionActive = { isInSelectionMode },
                setRefreshEnabled = { enabled -> isEnabled = enabled },
                onClose = { clearSelection() },
                onShownChanged = { shown ->
                    mSelectionToolbarShown = shown
                    mOnSelectionToolbarStateChangeListener?.onSelectionToolbarStateChanged(shown)
                    (columnHost?.pinch() ?: mMultiColumnPinch)?.updatePosition()
                    columnHost?.onSelectionToolbarChanged(this)
                },
            )
            // The snackbars of this pane stay above the selection toolbar of the page while it shows
            // (docs/multi-column/ROADMAP.md P9.1, T63). zh-CN: 本栏的 snackbar 在页面的多选工具栏显示期间位于其上方
            // (docs/multi-column/ROADMAP.md P9.1, T63).
            ViewUtils.setSnackbarAnchor(this) { snackbarAnchor() }
        }
        restoreSortConfig()
        setOnRefreshListener(this)
    }

    fun setOnSelectionToolbarStateChangeListener(listener: OnSelectionToolbarStateChangeListener?) {
        mOnSelectionToolbarStateChangeListener = listener
    }

    fun excludeListPaddingFromBottomNavigationBar(
        extraPaddingBottomDp: Float = 0F,
        clipToPadding: Boolean = false,
    ) {
        mSelectionToolbar.configureListBottomPadding(extraPaddingBottomDp, clipToPadding)
    }

    private fun blockListScrollUntilTouchRelease() {
        mSelectionToolbar.blockListScroll()
    }

    override fun setThemeColor(themeColor: ThemeColor) {
        super.setThemeColor(themeColor)
        mPathMenu?.dismiss()
        if (::mSelectionToolbar.isInitialized) mSelectionToolbar.applyTheme(themeColor)
        applyActivePaneMark(themeColor)
    }
    @Subscribe
    fun onExplorerChange(event: ExplorerChangeEvent) {
        Log.d(LOG_TAG, "on explorer change: $event")
        if (mDirectoryAccessMode != null) {
            if (event.action == ExplorerChangeEvent.ALL || event.page?.path == currentPageState.page?.path) {
                refreshCurrentPage()
            }
            return
        }
        if ((event.action == ExplorerChangeEvent.ALL)) {
            refreshCurrentPage()
            return
        }
        val currentDirPath = currentPage.path
        val changedDirPath = event.page.path
        val item = event.item
        val changedItemPath = item?.path
        if (currentDirPath == changedItemPath || (currentDirPath == changedDirPath && event.action == ExplorerChangeEvent.CHILDREN_CHANGE)) {
            refreshCurrentPage()
            return
        }
        if (currentDirPath == changedDirPath) {
            val i: Int
            when (event.action) {
                ExplorerChangeEvent.CHANGE -> {
                    i = explorerItemManager.update(item, event.newItem)
                    if (i >= 0) {
                        mExplorerAdapter.notifyItemChanged(item, i)
                    }
                }
                ExplorerChangeEvent.CREATE -> {
                    // A copy or move that replaced an item reports it as created again: reload rather than list it twice
                    // (docs/multi-column/ROADMAP.md T55).
                    // zh-CN: 覆盖了已有条目的复制或移动会再次报告其创建: 重新加载, 而不是列出两次 (docs/multi-column/ROADMAP.md T55).
                    if (listsPath(event.newItem?.path)) {
                        refreshCurrentPage()
                        return
                    }
                    explorerItemManager.insertAtFront(event.newItem)
                    mExplorerAdapter.notifyItemInserted(event.newItem, 0)
                    mExplorerAdapter.notifyItemChanged(mExplorerAdapter.positionOfDirectoryCategory)
                    mExplorerAdapter.notifyItemChanged(positionOfCategoryFile())
                }
                ExplorerChangeEvent.REMOVE -> {
                    i = explorerItemManager.remove(item)
                    if (item != null && mSelection.remove(item.path)) {
                        updateSelectionToolbar()
                    }
                    if (i >= 0) {
                        mExplorerAdapter.notifyItemRemoved(item, i)
                        mExplorerAdapter.notifyItemChanged(mExplorerAdapter.positionOfDirectoryCategory)
                        mExplorerAdapter.notifyItemChanged(positionOfCategoryFile())
                    }
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        mExplorer?.registerChangeListener(this)
        if (mPluginActions.surface == ExplorerSurface.MAIN_FILES) mPrivilegedOperations.showInterruptedOperations()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        mPathMenu?.dismiss()
        mDirectoryAccessUi.detach()
        mAutoCreateRequest?.dispose()
        mAutoCreateRequest = null
        mPrivilegedOperations.detach()
        mDirectoryAccessMode = null
        mArchiveCoordinator.release()
        closeArchiveNavigation(restorePrevious = false)
        mExplorer?.unregisterChangeListener(this)
        mNavigationHistory.clear()
        if (::mSelectionToolbar.isInitialized) mSelectionToolbar.detach()
        mMultiColumnPinch?.detach()
        mMultiColumnPinch = null
        binding = null

        // Cancel pending refresh to avoid late UI updates and concurrent iterations.
        // zh-CN: 取消未完成的刷新, 避免延迟 UI 更新以及并发遍历导致的问题.
        mRefreshDisposable?.dispose()
        mRefreshDisposable = null
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) {
            mDirectoryAccessUi.onWindowFocusGained()
            if (mPluginActions.surface == ExplorerSurface.MAIN_FILES) mPrivilegedOperations.onWindowFocusGained()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) {
            mPathMenu?.dismiss()
            updateColumns(w, h)
        }
    }

    // Rotation, split screen and window resizing change the width, and with it the column count; with the column
    // settings, the shape (wider than high or not) picks the landscape or portrait setting. The grid picks up the new
    // span count in the layout pass that follows.
    // zh-CN: 旋转, 分屏与窗口尺寸变化会改变宽度及列数; 读取列数设置时, 由形状 (是否宽大于高) 选用横屏或竖屏的设置.
    // 网格在随后的布局中采用新的总格数.
    private fun updateColumns(width: Int = this.width, height: Int = this.height) {
        val list = explorerItemListView ?: return
        val setting = when {
            !followsColumnSettings -> ExplorerColumnPolicy.AUTO
            else -> columnHost?.columnSetting(this) ?: mPreviewColumnSetting ?: ExplorerKeys.columnsSetting(isLandscapeArea(width, height))
        }
        val columns = ExplorerColumnPolicy.columns(
            widthPx = width - paddingLeft - paddingRight,
            paddingLeftPx = list.paddingLeft,
            paddingRightPx = list.paddingRight,
            density = resources.displayMetrics.density,
            setting = setting,
        )
        if (columns == mColumns) return
        mColumns = columns
        mGridLayoutManager?.spanCount = ExplorerColumnPolicy.spanCount(columns)
    }

    // The soft keyboard shortens the view (searching in portrait would read as landscape), so while it shows the
    // orientation decided before stays; rotation, split screen and window resizing decide again once it is hidden.
    // zh-CN: 软键盘会压低视图高度 (竖屏搜索时会被判为横屏), 因此键盘可见时沿用之前的横竖判定; 旋转, 分屏与窗口尺寸变化在键盘隐藏后
    // 重新判定.
    private fun isLandscapeArea(width: Int, height: Int): Boolean {
        // Several panes share the orientation of their page (T6). zh-CN: 多栏共用所在页面的横竖判定 (T6).
        columnHost?.let { return it.landscape() }
        val imeVisible = ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        return ExplorerColumnPolicy.isLandscape(
            width = width - paddingLeft - paddingRight,
            height = height - paddingTop - paddingBottom,
            imeVisible = imeVisible,
            previous = mLandscape,
        ).also { if (width > 0 && height > 0) mLandscape = it }
    }

    // The last orientation decided for a measured view (null before the first layout).
    // zh-CN: 上一次为已测量视图作出的横竖判定 (首次布局前为 null).
    private var mLandscape: Boolean? = null

    /**
     * Reads the column settings again (after Settings > File manager or the path menu changed them) and lays the list
     * out with the resulting count. Does nothing visible for hosts that do not follow the settings.
     *
     * zh-CN: 重新读取列数设置 (在设置页 "文件管理器" 或路径菜单修改之后) 并按所得列数重新排列. 不读取设置的宿主不受影响.
     */
    fun reloadColumnSettings() {
        columnHost?.let { host ->
            host.reloadColumnSettings()
            return
        }
        updateColumns()
        mMultiColumnPinch?.refresh()
    }

    /** Lays the list out again with the setting of the [columnHost]. zh-CN: 按 [columnHost] 的设置重新排列列表. */
    internal fun relayoutColumns() = updateColumns()

    /** The column count the list is laid out with. zh-CN: 列表当前排列的列数. */
    internal val columns: Int
        get() = mColumns

    /**
     * The most columns the list holds at its width, the bound of a pinch.
     * zh-CN: 列表在当前宽度下最多可排的列数, 即缩放的上限.
     */
    internal fun columnLimit(): Int {
        val list = explorerItemListView ?: return 1
        return ExplorerColumnPolicy.columns(
            widthPx = width - paddingLeft - paddingRight,
            paddingLeftPx = list.paddingLeft,
            paddingRightPx = list.paddingRight,
            density = resources.displayMetrics.density,
            setting = ExplorerColumnPolicy.STORED_MAX,
        )
    }

    /**
     * Whether a pinch may change the layout now: not while the list refreshes or is empty (T25).
     * zh-CN: 现在能否缩放: 列表刷新期间或为空时不能 (T25).
     */
    internal val canPinchColumns: Boolean
        get() = !isRefreshing && (explorerItemListView?.adapter?.itemCount ?: 0) > 0

    /** Whether the selection toolbar shows. zh-CN: 多选工具栏是否显示. */
    internal val isSelectionToolbarShown: Boolean
        get() = mSelectionToolbarShown

    /** The selection toolbar while it shows, else null. zh-CN: 多选工具栏 (显示时), 否则为 null. */
    internal val shownSelectionToolbar: View?
        get() = binding?.selectionToolbar?.takeIf { mSelectionToolbarShown }

    /**
     * The selection toolbar from the moment it starts to show until it starts to go, else null: the anchor of the snackbars
     * of the page (docs/multi-column/ROADMAP.md P9.1, T63, T65).
     * zh-CN: 多选工具栏 (从开始显示到开始收起), 否则为 null: 页面 snackbar 的锚点 (docs/multi-column/ROADMAP.md P9.1, T63, T65).
     */
    internal val snackbarAnchorToolbar: View?
        get() = binding?.selectionToolbar?.takeIf { ::mSelectionToolbar.isInitialized && mSelectionToolbar.isShowing }

    // With several panes the toolbar of another pane spans the page (T31). zh-CN: 多栏时另一栏的工具栏横跨整页 (T31).
    private fun snackbarAnchor(): View? =
        snackbarAnchorToolbar ?: columnHost?.otherPanes(this)?.firstNotNullOfOrNull { it.snackbarAnchorToolbar }

    /** Ends the selection mode, if any. zh-CN: 结束多选 (如有). */
    internal fun exitSelectionMode() = clearSelection()

    /**
     * "Copy to other pane" and "Move to other pane" from this pane (docs/multi-column/ROADMAP.md P6.1).
     * zh-CN: 从本栏执行的 "复制到另一栏" 与 "移动到另一栏" (docs/multi-column/ROADMAP.md P6.1).
     */
    internal val crossPaneTransfer by lazy { ExplorerCrossPaneTransfer(this) }

    /**
     * The current directory of this pane as the target of "Copy to other pane" or "Move to other pane" from another
     * pane, with the reason it cannot take files now, if any (docs/multi-column/ROADMAP.md P6.1, D4, T52).
     * zh-CN: 本栏当前目录作为其他栏 "复制到另一栏" 或 "移动到另一栏" 的目标, 以及当前不能接收文件的原因 (如有)
     * (docs/multi-column/ROADMAP.md P6.1, D4, T52).
     */
    internal fun crossPaneTarget(): ExplorerCrossPane.Target {
        val page = currentPageState.page
        val directory = page?.path.orEmpty()
        val inArchive = mArchiveNavigationState != null
        val accessMode = (page as? PrivilegedExplorerItem)?.accessMode ?: mDirectoryAccessMode
        val folder = File(directory)
        val restriction = ExplorerCrossPane.restrictionOf(
            navigating = mDirectoryNavigationPending || page == null || directory.isEmpty(),
            loadFailed = mDirectoryAccessFailed,
            inArchive = inArchive,
            inSampleFolder = page is ExplorerSamplePage || ExplorerFileItem.isInSampleDir(folder),
            privileged = accessMode != null,
            writable = folder.canWrite(),
        )
        return ExplorerCrossPane.Target(paneIndex, directory, accessMode, restriction)
    }

    internal fun transferPrivilegedTo(items: List<ExplorerItem>, move: Boolean, directory: String, route: ExplorerCrossPane.Route.Privileged) =
        mPrivilegedOperations.transferTo(items, move, directory, route)

    internal fun showTransferError(error: Throwable, titleRes: Int) = showErrorDialog(error, titleRes)

    /** Whether items are being selected. zh-CN: 是否处于多选状态. */
    internal val isSelecting: Boolean
        get() = isInSelectionMode

    /** The selection toolbar, shown or not. zh-CN: 多选工具栏 (无论是否显示). */
    internal val selectionToolbarView: View?
        get() = binding?.selectionToolbar

    /**
     * Moves the selection toolbar into [page] at [index], so that it spans the width of all panes (docs/multi-column/
     * ROADMAP.md T12 / T31), or back to the bottom of this view when [page] is null.
     *
     * zh-CN: 把多选工具栏移到 [page] 的第 [index] 个位置, 使其横跨所有栏 (docs/multi-column/ROADMAP.md T12 / T31); [page] 为 null 时
     * 移回此视图底部.
     */
    internal fun placeSelectionToolbar(page: ViewGroup?, index: Int = -1) {
        val binding = binding ?: return
        val toolbar = binding.selectionToolbar
        val target = page ?: binding.root
        if (toolbar.parent === target) return
        (toolbar.parent as? ViewGroup)?.removeView(toolbar)
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        // In the page, the ids inside the toolbar would repeat those of the other panes; it keeps no state of its own.
        // zh-CN: 位于页面中时, 工具栏内的 id 会与其他栏的重复; 它本身没有需要保存的状态.
        toolbar.isSaveFromParentEnabled = page == null
        if (page == null) target.addView(toolbar, params) else target.addView(toolbar, index, params)
        mSelectionToolbar.refreshListBottomPadding()
    }

    /**
     * The height of the bottom of the list that the selection toolbar of another pane covers (T31), 0 when none does.
     * zh-CN: 另一栏的多选工具栏遮住本列表底部的高度 (T31), 没有遮挡时为 0.
     */
    internal fun setCoveredListBottom(height: Int) {
        if (::mSelectionToolbar.isInitialized) mSelectionToolbar.setCoveredListBottom(height)
    }

    /**
     * Marks this pane as the active one among several (docs/multi-column/ROADMAP.md P5.2, T32): its path row takes a
     * tint of the theme color with a line in it at the bottom. Off when the page shows one pane.
     *
     * zh-CN: 把此栏标记为多栏中的活动栏 (docs/multi-column/ROADMAP.md P5.2, T32): 路径行带主题色的浅底色, 底部有一条主题色线.
     * 页面只有一栏时不标记.
     */
    internal var isActivePaneMarked = false
        set(value) {
            if (field == value) return
            field = value
            applyActivePaneMark()
        }

    private fun applyActivePaneMark(themeColor: ThemeColor = ThemeColorManager.currentThemeColor) {
        val row = binding?.explorerPathRow ?: return
        row.background = if (isActivePaneMarked) ExplorerActivePaneMark.drawable(context, themeColor.colorPrimary) else null
    }

    // A pinch on the list changes the number of columns and shows the floating bar (docs/multi-column/ROADMAP.md T8 /
    // T9); only the main file page follows the settings and gets them.
    // zh-CN: 在列表上双指缩放改变列数并显示浮动条 (docs/multi-column/ROADMAP.md T8 / T9); 只有读取设置的主界面文件页才有.
    private fun updateMultiColumnPinch() {
        columnHost?.let { host ->
            host.onFollowsColumnSettingsChanged(this)
            return
        }
        val binding = binding ?: return
        if (!followsColumnSettings) {
            mMultiColumnPinch?.detach()
            mMultiColumnPinch = null
            mPreviewColumnSetting = null
            return
        }
        if (mMultiColumnPinch != null) return
        mMultiColumnPinch = MultiColumnPinch(
            recyclerView = binding.explorerItemList,
            container = binding.root,
            store = ExplorerKeys.MULTI_COLUMN,
            supportsSplit = ExplorerColumnsDialog.SUPPORTS_SPLIT,
            page = object : MultiColumnPinch.Page {
                override fun canPinch() = canPinchColumns
                override fun landscape() = isLandscapeArea(width, height)
                override fun current(group: MultiColumnGroup) = mColumns
                override fun limit(group: MultiColumnGroup) = columnLimit()

                override fun preview(group: MultiColumnGroup, setting: Int?) {
                    mPreviewColumnSetting = setting
                    updateColumns()
                }

                override fun onChanged() = reloadColumnSettings()
                override fun openDialog() {
                    ExplorerColumnsDialog.show(this@ExplorerView)
                }

                override fun obstacles(): List<View?> = listOf(shownSelectionToolbar) + multiColumnObstacles()
            },
        )
    }

    /**
     * The multi-column settings as stored (D13, docs/multi-column/ROADMAP.md T3).
     *
     * zh-CN: 存储的多栏显示设置 (D13, docs/multi-column/ROADMAP.md T3).
     */
    internal val columnSettings: MultiColumnPolicy.Settings
        get() = ExplorerColumnsDialog.settings()

    /**
     * Layouts of both orientations for the summary of the path menu row "Multi-column": the current orientation as laid
     * out, the other one estimated from the display size (MultiColumnPolicy.counts).
     *
     * zh-CN: 路径菜单 "多栏显示" 行副标题所用的两个方向的排版: 当前方向为实际排列, 另一方向按显示屏尺寸估算 (MultiColumnPolicy.counts).
     */
    internal fun columnCounts(): MultiColumnPolicy.Counts = columnHost?.columnCounts(this) ?: tiledColumnCounts()

    /**
     * [columnCounts] of this list alone, laid out tiled at its own width.
     * zh-CN: 仅按此列表自身宽度平铺排列时的 [columnCounts].
     */
    internal fun tiledColumnCounts(): MultiColumnPolicy.Counts {
        val density = resources.displayMetrics.density
        val list = explorerItemListView
        val listWidthPx = width - paddingLeft - paddingRight - (list?.paddingLeft ?: 0) - (list?.paddingRight ?: 0)
        val displaySize = Point(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels).also { size ->
            @Suppress("DEPRECATION")
            display?.getRealSize(size)
        }
        return ExplorerColumnsDialog.policy.counts(
            settings = columnSettings,
            supportsSplit = ExplorerColumnsDialog.SUPPORTS_SPLIT,
            landscapeNow = isLandscapeArea(width, height),
            listWidthDp = listWidthPx.coerceAtLeast(0) / density,
            displayWidthDp = displaySize.x / density,
            displayHeightDp = displaySize.y / density,
        )
    }

    /**
     * Whether the Explorer is wide enough for the wide-screen layout (several columns, a 360dp path menu).
     *
     * zh-CN: Explorer 是否宽到采用宽屏布局 (多列, 360dp 的路径菜单).
     */
    internal val isWideLayout: Boolean
        get() = width > 0 && ExplorerColumnPolicy.isWide((width - paddingLeft - paddingRight) / resources.displayMetrics.density)

    override fun onRefresh() {
        currentPageState.scrollY = 0
        currentPageState.scrollOffset = 0
        mExplorer?.notifyChildrenChanged(currentPage)
        if (!directoryOperationsBlocked) mProjectToolbar.refresh()
        updateProjectToolbarVisibility()
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        val archiveItem = selectedItem as? ArchiveExplorerItem
        if (archiveItem != null) {
            return when (item.itemId) {
                R.id.action_rename -> {
                    showArchiveRenameDialog(archiveItem)
                    true
                }
                R.id.action_delete -> {
                    confirmArchiveDeletion(listOf(archiveItem))
                    true
                }
                else -> false
            }
        }
        return mBuiltInActions.handle(item)
    }
    private fun showErrorDialog(t: Throwable, titleRes: Int) {
        DialogUtils.buildAndShowAdaptive {
            MaterialDialog.Builder(context)
                .title(titleRes)
                .content(t.message ?: context.getString(R.string.error_unknown_exception))
                .apply {
                    t.message?.let { tMessage ->
                        neutralText(R.string.dialog_button_copy)
                        neutralColorRes(R.color.dialog_button_hint)
                        onNeutral { d, _ ->
                            ClipboardUtils.setClip(context, tMessage)
                            showSnack(d.view, R.string.text_already_copied_to_clip, false)
                        }
                    }
                }
                .positiveText(R.string.dialog_button_dismiss)
                .positiveColorRes(R.color.dialog_button_default)
                .onPositive { d, _ -> d.dismiss() }
                .cancelable(false)
                .autoDismiss(false)
                .build()
        }
    }

    protected open fun onCreateViewHolder(inflater: LayoutInflater, parent: ViewGroup?, viewType: Int): BindableViewHolder<Any> {
        return when (viewType) {
            VIEW_TYPE_ITEM -> ExplorerItemViewHolder(
                inflater.inflate(R.layout.explorer_file, parent, false),
                mExplorerItemViewHost,
            )
            VIEW_TYPE_PAGE -> ExplorerPageViewHolder(
                inflater.inflate(R.layout.explorer_directory, parent, false),
                mExplorerPageViewHost,
            )
            VIEW_TYPE_CATEGORY -> ExplorerCategoryViewHolder(
                inflater.inflate(R.layout.explorer_category, parent, false),
                mExplorerCategoryViewHost,
            )
            else -> ExplorerItemViewHolder(
                inflater.inflate(R.layout.explorer_file, parent, false),
                mExplorerItemViewHost,
            )
        }
    }

    private fun resetSucceeded() {
        showSnack(this, R.string.text_reset_succeed)
    }

    private fun resetFailed() {
        showSnack(this, R.string.text_reset_to_initial_content_only_for_assets, true)
    }

    fun notifyItemOperated() {
        selectedItem?.let { mOnItemOperateListener?.onItemOperated(it) }
    }

    fun notifyDataSetChanged() {
        mExplorerAdapter.notifyDataSetChanged()
    }

    /** Refreshes only attached action buttons, avoiding a full row teardown and asynchronous repaint. */
    fun notifyPluginActionsChanged() {
        val recyclerView = explorerItemListView ?: return
        repeat(recyclerView.childCount) { index ->
            val child = recyclerView.getChildAt(index)
            (recyclerView.getChildViewHolder(child) as? ExplorerItemViewHolder)?.refreshActions()
        }
    }

    private fun enterSelectionMode(item: ExplorerItem): Boolean {
        if (!mSelection.enter(item)) return false
        columnHost?.onSelectionStarted(this)
        updateSelectionToolbar()
        notifyDataSetChanged()
        return true
    }

    private fun toggleItemSelection(item: ExplorerItem) {
        if (!mSelection.toggle(item)) return
        updateSelectionToolbar()
        notifyDataSetChanged()
    }

    private fun clearSelection(notify: Boolean = true) {
        if (!mSelection.clear()) return
        updateSelectionToolbar()
        if (notify) {
            notifyDataSetChanged()
        }
    }

    private fun isItemSelectable(item: ExplorerItem) = when (item) {
        is PrivilegedExplorerItem -> !mPrivilegedOperations.isBusy && item.path != "/"
        is ArchiveExplorerItem -> {
            val provider = mArchiveNavigationState?.provider
            provider != null &&
                (
                    provider.canExtractEntries && item.canExtractEntry ||
                        provider.canDeleteEntries && item.canDeleteEntry
                    )
        }
        else -> item.canCopy() || item.canMove() || item.canDelete()
    }

    private fun isItemSelected(item: ExplorerItem) = mSelection.contains(item)

    private fun selectedScriptFiles() = mSelection.items.map { it.toScriptFile() }

    private fun updateSelectionToolbar() {
        val selectedItems = mSelection.items
        val archiveSelection = selectedItems.isNotEmpty() &&
            selectedItems.all { it is ArchiveExplorerItem }
        val archiveExtraction = archiveSelection &&
            selectedItems.all { (it as ArchiveExplorerItem).canExtractEntry } &&
            mArchiveNavigationState?.provider?.canExtractEntries == true
        val archiveDeletion = archiveSelection &&
            selectedItems.all { (it as ArchiveExplorerItem).canDeleteEntry } &&
            mArchiveNavigationState?.provider?.canDeleteEntries == true
        // Plugin actions all go under "More", flat (ROADMAP appendix B Q44), so the toolbar keeps its fixed buttons:
        // exit, copy to, move to, delete and more.
        // zh-CN: 插件动作全部平铺在 "更多" 中 (ROADMAP 附录 B Q44), 工具栏保持固定按钮: 退出, 复制到, 移动到, 删除, 更多.
        val pluginActions = if (selectedItems.isEmpty() || archiveSelection || selectedItems.any { it is PrivilegedExplorerItem }) {
            emptyList()
        } else {
            runCatching {
                mPluginActions.provider?.actionsFor(
                    mPluginActions.surface,
                    ExplorerActionEntryPoint.SELECTION_TOOLBAR,
                    selectedItems,
                ).orEmpty()
            }.onFailure { error ->
                Log.w(LOG_TAG, "Failed to resolve Explorer selection plugin action", error)
            }.getOrDefault(emptyList())
        }
        val deleteEnabled = if (archiveSelection) {
            archiveDeletion && !mArchiveCoordinator.isMutating
        } else {
            selectedItems.all { it.canDelete() }
        }
        // With other panes, "Copy to other pane", "Move to other pane" and "Delete" are the buttons, "Copy to" and "Move
        // to" go under "More" (docs/multi-column/ROADMAP.md T12, appendix A Q3 (a)); a restricted target dims the two,
        // and a tap on them says why (T50).
        // zh-CN: 有其他栏时, 按钮为 "复制到另一栏", "移动到另一栏" 与 "删除", "复制到" 与 "移动到" 进 "更多" (docs/multi-column/ROADMAP.md
        // T12, 附录 A Q3 (a)); 目标受限时这两个按钮变暗, 点按时说明原因 (T50).
        val crossPaneTargets = if (selectedItems.isEmpty() || archiveSelection) emptyList() else crossPaneTransfer.targets()
        val crossPane = crossPaneTargets.isNotEmpty()
        val crossPaneEnabled = ExplorerCrossPane.isEnabled(crossPaneTargets)
        val transferLevel = if (crossPane) ExplorerSelectionActionLevel.SECONDARY else ExplorerSelectionActionLevel.PRIMARY
        val actions = buildList {
            if (crossPane) {
                val canCopy = selectedItems.all { it.canCopy() }
                val canMove = selectedItems.all { it.canMove() }
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_COPY_TO_OTHER_PANE,
                        label = context.getString(R.string.text_copy_to_other_pane),
                        iconRes = R.drawable.ic_content_copy_black_24dp,
                        iconPaddingDp = 1F,
                        level = ExplorerSelectionActionLevel.PRIMARY,
                        enabled = canCopy && crossPaneEnabled,
                        onDisabledClick = { crossPaneTransfer.explainUnavailable(move = false) }.takeIf { canCopy },
                        onClick = { transferSelectedToOtherPane(move = false) },
                    ),
                )
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_MOVE_TO_OTHER_PANE,
                        label = context.getString(R.string.text_move_to_other_pane),
                        iconRes = R.drawable.ic_move_to,
                        iconPaddingDp = 1.5F,
                        level = ExplorerSelectionActionLevel.PRIMARY,
                        enabled = canMove && crossPaneEnabled,
                        onDisabledClick = { crossPaneTransfer.explainUnavailable(move = true) }.takeIf { canMove },
                        onClick = { transferSelectedToOtherPane(move = true) },
                    ),
                )
            }
            if (archiveExtraction) {
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_EXTRACT,
                        label = context.getString(R.string.text_extract),
                        iconRes = R.drawable.ic_unarchive_black_48dp,
                        level = ExplorerSelectionActionLevel.PRIMARY,
                        enabled = !mArchiveCoordinator.isExtracting && !mArchiveCoordinator.isMutating,
                        onLongClick = { extractSelectedArchiveEntries(); true },
                        onClick = ::extractSelectedArchiveEntries,
                    ),
                )
            }
            if (!archiveSelection) {
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_COPY,
                        label = context.getString(R.string.text_copy_to),
                        iconRes = R.drawable.ic_content_copy_black_24dp,
                        iconPaddingDp = 1F,
                        level = transferLevel,
                        enabled = selectedItems.all { it.canCopy() },
                        onClick = ::copySelectedItems,
                    ),
                )
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_MOVE,
                        label = context.getString(R.string.text_move_to),
                        iconRes = R.drawable.ic_move_to,
                        iconPaddingDp = 1.5F,
                        level = transferLevel,
                        enabled = selectedItems.all { it.canMove() },
                        onClick = ::moveSelectedItems,
                    ),
                )
            }
            val pluginLabels = ExplorerSelectionAction.pluginLabels(pluginActions.map { it.menuTitle to it.menuGroupTitle })
            pluginActions.forEachIndexed { index, action ->
                add(
                    ExplorerSelectionAction.plugin(
                        key = "$SELECTION_ACTION_PLUGIN_PREFIX${action.packageName}/${action.descriptor.id}",
                        menuTitle = pluginLabels[index],
                        onClick = { launchPluginActionOnSelection(action) },
                    ),
                )
            }
            if (!archiveSelection || deleteEnabled) {
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_DELETE,
                        label = context.getString(R.string.text_delete),
                        iconRes = R.drawable.ic_delete_black_24dp,
                        level = ExplorerSelectionActionLevel.PRIMARY,
                        enabled = deleteEnabled,
                        onClick = ::deleteSelectedItems,
                    ),
                )
            }
            // Archive entries only have synthetic paths, which are of no use outside the archive view.
            // zh-CN: 压缩包条目只有合成路径, 离开压缩包视图后没有意义.
            if (!archiveSelection) {
                add(
                    ExplorerSelectionAction(
                        key = SELECTION_ACTION_COPY_PATH,
                        label = context.getString(R.string.text_copy_path),
                        iconRes = null,
                        level = ExplorerSelectionActionLevel.SECONDARY,
                        onClick = ::copySelectedPaths,
                    ),
                )
            }
        }
        if (::mSelectionToolbar.isInitialized) {
            mSelectionToolbar.render(ExplorerSelectionToolbarState(selectedItems.size, actions))
        }
        updateArchiveExtractionAction()
        updateProjectToolbarVisibility()
    }

    private fun transferSelectedToOtherPane(move: Boolean) {
        val items = mSelection.items.toList()
        if (items.isEmpty()) return
        crossPaneTransfer.start(items, move, single = false) { clearSelection() }
    }

    /**
     * Renders the selection toolbar again while selecting, for a change of another pane that its cross-pane actions
     * depend on (docs/multi-column/ROADMAP.md T50).
     * zh-CN: 多选期间重新渲染多选工具栏, 用于其他栏的变化影响跨栏动作时 (docs/multi-column/ROADMAP.md T50).
     */
    internal fun refreshSelectionToolbar() {
        if (isInSelectionMode) updateSelectionToolbar()
    }

    private fun copySelectedItems() {
        if (mSelection.items.any { it is PrivilegedExplorerItem }) {
            mPrivilegedOperations.transfer(mSelection.items.toList(), move = false)
            return
        }
        val selectedFiles = selectedScriptFiles()
        if (selectedFiles.isEmpty()) return
        ScriptOperations(context, this@ExplorerView, currentPage)
            .copy(selectedFiles)
            .subscribe({ clearSelection() }, { showErrorDialog(it, R.string.error_failed_to_copy) })
    }

    private fun moveSelectedItems() {
        if (mSelection.items.any { it is PrivilegedExplorerItem }) {
            mPrivilegedOperations.transfer(mSelection.items.toList(), move = true)
            return
        }
        val selectedFiles = selectedScriptFiles()
        if (selectedFiles.isEmpty()) return
        ScriptOperations(context, this@ExplorerView, currentPage)
            .move(selectedFiles)
            .subscribe({ clearSelection() }, { showErrorDialog(it, R.string.error_failed_to_move) })
    }

    private fun copySelectedPaths() {
        val selectedItems = mSelection.items
        if (selectedItems.isEmpty()) return
        ExplorerViewHelper.copyPaths(context, selectedItems)
        clearSelection()
    }

    private fun deleteSelectedItems() {
        if (mSelection.items.any { it is PrivilegedExplorerItem }) {
            mPrivilegedOperations.delete(mSelection.items.toList())
            return
        }
        val archiveItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem }
        if (archiveItems.size == mSelection.size && archiveItems.isNotEmpty()) {
            confirmArchiveDeletion(archiveItems)
            return
        }
        val selectedFiles = selectedScriptFiles()
        if (selectedFiles.isEmpty()) return
        ScriptOperations(context, this@ExplorerView, currentPage)
            .delete(selectedFiles)
        clearSelection()
    }

    // Run only, also on the project folder rows (the explorer of the floating circular menu).
    // zh-CN: 仅运行, 项目文件夹行同样如此 (悬浮圆形菜单中的文件管理器).
    private var mProjectRunnableOnly = false

    fun setProjectToolbarRunnableOnly(b: Boolean) {
        mProjectRunnableOnly = b
        mProjectToolbar.setRunnableOnly(b)
    }

    fun enterDirectChildPage(childItemGroup: ExplorerPage) {
        if (childItemGroup.path == currentPage.path) return
        clearSelection()
        saveCurrentPageIntoHistory()
        setCurrentPageState(ExplorerPageState(childItemGroup))
        refreshCurrentPage()
    }

    fun setOnItemClickListener(onItemClickListener: OnItemClickListener?) {
        this.onItemClickListener = onItemClickListener
    }

    internal fun setPluginActionProvider(
        surface: ExplorerSurface,
        provider: ExplorerPluginActionProvider?,
    ) {
        mPluginActions.setProvider(surface, provider)
        if (surface == ExplorerSurface.MAIN_FILES && isAttachedToWindow) mPrivilegedOperations.showInterruptedOperations()
        if (mSelection.isActive) {
            updateSelectionToolbar()
        }
    }

    private fun selectPluginAction(
        item: ExplorerItem,
        actions: List<ResolvedExplorerAction>,
    ): ResolvedExplorerAction? = mPluginActions.select(item, actions)

    private fun resolvePluginAction(
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
    ): ResolvedExplorerAction? = mPluginActions.resolve(entryPoint, item)

    private fun launchOfficialMediaOrShowGuidance(
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        preResolvedAction: ResolvedExplorerAction? = null,
    ): Boolean = mPluginActions.launchOfficialMediaOrShowGuidance(
        context,
        entryPoint,
        item,
        preResolvedAction,
    )

    private fun launchDocumentPreviewerOrShowGuidance(
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        preResolvedAction: ResolvedExplorerAction? = null,
        readOnly: Boolean = false,
    ): Boolean = mPluginActions.launchDocumentPreviewerOrShowGuidance(
        context,
        entryPoint,
        item,
        preResolvedAction,
        readOnly,
    )

    private fun launchPluginAction(
        entryPoint: ExplorerActionEntryPoint,
        pluginAction: ResolvedExplorerAction,
        item: ExplorerItem,
    ): Boolean = mPluginActions.launch(context, entryPoint, pluginAction, item)
    internal fun setOnDirectoryOperationsStateChangeListener(listener: ((Boolean) -> Unit)?) {
        mOnArchiveModeStateChangeListener = listener
        listener?.invoke(directoryOperationsBlocked)
    }

    internal fun releasePluginResources() {
        mArchiveCoordinator.release()
        closeArchiveNavigation(restorePrevious = false)
        mOnArchiveModeStateChangeListener = null
    }

    fun setExplorer(explorer: Explorer?, rootPage: ExplorerPage) {
        mDirectoryAccessMode = null
        mArchiveCoordinator.release()
        closeArchiveNavigation(restorePrevious = false)
        mNavigationHistory.clear()
        if (mExplorer != null) {
            mExplorer!!.unregisterChangeListener(this)
        }
        mExplorer = explorer
        mExplorerRootPath = rootPage.path
        setRootPage(rootPage)
        mExplorer!!.registerChangeListener(this)
    }

    private fun extractSelectedArchiveEntries() {
        val selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem }
        if (selectedItems.size == mSelection.size && selectedItems.isNotEmpty()) {
            startArchiveExtraction(selectedItems)
        }
    }

    private fun launchPluginActionOnSelection(action: ResolvedExplorerAction) {
        val selectedItems = mSelection.items
        if (selectedItems.isEmpty()) return
        if (mPluginActions.provider == null) return
        dispatchPluginAction(
            context,
            mPluginActions.surface,
            ExplorerActionEntryPoint.SELECTION_TOOLBAR,
            selectedItems,
            action,
        )
            .onSuccess { clearSelection() }
            .onFailure { error ->
                Log.e(LOG_TAG, "Failed to launch Explorer selection plugin action", error)
                ExplorerActionFailureText.showToast(context, error, action)
            }
    }

    fun setExplorer(explorer: Explorer?, rootPage: ExplorerPage, currentPage: ExplorerPage) {
        mDirectoryAccessMode = null
        mArchiveCoordinator.release()
        closeArchiveNavigation(restorePrevious = false)
        mNavigationHistory.clear()
        mExplorer?.unregisterChangeListener(this)
        mExplorer = explorer
        mExplorerRootPath = rootPage.path
        setCurrentPageState(ExplorerPageState(rootPage))
        mExplorer?.registerChangeListener(this)
        enterChildPage(currentPage)
    }

    private fun dispatchPluginAction(
        context: Context,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        items: List<ExplorerItem>,
        action: ResolvedExplorerAction,
    ): Result<Unit> = mPluginActions.dispatch(context, surface, entryPoint, items, action)

    /**
     * Options of the "More" menu in the rename dialog of [item]: the plugin actions placed in that dialog, or the
     * Batch Rename guidance when no installed plugin offers one (Batch Rename plugin roadmap D10c / D29). Null when this
     * Explorer has no plugin entry points or the item lives in an archive.
     * zh-CN: [item] 的重命名对话框 "更多" 菜单选项: 放置在该对话框中的插件动作, 没有已安装插件提供时为 Batch Rename 引导
     * (Batch Rename 插件路线图 D10c / D29). 本文件管理器没有插件入口或该项位于压缩包内时返回 null.
     */
    internal fun renameDialogOptions(item: ExplorerItem?): List<MaterialDialog.OptionMenuItemSpec>? {
        if (item == null || item is ArchiveExplorerItem) return null
        val surface = mPluginActions.surface
        val actions = ExplorerRenameDialogMenu.resolveActions(mPluginActions.provider, surface, item)
        val entries = ExplorerRenameDialogMenu.entries(surface, actions)
        if (entries.isEmpty()) return null
        return ExplorerRenameDialogMenu.options(context, entries) { action ->
            dispatchPluginAction(context, surface, ExplorerActionEntryPoint.RENAME_DIALOG, listOf(item), action)
                .onFailure { error ->
                    Log.e(LOG_TAG, "Failed to launch Explorer rename dialog plugin action", error)
                    ExplorerActionFailureText.showToast(context, error, action)
                }
        }
    }

    private fun applyArchiveReindexResult(result: ExplorerArchiveReindexResult) {
        val restoredPage = result.restoredPages.last()
        // Reindexing replaces archive page objects, including entries on the forward side.
        // zh-CN: 重建索引会替换压缩包页面对象, 前进历史中的旧对象也必须移除.
        mNavigationHistory.restore(result.restoredPages.dropLast(1).map(::ExplorerPageState))
        mSelection.replace(result.restoredSelection)
        setCurrentPageState(
            ExplorerPageState(restoredPage).also { state ->
                if (result.exactPageRestored) {
                    state.scrollY = result.previousScrollY
                    state.dirsCollapsed = result.previousDirsCollapsed
                    state.filesCollapsed = result.previousFilesCollapsed
                }
            },
        )
        updateSelectionToolbar()
        refreshCurrentPage()
    }

    private fun openMaterializedArchiveEntryResult(
        file: File,
        displayName: String,
        action: ExplorerPrimaryAction?,
    ) {
        when (action) {
            null -> {
                val entry = ExplorerFileItem(file, null)
                if (entry.isExecutable) {
                    Scripts.runInteractive(context, ScriptFile(file.path))
                } else {
                    entry.view(context)
                }
            }
            ExplorerPrimaryAction.DOCUMENT_PREVIEWER -> {
                launchDocumentPreviewerOrShowGuidance(
                    ExplorerActionEntryPoint.PRIMARY_BUTTON,
                    ExplorerFileItem(file, null),
                    readOnly = true,
                )
            }
            ExplorerPrimaryAction.IMAGE_VIEW,
            ExplorerPrimaryAction.IMAGE_VIEW_EXTERNAL,
            -> ExplorerFileItem(file, null).view(context)
            ExplorerPrimaryAction.MEDIA_PLAY -> {
                val mediaItem = ExplorerFileItem(file, null)
                if (
                    !launchOfficialMediaOrShowGuidance(
                        ExplorerActionEntryPoint.PRIMARY_BUTTON,
                        mediaItem,
                    )
                ) {
                    mediaItem.play(context)
                }
            }
        }
    }

    private fun updateArchiveWorkflowState() {
        updateArchiveExtractionAction()
        if (mSelection.isActive) updateSelectionToolbar()
    }


    private fun enterArchiveNavigation(connection: ExplorerArchiveSessionConnection, request: ExplorerArchiveOpenRequest) {
        val wasInArchive = mArchiveNavigationState != null
        closeArchiveNavigation(restorePrevious = true)
        if (!wasInArchive) saveCurrentScrollPosition()
        val previousExplorer = requireNotNull(mExplorer) { "Explorer is unavailable" }
        val sourceParentPath = File(connection.sourcePath).parentFile?.path
            ?: ExplorerPathSegmentBuilder.filesystemRoot(connection.sourcePath)
        val sourceParentSegments = createPathSegments(sourceParentPath)
        val provider = ArchiveExplorerProvider(connection, context.cacheDir)
        val state = ArchiveNavigationState(
            provider = provider,
            previousExplorer = previousExplorer,
            previousRootPath = mExplorerRootPath,
            previousPageState = currentPageState,
            previousHistory = mNavigationHistory.backwardEntries,
            previousForwardHistory = mNavigationHistory.forwardEntries,
            sourceParentSegments = sourceParentSegments,
            openRequest = request.copy(folderNames = emptyList()),
        )

        previousExplorer.unregisterChangeListener(this)
        mArchiveNavigationState = state
        mExplorer = Explorer(provider, 0)
        mExplorerRootPath = provider.rootPage.path
        mNavigationHistory.clear()
        mExplorer?.registerChangeListener(this)
        if (request.folderNames.isEmpty()) setRootPage(provider.rootPage) else restoreArchiveFolder(provider, request.folderNames)
        updateProjectToolbarVisibility()
        mOnArchiveModeStateChangeListener?.invoke(true)
    }

    /**
     * After "Reopen archive" (Q287 (a)): loads the folders named [folderNames] below the root of the reopened session and
     * shows the deepest one found, with the folders above it as the back history (the root when the first one is gone).
     * zh-CN: "重新打开压缩包" 之后 (Q287 (a)): 在重新打开的会话中逐级加载根目录以下名为 [folderNames] 的文件夹, 显示找到的最深一级,
     * 其上各级作为返回历史 (第一级已不存在时显示根目录).
     */
    private fun restoreArchiveFolder(provider: ArchiveExplorerProvider, folderNames: List<String>) {
        clearSelection()
        setCurrentPageState(ExplorerPageState(provider.rootPage))
        mRefreshDisposable?.dispose()
        isRefreshing = true
        val explorer = mExplorer
        mRefreshDisposable = Single.fromCallable { provider.restorePageByNames(folderNames) }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ pages ->
                if (mArchiveNavigationState?.provider !== provider || mExplorer !== explorer) return@subscribe
                applyArchiveReindexResult(
                    ExplorerArchiveReindexResult(
                        restoredPages = pages,
                        restoredSelection = emptyList(),
                        exactPageRestored = false,
                        previousScrollY = 0,
                        previousDirsCollapsed = false,
                        previousFilesCollapsed = false,
                    ),
                )
            }, { error ->
                if (mArchiveNavigationState?.provider !== provider || mExplorer !== explorer) return@subscribe
                Log.w(LOG_TAG, "Failed to return to the archive folder after reopening", error)
                refreshCurrentPage()
            })
    }

    /**
     * "Reopen archive" of the directory access panel (3-Tally Sheet Q287 (a)): opens the archive of the session again
     * with the plugin action that opened it and returns to the folder of the current page. The coordinator shows the
     * password dialog and the open failure toast as for the first open.
     * zh-CN: 目录访问面板的 "重新打开压缩包" (3-Tally Sheet Q287 (a)): 用打开该会话的插件动作重新打开压缩包, 并回到当前页面所在的文件夹.
     * 密码对话框与打开失败的提示由协调器按首次打开的方式显示.
     */
    private fun reopenArchive() {
        val state = mArchiveNavigationState ?: return
        val page = currentPageState.page as? ArchiveExplorerPage
        val request = state.openRequest.copy(folderNames = page?.let { archiveFolderNames(state.provider, it) }.orEmpty())
        mArchiveCoordinator.openArchive(request).onFailure { error ->
            Log.e(LOG_TAG, "Failed to reopen the archive", error)
            ExplorerActionFailureText.showToast(context, error, request.action)
        }
    }

    /** The names of the folders below the archive root down to [page]. zh-CN: 压缩包根目录以下直到 [page] 的各级文件夹名. */
    private fun archiveFolderNames(provider: ArchiveExplorerProvider, page: ArchiveExplorerPage): List<String> =
        runCatching { provider.ancestors(page).drop(1).map { it.name } }.getOrDefault(emptyList())

    private fun closeArchiveNavigation(restorePrevious: Boolean) {
        val state = mArchiveNavigationState ?: return
        mRefreshDisposable?.dispose()
        mRefreshDisposable = null
        mArchiveCoordinator.closeArchiveContent()
        isRefreshing = false
        mArchiveNavigationState = null
        updateArchiveExtractionAction()
        mExplorer?.unregisterChangeListener(this)
        state.provider.close()
        mOnArchiveModeStateChangeListener?.invoke(directoryOperationsBlocked)
        mNavigationHistory.clear()
        mExplorer = state.previousExplorer
        mExplorerRootPath = state.previousRootPath
        setCurrentPageState(state.previousPageState)
        if (!restorePrevious) return

        mNavigationHistory.restore(state.previousHistory, state.previousForwardHistory)
        mExplorer?.registerChangeListener(this)
        refreshCurrentPage()
        updateProjectToolbarVisibility()
    }

    private fun openArchiveEntry(
        item: ArchiveExplorerFileItem,
        action: ExplorerPrimaryAction?,
    ) {
        val provider = mArchiveNavigationState?.provider
        if (provider == null) {
            ViewUtils.showToast(context, R.string.text_unavailable)
            return
        }
        mArchiveCoordinator.openEntry(provider, item, action)
    }


    private fun showArchiveFilenameEncodingDialog() {
        val provider = mArchiveNavigationState?.provider ?: return
        val page = currentPageState.page as? ArchiveExplorerPage ?: return
        val selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem }
        mArchiveCoordinator.showFilenameEncodingDialog(
            provider = provider,
            page = page,
            selectedItems = selectedItems,
            previousScrollY = currentPageState.scrollY,
            previousDirsCollapsed = currentPageState.dirsCollapsed,
            previousFilesCollapsed = currentPageState.filesCollapsed,
        )
    }

    private fun extractCurrentArchiveFolder() {
        val page = currentPage as? ArchiveExplorerPage ?: return
        startArchiveExtraction(listOf(page))
    }

    private fun startArchiveExtraction(items: List<ArchiveExplorerItem>) {
        val provider = mArchiveNavigationState?.provider ?: return
        mArchiveCoordinator.startExtraction(provider, items) { clearSelection() }
    }

    private fun confirmArchiveDeletion(items: List<ArchiveExplorerItem>) {
        val provider = mArchiveNavigationState?.provider ?: return
        val page = currentPageState.page as? ArchiveExplorerPage ?: return
        mArchiveCoordinator.confirmDeletion(
            provider = provider,
            items = items,
            page = page,
            selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem },
            previousScrollY = currentPageState.scrollY,
            previousDirsCollapsed = currentPageState.dirsCollapsed,
            previousFilesCollapsed = currentPageState.filesCollapsed,
        )
    }

    private fun showArchiveRenameDialog(item: ArchiveExplorerItem) {
        val provider = mArchiveNavigationState?.provider ?: return
        val page = currentPageState.page as? ArchiveExplorerPage ?: return
        mArchiveCoordinator.showRenameDialog(
            provider = provider,
            item = item,
            page = page,
            selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem },
            previousScrollY = currentPageState.scrollY,
            previousDirsCollapsed = currentPageState.dirsCollapsed,
            previousFilesCollapsed = currentPageState.filesCollapsed,
        )
    }

    private fun showArchiveCreateDirectoryDialog() {
        val provider = mArchiveNavigationState?.provider ?: return
        val page = currentPageState.page as? ArchiveExplorerPage ?: return
        mArchiveCoordinator.showCreateDirectoryDialog(
            provider = provider,
            page = page,
            selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem },
            previousScrollY = currentPageState.scrollY,
            previousDirsCollapsed = currentPageState.dirsCollapsed,
            previousFilesCollapsed = currentPageState.filesCollapsed,
        )
    }

    private fun showArchiveAddEntriesDialog() {
        val provider = mArchiveNavigationState?.provider ?: return
        val page = currentPageState.page as? ArchiveExplorerPage ?: return
        mArchiveCoordinator.showAddEntriesDialog(
            provider = provider,
            page = page,
            selectedItems = mSelection.items.mapNotNull { it as? ArchiveExplorerItem },
            previousScrollY = currentPageState.scrollY,
            previousDirsCollapsed = currentPageState.dirsCollapsed,
            previousFilesCollapsed = currentPageState.filesCollapsed,
        )
    }


    private fun updateArchiveExtractionAction() {
        val page = currentPageState.page as? ArchiveExplorerPage
        val supported = page != null &&
            page.canExtractEntry &&
            mArchiveNavigationState?.provider?.canExtractEntries == true
        binding?.archiveExtractCurrent?.apply {
            isVisible = false
            isEnabled = supported &&
                !isInSelectionMode &&
                !mArchiveCoordinator.isExtracting &&
                !mArchiveCoordinator.isFilenameReindexing &&
                !mArchiveCoordinator.isMutating
            alpha = if (isEnabled) 1.0f else 0.38f
        }
        updateArchiveCreateDirectoryAction()
        updateArchiveAddEntriesAction()
        updateArchiveFilenameEncodingAction()
    }

    private fun updateArchiveCreateDirectoryAction() {
        val provider = mArchiveNavigationState?.provider
        val page = currentPageState.page as? ArchiveExplorerPage
        val supported = page != null &&
            page.canCreateChildren &&
            provider?.canCreateDirectory == true
        binding?.archiveCreateDirectory?.apply {
            isVisible = false
            isEnabled = supported &&
                !isInSelectionMode &&
                !mArchiveCoordinator.isExtracting &&
                !mArchiveCoordinator.isFilenameReindexing &&
                !mArchiveCoordinator.isMutating
            alpha = if (isEnabled) 1.0f else 0.38f
        }
    }

    private fun updateArchiveAddEntriesAction() {
        val provider = mArchiveNavigationState?.provider
        val page = currentPageState.page as? ArchiveExplorerPage
        val supported = page != null &&
            page.canAddChildren &&
            provider?.canAddEntries == true
        binding?.archiveAddEntries?.apply {
            isVisible = false
            isEnabled = supported &&
                !isInSelectionMode &&
                !mArchiveCoordinator.isExtracting &&
                !mArchiveCoordinator.isFilenameReindexing &&
                !mArchiveCoordinator.isMutating
            alpha = if (isEnabled) 1.0f else 0.38f
        }
    }

    private fun updateArchiveFilenameEncodingAction() {
        val provider = mArchiveNavigationState?.provider
        val supported = currentPageState.page is ArchiveExplorerPage &&
            provider?.filenameCharsetNames?.isNotEmpty() == true
        binding?.archiveFilenameEncoding?.apply {
            isVisible = false
            isEnabled = supported &&
                !isInSelectionMode &&
                !mArchiveCoordinator.isExtracting &&
                !mArchiveCoordinator.isFilenameReindexing &&
                !mArchiveCoordinator.isMutating
            alpha = if (isEnabled) 1.0f else 0.38f
        }
    }

    private fun updateProjectToolbarVisibility() {
        if (directoryOperationsBlocked || currentPageState.page is PrivilegedExplorerItem) {
            mProjectToolbar.visibility = GONE
        } else {
            mProjectToolbar.updateVisibility()
        }
    }

    fun setExplorer(rootPath: String?, currentPath: String) {
        setExplorer(Explorers.workspace(), ExplorerDirPage.createRoot(Objects.requireNonNullElseGet(rootPath, WorkingDirectoryUtils::path)), ExplorerDirPage.createRoot(currentPath))
    }

    private fun setRootPage(page: ExplorerPage) {
        clearSelection()
        setCurrentPageState(ExplorerPageState(page))
        refreshCurrentPage()
    }

    private fun setDefaultExplorer() {
        setExplorer(externalStoragePath, path)
    }

    private fun setCurrentPageState(pageState: ExplorerPageState, keepPathMenu: Boolean = false) {
        if (!keepPathMenu) mPathMenu?.dismiss()
        if (mPendingLocate != null && ExplorerShortcutClickPolicy.parentOf(mPendingLocate!!) != ExplorerFavoriteList.normalizePath(pageState.page?.path)) {
            mPendingLocate = null
        }
        mDirectoryAccessFailed = false
        mDirectoryNavigationPending = true
        mAccessErrorPanel = null
        mAutoCreateAttemptedPath = null
        mAutoCreateRequest?.dispose()
        mAutoCreateRequest = null
        binding?.explorerAccessError?.isVisible = false
        binding?.explorerItemList?.isVisible = false
        mProjectToolbar.clearProject()
        mProjectToolbar.visibility = GONE
        currentPageState = pageState
        mApplyPageStateScrollOnRefresh = true
        pageState.page?.let(::updatePathBar)
        updateArchiveExtractionAction()
        updateDirectoryAccessState()
    }

    internal fun refreshFromPathMenu() {
        if (currentPageState.page == null) return
        onRefresh()
    }

    /**
     * Tells the other panes of the page that a setting every list shows by changed here (hidden files, file extensions,
     * the sort order; docs/multi-column/ROADMAP.md P5.1, T11).
     * zh-CN: 告知页面上的其他栏, 此处修改了所有列表共用的显示设置 (隐藏文件, 扩展名, 排序; docs/multi-column/ROADMAP.md P5.1, T11).
     */
    internal fun notifyDisplaySettingsChanged() {
        columnHost?.onDisplaySettingsChanged(this)
    }

    /**
     * Shows the settings every list shows by again after another pane of the page changed them (P5.1).
     * zh-CN: 页面上的另一栏修改了共用的显示设置后, 按新设置重新显示 (P5.1).
     */
    internal fun applyDisplaySettings() {
        restoreSortConfig()
        notifyDataSetChanged()
        if (currentPageState.page != null) reload()
    }

    internal fun goBackFromPathMenu() {
        clearSelection()
        goBack()
    }

    internal fun canNavigateBackFromPathMenu() = mNavigationHistory.canGoBack || mArchiveNavigationState != null

    internal fun canSetCurrentAsWorkingDirectory(): Boolean {
        val page = currentPageState.page ?: return false
        return !directoryOperationsBlocked && page !is PrivilegedExplorerItem &&
            page.canSetAsWorkingDir() && File(page.path).let { it.isDirectory && it.canRead() && it.canWrite() }
    }

    internal fun showDirectoryAccessOptions() = mDirectoryAccessUi.showOptions()

    @get:VisibleForTesting
    internal val directoryAccessUiForTest get() = mDirectoryAccessUi

    private fun recordRecentDirectory(page: ExplorerPage?) {
        val path = ExplorerRecentRecordPolicy.directoryToRecord(
            recordsRecentItems, ExplorerRecentRecordPolicy.kindOf(page), page?.path, WorkingDirectoryUtils.path, mLastRecordedDirectory,
        ) ?: return
        mLastRecordedDirectory = path
        ExplorerKeys.recordRecentItem(path, directory = true)
    }

    /**
     * Records [item] as a recently opened file when this view records recent items (T8).
     * zh-CN: 此视图记录最近访问时, 把 [item] 记为最近打开的文件 (T8).
     */
    internal fun recordRecentFile(item: ExplorerItem) {
        val path = ExplorerRecentRecordPolicy.fileToRecord(recordsRecentItems, ExplorerRecentRecordPolicy.kindOf(item), item.path) ?: return
        ExplorerKeys.recordRecentItem(path, directory = false)
    }

    /**
     * Opens the file at [path] from the path menu (a favorite or a recent file) like a click on its row (D4).
     * zh-CN: 从路径菜单 (收藏或最近访问) 打开 [path] 处的文件, 等同单击文件行 (D4).
     */
    internal fun openFileShortcut(path: String) {
        val file = File(path)
        val item = ExplorerFileItem(file, ExplorerDirPage.createRoot(file.parent ?: "/"))
        mExplorerItemViewHost.openByDefaultClick(this, item)
    }

    /**
     * Adds [path] to the favorites and tells the user; a full list replaces the entry added first (appendix B Q6 (b)).
     * zh-CN: 把 [path] 加入收藏并提示; 已满时替换最早加入的一条 (附录 B Q6 (b)).
     */
    internal fun addFavorite(path: String, directory: Boolean) {
        val message = when (ExplorerKeys.editFavorites { it.add(path, directory, WorkingDirectoryUtils.path) }) {
            ExplorerFavoriteList.AddResult.ADDED, ExplorerFavoriteList.AddResult.ALREADY_ADDED -> context.getString(R.string.text_explorer_favorite_added)
            ExplorerFavoriteList.AddResult.REPLACED_OLDEST -> context.getString(R.string.text_explorer_favorites_limit_replaced, ExplorerFavoriteList.LIMIT)
            ExplorerFavoriteList.AddResult.WORKING_DIRECTORY, ExplorerFavoriteList.AddResult.INVALID_PATH -> null
        }
        message?.let { ViewUtils.showToast(context, it) }
    }

    internal fun removeFavorite(path: String) {
        if (ExplorerKeys.editFavorites { it.remove(path) }) ViewUtils.showToast(context, R.string.text_explorer_favorite_removed)
    }

    /**
     * A view holder of the file list for an entry of the favorites or the recent items in the path menu (D17), so that
     * the entry shows the same buttons and "More" menu as in the list.
     * zh-CN: 路径菜单中收藏夹或最近访问条目使用的文件列表 ViewHolder (D17), 让条目显示与文件列表相同的按钮与 "更多" 菜单.
     */
    internal fun createShortcutViewHolder(parent: ViewGroup, directory: Boolean): BindableViewHolder<Any> =
        onCreateViewHolder(LayoutInflater.from(parent.context), parent, if (directory) VIEW_TYPE_PAGE else VIEW_TYPE_ITEM)

    /**
     * "Go to file location" for an entry of the favorites or the recent items (D17 / T21): the parent directory opens,
     * and once it is listed the entry is scrolled to and highlighted ([ExplorerItemHighlighter], 1.5 s); a collapsed
     * category of the entry expands. An entry without a parent opens itself.
     * zh-CN: 收藏夹或最近访问条目的 "跳转到文件位置" (D17 / T21): 打开父目录, 列出后滚动到该条目并高亮 ([ExplorerItemHighlighter],
     * 1.5 秒); 条目所在分类处于收起状态时展开. 没有父目录的条目直接打开.
     */
    internal fun locateShortcut(path: String) {
        val parent = ExplorerShortcutClickPolicy.parentOf(path) ?: return navigateToPath(path)
        val target = ExplorerFavoriteList.normalizePath(path) ?: return
        val current = currentPageState.page?.path
        if (mArchiveNavigationState == null && ExplorerFavoriteList.normalizePath(current) == parent) {
            mPendingLocate = target
            if (!isRefreshing && !mDirectoryNavigationPending) applyPendingLocate()
            return
        }
        navigateToPath(parent)
        mPendingLocate = target
    }

    private fun applyPendingLocate() {
        val target = mPendingLocate ?: return
        mPendingLocate = null
        val page = currentPageState.page ?: return
        if (ExplorerShortcutClickPolicy.parentOf(target) != ExplorerFavoriteList.normalizePath(page.path)) return
        val manager = explorerItemManager
        val directoryPaths = (0 until manager.groupCount()).map { manager.getDirItem(it).path }
        val filePaths = (0 until manager.itemCount()).map { manager.getFileItem(it).path }
        val directoryIndex = ExplorerItemHighlighter.indexOf(directoryPaths, target)
        val directories = directoryIndex >= 0
        val index = if (directories) directoryIndex else ExplorerItemHighlighter.indexOf(filePaths, target)
        if (index < 0) {
            ViewUtils.showToast(context, context.getString(R.string.text_explorer_favorite_path_missing, target))
            return
        }
        if (directories && currentPageState.dirsCollapsed || !directories && currentPageState.filesCollapsed) {
            if (directories) currentPageState.dirsCollapsed = false else currentPageState.filesCollapsed = false
            notifyDataSetChanged()
        }
        val list = explorerItemListView ?: return
        val item = if (directories) manager.getDirItem(index) else manager.getFileItem(index)
        val position = mExplorerAdapter.getItemPosition(item, index)
        mItemHighlighter.start(target, SystemClock.uptimeMillis())
        (list.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(position, list.height / 3) ?: list.scrollToPosition(position)
        list.invalidate()
    }

    /** The path of the list row at [position], or null for a category or a stale position. zh-CN: 列表 [position] 处行的路径, 分类行或过期位置为 null. */
    private fun itemPathAt(position: Int): String? {
        val row = mExplorerAdapter.rowAtOrNull(position) as? ExplorerListRow.Entry ?: return null
        val manager = explorerItemManager
        return when {
            row.directories && row.index < manager.groupCount() -> manager.getDirItem(row.index).path
            !row.directories && row.index < manager.itemCount() -> manager.getFileItem(row.index).path
            else -> null
        }
    }

    // The highlight of a located entry (D17 / T21): drawn over its row while it fades, kept by path when the row is
    // bound again.
    // zh-CN: 定位条目的高亮 (D17 / T21): 渐隐期间绘制在其行上, 行重新绑定时按路径保持.
    private inner class LocateHighlightDecoration : RecyclerView.ItemDecoration() {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bounds = RectF()

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            if (mItemHighlighter.target == null) return
            val alpha = mItemHighlighter.alphaAt(SystemClock.uptimeMillis())
            if (alpha <= 0f) return
            paint.color = ColorUtils.setAlphaComponent(ThemeColorManager.colorPrimary, (HIGHLIGHT_ALPHA * alpha).toInt())
            val radius = resources.displayMetrics.density * 4
            for (index in 0 until parent.childCount) {
                val child = parent.getChildAt(index)
                if (!mItemHighlighter.matches(itemPathAt(parent.getChildAdapterPosition(child)))) continue
                bounds.set(child.left + child.translationX, child.top + child.translationY, child.right + child.translationX, child.bottom + child.translationY)
                c.drawRoundRect(bounds, radius, radius, paint)
            }
            parent.postInvalidateOnAnimation()
        }
    }

    /**
     * Copies the full path from the root to a segment of the path bar on a long press (D18); false for the segments
     * inside an archive, whose paths do not exist on the disk.
     * zh-CN: 长按路径栏的某一段时复制从根目录到该段的完整路径 (D18); 压缩包内的各段返回 false (其路径在磁盘上不存在).
     */
    private fun copyPathFromPathBar(path: String): Boolean {
        if (mArchiveNavigationState?.provider?.pageForPath(path) != null) return false
        ClipboardUtils.setClip(context, path)
        ViewUtils.showToast(context, context.getString(R.string.text_explorer_path_copied, path))
        return true
    }

    /**
     * The menu item "Add to favorites" / "Remove from favorites" of a file or directory row (P3.5): titled by the
     * current state, removed for the working directory, archive entries and privileged items.
     * zh-CN: 文件行与目录行菜单的 "收藏" / "取消收藏" (P3.5): 标题随当前状态切换, 工作目录, 压缩包条目与特权项不显示.
     */
    internal fun prepareFavoriteMenuItem(menu: Menu, item: ExplorerItem) {
        val menuItem = menu.findItem(R.id.action_favorite) ?: return
        val kind = ExplorerRecentRecordPolicy.kindOf(item)
        val path = ExplorerFavoriteList.normalizePath(item.path)
        if (kind != ExplorerRecentRecordPolicy.Kind.DIRECTORY && kind != ExplorerRecentRecordPolicy.Kind.FILE ||
            path == null || path == ExplorerFavoriteList.normalizePath(WorkingDirectoryUtils.path)
        ) {
            menu.removeItem(R.id.action_favorite)
            return
        }
        menuItem.setTitle(if (path in ExplorerKeys.favorites()) R.string.text_remove_from_favorites else R.string.text_add_to_favorites)
    }

    internal fun toggleFavorite(item: ExplorerItem) {
        val kind = ExplorerRecentRecordPolicy.kindOf(item)
        if (kind != ExplorerRecentRecordPolicy.Kind.DIRECTORY && kind != ExplorerRecentRecordPolicy.Kind.FILE) return
        if (item.path in ExplorerKeys.favorites()) removeFavorite(item.path) else addFavorite(item.path, kind == ExplorerRecentRecordPolicy.Kind.DIRECTORY)
    }

    private fun runAccessErrorAction(action: ExplorerAccessErrorPolicy.Action) = when (action) {
        ExplorerAccessErrorPolicy.Action.GRANT_PERMISSION -> mDirectoryAccessUi.requestAllFilesAccess()
        ExplorerAccessErrorPolicy.Action.REFRESH -> refreshFromPathMenu()
        ExplorerAccessErrorPolicy.Action.ACCESS_OPTIONS -> showDirectoryAccessOptions()
        ExplorerAccessErrorPolicy.Action.REOPEN_ARCHIVE -> reopenArchive()
        ExplorerAccessErrorPolicy.Action.GO_BACK -> goBackFromPathMenu()
    }

    /** The page is the stored working directory inside shared storage, read with standard access (D1 / D2). */
    private fun isAutoCreatableWorkingDirectory(page: ExplorerPage): Boolean {
        if (mDirectoryAccessMode != null || page is ArchiveExplorerPage || mArchiveNavigationState != null) return false
        val target = WorkingDirectoryAutoCreatePolicy.creatableTarget(WorkingDirectoryUtils.path, externalStoragePath) ?: return false
        return WorkingDirectoryAutoCreatePolicy.normalize(page.path) == target
    }

    private fun showAccessError(page: ExplorerPage, error: Throwable) {
        val failure = ExplorerDirectoryAccessUi.failureOf(error)
        val archiveState = mArchiveNavigationState
        val archivePage = (page as? ArchiveExplorerPage)?.takeIf { archiveState != null }
        val panel = ExplorerAccessErrorPolicy.resolve(
            ExplorerAccessErrorPolicy.Input(
                failure = failure,
                isWorkingDirectory = isAutoCreatableWorkingDirectory(page),
                hasStoragePermission = AllFilesAccessPermission(context).has(),
                isRestrictedPath = ExplorerStorageCatalog.isAndroidRestrictedPath(page.path),
                apiLevel = Build.VERSION.SDK_INT,
                isArchivePage = archivePage != null,
                isPrivileged = mDirectoryAccessMode != null,
            ),
        )
        mAccessErrorPanel = panel
        val binding = binding ?: return
        // A folder in an archive shows its location in the archive, not the synthetic session path (Q287 (a)).
        // zh-CN: 压缩包中的文件夹显示其在压缩包内的位置, 而不是合成的会话路径 (Q287 (a)).
        val location = if (archiveState != null && archivePage != null) {
            ExplorerAccessErrorPolicy.archiveLocation(archiveState.provider.rootPage.name, archiveFolderNames(archiveState.provider, archivePage))
        } else page.path
        binding.explorerAccessErrorMessage.text = ExplorerDirectoryAccessUi.errorMessage(context, location, panel, error)
        binding.explorerAccessPrimary.apply {
            setText(ExplorerDirectoryAccessUi.actionText(panel.primary))
            val color = ThemeColorManager.colorPrimary
            ViewCompat.setBackgroundTintList(this, ColorStateList.valueOf(color))
            setTextColor(if (ColorUtils.calculateLuminance(color) > 0.5) Color.BLACK else Color.WHITE)
        }
        binding.explorerAccessSecondary.setText(ExplorerDirectoryAccessUi.actionText(panel.secondary))
        binding.explorerAccessError.isVisible = true
    }

    // The path menu stays when the access method changes from it (D16 / T19): the path is the same, and the menu shows
    // the new method when its window gets the focus back.
    // zh-CN: 从路径菜单切换访问方式时菜单保留 (D16 / T19): 路径不变, 菜单窗口重新获得焦点时显示新的访问方式.
    internal fun setDirectoryAccessMode(mode: PrivilegedAccessMode?) {
        clearSelection()
        if (mArchiveNavigationState != null) closeArchiveNavigation(restorePrevious = true)
        saveCurrentScrollPosition()
        val previous = currentPageState
        val currentPath = previous.page?.path ?: return
        mDirectoryAccessMode = mode
        setCurrentPageState(ExplorerPageState(ExplorerDirPage.createRoot(currentPath)).also {
            it.scrollY = previous.scrollY
            it.scrollOffset = previous.scrollOffset
            it.dirsCollapsed = previous.dirsCollapsed
            it.filesCollapsed = previous.filesCollapsed
        }, keepPathMenu = true)
        refreshCurrentPage()
    }

    private fun updateDirectoryAccessState() {
        binding?.explorerAccessNotice?.apply {
            val privileged = currentPageState.page is PrivilegedExplorerItem
            val restricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                ExplorerStorageCatalog.isAndroidRestrictedPath(currentPageState.page?.path.orEmpty())
            isVisible = mArchiveNavigationState == null && (privileged || restricted)
            text = if (privileged) {
                directoryAccessLabel
            } else {
                context.getString(R.string.text_explorer_access_restricted)
            }
        }
        mOnArchiveModeStateChangeListener?.invoke(directoryOperationsBlocked)
        columnHost?.onCrossPaneTargetChanged(this)
    }

    /** Keeps navigation history when the floating explorer returns to the working directory. */
    fun navigateToDirectory(directory: String) = navigateToPath(directory)

    private fun updatePathBar(page: ExplorerPage) {
        binding?.explorerPathBar?.setSegments(createPathSegments(page))
    }

    private fun createPathSegments(page: ExplorerPage): List<ExplorerPathSegment> {
        val archiveState = mArchiveNavigationState
        if (archiveState != null && page is ArchiveExplorerPage) {
            return archiveState.sourceParentSegments + archiveState.provider.ancestors(page).map { archivePage ->
                val label = if (
                    archivePage.parent == null && archiveState.provider.shouldAnnotateFormat
                ) {
                    context.getString(
                        R.string.text_archive_format_path_segment,
                        archivePage.name,
                        archiveState.provider.formatDisplayName,
                    )
                } else {
                    archivePage.name
                }
                ExplorerPathSegment(label, archivePage.path)
            }
        }
        return createPathSegments(page.path)
    }

    private fun createPathSegments(currentPath: String): List<ExplorerPathSegment> {
        findSampleRootPath(currentPath)?.let { sampleRootPath ->
            val workspaceSegments = ExplorerPathSegmentBuilder.build(
                currentPath = path,
                rootPath = externalStoragePath,
                rootLabel = context.getString(R.string.term_internal_strorage),
            )
            val sampleSegments = ExplorerPathSegmentBuilder.build(
                currentPath = currentPath,
                rootPath = sampleRootPath,
                rootLabel = context.getString(R.string.text_sample),
            )
            return workspaceSegments + sampleSegments
        }

        if (ExplorerPathSegmentBuilder.isSameOrDescendant(currentPath, externalStoragePath)) {
            return ExplorerPathSegmentBuilder.build(
                currentPath = currentPath,
                rootPath = externalStoragePath,
                rootLabel = context.getString(R.string.term_internal_strorage),
            )
        }

        val configuredRoot = mExplorerRootPath
            ?.takeIf { ExplorerPathSegmentBuilder.isSameOrDescendant(currentPath, it) }
        val displayRoot = configuredRoot ?: ExplorerPathSegmentBuilder.filesystemRoot(currentPath)
        return ExplorerPathSegmentBuilder.build(
            currentPath = currentPath,
            rootPath = displayRoot,
            rootLabel = ExplorerPathSegmentBuilder.labelForPath(displayRoot),
        )
    }

    private fun findSampleRootPath(currentPath: String): String? {
        val workspaceProvider = Explorers.Providers.workspace()
        if (mExplorer?.provider !== workspaceProvider) return null

        var directory: File? = File(currentPath)
        while (directory != null && workspaceProvider.isInSampleDir(directory)) {
            if (workspaceProvider.isCurrentSampleDir(directory)) return directory.path
            directory = directory.parentFile
        }
        return null
    }

    internal fun navigateToPath(targetPath: String) {
        val archiveState = mArchiveNavigationState
        if (archiveState != null) {
            val archivePage = archiveState.provider.pageForPath(targetPath)
            if (archivePage != null) {
                if (archivePage.path == currentPage.path) return
                clearSelection()
                saveCurrentPageIntoHistory()
                setCurrentPageState(ExplorerPageState(archivePage))
                refreshCurrentPage()
                return
            }
            closeArchiveNavigation(restorePrevious = true)
            if (targetPath == currentPage.path) return
        }
        if (targetPath == currentPage.path) return
        clearSelection()
        // After leaving an archive, the list can still display archive rows until refresh completes.
        // Keep the saved outer-page scroll position instead of reading that obsolete layout.
        // zh-CN: 刚退出压缩包时列表可能仍显示压缩包条目, 此时保留外部页面已保存的滚动位置.
        if (archiveState == null) saveCurrentScrollPosition()
        mNavigationHistory.recordNavigation(currentPageState)
        setCurrentPageState(ExplorerPageState(ExplorerDirPage.createRoot(targetPath)))
        refreshCurrentPage()
    }

    private fun saveCurrentScrollPosition() {
        // The previous page's rows may still be visible during an asynchronous navigation.
        // zh-CN: 异步导航尚未应用新页面时, 列表中的滚动位置仍属于上一个页面.
        if (mApplyPageStateScrollOnRefresh) return
        val layoutManager = mGridLayoutManager ?: return
        // @Overwrite by SuperMonster003 on Apr 3, 2023.
        //  ! Should be "first" instead of "last".
        //  ! zh-CN: 应该是 "first" 而非 "last".
        //  # mCurrentPageState.scrollY = layoutManager.findLastCompletelyVisibleItemPosition();
        // The first visible row and its offset (docs/multi-column/ROADMAP.md P10.1): the first completely visible one alone
        // put the list at the top of that row, losing the row above it that was partly in sight.
        // zh-CN: 首个可见行及其偏移 (docs/multi-column/ROADMAP.md P10.1): 仅记首个完整可见行时, 列表会停在该行的顶部, 丢掉其上方部分可见的行.
        val place = layoutManager.place
        currentPageState.scrollY = place?.position ?: 0
        currentPageState.scrollOffset = place?.offset ?: 0
    }

    private fun enterChildPage(childPage: ExplorerPage) {
        clearSelection()
        setCurrentPageState(ExplorerPageState(childPage))
        refreshCurrentPage()
    }

    fun setOnItemOperateListener(onItemOperateListener: OnItemOperateListener?) {
        mOnItemOperateListener = onItemOperateListener
    }

    fun setOnProjectToolbarOperateListener(onOperateListener: OnOperateListener?) {
        mProjectToolbar.setOnOperateListener(onOperateListener)
    }

    fun setOnProjectToolbarClickListener(onClickListener: OnClickListener?) {
        mProjectToolbar.setOnClickListener(onClickListener)
    }

    fun canGoBack(): Boolean {
        return isInSelectionMode || mNavigationHistory.canGoBack || mArchiveNavigationState != null
    }

    fun goBack() {
        if (isInSelectionMode) {
            clearSelection()
            return
        }
        if (mNavigationHistory.canGoBack) {
            saveCurrentScrollPosition()
            val previousPage = mNavigationHistory.goBack(currentPageState) ?: return
            setCurrentPageState(previousPage)
            refreshCurrentPage()
        } else {
            closeArchiveNavigation(restorePrevious = true)
        }
    }

    fun canGoForward(): Boolean = mNavigationHistory.canGoForward

    fun goForward() {
        if (!mNavigationHistory.canGoForward) return
        clearSelection()
        saveCurrentScrollPosition()
        val nextPage = mNavigationHistory.goForward(currentPageState) ?: return
        setCurrentPageState(nextPage)
        refreshCurrentPage()
    }

    fun saveViewStates() {
        saveExplorerState()
        savePageState()
    }

    fun restoreViewStates() {
        restoreExplorerState()
        restorePageState()
    }

    private fun saveSortConfig() {
        explorerItemManager.saveSortConfig()
    }

    private fun restoreSortConfig() {
        explorerItemManager.restoreSortConfig()
    }

    private fun savePageState() {
        saveCurrentScrollPosition()
        val pageState = mArchiveNavigationState?.previousPageState ?: currentPageState
        pageState.toStoredState()?.let { ExplorerViewStateStore.savePage(it, paneIndex) }
    }

    private fun restorePageState() {
        ExplorerViewStateStore.restorePage(paneIndex)?.let { page ->
            currentPageState.scrollY = page.scrollPosition
            currentPageState.scrollOffset = page.scrollOffset
            currentPageState.dirsCollapsed = page.directoriesCollapsed
            currentPageState.filesCollapsed = page.filesCollapsed
        }
    }

    private fun saveExplorerState() {
        val archiveState = mArchiveNavigationState
        val persistentPageState = archiveState?.previousPageState ?: currentPageState
        val persistentHistory = archiveState?.previousHistory ?: mNavigationHistory.backwardEntries
        val currentPath = persistentPageState.page?.path ?: return
        val rootPath = archiveState?.previousRootPath
            ?: if (persistentHistory.isEmpty()) path else persistentHistory.first().page!!.path
        ExplorerViewStateStore.saveExplorer(
            currentPath,
            rootPath,
            persistentHistory.mapNotNull { it.toStoredState() },
            paneIndex,
        )
    }

    private fun restoreExplorerState() {
        val stored = ExplorerViewStateStore.restoreExplorer(paneIndex)
        if (stored.currentPath != null) {
            setExplorer(stored.rootPath, stored.currentPath)
        } else {
            setDefaultExplorer()
        }
        mNavigationHistory.restore(stored.history.map { it.toPageState() })
    }

    fun canGoUp(): Boolean {
        return parentPage() != null
    }

    fun goUp() {
        val parent = parentPage() ?: return
        enterDirectChildPage(parent)
    }

    private fun parentPage(): ExplorerPage? {
        val page = currentPageState.page ?: return null
        val archiveState = mArchiveNavigationState
        if (page is ArchiveExplorerPage) {
            return page.parentId?.let { parentId ->
                archiveState?.provider?.ancestors(page)
                    ?.firstOrNull { it.entryId == parentId }
            }
        }

        val workspaceProvider = Explorers.Providers.workspace()
        val nextPagePath = if (
            mExplorer?.provider === workspaceProvider &&
            workspaceProvider.isCurrentSampleDir(page.toScriptFile())
        ) {
            path
        } else {
            File(page.path).parent
        }
        return nextPagePath?.takeUnless { it == page.path }?.let(ExplorerDirPage::createRoot)
    }

    fun saveCurrentPageIntoHistory() {
        saveCurrentScrollPosition()
        mNavigationHistory.recordNavigation(currentPageState)
    }

    fun setDirectorySpanSize(directorySpanSize: Int) {
        mDirectorySpanSize = directorySpanSize
    }

    fun setFilter(filter: ((ExplorerItem) -> Boolean)?) {
        clearSelection()
        mFilter = filter
        reload()
    }

    fun reload() {
        clearSelection()
        refreshCurrentPage()
    }

    fun sort(sortType: Int, isDir: Boolean, isFileSortedAscending: Boolean) {
        isRefreshing = true

        val explorerItemListCallable = Callable {
            if (isDir) {
                explorerItemManager.sortDirs(sortType, isFileSortedAscending)
            } else {
                explorerItemManager.sortFiles(sortType, isFileSortedAscending)
            }
            explorerItemManager
        }
        Observable.fromCallable(explorerItemListCallable)
            .subscribeOn(Schedulers.computation())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe {
                notifyDataSetChanged()
                isRefreshing = false
                saveSortConfig()
                notifyDisplaySettingsChanged()
            }
    }

    private fun positionOfCategoryFile() = mExplorerAdapter.positionOfFileCategory

    private fun listsPath(path: String?): Boolean {
        path ?: return false
        val manager = explorerItemManager
        return (0 until manager.groupCount()).any { manager.getDirItem(it).path == path } ||
            (0 until manager.itemCount()).any { manager.getFileItem(it).path == path }
    }

    private fun refreshCurrentPage() {
        val explorer = mExplorer ?: return
        val pageState = currentPageState
        val page = pageState.page ?: return

        // Cancel the previous refresh to prevent multiple concurrent iterators on mutable data.
        // zh-CN: 取消上一次刷新, 防止对可变数据产生多个并发迭代器.
        mRefreshDisposable?.dispose()
        isRefreshing = true

        val accessMode = mDirectoryAccessMode
        // A privileged history entry may become directly readable again after permissions change.
        val ordinaryPage = if (page is PrivilegedExplorerItem) ExplorerDirPage.createRoot(page.path) else page
        val ordinaryFetch = explorer.fetchChildren(ordinaryPage)
        val fetch: Single<ExplorerPage> = if (accessMode != null && page !is ArchiveExplorerPage && findSampleRootPath(page.path) == null) {
            val privilegedFetch = Single.fromCallable { PrivilegedExplorerAccess.listDirectory(page.path, accessMode) }
                .subscribeOn(Schedulers.io())
            // Explicitly choosing an access mode also determines which process performs operations.
            // Do not mix local File capabilities with entries returned by the authorized reader.
            privilegedFetch
        } else {
            ordinaryFetch
        }
        mRefreshDisposable = fetch
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .flatMapObservable { fetchedPage: ExplorerPage? ->
                if ((pageState.page is PrivilegedExplorerItem) != (fetchedPage is PrivilegedExplorerItem)) {
                    mApplyPageStateScrollOnRefresh = true
                }
                pageState.page = fetchedPage

                // Snapshot the iterable to avoid ConcurrentModificationException during iteration.
                // zh-CN: 对可迭代对象做快照, 避免迭代期间被修改触发 ConcurrentModificationException.
                val snapshot: List<ExplorerItem> = fetchedPage?.toList() ?: emptyList()

                Observable.fromIterable(snapshot)
            }
            .filter { item -> (item !is PrivilegedExplorerItem && item !is ArchiveExplorerItem) || ExplorerKeys.isHiddenFilesShown || !item.name.startsWith('.') }
            .filter { f: ExplorerItem -> mFilter == null || mFilter!!.invoke(f) }
            .collectInto(explorerItemManager.cloneConfig(), ExplorerItemManager::add)
            .observeOn(Schedulers.computation())
            .doOnSuccess(ExplorerItemManager::sort)
            .map { newManager -> newManager to ExplorerRefreshDiffer.buildMetadata(newManager) }
            .observeOn(AndroidSchedulers.mainThread())
            .doFinally {
                // Always end the refreshing state even when errors happen.
                // zh-CN: 无论成功或失败都要结束刷新状态.
                if (currentPageState === pageState && mExplorer === explorer) isRefreshing = false
            }
            .subscribe({ (newManager, newMeta) ->
                if (currentPageState !== pageState || mExplorer !== explorer) return@subscribe
                mDirectoryAccessFailed = false
                mDirectoryNavigationPending = false
                mAccessErrorPanel = null
                mAutoCreateAttemptedPath = null
                binding?.explorerAccessError?.isVisible = false
                binding?.explorerItemList?.isVisible = true
                updateDirectoryAccessState()
                updateProjectToolbarVisibility()
                recordRecentDirectory(pageState.page)
                columnHost?.onDirectoryLoaded(this@ExplorerView)
                val oldManager = explorerItemManager
                val oldMeta = mRefreshMetaByPath
                val applyPageStateScroll = mApplyPageStateScrollOnRefresh
                mApplyPageStateScrollOnRefresh = false
                explorerItemManager = newManager
                mRefreshMetaByPath = newMeta
                if (applyPageStateScroll) {
                    // Page navigation or state restore: repopulate fully and anchor the layout
                    // at the recorded position within the same pass (no post-layout jump).
                    // zh-CN: 页面导航或状态恢复: 全量填充并在同一次布局中锚定记录的滚动位置,
                    // 避免先按顶部布局再跳转造成的可见闪动.
                    notifyDataSetChanged()
                    scrollToPositionImmediately()
                } else {
                    notifyRefreshedInPlace(oldManager, oldMeta, newManager, newMeta)
                }
                applyPendingLocate()
            }, { e ->
                if (currentPageState !== pageState || mExplorer !== explorer) return@subscribe
                Log.e(LOG_TAG, "refreshCurrentPage() failed", e)
                // D1 c: a missing working directory is created silently when the access is there, without showing a
                // panel first; a second failure for the same page falls through to the panel.
                // zh-CN: D1 c: 已有权限而工作目录缺失时静默创建, 不先显示面板; 同一页面再次失败时才显示面板.
                if (ExplorerAccessErrorPolicy.shouldCreateSilently(
                        failure = ExplorerDirectoryAccessUi.failureOf(e),
                        isWorkingDirectory = isAutoCreatableWorkingDirectory(page),
                        hasStoragePermission = AllFilesAccessPermission(context).has(),
                        alreadyAttempted = mAutoCreateAttemptedPath == page.path,
                    )
                ) {
                    mAutoCreateAttemptedPath = page.path
                    mAutoCreateRequest?.dispose()
                    mAutoCreateRequest = WorkingDirectoryUtils.ensureExists(context) {
                        mAutoCreateRequest = null
                        if (currentPageState === pageState && mExplorer === explorer && isAttachedToWindow) refreshCurrentPage()
                    }
                    return@subscribe
                }
                clearSelection()
                explorerItemManager = explorerItemManager.cloneConfig()
                mRefreshMetaByPath = emptyMap()
                notifyDataSetChanged()
                mDirectoryAccessFailed = true
                mDirectoryNavigationPending = false
                binding?.explorerItemList?.isVisible = false
                showAccessError(page, e)
                updateDirectoryAccessState()
                updateProjectToolbarVisibility()
            })
    }

    private fun notifyRefreshedInPlace(
        oldManager: ExplorerItemManager,
        oldMeta: Map<String, Long>,
        newManager: ExplorerItemManager,
        newMeta: Map<String, Long>,
    ) {
        val dispatched = ExplorerRefreshDiffer.dispatch(
            oldManager = oldManager,
            oldMetadata = oldMeta,
            newManager = newManager,
            newMetadata = newMeta,
            directoriesCollapsed = currentPageState.dirsCollapsed,
            filesCollapsed = currentPageState.filesCollapsed,
            adapter = mExplorerAdapter,
        )
        if (!dispatched) notifyDataSetChanged()
    }
    private fun scrollToPositionSmoothly() {
        val recyclerView = explorerItemListView ?: return
        val layoutManager = recyclerView.layoutManager
        val position = currentPageState.scrollY

        val smoothScroller: RecyclerView.SmoothScroller = object : LinearSmoothScroller(context) {
            override fun getVerticalSnapPreference(): Int {
                return SNAP_TO_START
            }
        }.apply { targetPosition = position }

        when (layoutManager) {
            null -> recyclerView.smoothScrollToPosition(position)
            is GridLayoutManager -> layoutManager.startSmoothScroll(smoothScroller)
            is LinearLayoutManager -> layoutManager.startSmoothScroll(smoothScroller)
            else -> layoutManager.startSmoothScroll(smoothScroller)
        }
    }

    private fun scrollToPositionImmediately() {
        val position = currentPageState.scrollY
        val last = mExplorerAdapter.itemCount - 1
        // The directory may have become shorter since. zh-CN: 目录此后可能变短.
        val place = if (position <= last) PlaceKeepingGridLayoutManager.Place(position, currentPageState.scrollOffset) else PlaceKeepingGridLayoutManager.Place(last.coerceAtLeast(0), 0)
        mGridLayoutManager?.restore(place)
    }


    class ExplorerPageState {

        var page: ExplorerPage? = null

        @JvmField
        var dirsCollapsed: Boolean = false

        @JvmField
        var filesCollapsed: Boolean = false

        // The first visible row and its top from the top of the list in pixels (docs/multi-column/ROADMAP.md P10.1).
        // zh-CN: 首个可见行, 及其顶部距列表顶部的像素 (docs/multi-column/ROADMAP.md P10.1).
        var scrollY: Int = 0
        var scrollOffset: Int = 0

        constructor()

        constructor(page: ExplorerPage) {
            this.page = page
        }

    }

    private fun ExplorerPageState.toStoredState(): ExplorerStoredPageState? {
        val pagePath = page?.path ?: return null
        return ExplorerStoredPageState(pagePath, scrollY, dirsCollapsed, filesCollapsed, scrollOffset)
    }

    private fun ExplorerStoredPageState.toPageState(): ExplorerPageState {
        return ExplorerPageState(ExplorerDirPage.createRoot(path)).also { state ->
            state.scrollY = scrollPosition
            state.scrollOffset = scrollOffset
            state.dirsCollapsed = directoriesCollapsed
            state.filesCollapsed = filesCollapsed
        }
    }

    interface OnItemClickListener {
        fun onItemClick(view: View?, item: ExplorerItem)
    }

    interface OnItemOperateListener {
        fun onItemOperated(item: ExplorerItem)
    }

    interface OnSelectionToolbarStateChangeListener {
        fun onSelectionToolbarStateChanged(shown: Boolean)
    }

    /**
     * Lets the back key navigate this explorer inside [dialog] first, then dismiss the dialog on a second press.
     * Moved from `DialogUtils.adaptToExplorer` so that `DialogUtils` does not reference explorer pages (inrt-slim P4.2).
     * zh-CN: 让返回键先在 [dialog] 内的本浏览器中后退, 再按一次才关闭对话框. 从 `DialogUtils.adaptToExplorer` 移来,
     * 使 `DialogUtils` 不再引用浏览器页面 (inrt-slim P4.2).
     */
    fun adaptDialog(dialog: MaterialDialog): MaterialDialog {
        val time = object {
            var lastPressed = 0L
            val minPressInterval = 1000L
        }

        return BackCompat.installDialogBackHandler(
            dialog = dialog,
            // Overlay dialog priority is inferred automatically by context.
            // zh-CN: Overlay/普通对话框优先级由 context 自动推断.
            priority = BackCompat.inferDialogPriority(dialog),
            // Always consumes the event, so the fallback will never be reached.
            // zh-CN: 事件总是会消费, fallback 实际永不可达.
            fallback = BackCompat.Fallback.NOOP,
            legacyKeyListener = true,
        ) { di ->
            if (canGoBack()) {
                goBack()
                return@installDialogBackHandler true
            }
            val now = System.currentTimeMillis()
            if (now - time.lastPressed >= time.minPressInterval) {
                time.lastPressed = now
                ViewUtils.showSnack(this@ExplorerView, R.string.text_press_again_to_dismiss_dialog)
                return@installDialogBackHandler true
            }
            di.dismiss()
            return@installDialogBackHandler true
        }
    }

    companion object {
        private const val LOG_TAG = "ExplorerView"
        private const val PLUGIN_ACTION_MENU_ORDER_START = 1_000

        // The opacity of the highlight of a located entry at its start (0 - 255). zh-CN: 定位条目高亮起始时的不透明度 (0 - 255).
        private const val HIGHLIGHT_ALPHA = 0x5C

        private const val SELECTION_ACTION_COPY = "copy"
        private const val SELECTION_ACTION_MOVE = "move"
        private const val SELECTION_ACTION_COPY_TO_OTHER_PANE = "copy-to-other-pane"
        private const val SELECTION_ACTION_MOVE_TO_OTHER_PANE = "move-to-other-pane"
        private const val SELECTION_ACTION_DELETE = "delete"
        private const val SELECTION_ACTION_EXTRACT = "extract"
        private const val SELECTION_ACTION_COPY_PATH = "copy-path"
        private const val SELECTION_ACTION_PLUGIN_PREFIX = "plugin:"

        // Upper bound for diff-based refresh dispatching; larger snapshots fall back to
        // a full rebind to keep the main-thread diff cost negligible.
        // zh-CN: 差量刷新的行数上限, 超出时回退全量重绑定, 确保主线程差量计算开销可忽略.

        protected const val VIEW_TYPE_ITEM: Int = ExplorerRowViewType.ITEM
        protected const val VIEW_TYPE_PAGE: Int = ExplorerRowViewType.PAGE

        // @Hint by Stardust (https://github.com/hyb1996) on Aug 20, 2017.
        //  ! Category 是类别, 例如 "文件", "文件夹" 这样的文本.
        protected const val VIEW_TYPE_CATEGORY: Int = ExplorerRowViewType.CATEGORY

        fun clearViewStates() {
            ExplorerViewStateStore.clear()
        }

        fun getPrefKey(key: String): String = ExplorerViewStateStore.prefKey(key)

    }

    private fun ExplorerProjectToolbar.updateVisibility() {
        if (!isProjectRecognitionEnabled || !ProjectConfig.isProject(currentPage)) {
            clearProject()
            return
        }
        if (!trySetProject(currentPage.toScriptFile())) return
        visibility = if (isInSelectionMode) {
            INVISIBLE
        } else {
            VISIBLE
        }
    }

}
