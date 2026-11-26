package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.PluginFilterStore.EnabledState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.FilterState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.InstallState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.MechanismState
import org.autojs.autojs.core.plugin.center.PluginFilterStore.SourceState
import org.autojs.autojs.core.pref.StateKey
import org.autojs.autojs.core.pref.keys.PluginCenterKeys

/**
 * Where a pane of Plugin Center remembers its sort and its filter (docs/multi-column/ROADMAP.md P4.2, D3). Pane 0 uses the
 * keys of the list before the panes, which the settings export with the plugin_center category; panes 1 and up keep theirs
 * per pane in [PluginCenterKeys.PANE_SORTS] and [PluginCenterKeys.PANE_FILTERS] of the same named stores, as state of the
 * page that is not exported. A page of one library (scoped) has no filter menu and always uses the default filter.
 *
 * zh-CN: 插件中心一栏记忆其排序与筛选的位置 (docs/multi-column/ROADMAP.md P4.2, D3). 第 0 栏使用分栏之前列表的键, 设置导出时随
 * plugin_center 分类导出; 第 1 栏起各栏的记忆按栏存放在同一命名存储的 [PluginCenterKeys.PANE_SORTS] 与 [PluginCenterKeys.PANE_FILTERS]
 * 中, 属于页面状态, 不导出. 单个插件库的页面 (限定范围) 没有筛选菜单, 始终使用默认筛选.
 */
internal interface PluginCenterPaneMemory {

    fun sort(): Sort
    fun setSort(sort: Sort)

    /** Ascending for the column [sort]; [Sort.defaultAscending] when none is stored. zh-CN: [sort] 列是否升序; 未存储时为 [Sort.defaultAscending]. */
    fun ascending(sort: Sort): Boolean
    fun setAscending(sort: Sort, ascending: Boolean)

    /** The secondary sort of [primary], never [primary] itself. zh-CN: [primary] 的次排序, 不会是 [primary] 本身. */
    fun secondary(primary: Sort): Sort

    /** Stores [secondary] for [primary]; ignored when they are the same. zh-CN: 为 [primary] 存储 [secondary]; 两者相同时忽略. */
    fun setSecondary(primary: Sort, secondary: Sort)

    /** Forgets the sort, the directions and the secondary sorts ("Use default"). zh-CN: 忘记排序, 方向与次排序 ("使用默认"). */
    fun clearSort()

    fun filter(): FilterState

    /** Stores [state]; the default filter is stored as no filter at all. zh-CN: 存储 [state]; 默认筛选存储为没有任何筛选. */
    fun setFilter(state: FilterState)

    companion object {

        /**
         * The memory of pane [pane] on a page of [sourceScope] (null for all plugins).
         * zh-CN: [sourceScope] (所有插件时为 null) 页面上第 [pane] 栏的记忆.
         */
        fun of(context: Context, pane: Int, sourceScope: PluginIndexSource?): PluginCenterPaneMemory =
            if (pane == 0) PageMemory(context.applicationContext, sourceScope) else StoredPaneMemory(pane, sourceScope)
    }

    /** Pane 0: the stores of the list before the panes. zh-CN: 第 0 栏: 分栏之前列表的存储. */
    private class PageMemory(private val context: Context, private val sourceScope: PluginIndexSource?) : PluginCenterPaneMemory {

        override fun sort(): Sort = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getSort(context)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getSort(context)
            null -> PluginSortStore.getSort(context)
        }

