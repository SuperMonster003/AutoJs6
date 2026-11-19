package org.autojs.autojs.ui.edit.debug

import androidx.annotation.ColorInt
import org.autojs.autojs.ui.edit.theme.EditorChromePalette
import org.autojs.autojs.ui.settings.EditorSettingsPreferencePalette

/**
 * The button color of the dialogs of the debug panel (3-Probe Debugger ROADMAP P8.5, E4, T289): the one of the editor settings
 * dialog, made from the colors of the editor theme ([EditorSettingsPreferencePalette.categoryAndButton]). Buttons that remove
 * something keep the warning color, which the editor dialog theme fits to the background.
 * zh-CN: 调试面板对话框的按钮颜色 (3-Probe Debugger ROADMAP P8.5, E4, T289): 与编辑器设置对话框相同, 由编辑器主题的颜色生成
 * ([EditorSettingsPreferencePalette.categoryAndButton]). 移除类按钮保留警示色, 由编辑器对话框主题按背景调整.
 */
object EditorDebugDialogColors {

    @JvmStatic
    @ColorInt
    fun button(): Int {
        val colors = EditorChromePalette.current()
        return EditorSettingsPreferencePalette.generate(colors.background, colors.foreground).categoryAndButton
    }

}
