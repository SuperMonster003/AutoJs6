package org.autojs.autojs.theme.dialog

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ProgressBar
import androidx.annotation.ColorInt
import com.afollestad.materialdialogs.DefaultWidgetColorProvider
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.WidgetColorFactory
import com.afollestad.materialdialogs.internal.ActionColorContrast
import com.afollestad.materialdialogs.internal.MDTintHelper
import com.google.android.material.textfield.TextInputLayout
import org.autojs.autojs.theme.ThemeColorManager

/**
 * The color of the controls of dialogs which were given none (docs/multi-column/ROADMAP.md P13): check boxes, choices,
 * inputs, progress bars and links take the theme color, changed as little as needed to stand out from the background of
 * the dialog ([ControlColorContrast], 3:1; links as the text they are, 4.5:1). The dialogs of scripts (`dialogs.*`) keep
 * the blue accent color, and a color in the code always wins; the buttons have rules of their own ([DialogActionColors]).
 *
 * zh-CN: 没有指定颜色的对话框控件的颜色 (docs/multi-column/ROADMAP.md P13): 复选框, 单选, 输入框, 进度条与链接跟随主题色, 并按需做最小的
 * 修改, 使其在对话框背景上看得清 ([ControlColorContrast], 3:1; 链接是文字, 4.5:1). 脚本的对话框 (`dialogs.*`) 保持蓝色强调色, 代码里
 * 指定了的颜色始终优先; 按钮有自己的规则 ([DialogActionColors]).
 */
object DialogWidgetColors : DefaultWidgetColorProvider {

    private val CHOICE_STATES = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked))

    /** [choiceColors] for a dialog that is yet to be built. zh-CN: 供尚未构建的对话框使用的 [choiceColors]. */
    @JvmField
    val CHOICE_COLORS = WidgetColorFactory(::choiceColors)

    fun install() = MaterialDialog.setDefaultWidgetColorProvider(this)

    override fun getDefaultWidgetColor(builder: MaterialDialog.Builder, @ColorInt background: Int): Int? =
        if (DialogActionColors.isOfScript(builder)) null else controlColor(background)

    override fun getDefaultLinkColor(builder: MaterialDialog.Builder, @ColorInt background: Int): Int? =
        if (DialogActionColors.isOfScript(builder)) null else linkColor(background)

    /** The theme color as a control on [background] shows it. zh-CN: 主题色在 [background] 上作为控件显示的颜色. */
    @ColorInt
    fun controlColor(@ColorInt background: Int): Int = ThemeColorManager.colorPrimary.let {
        // A translucent dialog has no single known backdrop against which to calculate contrast.
        // zh-CN: 半透明的对话框没有确定的背景可供计算对比度.
        if (ControlColorContrast.isOpaque(background)) ControlColorContrast.readable(it, background) else it
    }

    /** The theme color as a link on [background] shows it, as readable as the buttons. zh-CN: 主题色在 [background] 上作为链接显示的颜色. */
    @ColorInt
    fun linkColor(@ColorInt background: Int): Int = ThemeColorManager.colorPrimary.let {
        if (ControlColorContrast.isOpaque(background)) ActionColorContrast.readable(it, background) else it
    }

    /**
     * The theme color for check boxes and choices whose unchecked state shows it as well, in a paler tone
     * (`widgetThemeColor`, `choiceWidgetThemeColor`, Q37).
     *
     * zh-CN: 未选中状态也显示主题色 (淡一档) 的复选框与单选的颜色 (`widgetThemeColor`, `choiceWidgetThemeColor`, Q37).
     */
    fun choiceColors(@ColorInt background: Int): ColorStateList {
        val color = ThemeColorManager.colorPrimary
        val unchecked = if (ControlColorContrast.isOpaque(background)) ControlColorContrast.unchecked(color, background) else color
        return ColorStateList(CHOICE_STATES, intArrayOf(controlColor(background), unchecked))
    }

    /** [choiceColors] for the content of a dialog built with [context]. zh-CN: 用 [context] 构建的对话框的内容所用的 [choiceColors]. */
    fun choiceColors(context: Context): ColorStateList = choiceColors(backgroundOf(context))

    // The controls of custom contents, which take no color from the dialog (Q38). / 自定义内容里的控件, 不从对话框取色 (Q38).

    @JvmStatic
    @JvmOverloads
    fun tint(input: EditText, @ColorInt background: Int = backgroundOf(input.context)) {
        val color = controlColor(background)
        MDTintHelper.setTint(input, color)
        MDTintHelper.setCursorAndHandleTint(input, color)
        MDTintHelper.setSelectionTint(input, color)
    }

    @JvmStatic
    @JvmOverloads
    fun tint(checkBox: CheckBox, @ColorInt background: Int = backgroundOf(checkBox.context)) =
        MDTintHelper.setTint(checkBox, controlColor(background))

    @JvmStatic
    @JvmOverloads
    fun tint(progressBar: ProgressBar, @ColorInt background: Int = backgroundOf(progressBar.context)) =
        MDTintHelper.setTint(progressBar, controlColor(background))

    /**
     * The floating label is text, the rest is the input, whose cursor the layout tints itself.
     * zh-CN: 浮动标签是文字, 其余为输入框, 其光标由布局自己着色.
     */
    fun tint(layout: TextInputLayout, @ColorInt background: Int = backgroundOf(layout.context)) {
        val label = ThemeColorManager.colorPrimary.let {
            if (ControlColorContrast.isOpaque(background)) ControlColorContrast.readable(it, background, ActionColorContrast.MINIMUM_CONTRAST) else it
        }
        layout.hintTextColor = ColorStateList.valueOf(label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) layout.cursorColor = ColorStateList.valueOf(controlColor(background))
        layout.editText?.let { tint(it, background) }
    }

    @ColorInt
    private fun backgroundOf(context: Context): Int = MaterialDialog.getDefaultBackgroundColor(context)
}
