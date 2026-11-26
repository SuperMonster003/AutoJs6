package org.autojs.autojs.core.plugin.center

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.core.pref.StateKey
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.barcode.BarcodePluginHost
import org.autojs.autojs.core.plugin.center.category.PluginCenterCategoryController
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchAction
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchActions
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchFacts
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchRun
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchUninstall
import org.autojs.autojs.core.plugin.center.selection.PluginCenterSelection
import org.autojs.autojs.core.plugin.center.selection.PluginCenterSelectionToolbar
import org.autojs.autojs.core.plugin.center.selection.PluginCenterSelectionToolbarState
import org.autojs.autojs.core.plugin.center.update.PluginUpdatableSet
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAll
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAllBanner
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAllDialog
import org.autojs.autojs.core.plugin.nativealign.NativePageSize
import org.autojs.autojs.core.plugin.docs.OfflineDocsPluginHost
import org.autojs.autojs.core.plugin.batchrename.BatchRenamePluginHost
import org.autojs.autojs.core.plugin.epub.EpubPluginHost
import org.autojs.autojs.core.plugin.pdf.PdfPluginHost
import org.autojs.autojs.core.plugin.terminal.TerminalPluginHost
import org.autojs.autojs.core.plugin.terminal.ThreeShellTerminalOfficialPlugin
import org.autojs.plugin.explorer.api.ExplorerActionPluginActions
import org.autojs.autojs.core.plugin.gallery.GalleryPluginHost
import org.autojs.autojs.core.plugin.mail.MailPluginHost
import org.autojs.autojs.core.plugin.agent.ThreeStoveAgentPluginHost
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentIds
import org.autojs.autojs.core.plugin.mcp.McpServerPluginHost
import org.autojs.autojs.core.plugin.mediainfo.MediainfoPluginHost
import org.autojs.autojs.core.plugin.ocr.OcrPluginHost
import org.autojs.autojs.core.plugin.screencolorpicker.ScreenColorPickerPluginHost
import org.autojs.autojs.core.plugin.text.OpenccPluginHost
import org.autojs.autojs.core.plugin.text.Pinyin4jPluginHost
import org.autojs.autojs.core.plugin.text.PinyinPluginHost
import org.autojs.autojs.core.plugin.tool.PluginToolProviderHost
import org.autojs.autojs.core.plugin.yolo.YoloPluginHost
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.common.NotAskAgainDialog
import org.autojs.autojs.ui.widget.ColumnGridDividers
import org.autojs.autojs.ui.widget.ColumnGridLayoutManager
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnPinch
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.FragmentPluginCenterBinding
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract
import org.autojs.plugin.opencv.api.OpenCvPluginContract
import org.autojs.plugin.tool.api.PluginToolContract
import org.autojs.plugin.yolo.api.YoloContract

class PluginCenterFragment : Fragment(R.layout.fragment_plugin_center) {

    private var _binding: FragmentPluginCenterBinding? = null
    private val binding get() = _binding!!

    private val vm: PluginCenterViewModel by viewModels()
    private lateinit var adapter: PluginCenterItemAdapter
    private lateinit var listSubmitter: PluginCenterFrameChunkedListSubmitter<PluginCenterItem>
    private lateinit var itemViewPreloader: PluginCenterItemViewPreloader
    private lateinit var contextRef: Context

    private var pkgReceiver: BroadcastReceiver? = null

    // Job for delaying the display of empty state hint.
    // zh-CN: 用于延迟显示空态提示的 Job.
    private var emptyHintJob: Job? = null

    // Job for debouncing package change refresh during replacing install/update.
    // zh-CN: 用于在替换安装/更新期间对包变更刷新进行去抖的 Job.
    private var pkgChangeRefreshJob: Job? = null

    private var isFirstEnter: Boolean = true
    private val resumeRefreshPolicy = PluginCenterResumeRefreshPolicy()
    private var latestIndexLoaded: Boolean = false
    private var lastNightModeEnabled: Boolean? = null
    private var nightModeRefreshJob: Job? = null
    private var swipeRefreshIndicatorJob: Job? = null

    // Latest full list from ViewModel (unfiltered).
    // zh-CN: 来自 ViewModel 的最新完整列表 (未过滤).
    private var latestFullItems: List<PluginCenterItem> = emptyList()
    private var pendingInitialRenderItems: List<PluginCenterItem>? = null
    private var isInitialViewportReady = false

    // Current query used by UI filtering, null means "no filtering".
    // zh-CN: 当前用于 UI 过滤的查询串, null 表示 "不做过滤".
    private var currentQuery: String? = null

    private var sourceScope: PluginIndexSource? = null
    private var variantDisplayMode: PluginVariantDisplayMode = PluginVariantDisplayMode.STANDARD
    private val isScopedLibraryMode: Boolean
        get() = sourceScope != null

    // The "Deferred plugins" page (plugin-center P23.2): rows that cannot install, a notice on top, no pins.
    // zh-CN: "暂缓的插件" 页面 (plugin-center P23.2): 行不能安装, 顶部有说明, 没有置顶.
    private val isDeferredPage: Boolean
        get() = variantDisplayMode == PluginVariantDisplayMode.DEFERRED

    /**
     * How many deferred plugins the menu item "Deferred plugins (N)" counts, null while unknown (plugin-center P23.2).
     * zh-CN: 菜单项 "暂缓的插件 (N)" 统计的暂缓插件数, 未知时为 null (plugin-center P23.2).
     */
    val deferredCount: Int? get() = vm.deferredCount.value

    private lateinit var currentSort: Sort
    private var currentFilterState = PluginFilterStore.defaultFilterState()
    private val sortPolicy = PluginCenterSortPolicy()
    private val actionPositionPolicy = PluginCenterActionPositionPolicy()
    private var categoryController: PluginCenterCategoryController? = null

    // This page carries the installations of finished downloads while its list is shown (plugin-center D5, P2.4).
    // zh-CN: 列表显示期间本页面承载下载完成后的安装 (plugin-center D5, P2.4).
    private var installHost: AutoCloseable? = null

    // "Update all" (plugin-center P5.3, D8): the plugins it offers, counted by the banner on top of the list and by the menu
    // item of Plugin Center; the open checklist is dismissed with the view.
    // zh-CN: "全部更新" (plugin-center P5.3, D8): 它提供的插件, 由列表顶部的横幅与插件中心的菜单项计数; 打开的清单随视图关闭.
    private var updateAllBanner: PluginUpdateAllBanner? = null
    private var updatableEntries: List<PluginUpdatableSet.Entry> = emptyList()
    private var updateAllChecklist: PluginUpdateAllDialog? = null

    /** How many plugins "Update all" offers now (the banner and the menu item). zh-CN: "全部更新" 当前提供的插件数 (横幅与菜单项). */
    val updatableCount: Int get() = updatableEntries.size

    // The selection of the list and its toolbar (plugin-center P25); the "Deferred plugins" page has none (T121). The
    // plugins it can select are those of the list last rendered, all of them even while its chunks are still submitted.
    // zh-CN: 列表的选择及其工具栏 (plugin-center P25); "暂缓的插件" 页面没有 (T121). 可选择的插件是最近一次渲染的列表中的插件,
    // 即使其分块仍在提交中也包括全部.
    private val selection = PluginCenterSelection()
    private var selectionToolbar: PluginCenterSelectionToolbar? = null
    private var selectableItems: List<PluginCenterItem> = emptyList()

    // The selection saved with the page, restored on the first list rendered after a recreation (T122).
    // zh-CN: 随页面保存的选择, 在重建后第一次渲染列表时恢复 (T122).
    private var selectionToRestore: List<String>? = null

    // The batch action going on (T126 - T128) and what its failures left for the summary (Q226).
    // zh-CN: 正在进行的批量操作 (T126 - T128), 以及其失败留给汇总的内容 (Q226).
    private var batchRun: PluginCenterBatchRun? = null
    private val batchEnableFailures = HashMap<String, Throwable>()
    private val batchFailureMessages = HashMap<String, String>()

    // The confirmation of uninstalling or hiding while it shows (Q224, Q225). zh-CN: 卸载或隐藏的确认框 (显示期间; Q224, Q225).
    private var batchPrompt: MaterialDialog? = null

    // The summary of a batch action with failures while it shows (Q226). zh-CN: 有失败时的批量操作汇总框 (显示期间; Q226).
    private var batchSummaryDialog: MaterialDialog? = null

    /** What the last batch action did, as its summary told; tests read it. zh-CN: 上一次批量操作的结果 (同其汇总); 供测试读取. */
    @VisibleForTesting
    internal var lastBatchReport: BatchReport? = null
        private set

    internal data class BatchReport(val action: PluginCenterBatchAction, val summary: PluginCenterBatchRun.Summary, val notApplicable: Int)

    /**
     * Called when a selection starts or ends: the page then handles Back (T124) and the Plugins tab hides its floating
     * button meanwhile (T125).
     * zh-CN: 选择开始或结束时调用: 此时页面处理返回键 (T124), "插件" 标签在选择期间隐藏其悬浮按钮 (T125).
     */
    var onSelectionActiveChanged: ((Boolean) -> Unit)? = null
    private var notifiedSelectionActive = false

    // The pinch of the list and its floating bar (docs/multi-column/ROADMAP.md P3.2); not on the "Deferred plugins" page (T27).
    // zh-CN: 列表的双指缩放及其浮动条 (docs/multi-column/ROADMAP.md P3.2); "暂缓的插件" 页面没有 (T27).
    private var multiColumnPinch: MultiColumnPinch? = null

    /**
     * Views of the host that the floating bar of the multi-column settings keeps above while they show: the Plugins tab
     * gives its floating button (T9).
     *
     * zh-CN: 宿主中多栏显示浮动条在其显示期间要避让到其上方的视图: "插件" 标签给出其悬浮按钮 (T9).
     */
    var multiColumnObstacles: () -> List<View?> = { emptyList() }

    /** The pinch of the list and its floating bar; tests read it. zh-CN: 列表的双指缩放及其浮动条; 供测试读取. */
    internal val multiColumnPinchForTest: MultiColumnPinch? get() = multiColumnPinch

    /** Whether plugins are selected; tests read it. zh-CN: 是否有插件被选中; 供测试读取. */
    internal val isSelecting: Boolean get() = selection.isActive

    private val rowSelection = object : PluginCenterRowSelection {
        override val isActive: Boolean get() = selection.isActive
        override fun isSelected(packageName: String): Boolean = selection.isSelected(packageName)
        override fun onLongPress(item: PluginCenterItem) {
            selectionToolbar?.blockListScroll()
            selection.enter(item)
        }

        override fun onToggle(item: PluginCenterItem) = selection.toggle(item)
    }

    private val batchFacts = object : PluginCenterBatchFacts {
        override fun hasUpdate(item: PluginCenterItem): Boolean =
            PluginUpdatableSet.isOffered(item) { PluginUpdateCheckStore.isEnabled(it, defaultEnabled = true) }

        override fun canInstall(item: PluginCenterItem): Boolean {
            if (PluginCenterRowDownloadPolicy.releaseOf(item) == null) return false
            val state = downloadStateOf(item)
            return state is PluginDownloadState.Idle || state is PluginDownloadState.Failed
        }

        override fun hasLauncherEntry(item: PluginCenterItem): Boolean = PluginLauncherIconController.hasLauncherEntry(contextRef, item.packageName)
        override fun isLauncherIconShown(item: PluginCenterItem): Boolean = PluginLauncherIconController.isShown(contextRef, item.packageName)
        override val isAutoCheckEnabledGlobally: Boolean get() = PluginOnlineSettingsStore.isAutoCheckUpdatesEnabled()
        override fun isAutoCheckEnabled(item: PluginCenterItem): Boolean = PluginUpdateCheckStore.isEnabled(item.packageName, defaultEnabled = true)
    }

    // Whether the user is in this Plugin Center session; pins shown meanwhile are consumed when it ends (tab switch,
    // closed page). Visiting another Activity or the background does not end it.
    // zh-CN: 用户是否处于本次插件中心会话; 期间展示的置顶在会话结束 (切换标签, 关闭页面) 时消耗. 访问其他 Activity 或进入后台不结束会话.
    private var attentionSessionActive = true
    private var renderedSortSelection: SortSelection? = null

