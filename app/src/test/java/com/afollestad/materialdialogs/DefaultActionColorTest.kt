package com.afollestad.materialdialogs

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which buttons of a dialog take the default color (docs/multi-column/ROADMAP.md P12): those that were given none in the
 * code, whatever the other buttons were given. Which color that is, is the matter of DialogActionColorsTest.
 *
 * zh-CN: 对话框的哪些按钮取默认颜色 (docs/multi-column/ROADMAP.md P12): 代码没有指定颜色的那些, 与其他按钮是否指定无关.
 * 默认颜色是什么由 DialogActionColorsTest 核对.
 */
class DefaultActionColorTest {

    @Test
    fun aColorInTheCodeAlwaysWins() {
        for (positive in booleans) for (neutral in booleans) for (negative in booleans) {
            val explicit = mapOf(DialogAction.POSITIVE to positive, DialogAction.NEUTRAL to neutral, DialogAction.NEGATIVE to negative)
            for (action in DialogAction.values()) {
                assertEquals(
                    "$action of $explicit",
                    !explicit.getValue(action),
                    DialogInit.takesDefaultColor(action, positive, neutral, negative),
                )
            }
        }
    }

    private companion object {
        val booleans = listOf(false, true)
    }
}
