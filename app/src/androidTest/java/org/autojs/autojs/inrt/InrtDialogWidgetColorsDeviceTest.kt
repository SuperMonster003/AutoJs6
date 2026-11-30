package org.autojs.autojs.inrt

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.text.style.URLSpan
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.RadioButton
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.graphics.createBitmap
import androidx.core.widget.CompoundButtonCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.internal.ActionColorContrast
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * The dialog controls without a color follow the theme color of a packaged app as they do in AutoJs6
 * (docs/multi-column/ROADMAP.md P13), on the theme of its splash page and on that of its other pages. The app flavor
 * checks the rest of the rule in DialogWidgetColorsDeviceTest.
 *
 * zh-CN: 打包应用中没有指定颜色的对话框控件与 AutoJs6 一样跟随主题色 (docs/multi-column/ROADMAP.md P13), 在启动页与其他页面的主题上核对.
 * 规则的其余部分由 app 风味的 DialogWidgetColorsDeviceTest 核对.
 */
@RunWith(AndroidJUnit4::class)
class InrtDialogWidgetColorsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun theThemeColorIsTheOneOfThePackagedApp() {
        if (instrumentation.targetContext.packageName.endsWith(".inrt")) assertEquals(hex(0xff263238.toInt()), hex(ThemeColorManager.colorPrimary))
    }

    @Test
    fun controlsFollowTheThemeColor() = eachContext { label, context ->
        val text = SpannableString("A text with a link").apply { setSpan(URLSpan("https://example.invalid"), 14, 18, 0) }
        val prompt = show(MaterialDialog.Builder(context).content(text).checkBoxPrompt("Prompt", true, null))
        use(prompt) {
            assertEquals("$label prompt", hex(control(prompt)), hex(checked(box(prompt))))
            assertEquals("$label link", hex(ActionColorContrast.readable(ThemeColorManager.colorPrimary, background(prompt))), hex(onMain { prompt.contentView!!.linkTextColors.defaultColor }))
        }
        // The items of a list need the attributes of an AppCompat theme, which the splash page has not.
        // zh-CN: 列表项需要 AppCompat 主题的属性, 启动页的主题没有.
        if (label != SPLASH) {
            val choice = show(MaterialDialog.Builder(context).items("First", "Second").itemsCallbackSingleChoice(0) { _, _, _, _ -> true })
            use(choice) {
                assertEquals("$label choice", hex(control(choice)), hex(checked(awaitMain { descendants(choice.view).filterIsInstance<RadioButton>().firstOrNull() })))
            }
        }
        val input = show(MaterialDialog.Builder(context).input("Hint", "Text", true) { _, _ -> })
        use(input) {
            val tint = onMain { (input.inputEditText as AppCompatEditText).supportBackgroundTintList!! }
            assertEquals("$label input", hex(control(input)), hex(tint.getColorForState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused), 0)))
        }
        val progress = show(MaterialDialog.Builder(context).title("Progress").progress(false, 100))
        use(progress) {
            onMain { progress.setProgress(60) }
            assertTrue("$label progress", awaitMain { onDrawn(progress.progressBar, control(progress)) })
        }
    }

    @Test
    fun colorsOfTheCodeStayAndThoseOfTheThemeStandOut() = eachContext { label, context ->
        val own = 0xff8bc34a.toInt()
        val given = show(MaterialDialog.Builder(context).content("Given").checkBoxPrompt("Prompt", true, null).widgetColor(own))
        use(given) { assertEquals(label, hex(own), hex(checked(box(given)))) }
        val themed = show(MaterialDialog.Builder(context).content("Themed").checkBoxPrompt("Prompt", true, null).widgetThemeColor())
        use(themed) { assertEquals(label, hex(control(themed)), hex(checked(box(themed)))) }
    }

    private fun eachContext(block: (String, Context) -> Unit) = ActivityScenario.launch(InrtSplashThemeProbeActivity::class.java).use { scenario ->
        val activity = AtomicReference<Activity>()
        scenario.onActivity { activity.set(it) }
        block(SPLASH, activity.get())
        for (night in listOf(false, true)) {
            val configuration = Configuration(activity.get().resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            block(if (night) "night" else "day", ContextThemeWrapper(activity.get(), R.style.AppTheme).apply { applyOverrideConfiguration(configuration) })
        }
    }

    private fun control(dialog: MaterialDialog): Int = ColorUtils.adjustColorForContrast(background(dialog), ThemeColorManager.colorPrimary, 3.0).also {
        assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(it, background(dialog)) >= 2.995)
    }

    private fun box(dialog: MaterialDialog): CheckBox = onMain { dialog.view.findViewById(com.afollestad.materialdialogs.R.id.md_promptCheckbox) }

    private fun checked(button: CompoundButton): Int = onMain {
        CompoundButtonCompat.getButtonTintList(button)!!.getColorForState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked), 0)
    }

    private fun background(dialog: MaterialDialog): Int = onMain {
        dialog.window!!.decorView.background.let { (it as? GradientDrawable) ?: (it as InsetDrawable).drawable as GradientDrawable }.color!!.defaultColor
    }

    private fun onDrawn(view: View, color: Int): Boolean? {
        if (view.width == 0 || view.height == 0) return null
        val bitmap = createBitmap(view.width, view.height)
        view.draw(Canvas(bitmap))
        val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        return pixels.any { pixel ->
            Color.alpha(pixel) > 250 && listOf(Color::red, Color::green, Color::blue).all { abs(it(pixel) - it(color)) <= 4 }
        }.takeIf { it }
    }

    private fun descendants(root: View): List<View> = listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { descendants(root.getChildAt(it)) } else emptyList()

    private fun show(builder: MaterialDialog.Builder): MaterialDialog = onMain { builder.show() }

    private fun use(dialog: MaterialDialog, block: () -> Unit) = try {
        block()
    } finally {
        onMain { dialog.dismiss() }
    }

    private fun <T : Any> awaitMain(condition: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (true) {
            onMain(condition)?.let { return it }
            check(SystemClock.uptimeMillis() < deadline) { "timeout" }
            SystemClock.sleep(50)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val result = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }

    private fun hex(color: Int): String = Integer.toHexString(color)

    private companion object {
        const val SPLASH = "splash"
    }
}
