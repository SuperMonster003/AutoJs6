package org.autojs.autojs.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The column rule shared by the Explorer and the plugin lists (docs/plugin-center/ROADMAP.md T26, P9.1), with the
 * column widths both use: 300dp for files and 320dp for plugins under "Auto" (appendix A Q50), 90dp and 180dp as the
 * floor of a fixed count (docs/multi-column/ROADMAP.md D1, T1 / T2).
 *
 * zh-CN: Explorer 与插件列表共用的列数规则 (docs/plugin-center/ROADMAP.md T26, P9.1), 用两者的每列宽度验证: "自动" 时文件 300dp,
 * 插件 320dp (附录 A Q50), 固定列数的每列下限文件 90dp, 插件 180dp (docs/multi-column/ROADMAP.md D1, T1 / T2).
 */
class ColumnPolicyTest {

    private val files = ColumnPolicy(300, 90)
    private val plugins = ColumnPolicy(320, 180)

    /** Real display sizes in dp (portrait width x height) of the devices in research-01. zh-CN: research-01 中各设备的真实尺寸 (dp). */
    private val xqAt72 = 418f to 975f
    private val xiaomiPad = 847f to 1356f
    private val g8441 = 360f to 640f

    @Test
    fun `lists narrower than 600dp keep a single column whatever the column width`() {
        listOf(files, plugins, ColumnPolicy(360, 180)).forEach { policy ->
            assertEquals(1, policy.columns(0f))
            assertEquals(1, policy.columns(360f))
            assertEquals(1, policy.columns(599f))
            assertEquals(1, policy.columns(599.9f))
        }
        assertFalse(ColumnPolicy.isWide(599.9f))
        assertTrue(ColumnPolicy.isWide(600f))
    }

    @Test
    fun `from 600dp on a list gets one column per column width, no longer at most 4`() {
        assertEquals(2, files.columns(600f))
        assertEquals(3, files.columns(900f))
        assertEquals(4, files.columns(1200f))
        // T2: the cap of 4 is gone, the limit of the list bounds the count instead.
        assertEquals(5, files.columns(1500f))
        assertEquals(8, files.columns(2400f))
        // 320dp: 600dp still fits one column only, 640dp two, 960dp three, 1280dp four.
        assertEquals(1, plugins.columns(600f))
        assertEquals(1, plugins.columns(639.9f))
        assertEquals(2, plugins.columns(640f))
        assertEquals(2, plugins.columns(959f))
        assertEquals(3, plugins.columns(960f))
        assertEquals(3, plugins.columns(1279f))
        assertEquals(4, plugins.columns(1280f))
        assertEquals(5, plugins.columns(1600f))
        assertEquals(7, plugins.columns(2400f))
        // A 1356dp wide tablet in landscape: 4 columns with 300dp or 320dp, 3 with 360dp.
        assertEquals(4, files.columns(1356f))
        assertEquals(4, plugins.columns(1356f))
        assertEquals(3, ColumnPolicy(360, 180).columns(1356f))
        // The automatic count never passes the limit: with a floor as wide as the column, 16 at most.
        assertEquals(16, ColumnPolicy(300, 300).columns(5400f))
        assertEquals(16, ColumnPolicy.STORED_MAX)
    }

    @Test
    fun `the limit of a list is one column per floor width, 1 to 16`() {
        assertEquals(1, files.maxColumns(0f))
        assertEquals(1, files.maxColumns(-5f))
        assertEquals(1, files.maxColumns(Float.NaN))
        assertEquals(1, files.maxColumns(89.9f))
        assertEquals(1, files.maxColumns(90f))
        assertEquals(4, files.maxColumns(360f))
        assertEquals(16, files.maxColumns(1440f))
        assertEquals(16, files.maxColumns(5000f))
        assertEquals(16, files.maxColumns(Float.POSITIVE_INFINITY))
        assertEquals(1, plugins.maxColumns(179.9f))
        assertEquals(2, plugins.maxColumns(360f))
        assertEquals(16, plugins.maxColumns(2880f))
    }