    private val sortPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        val ctx = contextRef
        viewLifecycleOwner.lifecycleScope.launch {
            setSort(loadPersistedSort(ctx))
        }
    }

    private val filterPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        val ctx = contextRef
        viewLifecycleOwner.lifecycleScope.launch {
            setFilterState(PluginFilterStore.getFilterState(ctx))
        }
    }

    private val onlinePrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        val ctx = contextRef
        val officialKey = ctx.getString(R.string.key_plugin_center_show_official_plugins)
        val thirdPartyKey = ctx.getString(R.string.key_plugin_center_show_third_party_plugins)
        val autoCheckKey = ctx.getString(R.string.key_plugin_center_auto_check_updates)
        when (key) {
            officialKey, thirdPartyKey -> {
                if (!isScopedLibraryMode) {
                    vm.load(ctx, forceRefreshIndex = true, sourceScope = sourceScope)
                }
            }
            autoCheckKey -> {
                vm.load(ctx, forceRefreshIndex = false, sourceScope = sourceScope)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sourceScope = arguments?.getString(ARG_SOURCE_SCOPE)
            ?.runCatching { PluginIndexSource.valueOf(this) }
            ?.getOrNull()
        currentQuery = arguments?.getString(ARG_INITIAL_QUERY)?.takeIf { it.isNotBlank() }
        variantDisplayMode = arguments?.getString(ARG_VARIANT_DISPLAY_MODE)
            ?.runCatching { PluginVariantDisplayMode.valueOf(this) }
            ?.getOrNull()
            ?: PluginVariantDisplayMode.STANDARD
        vm.listsDeferred = isDeferredPage
        selectionToRestore = savedInstanceState?.getStringArrayList(STATE_SELECTION)?.takeIf { it.isNotEmpty() && !isDeferredPage }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPluginCenterBinding.bind(view)

        val context = requireContext().also { contextRef = it }
        lastNightModeEnabled = isNightModeEnabled()

        currentSort = loadPersistedSort(context)
        currentFilterState = loadFilterState(context)
        latestIndexLoaded = false

        adapter = PluginCenterItemAdapter(object : PluginCenterItemAdapter.Listener {
            override fun onInstall(item: PluginCenterItem) {
                // Nothing on the "Deferred plugins" page installs (P23.2). zh-CN: "暂缓的插件" 页面上的任何操作都不安装 (P23.2).
                if (isDeferredPage) return
                retainActionPosition(item)
                actOnDownload(item, downloadStateOf(item))
            }

            override fun onToggleEnable(item: PluginCenterItem, enabled: Boolean) {
                retainActionPosition(item)
                if (!enabled) {
                    disablePlugin(item)
                    return
                }

                if (!item.isInstalled) {
                    disablePlugin(item)
                    ViewUtils.showToast(contextRef, getString(R.string.text_unavailable), true)
                    return
                }

                enableWithPrompts(item, quiet = false) {}
            }

            override fun onUninstall(item: PluginCenterItem) {
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(R.string.text_confirm_to_uninstall)
                    .negativeText(R.string.dialog_button_cancel)
                    .neutralColorRes(R.color.dialog_button_default)
                    .positiveText(R.string.dialog_button_confirm)
                    .positiveColorRes(R.color.dialog_button_caution)
                    .onPositive { _, _ ->
                        retainActionPosition(item)
                        val uri = "package:${item.packageName}".toUri()
                        val intent = Intent(Intent.ACTION_DELETE, uri)
                        startActivity(intent)
                    }
                    .show()
            }

            override fun onDetails(item: PluginCenterItem) {
                if (isDeferredPage) {
                    PluginInfoDialogManager.showDeferredPluginInfoDialog(contextRef, item, vm.deferredPage.value.rows[item.packageName])
                    return
                }
                PluginInfoDialogManager.showPluginInfoDialog(contextRef, item, ::retainActionPosition)
            }

            // The warning icon of a narrow cell shows the error of the last enabling again, else the details (T104).
            // A plugin Plugin Center suspended shows why instead, from the icon or the reason line of a wide cell
            // (docs/issues/ROADMAP.md P25, D25).
            // zh-CN: 窄单元格的警告图标再次显示上次启用的错误, 没有记录时显示详情 (T104).
            // 被插件中心挂起的插件改为说明原因, 由该图标或宽单元格的原因行打开 (docs/issues/ROADMAP.md P25, D25).
            override fun onEnableFailure(item: PluginCenterItem) {
                item.suspension?.let { return showSuspensionDialog(item, it) }
                val error = item.lastError ?: return onDetails(item)
                showEnableErrorDialog(item, error, IllegalStateException(error.message ?: error.recoverHint ?: getString(R.string.text_unknown)))
            }

            override fun onUpdate(item: PluginCenterItem) {
                val state = downloadStateOf(item)
                val action = PluginCenterRowDownloadPolicy.actionOf(item, state)
                // A downgrade goes through the update dialog even when downloaded: it uninstalls first (P3.5).
                // zh-CN: 降级即使已下载也经过更新对话框: 需要先卸载 (P3.5).
                if (action == PluginCenterRowDownloadPolicy.Action.START ||
                    (item.requiresDowngradeReinstall && action == PluginCenterRowDownloadPolicy.Action.INSTALL_DOWNLOADED)
                ) {
                    PluginInfoDialogManager.showUpdatablePluginInfoDialog(
                        contextRef, PluginInfoDialogManager.PluginInfoUpdatable(item), onUserAction = ::retainActionPosition,
                    )
                    return
                }
                retainActionPosition(item)
                actOnDownload(item, state)
            }

            override fun onSettings(item: PluginCenterItem) {
                retainActionPosition(item)
                resumeRefreshPolicy.onPluginSettingsOpened()
                if (item.packageName == ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME) {
                    org.autojs.autojs.ui.settings.ThreeStoveAgentLauncher.launch(contextRef)
                    return
                }
                if (item.packageName == org.autojs.plugin.mcp.server.api.McpServerIds.DEFAULT_PACKAGE_NAME) {
                    org.autojs.autojs.ui.settings.McpServerSettingsLauncher.launch(contextRef)
                    return
                }
                if (item.packageName == ThreeShellTerminalOfficialPlugin.PACKAGE_NAME) {
                    org.autojs.autojs.ui.settings.TerminalPluginSettingsLauncher.launch(contextRef)
                    return
                }
                val installedCountForEngine = item.engine
                    ?.takeIf { it.isNotBlank() }
                    ?.let { engineName ->
                        latestFullItems.count { current ->
                            current.isInstalled && current.engine == engineName
                        }
                    } ?: 0
                PluginSettingsActivity.launch(contextRef, item, installedCountForEngine)
            }
        }, if (isDeferredPage) PluginCenterRowDownloads.NONE else rowDownloads, deferredRowLock.takeIf { isDeferredPage }, rowSelection.takeIf { !isDeferredPage })

        binding.pluginCenterRecyclerView.apply {
            // One column per PluginCenterColumns.COLUMN_MIN_WIDTH_DP on a wide list, or as set for portrait and landscape
            // (D19 / T27); the count follows the width, the settings, rotation and split screen without binding again.
            // zh-CN: 宽列表每 PluginCenterColumns.COLUMN_MIN_WIDTH_DP 一列, 或按竖屏与横屏的设置 (D19 / T27); 列数随宽度, 设置,
            // 旋转与分屏更新, 不重新绑定.
            layoutManager = ColumnGridLayoutManager(context, PluginCenterColumns.policy, PluginCenterKeys::columnsSetting).also { grid ->
                grid.onColumnsChanged = { columns ->
                    recycledViewPool.setMaxRecycledViews(0, maxOf(RECYCLED_ROWS_PER_COLUMN * columns, RECYCLED_ROWS_SINGLE_COLUMN))
                }
            }
            adapter = this@PluginCenterFragment.adapter
            // The lines of the home "Plugins" tab on the standalone page too, whose settings theme has no visible divider (Q58 A);
            // in columns they stop short of the cell edges (Q202, T101).
            // zh-CN: 独立页也画主页 "插件" 标签的线, 其设置页主题没有可见的分隔线 (Q58 A); 多列时线条不触及单元格边缘 (Q202, T101).
            addItemDecoration(ColumnGridDividers(context, R.style.AppTheme, insetInColumns = true))
            // Data snapshots can arrive exactly when the user starts dragging. RecyclerView's
            // structural animations retain and relayout both old and new holders in that frame,
            // so keep snapshot publication visually stable and leave motion to page/scroll UI.
            // zh-CN: 数据快照可能恰在用户开始拖动时到达. RecyclerView 的结构动画会在该帧
            // 同时保留并重新布局新旧 ViewHolder, 因此列表快照保持静态更新, 动效交由页面与滚动 UI.
            itemAnimator = null
            setHasFixedSize(true)
        }

        // The selection toolbar keeps the list clear of the navigation bar, or of itself while it shows (plugin-center P25).
        // zh-CN: 选择工具栏让列表避开导航栏, 显示期间避开工具栏自身 (plugin-center P25).
        selectionToolbar = PluginCenterSelectionToolbar(
            context = context,
            binding = binding.pluginCenterSelection,
            recyclerView = binding.pluginCenterRecyclerView,
            isSelectionActive = { selection.isActive },
            setRefreshEnabled = { enabled -> _binding?.pluginCenterSwipeRefresh?.isEnabled = enabled },
            onAction = ::runBatchAction,
            onSelectAll = { select -> if (select) selection.selectAll(selectableItems) else selection.clear() },
            onClose = { selection.clear() },
        ).also { it.configureListBottomPadding(0f, clipToPadding = false) }
        selection.onChanged = ::onSelectionChanged

        // A pinch on the list changes the number of columns and shows the floating bar (docs/multi-column/ROADMAP.md T8 / T9).
        // zh-CN: 在列表上双指缩放改变列数并显示浮动条 (docs/multi-column/ROADMAP.md T8 / T9).
        if (!isDeferredPage) {
            val grid = binding.pluginCenterRecyclerView.layoutManager as ColumnGridLayoutManager
            multiColumnPinch = MultiColumnPinch(
                recyclerView = binding.pluginCenterRecyclerView,
                container = binding.pluginCenterListArea,
                store = PluginCenterKeys.MULTI_COLUMN,
                supportsSplit = PluginCenterColumns.SUPPORTS_SPLIT,
                page = object : MultiColumnPinch.Page {
                    override fun canPinch() = _binding?.pluginCenterSwipeRefresh?.isRefreshing == false && adapter.itemCount > 0
                    override fun landscape() = grid.isLandscape
                    override fun current(group: MultiColumnGroup) = grid.columns
                    override fun limit(group: MultiColumnGroup) = grid.maxColumns()
                    override fun preview(group: MultiColumnGroup, setting: Int?) = grid.preview(setting)
                    override fun onChanged() = reloadColumnSettings()
                    override fun openDialog() {
                        showColumnsDialog()
                    }

                    override fun obstacles(): List<View?> {
                        val toolbar = _binding?.pluginCenterSelection?.root?.takeIf { selectionToolbar?.isShown == true }
                        return listOf(toolbar) + multiColumnObstacles()
                    }
                },
            )
        }

        // RecyclerView keeps the first visible row anchored, so a row inserted or moved above it (a pinned plugin) would
        // land above the viewport: follow it while the list is at the top.
        // zh-CN: RecyclerView 会锚定第一个可见行, 插入或移动到其上方的行 (置顶插件) 会落在可视区上方: 列表位于顶部时跟随显示.
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = followRowAboveTheTop(positionStart)
            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = followRowAboveTheTop(toPosition)
        })

        listSubmitter = PluginCenterFrameChunkedListSubmitter(
            submitList = adapter::updateData,
            postNextFrame = binding.pluginCenterRecyclerView::postOnAnimation,
            removeFrameCallback = binding.pluginCenterRecyclerView::removeCallbacks,
        )
        categoryController = PluginCenterCategoryController.attach(
            fragment = this,
            scrollView = binding.pluginCenterCategoryBar,
            container = binding.pluginCenterCategoryChips,
            sourceScope = sourceScope,
            variantDisplayMode = variantDisplayMode,
        ) {
            if (_binding == null) return@attach
            actionPositionPolicy.clear()
            renderList()
            binding.pluginCenterRecyclerView.scrollToPosition(0)
        }

        installHost = PluginDownloads.hosts(context).register(this) { it.attentionSessionActive }
        updateAllBanner = PluginUpdateAllBanner(binding.pluginCenterUpdateAllBannerStub) { showUpdateAll() }

        isInitialViewportReady = false
        pendingInitialRenderItems = null
        // The first rows of the viewport times the columns the list is expected to get (T27).
        // zh-CN: 视口首批行数乘以列表预计的列数 (T27).
        val preload = PluginCenterItemViewPreloader.counts(context.resources.configuration.screenHeightDp, PluginCenterColumns.expectedColumns(context))
        itemViewPreloader = PluginCenterItemViewPreloader(
            context = context,
            parent = binding.pluginCenterRecyclerView,
            preloadItemCount = preload.preload,
            viewportReadyItemCount = preload.viewportReady,
            onItemViewReady = adapter::offerPreloadedItemView,
            onViewportReady = {
                if (_binding != null) {
                    isInitialViewportReady = true
                    pendingInitialRenderItems?.let { items ->
                        pendingInitialRenderItems = null
                        listSubmitter.submit(items)
                    }
                }
            },
        ).also(PluginCenterItemViewPreloader::start)

        // Pull-to-refresh: force refresh index every time (still respects backoff window).
        // zh-CN: 下拉刷新: 每次都强制刷新索引 (仍遵守退避窗口).
        binding.pluginCenterSwipeRefresh.setOnRefreshListener {
            actionPositionPolicy.clear()
            renderList()
            scheduleSwipeRefreshIndicatorTimeout()
            vm.load(contextRef, forceRefreshIndex = true, sourceScope = sourceScope, showRefreshErrors = true)
        }

        // First entry: local priority + index async.
        // zh-CN: 首次进入: 本地优先 + 索引异步.
        vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)

        // Subscribe to list data.
        // zh-CN: 订阅列表数据.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.items.collectLatest { list ->
                latestFullItems = list
                renderList()
                if (list.isNotEmpty() && binding.pluginCenterSwipeRefresh.isRefreshing) {
                    stopSwipeRefreshIndicator()
                }
            }
        }

        // Subscribe to index loading completion status, used to update pull-to-refresh animation and empty state text.
        // zh-CN: 订阅索引加载完成状态, 用于更新下拉刷新动画与空态文案.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.indexLoaded.collectLatest { loaded ->
                latestIndexLoaded = loaded
                if (loaded) {
                    stopSwipeRefreshIndicator()
                }
                updateEmptyHint(
                    filteredItems = adapter.items(),
                    indexLoaded = loaded,
                    fullItems = latestFullItems,
                    query = currentQuery,
                )
            }
        }

        // Plugins installed while Plugin Center was closed, or while a full-screen system installer stopped it (ColorOS),
        // get the automatic enable of a fresh installation too (maintainer decision of 2026-10-16).
        // zh-CN: 插件中心关闭期间, 或被全屏系统安装界面停止期间 (ColorOS) 装入的插件同样执行全新安装后的自动启用 (维护者 2026-10-16 的决定).
        viewLifecycleOwner.lifecycleScope.launch {
            vm.freshInstalls.collect { packageNames ->
                packageNames.forEach { packageName ->
                    forgetEarlierOffAfterFreshInstall(contextRef, packageName)
                    scheduleAutoEnableAfterInstall(packageName)
                }
                renderList()
            }
        }

        // Subscribe to recoverable loading exceptions for user-initiated pull-to-refresh.
        // zh-CN: 订阅用户手动下拉刷新时的可恢复加载异常.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.toastMessage.collectLatest { msg ->
                ViewUtils.showToast(contextRef, msg, true)
            }
        }

        if (isDeferredPage) {
            // The notice and the notes of the rows follow the page state, which may change while the rows stay the same
            // (a plugin installed meanwhile, P23.2).
            // zh-CN: 说明与各行的注明跟随页面状态; 行不变时页面状态也可能变化 (例如期间安装了插件, P23.2).
            val notice = binding.pluginCenterDeferredNoticeStub.inflate() as TextView
            viewLifecycleOwner.lifecycleScope.launch {
                vm.deferredPage.collectLatest { state ->
                    notice.text = PluginDeferredPage.noticeOf(contextRef, state.publishedHost)
                    if (adapter.itemCount > 0) adapter.notifyItemRangeChanged(0, adapter.itemCount)
                }
            }
        } else {
            viewLifecycleOwner.lifecycleScope.launch {
                vm.deferredCount.collectLatest { count ->
                    (activity as? PluginCenterActivity)?.renderDeferredMenuItem(count)
                }
            }
        }
    }

    // The notes of the rows of the "Deferred plugins" page (P23.2). zh-CN: "暂缓的插件" 页面各行的注明 (P23.2).
    private val deferredRowLock = PluginCenterRowLock { item ->
        PluginDeferredPage.noteOf(contextRef, vm.deferredPage.value.rows[item.packageName])
    }

    /**
     * Update query for filtering current list.
     * zh-CN: 更新用于过滤当前列表的查询串.
     */
    fun setQuery(query: String?) {
        actionPositionPolicy.clear()
        currentQuery = query?.takeIf { it.isNotBlank() }
        renderList()
    }

    fun refreshPluginIconsForNightModeChange(force: Boolean = false) {
        scheduleNightModeIconRefresh(force)
    }

    /**
     * Update sort strategy for current list rendering.
     * zh-CN: 更新当前列表渲染的排序策略.
     */
    fun setSort(sort: Sort) {
        actionPositionPolicy.clear()
        currentSort = sort
        renderList()
    }

    /**
     * Update filter strategy for current list rendering.
     * zh-CN: 更新当前列表渲染的筛选策略.
     */
    fun setFilterState(state: PluginFilterStore.FilterState) {
        actionPositionPolicy.clear()
        currentFilterState = state
        renderList()
    }

    private fun loadFilterState(context: Context): PluginFilterStore.FilterState = when {
        isScopedLibraryMode -> PluginFilterStore.defaultFilterState()
        else -> PluginFilterStore.getFilterState(context)
    }

    private fun loadPersistedSort(context: Context): Sort = when (sourceScope) {
        PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getSort(context)
        PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getSort(context)
        null -> PluginSortStore.getSort(context)
    }

    private fun loadPersistedSortAscending(context: Context, sort: Sort): Boolean = when (sourceScope) {
        PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getAscending(context, sort)
        PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getAscending(context, sort)
        null -> PluginSortStore.getAscending(context, sort)
    }

    private fun loadPersistedSecondarySort(context: Context, primary: Sort): Sort = when (sourceScope) {
        PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getSecondarySort(context, primary)
        PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getSecondarySort(context, primary)
        null -> PluginSortStore.getSecondarySort(context, primary)
    }

    private fun registerSortPrefListener(context: Context) {
        when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.registerOnSharedPreferenceChangeListener(context, sortPrefListener)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.registerOnSharedPreferenceChangeListener(context, sortPrefListener)
            null -> PluginSortStore.registerOnSharedPreferenceChangeListener(context, sortPrefListener)
        }
    }

    private fun unregisterSortPrefListener(context: Context) {
        when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.unregisterOnSharedPreferenceChangeListener(context, sortPrefListener)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.unregisterOnSharedPreferenceChangeListener(context, sortPrefListener)
            null -> PluginSortStore.unregisterOnSharedPreferenceChangeListener(context, sortPrefListener)
        }
    }

    /**
     * The Plugin Center tab became visible again. zh-CN: 插件中心标签页再次可见.
     */
    fun onAttentionSessionStarted() {
        if (attentionSessionActive) return
        attentionSessionActive = true
        if (_binding != null) renderList()
    }

    /**
     * The user left Plugin Center (another tab or the page closed): the pins shown in this session are consumed.
     * zh-CN: 用户离开插件中心 (切换到其他标签或关闭页面): 消耗本次会话展示过的置顶.
     */
    fun onAttentionSessionEnded() {
        if (!attentionSessionActive) return
        attentionSessionActive = false
        // Only a shown list resets its category (tab switch); a page closing ends here without a view (D14).
        // zh-CN: 只有显示中的列表重置分类 (切换标签); 关闭的页面在此结束时已无视图 (D14).
        if (_binding != null) categoryController?.reset()
        val ctx = context ?: return
        if (PluginCenterAttentionStore.endSession(ctx) && _binding != null) renderList()
    }

    /**
     * The download states of the rows (plugin-center T9): each bound row collects the state flow of its plugin on the main
     * thread for as long as this page has a view.
     * zh-CN: 各行的下载状态 (plugin-center T9): 每个绑定中的行在主线程收集其插件的状态流, 持续到本页面的视图销毁.
     */
    private val rowDownloads = PluginCenterRowDownloads { packageName, onState ->
        val owner = viewLifecycleOwnerLiveData.value ?: return@PluginCenterRowDownloads AutoCloseable {}
        val manager = PluginDownloads.manager(contextRef)
        val job = owner.lifecycleScope.launch(Dispatchers.Main.immediate) {
            manager.stateOf(packageName).collect { onState(it) }
        }
        AutoCloseable { job.cancel() }
    }

    private fun downloadStateOf(item: PluginCenterItem): PluginDownloadState = PluginDownloads.manager(contextRef).state(item.packageName)

    /**
     * The tap on a row's button (not installed) or update button (installed), on the download state at tap time (D5, D7):
     * download through the download manager (installed once ready while this page is shown), cancel, install the
     * downloaded package without a download (D1), or show why the download failed (feedback-680 T2).
     * zh-CN: 按点按时的下载状态处理行按钮 (未安装) 或 "更新" 按钮 (已安装) 的点按 (D5, D7): 经下载管理器下载 (就绪后在本页面显示时安装), 取消,
     * 无需下载直接安装已下载的安装包 (D1), 或显示下载失败的原因 (feedback-680 T2).
     */
    private fun actOnDownload(item: PluginCenterItem, state: PluginDownloadState) {
        when (PluginCenterRowDownloadPolicy.actionOf(item, state)) {
            PluginCenterRowDownloadPolicy.Action.START -> startDownload(item, withPrompts = true)
            PluginCenterRowDownloadPolicy.Action.INSTALL_DOWNLOADED -> startDownload(item, withPrompts = false)
            PluginCenterRowDownloadPolicy.Action.CANCEL -> PluginDownloads.manager(contextRef).cancel(item.packageName)
            PluginCenterRowDownloadPolicy.Action.SHOW_FAILURE -> (state as? PluginDownloadState.Failed)?.let { failed ->
                viewLifecycleOwner.lifecycleScope.launch { PluginInstaller.showDownloadFailure(contextRef, failed) }
            }
            PluginCenterRowDownloadPolicy.Action.NONE -> Unit
        }
    }

    /**
     * [onCancel] runs when a prompt is cancelled or there is nothing to download, [onStarted] once the download (or the
     * installation of a package already downloaded) started; a batch then goes on with the next plugin (plugin-center T127).
     * zh-CN: 提示被取消或没有可下载的版本时执行 [onCancel], 下载 (或安装已下载的安装包) 开始后执行 [onStarted]; 批量操作随后处理下一个插件 (plugin-center T127).
     */
    private fun startDownload(item: PluginCenterItem, withPrompts: Boolean, onCancel: () -> Unit = {}, onStarted: () -> Unit = {}) {
        val release = PluginCenterRowDownloadPolicy.releaseOf(item)
        if (release == null) {
            ViewUtils.showToast(contextRef, getString(R.string.text_unavailable), true)
            onCancel()
            return
        }
        val start = {
            viewLifecycleOwner.lifecycleScope.launch {
                PluginInstaller.installFromUrlWithPrompt(contextRef, release.url, release.sha256)
            }
            onStarted()
        }
        // The compatibility prompts come before a download, not before installing a package already downloaded.
        // zh-CN: 兼容性提示在下载之前出现, 安装已下载的安装包时不再出现.
        if (withPrompts) PluginInstallCompatibilityPrompt.runBeforeDownload(contextRef, item, onCancel = onCancel) { start() } else start()
    }

    private fun followRowAboveTheTop(position: Int) {
        val list = _binding?.pluginCenterRecyclerView ?: return
        if (position == 0 && !list.canScrollVertically(-1)) list.scrollToPosition(0)
    }

    private fun markEnableFailedAfterInstall(packageName: String) {
        if (PluginCenterAttentionStore.markEnableFailed(contextRef, packageName) && _binding != null) renderList()
    }

    private fun retainActionPosition(item: PluginCenterItem) {
        if (_binding == null || !::adapter.isInitialized) return
        actionPositionPolicy.retain(item.packageName, adapter.items())
    }

    private data class SortSelection(
        val primary: Sort,
        val primaryAscending: Boolean,
        val secondary: Sort,
        val secondaryAscending: Boolean,
    )

    private fun buildSortComparator(): Comparator<PluginCenterItem> {
        val secondary = loadPersistedSecondarySort(contextRef, currentSort)
        val selection = SortSelection(
            primary = currentSort,
            primaryAscending = loadPersistedSortAscending(contextRef, currentSort),
            secondary = secondary,
            secondaryAscending = loadPersistedSortAscending(contextRef, secondary),
        )
        if (renderedSortSelection != null && renderedSortSelection != selection) {
            actionPositionPolicy.clear()
        }
        renderedSortSelection = selection
        return sortPolicy.comparator(selection.primary, selection.primaryAscending, selection.secondary, selection.secondaryAscending)
    }

    private fun renderList() {
        val comparator = buildSortComparator()
        val q = currentQuery
        val visibleItems = latestFullItems
            .filterNot { PluginVisibilityStore.isHidden(contextRef, it.packageName) }
            .filter {
                actionPositionPolicy.isRetained(it.packageName) ||
                        PluginVariantDisplayPolicy.shouldDisplay(it.isFeatured, it.isInstalled, variantDisplayMode)
            }

        val filteredByQuery = if (q.isNullOrBlank()) {
            visibleItems
        } else {
            // @formatter:off
            visibleItems.filter { item ->
                actionPositionPolicy.isRetained(item.packageName) ||
                item.title.contains(q, ignoreCase = true) ||
                item.packageName.contains(q, ignoreCase = true) ||
                item.author?.contains(q, ignoreCase = true) == true ||
                item.description?.contains(q, ignoreCase = true) == true
            }
            // @formatter:on
        }

        val filteredByState = filteredByQuery.filter { actionPositionPolicy.isRetained(it.packageName) || matchesCurrentFilter(it) }
        val filtered = categoryController?.narrow(filteredByState, visibleItems.isNotEmpty(), actionPositionPolicy::isRetained)
            ?: filteredByState

        // Pins belong to the lists that manage plugins, not to the deferred releases (P23.2). zh-CN: 置顶属于管理插件的列表, 与暂缓的发行无关 (P23.2).
        val pins = if (isDeferredPage) emptyMap() else PluginCenterAttentionStore.pins(contextRef)
        if (attentionSessionActive && !isDeferredPage) {
            PluginCenterAttentionStore.markSeen(contextRef, PluginCenterAttentionPolicy.presentPins(visibleItems, pins))
        }
        val sorted = actionPositionPolicy.apply(
            PluginCenterAttentionPolicy.apply(filtered.sortedWith(comparator), pins, actionPositionPolicy::isRetained),
        )

        selectableItems = sorted
        // A plugin no longer listed leaves the selection; the others take their new items (T122). A recreated page selects
        // again the plugins saved with it, those still listed, on its first list.
        // zh-CN: 不再列出的插件离开选择; 其余换成新条目 (T122). 重建的页面在第一次渲染列表时重新选中随其保存且仍在列表中的插件.
        val restore = selectionToRestore
        if (restore != null && sorted.isNotEmpty()) {
            selectionToRestore = null
            selection.restore(restore, sorted)
        } else if (!selection.retain(sorted) && selection.isActive) renderSelectionToolbar()

        if (sorted.isEmpty() || isInitialViewportReady) {
            pendingInitialRenderItems = null
            listSubmitter.submit(sorted)
        } else {
            pendingInitialRenderItems = sorted
        }
        updateEmptyHint(
            filteredItems = sorted,
            indexLoaded = vm.indexLoaded.value,
            fullItems = visibleItems,
            query = currentQuery,
        )
        renderUpdateAll(visibleItems)
    }

    /**
     * The banner and the menu item count the updates of the shown plugins, whatever the search, the filter or the category
     * (D8, T15); a page of one library (scoped) has neither.
     * zh-CN: 横幅与菜单项统计所显示插件的更新, 与搜索, 过滤及分类无关 (D8, T15); 单个插件库的页面 (限定范围) 两者都没有.
     */
    private fun renderUpdateAll(visibleItems: List<PluginCenterItem>) {
        val entries = when {
            isScopedLibraryMode -> emptyList()
            else -> PluginUpdatableSet.of(
                visibleItems, { PluginUpdateCheckStore.isEnabled(it, defaultEnabled = true) },
                AndroidUtils.deviceFilteredAbiList, NativePageSize.current(),
            )
        }
        val countChanged = entries.size != updatableEntries.size
        updatableEntries = entries
        updateAllBanner?.render(PluginUpdatableSet.Summary.of(entries))
        if (countChanged) (activity as? PluginCenterActivity)?.renderUpdateAllMenuItem(entries.size)
    }

    /**
     * Reads the column settings again (the menu item "Columns" or the settings page changed them) and lays the list out
     * with the resulting count (D19).
     *
     * zh-CN: 重新读取列数设置 (菜单 "列数" 或设置页修改之后), 并按所得列数重新排列列表 (D19).
     */
    fun reloadColumnSettings() {
        (_binding?.pluginCenterRecyclerView?.layoutManager as? ColumnGridLayoutManager)?.reload()
        multiColumnPinch?.refresh()
    }

    /**
     * Opens the dialog of the column settings shared by the Plugin Center page, the Plugins tab and the install wizard.
     *
     * zh-CN: 打开插件中心独立页, 主页插件标签与安装向导共用的列数设置对话框.
     */
    fun showColumnsDialog(): MaterialDialog = PluginCenterColumns.showDialog(requireContext()) { reloadColumnSettings() }

    private fun onSelectionChanged() {
        if (_binding == null) return
        adapter.notifySelectionChanged()
        binding.pluginCenterSwipeRefresh.isEnabled = !selection.isActive
        renderSelectionToolbar()
        notifySelectionActive(selection.isActive)
        multiColumnPinch?.updatePosition()
    }

    private fun notifySelectionActive(active: Boolean) {
        if (active == notifiedSelectionActive) return
        notifiedSelectionActive = active
        onSelectionActiveChanged?.invoke(active)
    }

    private fun renderSelectionToolbar() {
        val toolbar = selectionToolbar ?: return
        val selected = selection.items
        // A new selection waits for a batch action still going on: its buttons stay greyed meanwhile.
        // zh-CN: 新的选择要等仍在进行的批量操作结束: 期间其按钮保持置灰.
        val applicable = if (selected.isEmpty() || batchRun?.isRunning == true) emptyMap() else PluginCenterBatchAction.entries.associateWith { action ->
            PluginCenterBatchActions.applicable(action, selected, batchFacts).size
        }
        toolbar.render(PluginCenterSelectionToolbarState(selected.size, selection.containsAll(selectableItems), applicable))
    }

    /**
     * Runs [action] on the selected plugins it applies to (plugin-center P25, T126 - T130), one after another, then ends
     * the selection (Q223) and tells how many were processed and skipped; failures go to a summary (Q226). "Update" opens
     * the checklist of "Update all" with the selected plugins ticked (T129); uninstalling and hiding ask once first (Q224,
     * Q225).
     * zh-CN: 对适用的所选插件逐个执行 [action] (plugin-center P25, T126 - T130), 然后结束选择 (Q223) 并提示处理与跳过的个数; 失败的插件进入汇总 (Q226).
     * "更新" 打开 "全部更新" 的清单并勾选所选插件 (T129); 卸载与隐藏先确认一次 (Q224, Q225).
     */
    private fun runBatchAction(action: PluginCenterBatchAction) {
        if (batchRun?.isRunning == true) return
        val selected = selection.count
        val targets = PluginCenterBatchActions.applicable(action, selection.items, batchFacts)
        if (targets.isEmpty()) return
        val notApplicable = selected - targets.size
        when (action) {
            PluginCenterBatchAction.UPDATE -> {
                val activity = activity as? AppCompatActivity ?: return
                if (updateAllChecklist?.isShowing == true) return
                updateAllChecklist = PluginUpdateAll.showChecklist(activity, updatableEntries, targets.map { it.packageName }.toSet())
                selection.clear()
            }
            PluginCenterBatchAction.UNINSTALL -> confirmBatch(R.string.prompt_plugin_batch_uninstall, DialogStateKeys.PLUGIN_BATCH_UNINSTALL_CONFIRM_PROMPT, targets) {
                startBatch(action, targets, notApplicable) { item, done ->
                    val host = activity
                    if (host == null) done(PluginCenterBatchRun.Outcome.SKIPPED)
                    else PluginCenterBatchUninstall.uninstall(host, item.packageName) { removed ->
                        done(if (removed) PluginCenterBatchRun.Outcome.DONE else PluginCenterBatchRun.Outcome.SKIPPED)
                    }
                }
            }
            PluginCenterBatchAction.HIDE -> confirmBatch(R.string.prompt_plugin_batch_hide, DialogStateKeys.PLUGIN_BATCH_HIDE_CONFIRM_PROMPT, targets) {
                startBatch(action, targets, notApplicable, renderAfter = true) { item, done ->
                    PluginVisibilityStore.hide(contextRef, item.packageName, item.title, item.source)
                    done(PluginCenterBatchRun.Outcome.DONE)
                }
            }
            else -> startBatch(action, targets, notApplicable) { item, done -> runBatchStep(action, item, done) }
        }
    }

    private fun runBatchStep(action: PluginCenterBatchAction, item: PluginCenterItem, done: (PluginCenterBatchRun.Outcome) -> Unit) {
        when (action) {
            PluginCenterBatchAction.ENABLE -> enableWithPrompts(item, quiet = true, done)
            PluginCenterBatchAction.DISABLE -> {
                disablePlugin(item)
                done(PluginCenterBatchRun.Outcome.DONE)
            }
            PluginCenterBatchAction.INSTALL -> when (PluginCenterRowDownloadPolicy.actionOf(item, downloadStateOf(item))) {
                PluginCenterRowDownloadPolicy.Action.INSTALL_DOWNLOADED -> startDownload(item, withPrompts = false) {
                    done(PluginCenterBatchRun.Outcome.DONE)
                }
                PluginCenterRowDownloadPolicy.Action.CANCEL, PluginCenterRowDownloadPolicy.Action.NONE -> done(PluginCenterBatchRun.Outcome.SKIPPED)
                // A failed download starts again, like its retry. zh-CN: 失败的下载重新开始, 同其重试.
                else -> startDownload(item, withPrompts = true, onCancel = { done(PluginCenterBatchRun.Outcome.SKIPPED) }) {
                    done(PluginCenterBatchRun.Outcome.DONE)
                }
            }
            PluginCenterBatchAction.SHOW_LAUNCHER_ICON, PluginCenterBatchAction.HIDE_LAUNCHER_ICON -> {
                val context = contextRef.applicationContext
                val show = action == PluginCenterBatchAction.SHOW_LAUNCHER_ICON
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = PluginLauncherIconController.setShown(context, item.packageName, show)
                    if (result.success) done(PluginCenterBatchRun.Outcome.DONE)
                    else {
                        batchFailureMessages[item.packageName] = result.message.orEmpty()
                        done(PluginCenterBatchRun.Outcome.FAILED)
                    }
                }
            }
            PluginCenterBatchAction.AUTO_CHECK_ON, PluginCenterBatchAction.AUTO_CHECK_OFF -> {
                PluginUpdateCheckStore.setEnabled(item.packageName, action == PluginCenterBatchAction.AUTO_CHECK_ON)
                done(PluginCenterBatchRun.Outcome.DONE)
            }
            // Handled by runBatchAction. zh-CN: 由 runBatchAction 处理.
            PluginCenterBatchAction.UPDATE, PluginCenterBatchAction.UNINSTALL, PluginCenterBatchAction.HIDE -> done(PluginCenterBatchRun.Outcome.SKIPPED)
        }
    }

    /**
     * Asks once before [onConfirmed], naming the plugins (Q224, Q225); after "Do not show again" was ticked ([promptKey],
     * one for each action), [onConfirmed] runs at once (P25.9 feedback).
     * zh-CN: 在 [onConfirmed] 之前询问一次, 列出插件 (Q224, Q225); 勾选过 "不再提示" 后 ([promptKey], 每项操作一个) 直接执行 [onConfirmed]
     * (P25.9 反馈).
     */
    private fun confirmBatch(promptRes: Int, promptKey: StateKey<Boolean>, targets: List<PluginCenterItem>, onConfirmed: () -> Unit) {
        batchPrompt?.dismiss()
        val names = targets.joinToString("\n") { "- ${it.title.ifBlank { it.packageName }}" }
        batchPrompt = NotAskAgainDialog.Builder(contextRef, promptKey).apply {
            title(R.string.text_prompt)
            content("${getString(promptRes, targets.size)}\n\n$names")
            negativeText(R.string.dialog_button_cancel)
            negativeColorRes(R.color.dialog_button_default)
            positiveText(R.string.dialog_button_confirm)
            positiveColorRes(R.color.dialog_button_caution)
            onPositive { _, _ -> if (isAdded && _binding != null) onConfirmed() }
            dismissListener { dialog -> if (batchPrompt === dialog) batchPrompt = null }
        }.show() ?: return onConfirmed()
    }

    private fun startBatch(
        action: PluginCenterBatchAction,
        targets: List<PluginCenterItem>,
        notApplicable: Int,
        renderAfter: Boolean = false,
        step: (PluginCenterItem, (PluginCenterBatchRun.Outcome) -> Unit) -> Unit,
    ) {
        batchEnableFailures.clear()
        batchFailureMessages.clear()
        targets.forEach(::retainActionPosition)
        val run = PluginCenterBatchRun(targets, step) finished@{ summary ->
            batchRun = null
            if (_binding == null) return@finished
            if (renderAfter) renderList() else adapter.notifyDataSetChanged()
            if (selection.isActive) renderSelectionToolbar()
            showBatchSummary(action, summary, notApplicable)
        }
        batchRun = run
        // The selection ends as the action starts (Q223); its toolbar is gone before the first prompt.
        // zh-CN: 操作开始时结束选择 (Q223); 第一个提示出现前工具栏已收起.
        selection.clear()
        run.start()
    }

    /**
     * Tells how many plugins [action] processed and skipped (T130); plugins that failed are listed in a dialog, a tap on an
     * enabling failure opens its error (Q226).
     * zh-CN: 提示 [action] 处理与跳过的插件个数 (T130); 失败的插件列在对话框中, 点按启用失败的插件打开其错误 (Q226).
     */
    private fun showBatchSummary(action: PluginCenterBatchAction, summary: PluginCenterBatchRun.Summary, notApplicable: Int) {
        lastBatchReport = BatchReport(action, summary, notApplicable)
        val label = getString(action.labelRes)
        val result = getString(R.string.text_plugin_batch_result, label, summary.done, summary.skipped + notApplicable)
        if (summary.failed.isEmpty()) {
            ViewUtils.showToast(contextRef, result, false)
            return
        }
        val failed = summary.failed
        val lines = failed.map { item ->
            val reason = batchFailureMessages[item.packageName]
                ?: item.lastError?.let { it.recoverHint ?: it.message }
            val title = item.title.ifBlank { item.packageName }
            if (reason.isNullOrBlank()) title else "$title: $reason"
        }
        batchSummaryDialog?.dismiss()
        batchSummaryDialog = MaterialDialog.Builder(contextRef)
            .title(R.string.text_plugin_batch_summary_title)
            .content("$result\n${getString(R.string.text_plugin_install_wizard_summary_failed, failed.size)}")
            .items(lines)
            .itemsCallback { dialog, _, position, _ ->
                val item = failed[position]
                val error = item.lastError
                val raw = batchEnableFailures[item.packageName]
                if (error != null && raw != null) {
                    dialog.dismiss()
                    showEnableErrorDialog(item, error, raw)
                }
            }
            .dismissListener { dialog -> if (batchSummaryDialog === dialog) batchSummaryDialog = null }
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .show()
    }

    /** Runs [action] as its button or menu item of the selection toolbar does. zh-CN: 同选择工具栏的按钮或菜单项那样执行 [action]. */
    @VisibleForTesting
    internal fun runBatchActionForTest(action: PluginCenterBatchAction) = runBatchAction(action)

    /** The confirmation of uninstalling or hiding while it shows. zh-CN: 卸载或隐藏的确认框 (显示期间). */
    @VisibleForTesting
    internal val batchPromptForTest: MaterialDialog? get() = batchPrompt

    /** The selection toolbar of the page. zh-CN: 本页的选择工具栏. */
    @VisibleForTesting
    internal val selectionToolbarForTest: PluginCenterSelectionToolbar? get() = selectionToolbar

    /** The packages selected, in their order. zh-CN: 已选插件的包名, 按选择顺序. */
    @VisibleForTesting
    internal val selectedPackageNamesForTest: List<String> get() = selection.packageNames

    /**
     * Ends the selection (Back), returning whether there was one.
     * zh-CN: 结束选择 (返回键), 返回此前是否在选择中.
     */
    fun exitSelection(): Boolean {
        if (!selection.isActive) return false
        selection.clear()
        return true
    }

    /** Opens the checklist of "Update all" (the banner and the menu item). zh-CN: 打开 "全部更新" 的清单 (横幅与菜单项). */
    fun showUpdateAll() {
        val activity = activity as? AppCompatActivity ?: return
        if (updateAllChecklist?.isShowing == true) return
        updateAllChecklist = PluginUpdateAll.showChecklist(activity, updatableEntries)
    }

    private fun scheduleSwipeRefreshIndicatorTimeout() {
        binding.pluginCenterSwipeRefresh.isRefreshing = true
        swipeRefreshIndicatorJob?.cancel()
        swipeRefreshIndicatorJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(SWIPE_REFRESH_MAX_VISIBLE_MS)
            if (!isAdded || _binding == null) return@launch
            binding.pluginCenterSwipeRefresh.isRefreshing = false
            swipeRefreshIndicatorJob = null
        }
    }

    private fun stopSwipeRefreshIndicator() {
        swipeRefreshIndicatorJob?.cancel()
        swipeRefreshIndicatorJob = null
        if (_binding != null) {
            binding.pluginCenterSwipeRefresh.isRefreshing = false
        }
    }

    private fun matchesCurrentFilter(item: PluginCenterItem): Boolean {
        val filter = currentFilterState

        if (filter.installState == PluginFilterStore.InstallState.INSTALLED && !item.isInstalled) {
            return false
        }
        if (filter.installState == PluginFilterStore.InstallState.NOT_INSTALLED && item.isInstalled) {
            return false
        }

        if (filter.enabledState == PluginFilterStore.EnabledState.ENABLED && !item.isEnabled) {
            return false
        }
        if (filter.enabledState == PluginFilterStore.EnabledState.DISABLED && item.isEnabled) {
            return false
        }

        if (filter.updatableOnly && item.updatableVersionCode == null) {
            return false
        }

        if (filter.mechanismState == PluginFilterStore.MechanismState.AIDL && item.mechanism != PluginMechanism.AIDL) {
            return false
        }
        if (filter.mechanismState == PluginFilterStore.MechanismState.SDK && item.mechanism != PluginMechanism.SDK) {
            return false
        }

        if (filter.sourceState == PluginFilterStore.SourceState.OFFICIAL && item.source != PluginIndexSource.OFFICIAL) {
            return false
        }
        if (filter.sourceState == PluginFilterStore.SourceState.THIRD_PARTY && item.source != PluginIndexSource.THIRD_PARTY) {
            return false
        }

        return true
    }

    private fun updateEmptyHint(
        filteredItems: List<PluginCenterItem>,
        indexLoaded: Boolean,
        fullItems: List<PluginCenterItem>,
        query: String?,
    ) {
        val hintView = binding.pluginCenterEmptyHint

        // A category narrows the list like a search does. zh-CN: 分类与搜索一样会缩小列表.
        val hasQuery = !query.isNullOrBlank() || categoryController?.isNarrowing == true

        when {
            filteredItems.isNotEmpty() -> {
                // Has data: hide hint immediately and cancel any waiting tasks.
                // zh-CN: 有数据: 立即隐藏提示, 并取消任何等待任务.
                emptyHintJob?.cancel()
                emptyHintJob = null
                hintView.visibility = View.GONE
                isFirstEnter = false
            }
            hasQuery && fullItems.isNotEmpty() -> {
                // Search filtering produced empty results, do not show misleading "no plugins" hint.
                // zh-CN: 搜索过滤导致结果为空时, 不显示可能误导的 "没有插件" 提示.
                emptyHintJob?.cancel()
                emptyHintJob = null
                hintView.visibility = View.GONE
                isFirstEnter = false
            }
            indexLoaded -> {
                // Local and index stages have ended, list is still empty, immediately show "no plugins" hint.
                // zh-CN: 本地与索引阶段已结束, 列表仍为空, 立即显示 "没有插件" 提示.
                emptyHintJob?.cancel()
                emptyHintJob = null
                hintView.visibility = View.VISIBLE
                when {
                    isDeferredPage -> hintView.setText(R.string.text_plugin_deferred_empty_hint)
                    sourceScope != null -> hintView.setText(R.string.text_no_available_plugins_found_hint)
                    else -> hintView.setText(R.string.text_no_plugins_installed_hint)
                }
                isFirstEnter = false
            }
            else -> {
                // Local is empty, index still being fetched.
                // zh-CN: 本地为空, 索引仍在获取.
                hintView.visibility = View.GONE

                if (isFirstEnter) {
                    // First entry: wait at most 0.5 seconds, if still no data then show "retrieving..." hint.
                    // zh-CN: 首次进入: 最多等待 0.5 秒, 若仍无数据再显示 "正在获取..." 提示.
                    if (emptyHintJob == null || emptyHintJob?.isCancelled == true) {
                        emptyHintJob = viewLifecycleOwner.lifecycleScope.launch {
                            delay(500L)
                            if (isAdded && _binding != null) {
                                val latestItems = adapter.items()
                                val latestIndexLoaded = vm.indexLoaded.value
                                if (latestItems.isEmpty() && !latestIndexLoaded) {
                                    hintView.visibility = View.VISIBLE
                                    hintView.setText(R.string.text_retrieving_plugin_list_data)
                                }
                            }
                        }
                    }
                } else {
                    // Not first time (including pull-to-refresh/auto refresh when returning to page): show loading hint immediately without delay.
                    // zh-CN: 非首次 (包括下拉刷新/返回页面自动刷新): 立即显示加载提示, 不做延迟.
                    emptyHintJob?.cancel()
                    emptyHintJob = null
                    hintView.visibility = View.VISIBLE
                    hintView.setText(R.string.text_retrieving_plugin_list_data)
                }
            }
        }
    }

    private fun disablePlugin(item: PluginCenterItem) {
        vm.setEnabled(contextRef, item.packageName, false)
        item.isEnabled = false
        item.enabledState = PluginEnabledState.DISABLED
        item.lastError = null
        adapter.notifyDataSetChanged()
    }

    /**
     * Enables [item] through the steps of its switch: authorization, the local network permission, the ABI and alignment
     * prompts, then the enabling itself (a live probe for AIDL plugins). [done] tells how it ended, a cancelled prompt
     * skipping the plugin; [quiet] (a batch, plugin-center Q226) shows no error dialog, the error stays on the row and goes
     * to the summary.
     * zh-CN: 按开关的步骤启用 [item]: 授权, 本地网络权限, ABI 与对齐提示, 然后启用本身 (AIDL 插件要实时探测). [done] 告知结果, 在提示中取消即跳过该插件;
     * [quiet] (批量操作, plugin-center Q226) 不弹出错误对话框, 错误留在行上并进入汇总.
     */
    private fun enableWithPrompts(item: PluginCenterItem, quiet: Boolean, done: (PluginCenterBatchRun.Outcome) -> Unit) {
        val skip = { done(PluginCenterBatchRun.Outcome.SKIPPED) }
        ensureAuthorized(item, quiet, onCancel = skip, onFailed = { done(PluginCenterBatchRun.Outcome.FAILED) }) { authorizedItem ->
            if (!PluginLocalNetworkPermission.isGranted(contextRef, authorizedItem.packageName)) {
                vm.setEnabled(contextRef, authorizedItem.packageName, false)
                authorizedItem.isEnabled = false
                authorizedItem.enabledState = PluginEnabledState.DISABLED
                authorizedItem.lastError = null
                adapter.notifyDataSetChanged()
            }
            PluginLocalNetworkPermission.runBeforeEnable(contextRef, authorizedItem.packageName, authorizedItem.title, onDenied = skip) {
                if (isAdded && _binding != null) {
                    PluginAbiCompatibilityPrompt.runBeforeEnable(contextRef, authorizedItem, onCancel = skip) {
                        when (authorizedItem.mechanism) {
                            PluginMechanism.SDK -> enableLegacyPlugin(authorizedItem, quiet, done)
                            PluginMechanism.AIDL -> enableAidlPlugin(authorizedItem, quiet = quiet, done = done)
                        }
                    }
                } else skip()
            }
        }
    }

    private fun ensureAuthorized(
        item: PluginCenterItem,
        quiet: Boolean = false,
        onCancel: () -> Unit = {},
        onFailed: () -> Unit = {},
        onAuthorized: (PluginCenterItem) -> Unit,
    ) {
        if (item.authorizedState == PluginAuthorizedState.OFFICIAL
            || item.authorizedState == PluginAuthorizedState.TRUSTED
            || item.authorizedState == PluginAuthorizedState.USER_GRANTED
        ) {
            onAuthorized(item)
            return
        }

        val authError = PluginError(PluginErrorCode.NOT_AUTHORIZED)
        vm.setEnabled(contextRef, item.packageName, false, authError)
        item.isEnabled = false
        item.enabledState = PluginEnabledState.DISABLED
        item.lastError = authError
        adapter.notifyDataSetChanged()

        val fingerprint = item.signingFingerprintSha256
        if (fingerprint.isNullOrBlank()) {
            // A batch names the reason in its summary instead (Q226). zh-CN: 批量操作改为在汇总中写明原因 (Q226).
            if (quiet) batchFailureMessages[item.packageName] = getString(R.string.text_unavailable)
            else ViewUtils.showToast(contextRef, getString(R.string.text_unavailable), true)
            vm.setEnabled(contextRef, item.packageName, false, authError)
            item.isEnabled = false
            item.enabledState = PluginEnabledState.DISABLED
            item.lastError = authError
            adapter.notifyDataSetChanged()
            onFailed()
            return
        }

        MaterialDialog.Builder(contextRef)
            .title(R.string.text_authorize_plugin)
            .content(R.string.text_authorize_plugin_content)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_authorize)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { d, _ ->
                PluginAuthorizationStore.grant(contextRef, item.packageName, fingerprint)
                item.authorizedState = PluginAuthorizedState.USER_GRANTED
                item.lastError = null
                d.dismiss()
                adapter.notifyDataSetChanged()
                onAuthorized(item)
            }
            .onNegative { d, _ ->
                d.dismiss()
                onCancel()
            }
            .cancelListener { onCancel() }
            .cancelable(true)
            .show()
    }

    private fun enableLegacyPlugin(item: PluginCenterItem, quiet: Boolean = false, done: (PluginCenterBatchRun.Outcome) -> Unit = {}) {
        val hostVersionError = buildHostVersionErrorIfNeeded(item)
        if (hostVersionError != null) {
            rejectEnableWithError(item, hostVersionError, quiet)
            done(PluginCenterBatchRun.Outcome.FAILED)
            return
        }
        vm.setEnabled(contextRef, item.packageName, true)
        item.isEnabled = true
        item.enabledState = PluginEnabledState.READY
        item.lastError = null
        adapter.notifyDataSetChanged()
        done(PluginCenterBatchRun.Outcome.DONE)
    }

    /**
     * Enables an AIDL plugin once a live probe succeeds. [afterInstall] marks the automatic enable after a fresh
     * installation, which writes no lasting off before the probe and keeps a switch decided during it.
     * zh-CN: 实时探测成功后启用 AIDL 插件. [afterInstall] 表示全新安装后的自动启用, 它在探测前不写入永久关闭, 并保留探测期间作出的开关决定.
     */
    private fun enableAidlPlugin(
        item: PluginCenterItem,
        afterInstall: AutoEnableAfterInstall? = null,
        quiet: Boolean = false,
        done: (PluginCenterBatchRun.Outcome) -> Unit = {},
    ) {
        if (!PluginLocalNetworkPermission.isGranted(contextRef, item.packageName)) return done(PluginCenterBatchRun.Outcome.SKIPPED)
        val hostVersionError = buildHostVersionErrorIfNeeded(item)
        if (hostVersionError != null) {
            rejectEnableWithError(item, hostVersionError, quiet)
            done(PluginCenterBatchRun.Outcome.FAILED)
            return
        }

        // Keep the logical state disabled until the live probe succeeds. This prevents other
        // plugin consumers from selecting a known-bad package during the enable attempt.
        // The automatic enable after an installation finds the plugin off already (suspended, or no record), and a
        // lasting off written here would survive a host stopped during the probe (java-libraries ROADMAP Q8).
        // zh-CN: 实时探测成功前保持逻辑禁用, 避免其他插件调用方在启用过程中选中异常包.
        // 安装后的自动启用遇到的插件已处于关闭 (挂起或无记录), 在此写入的永久关闭会在探测期间宿主被结束时保留下来 (java-libraries ROADMAP Q8).
        if (afterInstall == null) vm.setEnabled(contextRef, item.packageName, false)
        item.isEnabled = false
        item.enabledState = PluginEnabledState.DISABLED
        item.lastError = null
        adapter.notifyDataSetChanged()

        viewLifecycleOwner.lifecycleScope.launch {
            val error = try {
                probeAidlPlugin(item)
                null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                error
            }
            if (error != null) {
                val mapped = localizeBindBlocked(item, PluginErrorMapper.fromThrowable(error), error)
                val shouldRecommend = item.canActivate && PluginErrorMapper.shouldRecommendActivation(mapped)
                if (item.activatedState == PluginActivatedState.UNKNOWN && shouldRecommend) {
                    item.activatedState = PluginActivatedState.RECOMMENDED
                }
                // An official plugin blocked by the system keeps the hint localizeBindBlocked gave it ("activate first; if it
                // still fails ...", D29); PluginErrorMapper itself never sets a hint.
                // zh-CN: 被系统拦截的官方插件保留 localizeBindBlocked 给出的提示 ("可先激活; 仍失败时 ...", D29); PluginErrorMapper 本身不设置提示.
                val finalError = if (shouldRecommend) {
                    mapped.copy(
                        code = PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED,
                        recoverHint = mapped.recoverHint ?: getString(R.string.hint_try_clicking_the_activate_button_to_activate_the_plugin),
                    )
                } else mapped
                if (quiet) batchEnableFailures[item.packageName] = error else showEnableErrorDialog(item, finalError, error)
                vm.setEnabled(contextRef, item.packageName, false, finalError)
                item.isEnabled = false
                item.enabledState = PluginEnabledState.ERROR(finalError)
                item.lastError = finalError
                adapter.notifyDataSetChanged()
                done(PluginCenterBatchRun.Outcome.FAILED)
                return@launch
            }

            if (!PluginLocalNetworkPermission.isGranted(contextRef, item.packageName)) return@launch done(PluginCenterBatchRun.Outcome.SKIPPED)
            // The user may switch the plugin off while the automatic enable probes it: that choice stays.
            // zh-CN: 自动启用探测期间用户可能关闭了插件: 保留该选择.
            if (afterInstall != null &&
                !PluginEnableSuspension.mayAutoEnable(afterInstall.atInstall, PluginEnableStore.state(contextRef, item.packageName))
            ) return@launch
            vm.setEnabled(contextRef, item.packageName, true)
            item.isEnabled = true
            item.enabledState = PluginEnabledState.READY
            item.lastError = null
            adapter.notifyDataSetChanged()
            done(PluginCenterBatchRun.Outcome.DONE)
        }
    }

    /**
     * The automatic enable after a fresh installation, with the stored switch when the installation was observed.
     * zh-CN: 全新安装后的自动启用, 附带观察到安装时存储的开关.
     */
    private class AutoEnableAfterInstall(val atInstall: PluginEnableSuspension.State?)

    /**
     * A fresh installation observed by Plugin Center starts from the default switch instead of an off an earlier
     * installation of the package left behind (java-libraries ROADMAP appendix D Q8, see [PluginEnableSuspension.onFreshInstall]).
     * zh-CN: 插件中心观察到的全新安装从默认开关开始, 不再沿用该包早先安装留下的关闭 (java-libraries ROADMAP 附录 D Q8, 参见 [PluginEnableSuspension.onFreshInstall]).
     */
    private fun forgetEarlierOffAfterFreshInstall(context: Context, packageName: String) {
        val authorizedState = runCatching { PluginTrustManager.resolveTrustInfo(context, packageName).authorizedState }.getOrNull()
        @Suppress("DEPRECATION")
        val declaredAlignment = runCatching {
            PluginNativeAlignmentPolicy.parse(
                context.packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
                    .metaData?.get(org.autojs.plugin.common.api.PluginCapabilityKeys.NATIVE_PAGE_ALIGNMENT),
            )
        }.getOrNull()
        val alignment = declaredAlignment ?: vm.items.value.firstOrNull { it.packageName == packageName }?.nativePageAlignment
        val needsAlignmentWarning = PluginNativeAlignmentPolicy.needsWarning(
            alignment, org.autojs.autojs.core.plugin.nativealign.NativePageSize.current(),
        )
        val eligible = PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall(packageName, authorizedState, needsAlignmentWarning)
        if (PluginEnableStore.onFreshInstall(context, packageName, eligible)) {
            PluginCenterProcessLogger.i("Fresh installation of $packageName starts from the default switch: the off of an earlier installation was forgotten.")
        }
    }

    private fun buildHostVersionErrorIfNeeded(item: PluginCenterItem): PluginError? {
        val requires = item.requiresHostVersion ?: return null
        val hostVersion = item.hostVersionCode ?: BuildConfig.VERSION_CODE.toLong()
        if (hostVersion >= requires) return null
        return PluginError(
            code = PluginErrorCode.HOST_VERSION_TOO_LOW,
            message = "requiresHostVersion=$requires, hostVersionCode=$hostVersion",
            recoverHint = getString(
                R.string.hint_plugin_requires_higher_host_version_with_required_and_current,
                requires,
                hostVersion,
            ),
        )
    }

    private fun rejectEnableWithError(item: PluginCenterItem, error: PluginError, quiet: Boolean = false) {
        val throwable = IllegalStateException(error.message ?: error.recoverHint ?: getString(R.string.text_unknown))
        if (quiet) batchEnableFailures[item.packageName] = throwable else showEnableErrorDialog(item, error, throwable)
        vm.setEnabled(contextRef, item.packageName, false, error)
        item.isEnabled = false
        item.enabledState = PluginEnabledState.ERROR(error)
        item.lastError = error
        adapter.notifyDataSetChanged()
    }

    /**
     * The failure of enabling [item]: [mapped] from [raw], with the activation or settings action that may help.
     * [afterActivation] is true when the failure follows an activation ([tryEnableAfterWake]).
     * zh-CN: 启用 [item] 失败: 由 [raw] 映射出的 [mapped], 以及可能有帮助的激活或设置操作. 失败发生在激活之后 ([tryEnableAfterWake]) 时 [afterActivation] 为 true.
     */
    private fun showEnableErrorDialog(item: PluginCenterItem, mapped: PluginError, raw: Throwable, afterActivation: Boolean = false) {
        if (!isAdded) return

        val pm = contextRef.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(item.packageName)
        val wakeIntent = if (item.canActivate) PluginWakeManager.buildWakeIntent(contextRef, item.packageName) else null
        // An official plugin blocked by the system shows the system's message, not the host's generic permission text,
        // and offers its background settings, as the MCP Server hint of the drawer does (docs/issues/ROADMAP.md P25,
        // D24 / D29 / D30). A refused binding keeps "Activate" (an official plugin that is not woken by itself often
        // connects after one) until an activation was tried; then the settings are what is left (T123).
        // zh-CN: 被系统拦截的官方插件显示系统的消息而非宿主的通用权限文案, 并像抽屉的 MCP Server 提示一样提供其后台设置 (docs/issues/ROADMAP.md P25,
        // D24 / D29 / D30). 被拒绝的绑定保留 "激活" (不会被自动唤醒的官方插件激活一次后常能连上), 直到已经尝试过激活; 之后只剩设置可用 (T123).
        val bindBlocked = PluginBindBlockedHint.applies(authorizedStateOf(item), mapped)
        val shouldShowActivate = shouldShowActivateAction(item, mapped) && !(bindBlocked && afterActivation)

        val errorBody = mapped.message?.takeIf { bindBlocked && it.isNotBlank() } ?: raw.message ?: raw.toString()
        val messageParts = mutableListOf(
            contextRef.getString(R.string.text_exception_info) + contextRef.getString(R.string.symbol_colon_with_blank),
            errorBody,
        )
        val hintText = mapped.recoverHint?.takeIf { it.isNotBlank() }
            ?: when {
                mapped.code == PluginErrorCode.PROTOCOL_MISMATCH -> {
                    getString(R.string.hint_plugin_upgrade_required_due_to_protocol_mismatch)
                }
                mapped.code == PluginErrorCode.HOST_VERSION_TOO_LOW -> {
                    val required = item.requiresHostVersion ?: 0L
                    val host = item.hostVersionCode ?: BuildConfig.VERSION_CODE.toLong()
                    getString(
                        R.string.hint_plugin_requires_higher_host_version_with_required_and_current,
                        required,
                        host,
                    )
                }
                mapped.code == PluginErrorCode.PLUGIN_PROCESS_CRASHED -> {
                    getString(R.string.hint_plugin_process_failed_to_start)
                }
                shouldShowActivate -> {
                    getString(R.string.hint_try_clicking_the_activate_button_to_activate_the_plugin)
                }
                else -> null
            }
        if (!hintText.isNullOrBlank()) {
            messageParts += contextRef.getString(R.string.text_hint) + contextRef.getString(R.string.symbol_colon_with_blank)
            messageParts += hintText
        }
        val message = messageParts.joinToString("\n\n")

        MaterialDialog.Builder(contextRef)
            .title(R.string.error_failed_to_enable_the_plugin)
            .content(message)
            .neutralText(R.string.dialog_button_copy)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                ClipboardUtils.setClip(contextRef, errorBody)
                ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
            }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .apply {
                if (shouldShowActivate) {
                    positiveText(R.string.dialog_button_activate)

                    val openIntent = wakeIntent ?: launchIntent ?: run {
                        positiveColorRes(R.color.dialog_button_unavailable)
                        onPositive { d, _ ->
                            ViewUtils.showSnack(d.view, R.string.text_unavailable, false)
                        }
                        return@apply
                    }

                    positiveColorRes(R.color.dialog_button_attraction)
                    onPositive { d, _ ->
                        val started = openIntent.startSafely(contextRef, true)
                        d.dismiss()
                        if (started) {
                            item.activatedState = PluginActivatedState.UNKNOWN
                            adapter.notifyDataSetChanged()
                            tryEnableAfterWake(item)
                        }
                    }
                } else if (bindBlocked) {
                    positiveText(R.string.text_go_to_settings)
                    positiveColorRes(R.color.dialog_button_attraction)
                    onPositive { d, _ ->
                        d.dismiss()
                        IntentUtils.launchAppBackgroundSettings(contextRef, item.packageName)
                    }
                }
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
    }

    /**
     * Why Plugin Center switched [item] off for the time being (docs/issues/ROADMAP.md P25, D25): what happened, the
     * failure's message and, for an official plugin blocked by the system (D24 / D29), the localized hint with its
     * background settings (D30).
     * zh-CN: 插件中心为何暂时关闭 [item] (docs/issues/ROADMAP.md P25, D25): 发生了什么, 失败的消息, 被系统拦截的官方插件 (D24 / D29)
     * 另有本地化提示与后台设置入口 (D30).
     */
    private fun showSuspensionDialog(item: PluginCenterItem, reason: PluginSuspensionReason) {
        if (!isAdded) return
        val title = item.title.takeUnless { it.isBlank() } ?: item.packageName
        val bindBlocked = PluginBindBlockedHint.applies(authorizedStateOf(item), reason.code, reason.bindRefused)
        val colon = contextRef.getString(R.string.symbol_colon_with_blank)
        val messageParts = mutableListOf(getString(R.string.text_plugin_suspended_explanation, title))
        val errorBody = reason.message
        if (errorBody != null) {
            messageParts += contextRef.getString(R.string.text_exception_info) + colon
            messageParts += errorBody
        }
        if (bindBlocked) {
            messageParts += contextRef.getString(R.string.text_hint) + colon
            messageParts += PluginBindBlockedHint.hintText(contextRef, title)
        }
        MaterialDialog.Builder(contextRef)
            .title(R.string.text_plugin_suspended_title)
            .content(messageParts.joinToString("\n\n"))
            .apply {
                if (errorBody != null) {
                    neutralText(R.string.dialog_button_copy)
                    neutralColorRes(R.color.dialog_button_hint)
                    onNeutral { d, _ ->
                        ClipboardUtils.setClip(contextRef, errorBody)
                        ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
                    }
                }
                if (bindBlocked) {
                    positiveText(R.string.text_go_to_settings)
                    positiveColorRes(R.color.dialog_button_attraction)
                    onPositive { d, _ ->
                        d.dismiss()
                        IntentUtils.launchAppBackgroundSettings(contextRef, item.packageName)
                    }
                }
            }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .cancelable(false)
            .autoDismiss(false)
            .show()
    }

    /**
     * The signer state of [item] read now, as the item build reads it, falling back to the state the item carries.
     * zh-CN: 现在读取的 [item] 签名状态 (与条目构建的读取方式相同), 读取失败时使用条目携带的状态.
     */
    private fun authorizedStateOf(item: PluginCenterItem): PluginAuthorizedState =
        runCatching { PluginTrustManager.resolveTrustInfo(contextRef, item.packageName).authorizedState }.getOrNull() ?: item.authorizedState

    /**
     * [mapped] from [raw] for [item] as shown: an official plugin blocked by the system gets the localized hint (D24 / D29),
     * which for a refused binding suggests activating first while "Activate" is offered and no activation was tried
     * ([afterActivation]).
     * zh-CN: 为 [item] 显示的由 [raw] 映射出的 [mapped]: 被系统拦截的官方插件使用本地化提示 (D24 / D29); 绑定被拒绝, 提供 "激活" 且尚未尝试激活
     * ([afterActivation]) 时, 提示先激活.
     */
    private fun localizeBindBlocked(item: PluginCenterItem, mapped: PluginError, raw: Throwable, afterActivation: Boolean = false): PluginError {
        if (mapped.code != PluginErrorCode.BIND_SECURITY_EXCEPTION && !mapped.bindRefused) return mapped
        val title = item.title.takeUnless { it.isBlank() } ?: item.packageName
        return PluginBindBlockedHint.localize(mapped, raw, authorizedStateOf(item)) { refused ->
            PluginBindBlockedHint.hintText(contextRef, title, activateFirst = refused && !afterActivation && shouldShowActivateAction(item, mapped))
        }
    }

    private fun shouldShowActivateAction(item: PluginCenterItem, error: PluginError): Boolean {
        if (!item.canActivate) return false
        if (error.code == PluginErrorCode.PROTOCOL_MISMATCH) return false
        if (error.code == PluginErrorCode.HOST_VERSION_TOO_LOW) return false
        return error.code == PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED ||
                PluginErrorMapper.shouldRecommendActivation(error)
    }

    private fun tryEnableAfterWake(item: PluginCenterItem) {
        viewLifecycleOwner.lifecycleScope.launch {
            val delays = longArrayOf(300L, 700L, 1_500L, 3_000L, 5_000L)
            var lastError: Throwable? = null
            for (delayMs in delays) {
                delay(delayMs)
                if (!PluginLocalNetworkPermission.isGranted(contextRef, item.packageName)) return@launch
                val error = runCatching {
                    probeAidlPlugin(item)
                }.exceptionOrNull()
                if (error == null) {
                    if (isAdded && _binding != null) {
                        if (!PluginLocalNetworkPermission.isGranted(contextRef, item.packageName)) return@launch
                        vm.setEnabled(contextRef, item.packageName, true)
                        item.isEnabled = true
                        item.enabledState = PluginEnabledState.READY
                        item.lastError = null
                        item.activatedState = PluginActivatedState.DONE
                        adapter.notifyDataSetChanged()
                        ViewUtils.showToast(contextRef, getString(R.string.text_activated_successfully), true)
                    }
                    return@launch
                }
                if (error is CancellationException) {
                    return@launch
                }
                lastError = error
                if (!PluginErrorMapper.shouldRecommendActivation(PluginErrorMapper.fromThrowable(error))) {
                    break
                }
            }
            val error = lastError ?: return@launch
            if (isAdded && _binding != null) {
                val mapped = localizeBindBlocked(item, PluginErrorMapper.fromThrowable(error), error, afterActivation = true)
                vm.setEnabled(contextRef, item.packageName, false, mapped)
                item.isEnabled = false
                item.enabledState = PluginEnabledState.ERROR(mapped)
                item.lastError = mapped
                item.activatedState = PluginActivatedState.RECOMMENDED
                adapter.notifyDataSetChanged()
                showEnableErrorDialog(item, mapped, error, afterActivation = true)
            }
        }
    }

    private val nightModePrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        val ctx = contextRef
        val nightModeKeys = setOf(
            ctx.getString(R.string.key_night_mode),
            ctx.getString(R.string.key_night_mode_enabled),
            ctx.getString(R.string.key_auto_night_mode_enabled),
        )
        if (key in nightModeKeys) {
            scheduleNightModeIconRefresh()
        }
    }

    private suspend fun probeAidlPlugin(item: PluginCenterItem) {
        PluginEnableProbe.run(item.packageName) {
            // The user switched the plugin on (or it was just installed): wake it if the system refuses to bind it,
            // even though it is not enabled yet. zh-CN: 用户打开了插件开关 (或刚安装): 系统拒绝绑定时唤醒插件, 即使它尚未启用.
            withContext(PluginAutoWake.UserRequest) {
                probeAidlPluginService(item)
            }
        }
    }

    private suspend fun probeAidlPluginService(item: PluginCenterItem) {
        when (val action = item.serviceAction ?: PluginCenterViewModel.serviceActionFromEngine(item.engine)) {
            OcrPluginHost.ACTION_OCR -> {
                OcrPluginHost.probe(contextRef, item.packageName)
            }
            BarcodePluginHost.ACTION_BARCODE -> {
                BarcodePluginHost.probe(contextRef, item.packageName)
            }
            OpenccPluginHost.ACTION_OPENCC -> OpenccPluginHost.probe(contextRef, item.packageName)
            PinyinPluginHost.ACTION_PINYIN -> PinyinPluginHost.probe(contextRef, item.packageName)
            Pinyin4jPluginHost.ACTION_PINYIN4J -> Pinyin4jPluginHost.probe(contextRef, item.packageName)
            MediainfoPluginHost.ACTION_MEDIAINFO -> MediainfoPluginHost.probe(contextRef, item.packageName)
            ExplorerActionPluginActions.EXPLORER_ACTION -> PluginCenterServiceHosts.probe(action, contextRef, item.packageName)
            ScreenColorPickerPluginHost.ACTION_SCREEN_COLOR_PICKER -> ScreenColorPickerPluginHost.probe(contextRef, item.packageName)
            McpServerPluginHost.ACTION_MCP_SERVER -> McpServerPluginHost.probe(contextRef, item.packageName)
            ThreeStoveAgentActions.SERVICE_ACTION -> ThreeStoveAgentPluginHost.probeMetadata(contextRef, item.packageName)
            MailPluginHost.ACTION_MAIL -> MailPluginHost.probe(contextRef, item.packageName)
            EpubPluginHost.ACTION_EPUB -> EpubPluginHost.probe(contextRef, item.packageName)
            PdfPluginHost.ACTION_PDF -> PdfPluginHost.probe(contextRef, item.packageName)
            TerminalPluginHost.ACTION_TERMINAL -> TerminalPluginHost.probe(contextRef, item.packageName)
            BatchRenamePluginHost.ACTION_BATCH_RENAME -> BatchRenamePluginHost.probe(contextRef, item.packageName)
            GalleryPluginHost.ACTION_GALLERY -> GalleryPluginHost.probe(contextRef, item.packageName)
            ImageQuantPluginContract.ACTION_RUNTIME -> PluginInfoServiceHost.probe(contextRef, item.packageName)
            OfflineDocsPluginContract.ACTION -> withContext(Dispatchers.IO) {
                OfflineDocsPluginHost.probe(contextRef, item.packageName)
            }
            OpenCvPluginContract.ACTION_RUNTIME -> PluginInfoServiceHost.probe(contextRef, item.packageName)
            PluginToolContract.SERVICE_ACTION -> PluginToolProviderHost.probe(contextRef, item.packageName)
            YoloContract.SERVICE_ACTION -> {
                YoloPluginHost.probePackage(contextRef, item.packageName)
            }
            else -> {
                when {
                    item.isOcrService || item.engine in OCR_SERVICE_ENGINES -> OcrPluginHost.probe(contextRef, item.packageName)
                    item.isBarcodeService || item.engine in BARCODE_SERVICE_ENGINES -> BarcodePluginHost.probe(contextRef, item.packageName)
                    else -> PluginInfoServiceHost.probe(contextRef, item.packageName)
                }
            }
        }
    }

    private fun scheduleAutoEnableAfterInstall(packageName: String) {
        val atInstall = PluginEnableStore.state(contextRef, packageName)
        viewLifecycleOwner.lifecycleScope.launch {
            repeat(8) { index ->
                delay(if (index == 0) 500L else 700L)
                if (!isAdded || _binding == null) return@launch
                // The first rows of a load come from the package snapshot, which never binds the plugin: judge the
                // installation once the complete discovery has shown whether the plugin answers.
                // zh-CN: 一次加载的最初几行来自不绑定插件的包快照: 待完整发现确认插件能否响应后再判断这次安装.
                if (withTimeoutOrNull(AUTO_ENABLE_DISCOVERY_TIMEOUT_MS) { vm.indexLoaded.first { it } } == null) return@launch
                if (!isAdded || _binding == null) return@launch

                val item = vm.items.value.firstOrNull { it.packageName == packageName && it.isInstalled } ?: return@repeat
                // Official Agent installations are enabled by the shared default policy, including
                // installs completed while this page was stopped. Never override a saved opt-out.
                if (item.engine == ThreeStoveAgentIds.ENGINE && item.authorizedState == PluginAuthorizedState.OFFICIAL) return@launch
                // Default-off engines are auto-enabled only for the host's official signer; the
                // runtime still reads the saved record, so adb sideloads stay disabled.
                // zh-CN: 默认关闭的引擎仅对宿主官方签名自动启用; 运行时仍只读取已保存的记录, adb 侧装保持关闭.
                val canAutoEnable = PluginDefaultEnabledPolicy.shouldAutoEnableAfterInstall(item.engine, item.authorizedState)
                if (!canAutoEnable || item.isEnabled) return@launch
                if (PluginNativeAlignmentPolicy.needsWarning(
                        item.nativePageAlignment, org.autojs.autojs.core.plugin.nativealign.NativePageSize.current(),
                    )) {
                    markEnableFailedAfterInstall(packageName)
                    return@launch
                }
                // A refused binding means a system (ColorOS) that binds no plugin before it ran once, and discovery does not
                // wake a new plugin: enable it through the switch's wake and probe instead of waiting. Other systems never
                // refuse the binding, so their wait for the probe of the fresh installation is unchanged.
                // zh-CN: 绑定被拒说明系统 (ColorOS) 在插件运行过一次之前不允许绑定, 而发现过程不会唤醒新插件: 改用与开关相同的
                // 唤醒与探测启用, 不再等待. 其他系统不会拒绝绑定, 因此其等待全新安装探测的流程不变.
                if (item.isAwaitingFreshInstallProbe() && item.lastError?.bindRefused != true) {
                    vm.load(contextRef, forceRefreshIndex = false, sourceScope = sourceScope)
                    return@repeat
                }
                val requiresHostVersion = item.requiresHostVersion
                val hostVersion = item.hostVersionCode ?: BuildConfig.VERSION_CODE.toLong()
                if (requiresHostVersion != null && hostVersion < requiresHostVersion) {
                    markEnableFailedAfterInstall(packageName)
                    return@launch
                }

                // An off the user switched, or a policy wrote, after the installation is a decision and stays.
                // zh-CN: 安装之后用户关闭或策略写入的关闭属于决定, 予以保留.
                if (!PluginEnableSuspension.mayAutoEnable(atInstall, PluginEnableStore.state(contextRef, packageName))) return@launch
                when (item.mechanism) {
                    PluginMechanism.SDK -> enableLegacyPlugin(item)
                    PluginMechanism.AIDL -> enableAidlPlugin(item, AutoEnableAfterInstall(atInstall))
                }
                return@launch
            }
        }
    }

    private fun PluginCenterItem.isAwaitingFreshInstallProbe(): Boolean {
        val error = lastError ?: return false
        return error.code in AUTO_ENABLE_RETRYABLE_ERROR_CODES
    }

    override fun onStart() {
        super.onStart()
        if (::contextRef.isInitialized) {
            registerSortPrefListener(contextRef)
            if (!isScopedLibraryMode) {
                PluginFilterStore.registerOnSharedPreferenceChangeListener(contextRef, filterPrefListener)
            }
            PluginOnlineSettingsStore.registerOnSharedPreferenceChangeListener(onlinePrefListener)
            Pref.registerOnSharedPreferenceChangeListener(nightModePrefListener)

            // Sync with latest persisted state (e.g., changed while fragment was stopped).
            // zh-CN: 同步最新的持久化状态 (如在 Fragment 停止期间被修改).
            // Returning from an installer or plugin settings must keep action positions when list preferences are unchanged.
            // zh-CN: 从安装器或插件设置返回且列表偏好未变化时, 应继续保留操作位置.
            currentSort = loadPersistedSort(contextRef)
            val filterState = loadFilterState(contextRef)
            if (filterState != currentFilterState) actionPositionPolicy.clear()
            currentFilterState = filterState
            renderList()
            // A plugin uninstalled for a planned reinstall while this page was stopped installs now that it is shown (P3.5);
            // after onStart, so the page counts as shown (T17).
            // zh-CN: 本页面停止期间为计划中的重装而卸载的插件, 在页面显示后开始安装 (P3.5); 放在 onStart 之后, 使页面已算作显示 (T17).
            viewLifecycleOwner.lifecycleScope.launch { PluginDownloads.reinstalls(contextRef).resume() }
        }

        pkgReceiver ?: run registerPackageReceiver@{
            pkgReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val data = intent.data ?: return
                    val packageName = data.schemeSpecificPart ?: return
                    val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                    when (intent.action) {
                        Intent.ACTION_PACKAGE_ADDED -> {
                            // Package installation (update) does not record "Recently installed" when replacing, but will refresh.
                            // zh-CN: 替换安装 (更新) 不记录 "最近安装", 但会刷新.
                            if (!replacing) {
                                PluginRecentStore.setLastInstalled(packageName)
                                PluginCenterAttentionStore.recordFreshInstall(context, packageName)
                                forgetEarlierOffAfterFreshInstall(context, packageName)
                                vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)
                                scheduleAutoEnableAfterInstall(packageName)
                                return
                            }

                            // Debounce refresh when replacing, to avoid transient "missing pluginInfo" state.
                            // zh-CN: 替换安装时对刷新做去抖, 避免短暂的 "pluginInfo 缺失" 中间态.
                            pkgChangeRefreshJob?.cancel()
                            pkgChangeRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
                                delay(1500L)
                                if (isAdded && _binding != null) {
                                    vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)
                                }
                            }
                        }
                        Intent.ACTION_PACKAGE_REMOVED -> {
                            // Package uninstallation (pre-update phase) does not record "Recently uninstalled" when replacing.
                            // zh-CN: 替换卸载 (更新前阶段) 不记录 "最近卸载".
                            if (!replacing) {
                                // A planned reinstall of a lower matched version installs now (P3.5). zh-CN: 计划中的配套版本降级重装此时开始安装 (P3.5).
                                PluginDownloads.reinstalls(context).onUninstalled(packageName)
                                PluginRecentStore.setLastUninstalled(packageName)
                                PluginCenterAttentionStore.forget(context, packageName)
                                vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)
                                return
                            }

                            // Debounce refresh when replacing, to avoid transient "missing pluginInfo" state.
                            // zh-CN: 替换卸载时对刷新做去抖, 避免短暂的 "pluginInfo 缺失" 中间态.
                            pkgChangeRefreshJob?.cancel()
                            pkgChangeRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
                                delay(1500L)
                                if (isAdded && _binding != null) {
                                    vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)
                                }
                            }
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            }
            requireContext().registerReceiver(pkgReceiver, filter)
        }
    }

    override fun onStop() {
        super.onStop()
        resumeRefreshPolicy.onStopped()
        if (::contextRef.isInitialized) {
            unregisterSortPrefListener(contextRef)
            if (!isScopedLibraryMode) {
                PluginFilterStore.unregisterOnSharedPreferenceChangeListener(contextRef, filterPrefListener)
            }
            PluginOnlineSettingsStore.unregisterOnSharedPreferenceChangeListener(onlinePrefListener)
            Pref.get().unregisterOnSharedPreferenceChangeListener(nightModePrefListener)
        }
        pkgChangeRefreshJob?.cancel()
        pkgChangeRefreshJob = null
        nightModeRefreshJob?.cancel()
        nightModeRefreshJob = null
        stopSwipeRefreshIndicator()
        pkgReceiver?.let { runCatching { requireContext().unregisterReceiver(it) } }
        pkgReceiver = null
    }

    override fun onResume() {
        super.onResume()
        // The settings page may have changed the column settings meanwhile. zh-CN: 设置页可能已修改列数设置.
        reloadColumnSettings()
        var shouldReloadForNightMode = false
        if (::contextRef.isInitialized) {
            val currentNightModeEnabled = isNightModeEnabled()
            val hasNightModeChanged = lastNightModeEnabled != null && lastNightModeEnabled != currentNightModeEnabled
            if (hasNightModeChanged) {
                shouldReloadForNightMode = true
            }
            lastNightModeEnabled = currentNightModeEnabled
        }
        // A ViewPager tab switch does not stop this Fragment, and package broadcasts
        // remain registered while it is STARTED. Only catch up after a real STOPPED
        // interval (such as visiting another Activity), or when icon mode changed.
        // zh-CN: ViewPager 标签切换不会停止此 Fragment, 且处于 STARTED 时
        // 包广播仍保持注册. 仅在真正经历 STOPPED (如访问其他 Activity) 后补刷,
        // 或在图标模式变化时刷新.
        if (resumeRefreshPolicy.consumeRefreshOnResume(shouldReloadForNightMode) && ::contextRef.isInitialized) {
            vm.load(contextRef, forceRefreshIndex = false, sourceScope = sourceScope, forceRender = shouldReloadForNightMode)
        }
    }

    private fun scheduleNightModeIconRefresh(force: Boolean = false) {
        nightModeRefreshJob?.cancel()
        nightModeRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(NIGHT_MODE_ICON_REFRESH_DELAY_MS)
            if (!isAdded || _binding == null || !::contextRef.isInitialized) return@launch
            val currentNightModeEnabled = isNightModeEnabled()
            if (!force && lastNightModeEnabled == currentNightModeEnabled) return@launch
            lastNightModeEnabled = currentNightModeEnabled
            vm.load(contextRef, forceRefreshIndex = false, sourceScope = sourceScope, forceRender = true)
        }
    }

    private fun isNightModeEnabled(): Boolean = ViewUtils.isNightModeEnabled

    override fun onDestroy() {
        // Closing the page (or the main page) ends the session; recreating it for a configuration change does not.
        // zh-CN: 关闭页面 (或主页面) 会结束会话; 因配置变化而重建不会.
        if (activity?.isChangingConfigurations != true) onAttentionSessionEnded()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val saved = if (selection.isActive) selection.packageNames else selectionToRestore
        if (!saved.isNullOrEmpty()) outState.putStringArrayList(STATE_SELECTION, ArrayList(saved))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        batchRun?.cancel()
        batchRun = null
        batchPrompt?.dismiss()
        batchPrompt = null
        batchSummaryDialog?.dismiss()
        batchSummaryDialog = null
        selection.onChanged = null
        selection.clear()
        selectableItems = emptyList()
        selectionToolbar?.detach()
        selectionToolbar = null
        multiColumnPinch?.detach()
        multiColumnPinch = null
        notifySelectionActive(false)
        actionPositionPolicy.clear()
        renderedSortSelection = null
        categoryController?.release()
        installHost?.close()
        installHost = null
        updateAllChecklist?.dismiss()
        updateAllChecklist = null
        updateAllBanner = null
        updatableEntries = emptyList()
        if (::listSubmitter.isInitialized) {
            listSubmitter.cancel()
        }
        if (::itemViewPreloader.isInitialized) {
            itemViewPreloader.cancel()
        }
        if (::adapter.isInitialized) {
            adapter.clearPreloadedItemViews()
        }
        pendingInitialRenderItems = null
        isInitialViewportReady = false
        emptyHintJob?.cancel()
        emptyHintJob = null
        pkgChangeRefreshJob?.cancel()
        pkgChangeRefreshJob = null
        nightModeRefreshJob?.cancel()
        nightModeRefreshJob = null
        swipeRefreshIndicatorJob?.cancel()
        swipeRefreshIndicatorJob = null
        latestIndexLoaded = false
        _binding = null
    }

    // Sort strategy for rendering list.
    // zh-CN: 用于渲染列表的排序策略.
    enum class Sort(
        val titleRes: Int,
        val defaultAscending: Boolean,
    ) {
        TITLE_ASC(R.string.text_sort_strategy_name, true),
        LAST_UPDATE_DESC(R.string.text_sort_strategy_last_update_time, false),
        PACKAGE_SIZE_DESC(R.string.text_sort_strategy_package_size, false),
        MECHANISM(R.string.text_sort_strategy_mechanism, true),
        VERSION_CODE_DESC(R.string.text_sort_strategy_version_code, false),
        FIRST_INSTALL_TIME_DESC(R.string.text_sort_strategy_first_install_time, false),
        PACKAGE_NAME_ASC(R.string.text_sort_strategy_package_name, true),
        AUTHOR_ASC(R.string.text_sort_strategy_author, true),
        SOURCE(R.string.text_sort_strategy_source, true),
        VERSION_RELEASE_TIME_DESC(R.string.text_sort_strategy_version_release_time, false),
        // Append new values to preserve saved sort ordinals.
        // zh-CN: 新值追加在末尾, 保留已存储的排序序号.
        STATUS(R.string.text_sort_strategy_status, true),
        ;

        fun defaultSecondarySort(): Sort = when (this) {
            LAST_UPDATE_DESC -> TITLE_ASC
            else -> LAST_UPDATE_DESC
        }

        companion object {
            fun defaultPrimarySort(): Sort = STATUS

            fun primarySortDisplayOrder(): List<Sort> = listOf(
                STATUS,
                TITLE_ASC,
                LAST_UPDATE_DESC,
                PACKAGE_SIZE_DESC,
                VERSION_RELEASE_TIME_DESC,
                VERSION_CODE_DESC,
                MECHANISM,
                SOURCE,
                FIRST_INSTALL_TIME_DESC,
                AUTHOR_ASC,
                PACKAGE_NAME_ASC,
            )

            fun secondaryCandidatesFor(primary: Sort): List<Sort> = primarySortDisplayOrder()
                .filter { it != primary }
        }
    }

    // zh-CN: 用于渲染列表的筛选策略.
    companion object {
        private const val ARG_SOURCE_SCOPE = "arg_source_scope"
        private const val ARG_VARIANT_DISPLAY_MODE = "arg_variant_display_mode"
        private const val ARG_INITIAL_QUERY = "arg_initial_query"
        private const val STATE_SELECTION = "state_selection"
        private const val NIGHT_MODE_ICON_REFRESH_DELAY_MS = 120L
        private const val SWIPE_REFRESH_MAX_VISIBLE_MS = 8_000L
        private const val AUTO_ENABLE_DISCOVERY_TIMEOUT_MS = 20_000L

        // Rows kept for reuse: RecyclerView's default for one column, three grid rows' worth with several.
        // zh-CN: 留作复用的行: 单列时为 RecyclerView 的默认值, 多列时为三个网格行的数量.
        private const val RECYCLED_ROWS_SINGLE_COLUMN = 5
        private const val RECYCLED_ROWS_PER_COLUMN = 3
        private val OCR_SERVICE_ENGINES = setOf("mlkit-ocr", "paddle-ocr", "rapid-ocr")
        private val BARCODE_SERVICE_ENGINES = setOf("mlkit-barcode")
        private val AUTO_ENABLE_RETRYABLE_ERROR_CODES = setOf(
            PluginErrorCode.SERVICE_NOT_FOUND,
            PluginErrorCode.BIND_FAILED,
            PluginErrorCode.HANDSHAKE_TIMEOUT,
            PluginErrorCode.DEAD_OBJECT,
        )
        fun newInstance(
            sourceScope: PluginIndexSource?,
            variantDisplayMode: PluginVariantDisplayMode = PluginVariantDisplayMode.STANDARD,
            initialQuery: String? = null,
        ): PluginCenterFragment {
            return PluginCenterFragment().apply {
                arguments = Bundle().apply {
                    if (sourceScope != null) {
                        putString(ARG_SOURCE_SCOPE, sourceScope.name)
                    }
                    putString(ARG_VARIANT_DISPLAY_MODE, variantDisplayMode.name)
                    initialQuery?.takeIf { it.isNotBlank() }?.let {
                        putString(ARG_INITIAL_QUERY, it)
                    }
                }
            }
        }
    }

}
