package org.autojs.autojs.theme.widget

import android.app.Dialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.TintableBackgroundView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.textfield.TextInputEditText
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import com.afollestad.materialdialogs.util.DialogUtils as MaterialDialogUtils

/**
 * The underline of a [ThemeColorTextInputLayout] takes the error color while an error shows and the theme color again
 * once it is cleared, in any form (3-Paper PDF Q360 (a)): two fields in a dialog of a light and of a dark context, the
 * steps are unfocused, focused, error (focused, after a new layout, after a theme color change, unfocused), error
 * cleared (unfocused, focused, after a new layout, after a theme color change) and error disabled. Each step checks the
 * tint list of the edit text for its current state and the pixels of its background drawn as it is (the color filter
 * of TextInputLayout included): every visible pixel has the expected color, none keeps the color of an earlier step.
 * All problems are collected and reported together.
 *
 * zh-CN: [ThemeColorTextInputLayout] 的下划线在显示错误期间为错误色, 错误清除后恢复主题色, 与具体表单无关 (3-Paper PDF Q360 (a)): 在浅色
 * 与深色上下文的对话框中放两个输入框, 依次为未聚焦, 聚焦, 错误 (聚焦, 重新布局后, 换主题色后, 未聚焦), 清除错误 (未聚焦, 聚焦, 重新布局后,
 * 换主题色后) 与关闭错误. 每一步检查输入框当前状态的着色列表, 并按当前状态绘制它的背景 (含 TextInputLayout 的颜色滤镜) 检查像素: 可见像素
 * 都是预期颜色, 没有残留上一步的颜色. 所有问题收集后一并报告.
 */
