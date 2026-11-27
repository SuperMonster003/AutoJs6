package org.autojs.autojs.ui.explorer

import android.view.View
import android.widget.FrameLayout
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPanes
import org.autojs.autojs.ui.widget.MultiColumnPinch
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs.util.WorkingDirectoryUtils

/**
 * The panes of the main file page (docs/multi-column/ROADMAP.md P5.1, T11): one [ExplorerView] per pane of [container],
 * the first being the one the layout declares. It lays out every list for the display mode (the orientation decided by
 * the container, T6), owns the one pinch with its floating bar in [overlay] for all lists, gives a new pane its directory
 * (after a cold start the one "Start directory of panes 2 and up" names, for which it remembers the last directory of
 * each pane, P5.4) and lets go of a pane that leaves (T30). The page acts with its floating button, its search and the back key on
 * [active]. With several panes one selects at a time, its selection toolbar spanning [overlay] (T12 / T31), and the path
 * row of the active pane is marked (T32).
 *
 * zh-CN: 主界面文件页的各栏 (docs/multi-column/ROADMAP.md P5.1, T11): [container] 的每一栏是一个 [ExplorerView], 第 1 栏是布局声明的那个.
 * 它按显示模式排列每个列表 (横竖由容器判定, T6), 持有服务于所有列表的同一个缩放及位于 [overlay] 的浮动条, 为新栏选定目录 (冷启动后
 * 按 "第 2 栏起的启动目录" 选定, 并为此记住各栏上次的目录, P5.4), 并释放离开的栏 (T30). 页面的悬浮按钮, 搜索与返回键作用于 [active]. 多栏时同一时间只有一栏多选, 其多选工具栏横跨 [overlay] (T12 / T31),
 * 活动栏的路径行带标记 (T32).
 */
