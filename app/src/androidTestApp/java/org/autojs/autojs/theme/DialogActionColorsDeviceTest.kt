package org.autojs.autojs.theme

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.DialogInterface
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.PixelCopy
import android.view.View
import android.widget.Button
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.DialogAction.NEGATIVE
import com.afollestad.materialdialogs.DialogAction.NEUTRAL
import com.afollestad.materialdialogs.DialogAction.POSITIVE
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.internal.ActionColorContrast
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.core.ui.dialog.BlockedMaterialDialog
import org.autojs.autojs.core.ui.dialog.JsDialogBuilder
import org.autojs.autojs.engine.JavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.theme.app.ColorSelectBaseActivity
import org.autojs.autojs.theme.app.ColorSelectActivity
import org.autojs.autojs.theme.dialog.DialogActionColors
import org.autojs.autojs.ui.edit.theme.EditorMaterialDialogThemeDelegate
import org.autojs.autojs.ui.explorer.ExplorerColumnsDialog
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Dialog buttons without a color follow the theme color (docs/multi-column/ROADMAP.md P12, Q20, Q26 - Q32): the
 * "Multi-column" dialog (one button, "Close"), a dialog of several buttons whose negative one is "Cancel" (which keeps
 * the blue accent color), a dialog with semantic colors (unchanged), each with a light and a dark theme color in day and
 * night mode, plus the edge cases of the rule: text and visibility that change while the dialog is open, a color set on
 * the button itself, the implicit OK of an input, dialogs of scripts, the editor palette, alert dialogs and the palette
 * dialog. Screenshots: -e dialogActions.screenshots true (target app cache, dialog-action-screenshots).
 *
 * zh-CN: 没有指定颜色的对话框按钮跟随主题色 (docs/multi-column/ROADMAP.md P12, Q20, Q26 - Q32): "多栏显示" 对话框 (单按钮 "关闭"),
 * Negative 是 "取消" 的多按钮对话框 (保持蓝色强调色), 带语义色的对话框 (不变), 各在浅色与深色主题色, 日间与夜间模式下核对; 另有规则的
 * 边界情形: 对话框打开期间文字与可见性变化, 直接设在按钮上的颜色, 输入框隐含的 "确定", 脚本的对话框, 编辑器配色, AlertDialog 与调色盘.
 * 截图: -e dialogActions.screenshots true (目标应用缓存目录 dialog-action-screenshots).
 */
