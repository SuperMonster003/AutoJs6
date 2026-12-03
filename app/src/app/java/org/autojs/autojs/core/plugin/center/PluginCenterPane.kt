package org.autojs.autojs.core.plugin.center

import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.category.PluginCenterCategoryController
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.widget.ColumnGridDividers
import org.autojs.autojs.ui.widget.ColumnGridLayoutManager
import org.autojs.autojs.ui.widget.PlaceKeepingGridLayoutManager
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterPaneBinding

/**
 * One pane of Plugin Center (docs/multi-column/ROADMAP.md P4.1): what belongs to one list, namely the list view, its
 * adapter, the chunked submission and the preloading of its first rows, the category row, the empty hint, the query,
 * the filter, the sort, the rows kept where the user acted on them, and the scroll position its list view keeps. It turns
 * the rows of the page into its own rows ([render], then [show]). The page keeps what all panes share: the data, the
 * banner, the notice of the "Deferred plugins" page, pull-to-refresh, the selection and its toolbar, the batch actions and
 * the pinch. In the "Tiled" mode the page has pane 0 only, whose views, keys and behaviour are those of the list before
 * the panes; "Split" and "Split + tiled" add panes 1 and up, each with its own category, filter, sort, query and scroll
 * (P4.2, D3), the sort and the filter kept in its [PluginCenterPaneMemory].
 *
 * zh-CN: 插件中心的一栏 (docs/multi-column/ROADMAP.md P4.1): 属于一份列表的内容, 即列表视图, 其适配器, 分块提交与首批行的预加载,
 * 分类行, 空状态提示, 搜索词, 筛选, 排序, 在用户操作处保留的行, 以及列表视图自身保存的滚动位置. 它把页面的数据变成本栏的行 ([render], 然后
 * [show]). 页面保留所有栏共用的内容: 数据, 横幅, "暂缓的插件" 页面的说明, 下拉刷新, 选择及其工具栏, 批量操作与双指缩放. "平铺" 模式下页面只有第
 * 0 栏, 其视图, 键与行为同分栏之前的列表; "分栏" 与 "分栏 + 平铺" 增加第 1 栏起的各栏, 每栏有自己的分类, 筛选, 排序, 搜索词与滚动位置
 * (P4.2, D3), 排序与筛选记在其 [PluginCenterPaneMemory] 中.
 */
