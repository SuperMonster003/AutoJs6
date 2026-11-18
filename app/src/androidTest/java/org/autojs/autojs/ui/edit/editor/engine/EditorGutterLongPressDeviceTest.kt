package org.autojs.autojs.ui.edit.editor.engine

import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.editor.AceEditorPluginStateMonitor
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.edit.debug.EditorBreakpointDialogs
import org.autojs.autojs.ui.edit.debug.EditorBreakpointStore
import org.autojs.autojs6.R
import org.autojs.plugin.editor.api.EditorPluginContract
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device check of long presses on line numbers (3-Probe Debugger P8.6), with touches injected where a finger would rest:
 * the native editor opens the breakpoint menu of the pressed line; the Ace editor does the same with an Ace Editor plugin
 * from 2.51.0 (versionCode 426), which reports the long press because this host lists the callback, while an earlier
 * plugin keeps its former behavior (nothing happens); with either plugin a tap on a line number still toggles its
 * breakpoint and the "Edit breakpoint..." entry still opens the menu of the line of the cursor. A finger resting at the left
 * edge of the code keeps the drawer from peeking, and a swipe from there still opens it (Q198 A). A held touch whose events
 * arrive only with the lift (as ColorOS delivers touches near a side edge) is a long press too (Q199 A).
 * Each case logs one line under the tag AutoJs6GutterLongPress. Run with the argument gutterShots=<prefix> to also save
 * screenshots as /data/local/tmp/probe-ace-gutter-<prefix>-*.png.
 * zh-CN: 行号长按的设备检查 (3-Probe Debugger P8.6), 在手指会停留的位置注入触摸: 原生编辑器打开被按行的断点菜单; Ace 编辑器在 Ace Editor 插件
 * 2.51.0 (versionCode 426) 起同样打开 (本宿主列出了该回调, 插件因此上报长按), 更早的插件保持原有行为 (什么都不发生); 两种插件下点按行号仍切换断点,
 * "编辑断点..." 仍打开光标所在行的菜单. 停在代码左缘的手指不让抽屉探出, 从那里滑动仍打开抽屉 (Q198 A). 事件到抬起时才一起送达的按住 (ColorOS
 * 对屏幕侧边附近的触摸就是这样送达的) 也算长按 (Q199 A). 每项在标签 AutoJs6GutterLongPress 下记一行. 带参数 gutterShots=<前缀> 运行时另存截图为
 * /data/local/tmp/probe-ace-gutter-<前缀>-*.png.
 */
class EditorGutterLongPressDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = EditorBreakpointStore.get(context)
    private val originalEnginePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE)
    private val originalSelectionModePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
    private val originalPluginEnabled = PluginEnableStore.isEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, defaultEnabled = true)
    private lateinit var directory: File
    private lateinit var script: File
    private var activity: EditActivity? = null

    @Before
    fun setUp() {
        // Connects the UiAutomation before any window shows (see the AVD notes of the host). zh-CN: 在任何窗口出现前连接 UiAutomation.
        instrumentation.uiAutomation
        directory = File(context.cacheDir, "editor-gutter-long-press-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        script = File(directory, "gutter-long-press.js")
        script.writeText((1..30).joinToString("") { "var value$it = alpha + beta; // line $it\n" })
    }

    @After
    fun tearDown() {
        closeEditor()
        val editor = Pref.get().edit()
        originalEnginePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE)
        originalSelectionModePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
        editor.commit()
        setPluginEnabled(originalPluginEnabled)
        onMain { store.clear(source()) }
        directory.deleteRecursively()
    }

    @Test
    fun nativeEditorOpensTheMenuOfThePressedLine() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        val editorView = launchEditor(EditorEngineType.NATIVE)
        longPress(nativeGutterPoint(editorView, LINE_PRESSED))
        val menu = menuOf(LINE_PRESSED)
        record(true, "native long press opens the menu", "line=$LINE_PRESSED")
        val toggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null }
        record(!toggled, "native long press toggles nothing", "breakpoint=$toggled")
        assertTrue("the long press toggled the breakpoint", !toggled)
        shot("native-menu")
        clickIn(menu, context.getString(R.string.text_editor_breakpoint_add))
        waitUntil("the breakpoint of the menu is added") { onMain { store.breakpoint(source(), LINE_PRESSED) != null } }
        record(true, "native menu adds the breakpoint", "line=$LINE_PRESSED")
        // A tap still toggles. zh-CN: 点按仍然切换.
        val tapPoint = nativeGutterPoint(editorView, LINE_TAPPED)
        tap(tapPoint)
        waitUntil("a tap on a native line number toggles its breakpoint") { onMain { store.breakpoint(source(), LINE_TAPPED) != null } }
        record(true, "native tap toggles the breakpoint", "line=$LINE_TAPPED")
    }

    @Test
    fun aceEditorFollowsThePlugin() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        val pluginVersion = pluginVersionCode()
        assumeTrue("the Ace Editor plugin is not installed", pluginVersion != null)
        val reports = pluginVersion!! >= FIRST_PLUGIN_VERSION_CODE
        setPluginEnabled(true)
        val editorView = launchEditor(EditorEngineType.ACE)
        val webView = onMain { editorView.editor.inputView as WebView }
        record(true, "Ace editor plugin", "versionCode=$pluginVersion reportsLongPress=$reports")

        // The left quarter of the line number: inside the edge zone of the drawer (Q198 A). zh-CN: 行号的左四分之一: 在抽屉的边缘区内 (Q198 A).
        longPress(aceGutterPoint(webView, LINE_PRESSED, LEFT_QUARTER))
        if (reports) {
            val menu = menuOf(LINE_PRESSED)
            record(true, "Ace long press opens the menu", "line=$LINE_PRESSED")
            val toggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null || editorView.editor.breakpointsSnapshot.any { it.line == LINE_PRESSED - 1 } }
            record(!toggled, "Ace long press toggles nothing", "breakpoint=$toggled")
            assertTrue("the long press toggled the breakpoint", !toggled)
            shot("ace-menu")
            clickIn(menu, context.getString(R.string.text_editor_breakpoint_add))
            waitUntil("the breakpoint of the menu reaches the Ace gutter") {
                onMain { store.breakpoint(source(), LINE_PRESSED) != null && editorView.editor.breakpointsSnapshot.any { it.line == LINE_PRESSED - 1 && it.enabled } }
            }
            record(true, "Ace menu adds the breakpoint", "line=$LINE_PRESSED")
        } else {
            // An earlier plugin: the held touch does nothing, as before. zh-CN: 较早的插件: 按住什么都不做, 与以前相同.
            SystemClock.sleep(2_000L)
            val opened = breakpointMenu() != null
            val toggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null }
            shot("ace-earlier-plugin-held")
            record(!opened && !toggled, "Ace long press with an earlier plugin does nothing", "menu=$opened breakpoint=$toggled")
            assertTrue("an earlier plugin opened a menu", !opened)
            assertTrue("an earlier plugin toggled the breakpoint", !toggled)
        }

        // A tap still toggles. zh-CN: 点按仍然切换.
        tap(aceGutterPoint(webView, LINE_TAPPED))
        waitUntil("a tap on a line number toggles its breakpoint") {
            onMain { store.breakpoint(source(), LINE_TAPPED) != null && editorView.editor.breakpointsSnapshot.any { it.line == LINE_TAPPED - 1 } }
        }
        val tapMenu = breakpointMenu() != null
        record(!tapMenu, "Ace tap toggles the breakpoint", "line=$LINE_TAPPED menu=$tapMenu")
        assertTrue("a tap opened a menu", !tapMenu)

        // The entry of the menu (what "Edit breakpoint..." in the "Debug" menu calls). zh-CN: 菜单入口 ("调试" 菜单的 "编辑断点..." 调用的就是它).
        onMain {
            editorView.editor.jumpTo(LINE_MENU - 1, 0)
            editorView.showBreakpointMenuAtCursor()
        }
        val menu = menuOf(LINE_MENU)
        record(true, "Ace edit breakpoint entry opens the menu", "line=$LINE_MENU")
        clickIn(menu, context.getString(R.string.dialog_button_cancel))
        waitUntil("the menu closes") { onMain { !menu.isShown } }
    }

    /**
     * Q198 A: a finger resting at the left edge of the code does not make the drawer peek, and a swipe from there still
     * opens the drawer. The events go straight to the editor view (both test devices use gesture navigation, whose back
     * gesture would take an injected swipe from the edge).
     * zh-CN: Q198 A: 停在代码左缘的手指不让抽屉探出, 从那里滑动仍打开抽屉. 事件直接交给编辑器视图 (两台测试设备都用手势导航, 其返回手势会拿走
     * 从边缘注入的滑动).
     */
    @Test
    fun aRestingFingerKeepsTheDrawerAndASwipeOpensIt() {
        val editorView = launchEditor(EditorEngineType.NATIVE)
        val drawer = onMain { activity!!.findViewById<DrawerLayout>(R.id.drawer_layout) }
        val density = context.resources.displayMetrics.density
        val start = onMain {
            val location = IntArray(2).also(editorView.editor.view::getLocationOnScreen)
            floatArrayOf(location[0] + 6 * density, location[1] + editorView.editor.view.height / 2f)
        }
        val origin = onMain { IntArray(2).also(editorView::getLocationOnScreen) }
        val downTime = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, start[1], 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            event.offsetLocation(-origin[0].toFloat(), -origin[1].toFloat())
            onMain { editorView.dispatchTouchEvent(event) }
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, start[0])
        SystemClock.sleep(400L)
        val peeked = onMain { drawer.isDrawerVisible(GravityCompat.START) }
        record(!peeked, "resting finger keeps the drawer closed", "visible=$peeked after 400 ms")
        assertTrue("the drawer peeked under a resting finger", !peeked)
        val width = context.resources.displayMetrics.widthPixels
        for (step in 1..20) {
            send(MotionEvent.ACTION_MOVE, start[0] + width * 0.6f * step / 20f)
            SystemClock.sleep(16L)
        }
        send(MotionEvent.ACTION_UP, start[0] + width * 0.6f)
        waitUntil("a swipe from the edge opens the drawer", 3_000) { onMain { drawer.isDrawerOpen(GravityCompat.START) } }
        record(true, "swipe from the edge opens the drawer", "open=true")
        onMain { drawer.closeDrawer(GravityCompat.START, false) }
        waitUntil("the drawer closes") { onMain { !drawer.isDrawerVisible(GravityCompat.START) } }
    }

    /**
     * Q199: a touch held on a line number whose events arrive only with the lift, keeping their times (ColorOS under
     * gesture navigation delivers touches that start near a side edge that way), opens the menu of the line on the lift
     * and toggles nothing: in the native editor, and in the Ace editor with a plugin from 2.51.0 (an earlier plugin does
     * nothing, as for any held touch). The down and the up, 1.5 s apart in time, go straight to the editor view one after
     * the other, so the check runs on any device.
     * zh-CN: Q199: 按住行号, 但事件到抬起时才一起送达且保留原来时间的触摸 (ColorOS 手势导航下从屏幕侧边附近开始的触摸就是这样送达的), 在抬起时
     * 打开该行的菜单, 不切换断点: 原生编辑器如此, Ace 编辑器在插件 2.51.0 起如此 (更早的插件与按住时一样什么都不做). 时间相隔 1.5 s 的按下与抬起
     * 依次直接交给编辑器视图, 所以任何设备上都能检查.
     */
    @Test
    fun aTouchDeliveredLateIsALongPress() {
        val native = launchEditor(EditorEngineType.NATIVE)
        lateTouch(native, nativeGutterPoint(native, LINE_PRESSED))
        val nativeMenu = menuOf(LINE_PRESSED)
        val nativeToggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null }
        record(!nativeToggled, "native touch delivered late opens the menu", "line=$LINE_PRESSED breakpoint=$nativeToggled")
        assertTrue("the late native touch toggled the breakpoint", !nativeToggled)
        clickIn(nativeMenu, context.getString(R.string.dialog_button_cancel))
        waitUntil("the menu closes") { onMain { !nativeMenu.isShown } }
        closeEditor()

        val pluginVersion = pluginVersionCode()
        assumeTrue("the Ace Editor plugin is not installed", pluginVersion != null)
        val reports = pluginVersion!! >= FIRST_PLUGIN_VERSION_CODE
        setPluginEnabled(true)
        val ace = launchEditor(EditorEngineType.ACE)
        val webView = onMain { ace.editor.inputView as WebView }
        lateTouch(ace, aceGutterPoint(webView, LINE_PRESSED, LEFT_QUARTER))
        if (reports) {
            val aceMenu = menuOf(LINE_PRESSED)
            val aceToggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null || ace.editor.breakpointsSnapshot.any { it.line == LINE_PRESSED - 1 } }
            record(!aceToggled, "Ace touch delivered late opens the menu", "versionCode=$pluginVersion line=$LINE_PRESSED breakpoint=$aceToggled")
            assertTrue("the late Ace touch toggled the breakpoint", !aceToggled)
            clickIn(aceMenu, context.getString(R.string.dialog_button_cancel))
            waitUntil("the menu closes") { onMain { !aceMenu.isShown } }
        } else {
            SystemClock.sleep(2_000L)
            val opened = breakpointMenu() != null
            val toggled = onMain { store.breakpoint(source(), LINE_PRESSED) != null }
            record(!opened && !toggled, "Ace touch delivered late with an earlier plugin does nothing", "versionCode=$pluginVersion menu=$opened breakpoint=$toggled")
            assertTrue("an earlier plugin opened a menu", !opened)
            assertTrue("an earlier plugin toggled the breakpoint", !toggled)
        }
    }

    // region Editor

    private fun source() = DebugSourceNames.normalize(script.path)

    private fun pluginVersionCode(): Long? = runCatching {
        context.packageManager.getPackageInfo(EditorPluginContract.DEFAULT_PACKAGE_NAME, 0).longVersionCode
    }.getOrNull()

    private fun setPluginEnabled(enabled: Boolean) {
        onMain {
            PluginEnableStore.setEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, enabled)
            AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PLUGIN_STATE_CHANGED)
        }
        instrumentation.waitForIdleSync()
    }

    private fun launchEditor(type: EditorEngineType): EditorView {
        if (type == EditorEngineType.ACE) {
            onMain { EditorEnginePreferences.selectByUser(context, EditorEngineType.ACE) }
        } else {
            EditorEnginePreferences.set(type)
        }
        val intent = Intent(context, EditActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EditorView.EXTRA_PATH, script.absolutePath)
            .putExtra(EditorView.EXTRA_NAME, script.nameWithoutExtension)
        val monitor = instrumentation.addMonitor(EditActivity::class.java.name, null, false)
        try {
            context.startActivity(intent)
            activity = instrumentation.waitForMonitorWithTimeout(monitor, 45_000) as? EditActivity
            assertNotNull("EditActivity did not launch", activity)
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        instrumentation.waitForIdleSync()
        val editorView = onMain { activity!!.findViewById<EditorView>(R.id.editor_view) }
        waitUntil("the $type editor is ready with the script", 30_000) {
            onMain {
                editorView.editor.engineType == type &&
                    editorView.editor.isReady &&
                    !editorView.editor.isLoadingText &&
                    editorView.editor.textSnapshot == script.readText()
            }
        }
        // Lets the first frames settle (the Ace page lays out its gutter after the text arrives). zh-CN: 等首帧稳定 (Ace 页面在文本到达后才排好行号栏).
        SystemClock.sleep(1_000L)
        instrumentation.waitForIdleSync()
        return editorView
    }

    private fun closeEditor() {
        breakpointMenu()?.let { menu -> onMain { menu.findViewByText(context.getString(R.string.dialog_button_cancel))?.performClick() } }
        activity?.let { launched ->
            onMain { if (!launched.isDestroyed) launched.finishAndRemoveTask() }
            instrumentation.waitForIdleSync()
            waitUntil("the editor closes", 10_000) { launched.isDestroyed }
            SystemClock.sleep(300)
        }
        activity = null
    }

    // endregion

    // region Touch

    // The middle of the line number of [line] (1-based) of the native editor. zh-CN: 原生编辑器第 [line] 行 (从 1 开始) 行号的中点.
    private fun nativeGutterPoint(editorView: EditorView, line: Int): FloatArray = onMain {
        val text = editorView.editor.inputView as TextView
        val layout = text.layout
        val location = IntArray(2).also(text::getLocationOnScreen)
        val top = layout.getLineTop(line - 1)
        val bottom = layout.getLineBottom(line - 1)
        // The view finds the line with layout.getLineForVertical(event.y), so the y of the layout is the y of the view.
        // zh-CN: 视图用 layout.getLineForVertical(event.y) 找行, 所以布局的 y 就是视图的 y.
        floatArrayOf(location[0] + text.paddingLeft / 2f, location[1] + (top + bottom) / 2f)
    }

    // The middle of the line number of [line] (1-based) of the Ace gutter, in the page of the plugin.
    // zh-CN: Ace 行号栏第 [line] 行 (从 1 开始) 行号的中点, 取自插件的页面.
    private fun aceGutterPoint(webView: WebView, line: Int, across: Double = 0.5): FloatArray {
        val css = JSONObject(
            evaluateString(
                webView,
                "JSON.stringify((function() { try { var r = window.editor.renderer; var g = r.\$gutter.getBoundingClientRect(); " +
                    "var p = r.textToScreenCoordinates(${line - 1}, 0); " +
                    "return { x: g.left + g.width * $across, y: p.pageY + r.lineHeight / 2, w: g.width, dpr: window.devicePixelRatio }; " +
                    "} catch (e) { return { error: String(e) }; } })())",
            ),
        )
        assertTrue("no Ace gutter: $css", !css.has("error") && css.getDouble("w") > 0)
        val location = IntArray(2)
        onMain { webView.getLocationOnScreen(location) }
        val dpr = css.getDouble("dpr")
        return floatArrayOf((location[0] + css.getDouble("x") * dpr).toFloat(), (location[1] + css.getDouble("y") * dpr).toFloat())
    }

    // Well past the 500 ms of the Ace page and the long press timeout of the native editor. zh-CN: 远超 Ace 页面的 500 ms 与原生编辑器的长按时限.
    private fun longPress(point: FloatArray) = touch(point, 1_500L)

    private fun tap(point: FloatArray) = touch(point, 40L)

    // A down and an up 1.5 s apart in time, given to the editor view together (Q199). zh-CN: 时间相隔 1.5 s 的按下与抬起, 一起交给编辑器视图 (Q199).
    private fun lateTouch(editorView: EditorView, point: FloatArray) {
        val origin = onMain { IntArray(2).also(editorView::getLocationOnScreen) }
        val now = SystemClock.uptimeMillis()
        val downTime = now - 1_500L
        for ((action, eventTime) in listOf(MotionEvent.ACTION_DOWN to downTime, MotionEvent.ACTION_UP to now)) {
            val event = MotionEvent.obtain(downTime, eventTime, action, point[0] - origin[0], point[1] - origin[1], 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                onMain { editorView.dispatchTouchEvent(event) }
            } finally {
                event.recycle()
            }
        }
        instrumentation.waitForIdleSync()
    }

    private fun touch(point: FloatArray, holdMs: Long) {
        val downTime = SystemClock.uptimeMillis()
        inject(downTime, downTime, MotionEvent.ACTION_DOWN, point)
        SystemClock.sleep(holdMs)
        inject(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, point)
        instrumentation.waitForIdleSync()
    }

    private fun inject(downTime: Long, eventTime: Long, action: Int, point: FloatArray) {
        val event = MotionEvent.obtain(downTime, eventTime, action, point[0], point[1], 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        try {
            assertTrue("the touch was not injected", instrumentation.uiAutomation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
    }

    // endregion

    // region Dialogs

    // The breakpoint menu of [line], found among the windows of this process (API 29). zh-CN: 在本进程的窗口中查找第 [line] 行的断点菜单 (API 29).
    private fun menuOf(line: Int): View {
        val title = EditorBreakpointDialogs.titleOf(context, source(), line)
        val found = AtomicReference<View>()
        waitUntil("the breakpoint menu of line $line shows", 5_000, detail = { "shown: ${breakpointMenuTitle()}" }) {
            onMain { dialogs().lastOrNull { root -> root.findViewByText(title) != null }?.also(found::set) != null }
        }
        return found.get()
    }

    private fun breakpointMenu(): View? = onMain {
        val add = context.getString(R.string.text_editor_breakpoint_add)
        val edit = context.getString(R.string.text_editor_breakpoint_edit)
        dialogs().lastOrNull { root -> root.findViewByText(add) != null || root.findViewByText(edit) != null }
    }

    private fun breakpointMenuTitle(): String = breakpointMenu()?.let { menu ->
        onMain { menu.descendants().filterIsInstance<TextView>().firstOrNull()?.text?.toString() }
    } ?: "none"

    private fun dialogs(): List<View> = android.view.inspector.WindowInspector.getGlobalWindowViews()
        .filter { root -> root.isShown && root !== activity?.window?.decorView }

    private fun clickIn(root: View, text: String) {
        onMain {
            var view: View? = root.findViewByText(text)
            while (view != null && !view.isClickable) view = view.parent as? View
            assertNotNull("nothing clickable holds \"$text\"", view)
            view!!.performClick()
        }
        instrumentation.waitForIdleSync()
    }

    private fun View.findViewByText(text: String): View? = descendants().firstOrNull { it is TextView && it.text?.toString() == text }

    private fun View.descendants(): Sequence<View> = sequence {
        yield(this@descendants)
        if (this@descendants is ViewGroup) {
            for (i in 0 until childCount) yieldAll(getChildAt(i).descendants())
        }
    }

    // endregion

    // region Utilities

    private fun record(passed: Boolean, name: String, detail: String) {
        Log.i(TAG, "${if (passed) "PASS" else "FAIL"} $name: $detail")
    }

    // The shell of the UiAutomation writes the screenshot, so adb can pull it. zh-CN: 由 UiAutomation 的 shell 写截图, 以便 adb 拉取.
    private fun shot(name: String) {
        val prefix = InstrumentationRegistry.getArguments().getString("gutterShots")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) } ?: return
        instrumentation.waitForIdleSync()
        SystemClock.sleep(600L)
        val path = "/data/local/tmp/probe-ace-gutter-$prefix-$name.png"
        instrumentation.uiAutomation.executeShellCommand("screencap -p $path").use { descriptor ->
            java.io.FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
        }
        Log.i(TAG, "screenshot $path")
    }

    private fun evaluateString(webView: WebView, script: String): String {
        val result = AtomicReference<String>()
        val completed = CountDownLatch(1)
        onMain {
            webView.evaluateJavascript(script) { raw ->
                result.set(raw)
                completed.countDown()
            }
        }
        assertTrue("Ace JavaScript evaluation timed out", completed.await(15, TimeUnit.SECONDS))
        return JSONTokener(result.get().orEmpty()).nextValue() as? String ?: ""
    }

    private fun waitUntil(message: String, timeoutMs: Long = 10_000, detail: (() -> String)? = null, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val result = try {
                condition()
            } catch (throwable: Throwable) {
                lastError = throwable
                false
            }
            if (result) return
            SystemClock.sleep(50)
        }
        val state = detail?.let { runCatching(it).getOrElse { error -> error.javaClass.simpleName } }?.let { " ($it)" }.orEmpty()
        lastError?.let { throw AssertionError("$message$state: ${it.message}", it) }
        fail(message + state)
    }

    private fun <T> onMain(block: () -> T): T {
        val value = AtomicReference<T>()
        val error = AtomicReference<Throwable>()
        instrumentation.runOnMainSync {
            try {
                value.set(block())
            } catch (throwable: Throwable) {
                error.set(throwable)
            }
        }
        error.get()?.let { throw it }
        return value.get()
    }

    private class StoredString(private val present: Boolean, private val value: String?) {
        fun restore(editor: SharedPreferences.Editor, key: String) {
            if (present) editor.putString(key, value) else editor.remove(key)
        }

        companion object {
            fun capture(key: String) = Pref.get().let { StoredString(it.contains(key), it.getString(key, null)) }
        }
    }

    // endregion

    private companion object {
        const val TAG = "AutoJs6GutterLongPress"
        const val LINE_PRESSED = 3
        const val LINE_TAPPED = 6
        const val LINE_MENU = 9
        const val LEFT_QUARTER = 0.25

        // The first Ace Editor plugin that reports long presses on line numbers (2.51.0). zh-CN: 首个上报行号长按的 Ace Editor 插件 (2.51.0).
        const val FIRST_PLUGIN_VERSION_CODE = 426L
    }
}
