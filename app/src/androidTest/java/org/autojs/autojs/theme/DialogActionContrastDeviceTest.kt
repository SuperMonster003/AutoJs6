package org.autojs.autojs.theme

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.Theme
import org.autojs.autojs.theme.dialog.ThemeColorMaterialDialogBuilder
import org.autojs.autojs.ui.edit.theme.EditorMaterialDialogThemeDelegate
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogActionContrastDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun resourceButtonsAreReadableEvenWhenDialogThemeAndNightResourcesDisagree() = onMain {
        val resources = intArrayOf(
            R.color.dialog_button_default, R.color.dialog_button_attraction,
            R.color.dialog_button_hint, R.color.dialog_button_caution, R.color.dialog_button_warn,
            R.color.dialog_button_advanced_settings, R.color.dialog_button_manager,
            R.color.dialog_button_reset, R.color.dialog_button_not_recommended,
            R.color.dialog_button_finish, R.color.dialog_button_success,
            R.color.dialog_button_error, R.color.dialog_button_failure, R.color.dialog_button_unavailable,
        )
        for (night in listOf(false, true)) {
            val context = context(night)
            for (theme in Theme.entries) {
                for (resource in resources) {
                    val builder = buttons(MaterialDialog.Builder(context).theme(theme))
                        .positiveColorRes(resource).negativeColorRes(resource).neutralColorRes(resource)
                    withDialog(builder) { dialog ->
                        val background = background(dialog)
                        val original = context.getColor(resource)
                        for (action in DialogAction.entries) {
                            val button = dialog.getActionButton(action)
                            assertReadable(button.currentTextColor, background, "night=$night theme=$theme resource=$resource action=$action")
                            if (ColorUtils.calculateContrast(original, background) >= 4.5) {
                                assertEquals("Already readable colors stay exact", original, button.currentTextColor)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun defaultAttributeAndThemeColorsUseTheFinalCustomBackground() = onMain {
        val context = context(false)
        for (background in intArrayOf(Color.WHITE, Color.BLACK, 0xff424242.toInt(), 0xff808080.toInt())) {
            val themeBuilder = ThemeColorMaterialDialogBuilder(context)
            themeBuilder.setThemeColor(ThemeColor(background))
            for (builder in listOf(
                MaterialDialog.Builder(context),
                MaterialDialog.Builder(context)
                    .positiveColorAttr(android.R.attr.colorAccent)
                    .negativeColorAttr(android.R.attr.colorAccent)
                    .neutralColorAttr(android.R.attr.colorAccent),
                themeBuilder,
            )) {
                withDialog(buttons(builder).backgroundColor(background)) { dialog ->
                    for (action in DialogAction.entries) {
                        assertReadable(dialog.getActionButton(action).currentTextColor, background)
                    }
                }
            }
        }
    }

    @Test
    fun dynamicColorsKeepPressedAndDisabledStates() = onMain {
        val context = context(false)
        val background = 0xff424242.toInt()
        withDialog(buttons(MaterialDialog.Builder(context)).backgroundColor(background)
            .positiveColorRes(R.color.dialog_button_attraction)) { dialog ->
            val button = dialog.getActionButton(DialogAction.POSITIVE)
            val disabled = 0x55443322
            val pressed = 0xff224422.toInt()
            val normal = 0xff443344.toInt()
            val colors = ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                intArrayOf(disabled, pressed, normal),
            )
            button.setTextColor(colors)
            assertReadable(button.currentTextColor, background)
            button.isPressed = true
            assertReadable(button.currentTextColor, background)
            assertTrue("Pressed color must come from its own selector entry", button.currentTextColor != button.textColors.defaultColor)
            button.isEnabled = false
            assertEquals("Disabled styling stays exact", disabled, button.currentTextColor)
            button.isPressed = false
            button.isEnabled = true
            button.setTextColor(context.getColor(R.color.dialog_button_finish))
            assertReadable(button.currentTextColor, background, "Color replaced after construction")
            button.setContrastBackground(Color.WHITE)
            assertReadable(button.currentTextColor, Color.WHITE, "Surface replaced after construction")
            button.setContrastBackground(Color.TRANSPARENT)
            assertEquals("Unknown translucent surfaces retain the source color", context.getColor(R.color.dialog_button_finish), button.currentTextColor)
        }
    }

    @Test
    fun explicitScriptColorsAndSelectorsStayExact() = onMain {
        val context = context(false)
        val explicit = 0xff424242.toInt()
        val selector = ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
            intArrayOf(0x22444444, 0xff333333.toInt(), explicit),
        )
        withDialog(buttons(MaterialDialog.Builder(context)).backgroundColor(explicit)
            .positiveColorRes(R.color.dialog_button_attraction).positiveColor(explicit)
            .negativeColor(selector).neutralColor(explicit)) { dialog ->
            for (action in DialogAction.entries) assertEquals(explicit, dialog.getActionButton(action).currentTextColor)
            val button = dialog.getActionButton(DialogAction.NEGATIVE)
            button.isPressed = true
            assertEquals(0xff333333.toInt(), button.currentTextColor)
            button.isEnabled = false
            assertEquals(0x22444444, button.currentTextColor)
        }
    }

    @Test
    fun editorPaletteAlsoKeepsSemanticActionsReadable() = onMain {
        val context = context(false)
        val delegate = EditorMaterialDialogThemeDelegate()
        for ((background, foreground) in listOf(0xff424242.toInt() to Color.WHITE, Color.WHITE to Color.BLACK)) {
            delegate.updatePalette(background, foreground)
            val builder = buttons(MaterialDialog.Builder(context))
                .positiveColorRes(R.color.dialog_button_attraction)
                .negativeColorRes(R.color.dialog_button_default)
                .neutralColorRes(R.color.dialog_button_hint)
            delegate.onPrepareBuilder(builder)
            withDialog(builder) { dialog ->
                for (action in DialogAction.entries) assertReadable(dialog.getActionButton(action).currentTextColor, background)
            }
        }
    }

    private fun context(night: Boolean): Context {
        val base = instrumentation.targetContext
        val configuration = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return ContextThemeWrapper(base.createConfigurationContext(configuration), R.style.AppTheme)
    }

    private fun buttons(builder: MaterialDialog.Builder) = builder
        .positiveText("Positive").negativeText("Negative").neutralText("Neutral")

    private fun background(dialog: MaterialDialog) =
        (dialog.window!!.decorView.background as GradientDrawable).color!!.defaultColor

    private fun assertReadable(foreground: Int, background: Int, message: String = "") {
        val ratio = ColorUtils.calculateContrast(foreground, background)
        assertTrue("$message: ${Integer.toHexString(foreground)} on ${Integer.toHexString(background)} = $ratio", ratio >= 4.5)
    }

    private fun withDialog(builder: MaterialDialog.Builder, block: (MaterialDialog) -> Unit) {
        val dialog = builder.build()
        try { block(dialog) } finally { dialog.dismiss() }
    }

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)
}
