package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/plugin-center/ROADMAP.md T49: the caution color of a title stays apart from the theme color of a newly installed
 * plugin's title. The colors are as shown, adjusted for a contrast of 4.5 on the light (#FAFAFA) and the dark (#212121)
 * window background (the caution color #FF3D00 / #E57373, the magenta red #C2185B, the blue violet #5E35B1).
 * zh-CN: docs/plugin-center/ROADMAP.md T49: 标题的警示色与新安装插件标题的主题色保持可区分. 颜色均为显示时的颜色, 已按与浅色 (#FAFAFA) 与深色
 * (#212121) 窗口背景的对比度 4.5 调整 (警示色 #FF3D00 / #E57373, 紫红色 #C2185B, 蓝紫色 #5E35B1).
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
class PluginCenterTitleColorsTest {

    private val light = listOf(0xFFD63300, 0xFFC2185B, 0xFF5E35B1).map { it.toInt() }
    private val dark = listOf(0xFFE57373, 0xFFE94D8A, 0xFF9C7ED8).map { it.toInt() }

    private fun pick(theme: Long, candidates: List<Int>) = Integer.toHexString(PluginCenterTitleColors.caution(theme.toInt(), candidates))

    @Test
    fun aThemeColorFarFromTheCautionColorKeepsIt() {
        assertEquals("Default theme color (#FFDEAD)", "ffd63300", pick(0xFFA36100, light))
        assertEquals("Blue", "ffd63300", pick(0xFF0A71C2, light))
        assertEquals("Pink", "ffd63300", pick(0xFFDD1659, light))
        assertEquals("Default theme color, dark", "ffe57373", pick(0xFFFFDEAD, dark))
        assertEquals("Green, dark", "ffe57373", pick(0xFF4CAF50, dark))
    }

    @Test
    fun aThemeColorNearTheCautionColorTakesAnotherRedNeighbor() {
        assertEquals("Red: magenta red", "ffc2185b", pick(0xFFE11B0C, light))
        assertEquals("Deep orange: magenta red", "ffc2185b", pick(0xFFCF3200, light))
        assertEquals("Coral: magenta red", "ffc2185b", pick(0xFFD53900, light))
        assertEquals("Crimson, near both reds: blue violet", "ff5e35b1", pick(0xFFDC143C, light))
        assertEquals("Red, dark: magenta red", "ffe94d8a", pick(0xFFF54C40, dark))
        assertEquals("Pink, dark: blue violet", "ff9c7ed8", pick(0xFFEE4C83, dark))
    }

    @Test
    fun theDistanceIsTheColorDifferenceInLab() {
        assertEquals(0.0, PluginCenterTitleColors.distance(0xFF123456.toInt(), 0xFF123456.toInt()), 1e-9)
        assertEquals("Black to white", 100.0, PluginCenterTitleColors.distance(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertTrue("Symmetric", PluginCenterTitleColors.distance(0xFFE11B0C.toInt(), 0xFFD63300.toInt()) == PluginCenterTitleColors.distance(0xFFD63300.toInt(), 0xFFE11B0C.toInt()))
        // Without any candidate far enough, the farthest one. zh-CN: 没有足够远的候选时取最远者.
        assertEquals("ffcf3200", pick(0xFFD53900, listOf(0xFFD63300.toInt(), 0xFFCF3200.toInt())))
    }
}
