@file:JvmName("ThemeColorDateTimePickers")

package org.autojs.autojs.theme

import android.content.Context
import androidx.annotation.ColorInt
import com.wdullaer.materialdatetimepicker.date.DatePickerDialog
import com.wdullaer.materialdatetimepicker.time.TimePickerDialog
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R

/**
 * The theme color of the date and time pickers of the timed task settings. They were overloads of [ThemeColorHelper] in the
 * main source set; the picker library (Material Date Time Picker) is an app flavor dependency since inrt-slim P6.17
 * (docs/inrt-slim/ROADMAP.md D45), so they live with the only page that uses them.
 *
 * zh-CN: 定时任务设置页日期与时间选择器的主题色. 原为 main 源集中 [ThemeColorHelper] 的重载; 选择器库 (Material Date Time Picker) 自 inrt-slim
 * P6.17 起只由 app 风味依赖 (docs/inrt-slim/ROADMAP.md D45), 所以随唯一使用它们的页面放在 app 源集.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */

private const val PICKER_MINIMUM_CONTRAST = 2.3

fun TimePickerDialog.setThemeColorPrimary(context: Context, contrastMatters: Boolean) {
    setThemeColorPrimary(context, ThemeColorManager.colorPrimary, contrastMatters)
}

fun TimePickerDialog.setThemeColorPrimary(context: Context, @ColorInt color: Int, contrastMatters: Boolean) {
    setAccentColor(pickerAccentColor(context, color, contrastMatters))
}

fun DatePickerDialog.setThemeColorPrimary(context: Context, contrastMatters: Boolean) {
    setThemeColorPrimary(context, ThemeColorManager.colorPrimary, contrastMatters)
}

fun DatePickerDialog.setThemeColorPrimary(context: Context, @ColorInt color: Int, contrastMatters: Boolean) {
    setAccentColor(pickerAccentColor(context, color, contrastMatters))
}

@ColorInt
private fun pickerAccentColor(context: Context, @ColorInt color: Int, contrastMatters: Boolean): Int = when {
    contrastMatters -> ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), color, PICKER_MINIMUM_CONTRAST)
    else -> color
}
