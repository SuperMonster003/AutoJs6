package org.autojs.autojs.theme.dialog

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.widget.Button
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.DefaultActionColorProvider
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.internal.MDButton
import org.autojs.autojs.core.ui.dialog.BlockedMaterialDialog
import org.autojs.autojs.core.ui.dialog.JsDialogBuilder
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs6.R
import android.app.AlertDialog as FrameworkAlertDialog
import androidx.appcompat.app.AlertDialog as AppCompatAlertDialog
import com.afollestad.materialdialogs.util.DialogUtils as MaterialDialogUtils

/**
 * The color of the dialog buttons which were given none (docs/multi-column/ROADMAP.md P12): the theme color, made
 * readable on the background of the dialog. "Cancel" as the negative one of several buttons keeps the blue accent color,
 * and so do the dialogs of scripts (`dialogs.*`). A color in the code (including `dialog_button_default`) always wins.
 *
 * zh-CN: 没有指定颜色的对话框按钮的颜色 (docs/multi-column/ROADMAP.md P12): 跟随主题色, 并在对话框背景上保证可读. 多个按钮中位于
 * Negative 位置的 "取消" 保持蓝色强调色, 脚本的对话框 (`dialogs.*`) 也是. 代码里指定了的颜色 (包括 `dialog_button_default`) 始终优先.
 */
object DialogActionColors : DefaultActionColorProvider {

    /** Larger than the insets and the corners of a dialog background, in pixels. */
    private const val SAMPLE_SIZE = 1024

    private val CANCEL_TEXTS = intArrayOf(R.string.dialog_button_cancel, R.string.text_cancel, android.R.string.cancel)

    fun install() = MaterialDialog.setDefaultActionColorProvider(this)

    override fun getDefaultActionColor(builder: MaterialDialog.Builder, which: DialogAction, text: CharSequence?, buttonCount: Int): ColorStateList? = when {
        isOfScript(builder) -> null
        !followsThemeColor(which, buttonCount, isCancel(builder.context, text)) -> null
        else -> themeColors(builder.context)
    }

    /** Whether the dialog belongs to a script (`dialogs.*`). zh-CN: 对话框是否属于脚本 (`dialogs.*`). */
    internal fun isOfScript(builder: MaterialDialog.Builder): Boolean = builder is JsDialogBuilder || builder is BlockedMaterialDialog.Builder

    /** Whether the button of a dialog that shows [buttonCount] buttons takes the theme color if it was given no color. */
    fun followsThemeColor(which: DialogAction, buttonCount: Int, isCancel: Boolean): Boolean =
        !(which == DialogAction.NEGATIVE && isCancel && buttonCount > 1)

    /**
     * Applies the same rule to a shown alert dialog of AppCompat or of the framework, which have no default of their own.
     * zh-CN: 对已显示的 AppCompat 或框架的 AlertDialog 应用同一规则 (它们没有可设的默认值).
     */
    @JvmStatic
    fun applyTo(dialog: Dialog) {
        val buttons = listOf(
            DialogAction.POSITIVE to dialog.button(DialogInterface.BUTTON_POSITIVE),
            DialogAction.NEGATIVE to dialog.button(DialogInterface.BUTTON_NEGATIVE),
            DialogAction.NEUTRAL to dialog.button(DialogInterface.BUTTON_NEUTRAL),
        ).mapNotNull { (which, button) -> button?.takeIf { it.isVisible && it.text.isNotEmpty() }?.let { which to it } }
        val background = backgroundOf(dialog)
        for ((which, button) in buttons) {
            if (followsThemeColor(which, buttons.size, isCancel(dialog.context, button.text))) {
                button.setTextColor(MDButton.readableTextColors(themeColors(dialog.context), background))
            }
        }
    }

    private fun Dialog.button(which: Int): Button? = when (this) {
        is AppCompatAlertDialog -> getButton(which)
        is FrameworkAlertDialog -> getButton(which)
        else -> null
    }

    /** What the dialog draws behind its buttons, which the theme alone does not tell (tints, night modes of the app). */
    internal fun backgroundOf(dialog: Dialog): Int = dialog.window?.decorView?.background?.let(::centerOf)?.takeIf { Color.alpha(it) == 0xff }
        ?: MaterialDialogUtils.resolveColor(dialog.context, android.R.attr.colorBackgroundFloating)

    private fun centerOf(drawable: Drawable): Int {
        val bounds = drawable.copyBounds()
        val pixel = createBitmap(1, 1)
        drawable.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
        drawable.draw(Canvas(pixel).apply { translate(-SAMPLE_SIZE / 2f, -SAMPLE_SIZE / 2f) })
        drawable.bounds = bounds
        return pixel[0, 0]
    }

    private fun themeColors(context: Context): ColorStateList =
        MaterialDialogUtils.getActionTextStateList(context, ThemeColorManager.colorPrimary)

    private fun isCancel(context: Context, text: CharSequence?): Boolean =
        isCancel(text, CANCEL_TEXTS.map { context.getString(it) })

    /** Whether a button shows one of [cancelTexts] (what "Cancel" is in the language of its dialog). */
    internal fun isCancel(text: CharSequence?, cancelTexts: List<String>): Boolean {
        val shown = text?.toString()?.trim().orEmpty()
        return shown.isNotEmpty() && cancelTexts.any { it.equals(shown, ignoreCase = true) }
    }
}
