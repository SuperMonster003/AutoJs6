package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The column width of the plugin lists (docs/plugin-center/ROADMAP.md T26, appendix A Q50), the width of the install
 * wizard on wide screens (Q59) and the preload of the first rows times the columns (P9.3).
 *
 * zh-CN: 插件列表的每列宽度 (docs/plugin-center/ROADMAP.md T26, 附录 A Q50), 宽屏上安装向导的宽度 (Q59) 与首批行预加载乘以列数 (P9.3).
 */
class PluginCenterColumnsTest {

    @Test
    fun `plugin columns are 320dp wide at least`() {
        // Appendix A Q50: a 1356dp wide tablet in landscape shows 4 columns, a 960dp wide one in portrait 3.
        assertEquals(320, PluginCenterColumns.COLUMN_MIN_WIDTH_DP)
        assertEquals(4, PluginCenterColumns.policy.columns(1356f))
        assertEquals(3, PluginCenterColumns.policy.columns(960f))
        assertEquals(1, PluginCenterColumns.policy.columns(393f))
    }

    @Test
    fun `the install wizard widens on a wide screen so its list gets columns`() {
        // Appendix A Q59 A: below 840dp the width of MaterialDialog stays (about 560dp at most, a single column under "Auto").
        assertNull(PluginInstallWizardWidth.widthDp(393))
        assertNull(PluginInstallWizardWidth.widthDp(800))
        assertNull(PluginInstallWizardWidth.widthDp(839))
        // From 840dp: 90 % of the screen, at most 1200dp.
        assertEquals(756, PluginInstallWizardWidth.widthDp(840))
        assertEquals(822, PluginInstallWizardWidth.widthDp(914))
        assertEquals(1152, PluginInstallWizardWidth.widthDp(1280))
        assertEquals(1200, PluginInstallWizardWidth.widthDp(1356))
        assertEquals(1200, PluginInstallWizardWidth.widthDp(2000))
        // Under "Auto": a 914dp portrait tablet shows 2 columns in the wizard, a 1280dp landscape one 3.
        assertEquals(2, PluginCenterColumns.policy.columns(822f))
        assertEquals(3, PluginCenterColumns.policy.columns(1152f))
    }

    @Test
    fun `the preload covers the rows of a screen times the columns`() {
        // A single column keeps the preload from before columns at any height: 10 rows, ready after 8.
        assertEquals(PluginCenterItemViewPreloader.Counts(10, 8), PluginCenterItemViewPreloader.counts(829, 1))
        assertEquals(PluginCenterItemViewPreloader.Counts(10, 8), PluginCenterItemViewPreloader.counts(781, 1))
        assertEquals(PluginCenterItemViewPreloader.Counts(10, 8), PluginCenterItemViewPreloader.counts(1500, 1))
        assertEquals(PluginCenterItemViewPreloader.Counts(10, 8), PluginCenterItemViewPreloader.counts(2000, 0))
        // A 1280 x 672dp tablet in landscape with 4 columns: 8 grid rows shown plus 1, ready after 8 grid rows.
        assertEquals(PluginCenterItemViewPreloader.Counts(36, 32), PluginCenterItemViewPreloader.counts(672, 4))
        // An 800 x 1152dp tablet in portrait with 2 columns: at most 10 grid rows.
        assertEquals(PluginCenterItemViewPreloader.Counts(20, 16), PluginCenterItemViewPreloader.counts(1152, 2))
        // A phone in landscape (393dp high) with 2 columns: 5 grid rows shown plus 1, ready after all of them.
        assertEquals(PluginCenterItemViewPreloader.Counts(12, 12), PluginCenterItemViewPreloader.counts(393, 2))
        // Nothing measured yet: at least one grid row.
        assertEquals(PluginCenterItemViewPreloader.Counts(3, 3), PluginCenterItemViewPreloader.counts(0, 3))
    }
}
