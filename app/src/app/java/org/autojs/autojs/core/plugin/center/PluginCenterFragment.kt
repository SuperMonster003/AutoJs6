package org.autojs.autojs.core.plugin.center

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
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
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs.ui.widget.MultiColumnPinch
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.FragmentPluginCenterBinding
import org.autojs.autojs6.databinding.PluginCenterPaneBinding
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract
import org.autojs.plugin.opencv.api.OpenCvPluginContract
import org.autojs.plugin.tool.api.PluginToolContract
import org.autojs.plugin.yolo.api.YoloContract

class PluginCenterFragment : Fragment(R.layout.fragment_plugin_center) {

    private var _binding: FragmentPluginCenterBinding? = null
    private val binding get() = _binding!!

    private val vm: PluginCenterViewModel by viewModels()
    private lateinit var contextRef: Context

    // The panes of the list (docs/multi-column/ROADMAP.md P4.1) while the page has its view: pane 0 is the list of the
    // layout, the only pane in the "Tiled" mode. What each pane keeps through a recreated view is in paneStates.
    // zh-CN: 页面有视图期间列表的各栏 (docs/multi-column/ROADMAP.md P4.1): 第 0 栏是布局中的列表, "平铺" 模式下只有这一栏.
    // 各栏在视图重建后仍保留的内容在 paneStates 中.
    private val panes = ArrayList<PluginCenterPane>()
    private val paneStates = arrayListOf(PluginCenterPane.State())
    private var activePaneIndex = 0

    /** The pane the toolbar acts on (search, sort, filter). zh-CN: 工具栏 (搜索, 排序, 筛选) 作用的栏. */
    private val activePane: PluginCenterPane? get() = panes.getOrNull(activePaneIndex) ?: panes.firstOrNull()

    private var pkgReceiver: BroadcastReceiver? = null

    // Job for debouncing package change refresh during replacing install/update.
    // zh-CN: 用于在替换安装/更新期间对包变更刷新进行去抖的 Job.
    private var pkgChangeRefreshJob: Job? = null

    private val resumeRefreshPolicy = PluginCenterResumeRefreshPolicy()
    private var latestIndexLoaded: Boolean = false
    private var lastNightModeEnabled: Boolean? = null
    private var nightModeRefreshJob: Job? = null
    private var swipeRefreshIndicatorJob: Job? = null

    // Latest full list from ViewModel (unfiltered).
    // zh-CN: 来自 ViewModel 的最新完整列表 (未过滤).
    private var latestFullItems: List<PluginCenterItem> = emptyList()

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

    private val paneHost = object : PluginCenterPane.Host {
        override val fragment: Fragment get() = this@PluginCenterFragment
        override val sourceScope: PluginIndexSource? get() = this@PluginCenterFragment.sourceScope
        override val variantDisplayMode: PluginVariantDisplayMode get() = this@PluginCenterFragment.variantDisplayMode
        override val isDeferredPage: Boolean get() = this@PluginCenterFragment.isDeferredPage
        override fun isViewAlive() = _binding != null
        override fun isIndexLoaded() = vm.indexLoaded.value
        override fun onCategoryChanged(pane: PluginCenterPane) = renderList()
        override fun columnSetting(): Int = this@PluginCenterFragment.columnSetting()
    }