        override fun setSort(sort: Sort) = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.setSort(context, sort)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.setSort(context, sort)
            null -> PluginSortStore.setSort(context, sort)
        }

        override fun ascending(sort: Sort): Boolean = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getAscending(context, sort)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getAscending(context, sort)
            null -> PluginSortStore.getAscending(context, sort)
        }

        override fun setAscending(sort: Sort, ascending: Boolean) = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.setAscending(context, sort, ascending)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.setAscending(context, sort, ascending)
            null -> PluginSortStore.setAscending(context, sort, ascending)
        }

        override fun secondary(primary: Sort): Sort = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.getSecondarySort(context, primary)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.getSecondarySort(context, primary)
            null -> PluginSortStore.getSecondarySort(context, primary)
        }

        override fun setSecondary(primary: Sort, secondary: Sort) = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.setSecondarySort(context, primary, secondary)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.setSecondarySort(context, primary, secondary)
            null -> PluginSortStore.setSecondarySort(context, primary, secondary)
        }

        override fun clearSort() = when (sourceScope) {
            PluginIndexSource.OFFICIAL -> PluginSortStoreOfficial.clearAllSortMemory(context)
            PluginIndexSource.THIRD_PARTY -> PluginSortStoreThirdParty.clearAllSortMemory(context)
            null -> PluginSortStore.clearAllSortMemory(context)
        }

        override fun filter(): FilterState = when (sourceScope) {
            null -> PluginFilterStore.getFilterState(context)
            else -> PluginFilterStore.defaultFilterState()
        }

        override fun setFilter(state: FilterState) {
            if (state.isDefault()) PluginFilterStore.clearAllFilterMemory(context) else PluginFilterStore.setFilterState(context, state)
        }
    }

    /**
     * Panes 1 and up: element `pane - 1` of [PluginCenterKeys.PANE_SORTS] holds an object per page ("ALL", "OFFICIAL",
     * "THIRD_PARTY") of {"sort": name, "ascending": {name: Boolean}, "secondary": {name: name}}, and element `pane - 1` of
     * [PluginCenterKeys.PANE_FILTERS] holds {"install", "enabled", "mechanism", "source": name, "updatableOnly": Boolean};
     * names are those of the enums, so a renamed or removed value reads as its default.
     * zh-CN: 第 1 栏起: [PluginCenterKeys.PANE_SORTS] 的第 `pane - 1` 个元素按页面 ("ALL", "OFFICIAL", "THIRD_PARTY") 各存一个对象
     * {"sort": 名称, "ascending": {名称: 布尔值}, "secondary": {名称: 名称}}, [PluginCenterKeys.PANE_FILTERS] 的第 `pane - 1` 个元素为
     * {"install", "enabled", "mechanism", "source": 名称, "updatableOnly": 布尔值}; 名称取枚举名, 改名或删除的值读作默认值.
     */
    private class StoredPaneMemory(pane: Int, private val sourceScope: PluginIndexSource?) : PluginCenterPaneMemory {

        private val slot = pane - 1
        private val page = sourceScope?.name ?: PAGE_ALL

        override fun sort(): Sort = sortNamed(pageSort()[SORT]) ?: Sort.defaultPrimarySort()

        override fun setSort(sort: Sort) = updatePageSort { it[SORT] = sort.name }

        override fun ascending(sort: Sort): Boolean = (pageSort()[ASCENDING] as? Map<*, *>)?.get(sort.name) as? Boolean ?: sort.defaultAscending

        override fun setAscending(sort: Sort, ascending: Boolean) = updatePageSort { it[ASCENDING] = stringMap(it[ASCENDING]) + (sort.name to ascending) }

        override fun secondary(primary: Sort): Sort {
            val default = primary.defaultSecondarySort()
            val stored = sortNamed((pageSort()[SECONDARY] as? Map<*, *>)?.get(primary.name)) ?: default
            return if (stored == primary) default else stored
        }

        override fun setSecondary(primary: Sort, secondary: Sort) {
            if (secondary == primary) return
            updatePageSort { it[SECONDARY] = stringMap(it[SECONDARY]) + (primary.name to secondary.name) }
        }

        override fun clearSort() = update(PluginCenterKeys.PANE_SORTS) { it.remove(page) }

        override fun filter(): FilterState {
            if (sourceScope != null) return PluginFilterStore.defaultFilterState()
            val stored = element(PluginCenterKeys.PANE_FILTERS)
            return FilterState(
                installState = enumNamed<InstallState>(stored[INSTALL]) ?: InstallState.ALL,
                enabledState = enumNamed<EnabledState>(stored[ENABLED]) ?: EnabledState.ALL,
                mechanismState = enumNamed<MechanismState>(stored[MECHANISM]) ?: MechanismState.ALL,
                sourceState = enumNamed<SourceState>(stored[SOURCE]) ?: SourceState.ALL,
                updatableOnly = stored[UPDATABLE_ONLY] as? Boolean ?: false,
            )
        }

        override fun setFilter(state: FilterState) = update(PluginCenterKeys.PANE_FILTERS) {
            it.clear()
            if (!state.isDefault()) {
                it[INSTALL] = state.installState.name
                it[ENABLED] = state.enabledState.name
                it[MECHANISM] = state.mechanismState.name
                it[SOURCE] = state.sourceState.name
                it[UPDATABLE_ONLY] = state.updatableOnly
            }
        }

        private fun pageSort(): Map<*, *> = element(PluginCenterKeys.PANE_SORTS)[page] as? Map<*, *> ?: emptyMap<String, Any?>()

        private fun updatePageSort(update: (MutableMap<String, Any?>) -> Unit) = update(PluginCenterKeys.PANE_SORTS) { panes ->
            panes[page] = stringMap(panes[page]).toMutableMap().also(update)
        }

        private fun element(key: StateKey<List<Any?>>): Map<*, *> = read(key).getOrNull(slot) as? Map<*, *> ?: emptyMap<String, Any?>()

        /**
         * Rewrites element [slot] of [key] with [update]; the array keeps no empty elements at its end, and an empty array is
         * removed.
         * zh-CN: 用 [update] 改写 [key] 的第 [slot] 个元素; 数组末尾不留空元素, 空数组则删除该键.
         */
        private fun update(key: StateKey<List<Any?>>, update: (MutableMap<String, Any?>) -> Unit) {
            val elements = read(key).toMutableList()
            while (elements.size <= slot) elements += emptyMap<String, Any?>()
            elements[slot] = stringMap(elements[slot]).toMutableMap().also(update)
            while (elements.isNotEmpty() && (elements.last() as? Map<*, *>).isNullOrEmpty()) elements.removeAt(elements.lastIndex)
            if (elements.isEmpty()) key.remove() else key.set(elements)
        }

        private fun read(key: StateKey<List<Any?>>): List<Any?> = runCatching { key.get() }.getOrNull().orEmpty()

        private fun stringMap(value: Any?): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
            (value as? Map<*, *>)?.forEach { (k, v) -> if (k is String) this[k] = v }
        }

        private fun sortNamed(name: Any?): Sort? = enumNamed<Sort>(name)

        private inline fun <reified E : Enum<E>> enumNamed(name: Any?): E? = enumValues<E>().firstOrNull { it.name == name }

        private companion object {
            const val PAGE_ALL = "ALL"
            const val SORT = "sort"
            const val ASCENDING = "ascending"
            const val SECONDARY = "secondary"
            const val INSTALL = "install"
            const val ENABLED = "enabled"
            const val MECHANISM = "mechanism"
            const val SOURCE = "source"
            const val UPDATABLE_ONLY = "updatableOnly"
        }
    }
}