    @Test
    fun `limits of the devices in research-01 come from the short and the long side`() {
        fun limits(policy: ColumnPolicy, size: Pair<Float, Float>, landscape: Boolean = false) =
            if (landscape) policy.limits(size.second, size.first) else policy.limits(size.first, size.second)
        listOf(false, true).forEach { landscape ->
            // XQ-AT72 418 x 975dp: files 4 / 10, plugins 2 / 5.
            assertEquals(ColumnPolicy.Limits(4, 10), limits(files, xqAt72, landscape))
            assertEquals(ColumnPolicy.Limits(2, 5), limits(plugins, xqAt72, landscape))
            // Xiaomi pad 847 x 1356dp: files 9 / 15, plugins 4 / 7.
            assertEquals(ColumnPolicy.Limits(9, 15), limits(files, xiaomiPad, landscape))
            assertEquals(ColumnPolicy.Limits(4, 7), limits(plugins, xiaomiPad, landscape))
            // G8441 360 x 640dp: files 4 / 7, plugins 2 / 3.
            assertEquals(ColumnPolicy.Limits(4, 7), limits(files, g8441, landscape))
            assertEquals(ColumnPolicy.Limits(2, 3), limits(plugins, g8441, landscape))
        }
        // Both rows of the dialog show up to max(m, n).
        assertEquals(10, limits(files, xqAt72).options)
        assertEquals(5, limits(plugins, xqAt72).options)
        assertEquals(15, limits(files, xiaomiPad).options)
        assertEquals(7, limits(plugins, xiaomiPad).options)
        assertEquals(10, limits(files, xqAt72).forOrientation(true))
        assertEquals(4, limits(files, xqAt72).forOrientation(false))
        // A square display has the same limit both ways.
        assertEquals(ColumnPolicy.Limits(6, 6), plugins.limits(1080f, 1080f))
    }

    @Test
    fun `the dialog checks a stored value tightened to the limit of its orientation`() {
        val phone = files.limits(xqAt72.first, xqAt72.second)
        assertEquals(ColumnPolicy.AUTO, phone.effective(ColumnPolicy.AUTO, false))
        assertEquals(3, phone.effective(3, false))
        assertEquals(4, phone.effective(4, false))
        // A value from a tablet (10, 15, 16): portrait shows 4, landscape 10, nothing is rewritten.
        assertEquals(4, phone.effective(10, false))
        assertEquals(10, phone.effective(10, true))
        assertEquals(10, phone.effective(16, true))
        assertEquals(ColumnPolicy.AUTO, phone.effective(17, true))
        assertEquals(ColumnPolicy.AUTO, phone.effective(-1, false))
        // Plugins on the phone: a stored portrait 3 or 4 shows 2.
        val pluginPhone = plugins.limits(xqAt72.first, xqAt72.second)
        assertEquals(2, pluginPhone.effective(3, false))
        assertEquals(2, pluginPhone.effective(4, false))
        assertEquals(4, pluginPhone.effective(4, true))
        assertEquals(5, pluginPhone.effective(7, true))
    }

    @Test
    fun `a fixed count is used up to the limit of the list`() {
        // Files on a phone in portrait (418dp): 1 to 4 as they are, more is tightened to 4.
        (1..4).forEach { setting -> assertEquals("setting $setting", setting, files.columns(418f, setting)) }
        (5..16).forEach { setting -> assertEquals("setting $setting", 4, files.columns(418f, setting)) }
        // ... and 1 to 4 stay on any phone of 360dp or wider (docs/multi-column/ROADMAP.md 2.1).
        (1..4).forEach { setting -> assertEquals("setting $setting", setting, files.columns(360f, setting)) }
        // Landscape (975dp) takes up to 10.
        (1..10).forEach { setting -> assertEquals("setting $setting", setting, files.columns(975f, setting)) }
        assertEquals(10, files.columns(975f, 16))
        // Plugins on the phone: portrait 3 or 4 gives 2, landscape up to 5.
        assertEquals(1, plugins.columns(418f, 1))
        assertEquals(2, plugins.columns(418f, 2))
        assertEquals(2, plugins.columns(418f, 3))
        assertEquals(2, plugins.columns(418f, 4))
        assertEquals(5, plugins.columns(975f, 5))
        assertEquals(5, plugins.columns(975f, 7))
        // The tablet: files 15 in landscape, plugins 7.
        assertEquals(15, files.columns(1356f, 16))
        assertEquals(7, plugins.columns(1356f, 16))
        // Nothing measured: at least one column.
        assertEquals(1, files.columns(0f, 4))
        assertEquals(1, plugins.columns(100f, 3))
        // "Auto" on any width is the automatic count.
        listOf(0f, 360f, 599f, 960f, 2400f).forEach { width ->
            assertEquals("width $width, auto", plugins.columns(width), plugins.columns(width, ColumnPolicy.AUTO))
        }
        // Measured in px: 1080 px at 2.75 is about 393dp, 2 columns of plugins at most.
        assertEquals(2, plugins.columns(widthPx = 1080, paddingLeftPx = 0, paddingRightPx = 0, density = 2.75f, setting = 4))
        assertEquals(1, plugins.columns(widthPx = 3392, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f, setting = 1))
        // Without a density the list is not attached yet: a fixed setting is used as it is.
        assertEquals(3, plugins.columns(widthPx = 1000, paddingLeftPx = 0, paddingRightPx = 0, density = 0f, setting = 3))
    }

