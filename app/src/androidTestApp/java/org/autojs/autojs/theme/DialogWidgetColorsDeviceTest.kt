package org.autojs.autojs.theme

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.style.URLSpan
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.graphics.createBitmap
import androidx.core.widget.CompoundButtonCompat
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.internal.ActionColorContrast
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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
import org.autojs.autojs.theme.app.ColorSelectActivity
import org.autojs.autojs.theme.app.ColorSelectBaseActivity
import org.autojs.autojs.theme.dialog.ControlColorContrast
import org.autojs.autojs.theme.dialog.DialogWidgetColors
import org.autojs.autojs.ui.edit.theme.EditorMaterialDialogThemeDelegate
import org.autojs.autojs.ui.explorer.ExplorerColumnsDialog
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.theme.app.IntelligentConditionDialogs
import org.autojs.autojs.theme.intelligent.GeoLocation
import org.autojs.autojs.ui.project.BuildActivity
import org.autojs.autojs.ui.settings.transfer.DeploymentProgressDialog
import org.autojs.autojs.ui.settings.transfer.DeploymentRun
import com.afollestad.materialdialogs.util.DialogUtils as MaterialDialogUtils

/**
 * Dialog controls without a color follow the theme color (docs/multi-column/ROADMAP.md P13, Q33, Q36 - Q38): check box
 * prompts, single and multiple choices, inputs, progress bars, links and the check boxes of the title menu, each with a
 * light and a dark theme color in day and night mode, plus the controls that were given a color (unchanged, except for
 * the contrast of widgetThemeColor), the dialogs of scripts and of the editor (unchanged), the "Multi-column" dialog, the
 * controls of custom contents and the palette dialog. Screenshots: -e dialogWidgets.screenshots true (target app cache,
 * dialog-widget-screenshots).
 *
 * zh-CN: 没有指定颜色的对话框控件跟随主题色 (docs/multi-column/ROADMAP.md P13, Q33, Q36 - Q38): 复选框提示, 单选与多选, 输入框, 进度条,
 * 链接, 标题菜单的复选框, 各在浅色与深色主题色, 日间与夜间模式下核对; 另有指定了颜色的控件 (不变, widgetThemeColor 只改对比度), 脚本与编辑器的
 * 对话框 (不变), "多栏显示" 对话框, 自定义内容里的控件与调色盘. 截图: -e dialogWidgets.screenshots true (目标应用缓存目录
 * dialog-widget-screenshots).
 */
