package org.autojs.autojs.theme

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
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
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatSeekBar
import androidx.appcompat.widget.SwitchCompat
import androidx.cardview.widget.CardView
import androidx.core.graphics.createBitmap
import androidx.core.view.TintableBackgroundView
import androidx.core.widget.CompoundButtonCompat
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.MaterialDialogThemeOwner
import com.afollestad.materialdialogs.internal.ActionColorContrast
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.autojs.autojs.AutoJs
import org.autojs.autojs.apkbuilder.keystore.KeyStore
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.core.plugin.center.PluginInfoDialogManager
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAllDialog
import org.autojs.autojs.core.ui.dialog.BlockedMaterialDialog
import org.autojs.autojs.core.ui.dialog.JsDialogBuilder
import org.autojs.autojs.engine.JavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.theme.widget.ThemeColorCheckBox
import org.autojs.autojs.theme.widget.ThemeColorRadioButton
import org.autojs.autojs.theme.widget.ThemeColorSeekBar
import org.autojs.autojs.theme.widget.ThemeColorSwitch
import org.autojs.autojs.theme.widget.ThemeColorTextInputLayout
import org.autojs.autojs.ui.accessibility.A11yServiceManagerDialog
import org.autojs.autojs.ui.companion.export.CompanionExportRowAdapter
import org.autojs.autojs.ui.edit.theme.EditorMaterialDialogThemeDelegate
import org.autojs.autojs.ui.filechooser.FileChooserDialogBuilder
import org.autojs.autojs.ui.keystore.NewKeyStoreDialog
import org.autojs.autojs.ui.keystore.VerifyKeyStoreDialog
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * The controls of the contents of dialogs which color themselves by the theme color stand out from the dialog, while on a
 * page the same controls keep their colors (docs/multi-column/ROADMAP.md P14.2, Q46, Q50): the layouts of the dialogs, rows
 * that are added while the dialog shows, the key store dialogs, the rows of the file chooser, progress bars, texts and icons;
 * the dialogs of scripts and of the editor are unchanged. And coloring an input colors no other one. It refers to nothing
 * this change adds, so that it also runs against a host from before it. Screenshots: -e dialogContents.screenshots true
 * (target app cache, dialog-content-screenshots). With -e dialogContents.record true the colors of pages, of the dialogs of
 * scripts and of those of the editor are noted as well (target app cache, dialog-content-colors.txt), to be compared with
 * those of a host from before the change.
 *
 * zh-CN: 对话框内容里自行按主题色着色的控件在对话框背景上看得清, 页面里的同类控件颜色不变 (docs/multi-column/ROADMAP.md P14.2, Q46, Q50): 各对话框
 * 布局, 对话框显示期间加入的行, 密钥库对话框, 文件选择框的行, 进度条, 文字与图标; 脚本与编辑器的对话框不变. 另核对给一个输入框着色不影响其他输入框.
 * 测试不引用本次新增的符号, 因此也可以对照修改前的宿主运行. 截图: -e dialogContents.screenshots true (目标应用缓存目录 dialog-content-screenshots).
 * 传入 -e dialogContents.record true 时还会记下页面, 脚本的对话框与编辑器的对话框里的颜色 (目标应用缓存目录 dialog-content-colors.txt),
 * 供与修改前的宿主比较.
 */
