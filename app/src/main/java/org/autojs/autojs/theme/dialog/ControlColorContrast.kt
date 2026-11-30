package org.autojs.autojs.theme.dialog

import com.afollestad.materialdialogs.internal.ActionColorContrast
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Keeps the controls of a dialog (check boxes, choices, inputs, progress bars) visible on its background
 * (docs/multi-column/ROADMAP.md P13, T100, Q36): the hue and the saturation of the color stay, its lightness changes until
 * the contrast is reached. The colors are those of [org.autojs.autojs.util.ColorUtils.adjustColorForContrast], which
 * colors the controls of the pages; this is plain arithmetic without the Android framework, so that it runs in unit tests.
 *
 * zh-CN: 使对话框的控件 (复选框, 单选, 输入框, 进度条) 在其背景上看得清 (docs/multi-column/ROADMAP.md P13, T100, Q36): 颜色的色相与饱和度
 * 不变, 只改亮度, 直到达到对比度. 得到的颜色与给页面控件着色的 [org.autojs.autojs.util.ColorUtils.adjustColorForContrast] 相同;
 * 这里是不依赖 Android 框架的纯计算, 单元测试可以直接运行.
 */
object ControlColorContrast {

    /** WCAG 1.4.11, for what is no text. zh-CN: WCAG 1.4.11 对非文字内容的要求. */
    const val MINIMUM_CONTRAST = 3.0

    /** How far the unchecked state of a choice is from the checked one. zh-CN: 选择控件未选中状态与已选中状态的差别. */
    private const val UNCHECKED_CONTRAST = 1.9
    private const val UNCHECKED_ALPHA = 0.6

    /** Every channel of the image of the thumb of a switch. zh-CN: 开关滑块图片的各通道. */
    private const val THUMB_IMAGE = 0xfa
    private const val THUMB_CONTRAST = 3.2

    private const val STEP = 0.02f
    private const val STEPS = 50

    /** [color] itself if it stands out from the opaque [background], otherwise a lighter one, or a darker one, that does. */
    fun readable(color: Int, background: Int, minimum: Double = MINIMUM_CONTRAST): Int {
        if (ActionColorContrast.contrast(color, background) >= minimum) return color
        return adjusted(color, background, minimum, STEP) ?: adjusted(color, background, minimum, -STEP) ?: color
    }

    /** The color of the played part of a slider whose thumb shows [color]. zh-CN: 滑块显示 [color] 时, 已走过部分的颜色. */
    fun progress(color: Int, background: Int): Int {
        val paler = readable(color, background, UNCHECKED_CONTRAST)
        if (ActionColorContrast.contrast(paler, background) >= MINIMUM_CONTRAST) return paler
        return ActionColorContrast.readable(paler, background, MINIMUM_CONTRAST)
    }

    /**
     * The color of the thumb of a switch, which its drawable multiplies with the near white of its image ([THUMB_IMAGE]):
     * on a dark background a color that stands out just enough would fall below the minimum.
     *
     * zh-CN: 开关滑块的颜色; 滑块的 drawable 会把它与图片的近白色 ([THUMB_IMAGE]) 相乘, 在深色背景上, 刚好看得清的颜色会因此低于要求.
     */
    fun thumb(color: Int, background: Int): Int {
        val control = readable(color, background)
        if (ActionColorContrast.contrast(shaded(control), background) >= MINIMUM_CONTRAST) return control
        return readable(color, background, THUMB_CONTRAST)
    }

    fun shaded(color: Int): Int = intArrayOf(16, 8, 0).fold(color ushr 24) { result, shift -> (result shl 8) or ((color shr shift and 0xff) * THUMB_IMAGE / 0xff) }

    /** The color of the unchecked choices next to [color] for the checked ones: a paler one, which stands out as well. */
    fun unchecked(color: Int, background: Int): Int {
        val pale = withAlpha(readable(color, background, UNCHECKED_CONTRAST), UNCHECKED_ALPHA)
        if (ActionColorContrast.contrast(pale, background) >= MINIMUM_CONTRAST) return pale
        return ActionColorContrast.readable(ActionColorContrast.over(pale, background), background, MINIMUM_CONTRAST)
    }

    fun isOpaque(color: Int) = color ushr 24 == 0xff

    fun withAlpha(color: Int, alpha: Double) = (color and 0xffffff) or ((alpha * 255).roundToInt() shl 24)

    private fun adjusted(color: Int, background: Int, minimum: Double, step: Float): Int? {
        val (hue, saturation, start) = hslOf(color)
        var lightness = start
        repeat(STEPS) {
            lightness = (lightness + step).coerceIn(0f, 1f)
            val candidate = colorOf(hue, saturation, lightness)
            if (ActionColorContrast.contrast(candidate, background) >= minimum) return candidate
        }
        return null
    }

    private fun hslOf(color: Int): Triple<Float, Float, Float> {
        val red = (color shr 16 and 0xff) / 255f
        val green = (color shr 8 and 0xff) / 255f
        val blue = (color and 0xff) / 255f
        val max = maxOf(red, green, blue)
        val min = minOf(red, green, blue)
        val delta = max - min
        val lightness = (max + min) / 2f
        if (delta == 0f) return Triple(0f, 0f, lightness)
        val sector = when (max) {
            red -> ((green - blue) / delta) % 6f
            green -> (blue - red) / delta + 2f
            else -> (red - green) / delta + 4f
        }
        val hue = (sector * 60f) % 360f
        return Triple(if (hue < 0) hue + 360f else hue, (delta / (1f - abs(2f * lightness - 1f))).coerceIn(0f, 1f), lightness)
    }

    private fun colorOf(hue: Float, saturation: Float, lightness: Float): Int {
        val c = (1f - abs(2f * lightness - 1f)) * saturation
        val m = lightness - 0.5f * c
        val x = c * (1f - abs((hue / 60f % 2f) - 1f))
        val (red, green, blue) = when (hue.toInt() / 60) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return (0xff shl 24) or (channel(red + m) shl 16) or (channel(green + m) shl 8) or channel(blue + m)
    }

    private fun channel(value: Float) = (255 * value).roundToInt().coerceIn(0, 255)
}
