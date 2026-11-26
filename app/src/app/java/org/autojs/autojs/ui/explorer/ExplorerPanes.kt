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
 * and lets go of a pane that leaves. The page acts with its floating button, its search and the back key on [active].
 *
 * zh-CN: 主界面文件页的各栏 (docs/multi-column/ROADMAP.md P5.1, T11): [container] 的每一栏是一个 [ExplorerView], 第 1 栏是布局声明的那个.
 * 它按显示模式排列每个列表 (横竖由容器判定, T6), 持有服务于所有列表的同一个缩放及位于 [overlay] 的浮动条, 为新栏选定目录, 并释放
 * 离开的栏. 页面的悬浮按钮, 搜索与返回键作用于 [active].
 */
internal class ExplorerPanes(
    private val container: MultiColumnPanes,
    overlay: FrameLayout,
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

    override fun createPane(index: Int, initial: Boolean): View = ExplorerView(container.context).also { view ->
        view.textDirection = View.TEXT_DIRECTION_LOCALE
        view.paneIndex = index
        view.columnHost = this
        callbacks.configure(view)
        when {
            // Recreated (rotation, a changed configuration): the pane comes back where it was.
            // zh-CN: 重建 (旋转, 配置变化): 栏回到原来的位置.
            initial && ExplorerViewStateStore.hasPaneState(index) -> view.restoreViewStates()
            initial -> view.openDirectory(coldStartDirectory())
            // Added while the page shows: next to the active pane, in its directory.
            // zh-CN: 页面显示期间增加的栏: 打开活动栏的目录.
            else -> view.openDirectory(active.persistentDirectoryPath ?: WorkingDirectoryUtils.path)
        }
    }

    private fun coldStartDirectory(): String = WorkingDirectoryUtils.path

    override fun onPaneRemoved(index: Int, view: View) {
        val explorer = view as? ExplorerView ?: return
        explorer.explorerItemListView?.let { pinch?.detach(it) }
        // The page hears that a selection of the pane ends before its listeners go.
        // zh-CN: 在移除监听器之前结束该栏的多选, 使页面得知.
        explorer.exitSelectionMode()
        callbacks.release(explorer)
        ExplorerViewStateStore.clearPanes(index)
    }

    override fun onActivePaneChanged(index: Int) = callbacks.onPanesChanged()

    override fun onLayoutChanged(layout: MultiColumnPolicy.Layout) {
        relayout()
        callbacks.onPanesChanged()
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
        relayout()
        pinch?.refresh()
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
}