internal class PluginCenterPane(
    val index: Int,
    val binding: PluginCenterPaneBinding,
    val adapter: PluginCenterItemAdapter,
    private val host: Host,
    val memory: PluginCenterPaneMemory,
    private val state: State,
    preload: Boolean,
) {

    /**
     * What the pane asks of its page. zh-CN: 栏向其页面询问的内容.
     */
    interface Host {
        val fragment: Fragment
        val sourceScope: PluginIndexSource?
        val variantDisplayMode: PluginVariantDisplayMode
        val isDeferredPage: Boolean

        /** Whether the page still has its view. zh-CN: 页面是否仍有视图. */
        fun isViewAlive(): Boolean

        /** Whether the local and the index stages of the loading have ended. zh-CN: 加载的本地与索引阶段是否都已结束. */
        fun isIndexLoaded(): Boolean

        /** The user picked a category in [pane], or its choice was reset. zh-CN: 用户在 [pane] 中选择了分类, 或其选择被重置. */
        fun onCategoryChanged(pane: PluginCenterPane)

        /**
         * The column setting the grids of the panes use now, for the display mode and the orientation of the whole page (T6),
         * a pinch preview in place.
         * zh-CN: 各栏网格当前使用的列数设置, 按显示模式与整个页面的横竖判定 (T6), 缩放预览值优先.
         */
        fun columnSetting(): Int
    }

    /**
     * What the pane keeps through a recreated view of its page (the query and the scroll position); the page owns it.
     * zh-CN: 栏在其页面重建视图后仍保留的内容 (搜索词与滚动位置); 由页面持有.
     */
    class State(var query: String? = null) {

        /** The first visible row, or NO_POSITION. zh-CN: 第一个可见行, 没有时为 NO_POSITION. */
        var scrollPosition: Int = RecyclerView.NO_POSITION

        /** The top of that row from the top of the list. zh-CN: 该行顶部距列表顶部的距离. */
        var scrollOffset: Int = 0
    }

    val recyclerView: RecyclerView get() = binding.pluginCenterRecyclerView
    val grid: ColumnGridLayoutManager get() = recyclerView.layoutManager as ColumnGridLayoutManager

    val query: String? get() = state.query
    var sort: Sort = memory.sort()
        private set
    var filter: PluginFilterStore.FilterState = memory.filter()
        private set

    private val sortPolicy = PluginCenterSortPolicy()
    private val actionPositionPolicy = PluginCenterActionPositionPolicy()
    private var renderedSortSelection: SortSelection? = null
    private val categoryController: PluginCenterCategoryController
    private val listSubmitter: PluginCenterFrameChunkedListSubmitter<PluginCenterItem>
    private var itemViewPreloader: PluginCenterItemViewPreloader? = null
    private var pendingInitialRenderItems: List<PluginCenterItem>? = null
    private var isInitialViewportReady = !preload

    // Job for delaying the display of empty state hint. zh-CN: 用于延迟显示空态提示的 Job.
    private var emptyHintJob: Job? = null
    private var isFirstEnter: Boolean = true

    // The rows arrive a few per frame (PluginCenterFrameChunkedListSubmitter), so the saved scroll position is restored once
    // the rows shown last are all in the list; the user dragging the list, or a new query, sort, filter or category, ends it.
    // Every pane does this, pane 0 included, as the adapter sets no restoration policy (T48).
    // zh-CN: 行是逐帧加入的 (PluginCenterFrameChunkedListSubmitter), 因此在最近显示的行全部进入列表后再恢复保存的滚动位置; 用户拖动列表,
    // 或新的搜索词, 排序, 筛选与分类会结束恢复. 每栏都这样做, 包括第 0 栏, 因为适配器没有设置恢复策略 (T48).
    private var restoringScroll = state.scrollPosition != RecyclerView.NO_POSITION
    private var shownCount = 0

    // The rows [show] took last, submitted or still waiting for the preloaded first rows; the empty hint follows them.
    // zh-CN: [show] 最近接收的行, 已提交或仍在等待首批预加载的行; 空状态提示以它们为准.
    private var shown = Rendered(emptyList(), emptyList())

    init {
        val context = recyclerView.context
        recyclerView.apply {
            // One column per PluginCenterColumns.COLUMN_MIN_WIDTH_DP on a wide list, or as set for portrait and landscape
            // (D19 / T27); the count follows the width, the settings, rotation and split screen without binding again.
            // zh-CN: 宽列表每 PluginCenterColumns.COLUMN_MIN_WIDTH_DP 一列, 或按竖屏与横屏的设置 (D19 / T27); 列数随宽度, 设置,
            // 旋转与分屏更新, 不重新绑定.
            // The page decides the setting for all panes (docs/multi-column/ROADMAP.md P4.2, T6). zh-CN: 由页面为所有栏决定设置 (P4.2, T6).
            layoutManager = ColumnGridLayoutManager(context, PluginCenterColumns.policy, { host.columnSetting() }).also { grid ->
                grid.onColumnsChanged = { columns ->
                    recycledViewPool.setMaxRecycledViews(0, maxOf(RECYCLED_ROWS_PER_COLUMN * columns, RECYCLED_ROWS_SINGLE_COLUMN))
                }
            }
            adapter = this@PluginCenterPane.adapter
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

        // RecyclerView keeps the first visible row anchored, so a row inserted or moved above it (a pinned plugin) would
        // land above the viewport: follow it while the list is at the top.
        // zh-CN: RecyclerView 会锚定第一个可见行, 插入或移动到其上方的行 (置顶插件) 会落在可视区上方: 列表位于顶部时跟随显示.
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = restoreScrollIfReady()

            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                followRowAboveTheTop(positionStart)
                restoreScrollIfReady()
            }

            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = followRowAboveTheTop(toPosition)
        })
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) restoringScroll = false
            }
        })

        listSubmitter = PluginCenterFrameChunkedListSubmitter(
            submitList = adapter::updateData,
            postNextFrame = recyclerView::postOnAnimation,
            removeFrameCallback = recyclerView::removeCallbacks,
        )
        categoryController = PluginCenterCategoryController.attach(
            fragment = host.fragment,
            scrollView = binding.pluginCenterCategoryBar,
            container = binding.pluginCenterCategoryChips,
            sourceScope = host.sourceScope,
            variantDisplayMode = host.variantDisplayMode,
            pane = index,
        ) {
            if (!host.isViewAlive()) return@attach
            actionPositionPolicy.clear()
            host.onCategoryChanged(this)
            restoringScroll = false
            recyclerView.scrollToPosition(0)
        }

        if (preload) {
            // The first rows of the viewport times the columns the list is expected to get (T27).
            // zh-CN: 视口首批行数乘以列表预计的列数 (T27).
            val counts = PluginCenterItemViewPreloader.counts(context.resources.configuration.screenHeightDp, PluginCenterColumns.expectedColumns(context))
            itemViewPreloader = PluginCenterItemViewPreloader(
                context = context,
                parent = recyclerView,
                preloadItemCount = counts.preload,
                viewportReadyItemCount = counts.viewportReady,
                onItemViewReady = adapter::offerPreloadedItemView,
                onViewportReady = {
                    if (host.isViewAlive()) {
                        isInitialViewportReady = true
                        pendingInitialRenderItems?.let { items ->
                            pendingInitialRenderItems = null
                            listSubmitter.submit(items)
                        }
                    }
                },
            ).also(PluginCenterItemViewPreloader::start)
        }
    }

    /**
     * The rows of the pane: [visible] are the rows of the page it may list (not hidden, of the variant mode of the page, or
     * kept where the user acted on them), [sorted] those that pass its query, filter and category, in its order.
     * zh-CN: 栏的行: [visible] 为本栏可以列出的页面行 (未隐藏, 符合页面的变体模式, 或在用户操作处保留), [sorted] 为通过其搜索词, 筛选与分类的行,
     * 按其顺序排列.
     */
    class Rendered(val visible: List<PluginCenterItem>, val sorted: List<PluginCenterItem>)

    /**
     * Turns [fullItems] (the unfiltered list of the page) into the rows of this pane, pinning [pins] first; nothing is
     * submitted until [show].
     * zh-CN: 把 [fullItems] (页面未过滤的完整列表) 变成本栏的行, [pins] 置顶在前; 在 [show] 之前不提交任何内容.
     */
    fun render(fullItems: List<PluginCenterItem>, pins: Map<String, PluginCenterAttentionLedger.Pin>): Rendered {
        val context = recyclerView.context
        val comparator = buildSortComparator()
        val q = state.query
        val visibleItems = fullItems
            .filterNot { PluginVisibilityStore.isHidden(context, it.packageName) }
            .filter {
                actionPositionPolicy.isRetained(it.packageName) ||
                        PluginVariantDisplayPolicy.shouldDisplay(it.isFeatured, it.isInstalled, host.variantDisplayMode)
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

        val filteredByState = filteredByQuery.filter { actionPositionPolicy.isRetained(it.packageName) || matchesFilter(it) }
        val filtered = categoryController.narrow(filteredByState, visibleItems.isNotEmpty(), actionPositionPolicy::isRetained)

        val sorted = actionPositionPolicy.apply(
            PluginCenterAttentionPolicy.apply(filtered.sortedWith(comparator), pins, actionPositionPolicy::isRetained),
        )
        return Rendered(visibleItems, sorted)
    }

    /**
     * Submits [rendered] to the list (after the preloaded first rows are ready) and updates the empty hint.
     * zh-CN: 把 [rendered] 提交给列表 (首批预加载的行就绪之后), 并更新空状态提示.
     */
    fun show(rendered: Rendered) {
        shown = rendered
        val sorted = rendered.sorted
        // The list got shorter than the saved position once the index loaded: the last row is the closest place.
        // zh-CN: 索引加载后列表短于保存的位置: 最后一行是最接近的位置.
        if (restoringScroll && host.isIndexLoaded() && sorted.size <= state.scrollPosition) {
            if (sorted.isEmpty()) restoringScroll = false else state.scrollPosition = sorted.size - 1
            state.scrollOffset = 0
        }
        shownCount = sorted.size
        if (sorted.isEmpty() || isInitialViewportReady) {
            pendingInitialRenderItems = null
            listSubmitter.submit(sorted)
        } else {
            pendingInitialRenderItems = sorted
        }
        updateEmptyHint(sorted, host.isIndexLoaded(), rendered.visible)
    }

    /** The rows the list shows now. zh-CN: 列表当前显示的行. */
    fun items(): List<PluginCenterItem> = adapter.items()

    /**
     * Sets the query; the page renders again. zh-CN: 设置搜索词; 由页面重新渲染.
     */
    fun setQuery(query: String?) {
        actionPositionPolicy.clear()
        restoringScroll = false
        state.query = query?.takeIf { it.isNotBlank() }
    }

    /** Sets the sort; the page renders again. zh-CN: 设置排序; 由页面重新渲染. */
    fun setSort(sort: Sort) {
        actionPositionPolicy.clear()
        restoringScroll = false
        this.sort = sort
    }

    /** Sets the filter; the page renders again. zh-CN: 设置筛选; 由页面重新渲染. */
    fun setFilter(filter: PluginFilterStore.FilterState) {
        actionPositionPolicy.clear()
        restoringScroll = false
        this.filter = filter
    }

    /**
     * Saves the scroll position into the state of the pane (the page is saved or its view goes); a restoration still
     * waiting for its rows keeps the position it restores.
     * zh-CN: 把滚动位置保存到栏的状态中 (页面被保存或其视图销毁时); 仍在等待行的恢复保留它要恢复的位置.
     */
    fun saveScroll() {
        if (restoringScroll) return
        // The place the user left, not the one a width in between shows (P10.1). zh-CN: 用户离开时的位置, 而不是中间宽度下显示的位置 (P10.1).
        val place = if (adapter.itemCount == 0) null else grid.place
        state.scrollPosition = place?.position ?: RecyclerView.NO_POSITION
        state.scrollOffset = place?.offset ?: 0
    }

    private fun restoreScrollIfReady() {
        if (!restoringScroll || !host.isViewAlive()) return
        val position = state.scrollPosition
        if (position == RecyclerView.NO_POSITION) {
            restoringScroll = false
            return
        }
        if (adapter.itemCount <= position || adapter.itemCount < shownCount) return
        restoringScroll = false
        grid.restore(PlaceKeepingGridLayoutManager.Place(position, state.scrollOffset))
    }

    /**
     * Reads the stored sort and filter again (the page starts); rows kept where the user acted stay unless the filter
     * changed, so returning from an installer or plugin settings keeps them.
     * zh-CN: 重新读取已存储的排序与筛选 (页面开始时); 筛选未变化时保留用户操作处的行, 从安装器或插件设置返回后仍然保留.
     */
    fun reloadPrefs() {
        sort = memory.sort()
        val filter = memory.filter()
        if (filter != this.filter) actionPositionPolicy.clear()
        this.filter = filter
    }

    /** Keeps [item] where the list shows it now (the user acts on it). zh-CN: 把 [item] 保留在列表当前显示的位置 (用户正在操作它). */
    fun retainActionPosition(item: PluginCenterItem) {
        actionPositionPolicy.retain(item.packageName, adapter.items())
    }

    /** Lets rows kept where the user acted take their sorted places again. zh-CN: 让用户操作处保留的行回到其排序位置. */
    fun clearActionPositions() = actionPositionPolicy.clear()

    /** The user left the page (another tab): the category starts from "All" next time (D14). zh-CN: 用户离开页面 (其他标签): 下次分类从 "全部" 开始 (D14). */
    fun resetCategory() = categoryController.reset()

    /**
     * Shows or hides the thin strip in the theme color on top of the pane that marks it active (docs/multi-column/ROADMAP.md
     * P4.2); shown only while several panes are laid out.
     * zh-CN: 显示或隐藏栏顶标记活动栏的主题色细条 (docs/multi-column/ROADMAP.md P4.2); 仅在排列多栏时显示.
     */
    fun setActiveMark(shown: Boolean) {
        val mark = binding.pluginCenterPaneActiveMark
        if (shown) mark.setBackgroundColor(ThemeColorManager.colorPrimary)
        mark.isVisible = shown
    }

    /** Whether the strip of the active pane shows; tests read it. zh-CN: 活动栏细条是否显示; 供测试读取. */
    val isActiveMarkShown: Boolean get() = binding.pluginCenterPaneActiveMark.isVisible

    /**
     * Updates the empty hint after the loading state changed to [indexLoaded], for the rows [show] took last. Not for the
     * rows of the adapter: it is still empty while the first rows wait for the preloaded viewport or arrive a few per frame,
     * and the hint shown then stayed over the list once its rows came (the "Deferred plugins" page and a fast cached index,
     * ui-theme board Q50).
     * zh-CN: 加载状态变为 [indexLoaded] 后, 按 [show] 最近接收的行更新空状态提示. 不按适配器中的行: 首批行等待预加载视口或逐帧加入期间适配器
     * 仍为空, 此时显示的提示在行到来后仍留在列表上 ("暂缓的插件" 页面与很快的缓存索引, ui-theme 看板 Q50).
     */
    fun refreshEmptyHint(indexLoaded: Boolean) = updateEmptyHint(shown.sorted, indexLoaded, shown.visible)

    /**
     * Updates the empty hint for [filteredItems] (the rows of the pane), [indexLoaded] and [fullItems] (the rows before the
     * query, the filter and the category).
     * zh-CN: 根据 [filteredItems] (本栏的行), [indexLoaded] 与 [fullItems] (搜索词, 筛选与分类之前的行) 更新空状态提示.
     */
    private fun updateEmptyHint(filteredItems: List<PluginCenterItem>, indexLoaded: Boolean, fullItems: List<PluginCenterItem>) {
        val hintView = binding.pluginCenterEmptyHint

        // A category narrows the list like a search does. zh-CN: 分类与搜索一样会缩小列表.
        val hasQuery = !state.query.isNullOrBlank() || categoryController.isNarrowing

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
                    host.isDeferredPage -> hintView.setText(R.string.text_plugin_deferred_empty_hint)
                    host.sourceScope != null -> hintView.setText(R.string.text_no_available_plugins_found_hint)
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
                        emptyHintJob = host.fragment.viewLifecycleOwner.lifecycleScope.launch {
                            delay(500L)
                            if (host.isViewAlive()) {
                                if (shown.sorted.isEmpty() && !host.isIndexLoaded()) {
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

    /**
     * The view of the page is gone: stops the submission and the preloading, drops the preloaded rows and the chip views;
     * the category choice stays for a recreated view, unless the pane leaves the page ([forgetCategory]).
     * zh-CN: 页面视图已销毁: 停止提交与预加载, 释放预加载的行与标签视图; 所选分类保留给重建的视图, 除非该栏离开页面 ([forgetCategory]).
     */
    fun release(forgetCategory: Boolean = false) {
        if (forgetCategory) categoryController.forget()
        actionPositionPolicy.clear()
        renderedSortSelection = null
        categoryController.release()
        listSubmitter.cancel()
        itemViewPreloader?.cancel()
        itemViewPreloader = null
        adapter.clearPreloadedItemViews()
        pendingInitialRenderItems = null
        isInitialViewportReady = false
        emptyHintJob?.cancel()
        emptyHintJob = null
    }

    private data class SortSelection(
        val primary: Sort,
        val primaryAscending: Boolean,
        val secondary: Sort,
        val secondaryAscending: Boolean,
    )

    private fun buildSortComparator(): Comparator<PluginCenterItem> {
        val secondary = memory.secondary(sort)
        val selection = SortSelection(
            primary = sort,
            primaryAscending = memory.ascending(sort),
            secondary = secondary,
            secondaryAscending = memory.ascending(secondary),
        )
        if (renderedSortSelection != null && renderedSortSelection != selection) {
            actionPositionPolicy.clear()
        }
        renderedSortSelection = selection
        return sortPolicy.comparator(selection.primary, selection.primaryAscending, selection.secondary, selection.secondaryAscending)
    }

    private fun matchesFilter(item: PluginCenterItem): Boolean {
        val filter = filter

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

    private fun followRowAboveTheTop(position: Int) {
        if (!host.isViewAlive() || restoringScroll) return
        if (position == 0 && !recyclerView.canScrollVertically(-1)) recyclerView.scrollToPosition(0)
    }

    private companion object {
        // Rows kept for reuse: RecyclerView's default for one column, three grid rows' worth with several.
        // zh-CN: 留作复用的行: 单列时为 RecyclerView 的默认值, 多列时为三个网格行的数量.
        const val RECYCLED_ROWS_SINGLE_COLUMN = 5
        const val RECYCLED_ROWS_PER_COLUMN = 3
    }
}
