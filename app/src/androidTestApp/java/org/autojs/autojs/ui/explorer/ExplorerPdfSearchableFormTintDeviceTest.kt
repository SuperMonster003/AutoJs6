package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import androidx.core.view.TintableBackgroundView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.textfield.TextInputLayout
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.widget.ThemeColorTextInputLayout
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Protection
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogExplorerPdfSearchableBinding
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import com.afollestad.materialdialogs.util.DialogUtils as MaterialDialogUtils

/**
 * The fields of the file manager form "Make searchable PDF" follow the theme color (3-Paper PDF appendix D Q327 (a)),
 * for the default theme color and a blue one: the four fields are [ThemeColorTextInputLayout]; the floating label and
 * the underline of a focused field take the theme color adjusted for contrast as in the other host forms (checked on
 * the tint lists and on the pixels of the screen), an unfocused field keeps the control color, a long press selects
 * text in a focused field, the label, the underline and the message of a wrong password take the error color (the
 * underline since 3-Paper PDF Q360 (a), checked on the tint list and on the pixels), and typing clears the error and
 * gives the underline the theme color again without a trace of the error color. The form is the real one
 * ([ExplorerPdfSearchableUi], opened through its private
 * constructor without 3-Paper PDF or an OCR plugin: the password check then ends as UNKNOWN, so the test shows the
 * password field and the wrong password message with the methods the form uses itself). Light or dark follows the
 * system (`cmd uimode night no|yes` before the run). With the instrumentation argument `formTint.shots=true` each state
 * is saved as `<external files>/form-tint/<light|dark>-<color>-<state>.png` (states: unfocused, focused, selection,
 * error, cleared). All problems are collected and reported together, after every picture is taken.
 *
 * zh-CN: 文件管理器表单 "生成可搜索 PDF" 的输入框跟随主题色 (3-Paper PDF 附录 D Q327 (a)), 分别检查默认主题色与蓝色: 4 个输入框都是
 * [ThemeColorTextInputLayout]; 聚焦的输入框的浮动标签与下划线是按宿主其他表单的方式调整对比度后的主题色 (检查着色列表与屏幕像素), 未聚焦的
 * 输入框保持控件颜色, 长按能在聚焦的输入框中选中文字, 密码错误时标签, 下划线与提示文字为错误色 (下划线自 3-Paper PDF Q360 (a) 起, 检查着色
 * 列表与像素), 输入文字清除错误后下划线恢复主题色, 不残留错误色. 表单是真实的 ([ExplorerPdfSearchableUi], 不装 3-Paper PDF
 * 与 OCR 插件, 经私有构造函数打开: 此时密码检查的结果为 UNKNOWN, 测试用表单自己的方法显示密码框与密码错误提示). 明暗跟随系统 (运行前
 * `cmd uimode night no|yes`). 传入 instrumentation 参数 `formTint.shots=true` 时, 每种状态保存为
 * `<外部文件目录>/form-tint/<light|dark>-<颜色>-<状态>.png` (状态: unfocused, focused, selection, error, cleared). 所有问题收集后一并报告,
 * 截图全部完成后才判定失败.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerPdfSearchableFormTintDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val shots = InstrumentationRegistry.getArguments().getString("formTint.shots") == "true"
    private val problems = mutableListOf<String>()
    private var resumedActivity: MainActivity? = null
    private val activity: MainActivity
        get() = checkNotNull(resumedActivity) { "MainActivity is not resumed" }
    private lateinit var saved: ThemeColor
    private lateinit var directory: File

    @Before
    fun setUp() {
        instrumentation.setInTouchMode(true)
        // Wait for RESUMED as ExplorerRenameDialogMenuInstrumentationTest does. zh-CN: 与 ExplorerRenameDialogMenuInstrumentationTest 一样等待 RESUMED.
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        awaitMain {
            resumedActivity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()
            resumedActivity != null
        }
        instrumentation.runOnMainSync {
            val current = ThemeColorManager.currentThemeColor
            saved = ThemeColor(current.colorPrimary, current.colorPrimaryDark, current.colorAccent)
        }
        directory = File(context.cacheDir, "form-tint-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync {
            ThemeColorManager.setThemeColor(saved)
            resumedActivity?.finish()
        }
        directory.deleteRecursively()
    }

    @Test
    fun theFieldsFollowTheThemeColor() {
        val mode = if (ViewUtils.isNightModeYes(activity)) "dark" else "light"
        listOf("default" to ThemeColorManager.defaultThemeColor.colorPrimary, "blue" to BLUE).forEach { (name, color) ->
            instrumentation.runOnMainSync { ThemeColorManager.setThemeColor(color) }
            checkForm("$mode-$name")
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun checkForm(prefix: String) {
        val source = File(directory, "scan.pdf").apply { writeText("%PDF-1.7\n") }
        lateinit var ui: ExplorerPdfSearchableUi
        lateinit var form: MaterialDialog
        lateinit var binding: DialogExplorerPdfSearchableBinding
        instrumentation.runOnMainSync {
            ui = ExplorerPdfSearchableUi::class.java
                .getDeclaredConstructor(Context::class.java, File::class.java, List::class.java)
                .apply { isAccessible = true }
                .newInstance(activity, source, listOf(ENGINE))
            call(ui, "showForm")
            form = ExplorerPdfSearchableUi::class.java.getDeclaredField("form").apply { isAccessible = true }.get(ui) as MaterialDialog
            binding = DialogExplorerPdfSearchableBinding.bind(checkNotNull(form.customView) { "the form has no custom view" })
            call(ui, "showPassword", binding, Protection.OPEN_PASSWORD)
            call(ui, "setAdvancedShown", binding, true)
        }
        try {
            val fields = listOf(
                "password" to binding.pdfSearchablePasswordLayout,
                "name" to binding.pdfSearchableNameLayout,
                "pages" to binding.pdfSearchablePagesLayout,
                "dpi" to binding.pdfSearchableDpiLayout,
            )

            instrumentation.runOnMainSync { form.currentFocus?.clearFocus() }
            SystemClock.sleep(SETTLE_MS)
            instrumentation.runOnMainSync { fields.forEach { (name, layout) -> checkTintLists("$prefix $name", layout) } }
            shoot("$prefix-unfocused", form)

            instrumentation.runOnMainSync {
                binding.pdfSearchablePassword.requestFocus()
                binding.pdfSearchablePassword.setText(SAMPLE_PASSWORD)
                binding.pdfSearchablePassword.setSelection(SAMPLE_PASSWORD.length)
            }
            // Short enough for the caret, which shows for 500 ms after a change. zh-CN: 足够短, 光标在改动后显示 500 ms.
            SystemClock.sleep(CARET_MS)
            shoot("$prefix-focused", form) { bitmap ->
                val layout = binding.pdfSearchablePasswordLayout
                val (label, underline) = focusedColors(layout)
                checkPixels("$prefix focused password", bitmap, layout, label = label, underline = underline)
            }

            if (!selectByLongPress(binding.pdfSearchableName)) problems += "$prefix: a long press on the output name selected nothing"
            shoot("$prefix-selection", form) { bitmap ->
                val layout = binding.pdfSearchableNameLayout
                val (label, underline) = focusedColors(layout)
                checkPixels("$prefix selected name", bitmap, layout, label = label, underline = underline)
            }

            instrumentation.runOnMainSync { call(ui, "passwordError", binding, R.string.text_explorer_pdf_searchable_password_wrong) }
            SystemClock.sleep(SETTLE_MS)
            instrumentation.runOnMainSync {
                if (!binding.pdfSearchablePassword.isFocused) problems += "$prefix: the wrong password did not focus the password field"
                checkError("$prefix password", binding.pdfSearchablePasswordLayout)
            }
            // The label, the underline and the message take the error color, the underline no trace of the theme color (Q360 (a)).
            // zh-CN: 标签, 下划线与提示文字为错误色, 下划线没有主题色的像素 (Q360 (a)).
            shoot("$prefix-error", form) { bitmap ->
                val layout = binding.pdfSearchablePasswordLayout
                val error = layout.errorCurrentTextColors
                checkPixels("$prefix wrong password", bitmap, layout, label = error, underline = error, message = error, staleUnderline = focusedColors(layout).second)
            }

            // Typing clears the error (as the form does); the underline is in the theme color again, with no error color left.
            // zh-CN: 输入文字清除错误 (表单自己的行为); 下划线恢复主题色, 不残留错误色.
            var errorColor = 0
            instrumentation.runOnMainSync {
                errorColor = binding.pdfSearchablePasswordLayout.errorCurrentTextColors
                binding.pdfSearchablePassword.append("x")
            }
            SystemClock.sleep(SETTLE_MS)
            instrumentation.runOnMainSync {
                val layout = binding.pdfSearchablePasswordLayout
                if (!layout.error.isNullOrEmpty()) problems += "$prefix: typing did not clear the wrong password message"
                checkTintLists("$prefix cleared password", layout)
            }
            shoot("$prefix-cleared", form) { bitmap ->
                val layout = binding.pdfSearchablePasswordLayout
                val (label, underline) = focusedColors(layout)
                checkPixels("$prefix cleared password", bitmap, layout, label = label, underline = underline, staleUnderline = errorColor)
            }
        } finally {
            instrumentation.runOnMainSync { form.dismiss() }
            SystemClock.sleep(SETTLE_MS)
        }
    }

    /**
     * The colors of a theme-colored field in a dialog (as in DialogWidgetColors, docs/multi-column/ROADMAP.md P14.2): the label,
     * a text, at 4.5, the underline at 3.
     *
     * zh-CN: 对话框里主题色输入框的颜色 (同 DialogWidgetColors, docs/multi-column/ROADMAP.md P14.2): 标签是文字, 4.5, 下划线 3.
     */
    private fun focusedColors(layout: TextInputLayout): Pair<Int, Int> {
        val background = MaterialDialog.getDefaultBackgroundColor(layout.context)
        val color = ThemeColorManager.colorPrimary
        return ColorUtils.adjustColorForContrast(background, color, LABEL_CONTRAST) to ColorUtils.adjustColorForContrast(background, color, UNDERLINE_CONTRAST)
    }

    private fun checkTintLists(where: String, layout: TextInputLayout) {
        if (layout !is ThemeColorTextInputLayout) problems += "$where: ${layout.javaClass.name} instead of ThemeColorTextInputLayout"
        val (label, underline) = focusedColors(layout)
        val hint = layout.hintTextColor?.defaultColor
        if (hint != label) problems += "$where: focused label ${hex(hint)} instead of ${hex(label)}"
        val tint = (layout.editText as? TintableBackgroundView)?.supportBackgroundTintList
        val focused = tint?.getColorForState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused), 0)
        if (focused != underline) problems += "$where: focused underline ${hex(focused)} instead of ${hex(underline)}"
        val normal = MaterialDialogUtils.resolveColor(layout.context, android.R.attr.colorControlNormal)
        val unfocused = tint?.getColorForState(intArrayOf(android.R.attr.state_enabled), 0)
        if (unfocused != normal) problems += "$where: unfocused underline ${hex(unfocused)} instead of the control color ${hex(normal)}"
    }

    private fun checkError(where: String, layout: TextInputLayout) {
        if (layout.error.isNullOrEmpty()) problems += "$where: no error shown"
        val tint = (layout.editText as? TintableBackgroundView)?.supportBackgroundTintList
        val errorColor = layout.errorCurrentTextColors
        listOf(
            "focused" to intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused),
            "unfocused" to intArrayOf(android.R.attr.state_enabled),
        ).forEach { (state, states) ->
            val underline = tint?.getColorForState(states, 0)
            if (underline != errorColor) problems += "$where: $state underline ${hex(underline)} instead of the error color ${hex(errorColor)}"
        }
        // The error color of a plain field in the same window: theme coloring leaves it alone.
        // zh-CN: 同一窗口中普通输入框的错误色: 主题着色不改变它.
        val plain = TextInputLayout(layout.context).apply {
            addView(com.google.android.material.textfield.TextInputEditText(context))
            error = "x"
        }
        if (layout.errorCurrentTextColors != plain.errorCurrentTextColors) {
            problems += "$where: error text ${hex(layout.errorCurrentTextColors)} instead of the error color ${hex(plain.errorCurrentTextColors)}"
        }
    }

    /**
     * The label strip (above the edit text), the underline strip (bottom of the edit text) and the message strip (below
     * the edit text) have pixels of the given colors, and the underline strip next to none of [staleUnderline]; a null
     * color is not checked.
     * zh-CN: 标签区域 (输入框上方), 下划线区域 (输入框底部) 与提示区域 (输入框下方) 有给定颜色的像素, 下划线区域几乎没有 [staleUnderline] 的像素;
     * 颜色为 null 时不检查.
     */
    private fun checkPixels(where: String, bitmap: Bitmap, layout: TextInputLayout, label: Int, underline: Int? = null, message: Int? = null, staleUnderline: Int? = null) {
        val labelStrip = Rect()
        val underlineStrip = Rect()
        val messageStrip = Rect()
        instrumentation.runOnMainSync {
            val edit = checkNotNull(layout.editText)
            val outer = IntArray(2).also(layout::getLocationOnScreen)
            val inner = IntArray(2).also(edit::getLocationOnScreen)
            labelStrip.set(inner[0], outer[1], inner[0] + edit.width, inner[1] + dp(layout, 4))
            underlineStrip.set(inner[0], inner[1] + edit.height - dp(layout, 16), inner[0] + edit.width, inner[1] + edit.height)
            messageStrip.set(inner[0], inner[1] + edit.height, inner[0] + edit.width, outer[1] + layout.height)
        }
        fun expect(name: String, strip: Rect, color: Int?, minimum: Int) {
            color ?: return
            val pixels = count(bitmap, strip, color)
            if (pixels < minimum) problems += "$where: $pixels $name pixels of ${hex(color)} in $strip"
        }
        expect("label", labelStrip, label, MIN_TEXT_PIXELS)
        expect("underline", underlineStrip, underline, MIN_UNDERLINE_PIXELS)
        expect("message", messageStrip, message, MIN_TEXT_PIXELS)
        staleUnderline?.let { stale ->
            val pixels = count(bitmap, underlineStrip, stale)
            if (pixels > MAX_STALE_PIXELS) problems += "$where: $pixels underline pixels keep ${hex(stale)} in $underlineStrip"
        }
    }

    private fun count(bitmap: Bitmap, rect: Rect, color: Int): Int {
        var count = 0
        for (y in max(rect.top, 0) until minOf(rect.bottom, bitmap.height)) {
            for (x in max(rect.left, 0) until minOf(rect.right, bitmap.width)) {
                val pixel = bitmap.getPixel(x, y)
                val distance = maxOf(abs(Color.red(pixel) - Color.red(color)), abs(Color.green(pixel) - Color.green(color)), abs(Color.blue(pixel) - Color.blue(color)))
                if (distance <= PIXEL_TOLERANCE) count++
            }
        }
        return count
    }

    private fun shoot(name: String, form: MaterialDialog, check: (Bitmap) -> Unit = {}) {
        // A system dialog over the form (an emulator that just booted may show "System UI isn't responding") spoils the picture.
        // zh-CN: 表单上方的系统对话框 (刚启动的模拟器可能显示 "System UI isn't responding") 会让截图失效.
        var focused = false
        instrumentation.runOnMainSync { focused = form.window?.decorView?.hasWindowFocus() == true }
        if (!focused) problems += "$name: the form does not have the window focus (a system dialog over it?)"
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return run { problems += "$name: no screenshot" }
        try {
            check(bitmap)
            if (shots) {
                val output = File(context.getExternalFilesDir(null), "form-tint").apply { mkdirs() }
                File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Long-presses [view] until it has a selection, at most twice: the first smart selection of a process may take
     * longer than a fixed wait.
     * zh-CN: 长按 [view] 直到出现选区, 最多两次: 进程中第一次智能选择可能比固定等待更久.
     */
    private fun selectByLongPress(view: TextView): Boolean {
        repeat(2) {
            longPress(view)
            val deadline = SystemClock.elapsedRealtime() + SELECTION_WAIT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                var selected = false
                instrumentation.runOnMainSync { selected = view.hasSelection() }
                if (selected) {
                    // The handles fade in. zh-CN: 选择手柄会淡入.
                    SystemClock.sleep(SELECTION_MS)
                    return true
                }
                SystemClock.sleep(100)
            }
        }
        return false
    }

    private fun longPress(view: View) {
        val point = IntArray(2)
        instrumentation.runOnMainSync {
            view.getLocationOnScreen(point)
            point[0] += view.width / 4
            point[1] += view.height / 2
        }
        val down = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, point[0].toFloat(), point[1].toFloat(), 0))
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 400L)
        inject(MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point[0].toFloat(), point[1].toFloat(), 0))
    }

    private fun inject(event: MotionEvent) {
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            if (!instrumentation.uiAutomation.injectInputEvent(event, true)) problems += "the touch event ${MotionEvent.actionToString(event.action)} was not injected"
        } finally {
            event.recycle()
        }
    }

    private fun call(target: Any, name: String, vararg args: Any) {
        val method = target.javaClass.declaredMethods.single { it.name == name && it.parameterCount == args.size }
        method.isAccessible = true
        method.invoke(target, *args)
    }

    private fun awaitMain(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var ready = false
            instrumentation.runOnMainSync { ready = condition() }
            if (ready) return
            SystemClock.sleep(50)
        }
        throw AssertionError("Condition was not met in time")
    }

    private fun dp(view: View, value: Int) = (value * view.resources.displayMetrics.density).toInt()

    private fun hex(color: Int?) = color?.let { String.format("#%08X", it) } ?: "none"

    private companion object {
        const val BLUE = 0xFF1E88E5.toInt()
        const val ENGINE = "rapid-ocr"
        const val SAMPLE_PASSWORD = "not-the-password"
        const val LABEL_CONTRAST = 4.5
        const val UNDERLINE_CONTRAST = 3.0
        const val SETTLE_MS = 700L
        const val CARET_MS = 300L
        const val SELECTION_MS = 600L
        const val SELECTION_WAIT_MS = 4_000L
        const val PIXEL_TOLERANCE = 12
        const val MIN_TEXT_PIXELS = 8
        const val MIN_UNDERLINE_PIXELS = 40
        const val MAX_STALE_PIXELS = 4
    }
}