    // The panes of the page in the "Split" and "Split + tiled" modes (docs/multi-column/ROADMAP.md P4.2): the container
    // creates panes 1 and up as its width and the settings ask, and lets go of those that leave; the pane touched last
    // is the active one, which the toolbar acts on.
    // zh-CN: "分栏" 与 "分栏 + 平铺" 模式下页面的各栏 (docs/multi-column/ROADMAP.md P4.2): 容器按其宽度与设置新建第 1 栏起的各栏,
    // 并释放离开的栏; 最近触碰的栏为活动栏, 工具栏作用于它.
    private val paneContainerHost = object : MultiColumnPanes.Host {
        override fun createPane(index: Int, change: MultiColumnPanes.Change): View {
            val container = binding.pluginCenterPanes
            val paneBinding = PluginCenterPaneBinding.inflate(layoutInflater, container, false)
            // A recreated page, or one that got wider again, gives the pane back what it had (T43); a pane the settings
            // took away left a fresh state behind, so one they add starts without a query or a scroll position (T44).
            // zh-CN: 重建的页面, 或再次变宽的页面, 把栏原有的内容还给它 (T43); 被设置去掉的栏留下的是空状态, 因此设置新增的栏不带搜索词与
            // 滚动位置 (T44).
            while (paneStates.size <= index) paneStates += PluginCenterPane.State()
            val pane = PluginCenterPane(
                index, paneBinding, newAdapter(), paneHost, PluginCenterPaneMemory.of(contextRef, index, sourceScope), paneStates[index], preload = false,
            )
            panes += pane
            bindPane(pane)
            return paneBinding.root
        }

        override fun onPaneRemoved(index: Int, view: View, change: MultiColumnPanes.Change) {
            val pane = panes.firstOrNull { it.index == index } ?: return
            multiColumnPinch?.detach(pane.recyclerView)
            selectionToolbar?.detachList(pane.recyclerView)
            // A pane the page got too narrow for keeps everything and comes back as it was; one the settings no longer ask
            // for keeps its stored sort and filter, its query, scroll and category go, with those of the panes after it
            // (T43, as the file page does, T30).
            // zh-CN: 因页面变窄而离开的栏保留全部内容, 回来时原样恢复; 设置不再需要的栏保留已存储的排序与筛选, 其搜索词, 滚动位置与分类
            // 连同其后各栏的一并丢弃 (T43, 与文件页的 T30 相同).
            val keep = change == MultiColumnPanes.Change.RESIZE
            if (keep) pane.saveScroll()
            pane.release(forgetCategory = !keep)
            panes.remove(pane)
            if (!keep) {
                for (after in index until paneStates.size) {
                    paneStates[after] = PluginCenterPane.State()
                    if (after > index) PluginCenterCategoryController.forget(this@PluginCenterFragment, sourceScope, variantDisplayMode, after)
                }
            }
        }

        override fun onActivePaneChanged(index: Int) {
            activePaneIndex = index
            updateActiveMarks()
            onActiveQueryChanged?.invoke(activePane?.query)
        }

        override fun onLayoutChanged(layout: MultiColumnPolicy.Layout) {
            panes.forEach { it.grid.reload() }
            paneToActivate?.let { index ->
                paneToActivate = null
                binding.pluginCenterPanes.setActive(index)
            }
            updateActiveMarks()
            // A pane came or went after the list was rendered: render it again for the new panes (before the first list the
            // data renders them all).
            // zh-CN: 列表渲染之后有栏增减: 为新的栏重新渲染 (首次得到列表之前, 由数据统一渲染).
            if (renderedPaneCount > 0 && panes.size != renderedPaneCount) renderList()
        }
    }

    // A value of a group laid out in place of the stored one while a pinch or the slider of the bar moves (T8, T9).
    // zh-CN: 缩放或浮动条滑块移动期间代替已存储值用来排列的某一组的数字 (T8, T9).
    private var columnPreview: Pair<MultiColumnGroup, Int>? = null

    // The active pane saved with the page, made active again after the first layout of a recreated view.
    // zh-CN: 随页面保存的活动栏, 在重建的视图首次排列后重新设为活动栏.
    private var paneToActivate: Int? = null

    // How many panes the last rendering of the list served. zh-CN: 最近一次渲染列表时服务的栏数.
    private var renderedPaneCount = 0

    /**
     * Called when the active pane changes with its query, so the search box shows what the search acts on (T45).
     * zh-CN: 活动栏变化时以其搜索词调用, 使搜索框显示搜索所作用的内容 (T45).
     */
    var onActiveQueryChanged: ((String?) -> Unit)? = null

