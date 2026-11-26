package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.PluginFilterStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The plugin center keys of the shared source set name the ordinals of the plugin center's enums as constants, since
 * those enums live in the app flavor (docs/inrt-slim/ROADMAP.md P6.15, D35); the constants stay equal to the enums.
 * zh-CN: 共用源集中的插件中心键以常量写出插件中心枚举的序号, 因为这些枚举在 app 风味中 (docs/inrt-slim/ROADMAP.md P6.15, D35);
 * 常量与枚举保持一致.
 */
class PluginCenterKeysOrdinalsTest {

    @Test
    fun filterDefaultsAreAllOfEveryFilter() {
        assertEquals(PluginFilterStore.InstallState.ALL.ordinal, PluginCenterKeys.FILTER_ALL_ORDINAL)
        assertEquals(PluginFilterStore.EnabledState.ALL.ordinal, PluginCenterKeys.FILTER_ALL_ORDINAL)
        assertEquals(PluginFilterStore.MechanismState.ALL.ordinal, PluginCenterKeys.FILTER_ALL_ORDINAL)
        assertEquals(PluginFilterStore.SourceState.ALL.ordinal, PluginCenterKeys.FILTER_ALL_ORDINAL)
        assertEquals(PluginCenterKeys.FILTER_ALL_ORDINAL, PluginCenterKeys.FILTER_INSTALL_STATE.default.valueOrNull())
        assertEquals(PluginCenterKeys.FILTER_ALL_ORDINAL, PluginCenterKeys.FILTER_SOURCE_STATE.default.valueOrNull())
    }

    @Test
    fun sortDefaultsMatchTheSortColumns() {
        assertEquals(Sort.defaultPrimarySort().ordinal, PluginCenterKeys.SORT_DEFAULT_PRIMARY_ORDINAL)
        assertEquals(Sort.MECHANISM.defaultSecondarySort().ordinal, PluginCenterKeys.SORT_DEFAULT_SECONDARY_ORDINAL)
        assertEquals(Sort.SOURCE.defaultSecondarySort().ordinal, PluginCenterKeys.SORT_DEFAULT_SECONDARY_ORDINAL)
    }

}
