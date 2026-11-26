package org.autojs.autojs.core.plugin.center.category

import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginVariantDisplayMode
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory

/**
 * Category filtering of one Plugin Center list (plugin-center roadmap P4): the list Fragment hands the rows that passed
 * the search and the filter to [narrow] and shows what it returns; this class keeps the choice, the chip row and the
 * counts. On pages without the row (third-party library, additional variants) it changes nothing.
 *
 * zh-CN: 一个插件中心列表的分类筛选 (plugin-center roadmap P4): 列表 Fragment 把通过搜索与筛选的条目交给 [narrow],
 * 并显示其返回值; 本类负责所选分类, 标签行与数量. 在不显示标签行的页面 (第三方库, 附加变体) 上不做任何改变.
 */
internal class PluginCenterCategoryController private constructor(
    private val selection: PluginCenterCategorySelection?,
    private var onSelectionChanged: (() -> Unit)?,
) {

    private var bar: PluginCenterCategoryBar? = null

    /** Whether a category other than "All" narrows the list. zh-CN: 是否有 "全部" 以外的分类在缩小列表. */
    val isNarrowing: Boolean
        get() = selection?.selected != null

    /**
     * Updates the chips for [items] and returns the rows of the chosen category. [hasRows] tells whether the page has
     * anything to list before the search and the filter; [isRetained] keeps rows the user just operated on.
     *
     * zh-CN: 根据 [items] 更新标签并返回所选分类的条目. [hasRows] 表示页面在搜索与筛选之前是否有可列出的条目;
     * [isRetained] 保留用户刚操作过的条目.
     */
    fun narrow(items: List<PluginCenterItem>, hasRows: Boolean, isRetained: (String) -> Boolean): List<PluginCenterItem> {
        val selection = selection ?: return items
        val selected = selection.selected
        bar?.render(PluginCenterCategoryPolicy.chips(items, selected, hasRows))
        return PluginCenterCategoryPolicy.filter(items, selected, isRetained)
    }

    /**
     * The user left the page (another tab of the home page): the next visit starts from "All" (D14). A closed page
     * needs no reset, its Activity drops the choice.
     * zh-CN: 用户离开了页面 (切换到主页的其他标签): 下次进入从 "全部" 开始 (D14). 关闭的页面无需重置, 其 Activity 会丢弃所选分类.
     */
    fun reset() {
        val selection = selection ?: return
        if (selection.selected == null) return
        selection.selected = null
        onSelectionChanged?.invoke()
    }

    /**
     * The pane of this list leaves the page (fewer panes, docs/multi-column/ROADMAP.md P4.2): its choice goes too, so a pane
     * added later starts from "All".
     * zh-CN: 本列表所在的栏离开页面 (栏数减少, docs/multi-column/ROADMAP.md P4.2): 其选择一并清除, 之后新增的栏从 "全部" 开始.
     */
    fun forget() {
        selection?.selected = null
        release()
    }

    /**
     * The list view is gone: drop the chip views and the callback, keep the choice for a recreated view.
     * zh-CN: 列表视图已销毁: 释放标签视图与回调, 保留所选分类供重建的视图使用.
     */
    fun release() {
        bar = null
        onSelectionChanged = null
    }

    private fun select(category: PluginInstallWizardCategory?) {
        val selection = selection ?: return
        // Picking the chosen chip again applies it again, like re-applying a filter: rows kept after an action go away.
        // zh-CN: 再次点选已选中的标签等同于重新应用筛选: 操作后保留的条目随之移除.
        selection.selected = category
        onSelectionChanged?.invoke()
    }

    companion object {

        /**
         * Sets up category filtering for [fragment]'s list, the one of pane [pane] (each pane keeps its own choice,
         * docs/multi-column/ROADMAP.md D3). [onSelectionChanged] renders the list again after the user picks a category or
         * the choice is reset.
         *
         * zh-CN: 为 [fragment] 中第 [pane] 栏的列表设置分类筛选 (每栏各自保留选择, docs/multi-column/ROADMAP.md D3). 用户选择分类或选择被重置后,
         * 由 [onSelectionChanged] 重新渲染列表.
         */
        fun attach(
            fragment: Fragment,
            scrollView: HorizontalScrollView,
            container: LinearLayout,
            sourceScope: PluginIndexSource?,
            variantDisplayMode: PluginVariantDisplayMode,
            pane: Int = 0,
            onSelectionChanged: () -> Unit,
        ): PluginCenterCategoryController {
            if (!PluginCenterCategoryPolicy.isShownFor(sourceScope, variantDisplayMode)) {
                scrollView.isVisible = false
                return PluginCenterCategoryController(null, null)
            }
            val selection = PluginCenterCategorySelection.of(fragment.requireActivity(), pageKey(sourceScope, variantDisplayMode, pane))
            return PluginCenterCategoryController(selection, onSelectionChanged).also { controller ->
                controller.bar = PluginCenterCategoryBar(scrollView, container, controller::select).also { bar ->
                    // Show the row (with "All", or the choice kept through a rotation) before the first rows arrive,
                    // so the list keeps its height when they do.
                    // zh-CN: 在首批条目到达之前就显示标签行 ("全部", 或旋转后保留的选择), 条目到达时列表高度不再变化.
                    bar.render(PluginCenterCategoryPolicy.chips(emptyList(), selection.selected, hasRows = false))
                }
            }
        }

        /**
         * Pane [pane] of [fragment]'s list, not on the page now, is no longer asked for by the settings: its choice goes,
         * so the pane starts from "All" when it comes back (docs/multi-column/ROADMAP.md T43).
         *
         * zh-CN: [fragment] 列表中当前不在页面上的第 [pane] 栏已不再被设置需要: 清除其选择, 该栏回来时从 "全部" 开始
         * (docs/multi-column/ROADMAP.md T43).
         */
        fun forget(fragment: Fragment, sourceScope: PluginIndexSource?, variantDisplayMode: PluginVariantDisplayMode, pane: Int) {
            if (!PluginCenterCategoryPolicy.isShownFor(sourceScope, variantDisplayMode)) return
            PluginCenterCategorySelection.of(fragment.requireActivity(), pageKey(sourceScope, variantDisplayMode, pane)).selected = null
        }

        // Pane 0 keeps the key of the list before the panes. zh-CN: 第 0 栏沿用分栏之前列表的键.
        private fun pageKey(sourceScope: PluginIndexSource?, variantDisplayMode: PluginVariantDisplayMode, pane: Int): String =
            "${sourceScope?.name ?: "ALL"}:${variantDisplayMode.name}" + if (pane > 0) ":pane$pane" else ""

    }

}
