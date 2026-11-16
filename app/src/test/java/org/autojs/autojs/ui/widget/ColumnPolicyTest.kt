package org.autojs.autojs.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The column rule shared by the Explorer and the plugin lists (docs/plugin-center/ROADMAP.md T26, P9.1), with the
 * column widths both use (300dp for files, 320dp for plugins, appendix A Q50).
 *
 * zh-CN: Explorer 与插件列表共用的列数规则 (docs/plugin-center/ROADMAP.md T26, P9.1), 用两者的每列宽度 (文件 300dp, 插件 320dp,
 * 附录 A Q50) 验证.
 */
class ColumnPolicyTest {

    private val files = ColumnPolicy(300)
    private val plugins = ColumnPolicy(320)

    @Test
    fun `lists narrower than 600dp keep a single column whatever the column width`() {
        listOf(files, plugins, ColumnPolicy(360)).forEach { policy ->
            assertEquals(1, policy.columns(0f))
            assertEquals(1, policy.columns(360f))
            assertEquals(1, policy.columns(599f))
            assertEquals(1, policy.columns(599.9f))
        }
        assertFalse(ColumnPolicy.isWide(599.9f))
        assertTrue(ColumnPolicy.isWide(600f))
    }

    @Test
    fun `from 600dp on a list gets one column per column width, at most 4`() {
        assertEquals(2, files.columns(600f))
        assertEquals(3, files.columns(900f))
        assertEquals(4, files.columns(1200f))
        // 320dp: 600dp still fits one column only, 640dp two, 960dp three, 1280dp four.
        assertEquals(1, plugins.columns(600f))
        assertEquals(1, plugins.columns(639.9f))
        assertEquals(2, plugins.columns(640f))
        assertEquals(2, plugins.columns(959f))
        assertEquals(3, plugins.columns(960f))
        assertEquals(3, plugins.columns(1279f))
        assertEquals(4, plugins.columns(1280f))
        assertEquals(4, plugins.columns(2400f))
        // A 1356dp wide tablet in landscape: 4 columns with 300dp or 320dp, 3 with 360dp.
        assertEquals(4, files.columns(1356f))
        assertEquals(4, plugins.columns(1356f))
        assertEquals(3, ColumnPolicy(360).columns(1356f))
        assertEquals(4, ColumnPolicy.MAX_COLUMNS)
    }

    @Test
    fun `a fixed count is used as it is, also on a narrow list`() {
        listOf(0f, 360f, 599f, 960f, 2400f).forEach { width ->
            (1..4).forEach { setting -> assertEquals("width $width, setting $setting", setting, plugins.columns(width, setting)) }
            assertEquals("width $width, auto", plugins.columns(width), plugins.columns(width, ColumnPolicy.AUTO))
        }
        assertEquals(4, plugins.columns(widthPx = 1080, paddingLeftPx = 0, paddingRightPx = 0, density = 2.75f, setting = 4))
        assertEquals(1, plugins.columns(widthPx = 3392, paddingLeftPx = 0, paddingRightPx = 0, density = 2.5f, setting = 1))
        assertEquals(3, plugins.columns(widthPx = 1000, paddingLeftPx = 0, paddingRightPx = 0, density = 0f, setting = 3))
    }

    @Test
    fun `values out of range count as auto`() {
        listOf(-1, 5, 9, Int.MAX_VALUE, Int.MIN_VALUE).forEach { setting ->
            assertEquals("setting $setting", ColumnPolicy.AUTO, ColumnPolicy.normalize(setting))
            assertEquals("setting $setting", 2, plugins.columns(700f, setting))
            assertEquals("setting $setting", 1, plugins.columns(418f, setting))
        }
        (0..4).forEach { assertEquals(it, ColumnPolicy.normalize(it)) }
        val settings = ColumnPolicy.Settings(portrait = 9, landscape = -3)
        assertEquals(ColumnPolicy.AUTO, settings.forOrientation(false))
        assertEquals(ColumnPolicy.AUTO, settings.forOrientation(true))
        assertTrue(settings.isAuto)
        assertEquals(4, ColumnPolicy.Settings(portrait = 0, landscape = 4).forOrientation(true))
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
    }

    @Test
    fun `counts of both orientations and the summary`() {
        // A 960 x 1356dp tablet: portrait 3 columns of plugins, landscape 4.
        assertEquals(ColumnPolicy.Counts(3, 4), plugins.counts(ColumnPolicy.Settings(), false, 960f, 960f, 1356f))
        assertEquals(ColumnPolicy.Counts(3, 4), plugins.counts(ColumnPolicy.Settings(), true, 1356f, 1356f, 960f))
        // A 393 x 829dp phone: 1 column in portrait, 2 in landscape (829dp).
        assertEquals(ColumnPolicy.Counts(1, 2), plugins.counts(ColumnPolicy.Settings(), false, 393f, 393f, 829f))
        assertEquals(ColumnPolicy.Counts(2, 1), plugins.counts(ColumnPolicy.Settings(2, 1), false, 393f, 393f, 829f))
        val d = "${'$'}d"
        val s = "${'$'}s"
        fun summary(settings: ColumnPolicy.Settings, counts: ColumnPolicy.Counts) = ColumnPolicy.summary(
            settings, counts, "Auto (portrait %1$d, landscape %2$d)", "Portrait %1$s, landscape %2$s", "auto (%1$d)", Locale.ROOT,
        )
        assertEquals("Auto (portrait 1, landscape 2)", summary(ColumnPolicy.Settings(), ColumnPolicy.Counts(1, 2)))
        assertEquals("Portrait 2, landscape auto (4)", summary(ColumnPolicy.Settings(2, 0), ColumnPolicy.Counts(2, 4)))
    }
}