    // The stored sort or filter changed (another page of Plugin Center, a restored backup): every pane reads its own again.
    // zh-CN: 已存储的排序或筛选发生变化 (插件中心的其他页面, 恢复的备份): 每栏重新读取各自的设置.
    private val sortPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        viewLifecycleOwner.lifecycleScope.launch {
            if (panes.isEmpty()) return@launch
            panes.forEach(PluginCenterPane::reloadPrefs)
            renderList()
        }
    }

    private val filterPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!isAdded || _binding == null) return@OnSharedPreferenceChangeListener
        viewLifecycleOwner.lifecycleScope.launch {
            if (panes.isEmpty()) return@launch
            panes.forEach(PluginCenterPane::reloadPrefs)
            renderList()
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
        paneStates[0].query = arguments?.getString(ARG_INITIAL_QUERY)?.takeIf { it.isNotBlank() }
        variantDisplayMode = arguments?.getString(ARG_VARIANT_DISPLAY_MODE)
            ?.runCatching { PluginVariantDisplayMode.valueOf(this) }
            ?.getOrNull()
            ?: PluginVariantDisplayMode.STANDARD
        vm.listsDeferred = isDeferredPage
        selectionToRestore = savedInstanceState?.getStringArrayList(STATE_SELECTION)?.takeIf { it.isNotEmpty() && !isDeferredPage }
        savedInstanceState?.let(::restorePaneStates)
    }

    /**
     * Restores what each pane keeps through a recreated page: its query and scroll position, and which pane was active.
     * zh-CN: 恢复各栏在页面重建后保留的内容: 搜索词与滚动位置, 以及哪一栏是活动栏.
     */
    private fun restorePaneStates(saved: Bundle) {
        val queries = saved.getStringArrayList(STATE_PANE_QUERIES) ?: return
        val scrolls = saved.getIntArray(STATE_PANE_SCROLLS) ?: IntArray(0)
        paneStates.clear()
        queries.forEachIndexed { index, query ->
            paneStates += PluginCenterPane.State(query.takeIf { it.isNotBlank() }).also { state ->
                state.scrollPosition = scrolls.getOrElse(index * 2) { RecyclerView.NO_POSITION }
                state.scrollOffset = scrolls.getOrElse(index * 2 + 1) { 0 }
            }
        }
        if (paneStates.isEmpty()) paneStates += PluginCenterPane.State()
        activePaneIndex = saved.getInt(STATE_ACTIVE_PANE, 0)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPluginCenterBinding.bind(view)

        val context = requireContext().also { contextRef = it }
        lastNightModeEnabled = isNightModeEnabled()

        latestIndexLoaded = false

        // Pane 0: the list of the layout with the query of the arguments, the sort and the filter of the page (P4.1).
        // zh-CN: 第 0 栏: 布局中的列表, 使用参数中的搜索词与页面的排序和筛选 (P4.1).
        val pane0 = PluginCenterPane(
            0, binding.pluginCenterPane, newAdapter(), paneHost, PluginCenterPaneMemory.of(context, 0, sourceScope), paneStates[0], preload = true,
        )
        panes += pane0
        // The container makes the saved active pane active again once it has laid out the panes.
        // zh-CN: 容器排列各栏后, 再把保存的活动栏设为活动栏.
        paneToActivate = activePaneIndex.takeIf { it > 0 }
        activePaneIndex = 0
        renderedPaneCount = 0

        // The selection toolbar keeps the list clear of the navigation bar, or of itself while it shows (plugin-center P25).
        // zh-CN: 选择工具栏让列表避开导航栏, 显示期间避开工具栏自身 (plugin-center P25).
        selectionToolbar = PluginCenterSelectionToolbar(
            context = context,
            binding = binding.pluginCenterSelection,
            recyclerView = pane0.recyclerView,
            isSelectionActive = { selection.isActive },
            setRefreshEnabled = { enabled -> panes.forEach { it.binding.pluginCenterSwipeRefresh.isEnabled = enabled } },
            onAction = ::runBatchAction,
            onSelectAll = { select -> if (select) selection.selectAll(selectableItems) else selection.clear() },
            onClose = { selection.clear() },
        ).also { it.configureListBottomPadding(0f, clipToPadding = false) }
        selection.onChanged = ::onSelectionChanged
        // Snackbars of the screen stay above the selection toolbar while it shows (docs/multi-column/ROADMAP.md P9.1, T64).
        // zh-CN: 选择工具栏显示期间, 屏幕上的 snackbar 位于其上方 (docs/multi-column/ROADMAP.md P9.1, T64).
        ViewUtils.setSnackbarAnchor(binding.root) { _binding?.pluginCenterSelection?.root?.takeIf { selectionToolbar?.isShown == true } }

        // A pinch on any list of the page changes the number of columns, or of panes in the "Split" mode, and shows the
        // floating bar (docs/multi-column/ROADMAP.md T8 / T9, P4.2).
        // zh-CN: 在页面的任一列表上双指缩放改变列数 ("分栏" 模式下为栏数) 并显示浮动条 (docs/multi-column/ROADMAP.md T8 / T9, P4.2).
        if (!isDeferredPage) {
            val container = binding.pluginCenterPanes
            multiColumnPinch = MultiColumnPinch(
                container = binding.pluginCenterListArea,
                store = PluginCenterKeys.MULTI_COLUMN,
                supportsSplit = PluginCenterColumns.SUPPORTS_SPLIT,
                page = object : MultiColumnPinch.Page {
                    override fun canPinch() = _binding != null && !isRefreshing() && panes.any { it.adapter.itemCount > 0 }
                    override fun landscape() = container.landscape()

                    override fun current(group: MultiColumnGroup) = when (group) {
                        MultiColumnGroup.PANES -> container.panes.size
                        else -> (activePane ?: pane0).grid.columns
                    }

                    override fun limit(group: MultiColumnGroup) = when (group) {
                        MultiColumnGroup.PANES -> container.maxPanes()
                        else -> (activePane ?: pane0).grid.maxColumns()
                    }

                    override fun preview(group: MultiColumnGroup, setting: Int?) {
                        columnPreview = setting?.let { group to it }
                        container.preview(group, setting)
                        panes.forEach { it.grid.reload() }
                    }

                    override fun onChanged() = reloadColumnSettings()
                    override fun openDialog() {
                        showColumnsDialog()
                    }

                    override fun obstacles(): List<View?> {
                        val toolbar = _binding?.pluginCenterSelection?.root?.takeIf { selectionToolbar?.isShown == true }
                        return listOf(toolbar) + multiColumnObstacles()
                    }
                },
            ).also { it.attach(pane0.recyclerView) }
        }

        installHost = PluginDownloads.hosts(context).register(this) { it.attentionSessionActive }
        updateAllBanner = PluginUpdateAllBanner(binding.pluginCenterUpdateAllBannerStub) { showUpdateAll() }

        // Pull-to-refresh: force refresh index every time (still respects backoff window). The indicator shows on the pane
        // pulled; the page loads once for all panes.
        // zh-CN: 下拉刷新: 每次都强制刷新索引 (仍遵守退避窗口). 指示器显示在被下拉的栏上; 页面为所有栏只加载一次.
        setRefreshListener(pane0)

        // The panes of the split modes; the page of deferred plugins keeps one pane (T40).
        // zh-CN: 分栏模式的各栏; 暂缓插件页面保持一栏 (T40).
        binding.pluginCenterPanes.setup(
            PluginCenterColumns.multiColumnPolicy, PluginCenterKeys.MULTI_COLUMN, PluginCenterColumns.SUPPORTS_SPLIT && !isDeferredPage, paneContainerHost,
        )

        // First entry: local priority + index async.
        // zh-CN: 首次进入: 本地优先 + 索引异步.
        vm.load(context, forceRefreshIndex = false, sourceScope = sourceScope)

        // Subscribe to list data.
        // zh-CN: 订阅列表数据.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.items.collectLatest { list ->
                latestFullItems = list
                renderList()
                if (list.isNotEmpty() && isRefreshing()) {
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
                panes.forEach { pane -> pane.updateEmptyHint(pane.items(), loaded, latestFullItems) }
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
                    panes.forEach { pane -> pane.adapter.let { if (it.itemCount > 0) it.notifyItemRangeChanged(0, it.itemCount) } }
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

    /**
     * The adapter of a pane: its rows act on the plugins of the page; every pane gets its own (P4.1).
     * zh-CN: 一栏的适配器: 其各行对页面的插件进行操作; 每栏各有一个 (P4.1).
     */
    private fun newAdapter() = PluginCenterItemAdapter(object : PluginCenterItemAdapter.Listener {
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
            MaterialDialog.Builder(contextRef)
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

    // The notes of the rows of the "Deferred plugins" page (P23.2). zh-CN: "暂缓的插件" 页面各行的注明 (P23.2).
    private val deferredRowLock = PluginCenterRowLock { item ->
        PluginDeferredPage.noteOf(contextRef, vm.deferredPage.value.rows[item.packageName])
    }

    /**
     * Update query for filtering the list of the active pane; null (the search closes) clears the queries of all panes (T44).
     * zh-CN: 更新用于过滤活动栏列表的查询串; 为 null (搜索关闭) 时清除所有栏的搜索词 (T44).
     */
    fun setQuery(query: String?) {
        if (query == null) {
            paneStates.forEach { it.query = null }
            panes.forEach { it.setQuery(null) }
            if (panes.isNotEmpty()) renderList()
            return
        }
        val pane = activePane
        if (pane == null) {
            paneStates.getOrNull(activePaneIndex)?.query = query.takeIf { it.isNotBlank() }
            return
        }
        pane.setQuery(query)
        renderList()
    }

    /**
     * Where the dialogs of sort and filter read and write: the memory of the active pane (D3).
     * zh-CN: 排序与筛选对话框读写的位置: 活动栏的记忆 (D3).
     */
    internal fun activePaneMemory(): PluginCenterPaneMemory = activePane?.memory ?: PluginCenterPaneMemory.of(requireContext(), 0, sourceScope)

    fun refreshPluginIconsForNightModeChange(force: Boolean = false) {
        scheduleNightModeIconRefresh(force)
    }

    /**
     * Update sort strategy for rendering the list of the active pane.
     * zh-CN: 更新活动栏列表渲染的排序策略.
     */
    fun setSort(sort: Sort) {
        val pane = activePane ?: return
        pane.setSort(sort)
        renderList()
    }

    /**
     * Update filter strategy for rendering the list of the active pane.
     * zh-CN: 更新活动栏列表渲染的筛选策略.
     */
    fun setFilterState(state: PluginFilterStore.FilterState) {
        val pane = activePane ?: return
        pane.setFilter(state)
        renderList()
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
        if (_binding != null) panes.forEach(PluginCenterPane::resetCategory)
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

    private fun markEnableFailedAfterInstall(packageName: String) {
        if (PluginCenterAttentionStore.markEnableFailed(contextRef, packageName) && _binding != null) renderList()
    }

    /**
     * Keeps [item] where each pane shows it now while the user acts on it; panes that do not show it keep nothing.
     * zh-CN: 用户操作 [item] 期间, 各栏把它保留在当前显示的位置; 未显示它的栏不保留.
     */
    private fun retainActionPosition(item: PluginCenterItem) {
        if (_binding == null) return
        panes.forEach { it.retainActionPosition(item) }
    }

    /** Notifies every pane that its rows changed in place. zh-CN: 通知各栏其行已原地变化. */
    private fun notifyRowsChanged() {
        panes.forEach { it.adapter.notifyDataSetChanged() }
    }

    /**
     * Renders every pane from the list of the page. The selection, the pins seen, "Update all" and its banner count the
     * plugins of all panes (each plugin once, in the order of the panes); in the "Tiled" mode that is the list of pane 0.
     * zh-CN: 根据页面的列表渲染各栏. 选择, 已看到的置顶, "全部更新" 及其横幅统计所有栏的插件 (每个插件一次, 按栏序); "平铺" 模式下即第 0 栏的列表.
     */
    private fun renderList() {
        if (panes.isEmpty()) return
        // Pins belong to the lists that manage plugins, not to the deferred releases (P23.2). zh-CN: 置顶属于管理插件的列表, 与暂缓的发行无关 (P23.2).
        val pins = if (isDeferredPage) emptyMap() else PluginCenterAttentionStore.pins(contextRef)
        val rendered = panes.map { it.render(latestFullItems, pins) }
        val visibleItems = unionOf(rendered.map { it.visible })
        if (attentionSessionActive && !isDeferredPage) {
            PluginCenterAttentionStore.markSeen(contextRef, PluginCenterAttentionPolicy.presentPins(visibleItems, pins))
        }
        val sorted = unionOf(rendered.map { it.sorted })

        selectableItems = sorted
        // A plugin no longer listed leaves the selection; the others take their new items (T122). A recreated page selects
        // again the plugins saved with it, those still listed, on its first list.
        // zh-CN: 不再列出的插件离开选择; 其余换成新条目 (T122). 重建的页面在第一次渲染列表时重新选中随其保存且仍在列表中的插件.
        val restore = selectionToRestore
        if (restore != null && sorted.isNotEmpty()) {
            selectionToRestore = null
            selection.restore(restore, sorted)
        } else if (!selection.retain(sorted) && selection.isActive) renderSelectionToolbar()

        panes.forEachIndexed { index, pane -> pane.show(rendered[index]) }
        renderedPaneCount = panes.size
        renderUpdateAll(visibleItems)
    }

    /** The plugins of [lists], each once, in their order. zh-CN: [lists] 中的插件, 每个一次, 按其顺序. */
    private fun unionOf(lists: List<List<PluginCenterItem>>): List<PluginCenterItem> {
        if (lists.size == 1) return lists[0]
        val seen = HashSet<String>()
        return lists.flatMap { list -> list.filter { seen.add(it.packageName) } }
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
        val binding = _binding ?: return
        // The container lays out the panes the settings ask for again, then every grid reads its setting again.
        // zh-CN: 容器按设置重新排列各栏, 然后每个网格重新读取其设置.
        binding.pluginCenterPanes.reload()
        panes.forEach { it.grid.reload() }
        multiColumnPinch?.refresh()
    }

    /**
     * The column setting of the grids for the display mode and the orientation of the page (T6), a pinch preview in place
     * (ExplorerPanes.columnSetting does the same for the file page).
     * zh-CN: 各网格的列数设置, 按显示模式与页面的横竖判定 (T6), 缩放预览值优先 (文件页的 ExplorerPanes.columnSetting 做法相同).
     */
    private fun columnSetting(): Int {
        val container = _binding?.pluginCenterPanes
        val landscape = container?.landscape() ?: (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        val store = PluginCenterKeys.MULTI_COLUMN
        return when (MultiColumnMode.effective(store.mode(), PluginCenterColumns.SUPPORTS_SPLIT && !isDeferredPage)) {
            MultiColumnMode.TILED -> preview(MultiColumnGroup.COLUMNS) ?: PluginCenterKeys.columnsSetting(landscape)
            MultiColumnMode.SPLIT -> 1
            MultiColumnMode.SPLIT_TILED -> preview(MultiColumnGroup.PANE_COLUMNS) ?: store.read(MultiColumnGroup.PANE_COLUMNS, landscape)
        }
    }

    private fun preview(group: MultiColumnGroup): Int? = columnPreview?.takeIf { it.first == group }?.second

    /**
     * Sets up a pane the container created after the first like the first: pull-to-refresh, the selection, the pinch and
     * the insets of the selection toolbar.
     * zh-CN: 像第 1 栏一样设置容器在其后新建的栏: 下拉刷新, 多选, 缩放与选择工具栏的边距.
     */
    private fun bindPane(pane: PluginCenterPane) {
        panes.sortBy { it.index }
        setRefreshListener(pane)
        pane.binding.pluginCenterSwipeRefresh.isEnabled = !selection.isActive
        multiColumnPinch?.attach(pane.recyclerView)
        selectionToolbar?.attachList(pane.recyclerView)
    }

    private fun setRefreshListener(pane: PluginCenterPane) {
        pane.binding.pluginCenterSwipeRefresh.setOnRefreshListener {
            panes.forEach(PluginCenterPane::clearActionPositions)
            renderList()
            scheduleSwipeRefreshIndicatorTimeout(pane)
            vm.load(contextRef, forceRefreshIndex = true, sourceScope = sourceScope, showRefreshErrors = true)
        }
    }

    /**
     * The strip on top of the active pane shows while several panes are laid out. zh-CN: 排列多栏期间, 活动栏顶部显示细条.
     */
    private fun updateActiveMarks() {
        val container = _binding?.pluginCenterPanes ?: return
        val several = container.panes.size >= 2
        val active = activePane
        panes.forEach { it.setActiveMark(several && it === active) }
    }

    /**
     * Opens the dialog of the column settings shared by the Plugin Center page, the Plugins tab and the install wizard.
     *
     * zh-CN: 打开插件中心独立页, 主页插件标签与安装向导共用的列数设置对话框.
     */
    fun showColumnsDialog(): MaterialDialog = PluginCenterColumns.showDialog(requireContext()) { reloadColumnSettings() }

    private fun onSelectionChanged() {
        if (_binding == null) return
        panes.forEach { pane ->
            pane.adapter.notifySelectionChanged()
            pane.binding.pluginCenterSwipeRefresh.isEnabled = !selection.isActive
        }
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
            if (renderAfter) renderList() else notifyRowsChanged()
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

    /** The adapter of the pane at [index] (0 is the first pane). zh-CN: 第 [index] 栏的适配器 (0 为第一栏). */
    @VisibleForTesting
    internal fun paneAdapterForTest(index: Int = 0): PluginCenterItemAdapter? = panes.getOrNull(index)?.adapter

    /** The panes of the page, pane 0 first, hidden ones included. zh-CN: 页面的各栏, 第 0 栏在前, 包括隐藏的栏. */
    @VisibleForTesting
    internal val panesForTest: List<PluginCenterPane> get() = panes.sortedBy { it.index }

    /** The index of the pane the toolbar acts on. zh-CN: 工具栏所作用的栏的序号. */
    @VisibleForTesting
    internal val activePaneIndexForTest: Int get() = activePane?.index ?: activePaneIndex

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

    private fun scheduleSwipeRefreshIndicatorTimeout(pane: PluginCenterPane) {
        pane.binding.pluginCenterSwipeRefresh.isRefreshing = true
        swipeRefreshIndicatorJob?.cancel()
        swipeRefreshIndicatorJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(SWIPE_REFRESH_MAX_VISIBLE_MS)
            if (!isAdded || _binding == null) return@launch
            setRefreshing(false)
            swipeRefreshIndicatorJob = null
        }
    }

    private fun stopSwipeRefreshIndicator() {
        swipeRefreshIndicatorJob?.cancel()
        swipeRefreshIndicatorJob = null
        if (_binding != null) {
            setRefreshing(false)
        }
    }

    /** Whether the indicator of pull-to-refresh shows on a pane. zh-CN: 是否有栏显示下拉刷新的指示器. */
    private fun isRefreshing() = panes.any { it.binding.pluginCenterSwipeRefresh.isRefreshing }

    private fun setRefreshing(refreshing: Boolean) = panes.forEach { it.binding.pluginCenterSwipeRefresh.isRefreshing = refreshing }

    private fun disablePlugin(item: PluginCenterItem) {
        vm.setEnabled(contextRef, item.packageName, false)
        item.isEnabled = false
        item.enabledState = PluginEnabledState.DISABLED
        item.lastError = null
        notifyRowsChanged()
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
                notifyRowsChanged()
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
        notifyRowsChanged()

        val fingerprint = item.signingFingerprintSha256
        if (fingerprint.isNullOrBlank()) {
            // A batch names the reason in its summary instead (Q226). zh-CN: 批量操作改为在汇总中写明原因 (Q226).
            if (quiet) batchFailureMessages[item.packageName] = getString(R.string.text_unavailable)
            else ViewUtils.showToast(contextRef, getString(R.string.text_unavailable), true)
            vm.setEnabled(contextRef, item.packageName, false, authError)
            item.isEnabled = false
            item.enabledState = PluginEnabledState.DISABLED
            item.lastError = authError
            notifyRowsChanged()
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
                notifyRowsChanged()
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
        notifyRowsChanged()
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
        notifyRowsChanged()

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
                notifyRowsChanged()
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
            notifyRowsChanged()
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
        notifyRowsChanged()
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
                            notifyRowsChanged()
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
                        notifyRowsChanged()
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
                notifyRowsChanged()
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
            panes.forEach(PluginCenterPane::reloadPrefs)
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
        // Each pane keeps its query and scroll position through a recreated page, the active pane stays active.
        // zh-CN: 每栏在页面重建后保留搜索词与滚动位置, 活动栏仍为活动栏.
        panes.forEach(PluginCenterPane::saveScroll)
        outState.putStringArrayList(STATE_PANE_QUERIES, ArrayList(paneStates.map { it.query.orEmpty() }))
        outState.putIntArray(STATE_PANE_SCROLLS, paneStates.flatMap { listOf(it.scrollPosition, it.scrollOffset) }.toIntArray())
        outState.putInt(STATE_ACTIVE_PANE, paneToActivate ?: activePaneIndex)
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
        panes.forEach { pane ->
            pane.saveScroll()
            pane.release()
        }
        panes.clear()
        renderedPaneCount = 0
        installHost?.close()
        installHost = null
        updateAllChecklist?.dismiss()
        updateAllChecklist = null
        updateAllBanner = null
        updatableEntries = emptyList()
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
        private const val STATE_PANE_QUERIES = "state_pane_queries"
        private const val STATE_PANE_SCROLLS = "state_pane_scrolls"
        private const val STATE_ACTIVE_PANE = "state_active_pane"
        private const val NIGHT_MODE_ICON_REFRESH_DELAY_MS = 120L
        private const val SWIPE_REFRESH_MAX_VISIBLE_MS = 8_000L
        private const val AUTO_ENABLE_DISCOVERY_TIMEOUT_MS = 20_000L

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
