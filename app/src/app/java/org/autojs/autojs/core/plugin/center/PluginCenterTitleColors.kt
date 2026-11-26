package org.autojs.autojs.core.plugin.center

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The caution color of a Plugin Center title (docs/plugin-center/ROADMAP.md T49): the title of a plugin that failed to
 * enable takes the caution color and the title of a newly installed one the theme color, so the two must stay apart when
 * the theme color is close to the caution color (a red theme, say). Of the candidates, the caution color first, then a
 * magenta red and a blue violet ([CAUTION_ALTERNATIVES]), each already adjusted for its contrast to the background, the
 * first one at least [MIN_DISTANCE] (CIE76 color difference in CIELAB) from the adjusted theme color is taken, and the
 * farthest one when none is.
 *
 * Measured on the light (#FAFAFA) and the dark (#212121) background: the default theme color (#FFDEAD) and orange keep
 * the caution color (40.5 / 49.3 apart); red, deep orange and coral take the magenta red; crimson takes the blue violet.
 *
 * zh-CN: 插件中心标题的警示色 (docs/plugin-center/ROADMAP.md T49): 启用失败的插件标题取警示色, 新安装的插件标题取主题色, 主题色接近警示色时
 * (例如红色主题) 两者必须仍能区分. 候选依次为警示色, 紫红色与蓝紫色 ([CAUTION_ALTERNATIVES]), 都已按与背景的对比度调整, 取第一个与调整后的
 * 主题色相差至少 [MIN_DISTANCE] (CIELAB 中的 CIE76 色差) 的候选, 都不够时取相差最大者.
 *
 * 在浅色 (#FAFAFA) 与深色 (#212121) 背景上测得: 默认主题色 (#FFDEAD) 与橙色保留警示色 (相差 40.5 / 49.3); 红色, 深橙与珊瑚色改用紫红色;
 * 洋红 (crimson) 改用蓝紫色.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
internal object PluginCenterTitleColors {

    /** The least color difference between the two titles. zh-CN: 两种标题之间的最小色差. */
    const val MIN_DISTANCE = 35.0

    /**
     * Caution colors near red to fall back on: magenta red (Material Pink 700), blue violet (Material Deep Purple 600).
     * zh-CN: 备用的近红色警示色: 紫红色 (Material Pink 700), 蓝紫色 (Material Deep Purple 600).
     */
    val CAUTION_ALTERNATIVES = intArrayOf(0xFFC2185B.toInt(), 0xFF5E35B1.toInt())

    /**
     * The caution color for a title beside [theme]: the first of [candidates] at least [MIN_DISTANCE] from it, else the
     * farthest; all colors as shown (adjusted for contrast).
     * zh-CN: 与 [theme] 并列时标题使用的警示色: [candidates] 中第一个与之相差至少 [MIN_DISTANCE] 者, 否则取相差最大者; 均为显示时的颜色 (已按对比度调整).
     */
    fun caution(theme: Int, candidates: List<Int>): Int {
        require(candidates.isNotEmpty())
        return candidates.firstOrNull { distance(it, theme) >= MIN_DISTANCE } ?: candidates.maxBy { distance(it, theme) }
    }

    /** CIE76 color difference of two opaque sRGB colors in CIELAB (D65). zh-CN: 两个不透明 sRGB 颜色在 CIELAB (D65) 中的 CIE76 色差. */
    fun distance(a: Int, b: Int): Double {
        val x = lab(a)
        val y = lab(b)
        return sqrt((x[0] - y[0]).pow(2) + (x[1] - y[1]).pow(2) + (x[2] - y[2]).pow(2))
    }

    private fun lab(color: Int): DoubleArray {
        fun linear(channel: Int): Double {
            val v = channel / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        val r = linear(color shr 16 and 0xFF)
        val g = linear(color shr 8 and 0xFF)
        val b = linear(color and 0xFF)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return doubleArrayOf(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }
}