@RunWith(AndroidJUnit4::class)
class DialogContentColorsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val screenshots = InstrumentationRegistry.getArguments().getString("dialogContents.screenshots") == "true"
    private val pageColors = File(target.cacheDir, "dialog-content-colors.txt").takeIf { InstrumentationRegistry.getArguments().getString("dialogContents.record") == "true" }
    private lateinit var savedThemeColor: ThemeColor
    private var contexts = 0

    private class Case(val color: Int, val night: Boolean) {
        val background = if (night) DARK_DIALOG else Color.WHITE
        override fun toString() = "${hex(color).drop(2)}-${if (night) "night" else "day"}"
    }

    @Before
    fun setUp() {
        savedThemeColor = ThemeColorManager.currentThemeColor
    }

    @After
    fun tearDown() = onMain { ThemeColorManager.setThemeColor(savedThemeColor) }

    // In dialogs. / 对话框里.

    @Test
    fun theControlsOfEveryDialogLayoutStandOut() = eachCase { case, _, context ->
        val failures = ArrayList<String>()
        for (layout in DIALOG_LAYOUTS) {
            val content = onMain { inflate(context, layout) }
            val dialog = show(context) { customView(content, false) }
            use(dialog) {
                assertEquals("$case", hex(case.background), hex(background(dialog)))
                val controls = controlsOf(content)
                assertTrue("${name(layout)} has controls", controls.isNotEmpty())
                awaitMain("${name(layout)} is attached") { true.takeIf { controls.all { it.isAttachedToWindow } } }
                for (control in controls) failures += problemsInDialog("$case ${name(layout)}", control, case)
            }
        }
        assertTrue("${failures.size} of the controls: ${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun theControlsOfAllKindsTakeTheColorOfTheDialog() = eachCase { case, _, context ->
        val content = onMain { gallery(context) }
        val dialog = show(context) { title("Controls").customView(content, true).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            capture(case, "controls", dialog)
            val control = ColorUtils.adjustColorForContrast(case.background, case.color, 3.0)
            for (view in onMain { descendants(content) }) when (view) {
                is SwitchCompat -> assertNear("$case switch", thumb(control, case), onMain { colorOf(view.thumbDrawable, CHECKED) })
                is ThemeColorCheckBox, is ThemeColorRadioButton -> assertNear("$case choice", control, choice(view as CompoundButton, CHECKED))
                is SeekBar -> assertEquals("$case slider", hex(control), hex(onMain { view.thumbTintList!!.defaultColor }))
                is TextInputLayout -> {
                    assertEquals("$case label", hex(ColorUtils.adjustColorForContrast(case.background, case.color, 4.5)), hex(onMain { view.hintTextColor!!.defaultColor }))
                    assertInput("$case field", view.editText!!, control)
                }
            }
            assertEquals("$case", emptyList<String>(), controlsOf(content).flatMap { problemsInDialog("$case", it, case) })
            // A theme color chosen while the dialog shows. zh-CN: 对话框显示期间更换主题色.
            val other = Case(if (case.color == LIGHT) DARK else LIGHT, case.night)
            onMain { ThemeColorManager.setThemeColor(other.color) }
            assertEquals("$case, then $other", emptyList<String>(), controlsOf(content).flatMap { problemsInDialog("$case, then $other", it, other) })
        }
    }

    @Test
    fun rowsAddedWhileTheDialogShowsStandOut() = eachCase { case, _, context ->
        val list = onMain { RecyclerView(context).apply { layoutManager = LinearLayoutManager(context); adapter = Rows(context, R.layout.settings_category_picker_item) } }
        val dialog = show(context) { title("Rows").customView(list, false).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            onMain { (list.adapter as Rows).apply { count = 4; notifyItemRangeInserted(0, 4) } }
            val boxes = awaitMain("the rows show") { descendants(list).filterIsInstance<ThemeColorCheckBox>().filter { it.width > 0 }.takeIf { it.size == 4 } }
            assertEquals("$case", emptyList<String>(), boxes.flatMap { problemsInDialog("$case row", it, case) })
            val late = onMain { ThemeColorSwitch(context) }
            onMain { (list.parent as ViewGroup).addView(late, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
            assertEquals("$case", emptyList<String>(), problemsInDialog("$case added", late, case))
        }
    }

    @Test
    fun theInputsTheDialogsColorThemselvesStandOut() = eachCase { case, _, context ->
        val console = onMain { inflate(context, R.layout.dialog_console_settings) }
        val settings = show(context) { title("Console").customView(console, false).positiveText(R.string.dialog_button_dismiss) }
        use(settings) {
            onMain { descendants(console).filterIsInstance<SwitchCompat>().forEachIndexed { i, switch -> switch.isChecked = i % 2 == 0 } }
            capture(case, "console-settings", settings)
        }
        val content = onMain { inflate(context, R.layout.pref_working_directory) }
        val dialog = show(context) { title("Working directory").customView(content, true).positiveText(R.string.dialog_button_dismiss) }
        use(dialog) {
            // As WorkingDirectoryPreference does once the dialog is built. zh-CN: 与 WorkingDirectoryPreference 在对话框构建之后所做的相同.
            val input = onMain { dialog.customView!!.findViewById<EditText>(R.id.md_contentPath).apply { ThemeColorHelper.setThemeColorPrimary(this, true) } }
            capture(case, "working-directory", dialog)
            assertInput("$case", input, ColorUtils.adjustColorForContrast(case.background, case.color, 3.0))
        }
    }

    @Test
    fun theControlsOfTheKeyStoreDialogsStandOut() = inActivityOfEachCase { case, activity ->
        val dialogs = listOf<DialogFragment>(
            NewKeyStoreDialog(object : NewKeyStoreDialog.Callback {
                override fun onConfirmButtonClicked(configs: NewKeyStoreDialog.NewKeyStoreConfigs) = Unit
            }),
            VerifyKeyStoreDialog(object : VerifyKeyStoreDialog.Callback {
                override fun onVerifyButtonClicked(configs: VerifyKeyStoreDialog.VerifyKeyStoreConfigs, keyStore: KeyStore) = Unit
            }, KeyStore(File(target.cacheDir, "test.jks").path, "test.jks")),
        )
        for (fragment in dialogs) {
            onMain { fragment.showNow(activity.supportFragmentManager, "key-store") }
            try {
                val card = awaitMain("$case $fragment shows") { (fragment.view as? CardView)?.takeIf { it.isShown && it.width > 0 } }
                assertEquals("$case card", hex(case.background), hex(onMain { card.cardBackgroundColor.defaultColor }))
                val failures = controlsOf(card).flatMap { problemsInDialog("$case ${fragment.javaClass.simpleName}", it, case) } +
                    onMain { descendants(card).filter { it.javaClass.simpleName.contains("CheckBox") } }.flatMap { problemsInDialog("$case more options", it, case) }
                capture(case, fragment.javaClass.superclass!!.simpleName.let { if (it == "DialogFragment") fragment.javaClass.simpleName else it }, onMain { fragment.requireDialog() })
                assertEquals(emptyList<String>(), failures)
            } finally {
                onMain { fragment.dismissNow() }
            }
        }
    }

    @Test
    fun theRowsOfTheFileChooserStandOut() = eachCase { case, _, context ->
        val directory = File(target.cacheDir, "dialog-contents").apply { deleteRecursively() }
        File(directory, "folder").mkdirs()
        File(directory, "script.js").writeText("")
        try {
            val dialog = onMain { FileChooserDialogBuilder(context).title("Files").dir(directory.path, directory.path).chooseFilesAndDirectories().multiChoice { }.build().also { it.show() } }
            use(dialog) {
                val boxes = awaitMain("the rows show") { descendants(dialog.view).filterIsInstance<CheckBox>().filter { it.isShown && it.width > 0 }.takeIf { it.size >= 2 } }
                capture(case, "file-chooser", dialog)
                for (box in boxes) {
                    val own = generateSequence(box.parent) { it.parent }.filterIsInstance<View>().firstNotNullOf { row ->
                        (row as? CardView)?.cardBackgroundColor?.defaultColor ?: (row.background as? android.graphics.drawable.ColorDrawable)?.color?.takeIf { Color.alpha(it) == 255 }
                            ?: case.background.takeIf { row === dialog.view }
                    }
                    for (state in listOf(CHECKED, UNCHECKED)) assertContrast("$case row on ${hex(own)}", choice(box, state), own, 3.0)
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun progressBarsStandOut() {
        eachCase(EXTREMES) { case, _, context ->
            val dialog = show(context) { title("Progress").progress(false, 100, true) }
            use(dialog) {
                onMain { dialog.applyProgressThemeColorTintLists(); dialog.setProgress(60) }
                val onGray = ColorUtils.adjustColorForContrast(context.getColor(R.color.dialog_progress_gray_background_tint), case.color, 2.3)
                val shown = onMain { dialog.progressBar!!.progressTintList!!.defaultColor }
                assertContrast("$case progress", shown, case.background, 3.0)
                if (contrast(onGray, case.background) >= 3.0) assertEquals("$case progress, which stood out before", hex(onGray), hex(shown))
                capture(case, "progress", dialog)
            }
            val spinner = onMain { ProgressBar(context).also { WizardUi.tintLoadingProgress(it) } }
            val page = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), case.color, 2.3)
            assertEquals("$case spinner of a page", hex(page), hex(onMain { spinner.indeterminateTintList!!.defaultColor }))
            val wizard = show(context) { title("Wizard").customView(spinner, false) }
            use(wizard) {
                awaitMain("the spinner is attached") { true.takeIf { spinner.isAttachedToWindow } }
                val color = onMain { spinner.indeterminateTintList!!.defaultColor }
                assertEquals("$case spinner", hex(ColorUtils.adjustColorForContrast(case.background, case.color, 3.0)), hex(color))
                assertContrast("$case spinner", color, case.background, 3.0)
            }
        }
    }

    @Test
    fun textsAndIconsInDialogsAreReadable() = eachCase { case, _, context ->
        val texts = LinkedHashMap<String, Int>()
        val icons = LinkedHashMap<String, Int>()
        onMain {
            texts["companion export"] = field(CompanionExportRowAdapter(context), "actionColor") as Int
            for ((owner, name) in listOf(
                "org.autojs.autojs.ui.settings.transfer.SettingsCategoryPickerStep\$CategoryAdapter" to "refineColor",
                "org.autojs.autojs.ui.settings.transfer.DeploymentConfirmStep\$ItemAdapter" to "actionColor",
            )) texts[name] = field(instance(owner, context), name) as Int
            icons["plugin details"] = colorOf(method(PluginInfoDialogManager, "buildDefaultDialogIconDrawable", context))
            val wizard = Class.forName("org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter").getDeclaredField("Companion").apply { isAccessible = true }.get(null)!!
            icons["plugin wizard"] = colorOf(method(wizard, "buildFallbackIcon", context))
        }
        val updates = onMain { PluginUpdateAllDialog.show(context, emptyList()) { } }
        onMain {
            texts["plugin updates"] = field(updates, "accent") as Int
            icons["plugin updates"] = colorOf((field(updates, "fallbackIcon\$delegate") as Lazy<*>).value as Drawable)
            (field(updates, "dialog") as? MaterialDialog)?.dismiss()
        }
        val manager = onMain { A11yServiceManagerDialog.show(context, AccessibilityTool(context)) }
        use(manager) {
            for (id in listOf(R.id.status_title, R.id.control_title, R.id.settings_title)) texts["manager ${name(id)}"] = onMain { manager.view.findViewById<TextView>(id).currentTextColor }
            for (id in listOf(R.id.status_refresh, R.id.control_more, R.id.settings_open)) icons["manager ${name(id)}"] = onMain { manager.view.findViewById<android.widget.ImageView>(id).imageTintList!!.defaultColor }
            capture(case, "a11y-manager", manager)
        }
        assertEquals("$case texts", emptyList<String>(), texts.filter { contrast(it.value, case.background) < 4.5 - TOLERANCE }.map { "${it.key} ${hex(it.value)}" })
        assertEquals("$case icons", emptyList<String>(), icons.filter { contrast(it.value, case.background) < 3.0 - TOLERANCE }.map { "${it.key} ${hex(it.value)}" })
    }

    // On pages, in the dialogs of scripts and in those of the editor. / 页面里, 脚本与编辑器的对话框里.

    @Test
    fun theControlsOfPagesKeepTheirColors() = eachCase { case, activity, context ->
        fun checkPage(stage: String) {
            val page = onMain {
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(gallery(context))
                    for (layout in DIALOG_LAYOUTS) addView(inflate(context, layout))
                }
            }
            val host = onMain { FrameLayout(activity).apply { addView(page) } }
            onMain { activity.addContentView(host, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
            try {
                val controls = controlsOf(page)
                awaitMain("the page is attached") { true.takeIf { controls.all { it.isAttachedToWindow } } }
                for (control in controls) assertPageColors("$case $stage", control, case, context)
            } finally {
                onMain { (host.parent as ViewGroup).removeView(host) }
            }
        }
        checkPage("before a dialog")
        // Drawables of the same resource share their state until one of them is changed. zh-CN: 同一资源的 drawable 在被修改之前共用状态.
        use(show(context) { customView(onMain { gallery(context) }, false) }) { checkPage("while a dialog shows") }
        checkPage("after a dialog")
    }

    @Test
    fun theDialogsOfScriptsKeepTheColorsOfPages() = withRuntime { runtime ->
        eachCase { case, _, context ->
            val builders = listOf<() -> MaterialDialog.Builder>({ BlockedMaterialDialog.Builder(context, runtime, null) }, { JsDialogBuilder(context, runtime) })
            for (builder in builders) {
                val content = onMain { gallery(context) }
                val dialog = onMain { builder().customView(content, false).build().also { it.show() } }
                use(dialog) {
                    for (control in controlsOf(content)) assertPageColors("$case script", control, case, context)
                }
            }
        }
    }

    @Test
    fun theDialogsOfTheEditorKeepTheirPalette() = eachCase { case, _, context ->
        val foreground = 0xffeeffff.toInt()
        val delegate = EditorMaterialDialogThemeDelegate()
        onMain { delegate.updatePalette(0xff263238.toInt(), foreground) }
        // The dialogs of the editor find their delegate in the context, as those of EditActivity do.
        // zh-CN: 编辑器的对话框从 context 中取得其委托, 与 EditActivity 的对话框相同.
        class EditorContext : ContextThemeWrapper(context, 0), MaterialDialogThemeOwner {
            override fun getMaterialDialogThemeDelegate() = delegate
        }
        val editor = EditorContext()
        val content = onMain { gallery(editor) }
        val plain = onMain { gallery(editor, plain = true) }
        val dialog = show(editor) { customView(LinearLayout(editor).apply { orientation = LinearLayout.VERTICAL; addView(content); addView(plain) }, false) }
        use(dialog) {
            awaitMain("the dialog shows") { true.takeIf { plain.isAttachedToWindow && plain.width > 0 } }
            instrumentation.waitForIdleSync()
            val (theme, other) = onMain { listOf(content, plain).map { root -> descendants(root).filter { it is CompoundButton || it is SeekBar } } }
            assertEquals(theme.size, other.size)
            for (view in controlsOf(content)) record("$case editor", view)
            for ((shown, expected) in theme.zip(other)) {
                val colors = listOf(shown, expected).map { view -> onMain { colorsOf(view) } }
                assertEquals("$case ${shown.javaClass.simpleName} of the editor", colors[1], colors[0])
                if (shown !is SeekBar) assertNear("$case ${shown.javaClass.simpleName}", foreground, parseColor(colors[0][0]) or -0x1000000)
            }
        }
    }

    private fun parseColor(hex: String) = hex.toLong(16).toInt()

    /** The colors of [view], checked and unchecked. zh-CN: [view] 的颜色, 选中与未选中. */
    private fun colorsOf(view: View): List<String> = when (view) {
        is SwitchCompat -> listOf(CHECKED, UNCHECKED).map { hex(view.thumbTintList?.getColorForState(it, 0) ?: colorOf(view.thumbDrawable, it)) }
        is CompoundButton -> listOf(CHECKED, UNCHECKED).map { hex(choice(view, it)) }
        is SeekBar -> listOf(view.thumbTintList, view.progressTintList).map { hex(it?.defaultColor ?: 0) }
        else -> error("${view.javaClass}")
    }

    // Inputs. / 输入框.

    @Test
    fun coloringAnInputColorsNoOtherInput() = onMainScenario { activity ->
        for (other in listOf(0xffff00ff.toInt(), 0xff00ffff.toInt())) {
            val before = onMain { parts(AppCompatEditText(activity)) }
            val colored = onMain { AppCompatEditText(activity).also { ThemeColorHelper.setColorPrimary(it, other, false) } }
            val after = onMain { parts(AppCompatEditText(activity)) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals("the input itself", List(4) { hex(other) }, onMain { parts(colored) })
                assertEquals("another one", before, after)
            } else {
                // Its cursor and handles are its own there: the platform has no setters. zh-CN: 平台没有设置方法, 其光标与手柄是它自己的.
                assertEquals("another one", before, after)
            }
            val text = onMain { TextView(activity).apply { setTextIsSelectable(true) }.also { ThemeColorHelper.setColorPrimary(it, other, false) } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals("the text itself", List(3) { hex(other) }, onMain { parts(text).drop(1) })
            }
            assertEquals("an input after a text", before, onMain { parts(AppCompatEditText(activity)) })
        }
    }

    @Test
    fun coloringATextInputLayoutColorsNoOtherInput() = onMainScenario { activity ->
        val before = onMain { parts(AppCompatEditText(activity)) }
        onMain { ThemeColorManager.setThemeColor(0xffff00ff.toInt()) }
        onMain { activity.setContentView(field(activity)) }
        instrumentation.waitForIdleSync()
        assertEquals(before, onMain { parts(AppCompatEditText(activity)) })
    }

    /** The colors of the cursor and of the handles of [view]. zh-CN: [view] 的光标与手柄的颜色. */
    private fun parts(view: TextView): List<String> {
        val drawables = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listOf(view.textCursorDrawable, view.textSelectHandle, view.textSelectHandleLeft, view.textSelectHandleRight)
        } else {
            listOf("mCursorDrawableRes", "mTextSelectHandleRes", "mTextSelectHandleLeftRes", "mTextSelectHandleRightRes").map { name ->
                val resource = TextView::class.java.getDeclaredField(name).apply { isAccessible = true }.getInt(view)
                androidx.core.content.ContextCompat.getDrawable(view.context, resource)
            }
        }
        return drawables.map { hex(colorOf(it!!) or -0x1000000) }
    }

    // Measuring. / 测量.

    /** What of [view] does not stand out from the dialog of [case]. zh-CN: [view] 中在 [case] 的对话框上看不清的部分. */
    private fun problemsInDialog(label: String, view: View, case: Case): List<String> {
        val colors = LinkedHashMap<String, Pair<Int, Double>>()
        onMain {
            when (view) {
                is SwitchCompat -> for ((name, state) in STATES) colors["switch $name"] = colorOf(view.thumbDrawable, state) to 3.0
                is CompoundButton -> for ((name, state) in STATES) colors["${view.javaClass.simpleName} $name"] = choice(view, state) to 3.0
                is SeekBar -> {
                    colors["thumb"] = view.thumbTintList!!.defaultColor to 3.0
                    colors["progress"] = view.progressTintList!!.defaultColor to 3.0
                }
                is TextInputLayout -> {
                    colors["label"] = view.hintTextColor!!.defaultColor to 4.5
                    view.editText?.let { for ((name, color) in inputColors(it)) colors[name] = color to 3.0 }
                }
                else -> error("${view.javaClass} is not measured")
            }
        }
        return colors.filter { contrast(it.value.first, case.background) < it.value.second - TOLERANCE }
            .map { (name, value) -> "$label $name ${hex(value.first)} ${"%.2f".format(java.util.Locale.ROOT, contrast(value.first, case.background))}" }
            .onEach { Log.i(TAG, "problem: $it") }
    }

    private fun assertPageColors(label: String, view: View, case: Case, context: Context) {
        record(label, view)
        val page = context.getColor(R.color.window_background)
        fun expected(contrast: Double, alpha: Double = 1.0) = ColorUtils.adjustColorForContrast(page, case.color, contrast, alpha)
        when (view) {
            is SwitchCompat -> {
                assertNear("$label switch", shadedThumb(expected(2.3)), onMain { colorOf(view.thumbDrawable, CHECKED) })
                val gray = onMain { if (ViewUtils.isLuminanceLight(expected(2.3))) 0xff616161.toInt() else Color.DKGRAY }
                assertNear("$label switch unchecked", shadedThumb(gray), onMain { colorOf(view.thumbDrawable, UNCHECKED) })
            }
            is CompoundButton -> {
                assertNear("$label ${view.javaClass.simpleName}", expected(2.3), choice(view, CHECKED))
                assertNear("$label ${view.javaClass.simpleName} unchecked", expected(1.9, 0.6), choice(view, UNCHECKED))
            }
            is SeekBar -> {
                assertEquals("$label slider", hex(expected(2.3)), hex(onMain { view.thumbTintList!!.defaultColor }))
                assertEquals("$label slider progress", hex(expected(1.9)), hex(onMain { view.progressTintList!!.defaultColor }))
            }
            is TextInputLayout -> {
                assertEquals("$label label", hex(expected(3.6)), hex(onMain { view.hintTextColor!!.defaultColor }))
                view.editText?.let { assertInput(label, it, expected(2.3), isOfPage = true) }
            }
            else -> error("${view.javaClass} is not measured")
        }
    }

    /** Notes every color of [view] for a comparison with another build (`dialogContents.record`). zh-CN: 记下 [view] 的各颜色, 供与另一构建比较. */
    private fun record(label: String, view: View) {
        val file = pageColors ?: return
        val colors = onMain {
            when (view) {
                is SwitchCompat -> STATES.map { (name, state) -> "$name ${hex(colorOf(view.thumbDrawable, state))} ${hex(colorOf(view.trackDrawable, state))}" }
                is CompoundButton -> STATES.map { (name, state) -> "$name ${hex(colorOf(CompoundButtonCompat.getButtonDrawable(view)!!, state))}" }
                is SeekBar -> listOf(view.thumbTintList, view.progressTintList).map { hex(it!!.defaultColor) }
                is TextInputLayout -> listOf("label ${hex(view.hintTextColor!!.defaultColor)}") +
                    view.editText?.takeIf { it.isLaidOut }?.let(::inputColors).orEmpty().map { (name, color) -> "$name ${hex(color)}" }
                else -> emptyList()
            }
        }
        val id = if (view.id == View.NO_ID) "" else view.resources.getResourceEntryName(view.id)
        file.appendText("$label ${view.javaClass.simpleName} $id: ${colors.joinToString()}\n")
    }

    private fun assertInput(label: String, input: EditText, color: Int, isOfPage: Boolean = false) {
        // On a page, a TextInputLayout tints the cursor itself and colors its input when that is laid out.
        // zh-CN: 在页面里, TextInputLayout 自行给光标着色, 并在输入框布局时给它着色.
        if (isOfPage && onMain { !input.isLaidOut }) return
        for ((name, shown) in onMain { inputColors(input) }) if (!isOfPage || name != "cursor") assertNear("$label $name", color, shown)
    }

    private fun inputColors(input: EditText): Map<String, Int> = buildMap {
        val tint = (input as? TintableBackgroundView)?.supportBackgroundTintList ?: input.backgroundTintList
        put("underline", tint?.getColorForState(FOCUSED, 0) ?: Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put("cursor", colorOf(input.textCursorDrawable!!))
            put("handle", colorOf(input.textSelectHandle!!))
            put("left handle", colorOf(input.textSelectHandleLeft!!))
            put("right handle", colorOf(input.textSelectHandleRight!!))
        }
    }

    /** How a switch draws [color]: multiplied with the near white of its thumb. zh-CN: 开关绘制 [color] 的结果: 与滑块图片的近白色相乘. */
    private fun shadedThumb(color: Int) = Color.rgb(Color.red(color) * 250 / 255, Color.green(color) * 250 / 255, Color.blue(color) * 250 / 255)

    /** The thumb of a switch that shows [control]: a little lighter where the shade would fall below the minimum. zh-CN: 显示 [control] 的开关滑块: 相乘后对比度不足时再亮一些. */
    private fun thumb(control: Int, case: Case): Int = shadedThumb(
        if (contrast(shadedThumb(control), case.background) >= 3.0) control else ColorUtils.adjustColorForContrast(case.background, case.color, 3.2),
    )

    private fun choice(button: CompoundButton, state: IntArray): Int = onMain { colorOf(CompoundButtonCompat.getButtonDrawable(button)!!, state) }

    private fun contrast(color: Int, background: Int) = ActionColorContrast.contrast(color, background)

    private fun assertContrast(label: String, color: Int, background: Int, minimum: Double) {
        val contrast = contrast(color, background)
        assertTrue("$label: ${hex(color)} on ${hex(background)} has $contrast", contrast >= minimum - TOLERANCE)
    }

    private fun assertNear(label: String, expected: Int, actual: Int) =
        assertTrue("$label: ${hex(actual)} instead of ${hex(expected)}", listOf(24, 16, 8, 0).all { abs((expected ushr it and 0xff) - (actual ushr it and 0xff)) <= 4 })

    /** The most opaque color [drawable] draws, in [state]. zh-CN: [drawable] 在 [state] 下绘制的最不透明的颜色. */
    private fun colorOf(drawable: Drawable, state: IntArray? = null): Int {
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 48
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 48
        val bitmap = createBitmap(width, height)
        val bounds = drawable.copyBounds()
        val shownState = drawable.state
        if (state != null) {
            drawable.state = state
            drawable.jumpToCurrentState()
        }
        drawable.setBounds(0, 0, width, height)
        drawable.draw(Canvas(bitmap))
        drawable.bounds = bounds
        if (state != null) {
            drawable.state = shownState
            drawable.jumpToCurrentState()
        }
        val pixels = IntArray(width * height).also { bitmap.getPixels(it, 0, width, 0, 0, width, height) }
        val opacity = pixels.maxOf(Color::alpha)
        return pixels.filter { Color.alpha(it) == opacity }.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    // Helpers. / 工具.

    private fun inflate(context: Context, layout: Int): View = LayoutInflater.from(context).inflate(layout, FrameLayout(context), false).apply {
        // Contents show some of their parts only at times. zh-CN: 内容中有的部分只在某些情况下显示.
        descendants(this).filter { it is ThemeColorMutable }.forEach { it.visibility = View.VISIBLE }
    }

    /** One control of each kind, checked and unchecked. zh-CN: 各种控件各一个, 含选中与未选中. */
    private fun gallery(context: Context, plain: Boolean = false): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        for (isChecked in listOf(true, false)) {
            val label = if (isChecked) "checked" else "unchecked"
            addView((if (plain) AppCompatCheckBox(context) else ThemeColorCheckBox(context)).apply { text = "Check box, $label"; this.isChecked = isChecked })
            addView((if (plain) AppCompatRadioButton(context) else ThemeColorRadioButton(context)).apply { text = "Choice, $label"; this.isChecked = isChecked })
            addView((if (plain) SwitchCompat(context) else ThemeColorSwitch(context)).apply { text = "Switch, $label"; this.isChecked = isChecked })
        }
        addView((if (plain) AppCompatSeekBar(context) else ThemeColorSeekBar(context)).apply { max = 100; progress = 60 })
        if (!plain) addView(field(context))
    }

    private fun field(context: Context): View = ThemeColorTextInputLayout(context).apply {
        hint = "Label"
        addView(TextInputEditText(context).apply { setText("Input") })
    }

    private class Rows(private val context: Context, private val layout: Int) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var count = 0
        override fun getItemCount() = count
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(LayoutInflater.from(context).inflate(layout, parent, false)) {}
    }

    private fun descendants(root: View): List<View> = listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { descendants(root.getChildAt(it)) } else emptyList()

    /** The controls in [root] that color themselves by the theme color. zh-CN: [root] 中自行按主题色着色的控件. */
    private fun controlsOf(root: View): List<View> = onMain {
        descendants(root).filter { it is ThemeColorMutable && (it is CompoundButton || it is SeekBar || it is TextInputLayout) }
    }

    private fun name(id: Int) = target.resources.getResourceEntryName(id)

    private fun field(owner: Any, name: String): Any? =
        generateSequence<Class<*>>(owner.javaClass) { it.superclass }.firstNotNullOf { type -> type.declaredFields.firstOrNull { it.name == name } }.apply { isAccessible = true }.get(owner)

    private fun method(owner: Any, name: String, context: Context): Drawable =
        owner.javaClass.declaredMethods.single { it.name == name }.apply { isAccessible = true }.invoke(owner, context) as Drawable

    /** An instance whose callbacks are not used. zh-CN: 不使用其回调的实例. */
    private fun instance(type: String, context: Context): Any {
        val constructor = Class.forName(type).declaredConstructors.single { it.parameterTypes.firstOrNull() == Context::class.java }.apply { isAccessible = true }
        val arguments = constructor.parameterTypes.map { parameter ->
            if (parameter == Context::class.java) context else Proxy.newProxyInstance(parameter.classLoader, arrayOf(parameter)) { _, _, _ -> null }
        }
        return constructor.newInstance(*arguments.toTypedArray())
    }

    private fun eachCase(cases: List<Case> = CASES, block: (Case, AppCompatActivity, Context) -> Unit) = onMainScenario { activity ->
        everyCase(cases) { case ->
            onMain { ThemeColorManager.setThemeColor(case.color) }
            block(case, activity, context(activity, case.night))
        }
    }

    /** Runs [block] for every case, so that a problem of one does not hide those of the others. zh-CN: 对每个情形都运行 [block], 一个情形的问题不会掩盖其他情形的. */
    private fun everyCase(cases: List<Case>, block: (Case) -> Unit) {
        val problems = cases.mapNotNull { case ->
            Log.i(TAG, "case $case")
            try {
                block(case)
                null
            } catch (e: AssertionError) {
                e
            }
        }
        problems.firstOrNull()?.let { first ->
            if (problems.size > 1) throw AssertionError("${problems.size} of ${cases.size} cases: ${problems.joinToString("\n") { it.message.orEmpty() }}", first)
            throw first
        }
    }

    /** Like [eachCase], in an activity that is in the mode of the case itself. zh-CN: 同 [eachCase], 活动自身处于该情形的模式. */
    private fun inActivityOfEachCase(block: (Case, AppCompatActivity) -> Unit) {
        everyCase(CASES) { case ->
            onMain { ThemeColorManager.setThemeColor(case.color) }
            ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
                scenario.onActivity { it.delegate.localNightMode = if (case.night) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO }
                instrumentation.waitForIdleSync()
                val activity = AtomicReference<AppCompatActivity>()
                awaitMain("the activity is in the mode") { true }
                scenario.onActivity { activity.set(it) }
                block(case, activity.get())
            }
        }
    }

    private fun onMainScenario(block: (AppCompatActivity) -> Unit) = ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
        val activity = AtomicReference<AppCompatActivity>()
        scenario.onActivity { activity.set(it) }
        block(activity.get())
    }

    /** The theme of the app in the given night mode, on [activity] (dialogs need a window). zh-CN: 指定夜间模式的应用主题. */
    private fun context(activity: AppCompatActivity, night: Boolean): Context {
        val configuration = Configuration(activity.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            // Resources of equal configurations are shared, so that a dialog that changes its own would change later ones.
            // zh-CN: 配置相同的资源是共享的, 否则改了自身资源的对话框会影响后面的.
            fontScale = 1f + ++contexts / 1000f
        }
        return object : ContextThemeWrapper(activity, R.style.AppTheme) {}.apply { applyOverrideConfiguration(configuration) }
    }

    /** Runs [block] with the runtime of a running script. zh-CN: 用一个正在运行的脚本的运行时执行 [block]. */
    private fun withRuntime(block: (ScriptRuntime) -> Unit) {
        val directory = File(target.cacheDir, "dialog-contents-${UUID.randomUUID()}").apply { check(mkdirs()) }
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

    private fun show(context: Context, configure: MaterialDialog.Builder.() -> Unit): MaterialDialog =
        onMain { MaterialDialog.Builder(context).apply(configure).show() }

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
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return block()
        val result = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }

    /** Copies the window of the dialog to a file of the cache directory. zh-CN: 把对话框的窗口保存为缓存目录中的文件. */
    @SuppressLint("NewApi")
    private fun capture(case: Case, name: String, dialog: Dialog) {
        if (!screenshots || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        SystemClock.sleep(700)
        val thread = HandlerThread("capture").apply { start() }
        val window = dialog.window!!
        val bitmap = createBitmap(window.decorView.width, window.decorView.height)
        val result = AtomicReference<Int>()
        val latch = CountDownLatch(1)
        PixelCopy.request(window, bitmap, { result.set(it); latch.countDown() }, Handler(thread.looper))
        assumeTrue("PixelCopy", latch.await(5, TimeUnit.SECONDS) && result.get() == PixelCopy.SUCCESS)
        thread.quitSafely()
        val directory = File(target.cacheDir, "dialog-content-screenshots").apply { mkdirs() }
        File(directory, "$name-$case.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        const val TAG = "DialogContentColors"
        const val TOLERANCE = 0.005
        const val LIGHT = -0x2153
        const val DARK = -0xd9cdc8
        const val BLACK = -0x1000000
        const val DARK_DIALOG = -0xbdbdbe
        val CHECKED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
        val UNCHECKED = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_checked)
        val STATES = mapOf("checked" to CHECKED, "unchecked" to intArrayOf(android.R.attr.state_enabled))
        val FOCUSED = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused)
        val CASES = listOf(false, true).flatMap { night -> listOf(LIGHT, DARK).map { Case(it, night) } }
        val EXTREMES = CASES + listOf(Case(BLACK, true), Case(Color.WHITE, false))

        /** The layouts of dialogs (and of their rows) with theme color widgets. zh-CN: 含主题色控件的对话框布局 (与其行布局). */
        val DIALOG_LAYOUTS = listOf(
            R.layout.dialog_console_settings,
            R.layout.a11y_service_manager_switch_item,
            R.layout.dialog_class_search,
            R.layout.dialog_companion_export_form,
            R.layout.item_companion_export_row,
            R.layout.dialog_explorer_pdf_searchable,
            R.layout.dialog_scheduled_restart_settings,
            R.layout.dialog_screen_capture_request_delay_settings,
            R.layout.dialog_script_loop,
            R.layout.dialog_settings_password,
            R.layout.dialog_text_size_settings,
            R.layout.item_plugin_instruction_code_block,
            R.layout.permission_wizard_item,
            R.layout.plugin_install_wizard_header_item,
            R.layout.plugin_install_wizard_plugin_item,
            R.layout.plugin_update_all_item,
            R.layout.pref_working_directory,
            R.layout.settings_category_picker_item,
            R.layout.shortcut_create_dialog,
        )

        fun hex(color: Int): String = Integer.toHexString(color)
    }
}