internal class ExplorerPanes(
    private val container: MultiColumnPanes,
    private val overlay: FrameLayout,
    private val callbacks: Callbacks,
) : MultiColumnPanes.Host, ExplorerColumnHost {

    interface Callbacks {

        /**
         * Sets up a pane created after the first like the first (listeners, plugin actions, the main file page flags).
         * zh-CN: 像第 1 栏一样设置第 2 栏起新建的栏 (监听器, 插件操作, 主界面文件页的各项标志).
         */
        fun configure(view: ExplorerView)

        /** Lets go of a pane that leaves the page. zh-CN: 释放离开页面的栏. */
        fun release(view: ExplorerView)

        /**
         * The active pane or the panes changed: the page reads the state of the floating button again.
         * zh-CN: 活动栏或栏发生变化: 页面重新读取悬浮按钮的状态.
         */
        fun onPanesChanged()

        /** Views of the page the floating bar keeps above. zh-CN: 浮动条需要位于其上的页面视图. */
        fun obstacles(): List<View?>
    }

    private val store = ExplorerKeys.MULTI_COLUMN
    private val supportsSplit = ExplorerColumnsDialog.SUPPORTS_SPLIT

    // A value of a group laid out in place of the stored one while a pinch or the slider of the bar moves.
    // zh-CN: 缩放或浮动条滑块移动期间代替已存储值用来排列的某一组的数字.
    private var preview: Pair<MultiColumnGroup, Int>? = null

    private var pinch: MultiColumnPinch? = MultiColumnPinch(overlay, store, supportsSplit, object : MultiColumnPinch.Page {
        override fun canPinch() = active.canPinchColumns
        override fun landscape() = container.landscape()

        override fun current(group: MultiColumnGroup) = when (group) {
            MultiColumnGroup.PANES -> container.panes.size
            else -> active.columns
        }

        override fun limit(group: MultiColumnGroup) = when (group) {
            MultiColumnGroup.PANES -> container.maxPanes()
            else -> active.columnLimit()
        }

        override fun preview(group: MultiColumnGroup, setting: Int?) {
            preview = setting?.let { group to it }
            container.preview(group, setting)
            relayout()
        }

        override fun onChanged() = reloadColumnSettings()

        override fun openDialog() {
            ExplorerColumnsDialog.show(active)
        }

        override fun obstacles(): List<View?> = allPanes.map { it.shownSelectionToolbar } + callbacks.obstacles()
    })

    /** The first pane, kept for the life of the page. zh-CN: 第 1 栏, 在页面存续期间始终保留. */
    val first = container.getChildAt(0) as ExplorerView

    /** The panes laid out now. zh-CN: 当前排列的各栏. */
    val panes: List<ExplorerView> get() = container.panes.filterIsInstance<ExplorerView>()

    /** All panes, the ones a preview hides included. zh-CN: 所有栏, 包括预览中隐藏的. */
    val allPanes: List<ExplorerView> get() = container.allPanes.filterIsInstance<ExplorerView>()

    /** The active pane. zh-CN: 活动栏. */
    val active: ExplorerView get() = container.activePane as? ExplorerView ?: first

    init {
        container.setup(ExplorerColumnsDialog.policy, store, supportsSplit, this)
        first.paneIndex = 0
        first.columnHost = this
    }

    /** Releases the pinch and its bar (the view of the page is destroyed). zh-CN: 释放缩放及浮动条 (页面视图被销毁时). */
    fun release() {
        pinch?.detach()
        pinch = null
    }

    override fun createPane(index: Int, change: MultiColumnPanes.Change): View = ExplorerView(container.context).also { view ->
        view.textDirection = View.TEXT_DIRECTION_LOCALE
        view.paneIndex = index
        view.columnHost = this
        callbacks.configure(view)
        when {
            // Recreated (a changed configuration), or back after the page was narrower: the pane is where it was (T30).
            // zh-CN: 重建 (配置变化), 或页面变窄后又变宽而回来: 栏回到原来的位置 (T30).
            ExplorerViewStateStore.hasPaneState(index) -> view.restoreViewStates()
            change == MultiColumnPanes.Change.INITIAL -> view.openDirectory(coldStartDirectory(index))
            // Added while the page shows: in the directory of the active pane (T29).
            // zh-CN: 页面显示期间增加的栏: 打开活动栏的目录 (T29).
            else -> view.openDirectory(active.persistentDirectoryPath ?: WorkingDirectoryUtils.path)
        }
    }

    private fun coldStartDirectory(index: Int): String = ExplorerPaneStartDirectory.forPane(index)

    override fun onPaneRemoved(index: Int, view: View, change: MultiColumnPanes.Change) {
        val explorer = view as? ExplorerView ?: return
        explorer.explorerItemListView?.let { pinch?.detach(it) }
        // The page hears that a selection of the pane ends before its listeners go.
        // zh-CN: 在移除监听器之前结束该栏的多选, 使页面得知.
        explorer.exitSelectionMode()
        explorer.placeSelectionToolbar(null)
        // A pane the page got too narrow for keeps its state and comes back where it was; one the settings no longer ask
        // for is forgotten, with the panes after it (T30).
        // zh-CN: 因页面变窄而离开的栏保留状态, 回来时回到原处; 设置不再需要的栏连同其后各栏被丢弃 (T30).
        if (change == MultiColumnPanes.Change.RESIZE) explorer.saveViewStates() else ExplorerViewStateStore.clearPanes(index)
        callbacks.release(explorer)
    }

    override fun onActivePaneChanged(index: Int) {
        markActivePane()
        callbacks.onPanesChanged()
    }

    override fun onLayoutChanged(layout: MultiColumnPolicy.Layout) {
        relayout()
        placeSelectionToolbars()
        markActivePane()
        // The cross-pane actions come and go with the other panes (T12). zh-CN: 跨栏动作随其他栏出现或消失 (T12).
        allPanes.filter { it.isSelecting }.forEach { it.refreshSelectionToolbar() }
        callbacks.onPanesChanged()
    }

    // The path row of the active pane is marked while the page shows several (T32).
    // zh-CN: 页面显示多栏时标记活动栏的路径行 (T32).
    private fun markActivePane() {
        val several = panes.size > 1
        val current = active
        allPanes.forEach { it.isActivePaneMarked = several && it === current }
    }

    // With several panes the selection toolbar spans the page, else it stays at the bottom of its pane as before (T31).
    // zh-CN: 多栏时多选工具栏横跨整页, 否则与以前一样位于所在栏的底部 (T31).
    private fun placeSelectionToolbars() {
        val page = overlay.takeIf { panes.size > 1 }
        allPanes.forEach { pane ->
            // Right above the panes, below the floating bar. zh-CN: 紧贴在各栏之上, 位于浮动条之下.
            pane.placeSelectionToolbar(page, overlay.indexOfChild(container) + 1)
        }
        updateCoveredListBottoms()
    }

    // The lists of the other panes keep their last rows above the toolbar that spans the page (T31).
    // zh-CN: 其他栏的列表把最后几行保持在横跨整页的工具栏之上 (T31).
    private fun updateCoveredListBottoms() {
        val owner = allPanes.firstOrNull { it.isSelectionToolbarShown && it.selectionToolbarView?.parent === overlay }
        val height = owner?.selectionToolbarView?.height ?: 0
        allPanes.forEach { it.setCoveredListBottom(if (owner != null && it !== owner) height else 0) }
    }

    private fun relayout() = allPanes.forEach { it.relayoutColumns() }

    // ---------------------------------------------------------------------- ExplorerColumnHost

    override fun landscape() = container.landscape()

    override fun columnSetting(view: ExplorerView): Int {
        val landscape = container.landscape()
        return when (MultiColumnMode.effective(store.mode(), supportsSplit)) {
            MultiColumnMode.TILED -> preview(MultiColumnGroup.COLUMNS) ?: ExplorerKeys.columnsSetting(landscape)
            MultiColumnMode.SPLIT -> 1
            MultiColumnMode.SPLIT_TILED -> preview(MultiColumnGroup.PANE_COLUMNS) ?: store.read(MultiColumnGroup.PANE_COLUMNS, landscape)
        }
    }

    private fun preview(group: MultiColumnGroup): Int? = preview?.takeIf { it.first == group }?.second

    override fun pinch(): MultiColumnPinch? = pinch

    override fun reloadColumnSettings() {
        container.reload()
        forgetPanesBeyondSettings()
        relayout()
        pinch?.refresh()
    }

    // The states of panes the settings no longer ask for in either orientation are forgotten (T30): kept after the page
    // got narrower, they would come back after the settings removed them.
    // zh-CN: 设置在两个方向都不再需要的栏, 其状态被丢弃 (T30): 页面变窄后保留下来的状态, 否则会在设置移除这些栏之后又回来.
    private fun forgetPanesBeyondSettings() {
        val settings = store.settings()
        val requested = when (MultiColumnMode.effective(settings.mode, supportsSplit)) {
            MultiColumnMode.TILED -> 1
            else -> maxOf(settings.panes.forOrientation(false), settings.panes.forOrientation(true))
        }
        ExplorerViewStateStore.clearPanes(maxOf(requested, allPanes.size))
    }

    override fun columnCounts(view: ExplorerView): MultiColumnPolicy.Counts = when (MultiColumnMode.effective(store.mode(), supportsSplit)) {
        MultiColumnMode.TILED -> view.tiledColumnCounts()
        else -> container.counts()
    }

    override fun onFollowsColumnSettingsChanged(view: ExplorerView) {
        val list = view.explorerItemListView ?: return
        val pinch = pinch ?: return
        if (view.followsColumnSettings) pinch.attach(list) else pinch.detach(list)
    }

    override fun onDisplaySettingsChanged(view: ExplorerView) {
        allPanes.filter { it !== view }.forEach { it.applyDisplaySettings() }
    }

    override fun onSelectionStarted(view: ExplorerView) {
        container.setActive(container.paneIndexOf(view))
        allPanes.filter { it !== view && it.isSelecting }.forEach { it.exitSelectionMode() }
    }

    override fun onSelectionToolbarChanged(view: ExplorerView) = updateCoveredListBottoms()

    override fun otherPanes(view: ExplorerView): List<ExplorerView> {
        val shown = panes
        return if (shown.size > 1 && shown.any { it === view }) shown.filter { it !== view } else emptyList()
    }

    override fun onCrossPaneTargetChanged(view: ExplorerView) {
        allPanes.filter { it !== view && it.isSelecting }.forEach { it.refreshSelectionToolbar() }
    }

    override fun onDirectoryLoaded(view: ExplorerView) {
        val index = view.paneIndex
        if (index < 1) return
        view.persistentDirectoryPath?.let { ExplorerViewStateStore.recordPaneDirectory(index, it) }
    }
}
