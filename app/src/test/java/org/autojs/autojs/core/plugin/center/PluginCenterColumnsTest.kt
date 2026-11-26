package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardWidth
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The column widths of the plugin lists (docs/plugin-center/ROADMAP.md T26, appendix A Q50; the floor of a fixed count
 * from docs/multi-column/ROADMAP.md D1), the width of the install wizard on wide screens (Q59) and the preload of the
 * first rows times the columns (P9.3).
 *
 * zh-CN: 插件列表的每列宽度 (docs/plugin-center/ROADMAP.md T26, 附录 A Q50; 固定列数的每列下限见 docs/multi-column/ROADMAP.md
 * D1), 宽屏上安装向导的宽度 (Q59) 与首批行预加载乘以列数 (P9.3).
 */
class PluginCenterColumnsTest {

    @Test
    fun `plugin columns are 320dp wide at least`() {
        // Appendix A Q50: a 1356dp wide tablet in landscape shows 4 columns, a 960dp wide one in portrait 3.
        assertEquals(320, PluginCenterColumns.COLUMN_MIN_WIDTH_DP)
        assertEquals(4, PluginCenterColumns.policy.columns(1356f))
        assertEquals(3, PluginCenterColumns.policy.columns(960f))
        assertEquals(1, PluginCenterColumns.policy.columns(393f))
        // No longer at most 4 (docs/multi-column/ROADMAP.md T2): a 1600dp list gets 5.
        assertEquals(5, PluginCenterColumns.policy.columns(1600f))
    }

    @Test
    fun `a fixed count keeps 180dp per column`() {
        val policy = PluginCenterColumns.policy
        assertEquals(180, PluginCenterColumns.COLUMN_FLOOR_WIDTH_DP)
        // Limits of the devices in research-01: XQ-AT72 2 / 5, Xiaomi pad 4 / 7, G8441 2 / 3.
        assertEquals(ColumnPolicy.Limits(2, 5), policy.limits(418f, 975f))
        assertEquals(ColumnPolicy.Limits(2, 5), policy.limits(975f, 418f))
        assertEquals(ColumnPolicy.Limits(4, 7), policy.limits(847f, 1356f))
        assertEquals(ColumnPolicy.Limits(2, 3), policy.limits(360f, 640f))
        // XQ-AT72: a stored portrait 3 or 4 shows 2 columns, the storage keeps it; landscape 5 is used as it is.
        assertEquals(2, policy.columns(418f, 3))
        assertEquals(2, policy.columns(418f, 4))
        assertEquals(5, policy.columns(975f, 5))
        assertEquals(5, policy.columns(975f, 16))
        // The Xiaomi pad: 4 in portrait, 7 in landscape; split in half in landscape (674dp) 3.
        assertEquals(4, policy.columns(847f, 16))
        assertEquals(7, policy.columns(1356f, 16))
        assertEquals(3, policy.columns(674f, 7))
        // The install wizard in its dialog (about 560dp on a phone) holds 3, 822dp on a portrait tablet 4.
        assertEquals(3, policy.columns(560f, 4))
        assertEquals(4, policy.columns(822f, 7))
        // A hand-written value out of range is "Auto".
        assertEquals(policy.columns(975f), policy.columns(975f, 17))
        assertEquals(policy.columns(975f), policy.columns(975f, -1))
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