@RunWith(AndroidJUnit4::class)
class DialogWidgetColorsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val screenshots = InstrumentationRegistry.getArguments().getString("dialogWidgets.screenshots") == "true"
    private lateinit var savedThemeColor: ThemeColor
    private var contexts = 0

    private class Case(val color: Int, val night: Boolean) {
        override fun toString() = "${hex(color).drop(2)}-${if (night) "night" else "day"}"
    }

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
    }

    @After
    fun tearDown() = onMain { ThemeColorManager.setThemeColor(savedThemeColor) }

    // Controls that were given no color. / 没有指定颜色的控件.

    @Test
    fun checkBoxPromptsFollowTheThemeColor() = eachCase { case, _, context ->
        val dialog = show(context) { content("A dialog with a check box").checkBoxPrompt("Do not ask again", true, null).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            val box = promptOf(dialog)
            assertTint("$case prompt", box, control(case, dialog), gray(box))
            assertDraws("$case prompt", box, control(case, dialog))
            capture(case, "prompt", dialog)
        }
    }

    @Test
    fun choicesFollowTheThemeColor() = eachCase { case, _, context ->
        val single = show(context) { title("Single choice").items("First", "Second", "Third").itemsCallbackSingleChoice(1) { _, _, _, _ -> true }.negativeText(R.string.dialog_button_cancel) }
        use(single) {
            val radios = controls<RadioButton>(single)
            assertEquals(3, radios.size)
            for (radio in radios) assertTint("$case single choice", radio, control(case, single), gray(radio))
            assertDraws("$case single choice", radios[1], control(case, single))
            capture(case, "single", single)
        }
        val multiple = show(context) { title("Multiple choice").items("First", "Second", "Third").itemsCallbackMultiChoice(arrayOf(0, 2)) { _, _, _ -> true }.positiveText(R.string.dialog_button_confirm) }
        use(multiple) {
            val boxes = controls<CheckBox>(multiple)
            assertEquals(3, boxes.size)
            for (box in boxes) assertTint("$case multiple choice", box, control(case, multiple), gray(box))
            assertDraws("$case multiple choice", boxes[2], control(case, multiple))
            capture(case, "multiple", multiple)
        }
    }

    @Test
    fun inputsFollowTheThemeColor() = eachCase { case, _, context ->
        val dialog = show(context) { title("Input").input("Hint", "Some text", true) { _, _ -> }.negativeText(R.string.dialog_button_cancel) }
        use(dialog) {
            val input = onMain { dialog.inputEditText!! }
            assertInput("$case", input, control(case, dialog), gray(input))
            onMain {
                input.requestFocus()
                input.selectAll()
            }
            capture(case, "input", dialog)
        }
    }

    @Test
    fun progressBarsFollowTheThemeColor() = eachCase { case, _, context ->
        val determinate = show(context) { title("Progress").progress(false, 100, true) }
        use(determinate) {
            onMain { determinate.setProgress(60) }
            assertDraws("$case determinate", onMain { determinate.progressBar!! }, control(case, determinate))
            capture(case, "progress", determinate)
        }
        for ((name, horizontal) in mapOf("circular" to false, "horizontal" to true)) {
            // Without animations the circle has no length. zh-CN: 关闭动画时圆弧的长度为零.
            if (!horizontal && Settings.Global.getFloat(target.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) continue
            val indeterminate = show(context) { title(name).content("Working").progress(true, 0).progressIndeterminateStyle(horizontal) }
            use(indeterminate) {
                assertDraws("$case $name", onMain { indeterminate.progressBar!! }, control(case, indeterminate))
                capture(case, name, indeterminate)
            }
        }
    }

    @Test
    fun linksFollowTheThemeColorAndAreReadable() = eachCase { case, _, context ->
        val text = SpannableString("A text with a link").apply { setSpan(URLSpan("https://example.invalid"), 14, 18, 0) }
        val dialog = show(context) { title("Link").content(text).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            val background = background(dialog)
            val link = onMain { dialog.contentView!!.linkTextColors.defaultColor }
            assertEquals("$case", hex(ActionColorContrast.readable(case.color, background)), hex(link))
            assertContrast("$case link", link, background, ActionColorContrast.MINIMUM_CONTRAST)
            capture(case, "link", dialog)
        }
    }

    @Test
    fun theSelectionOfATextFollowsTheThemeColor() = eachCase { case, _, context ->
        val dialog = show(context) { content("A selectable text").positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            val content = onMain { dialog.contentView!!.apply { setTextIsSelectable(true) } }
            assertEquals("$case highlight", hex(highlight(control(case, dialog))), hex(onMain { content.highlightColor }))
            // Before Android 10 the handles of a text that becomes selectable later are those of the platform.
            // zh-CN: Android 10 之前, 之后才变为可选择的文字仍使用平台的手柄.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertShape("$case handle", onMain { content.textSelectHandleLeft!! }, control(case, dialog))
            }
        }
    }

    @Test
    fun checkBoxesOfTheTitleMenuFollowTheThemeColor() = eachCase { case, _, context ->
        val dialog = show(context) {
            title("Title menu").content("Options").positiveText(R.string.dialog_button_dismiss)
                .options(listOf(MaterialDialog.OptionMenuItemSpec("Checked", {}, true), MaterialDialog.OptionMenuItemSpec("Unchecked", {}, false)))
        }
        use(dialog) {
            val boxes = titleMenuBoxes(dialog)
            for (box in boxes) assertTint("$case title menu", box, control(case, dialog), gray(box))
        }
    }

    @Test
    fun theColorsAreThoseOfTheColorUtilsOfTheHost() {
        for (background in listOf(Color.WHITE, DARK_DIALOG)) for (red in 0..255 step 51) for (green in 0..255 step 51) for (blue in 0..255 step 51) {
            val color = Color.rgb(red, green, blue)
            val label = "${hex(color)} on ${hex(background)}"
            assertEquals(label, hex(ColorUtils.adjustColorForContrast(background, color, 3.0)), hex(ControlColorContrast.readable(color, background)))
            val unchecked = ColorUtils.adjustColorForContrast(background, color, 1.9, 0.6)
            if (androidx.core.graphics.ColorUtils.calculateContrast(unchecked, background) >= 3.01) {
                assertEquals(label, hex(unchecked), hex(ControlColorContrast.unchecked(color, background)))
            }
        }
    }

    @Test
    fun theBackgroundOfADialogIsKnownBeforeItIsBuilt() = eachCase { case, _, context ->
        val dialog = build(context) { positiveText(R.string.dialog_button_dismiss) }
        assertEquals("$case", hex(background(dialog)), hex(onMain { MaterialDialog.getDefaultBackgroundColor(context) }))
        assertEquals("$case", hex(if (case.night) DARK_DIALOG else Color.WHITE), hex(background(dialog)))
    }

    @Test
    fun theColorDependsOnTheBackgroundOfTheDialog() = eachCase { case, _, context ->
        for (own in listOf(0xff202020.toInt(), 0xfff0f0f0.toInt(), 0xffffdead.toInt())) {
            val dialog = build(context) { backgroundColor(own).checkBoxPrompt("Prompt", true, null) }
            val color = checked(promptOf(dialog))
            assertEquals("$case ${hex(own)}", hex(ControlColorContrast.readable(case.color, own)), hex(color))
            assertContrast("$case ${hex(own)}", color, own, 3.0)
        }
        val translucent = build(context) { backgroundColor(0x80ffffff.toInt()).checkBoxPrompt("Prompt", true, null) }
        assertEquals("$case translucent", hex(case.color), hex(checked(promptOf(translucent))))
    }

    @Test
    fun aDialogOpenedAfterTheThemeColorChangesFollowsTheNewColor() = onMainScenario { activity ->
        val context = context(activity, false)
        onMain { ThemeColorManager.setThemeColor(LIGHT) }
        val before = build(context) { content("A").checkBoxPrompt("Prompt", true, null) }
        onMain { ThemeColorManager.setThemeColor(DARK) }
        val after = build(context) { content("B").checkBoxPrompt("Prompt", true, null) }
        val themed = build(context) { content("C").checkBoxPrompt("Prompt", true, null).widgetThemeColor() }
        assertEquals(hex(ControlColorContrast.readable(LIGHT, Color.WHITE)), hex(checked(promptOf(before))))
        assertEquals(hex(DARK), hex(checked(promptOf(after))))
        assertEquals(hex(DARK), hex(checked(promptOf(themed))))
    }

    /** The handles and cursors of the platform are shared drawables. zh-CN: 平台的手柄与光标是共享的 drawable. */
    @Test
    fun inputsOutsideOfDialogsKeepTheirOwnColors() = onMainScenario { activity ->
        val context = context(activity, false)
        val before = onMain { AppCompatEditText(context) }
        val expected = onMain { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) listOf(colorOf(before.textSelectHandle!!), colorOf(before.textCursorDrawable!!)) else emptyList() }
        onMain { ThemeColorManager.setThemeColor(DARK) }
        val dialog = show(context) { input("Hint", "Text", true) { _, _ -> } }
        use(dialog) {
            onMain { DialogWidgetColors.tint(AppCompatEditText(context)) }
            val after = onMain { AppCompatEditText(context) }
            val actual = onMain { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) listOf(colorOf(after.textSelectHandle!!), colorOf(after.textCursorDrawable!!)) else emptyList() }
            assertEquals(expected.map(::hex), actual.map(::hex))
            assertEquals(hex(onMain { before.highlightColor }), hex(onMain { after.highlightColor }))
        }
    }

    // Colors of the code. / 代码指定的颜色.

    @Test
    fun colorsOfTheCodeStayExactlyAsTheyWere() = eachCase { case, _, context ->
        val own = 0xff8bc34a.toInt()
        val link = 0xff9c27b0.toInt()
        val text = SpannableString("link").apply { setSpan(URLSpan("https://example.invalid"), 0, 4, 0) }
        val prompt = build(context) { content(text).checkBoxPrompt("Prompt", true, null).widgetColor(own).linkColor(link) }
        assertEquals("$case widgetColor", hex(own), hex(checked(promptOf(prompt))))
        assertEquals("$case linkColor", hex(link), hex(onMain { prompt.contentView!!.linkTextColors.defaultColor }))
        val list = build(context) { content("States").checkBoxPrompt("Prompt", true, null).widgetColor(ColorStateList(arrayOf(CHECKED, UNCHECKED), intArrayOf(own, link))) }
        assertTint("$case widgetColor of states", promptOf(list), own, link)
        val input = build(context) { input("Hint", "Text", true) { _, _ -> }.widgetColor(own) }
        assertEquals("$case input", hex(own), hex(underline(onMain { input.inputEditText!! }, FOCUSED)))
        assertEquals("$case the highlight is that of the theme", hex(onMain { AppCompatEditText(input.inputEditText!!.context).highlightColor }), hex(onMain { input.inputEditText!!.highlightColor }))
        val choice = show(context) { items("First", "Second").itemsCallbackSingleChoice(0) { _, _, _, _ -> true }.choiceWidgetColor(ColorStateList.valueOf(own)) }
        use(choice) { assertTint("$case choiceWidgetColor", controls<RadioButton>(choice)[0], own, own) }
        val progress = show(context) { progress(false, 100).widgetColor(own) }
        use(progress) {
            onMain { progress.setProgress(60) }
            assertDraws("$case progress", onMain { progress.progressBar!! }, own)
        }
        // The last color that was given wins over the theme color. / 最后指定的颜色优先于主题色.
        val last = build(context) { content("Last").checkBoxPrompt("Prompt", true, null).widgetThemeColor().widgetColor(own) }
        assertEquals("$case last", hex(own), hex(checked(promptOf(last))))
    }

    @Test
    fun theThemeColorsOfTheCodeStandOutFromTheBackground() = eachCase { case, _, context ->
        val dialog = show(context) {
            title("Theme color").items("First", "Second", "Third").itemsCallbackSingleChoice(1) { _, _, _, _ -> true }.choiceWidgetThemeColor()
                .negativeText(R.string.dialog_button_cancel)
        }
        use(dialog) {
            val radios = controls<RadioButton>(dialog)
            for (radio in radios) assertThemeTint("$case choiceWidgetThemeColor", radio, case, dialog)
            assertDraws("$case choiceWidgetThemeColor", radios[1], control(case, dialog))
            capture(case, "themed-single", dialog)
        }
        val prompt = show(context) {
            title("Theme color").items("First", "Second").itemsCallbackMultiChoice(arrayOf(0)) { _, _, _ -> true }.checkBoxPrompt("Do not ask again", false, null)
                .positiveText(R.string.dialog_button_confirm).widgetThemeColor()
        }
        use(prompt) {
            assertThemeTint("$case widgetThemeColor prompt", promptOf(prompt), case, prompt)
            for (box in controls<CheckBox>(prompt).filter { it.id == com.afollestad.materialdialogs.R.id.md_control }) {
                assertThemeTint("$case widgetThemeColor choice", box, case, prompt)
            }
            capture(case, "themed-prompt", prompt)
        }
        val input = build(context) { input("Hint", "Text", true) { _, _ -> }.widgetThemeColor() }
        assertEquals("$case input", hex(control(case, input)), hex(underline(onMain { input.inputEditText!! }, FOCUSED)))
        val menu = show(context) {
            title("Title menu").content("Options").widgetThemeColor()
                .options(listOf(MaterialDialog.OptionMenuItemSpec("Checked", {}, true), MaterialDialog.OptionMenuItemSpec("Unchecked", {}, false)))
        }
        use(menu) { for (box in titleMenuBoxes(menu)) assertTint("$case title menu", box, control(case, menu), gray(box)) }
    }

    // Dialogs that the rule leaves alone. / 规则不改动的对话框.

    @Test
    fun dialogsOfScriptsKeepTheAccentColor() = withRuntime { runtime ->
        eachCase { case, _, context ->
            val builders = listOf<() -> MaterialDialog.Builder>({ BlockedMaterialDialog.Builder(context, runtime, null) }, { JsDialogBuilder(context, runtime) })
            builders.forEachIndexed { index, builder ->
                val text = SpannableString("link").apply { setSpan(URLSpan("https://example.invalid"), 0, 4, 0) }
                val prompt = onMain { builder().content(text).checkBoxPrompt("Prompt", true, null).build() }
                val box = promptOf(prompt)
                val accent = accent(prompt.builder.context)
                assertTint("$case $index prompt", box, accent, gray(box))
                assertEquals("$case $index link", hex(accent), hex(onMain { prompt.contentView!!.linkTextColors.defaultColor }))
                assertEquals("$case $index highlight", hex(onMain { TextView(box.context).highlightColor }), hex(onMain { prompt.contentView!!.highlightColor }))
                val input = onMain { builder().input("Hint", "Text", true) { _, _ -> }.build() }
                assertEquals("$case $index input", hex(accent), hex(underline(onMain { input.inputEditText!! }, FOCUSED)))
                assertEquals("$case $index input highlight", hex(onMain { AppCompatEditText(input.inputEditText!!.context).highlightColor }), hex(onMain { input.inputEditText!!.highlightColor }))
                val choice = onMain { builder().items("First", "Second").itemsCallbackSingleChoice(0) { _, _, _, _ -> true }.build().also { it.show() } }
                use(choice) { controls<RadioButton>(choice)[0].let { radio -> assertTint("$case $index choice", radio, accent, gray(radio)) } }
                val progress = onMain { builder().progress(false, 100).build().also { it.show() } }
                use(progress) {
                    onMain { progress.setProgress(60) }
                    assertDraws("$case $index progress", onMain { progress.progressBar!! }, accent)
                }
            }
        }
    }

    @Test
    fun theEditorPaletteIsNotReplaced() = eachCase { case, _, context ->
        val foreground = 0xffeeffff.toInt()
        val delegate = EditorMaterialDialogThemeDelegate()
        onMain { delegate.updatePalette(0xff263238.toInt(), foreground) }
        val builders = listOf<MaterialDialog.Builder.() -> Unit>({}, { widgetThemeColor() }, { choiceWidgetThemeColor() })
        builders.forEachIndexed { index, configure ->
            val dialog = onMain {
                MaterialDialog.Builder(context).content("Editor").checkBoxPrompt("Prompt", true, null).apply(configure).also(delegate::onPrepareBuilder).build()
            }
            assertEquals("$case $index prompt", hex(foreground), hex(opaque(checked(promptOf(dialog)))))
            val input = onMain { MaterialDialog.Builder(context).input("Hint", "Text", true) { _, _ -> }.apply(configure).also(delegate::onPrepareBuilder).build() }
            assertNotEquals("$case $index input", hex(control(case, input)), hex(underline(onMain { input.inputEditText!! }, FOCUSED)))
            val choice = onMain {
                MaterialDialog.Builder(context).items("First", "Second").itemsCallbackSingleChoice(0) { _, _, _, _ -> true }.apply(configure).also(delegate::onPrepareBuilder).build().also { it.show() }
            }
            use(choice) { assertEquals("$case $index choice", hex(foreground), hex(opaque(checked(controls<RadioButton>(choice)[0])))) }
        }
    }

    // Dialogs with contents of their own. / 带自定义内容的对话框.

    @Test
    fun theChoicesOfTheMultiColumnDialogStandOut() = eachCase { case, _, context ->
        val dialog = onMain { ExplorerColumnsDialog.show(context) {} }
        use(dialog) {
            val radios = controls<RadioButton>(dialog)
            assertTrue("$case", radios.size > 3)
            for (radio in radios) assertThemeTint("$case columns", radio, case, dialog)
            capture(case, "columns", dialog)
        }
    }

    @Test
    fun theControlsOfCustomContentsFollowTheThemeColor() = eachCase { case, _, context ->
        val input = onMain { AppCompatEditText(context).also { DialogWidgetColors.tint(it) } }
        val box = onMain { CheckBox(context).also { DialogWidgetColors.tint(it) } }
        val bar = onMain { ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 60 }.also { DialogWidgetColors.tint(it) } }
        val field = onMain { TextInputEditText(context) }
        val layout = onMain { TextInputLayout(context).apply { addView(field); hint = "Label" } }
        onMain { DialogWidgetColors.tint(layout) }
        val content = onMain {
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                for (view in listOf(input.apply { setText("Input") }, box.apply { text = "Box"; isChecked = true }, bar, layout)) addView(view)
            }
        }
        val dialog = show(context) { title("Custom content").customView(content, false).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            val color = control(case, dialog)
            assertInput("$case input", input, color, gray(input))
            assertTint("$case box", box, color, gray(box))
            assertDraws("$case bar", bar, color)
            assertInput("$case field", field, color, gray(field))
            val label = onMain { layout.hintTextColor!!.defaultColor }
            assertEquals("$case label", hex(ColorUtils.adjustColorForContrast(background(dialog), case.color, 4.5)), hex(label))
            assertContrast("$case label", label, background(dialog), 4.5)
            capture(case, "custom", dialog)
        }
    }

    @Test
    fun theDialogsOfTheHostTintTheirContents() = eachCase { case, _, context ->
        val coordinates = awaitWindow {
            IntelligentConditionDialogs::class.java.declaredMethods.single { it.name == "enterCoordinates" }.apply { isAccessible = true }
                .invoke(IntelligentConditionDialogs, context, null, { _: GeoLocation? -> })
        }
        val inputs = descendants(coordinates).filterIsInstance<EditText>()
        assertEquals("$case coordinates", 2, inputs.size)
        for (input in inputs) assertInput("$case coordinates", input, ControlColorContrast.readable(case.color, dialogBackground(case)), gray(input))
        onMain { coordinates.findViewById<View>(com.afollestad.materialdialogs.R.id.md_buttonDefaultNegative).performClick() }

        val run = DeploymentRun(listOf(DeploymentRun.Status.DONE, DeploymentRun.Status.WAITING).map { DeploymentRun.Row(DeploymentKind.entries.first(), "target", it) })
        val deployment = onMain { DeploymentProgressDialog(context, R.string.settings_transfer_deploy_cancel_rest, run) }
        try {
            val bar = onMain { DeploymentProgressDialog::class.java.getDeclaredField("bar").apply { isAccessible = true }.get(deployment) as ProgressBar }
            assertDraws("$case deployment", bar, ControlColorContrast.readable(case.color, dialogBackground(case)))
        } finally {
            onMain { deployment.dismiss() }
        }
    }

    @Test
    fun theFixedFieldsOfTheBuildPageFollowTheThemeColor() {
        val script = File(target.cacheDir, "dialog-widgets-build.js").apply { writeText("") }
        try {
            ActivityScenario.launch<BuildActivity>(Intent(target, BuildActivity::class.java).putExtra(BuildActivity.EXTRA_SOURCE, script.path)).use { scenario ->
                val activity = AtomicReference<BuildActivity>()
                scenario.onActivity { activity.set(it) }
                for (color in listOf(LIGHT, DARK)) {
                    onMain { ThemeColorManager.setThemeColor(color) }
                    val box = onMain {
                        BuildActivity::class.java.declaredMethods.single { it.name == "createFieldPolicyCheckBox" }.apply { isAccessible = true }
                            .invoke(activity.get(), LinearLayout(activity.get()), R.string.text_icon, true, true) as CheckBox
                    }
                    val background = onMain { MaterialDialog.getDefaultBackgroundColor(activity.get()) }
                    assertTint(hex(color), box, ControlColorContrast.readable(color, background), gray(box))
                }
            }
        } finally {
            script.delete()
        }
    }

    @Test
    fun theInputOfThePaletteDialogFollowsTheThemeColor() = ActivityScenario.launch(ColorSelectActivity::class.java).use { scenario ->
        val activity = AtomicReference<ColorSelectBaseActivity>()
        scenario.onActivity { activity.set(it) }
        for (color in listOf(LIGHT, DARK)) {
            onMain { ThemeColorManager.setThemeColor(color) }
            onMain { ColorSelectBaseActivity::class.java.getDeclaredMethod("showColorPicker", Int::class.javaObjectType).apply { isAccessible = true }.invoke(activity.get(), color) }
            val dialog = awaitMain("the palette dialog should show") { palette(activity.get())?.takeIf { it.isShowing } }
            val expected = ControlColorContrast.readable(color, drawnBehind(dialog))
            fun hexInput() = dialog.findViewById<EditText>(com.jaredrummler.android.colorpicker.R.id.cpv_hex)
            assertInput(hex(color), awaitMain("the palette should have an input") { hexInput() }, expected, null)
            val toggle = onMain { (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_NEUTRAL) }
            if (onMain { toggle.visibility == View.VISIBLE && toggle.text.isNotEmpty() }) {
                val first = onMain { hexInput()!! }
                onMain { toggle.performClick() }
                onMain { assertTrue("the presets have no input", hexInput() == null) }
                onMain { toggle.performClick() }
                val again = onMain { hexInput()!! }
                assertTrue("the palette creates a new input", again !== first)
                assertInput("${hex(color)} again", again, expected, null)
            }
            onMain { dialog.dismiss() }
            awaitMain("the palette dialog should close") { true.takeIf { palette(activity.get()) == null } }
        }
    }

    private fun palette(activity: ColorSelectBaseActivity): Dialog? =
        (activity.supportFragmentManager.findFragmentByTag("ColorPickerTagForColorLibraries") as? DialogFragment)?.dialog

    // Expectations. / 预期.

    /** The theme color as a control of [dialog] shows it. zh-CN: 主题色作为 [dialog] 的控件显示的颜色. */
    private fun control(case: Case, dialog: MaterialDialog): Int = ColorUtils.adjustColorForContrast(background(dialog), case.color, 3.0).also {
        assertContrast("$case", it, background(dialog), 3.0)
    }

    private fun dialogBackground(case: Case): Int = if (case.night) DARK_DIALOG else Color.WHITE

    /** The color of an unchecked or unfocused control. zh-CN: 未选中或未聚焦的控件的颜色. */
    private fun gray(view: View): Int = onMain { MaterialDialogUtils.resolveColor(view.context, android.R.attr.colorControlNormal) }

    private fun accent(context: Context): Int = onMain { MaterialDialogUtils.resolveColor(context, android.R.attr.colorAccent) }

    @ColorInt
    private fun highlight(color: Int): Int = MaterialDialogUtils.adjustAlpha(color, 0.26f)

    private fun assertTint(label: String, button: CompoundButton, checked: Int, unchecked: Int) {
        val tint = onMain { CompoundButtonCompat.getButtonTintList(button) }!!
        assertEquals("$label checked", hex(checked), hex(tint.getColorForState(CHECKED, 0)))
        assertEquals("$label unchecked", hex(unchecked), hex(tint.getColorForState(UNCHECKED, 0)))
    }

    private fun opaque(color: Int): Int = color or -0x1000000

    private fun checked(button: CompoundButton): Int = onMain { CompoundButtonCompat.getButtonTintList(button)!!.getColorForState(CHECKED, 0) }

    /** Both states show the theme color, the unchecked one is the paler one. zh-CN: 两种状态都显示主题色, 未选中的淡一些. */
    private fun assertThemeTint(label: String, button: CompoundButton, case: Case, dialog: MaterialDialog) {
        val background = background(dialog)
        assertTint(label, button, control(case, dialog), ControlColorContrast.unchecked(case.color, background))
        val tint = onMain { CompoundButtonCompat.getButtonTintList(button) }!!
        for (state in listOf(CHECKED, UNCHECKED)) assertContrast(label, tint.getColorForState(state, 0), background, 3.0)
    }

    private fun assertInput(label: String, input: EditText, color: Int, gray: Int?) {
        assertEquals("$label underline", hex(color), hex(underline(input, FOCUSED)))
        if (gray != null) assertEquals("$label underline without focus", hex(gray), hex(underline(input, UNFOCUSED)))
        assertEquals("$label highlight", hex(highlight(color)), hex(onMain { input.highlightColor }))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertShape("$label cursor", onMain { input.textCursorDrawable!! }, color)
            for (handle in onMain { listOf(input.textSelectHandle!!, input.textSelectHandleLeft!!, input.textSelectHandleRight!!) }) assertShape("$label handle", handle, color)
        } else {
            for (name in listOf("mSelectHandleCenter", "mSelectHandleLeft", "mSelectHandleRight")) {
                editorField(input, name)?.let { assertShape("$label $name", it as Drawable, color) }
            }
            (editorField(input, "mCursorDrawable") as? Array<*>)?.forEach { assertShape("$label cursor", it as Drawable, color) }
        }
    }

    /** The setters of Android 10 do not exist yet: what the editor of the view keeps. zh-CN: Android 10 的设置方法尚不存在, 取输入框编辑器保存的值. */
    @SuppressLint("DiscouragedPrivateApi", "SoonBlockedPrivateApi")
    private fun editorField(input: EditText, name: String): Any? = onMain {
        runCatching {
            val editor = TextView::class.java.getDeclaredField("mEditor").apply { isAccessible = true }.get(input)!!
            editor.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(editor)
        }.onFailure { Log.w(TAG, "no $name: $it") }.getOrNull()
    }

    private fun underline(input: EditText, state: IntArray): Int = onMain {
        ((input as? AppCompatEditText)?.supportBackgroundTintList ?: input.backgroundTintList)!!.getColorForState(state, 0)
    }

    private fun assertContrast(label: String, color: Int, background: Int, minimum: Double) {
        val contrast = androidx.core.graphics.ColorUtils.calculateContrast(color, background)
        assertTrue("$label: ${hex(color)} on ${hex(background)} has $contrast", contrast >= minimum - 0.005)
    }

    /** [view] draws [color] somewhere, and the blue accent color nowhere. zh-CN: [view] 绘制了 [color], 没有蓝色强调色. */
    private fun assertDraws(label: String, view: View, color: Int) {
        var pixels = IntArray(0)
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            pixels = onMain {
                if (view.width == 0 || view.height == 0) return@onMain IntArray(0)
                // It would end the animation of a progress bar. zh-CN: 对进度条会结束其动画.
                if (view is CompoundButton) view.jumpDrawablesToCurrentState()
                val bitmap = createBitmap(view.width, view.height)
                view.draw(Canvas(bitmap))
                IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
            }
            if (pixels.any { near(it, color) }) break
            SystemClock.sleep(60)
        }
        assertTrue("$label should draw ${hex(color)}: ${pixels.filter { Color.alpha(it) > 250 }.distinct().take(8).map(::hex)}", pixels.any { near(it, color) })
        val accent = accent(view.context)
        if (!near(color, accent)) assertFalse("$label should not draw the accent color", pixels.any { near(it, accent) })
    }

    private fun near(pixel: Int, color: Int) = Color.alpha(pixel) > 250 &&
        abs(Color.red(pixel) - Color.red(color)) <= 4 && abs(Color.green(pixel) - Color.green(color)) <= 4 && abs(Color.blue(pixel) - Color.blue(color)) <= 4

    private fun assertShape(label: String, drawable: Drawable, color: Int) {
        val drawn = onMain { colorOf(drawable) }
        assertTrue("$label: ${hex(drawn)} instead of ${hex(color)}", near(drawn, color))
    }

    /** The most opaque color [drawable] draws. zh-CN: [drawable] 绘制的最不透明的颜色. */
    private fun colorOf(drawable: Drawable): Int {
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 48
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 48
        val bitmap = createBitmap(width, height)
        val bounds = drawable.copyBounds()
        drawable.setBounds(0, 0, width, height)
        drawable.draw(Canvas(bitmap))
        drawable.bounds = bounds
        val pixels = IntArray(width * height).also { bitmap.getPixels(it, 0, width, 0, 0, width, height) }
        val opacity = pixels.maxOf(Color::alpha)
        return pixels.filter { Color.alpha(it) == opacity }.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    /** The check boxes of the opened title menu of [dialog]. zh-CN: [dialog] 打开的标题菜单中的复选框. */
    private fun titleMenuBoxes(dialog: MaterialDialog): List<CheckBox> {
        val before = windows()
        onMain { dialog.optionsView!!.performClick() }
        return awaitMain("the title menu should show two check boxes") {
            windows().filter { it !in before }.flatMap(::descendants).filterIsInstance<CheckBox>().filter { it.isShown && it.width > 0 }.takeIf { it.size == 2 }
        }
    }

    /** The root view of the window that [show] opens. zh-CN: [show] 打开的窗口的根视图. */
    private fun awaitWindow(show: () -> Unit): View {
        val before = windows()
        onMain(show)
        return awaitMain("a window should open") { windows().firstOrNull { it !in before && it.isShown && it.width > 0 } }
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun windows(): List<View> {
        val type = Class.forName("android.view.WindowManagerGlobal")
        val views = type.getDeclaredField("mViews").apply { isAccessible = true }.get(type.getMethod("getInstance").invoke(null)) as List<*>
        return views.filterIsInstance<View>()
    }

    private fun descendants(root: View): List<View> = listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { descendants(root.getChildAt(it)) } else emptyList()

    private fun promptOf(dialog: MaterialDialog): CheckBox = onMain { dialog.view.findViewById(com.afollestad.materialdialogs.R.id.md_promptCheckbox) }

    private inline fun <reified T : View> controls(dialog: MaterialDialog): List<T> {
        return awaitMain("the controls should show") { descendants(dialog.view).filterIsInstance<T>().filter { it.isShown && it.width > 0 }.takeIf { it.isNotEmpty() } }
    }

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

    private fun show(context: Context, configure: MaterialDialog.Builder.() -> Unit): MaterialDialog =
        onMain { MaterialDialog.Builder(context).apply(configure).show() }

    /** Runs [block] with the runtime of a running script. zh-CN: 用一个正在运行的脚本的运行时执行 [block]. */
    private fun withRuntime(block: (ScriptRuntime) -> Unit) {
        val directory = File(target.cacheDir, "dialog-widgets-${UUID.randomUUID()}").apply { check(mkdirs()) }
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

    private fun background(dialog: MaterialDialog) = onMain { dialog.window!!.decorView.background.let { (it as? GradientDrawable) ?: (it as InsetDrawable).drawable as GradientDrawable }.color!!.defaultColor }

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

    /** The color the window of [dialog] shows behind its buttons. zh-CN: [dialog] 的窗口在按钮背后显示的颜色. */
    private fun drawnBehind(dialog: Dialog): Int {
        val button = onMain { (dialog as androidx.appcompat.app.AlertDialog).getButton(android.content.DialogInterface.BUTTON_POSITIVE) }
        val bitmap = onMain {
            val decor = dialog.window!!.decorView
            createBitmap(decor.width, decor.height).also { decor.draw(Canvas(it)) }
        }
        val location = onMain { IntArray(2).also(button::getLocationInWindow) }
        return bitmap.getPixel(location[0] + 1, location[1] + 1)
    }

    /** Copies the window of the dialog to a file of the cache directory. zh-CN: 把对话框的窗口保存为缓存目录中的文件. */
    private fun capture(case: Case, name: String, dialog: Dialog) {
        if (!screenshots) return
        // No waitForIdleSync: a progress bar never becomes idle. zh-CN: 不用 waitForIdleSync: 进度条一直有动画.
        SystemClock.sleep(500)
        val directory = File(target.cacheDir, "dialog-widget-screenshots").apply { mkdirs() }
        File(directory, "$name-$case.png").outputStream().use { copy(dialog).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun copy(dialog: Dialog): Bitmap {
        assumeTrue("PixelCopy of a window needs API 26", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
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
        const val TAG = "DialogWidgetColors"
        const val LIGHT = -0x2153
        const val DARK = -0xd9cdc8
        const val DARK_DIALOG = -0xbdbdbe
        val CHECKED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        val UNCHECKED = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_checked)
        val FOCUSED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused)
        val UNFOCUSED = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_focused, -android.R.attr.state_pressed)

        fun hex(color: Int): String = Integer.toHexString(color)
    }
}
