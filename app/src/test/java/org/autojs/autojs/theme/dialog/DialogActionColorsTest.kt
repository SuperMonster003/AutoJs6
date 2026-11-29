package org.autojs.autojs.theme.dialog

import com.afollestad.materialdialogs.DialogAction.NEGATIVE
import com.afollestad.materialdialogs.DialogAction.NEUTRAL
import com.afollestad.materialdialogs.DialogAction.POSITIVE
import com.afollestad.materialdialogs.internal.ActionColorContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The color of the dialog buttons that were given none (docs/multi-column/ROADMAP.md P12): the theme color, except for
 * "Cancel" as the negative one of several buttons (Q26 - Q28), and readable on the background of the dialog (Q29). That
 * a color in the code wins, that the rule follows what the buttons show, and that the dialogs of scripts keep the accent
 * color, is checked by DialogActionColorsDeviceTest.
 *
 * zh-CN: 没有指定颜色的对话框按钮的颜色 (docs/multi-column/ROADMAP.md P12): 跟随主题色, 例外是多个按钮中位于 Negative 位置的 "取消"
 * (Q26 - Q28), 且在对话框背景上可读 (Q29). 代码指定的颜色优先, 规则跟随按钮实际显示的内容, 脚本的对话框保持强调色, 由
 * DialogActionColorsDeviceTest 核对.
 */
class DialogActionColorsTest {

    @Test
    fun theOnlyButtonFollowsTheThemeColor() {
        for (which in listOf(POSITIVE, NEGATIVE, NEUTRAL)) {
            assertTrue(DialogActionColors.followsThemeColor(which, buttonCount = 1, isCancel = false))
            assertTrue("a lone Cancel follows as well (Q28)", DialogActionColors.followsThemeColor(which, buttonCount = 1, isCancel = true))
        }
    }

    @Test
    fun onlyCancelAsTheNegativeOneOfSeveralButtonsKeepsTheAccentColor() {
        for (count in 2..3) {
            assertFalse(DialogActionColors.followsThemeColor(NEGATIVE, count, isCancel = true))
            assertTrue("Close, Back and the like follow (Q27)", DialogActionColors.followsThemeColor(NEGATIVE, count, isCancel = false))
            for (which in listOf(POSITIVE, NEUTRAL)) {
                assertTrue(DialogActionColors.followsThemeColor(which, count, isCancel = false))
                assertTrue("Cancel elsewhere than on the negative button follows", DialogActionColors.followsThemeColor(which, count, isCancel = true))
            }
        }
    }

    @Test
    fun cancelIsRecognizedByItsTextInTheLanguageOfTheDialog() {
        val zh = listOf("取消", "取消", "取消")
        assertTrue(DialogActionColors.isCancel("取消", zh))
        assertTrue("surrounding spaces do not matter", DialogActionColors.isCancel(" 取消 ", zh))
        assertFalse(DialogActionColors.isCancel("取消下载", zh))
        assertFalse(DialogActionColors.isCancel("关闭", zh))
        val en = listOf("Cancel", "Cancel", "CANCEL")
        assertTrue("the case does not matter", DialogActionColors.isCancel("cancel", en))
        assertFalse(DialogActionColors.isCancel("Close", en))
        assertFalse(DialogActionColors.isCancel("", en))
        assertFalse(DialogActionColors.isCancel(null, en))
    }

    @Test
    fun readableColorsStayExact() {
        assertEquals(0xff263238.toInt(), ActionColorContrast.readable(0xff263238.toInt(), WHITE))
        assertEquals(0xffffdead.toInt(), ActionColorContrast.readable(0xffffdead.toInt(), DARK_SURFACE))
        assertEquals(BLACK, ActionColorContrast.readable(BLACK, WHITE))
        assertEquals(WHITE, ActionColorContrast.readable(WHITE, DARK_SURFACE))
    }

    @Test
    fun otherColorsAreBlendedUntilTheyAreReadable() {
        // The values the maintainer saw in Q29. / 维护者在 Q29 中看到的值.
        assertEquals(0xff86745b.toInt(), ActionColorContrast.readable(0xffffdead.toInt(), WHITE))
        assertEquals(0xffaaafb1.toInt(), ActionColorContrast.readable(0xff263238.toInt(), DARK_SURFACE))
        assertEquals(0xff767676.toInt(), ActionColorContrast.readable(WHITE, WHITE))
        assertEquals(0xff027eb6.toInt(), ActionColorContrast.readable(0xff03a9f4.toInt(), WHITE))
    }

    @Test
    fun everyThemeColorIsReadableOnEveryBackgroundAndNoFurtherFromItThanNeeded() {
        val colors = listOf(WHITE, BLACK, 0xffffdead.toInt(), 0xff263238.toInt(), 0xff009688.toInt(), 0xffffeb3b.toInt(), 0xff3f51b5.toInt(), 0xff808080.toInt())
        for (background in listOf(WHITE, 0xfffafafa.toInt(), DARK_SURFACE, 0xff303030.toInt(), BLACK, 0xff808080.toInt(), 0xffffdead.toInt())) {
            for (color in colors) {
                val label = "${Integer.toHexString(color)} on ${Integer.toHexString(background)}"
                val shown = ActionColorContrast.readable(color, background)
                val ratio = ActionColorContrast.contrast(shown, background)
                assertTrue("$label: $ratio", ratio >= ActionColorContrast.MINIMUM_CONTRAST)
                if (ActionColorContrast.contrast(color, background) < ActionColorContrast.MINIMUM_CONTRAST) {
                    assertTrue("$label overshoots: $ratio", ratio < ActionColorContrast.MINIMUM_CONTRAST + 0.15)
                } else {
                    assertEquals(label, color, shown)
                }
            }
        }
    }

    @Test
    fun translucentColorsAreMeasuredAsTheyLookOnTheBackground() {
        assertEquals(21.0, ActionColorContrast.contrast(BLACK, WHITE), 0.01)
        assertEquals(1.0, ActionColorContrast.contrast(0x00000000, WHITE), 0.01)
        val shown = ActionColorContrast.readable(0x40000000, WHITE)
        assertTrue(ActionColorContrast.contrast(shown, WHITE) >= ActionColorContrast.MINIMUM_CONTRAST)
    }

    private companion object {
        const val WHITE = -0x1
        const val BLACK = -0x1000000

        /** The dialog background of the night mode (colorBackgroundFloating). zh-CN: 夜间模式的对话框背景. */
        const val DARK_SURFACE = -0xbdbdbe
    }
}