    @Test
    fun `split screen and other narrow windows tighten by the width of the list`() {
        // The tablet in landscape split in half (about 674dp each): files at most 7, plugins at most 3.
        assertEquals(7, files.columns(674f, 15))
        assertEquals(3, plugins.columns(674f, 7))
        // The phone in landscape split in half (about 484dp): files 5, plugins 2.
        assertEquals(5, files.columns(484f, 10))
        assertEquals(2, plugins.columns(484f, 5))
        // A free-form window of 300dp: files 3, plugins 1.
        assertEquals(3, files.columns(300f, 4))
        assertEquals(1, plugins.columns(300f, 2))
        // The paddings of the list count too: 1356dp minus 2 x 8dp is 1340dp, 14 columns of files.
        assertEquals(14, files.columns(widthPx = 3390, paddingLeftPx = 20, paddingRightPx = 20, density = 2.5f, setting = 16))
    }

    @Test
    fun `values out of range count as auto, stored values above the limit stay`() {
        listOf(-1, 17, 99, Int.MAX_VALUE, Int.MIN_VALUE).forEach { setting ->
            assertEquals("setting $setting", ColumnPolicy.AUTO, ColumnPolicy.normalize(setting))
            assertEquals("setting $setting", 2, plugins.columns(700f, setting))
            assertEquals("setting $setting", 1, plugins.columns(418f, setting))
        }
        (0..16).forEach { assertEquals(it, ColumnPolicy.normalize(it)) }
        val settings = ColumnPolicy.Settings(portrait = 17, landscape = -3)
        assertEquals(ColumnPolicy.AUTO, settings.forOrientation(false))
        assertEquals(ColumnPolicy.AUTO, settings.forOrientation(true))
        assertTrue(settings.isAuto)
        assertEquals(4, ColumnPolicy.Settings(portrait = 0, landscape = 4).forOrientation(true))
        // A setting imported from a tablet is read as it is; the layout tightens it.
        val imported = ColumnPolicy.Settings(portrait = 9, landscape = 15)
        assertEquals(9, imported.forOrientation(false))
        assertEquals(15, imported.forOrientation(true))
        assertFalse(imported.isAuto)
        assertEquals(4, files.columns(418f, imported.forOrientation(false)))
        assertEquals(10, files.columns(975f, imported.forOrientation(true)))
    }

    @Test
    fun `landscape means the list area is wider than high and the soft keyboard keeps the decision`() {
        assertTrue(ColumnPolicy.isLandscape(3392, 2200))
        assertFalse(ColumnPolicy.isLandscape(2400, 3100))
        assertFalse(ColumnPolicy.isLandscape(900, 900))
        assertFalse(ColumnPolicy.isLandscape(0, 0))
        // Searching in portrait: the keyboard leaves a list wider than high, still portrait.
        assertFalse(ColumnPolicy.isLandscape(1080, 700, imeVisible = true, previous = false))
        assertTrue(ColumnPolicy.isLandscape(3392, 500, imeVisible = true, previous = true))
        // Without a previous decision, or with the keyboard hidden, the shape decides.
        assertTrue(ColumnPolicy.isLandscape(1080, 700, imeVisible = true, previous = null))
        assertTrue(ColumnPolicy.isLandscape(1080, 700, imeVisible = false, previous = false))
    }

