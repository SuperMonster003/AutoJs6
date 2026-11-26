package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.PluginFilterStore.FilterState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.InstallState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.SourceState
import org.autojs.autojs.core.pref.keys.DomainKeysTestBase
import org.autojs.autojs.core.pref.keys.NamedStores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/multi-column/ROADMAP.md P4.2 (D3): each pane of Plugin Center keeps its own sort and filter. Pane 0 reads and
 * writes the keys of the list before the panes; panes 1 and up keep theirs per pane in the pane keys of the same stores,
 * without touching pane 0 or each other.
 *
 * zh-CN: 多栏路线图 P4.2 (D3): 插件中心每栏各自记忆排序与筛选. 第 0 栏读写分栏之前列表的键; 第 1 栏起按栏存放在同一存储的
 * 分栏键中, 不影响第 0 栏, 也互不影响.
 */
class PluginCenterPaneMemoryTest : DomainKeysTestBase() {

    // Pane 0 keeps the application context of what it is given. zh-CN: 第 0 栏保存所给 Context 的应用 Context.
    private val context: Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
    }

    private val sorts get() = store(NamedStores.PLUGIN_CENTER_SORT_STATE)
    private val filters get() = store(NamedStores.PLUGIN_CENTER_FILTER_STATE)

    @Test
    fun paneZeroUsesTheKeysOfTheListBeforeThePanes() {
        val pane0 = PluginCenterPaneMemory.of(context, 0, null)
        pane0.setSort(Sort.TITLE_ASC)
        pane0.setAscending(Sort.TITLE_ASC, false)
        assertEquals(Sort.TITLE_ASC, PluginSortStore.getSort(context))
        assertFalse(PluginSortStore.getAscending(context, Sort.TITLE_ASC))
        val state = FilterState(installState = InstallState.INSTALLED)
        pane0.setFilter(state)
        assertEquals(state, PluginFilterStore.getFilterState(context))
        assertFalse("pane 0 writes no pane key", sorts.contains(PANE_SORTS) || filters.contains(PANE_FILTERS))

        // Use default: the filter keys are removed, as before the panes.
        // zh-CN: 使用默认: 删除筛选键, 与分栏之前相同.
        pane0.setFilter(FilterState())
        assertTrue(filters.all().isEmpty())
        pane0.clearSort()
        assertEquals(Sort.defaultPrimarySort(), pane0.sort())
    }

    @Test
    fun panesKeepTheirOwnSortsAndFilters() {
        val pane0 = PluginCenterPaneMemory.of(context, 0, null)
        val pane1 = PluginCenterPaneMemory.of(context, 1, null)
        val pane2 = PluginCenterPaneMemory.of(context, 2, null)
        pane0.setSort(Sort.AUTHOR_ASC)
        pane1.setSort(Sort.TITLE_ASC)
        pane1.setAscending(Sort.TITLE_ASC, false)
        pane2.setFilter(FilterState(sourceState = SourceState.THIRD_PARTY, updatableOnly = true))

        assertEquals(Sort.AUTHOR_ASC, pane0.sort())
        assertEquals(Sort.TITLE_ASC, pane1.sort())
        assertEquals(Sort.defaultPrimarySort(), pane2.sort())
        assertFalse(pane1.ascending(Sort.TITLE_ASC))
        assertTrue("pane 0 keeps its direction", pane0.ascending(Sort.TITLE_ASC))
        assertEquals(FilterState(), pane0.filter())
        assertEquals(FilterState(), pane1.filter())
        assertEquals(FilterState(sourceState = SourceState.THIRD_PARTY, updatableOnly = true), pane2.filter())
        // A pane made again later reads what it stored.
        // zh-CN: 之后重新创建的栏读到它存储的值.
        assertEquals(Sort.TITLE_ASC, PluginCenterPaneMemory.of(context, 1, null).sort())

        // Element n - 1 is pane n; the array keeps no empty elements at its end and an empty array is removed.
        // zh-CN: 第 n - 1 个元素为第 n 栏; 数组末尾不留空元素, 空数组删除该键.
        assertEquals("[{},{\"install\":\"ALL\",\"enabled\":\"ALL\",\"mechanism\":\"ALL\",\"source\":\"THIRD_PARTY\",\"updatableOnly\":true}]", filters.getString(PANE_FILTERS, null))
        pane2.setFilter(FilterState())
        assertFalse(filters.contains(PANE_FILTERS))
        pane1.clearSort()
        assertFalse(sorts.contains(PANE_SORTS))
        assertEquals(Sort.AUTHOR_ASC, pane0.sort())
    }

    @Test
    fun aPaneKeepsOneSortPerPageAndNoFilterOnAScopedPage() {
        val all = PluginCenterPaneMemory.of(context, 1, null)
        val official = PluginCenterPaneMemory.of(context, 1, PluginIndexSource.OFFICIAL)
        all.setSort(Sort.TITLE_ASC)
        official.setSort(Sort.VERSION_CODE_DESC)
        assertEquals(Sort.TITLE_ASC, all.sort())
        assertEquals(Sort.VERSION_CODE_DESC, official.sort())
        assertEquals(Sort.defaultPrimarySort(), PluginCenterPaneMemory.of(context, 1, PluginIndexSource.THIRD_PARTY).sort())

        all.setFilter(FilterState(installState = InstallState.INSTALLED))
        assertEquals(FilterState(), official.filter())
        official.clearSort()
        assertEquals(Sort.defaultPrimarySort(), official.sort())
        assertEquals("clearing one page keeps the other", Sort.TITLE_ASC, all.sort())
    }

    @Test
    fun secondarySortsAndUnknownNames() {
        val pane1 = PluginCenterPaneMemory.of(context, 1, null)
        assertEquals(Sort.TITLE_ASC.defaultSecondarySort(), pane1.secondary(Sort.TITLE_ASC))
        pane1.setSecondary(Sort.TITLE_ASC, Sort.AUTHOR_ASC)
        pane1.setSecondary(Sort.AUTHOR_ASC, Sort.AUTHOR_ASC)
        assertEquals(Sort.AUTHOR_ASC, pane1.secondary(Sort.TITLE_ASC))
        assertEquals("the same sort is ignored", Sort.AUTHOR_ASC.defaultSecondarySort(), pane1.secondary(Sort.AUTHOR_ASC))

        // Names of removed or renamed values read as the defaults.
        // zh-CN: 已删除或改名的值读作默认值.
        sorts.put(PANE_SORTS, "[{\"ALL\":{\"sort\":\"GONE\",\"ascending\":{\"TITLE_ASC\":\"no\"},\"secondary\":{\"TITLE_ASC\":\"TITLE_ASC\"}}}]")
        filters.put(PANE_FILTERS, "[{\"install\":\"GONE\",\"source\":\"OFFICIAL\"}]")
        assertEquals(Sort.defaultPrimarySort(), pane1.sort())
        assertEquals(Sort.TITLE_ASC.defaultAscending, pane1.ascending(Sort.TITLE_ASC))
        assertEquals(Sort.TITLE_ASC.defaultSecondarySort(), pane1.secondary(Sort.TITLE_ASC))
        assertEquals(FilterState(sourceState = SourceState.OFFICIAL), pane1.filter())

        // Unreadable text is no memory.
        // zh-CN: 无法解析的文本视为没有记忆.
        sorts.put(PANE_SORTS, "not json")
        assertEquals(Sort.defaultPrimarySort(), pane1.sort())
        pane1.setSort(Sort.SOURCE)
        assertEquals(Sort.SOURCE, pane1.sort())
    }

    private companion object {
        const val PANE_SORTS = "key_\$_plugin_center_pane_sorts"
        const val PANE_FILTERS = "key_\$_plugin_center_pane_filters"
    }
}