@RunWith(AndroidJUnit4::class)
class ThemeColorTextInputLayoutErrorDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val defaultColor = ThemeColorManager.defaultThemeColor.colorPrimary
    private val problems = mutableListOf<String>()
    private var resumedActivity: MainActivity? = null
    private val activity: MainActivity
        get() = checkNotNull(resumedActivity) { "MainActivity is not resumed" }
    private lateinit var saved: ThemeColor

    @Before
    fun setUp() {
        instrumentation.setInTouchMode(true)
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
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync {
            ThemeColorManager.setThemeColor(saved)
            resumedActivity?.finish()
        }
    }

    @Test
    fun theUnderlineTakesTheErrorColorOnlyWhileAnErrorShows() {
        checkFields(night = false)
        checkFields(night = true)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun checkFields(night: Boolean) {
        val mode = if (night) "dark" else "light"
        instrumentation.runOnMainSync { ThemeColorManager.setThemeColor(defaultColor) }
        lateinit var dialog: Dialog
        lateinit var field: ThemeColorTextInputLayout
        lateinit var other: ThemeColorTextInputLayout
        instrumentation.runOnMainSync {
            val themed = ContextThemeWrapper(activity, R.style.AppTheme).apply {
                applyOverrideConfiguration(Configuration().apply { uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO })
            }
            field = field(themed, "Field")
            other = field(themed, "Other")
            val column = LinearLayout(themed).apply {
                orientation = LinearLayout.VERTICAL
                val padding = (24 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
                setBackgroundColor(themed.getColor(R.color.window_background))
                addView(field, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(other, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            dialog = Dialog(themed).apply {
                setContentView(column)
                show()
            }
        }
        try {
            // A dialog may focus its first field when it shows. zh-CN: 对话框显示时可能让第一个输入框获得焦点.
            onMain { checkNotNull(other.editText).requestFocus() }
            expectTheme("$mode unfocused", field, focused = false)

            onMain { checkNotNull(field.editText).requestFocus() }
            expectTheme("$mode focused", field, focused = true)

            onMain { field.error = "Wrong" }
            expectError("$mode error (focused)", field, focused = true)
            onMain { field.requestLayout() }
            expectError("$mode error after a new layout", field, focused = true)
            onMain { ThemeColorManager.setThemeColor(BLUE) }
            expectError("$mode error after a theme color change", field, focused = true)
            onMain { checkNotNull(other.editText).requestFocus() }
            expectError("$mode error (unfocused)", field, focused = false)

            onMain { field.error = null }
            expectTheme("$mode error cleared (unfocused)", field, focused = false)
            onMain { checkNotNull(field.editText).requestFocus() }
            expectTheme("$mode error cleared (focused)", field, focused = true)
            onMain { field.requestLayout() }
            expectTheme("$mode error cleared, after a new layout", field, focused = true)
            onMain { ThemeColorManager.setThemeColor(defaultColor) }
            expectTheme("$mode error cleared, after a theme color change", field, focused = true)

            onMain { field.error = "Wrong" }
            expectError("$mode second error", field, focused = true)
            onMain { field.isErrorEnabled = false }
            expectTheme("$mode error disabled", field, focused = true)
        } finally {
            instrumentation.runOnMainSync { dialog.dismiss() }
            settle()
        }
    }

    private fun field(themed: ContextThemeWrapper, hint: String) = ThemeColorTextInputLayout(themed).apply {
        this.hint = hint
        addView(TextInputEditText(themed).apply { setText(hint.lowercase()) }, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun expectTheme(where: String, layout: ThemeColorTextInputLayout, focused: Boolean) {
        settle()
        lateinit var expected: Pair<Int, Int>
        instrumentation.runOnMainSync {
            val background = layout.context.getColor(R.color.window_background)
            val underline = if (focused) {
                ColorUtils.adjustColorForContrast(background, ThemeColorManager.colorPrimary, UNDERLINE_CONTRAST)
            } else {
                MaterialDialogUtils.resolveColor(layout.context, android.R.attr.colorControlNormal)
            }
            expected = underline to layout.currentErrorColor()
        }
        expect(where, layout, focused, expected = expected.first, stale = expected.second)
    }

    private fun expectError(where: String, layout: ThemeColorTextInputLayout, focused: Boolean) {
        settle()
        var error = 0
        var theme = 0
        instrumentation.runOnMainSync {
            if (layout.error.isNullOrEmpty()) problems += "$where: no error shown"
            error = layout.errorCurrentTextColors
            theme = ColorUtils.adjustColorForContrast(layout.context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, UNDERLINE_CONTRAST)
        }
        expect(where, layout, focused, expected = error, stale = theme)
    }

    /**
     * The tint list gives [expected] for the current state of the edit text, and its background drawn as it is has
     * enough visible pixels, all of the color of [expected] and none of [stale].
     * zh-CN: 着色列表在输入框当前状态下给出 [expected], 按当前状态绘制的背景有足够的可见像素, 全部是 [expected] 的颜色, 没有 [stale] 的颜色.
     */
    private fun expect(where: String, layout: ThemeColorTextInputLayout, focused: Boolean, expected: Int, stale: Int) {
        instrumentation.runOnMainSync {
            val edit = checkNotNull(layout.editText)
            if (edit.isFocused != focused) problems += "$where: the edit text is ${if (edit.isFocused) "" else "not "}focused"
            val tint = (edit as TintableBackgroundView).supportBackgroundTintList?.getColorForState(edit.drawableState, 0)
            if (tint != expected) problems += "$where: tint ${hex(tint)} instead of ${hex(expected)}"

            val drawable = checkNotNull(edit.background) { "$where: no background" }
            val bitmap = Bitmap.createBitmap(edit.width, edit.height, Bitmap.Config.ARGB_8888)
            val bounds = Rect(drawable.bounds)
            try {
                drawable.setBounds(0, 0, edit.width, edit.height)
                drawable.draw(Canvas(bitmap))
                var matching = 0
                var staleCount = 0
                val others = mutableSetOf<Int>()
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        val pixel = bitmap.getPixel(x, y)
                        if (Color.alpha(pixel) < MIN_ALPHA) continue
                        when {
                            near(pixel, expected) -> matching++
                            near(pixel, stale) -> staleCount++
                            else -> others += pixel or 0xFF000000.toInt()
                        }
                    }
                }
                if (matching < MIN_PIXELS) problems += "$where: $matching underline pixels of ${hex(expected)}"
                if (staleCount > 0) problems += "$where: $staleCount underline pixels keep ${hex(stale)}"
                if (others.isNotEmpty()) problems += "$where: underline pixels of other colors ${others.take(4).joinToString { hex(it) }}"
            } finally {
                drawable.bounds = bounds
                bitmap.recycle()
            }
        }
    }

    /** The error color of this layout, the one a stale error tint would show. zh-CN: 本输入框的错误色, 即残留的错误着色会显示的颜色. */
    private fun ThemeColorTextInputLayout.currentErrorColor(): Int {
        val probe = ThemeColorTextInputLayout(context).apply {
            addView(TextInputEditText(context))
            error = "x"
        }
        return probe.errorCurrentTextColors
    }

    private fun near(pixel: Int, color: Int) = maxOf(
        abs(Color.red(pixel) - Color.red(color)),
        abs(Color.green(pixel) - Color.green(color)),
        abs(Color.blue(pixel) - Color.blue(color)),
    ) <= PIXEL_TOLERANCE

    private fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun settle() {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(SETTLE_MS)
        instrumentation.waitForIdleSync()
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

    private fun hex(color: Int?) = color?.let { String.format("#%08X", it) } ?: "none"

    private companion object {
        const val BLUE = 0xFF1E88E5.toInt()
        const val UNDERLINE_CONTRAST = 2.3
        const val SETTLE_MS = 300L
        const val MIN_ALPHA = 0x40
        const val MIN_PIXELS = 40
        const val PIXEL_TOLERANCE = 12
    }
}