@RunWith(AndroidJUnit4::class)
class DialogActionColorsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val screenshots = InstrumentationRegistry.getArguments().getString("dialogActions.screenshots") == "true"
    private lateinit var savedThemeColor: ThemeColor
    private var contexts = 0

    private class Case(val color: Int, val night: Boolean) {
        override fun toString() = "${Integer.toHexString(color).drop(2)}-${if (night) "night" else "day"}"
    }

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
    }

    @After
    fun tearDown() = onMain { ThemeColorManager.setThemeColor(savedThemeColor) }

    // The dialogs of the acceptance criteria. / 验收标准中的对话框.

    @Test
    fun theCloseButtonOfTheMultiColumnDialogFollowsTheThemeColor() = eachCase { case, _, context ->
        val dialog = onMain { ExplorerColumnsDialog.show(context) {} }
        use(dialog) {
            assertEquals(1, onMain { dialog.numberOfActionButtons() })
            assertFollows(case, dialog, POSITIVE)
            capture(case, "columns", dialog)
        }
    }

    @Test
    fun cancelAsTheNegativeOfSeveralButtonsKeepsTheAccentColor() = eachCase { case, _, context ->
        val dialog = onMain {
            MaterialDialog.Builder(context).title("Several buttons").content("Positive, neutral and Cancel")
                .positiveText(R.string.dialog_button_continue).neutralText(R.string.text_settings).negativeText(R.string.dialog_button_cancel).show()
        }
        use(dialog) {
            assertFollows(case, dialog, POSITIVE)
            assertFollows(case, dialog, NEUTRAL)
            assertAccent(case, dialog, NEGATIVE)
            capture(case, "several", dialog)
        }
    }

    @Test
    fun colorsOfTheCodeStayExactlyAsTheyWere() = eachCase { case, _, context ->
        val dialog = onMain {
            MaterialDialog.Builder(context).title("Semantic colors").content("Delete, hint and default")
                .positiveText(R.string.text_delete).positiveColorRes(R.color.dialog_button_caution)
                .neutralText(R.string.text_settings).neutralColorRes(R.color.dialog_button_hint)
                .negativeText(R.string.dialog_button_dismiss).negativeColorRes(R.color.dialog_button_default).show()
        }
        use(dialog) {
            val background = background(dialog)
            for ((action, resource) in mapOf(POSITIVE to R.color.dialog_button_caution, NEUTRAL to R.color.dialog_button_hint, NEGATIVE to R.color.dialog_button_default)) {
                assertEquals("$case $action", ActionColorContrast.readable(context.getColor(resource), background), color(dialog, action))
            }
            capture(case, "semantic", dialog)
        }
    }

    // The edge cases of the rule. / 规则的边界情形.

    @Test
    fun singleButtonsOfEveryPositionFollow() = eachCase { case, _, context ->
        for ((action, text) in listOf(POSITIVE to R.string.dialog_button_dismiss, NEGATIVE to R.string.dialog_button_cancel, NEUTRAL to R.string.text_settings)) {
            val dialog = build(context) { text(action, context.getString(text)) }
            assertFollows(case, dialog, action)
        }
    }

    @Test
    fun theNegativeButtonThatIsNotCancelFollows() = eachCase { case, _, context ->
        val dialog = build(context) { positiveText(R.string.dialog_button_continue).negativeText(R.string.dialog_button_back) }
        assertFollows(case, dialog, NEGATIVE)
    }

    @Test
    fun cancelElsewhereThanOnTheNegativeButtonFollows() = eachCase { case, _, context ->
        val dialog = build(context) { positiveText(R.string.dialog_button_cancel).negativeText(R.string.dialog_button_back).neutralText(R.string.text_settings) }
        assertFollows(case, dialog, POSITIVE)
    }

    @Test
    fun cancelOfTheFrameworkAndOfOtherResourcesIsRecognized() = eachCase { case, _, context ->
        for (text in listOf(context.getString(R.string.text_cancel), context.getString(android.R.string.cancel))) {
            val dialog = build(context) { positiveText(R.string.dialog_button_continue).negativeText(text) }
            assertAccent("$case '$text'", dialog, NEGATIVE)
            assertFollows("$case '$text'", dialog, POSITIVE)
        }
    }

    @Test
    fun aButtonThatChangesWhileTheDialogIsOpenFollowsTheRuleAgain() = eachCase { case, _, context ->
        val dialog = build(context) { positiveText(R.string.dialog_button_continue).negativeText(R.string.dialog_button_cancel) }
        assertAccent(case, dialog, NEGATIVE)
        onMain { dialog.setActionButton(NEGATIVE, R.string.dialog_button_back) }
        assertFollows("$case renamed", dialog, NEGATIVE)
        onMain { dialog.setActionButton(NEGATIVE, R.string.dialog_button_cancel) }
        assertAccent("$case renamed back", dialog, NEGATIVE)
        onMain { dialog.setActionButton(POSITIVE, null) }
        assertFollows("$case the only button left", dialog, NEGATIVE)
        onMain { dialog.getActionButton(POSITIVE).visibility = View.VISIBLE }
        assertFollows("$case a visible button without a text does not count", dialog, NEGATIVE)
        onMain { dialog.getActionButton(POSITIVE).setText(R.string.dialog_button_continue) }
        assertAccent("$case two buttons again", dialog, NEGATIVE)
        onMain { dialog.getActionButton(POSITIVE).visibility = View.GONE }
        assertFollows("$case hidden button", dialog, NEGATIVE)
    }

    @Test
    fun aColorSetOnTheButtonItselfStays() = eachCase { case, _, context ->
        val dialog = build(context) { positiveText(R.string.dialog_button_continue).negativeText(R.string.dialog_button_back) }
        val own = 0xff009624.toInt()
        onMain { dialog.getActionButton(NEGATIVE).setTextColor(own) }
        onMain { dialog.setActionButton(NEGATIVE, R.string.dialog_button_cancel) }
        assertEquals("$case", ActionColorContrast.readable(own, background(dialog)), color(dialog, NEGATIVE))
        onMain { dialog.setActionButton(POSITIVE, null) }
        assertEquals("$case", ActionColorContrast.readable(own, background(dialog)), color(dialog, NEGATIVE))
    }

    @Test
    fun theImplicitOkOfAnInputCountsAsAButton() = eachCase { case, _, context ->
        val dialog = onMain {
            MaterialDialog.Builder(context).input("", "", true) { _, _ -> }.negativeText(R.string.dialog_button_cancel).build()
        }
        assertEquals(2, onMain { dialog.numberOfActionButtons() })
        assertFollows(case, dialog, POSITIVE)
        assertAccent(case, dialog, NEGATIVE)
    }

    @Test
    fun aDialogOpenedAfterTheThemeColorChangesFollowsTheNewColor() = onMainScenario { activity ->
        onMain { ThemeColorManager.setThemeColor(LIGHT) }
        val context = context(activity, false)
        val before = build(context) { positiveText(R.string.dialog_button_dismiss) }
        onMain { ThemeColorManager.setThemeColor(DARK) }
        val after = build(context) { positiveText(R.string.dialog_button_dismiss) }
        assertNotEquals(color(before, POSITIVE), color(after, POSITIVE))
        assertFollows("after the change", after, POSITIVE, DARK)
        assertFollows("the dialog opened before keeps its color", before, POSITIVE, LIGHT)
    }

    // Dialogs that the rule leaves alone. / 规则不改动的对话框.

    @Test
    fun dialogsOfScriptsKeepTheAccentColor() = withRuntime { runtime ->
        eachCase { case, _, context ->
            val blocked = onMain { BlockedMaterialDialog.Builder(context, runtime, null).apply { positiveText(R.string.dialog_button_dismiss) }.build() }
            assertAccent("$case blocked", blocked, POSITIVE)
            val js = onMain { JsDialogBuilder(context, runtime).apply { positiveText("OK"); negativeText("Back"); neutralText("More") }.build() }
            for (action in DialogAction.entries) assertAccent("$case JsDialogBuilder $action", js, action)
        }
    }

    @Test
    fun theEditorPaletteIsNotReplaced() = eachCase { case, _, context ->
        val delegate = EditorMaterialDialogThemeDelegate()
        onMain { delegate.updatePalette(0xff263238.toInt(), 0xffeeffff.toInt()) }
        val dialog = onMain {
            val builder = MaterialDialog.Builder(context).positiveText(R.string.dialog_button_dismiss)
            delegate.onPrepareBuilder(builder)
            builder.build()
        }
        assertEquals("$case", 0xffeeffff.toInt(), color(dialog, POSITIVE))
    }

    // Dialogs of other libraries. / 其他库的对话框.

    @Test
    fun alertDialogsOfTheHostFollowTheSameRule() = eachCase { case, activity, _ ->
        val creators = listOf<(Context) -> Dialog>(
            { AlertDialog.Builder(it).setMessage("Framework").setPositiveButton("OK", null).setNegativeButton(android.R.string.cancel, null).setNeutralButton("More", null).create() },
            { androidx.appcompat.app.AlertDialog.Builder(it).setMessage("AppCompat").setPositiveButton("OK", null).setNegativeButton(R.string.text_cancel, null).setNeutralButton("More", null).create() },
            { TimePickerDialog(it, null, 1, 2, true) },
        )
        creators.forEachIndexed { index, create ->
            // AppCompat dialogs change the resources of their context to the night mode of the app: one context each.
            // zh-CN: AppCompat 的对话框会把其上下文的资源改成应用的夜间模式, 所以每个对话框各用一个上下文.
            val dialog = onMain { create(context(activity, case.night)).also { it.show(); DialogActionColors.applyTo(it) } }
            use(dialog) {
                val positive = button(dialog, DialogInterface.BUTTON_POSITIVE)!!
                val negative = button(dialog, DialogInterface.BUTTON_NEGATIVE)!!
                val background = drawnBehind(dialog, positive)
                assertEquals("$case $index positive", ActionColorContrast.readable(case.color, background), positive.currentTextColor)
                assertNotEquals("$case $index cancel", ActionColorContrast.readable(case.color, background), negative.currentTextColor)
                button(dialog, DialogInterface.BUTTON_NEUTRAL)?.takeIf { it.visibility == View.VISIBLE && it.text.isNotEmpty() }?.let {
                    assertEquals("$case $index neutral", ActionColorContrast.readable(case.color, background), it.currentTextColor)
                }
                assertTrue("$case $index", ColorUtils.calculateContrast(positive.currentTextColor, background) >= ActionColorContrast.MINIMUM_CONTRAST)
                capture(case, "alert$index", dialog)
            }
        }
        val alone = onMain {
            androidx.appcompat.app.AlertDialog.Builder(context(activity, case.night)).setNegativeButton(R.string.text_cancel, null).create().also { it.show(); DialogActionColors.applyTo(it) }
        }
        use(alone) {
            val negative = button(alone, DialogInterface.BUTTON_NEGATIVE)!!
            assertEquals("$case alone", ActionColorContrast.readable(case.color, drawnBehind(alone, negative)), negative.currentTextColor)
        }
    }

    @Test
    fun theButtonsOfThePaletteDialogFollowTheThemeColor() = ActivityScenario.launch(ColorSelectActivity::class.java).use { scenario ->
        val activity = AtomicReference<ColorSelectBaseActivity>()
        scenario.onActivity { activity.set(it) }
        for (color in listOf(LIGHT, DARK)) {
            onMain { ThemeColorManager.setThemeColor(color) }
            onMain { ColorSelectBaseActivity::class.java.getDeclaredMethod("showColorPicker", Int::class.javaObjectType).apply { isAccessible = true }.invoke(activity.get(), color) }
            val dialog = awaitMain("the palette dialog should show") { palette(activity.get())?.takeIf { it.isShowing } }
            val positive = onMain { button(dialog, DialogInterface.BUTTON_POSITIVE)!! }
            assertEquals(Integer.toHexString(color), ActionColorContrast.readable(color, drawnBehind(dialog, positive)), positive.currentTextColor)
            onMain { dialog.dismiss() }
            awaitMain("the palette dialog should close") { true.takeIf { palette(activity.get()) == null } }
        }
    }

    private fun palette(activity: ColorSelectBaseActivity): Dialog? =
        (activity.supportFragmentManager.findFragmentByTag("ColorPickerTagForColorLibraries") as? androidx.fragment.app.DialogFragment)?.dialog

    // Helpers. / 工具.

    private fun eachCase(block: (Case, Activity, Context) -> Unit) = onMainScenario { activity ->
        for (night in listOf(false, true)) for (color in listOf(LIGHT, DARK)) {
            onMain { ThemeColorManager.setThemeColor(color) }
            val case = Case(color, night)
            Log.i(TAG, "case $case")
            block(case, activity, context(activity, night))
        }
    }

    private fun onMainScenario(block: (Activity) -> Unit) = ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
        val activity = AtomicReference<Activity>()
        scenario.onActivity { activity.set(it) }
        block(activity.get())
    }

    /** The theme of the app in the given night mode, on [activity] (dialogs need a window). zh-CN: 指定夜间模式的应用主题. */
    private fun context(activity: Activity, night: Boolean): Context {
        val configuration = Configuration(activity.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            // Resources of equal configurations are shared, so that a dialog that changes its own would change later ones.
            // zh-CN: 配置相同的资源是共享的, 否则改了自身资源的对话框会影响后面的.
            fontScale = 1f + ++contexts / 1000f
        }
        return object : ContextThemeWrapper(activity, R.style.AppTheme) {}.apply { applyOverrideConfiguration(configuration) }
    }

    private fun build(context: Context, configure: MaterialDialog.Builder.() -> Unit): MaterialDialog =
        onMain { MaterialDialog.Builder(context).apply(configure).build() }

    private fun MaterialDialog.Builder.text(action: DialogAction, text: CharSequence) = when (action) {
        POSITIVE -> positiveText(text)
        NEGATIVE -> negativeText(text)
        NEUTRAL -> neutralText(text)
    }

    /** Runs [block] with the runtime of a running script. zh-CN: 用一个正在运行的脚本的运行时执行 [block]. */
    private fun withRuntime(block: (ScriptRuntime) -> Unit) {
        val directory = File(target.cacheDir, "dialog-actions-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val ready = File(directory, "ready")
        val script = File(directory, "keep-alive.js")
        script.writeText("\"rhino\";\nfiles.write(${JSONObject.quote(ready.absolutePath)}, 'ready');\nsetInterval(function () {}, 1000);\n")
        var execution: ScriptExecution? = null
        try {
            execution = AutoJs.instance.scriptEngineService.execute(
                JavaScriptFileSource(script), object : SimpleScriptExecutionListener() {}, ExecutionConfig(workingDirectory = directory.absolutePath),
            )
            val deadline = SystemClock.uptimeMillis() + 60_000
            while (!ready.isFile && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
            assertTrue("the script should run", ready.isFile)
            block((execution!!.engine as JavaScriptEngine).runtime)
        } finally {
            execution?.engine?.let { if (!it.isDestroyed) it.forceStop() }
            directory.deleteRecursively()
        }
    }

    private fun assertFollows(case: Case, dialog: MaterialDialog, action: DialogAction) = assertFollows(case.toString(), dialog, action, case.color)

    private fun assertFollows(label: String, dialog: MaterialDialog, action: DialogAction, theme: Int = ThemeColorManager.colorPrimary) {
        val background = background(dialog)
        assertEquals("$label $action follows the theme color", ActionColorContrast.readable(theme, background), color(dialog, action))
        assertTrue("$label $action is readable", ColorUtils.calculateContrast(color(dialog, action), background) >= ActionColorContrast.MINIMUM_CONTRAST)
    }

    private fun assertAccent(case: Case, dialog: MaterialDialog, action: DialogAction) = assertAccent(case.toString(), dialog, action)

    private fun assertAccent(label: String, dialog: MaterialDialog, action: DialogAction) {
        val background = background(dialog)
        assertEquals("$label $action keeps the accent color", ActionColorContrast.readable(accent(dialog.builder.context), background), color(dialog, action))
    }

    private fun accent(context: Context) = com.afollestad.materialdialogs.util.DialogUtils.resolveColor(context, android.R.attr.colorAccent)

    private fun color(dialog: MaterialDialog, action: DialogAction) = onMain { dialog.getActionButton(action).currentTextColor }

    private fun background(dialog: MaterialDialog) = onMain { dialog.window!!.decorView.background.let { (it as? GradientDrawable) ?: (it as InsetDrawable).drawable as GradientDrawable }.color!!.defaultColor }

    private fun button(dialog: Dialog, which: Int): Button? = when (dialog) {
        is androidx.appcompat.app.AlertDialog -> dialog.getButton(which)
        is AlertDialog -> dialog.getButton(which)
        else -> null
    }

    private fun use(dialog: Dialog, block: () -> Unit) = try {
        block()
    } finally {
        onMain { dialog.dismiss() }
    }

    private fun <T : Any> awaitMain(message: String, condition: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (true) {
            onMain(condition)?.let { return it }
            check(SystemClock.uptimeMillis() < deadline) { message }
            SystemClock.sleep(50)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }

    /** The color the window of [dialog] shows in the corner of [view]. zh-CN: [dialog] 的窗口在 [view] 角落处显示的颜色. */
    private fun drawnBehind(dialog: Dialog, view: View): Int {
        val bitmap = copy(dialog)
        val location = onMain { IntArray(2).also(view::getLocationInWindow) }
        return bitmap.getPixel(location[0] + 1, location[1] + 1)
    }

    /** Copies the window of the dialog to a file of the cache directory. zh-CN: 把对话框的窗口保存为缓存目录中的文件. */
    private fun capture(case: Case, name: String, dialog: Dialog) {
        if (!screenshots) return
        val directory = File(target.cacheDir, "dialog-action-screenshots").apply { mkdirs() }
        File(directory, "$name-$case.png").outputStream().use { copy(dialog).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun copy(dialog: Dialog): Bitmap {
        assumeTrue("PixelCopy of a window needs API 26", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        instrumentation.waitForIdleSync()
        SystemClock.sleep(400)
        val thread = HandlerThread("capture").apply { start() }
        val window = dialog.window!!
        val bitmap = createBitmap(window.decorView.width, window.decorView.height)
        val result = AtomicReference<Int>()
        val latch = CountDownLatch(1)
        PixelCopy.request(window, bitmap, { result.set(it); latch.countDown() }, Handler(thread.looper))
        assertTrue("PixelCopy", latch.await(5, TimeUnit.SECONDS))
        assertEquals("PixelCopy", PixelCopy.SUCCESS, result.get())
        thread.quitSafely()
        return bitmap
    }

    private companion object {
        const val TAG = "DialogActionColors"
        const val LIGHT = -0x2153
        const val DARK = -0xd9cdc8
    }
}