    @Test
    fun `the paddings and their side do not change the count`() {
        // 1356dp at 2.5 px per dp with 8dp on each side: 1340dp, 4 columns of plugins.
        assertEquals(4, plugins.columns(widthPx = 3390, paddingLeftPx = 20, paddingRightPx = 20, density = 2.5f))
        assertEquals(4, plugins.columns(widthPx = 3390, paddingLeftPx = 40, paddingRightPx = 0, density = 2.5f))
        // 960dp minus paddings drops under 960dp: 2 columns.
        assertEquals(2, plugins.columns(widthPx = 2400, paddingLeftPx = 20, paddingRightPx = 0, density = 2.5f))
        assertEquals(1, plugins.columns(widthPx = 10, paddingLeftPx = 40, paddingRightPx = 0, density = 1f))
        listOf(0 to 0, 0 to 120, 48 to 96, 300 to 0).forEach { (left, right) ->
            assertEquals(files.columns(3390, left, right, 2.5f, 16), files.columns(3390, right, left, 2.5f, 16))
        }
    }

    @Test
    fun `counts of both orientations and the summary`() {
        // A 960 x 1356dp tablet: portrait 3 columns of plugins, landscape 4.
        assertEquals(ColumnPolicy.Counts(3, 4), plugins.counts(ColumnPolicy.Settings(), false, 960f, 960f, 1356f))
        assertEquals(ColumnPolicy.Counts(3, 4), plugins.counts(ColumnPolicy.Settings(), true, 1356f, 1356f, 960f))
        // The Xiaomi pad: portrait 2 columns of plugins, landscape 4.
        assertEquals(ColumnPolicy.Counts(2, 4), plugins.counts(ColumnPolicy.Settings(), false, 847f, 847f, 1356f))
        // A 393 x 829dp phone: 1 column in portrait, 2 in landscape (829dp).
        assertEquals(ColumnPolicy.Counts(1, 2), plugins.counts(ColumnPolicy.Settings(), false, 393f, 393f, 829f))
        assertEquals(ColumnPolicy.Counts(2, 1), plugins.counts(ColumnPolicy.Settings(2, 1), false, 393f, 393f, 829f))
        // Fixed settings are tightened by each width: XQ-AT72 with plugins 4 / 7 gives 2 / 5, files 10 / 16 give 4 / 10.
        assertEquals(ColumnPolicy.Counts(2, 5), plugins.counts(ColumnPolicy.Settings(4, 7), false, 418f, 418f, 975f))
        assertEquals(ColumnPolicy.Counts(2, 5), plugins.counts(ColumnPolicy.Settings(4, 7), true, 975f, 975f, 418f))
        assertEquals(ColumnPolicy.Counts(4, 10), files.counts(ColumnPolicy.Settings(10, 16), false, 418f, 418f, 975f))
        val d = "${'$'}d"
        val s = "${'$'}s"
        fun summary(settings: ColumnPolicy.Settings, counts: ColumnPolicy.Counts) = ColumnPolicy.summary(
            settings, counts, "Auto (portrait %1$d, landscape %2$d)", "Portrait %1$s, landscape %2$s", "auto (%1$d)", Locale.ROOT,
        )
        assertEquals("Auto (portrait 1, landscape 2)", summary(ColumnPolicy.Settings(), ColumnPolicy.Counts(1, 2)))
        assertEquals("Portrait 2, landscape auto (4)", summary(ColumnPolicy.Settings(2, 0), ColumnPolicy.Counts(2, 4)))
        // The summary names the effective counts: a stored 10 in portrait on the phone reads 4.
        assertEquals("Portrait 4, landscape 10", summary(ColumnPolicy.Settings(10, 16), ColumnPolicy.Counts(4, 10)))
        assertEquals("Portrait 2, landscape auto (3)", summary(ColumnPolicy.Settings(4, 0), ColumnPolicy.Counts(2, 3)))
    }
}
