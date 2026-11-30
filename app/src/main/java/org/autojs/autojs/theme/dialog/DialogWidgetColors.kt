package org.autojs.autojs.theme.dialog

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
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
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R

/**
 * The color of the controls of dialogs which were given none (docs/multi-column/ROADMAP.md P13): check boxes, choices,
 * inputs, progress bars and links take the theme color, changed as little as needed to stand out from the background of
 * the dialog ([ControlColorContrast], 3:1; links as the text they are, 4.5:1). The dialogs of scripts (`dialogs.*`) keep
 * the blue accent color, and a color in the code always wins; the buttons have rules of their own ([DialogActionColors]).
 *
 * The controls that color themselves by the theme color (`ThemeColorHelper`: the `ThemeColor*` widgets and others), which
 * custom contents share with the pages, look up the background of the dialog around them ([backgroundAround], P14.2) and
 * follow the same rules in it; on a page, in the dialogs of scripts and in those of the editor, nothing is found and
 * their colors are those of the page.
 *
 * zh-CN: 没有指定颜色的对话框控件的颜色 (docs/multi-column/ROADMAP.md P13): 复选框, 单选, 输入框, 进度条与链接跟随主题色, 并按需做最小的
 * 修改, 使其在对话框背景上看得清 ([ControlColorContrast], 3:1; 链接是文字, 4.5:1). 脚本的对话框 (`dialogs.*`) 保持蓝色强调色, 代码里
 * 指定了的颜色始终优先; 按钮有自己的规则 ([DialogActionColors]).
 *
 * 自定义内容与页面共用的, 自行按主题色着色的控件 (`ThemeColorHelper`: 各 `ThemeColor*` 控件等) 会查找所在对话框的背景
 * ([backgroundAround], P14.2), 在对话框里遵守同样的规则; 在页面里, 脚本的对话框里与编辑器的对话框里查不到背景, 颜色与页面相同.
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

    /** [color] as a control on [background] shows it. zh-CN: [color] 在 [background] 上作为控件显示的颜色. */
    @JvmStatic
    @JvmOverloads
    @ColorInt
    fun controlColor(@ColorInt background: Int, @ColorInt color: Int = ThemeColorManager.colorPrimary): Int =
        // A translucent dialog has no single known backdrop against which to calculate contrast.
        // zh-CN: 半透明的对话框没有确定的背景可供计算对比度.
        if (ControlColorContrast.isOpaque(background)) ControlColorContrast.readable(color, background) else color

    /**
     * [color] as a text on [background] shows it, e.g. a floating label, a heading or an action in the content.
     * zh-CN: [color] 在 [background] 上作为文字显示的颜色, 例如内容里的浮动标签, 标题或操作.
     */
    @ColorInt
    fun textColor(@ColorInt background: Int, @ColorInt color: Int = ThemeColorManager.colorPrimary): Int =
        if (ControlColorContrast.isOpaque(background)) ControlColorContrast.readable(color, background, ActionColorContrast.MINIMUM_CONTRAST) else color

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
    @JvmStatic
    @JvmOverloads
    fun choiceColors(@ColorInt background: Int, @ColorInt color: Int = ThemeColorManager.colorPrimary): ColorStateList {
        val unchecked = if (ControlColorContrast.isOpaque(background)) ControlColorContrast.unchecked(color, background) else color
        return ColorStateList(CHOICE_STATES, intArrayOf(controlColor(background, color), unchecked))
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
        tintLayout(layout, background, ThemeColorManager.colorPrimary)
        layout.editText?.let { tint(it, background) }
    }

    /** The label and the cursor of [layout], without its input. zh-CN: [layout] 的标签与光标, 不含输入框. */
    @JvmStatic
    fun tintLayout(layout: TextInputLayout, @ColorInt background: Int, @ColorInt color: Int) {
        layout.hintTextColor = ColorStateList.valueOf(textColor(background, color))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) layout.cursorColor = ColorStateList.valueOf(controlColor(background, color))
    }

    // Texts and icons of custom contents that show the theme color (P14.2, Q50) keep the color they have on a page, changed
    // only where it does not stand out from the dialog.
    // zh-CN: 自定义内容里显示主题色的文字与图标 (P14.2, Q50) 沿用在页面上的颜色, 只在对话框背景上看不清时才改.

    /** For texts: the theme color, which has [pageContrast] on the pages. zh-CN: 用于文字: 主题色, 它在页面上的对比度为 [pageContrast]. */
    @JvmStatic
    @ColorInt
    fun textColorIn(context: Context, pageContrast: Double): Int = textColor(backgroundOf(context), pageColor(context, pageContrast))

    /** For icons: the theme color, which has [pageContrast] on the pages. zh-CN: 用于图标: 主题色, 它在页面上的对比度为 [pageContrast]. */
    @JvmStatic
    @ColorInt
    fun iconColorIn(context: Context, pageContrast: Double): Int = controlColor(backgroundOf(context), pageColor(context, pageContrast))

    private fun pageColor(context: Context, contrast: Double) =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, contrast)

    // The controls that color themselves (P14.2). / 自行着色的控件 (P14.2).

    override fun onDialogBackground(builder: MaterialDialog.Builder, root: View, @ColorInt background: Int) {
        if (!DialogActionColors.isOfScript(builder)) markContent(root, background)
    }

    /**
     * Lets the controls in [root], the content of a dialog, find its [background]; for a dialog that is no [MaterialDialog].
     * zh-CN: 使对话框内容 [root] 里的控件能查到其背景 [background]; 用于不是 [MaterialDialog] 的对话框.
     */
    fun markContent(root: View, @ColorInt background: Int = backgroundOf(root.context)) =
        root.setTag(R.id.dialog_content_background, background.takeIf(ControlColorContrast::isOpaque))

    /**
     * The background of the dialog whose content [view] is in, null on a page and wherever the colors of a page apply.
     * zh-CN: [view] 所在对话框的背景; 在页面里以及沿用页面颜色之处为 null.
     */
    @JvmStatic
    fun backgroundAround(view: View): Int? =
        generateSequence(view) { it.parent as? View }.firstNotNullOfOrNull { it.getTag(R.id.dialog_content_background) as? Int }

    /** The thumb of a switch on [background], [unchecked] being a gray. zh-CN: [background] 上开关滑块的颜色, [unchecked] 为灰色. */
    @JvmStatic
    fun switchThumbColors(@ColorInt background: Int, @ColorInt checked: Int, @ColorInt unchecked: Int): ColorStateList =
        ColorStateList(CHOICE_STATES, intArrayOf(ControlColorContrast.thumb(checked, background), ControlColorContrast.thumb(unchecked, background)))

    /** The background of a dialog built with [context]. zh-CN: 用 [context] 构建的对话框的背景. */
    @ColorInt
    private fun backgroundOf(context: Context): Int = MaterialDialog.getDefaultBackgroundColor(context)
}
