package org.autojs.autojs.theme.widget

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import androidx.core.view.TintableBackgroundView
import com.google.android.material.textfield.TextInputLayout
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorHelper
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.ThemeColorMutable

/**
 * Created by SuperMonster003 on May 6, 2025.
 */
class ThemeColorTextInputLayout : TextInputLayout, ThemeColorMutable {

    constructor(context: Context) : super(context) {
        init()
    }

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        init()
    }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr) {
        init()
    }

    private fun init() {
        ThemeColorManager.add(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ThemeColorHelper.onAttachedToWindow(this)
    }

    override fun onGlobalLayout() {
        super.onGlobalLayout()

        val editText = editText ?: return
        ThemeColorHelper.setThemeColorPrimary(editText, true)
        tintUnderlineForError()
    }

    override fun setThemeColor(color: ThemeColor) {
        ThemeColorHelper.setColorPrimary(this, color.colorPrimary, true)
        tintUnderlineForError()
    }

    override fun setError(errorText: CharSequence?) {
        super.setError(errorText)
        updateUnderline()
    }

    override fun setErrorEnabled(enabled: Boolean) {
        super.setErrorEnabled(enabled)
        updateUnderline()
    }

    /** Called by the constructor of TextInputLayout too, before the edit text is added. zh-CN: TextInputLayout 的构造函数也会调用, 此时还没有输入框. */
    private fun updateUnderline() {
        val editText = editText ?: return
        ThemeColorHelper.setThemeColorPrimary(editText, true)
        tintUnderlineForError()
    }

    /**
     * TextInputLayout shows an error by a color filter on the background of the edit text, but the theme tint list set
     * on every layout and theme color change (AppCompat tints with a color filter as well) replaced it, so the underline
     * stayed in the theme color (3-Paper PDF Q360). While an error shows, the tint list itself takes the error color in
     * every state, as the filter does; once the error is cleared, [updateUnderline] restores the theme tint list.
     * zh-CN: TextInputLayout 用输入框背景的颜色滤镜显示错误, 但每次布局与主题色变化时设置的主题色着色列表 (AppCompat 同样用颜色滤镜着色) 会替换它,
     * 下划线因此保持主题色 (3-Paper PDF Q360). 显示错误期间, 着色列表本身在所有状态下都取错误色, 与滤镜一致; 错误清除后由 [updateUnderline]
     * 恢复主题色着色列表.
     */
    private fun tintUnderlineForError() {
        val editText = editText ?: return
        if (!isErrorEnabled || error.isNullOrEmpty()) return
        val tint = ColorStateList.valueOf(errorCurrentTextColors)
        when (editText) {
            is TintableBackgroundView -> editText.supportBackgroundTintList = tint
            else -> editText.backgroundTintList = tint
        }
    }

}
