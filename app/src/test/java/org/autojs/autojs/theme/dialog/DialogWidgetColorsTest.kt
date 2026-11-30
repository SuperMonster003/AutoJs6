package org.autojs.autojs.theme.dialog

import com.afollestad.materialdialogs.internal.ActionColorContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colors of the dialog controls that were given none (docs/multi-column/ROADMAP.md P13, P14.2): the theme color, lighter or
 * darker where it would not stand out from the background (T100, T101, Q36, Q37). Which dialogs and controls take them,
 * and that they are those of ColorUtils.adjustColorForContrast, is checked by DialogWidgetColorsDeviceTest.
 *
 * zh-CN: 没有指定颜色的对话框控件的颜色 (docs/multi-column/ROADMAP.md P13): 跟随主题色, 在背景上看不清时调亮或调暗 (T100, T101, Q36, Q37).
 * 哪些对话框与控件采用这些颜色, 以及它们与 ColorUtils.adjustColorForContrast 相同, 由 DialogWidgetColorsDeviceTest 核对.
 */
class DialogWidgetColorsTest {

    @Test
    fun colorsThatStandOutStayExact() {
        for (color in listOf(NAVAJO_WHITE, GREEN, WHITE)) {
            if (ActionColorContrast.contrast(color, DARK_DIALOG) >= 3.0) assertEquals(hex(color), color, ControlColorContrast.readable(color, DARK_DIALOG))
        }
        assertEquals(NAVAJO_WHITE, ControlColorContrast.readable(NAVAJO_WHITE, DARK_DIALOG))
        assertEquals(BLUE_GREY, ControlColorContrast.readable(BLUE_GREY, WHITE))
    }

    @Test
    fun theLightnessChangesAsLittleAsNeeded() {
        assertEquals("the default theme color on a light dialog", hex(0xffd68000.toInt()), hex(ControlColorContrast.readable(NAVAJO_WHITE, WHITE)))
        assertEquals("a dark theme color on a dark dialog", hex(0xff7592a1.toInt()), hex(ControlColorContrast.readable(BLUE_GREY, DARK_DIALOG)))
        assertEquals("a color just below the minimum", hex(0xff49a84d.toInt()), hex(ControlColorContrast.readable(GREEN, WHITE)))
        assertEquals("gray has no hue", hex(0xff949494.toInt()), hex(ControlColorContrast.readable(0xffcccccc.toInt(), WHITE)))
    }

    @Test
    fun theDefaultThemeColorOfTheExamplesWouldNotStandOutWithoutTheChange() {
        assertTrue(ActionColorContrast.contrast(NAVAJO_WHITE, WHITE) < 1.5)
        assertTrue(ActionColorContrast.contrast(BLUE_GREY, DARK_DIALOG) < 1.5)
    }

    @Test
    fun everyColorStandsOutFromBothBackgroundsAsAControl() = everyColor { color, background ->
        val control = ControlColorContrast.readable(color, background)
        assertContrast("control", color, background, control, 3.0)
        assertEquals("opaque", 0xff, control ushr 24)
    }

    @Test
    fun theUncheckedStateOfAChoiceStandsOutAndIsThePalerOne() = everyColor { color, background ->
        val checked = ActionColorContrast.contrast(ControlColorContrast.readable(color, background), background)
        val unchecked = ActionColorContrast.over(ControlColorContrast.unchecked(color, background), background)
        assertContrast("unchecked", color, background, unchecked, 3.0)
        val shown = ActionColorContrast.contrast(unchecked, background)
        assertTrue("${hex(color)} on ${hex(background)}: checked $checked, unchecked $shown", shown <= checked + 0.2)
    }

    @Test
    fun thePlayedPartOfASliderStandsOutAndIsNotTheStrongerOne() = everyColor { color, background ->
        val thumb = ActionColorContrast.contrast(ControlColorContrast.readable(color, background), background)
        val progress = ControlColorContrast.progress(color, background)
        assertContrast("progress", color, background, progress, 3.0)
        assertEquals("opaque", 0xff, progress ushr 24)
        val shown = ActionColorContrast.contrast(progress, background)
        assertTrue("${hex(color)} on ${hex(background)}: thumb $thumb, progress $shown", shown <= thumb + 0.2)
    }

    @Test
    fun theThumbOfASwitchStandsOutAsItIsDrawn() {
        everyColor { color, background -> assertContrast("thumb", color, background, ControlColorContrast.shaded(ControlColorContrast.thumb(color, background)), 3.0) }
        assertEquals("the control color where it is enough", ControlColorContrast.readable(NAVAJO_WHITE, WHITE), ControlColorContrast.thumb(NAVAJO_WHITE, WHITE))
        assertEquals(hex(0xff7b97a5.toInt()), hex(ControlColorContrast.thumb(BLUE_GREY, DARK_DIALOG)))
        assertEquals(hex(0xffe58900.toInt()), hex(ControlColorContrast.shaded(0xffea8c00.toInt())))
    }

    @Test
    fun everyColorIsReadableAsALink() = everyColor { color, background ->
        assertContrast("link", color, background, ActionColorContrast.readable(color, background), 4.5)
    }

    @Test
    fun aMinimumOfTextsIsMetAsWell() = everyColor { color, background ->
        assertContrast("label", color, background, ControlColorContrast.readable(color, background, ActionColorContrast.MINIMUM_CONTRAST), 4.5)
    }

    @Test
    fun theAlphaReplacesTheOneOfTheColor() {
        assertEquals(hex(0x99ffdead.toInt()), hex(ControlColorContrast.withAlpha(NAVAJO_WHITE, 0.6)))
        assertTrue(ControlColorContrast.isOpaque(NAVAJO_WHITE))
        assertTrue(!ControlColorContrast.isOpaque(0x99ffdead.toInt()))
    }

    /** A coarse grid over all colors, on the backgrounds of light and dark dialogs. zh-CN: 全部颜色的粗网格, 浅色与深色对话框背景. */
    private fun everyColor(check: (color: Int, background: Int) -> Unit) {
        val levels = 0..255 step 17
        for (background in listOf(WHITE, DARK_DIALOG)) for (red in levels) for (green in levels) for (blue in levels) {
            check((0xff shl 24) or (red shl 16) or (green shl 8) or blue, background)
        }
    }

    private fun assertContrast(what: String, color: Int, background: Int, result: Int, minimum: Double) {
        val contrast = ActionColorContrast.contrast(result, background)
        assertTrue("$what of ${hex(color)} on ${hex(background)}: ${hex(result)} has $contrast", contrast >= minimum)
    }

    private fun hex(color: Int) = Integer.toHexString(color)

    private companion object {
        private val WHITE = 0xffffffff.toInt()
        private val DARK_DIALOG = 0xff424242.toInt()
        private val NAVAJO_WHITE = 0xffffdead.toInt()
        private val BLUE_GREY = 0xff263238.toInt()
        private val GREEN = 0xff4caf50.toInt()
    }
}
