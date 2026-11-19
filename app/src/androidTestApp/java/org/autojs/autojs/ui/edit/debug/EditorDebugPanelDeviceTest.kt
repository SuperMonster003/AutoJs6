package org.autojs.autojs.ui.edit.debug

import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleImpl
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugThreadRole
import org.autojs.autojs.core.debug.DebugThreadState
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineType
import org.autojs.autojs.ui.edit.toolbar.DebugToolbarFragment
import org.autojs.autojs.ui.edit.toolbar.NormalToolbarFragment
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Device acceptance of the debug panel of the editor (3-Probe Debugger ROADMAP P8.1 - P8.4), through its own views where
 * a user would act: the panel shows only while debugging, takes three heights by drag and keeps them across rotation; the
 * variables expand and change; watches are added, refreshed, removed and kept; threads and frames switch the context; a
 * frame in another file shows that file read-only; the breakpoint list enables, disables, removes and jumps; conditional
 * breakpoints and log points work; breakpoints are still there when the file opens again. Data breakpoints (P10.2e) are set
 * from the variables, listed, edited, disabled and removed, stop after a write with the change in the summary row, and are
 * marked gone when their frame exits.
 * Run with the argument p8Shots=<prefix> to also save screenshots (light and dark) as /data/local/tmp/probe-p8-panel-<prefix>-*.png.
 * zh-CN: 编辑器调试面板的设备验收 (3-Probe Debugger ROADMAP P8.1 - P8.4), 尽量经由用户会操作的界面: 面板只在调试时出现, 可拖拽三档并在旋转后保持;
 * 变量可展开与改值; 监视可添加, 刷新, 移除并被保存; 线程与帧切换上下文; 其他文件中的帧只读显示该文件; 断点列表可启用, 停用, 删除与跳转;
 * 条件断点与日志点生效; 重新打开文件后断点仍在. 数据断点 (P10.2e) 从变量设置, 可列出, 编辑, 停用与删除, 写入后停下并在摘要行写明改变, 所在帧退出后标为失效.
 * 带参数 p8Shots=<前缀> 运行时另存截图 (浅色与深色) 为 /data/local/tmp/probe-p8-panel-<前缀>-*.png.
 */
class EditorDebugPanelDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = EditorBreakpointStore.get(context)
    private val originalEnginePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE)
    private val originalSelectionModePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
    private val originalPanelLevel = store.panelLevel
    private lateinit var directory: File
    private lateinit var script: File
    private lateinit var report: File
    private val sources = LinkedHashSet<String>()
    private var activity: EditActivity? = null

    @Before
    fun setUp() {
        // Connects the UiAutomation before any window shows (see the AVD notes of the host). zh-CN: 在任何窗口出现前连接 UiAutomation.
        instrumentation.uiAutomation
        directory = File(context.cacheDir, "editor-debug-panel-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        report = File(directory, "report.txt")
        script = File(directory, "panel-debugged.js")
        store.panelLevel = DebugPanelLevel.HALF
    }

    @After
    fun tearDown() {
        closeEditor()
        val editor = Pref.get().edit()
        originalEnginePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE)
        originalSelectionModePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
        editor.commit()
        onMain {
            (sources + sourceOf(script)).forEach {
                store.clear(it)
                store.setWatches(it, emptyList())
            }
            store.panelLevel = originalPanelLevel
        }
        directory.deleteRecursively()
    }

    /**
     * P8.1: no panel without debugging; the summary row tells where and on which thread; three heights by drag, a tap on the
     * header folds and opens; rotation keeps the level with the new room.
     * zh-CN: P8.1: 没有调试时不显示面板; 摘要行说明位置与线程; 拖拽三档, 点按摘要行收起与展开; 旋转后按新的空间保持档位.
     */
    @Test
    fun panelShowsWhileDebuggingWithThreeHeights() {
        writeScript(SCRIPT_FUNCTION)
        val editorView = launchEditor()
        assertEquals(View.GONE, onMain { editorView.debugPanel.visibility })
        addBreakpoints(editorView, LINE_PUSH_X)
        longClickRun()
        val panel = awaitStop(editorView, LINE_PUSH_X).panel
        assertEquals(
            context.getString(R.string.text_editor_debug_panel_paused_at, script.name, LINE_PUSH_X),
            onMain { panel.title.text.toString() },
        )
        assertTrue(onMain { panel.subtitle.text.toString() }.contains(context.getString(R.string.text_editor_debug_reason_breakpoint)))
        awaitLevel(panel, DebugPanelLevel.HALF)

        // A slow drag up settles on the large level, a slow drag down on the half level. zh-CN: 慢速上拖吸附到大档, 慢速下拖吸附到半屏档.
        drag(panel, -(levelHeight(panel, DebugPanelLevel.LARGE) - levelHeight(panel, DebugPanelLevel.HALF)))
        awaitLevel(panel, DebugPanelLevel.LARGE)
        assertEquals(DebugPanelLevel.LARGE, store.panelLevel)
        drag(panel, levelHeight(panel, DebugPanelLevel.LARGE) - levelHeight(panel, DebugPanelLevel.HALF) - 10)
        awaitLevel(panel, DebugPanelLevel.HALF)
        // A drag near the bottom folds to the summary row. zh-CN: 拖到接近底部时收为摘要行.
        drag(panel, levelHeight(panel, DebugPanelLevel.HALF) - levelHeight(panel, DebugPanelLevel.SUMMARY))
        awaitLevel(panel, DebugPanelLevel.SUMMARY)
        // A tap on the header opens the last open level again, another tap folds. zh-CN: 点按摘要行恢复上次展开的档位, 再点按收起.
        onMain { panel.header.performClick() }
        awaitLevel(panel, DebugPanelLevel.HALF)
        shot("p8-1-half")
        onMain { panel.header.performClick() }
        awaitLevel(panel, DebugPanelLevel.SUMMARY)
        onMain { panel.header.performClick() }
        awaitLevel(panel, DebugPanelLevel.HALF)

        // Rotation: EditActivity keeps its views (configChanges), the panel takes the same level in the new room. It turns
        // back to the start orientation explicitly: with auto-rotate on, a device lying flat keeps the last rotation. A large
        // screen (sw >= 600dp) may ignore the orientation requests of apps (the HyperOS tablet does, and Android 16 on large
        // screens), there the rotation part is passed over and the level is checked in the room there is.
        // zh-CN: 旋转: EditActivity 保留视图 (configChanges), 面板在新的空间中保持同一档位. 明确转回起始方向: 开启自动旋转时,
        // zh-CN: 平放的设备会保持上一次的方向. 大屏 (sw >= 600dp) 可能忽略应用的方向请求 (HyperOS 平板如此, Android 16 的大屏也是),
        // zh-CN: 此时跳过旋转部分, 只在现有空间中检查档位.
        val before = onMain { panel.room() }
        val requested = onMain { activity!!.requestedOrientation }
        val start = onMain { activity!!.resources.configuration.orientation }
        val startLandscape = start == Configuration.ORIENTATION_LANDSCAPE
        val largeScreen = onMain { activity!!.resources.configuration.smallestScreenWidthDp >= 600 }
        fun turned(back: Boolean) = onMain {
            val orientation = activity!!.resources.configuration.orientation
            if (back) orientation == start && panel.room() == before else orientation != start && panel.room() != before
        }
        fun awaitTurn(back: Boolean): Boolean {
            val deadline = SystemClock.uptimeMillis() + if (largeScreen) 6_000 else 15_000
            while (SystemClock.uptimeMillis() < deadline) {
                if (turned(back)) return true
                SystemClock.sleep(100)
            }
            assertTrue((if (back) "the editor turns back" else "the editor turns") + " (" + panelState(panel) + ")", largeScreen)
            return false
        }
        try {
            onMain {
                activity!!.requestedOrientation =
                    if (startLandscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            if (awaitTurn(back = false)) {
                awaitLevel(panel, DebugPanelLevel.HALF)
                shot("p8-1-rotated")
                // Android 14+ may ignore orientation requests that come in a loop (two within a second).
                // zh-CN: Android 14+ 可能忽略循环出现的方向请求 (一秒内两次).
                SystemClock.sleep(1_500)
                onMain {
                    activity!!.requestedOrientation =
                        if (startLandscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                awaitTurn(back = true)
            }
        } finally {
            onMain { activity!!.requestedOrientation = requested }
        }
        awaitLevel(panel, DebugPanelLevel.HALF)

        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        assertEquals(View.GONE, onMain { editorView.debugPanel.visibility })
    }

    /**
     * P8.2: local and closure scopes open at a stop, an object expands lazily, a long press changes a value and the script
     * goes on with it.
     * zh-CN: P8.2: 停下时局部与闭包作用域自动展开, 对象延迟展开, 长按修改值后脚本以新值继续运行.
     */
    @Test
    fun variablesExpandAndChange() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        writeScript(SCRIPT_FUNCTION)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_PUSH_X)
        longClickRun()
        val controller = awaitStop(editorView, LINE_PUSH_X)
        val panel = controller.panel
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 0)
        val x = awaitRow(controller.variablesAdapter, "x") { it.depth == 1 && it.value == "41" }
        assertEquals(context.getString(R.string.text_editor_debug_scope_locals), onMain { controller.variables.roots.first().name })
        // The global scope stays folded (expensive). zh-CN: 全局作用域保持折叠 (开销大).
        assertFalse(onMain { controller.variables.roots.last().expanded })

        clickRow(panel.variablesView, controller.variablesAdapter) { it.name == "obj" && it.depth == 1 }
        awaitRow(controller.variablesAdapter, "list") { it.depth == 2 }
        awaitRow(controller.variablesAdapter, "n") { it.depth == 2 && it.value == "1" }
        shot("p8-2-variables")

        longClickRow(panel.variablesView, controller.variablesAdapter) { it === x }
        clickDialogText(context.getString(R.string.text_editor_debug_panel_set_value))
        fillDialogInput(context.getString(R.string.text_editor_debug_panel_set_value_of, "x"), "100")
        awaitRow(controller.variablesAdapter, "x") { it.depth == 1 && it.value == "100" }

        click(R.id.resume)
        waitUntil("the script writes its report", 20_000) { report.isFile && report.length() > 0 }
        assertEquals("100|i0|i1|i2|i3|i4|200", report.readText())
        awaitDebuggingLeft(editorView)
    }

    /**
     * P8.2: watches added from the watch page refresh at every stop, are removed from their menu, and come back with the
     * file at the next debugging; the value under the cursor stays the first row.
     * zh-CN: P8.2: 从监视页添加的监视在每次停下时刷新, 可从其菜单移除, 下次调试时随文件恢复; 光标处的值固定在第一行.
     */
    @Test
    fun watchesRefreshAndPersist() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        writeScript(SCRIPT_FUNCTION)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_PUSH_X)
        longClickRun()
        val controller = awaitStop(editorView, LINE_PUSH_X)
        val panel = controller.panel
        selectTab(panel, 1)
        assertEquals(View.VISIBLE, onMain { panel.addWatchButton.visibility })
        onMain { panel.addWatchButton.performClick() }
        fillDialogInput(context.getString(R.string.text_editor_debug_panel_add_watch), "log.length")
        onMain { panel.addWatchButton.performClick() }
        fillDialogInput(context.getString(R.string.text_editor_debug_panel_add_watch), "x * 2")
        awaitRow(controller.watchesAdapter, "log.length") { it.value == "0" }
        awaitRow(controller.watchesAdapter, "x * 2") { it.value == "82" }
        assertEquals(listOf("log.length", "x * 2"), onMain { store.watches(sourceOf(script)) })

        // The value under the cursor: "x" of "    log.push(x);". zh-CN: 光标处的值: "    log.push(x);" 中的 "x".
        onMain { editorView.editor.jumpTo(LINE_PUSH_X - 1, 13) }
        waitUntil("the value under the cursor is the first row") {
            onMain { controller.watchesAdapter.rows.firstOrNull()?.let { it.key == EditorDebugPanelController.CURSOR_KEY && it.name == "x" && it.value == "41" } == true }
        }
        shot("p8-2-watch")

        click(R.id.step_over)
        awaitStop(editorView, LINE_PUSH_X + 1)
        awaitRow(controller.watchesAdapter, "log.length") { it.value == "1" }

        longClickRow(panel.watchesView, controller.watchesAdapter) { it.depth == 0 && it.name == "x * 2" }
        clickDialogText(context.getString(R.string.text_editor_debug_panel_remove_watch))
        waitUntil("the watch is removed") { onMain { controller.watchList == listOf("log.length") } }
        assertEquals(listOf("log.length"), onMain { store.watches(sourceOf(script)) })

        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        longClickRun()
        val again = awaitStop(editorView, LINE_PUSH_X)
        assertEquals(listOf("log.length"), onMain { again.watchList })
        awaitRow(again.watchesAdapter, "log.length") { it.value == "0" }
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
    }

    /**
     * P8.3: the threads with their states; a tap on another stopped thread or on a frame moves the editor and the variables
     * there, and steps follow the selected thread.
     * zh-CN: P8.3: 线程及其状态; 点按另一个已停下的线程或某一帧, 编辑器与变量随之切换, 单步作用于所选线程.
     */
    @Test
    fun threadsAndFramesSwitchTheContext() {
        writeScript(SCRIPT_THREADS)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_INNER)
        longClickRun()
        val controller = awaitStop(editorView, LINE_INNER)
        val panel = controller.panel
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 2)
        // The frames of the stopped main thread: inner, outer and the script. zh-CN: 已停下的主线程的帧: inner, outer 与脚本本身.
        waitUntil("the frames of the stopped thread show", 10_000) {
            onMain { frames(controller).map { it.frame.functionName }.take(2) == listOf("inner", "outer") }
        }
        val worker = AtomicReference<Int>()
        waitUntil("the worker thread shows its state", 10_000) {
            onMain {
                controller.threadsAdapter.items.filterIsInstance<DebugThreadsAdapter.Item.Thread>()
                    .firstOrNull { it.info.role == DebugThreadRole.WORKER }
                    ?.also { worker.set(it.info.id) } != null
            }
        }
        shot("p8-3-call-stack")
        // Internal frames are dimmed (D20). zh-CN: 内部帧变灰 (D20).
        onMain {
            frames(controller).forEachIndexed { _, item ->
                val index = controller.threadsAdapter.items.indexOf(item)
                val holder = panel.threadsView.findViewHolderForAdapterPosition(index) ?: return@forEachIndexed
                val alpha = holder.itemView.findViewById<View>(R.id.frame_function).alpha
                assertEquals("${item.frame.functionName} internal=${item.frame.internal}", item.frame.internal, alpha < 1f)
            }
        }

        clickThreadItem(panel, controller) { it is DebugThreadsAdapter.Item.Frame && it.frame.functionName == "outer" }
        waitUntil("the editor shows the frame of outer") { onMain { debuggingLine(editorView) == LINE_OUTER_CALL } }
        selectTab(panel, 0)
        awaitRow(controller.variablesAdapter, "outerLocal") { it.depth == 1 }
        selectTab(panel, 2)
        clickThreadItem(panel, controller) { it is DebugThreadsAdapter.Item.Frame && it.frame.functionName == "inner" }
        waitUntil("the editor shows the frame of inner") { onMain { debuggingLine(editorView) == LINE_INNER } }
        selectTab(panel, 0)
        awaitRow(controller.variablesAdapter, "deep") { it.depth == 1 && it.value == "6" }

        // The worker thread: stopped with the others (D8) once it runs script code again. zh-CN: 工作线程: 再次执行脚本代码时随其他线程停下 (D8).
        selectTab(panel, 2)
        waitUntil("the worker thread stops with the others", 10_000) {
            onMain { controller.threadsAdapter.items.filterIsInstance<DebugThreadsAdapter.Item.Thread>().any { it.info.id == worker.get() && it.info.state == DebugThreadState.STOPPED } }
        }
        clickThreadItem(panel, controller) { it is DebugThreadsAdapter.Item.Thread && it.info.id == worker.get() }
        waitUntil("the editor shows the worker thread") { onMain { debuggingLine(editorView) in LINE_WORKER_FIRST..LINE_WORKER_LAST } }
        selectTab(panel, 0)
        awaitRow(controller.variablesAdapter, "inThread") { it.depth == 1 }

        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
    }

    /**
     * P8.3: a frame in another file shows that file read-only with its own breakpoints; the frame of the started file shows
     * the document again, editable after debugging.
     * zh-CN: P8.3: 其他文件中的帧以只读方式显示该文件及其断点; 所启动文件的帧重新显示文档, 调试结束后可编辑.
     */
    @Test
    fun aFrameInAnotherFileShowsItReadOnly() {
        val module = File(directory, "panel-module.js").apply { writeText(MODULE) }
        val moduleSource = sourceOf(module)
        sources += moduleSource
        writeScript(SCRIPT_REQUIRE.replace("MODULE", "'" + module.absolutePath + "'"))
        val editorView = launchEditor()
        // A breakpoint the user set in the module file earlier (kept with that file). zh-CN: 用户早先在模块文件中设置的断点 (随该文件保存).
        onMain { store.put(moduleSource, EditorBreakpointSpec(LINE_MODULE_RETURN)) }
        longClickRun()
        val controller = awaitStop(editorView, LINE_MODULE_RETURN)
        val shownState = {
            onMain {
                "source=" + (editorView.debugSource == moduleSource) + ", text=" + (editorView.editor.textSnapshot == MODULE) +
                    " (" + editorView.editor.textSnapshot.length + "/" + MODULE.length + "), readOnly=" +
                    editorView.editor.createStateSnapshot().readOnly + ", gutter=" + editorView.editor.breakpointsSnapshot.map { it.line }
            }
        }
        waitUntil("the editor shows the module read-only", detail = shownState) {
            onMain {
                editorView.debugSource == moduleSource &&
                    editorView.editor.textSnapshot == MODULE &&
                    editorView.editor.createStateSnapshot().readOnly &&
                    editorView.editor.breakpointsSnapshot.any { it.line == LINE_MODULE_RETURN - 1 && it.enabled }
            }
        }
        val panel = controller.panel
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 2)
        waitUntil("the frames show", 10_000) { onMain { frames(controller).size >= 2 } }
        shot("p8-3-other-file")
        clickThreadItem(panel, controller) { it is DebugThreadsAdapter.Item.Frame && it.frame.sourceName == sourceOf(script) }
        waitUntil("the editor shows the started file again") {
            onMain {
                editorView.debugSource == null &&
                    editorView.editor.textSnapshot == script.readText() &&
                    debuggingLine(editorView) == LINE_REQUIRE_CALL
            }
        }
        clickThreadItem(panel, controller) { it is DebugThreadsAdapter.Item.Frame && it.frame.sourceName == moduleSource }
        waitUntil("the editor shows the module again") { onMain { editorView.debugSource == moduleSource && debuggingLine(editorView) == LINE_MODULE_RETURN } }

        click(R.id.resume)
        waitUntil("the script writes its report", 20_000) { report.isFile && report.length() > 0 }
        assertEquals("42", report.readText())
        awaitDebuggingLeft(editorView)
        assertEquals(script.readText(), onMain { editorView.editor.textSnapshot })
        assertFalse(onMain { editorView.editor.createStateSnapshot().readOnly })
        assertNull(onMain { editorView.debugSource })
    }

    /**
     * P8.4: the breakpoint menu adds a conditional breakpoint and a log point through the dialog; the condition decides the
     * stop and the log point writes to the console without stopping; the list enables, disables, removes and jumps.
     * zh-CN: P8.4: 断点菜单经对话框添加条件断点与日志点; 条件决定是否停下, 日志点写入控制台而不停下; 列表可启用, 停用, 删除与跳转.
     */
    @Test
    fun breakpointMenuListConditionAndLogPoint() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        writeScript(SCRIPT_FUNCTION)
        val source = sourceOf(script)
        val editorView = launchEditor()
        val marker = "panel-log-${UUID.randomUUID()}"

        onMain { editorView.showBreakpointMenu(LINE_LOOP_PUSH) }
        clickDialogText(context.getString(R.string.text_editor_breakpoint_add_conditional))
        fillBreakpointDialog(R.id.breakpoint_condition, "i == 3")
        waitUntil("the conditional breakpoint is kept") { onMain { store.breakpoint(source, LINE_LOOP_PUSH)?.condition == "i == 3" } }

        onMain { editorView.showBreakpointMenu(LINE_X) }
        clickDialogText(context.getString(R.string.text_editor_breakpoint_add_logpoint))
        fillBreakpointDialog(R.id.breakpoint_log_message, "$marker a={a}")
        waitUntil("the log point is kept") { onMain { store.breakpoint(source, LINE_X)?.isLogpoint == true } }
        // A log point has no stop, but it shows in the gutter like any enabled breakpoint. zh-CN: 日志点不停下, 但与其他已启用断点一样显示在行号栏.
        waitUntil("the gutter shows both") {
            onMain { editorView.editor.breakpointsSnapshot.filter { it.enabled }.map { it.line }.toSet() == setOf(LINE_X - 1, LINE_LOOP_PUSH - 1) }
        }

        // An invalid hit count is refused by the dialog. zh-CN: 无效的命中次数被对话框拒绝.
        onMain { editorView.showBreakpointMenu(LINE_RESULT) }
        clickDialogText(context.getString(R.string.text_editor_breakpoint_add_conditional))
        val dialog = dialogRoot { root -> descendants(root).any { it.id == R.id.breakpoint_hit_condition } }
        onMain {
            descendants(dialog).first { it.id == R.id.breakpoint_more_toggle }.performClick()
            (descendants(dialog).first { it.id == R.id.breakpoint_hit_condition } as EditText).setText("often")
        }
        shot("p8-4-dialog")
        clickIn(dialog, "md_buttonDefaultPositive")
        SystemClock.sleep(300)
        assertTrue(onMain { dialog.isShown })
        assertNull(onMain { store.breakpoint(source, LINE_RESULT) })
        clickIn(dialog, "md_buttonDefaultNegative")

        longClickRun()
        val controller = awaitStop(editorView, LINE_LOOP_PUSH)
        val panel = controller.panel
        onMain { controller.addWatch("i") }
        awaitRow(controller.watchesAdapter, "i") { it.value == "3" }
        assertTrue("the log point wrote: $marker", consoleHas("$marker a=40"))
        assertFalse(report.exists())

        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 3)
        // The file of the editor comes first; other files of the device may have breakpoints too (a test device in use).
        // zh-CN: 编辑器中的文件排在最前; 设备上的其他文件也可能有断点 (正在使用的测试设备).
        waitUntil("the list shows the file and its two breakpoints") {
            onMain {
                val items = controller.breakpointsAdapter.items
                (items.firstOrNull() as? DebugBreakpointsAdapter.Item.File)?.source == source &&
                    items.filterIsInstance<DebugBreakpointsAdapter.Item.Breakpoint>().filter { it.source == source }.map { it.spec.line } == listOf(LINE_X, LINE_LOOP_PUSH)
            }
        }
        shot("p8-4-list")
        // Jump. zh-CN: 跳转.
        clickBreakpointItem(panel, controller, LINE_X) { it }
        waitUntil("the editor goes to the log point") { onMain { editorView.editor.createStateSnapshot().cursorLine == LINE_X - 1 } }
        // Disable: kept, not in the gutter. zh-CN: 停用: 保留, 不在行号栏.
        clickBreakpointItem(panel, controller, LINE_LOOP_PUSH) { it.findViewById<CompoundButton>(R.id.breakpoint_enabled) }
        waitUntil("the breakpoint is disabled") {
            onMain {
                store.breakpoint(source, LINE_LOOP_PUSH)?.enabled == false &&
                    editorView.editor.breakpointsSnapshot.none { it.line == LINE_LOOP_PUSH - 1 && it.enabled }
            }
        }
        assertEquals("i == 3", onMain { store.breakpoint(source, LINE_LOOP_PUSH)?.condition })
        // Enable again, then remove the log point. zh-CN: 重新启用, 然后删除日志点.
        clickBreakpointItem(panel, controller, LINE_LOOP_PUSH) { it.findViewById<CompoundButton>(R.id.breakpoint_enabled) }
        waitUntil("the breakpoint is enabled") { onMain { store.breakpoint(source, LINE_LOOP_PUSH)?.enabled == true } }
        clickBreakpointItem(panel, controller, LINE_X) { it.findViewById<View>(R.id.breakpoint_remove) }
        waitUntil("the log point is removed") {
            onMain { store.breakpoint(source, LINE_X) == null && editorView.editor.breakpointsSnapshot.none { it.line == LINE_X - 1 && it.enabled } }
        }

        click(R.id.resume)
        waitUntil("the script writes its report", 20_000) { report.isFile && report.length() > 0 }
        assertEquals("41|i0|i1|i2|i3|i4|82", report.readText())
        awaitDebuggingLeft(editorView)
    }

    /**
     * P8.4: breakpoints are kept with the file: closing and opening the editor again shows them, conditions included, and a
     * store read from the file has them (as after a restart of the app).
     * zh-CN: P8.4: 断点随文件保存: 关闭后重新打开编辑器仍显示 (含条件), 从文件读取的存储中也有它们 (相当于应用重启之后).
     */
    @Test
    fun breakpointsSurviveReopeningTheFile() {
        writeScript(SCRIPT_FUNCTION)
        val source = sourceOf(script)
        var editorView = launchEditor()
        addBreakpoints(editorView, LINE_X, LINE_LOOP_PUSH)
        onMain { store.put(source, EditorBreakpointSpec(LINE_LOOP_PUSH, condition = "i > 1")) }
        onMain { store.put(source, EditorBreakpointSpec(LINE_RESULT, enabled = false)) }
        closeEditor()

        editorView = launchEditor()
        waitUntil("the gutter shows the enabled breakpoints again") {
            onMain { editorView.editor.breakpointsSnapshot.filter { it.enabled }.map { it.line }.toSet() == setOf(LINE_X - 1, LINE_LOOP_PUSH - 1) }
        }
        val file = File(context.filesDir, "editor-debug/state.json")
        waitUntil("the store is written") { file.isFile && file.readText().contains("i > 1") }
        val fresh = EditorBreakpointStore(file, Executor { it.run() })
        assertEquals(
            listOf(EditorBreakpointSpec(LINE_X), EditorBreakpointSpec(LINE_LOOP_PUSH, condition = "i > 1"), EditorBreakpointSpec(LINE_RESULT, enabled = false)),
            fresh.breakpoints(source),
        )
        // The breakpoints of the file are sent when debugging starts: the condition holds at i == 2. zh-CN: 开始调试时下发该文件的断点: 条件在 i == 2 时成立.
        longClickRun()
        val controller = awaitStop(editorView, LINE_X)
        click(R.id.resume)
        awaitStop(editorView, LINE_LOOP_PUSH)
        onMain { controller.addWatch("i") }
        awaitRow(controller.watchesAdapter, "i") { it.value == "2" }
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
    }

    /**
     * Screenshots of the four pages and the breakpoint dialog in the light and the dark theme, for the evidence of P8.5.
     * Runs only with the argument p8Shots.
     * zh-CN: 浅色与深色主题下四个页面与断点对话框的截图, 用作 P8.5 的证据. 仅在带 p8Shots 参数时运行.
     */
    @Test
    fun screenshotsLightAndDark() {
        assumeTrue("p8Shots not given", shotDirectory() != null)
        val original = AppCompatDelegate.getDefaultNightMode()
        try {
            listOf("light" to AppCompatDelegate.MODE_NIGHT_NO, "dark" to AppCompatDelegate.MODE_NIGHT_YES).forEach { (theme, mode) ->
                onMain { AppCompatDelegate.setDefaultNightMode(mode) }
                writeScript(SCRIPT_THREADS)
                // The breakpoints of the light round are kept with the file; each round starts without them.
                // zh-CN: 浅色一轮的断点随文件保存; 每一轮都从没有断点开始.
                onMain { store.clear(sourceOf(script)) }
                val editorView = launchEditor()
                addBreakpoints(editorView, LINE_INNER)
                onMain { store.put(sourceOf(script), EditorBreakpointSpec(LINE_OUTER_CALL, condition = "outerLocal == 'outer'")) }
                onMain { store.put(sourceOf(script), EditorBreakpointSpec(LINE_REPORT, logMessage = "log = {log}")) }
                onMain { store.put(sourceOf(script), EditorBreakpointSpec(LINE_SLEEP, enabled = false)) }
                longClickRun()
                val controller = awaitStop(editorView, LINE_OUTER_CALL)
                click(R.id.resume)
                awaitStop(editorView, LINE_INNER)
                val panel = controller.panel
                onMain { panel.settle(DebugPanelLevel.HALF) }
                selectTab(panel, 0)
                awaitRow(controller.variablesAdapter, "deep") { it.depth == 1 }
                shot("p8-$theme-variables")
                onMain { controller.addWatch("log.length") }
                onMain { controller.addWatch("deep + 1") }
                awaitRow(controller.watchesAdapter, "deep + 1") { it.value == "7" }
                shot("p8-$theme-watch")
                selectTab(panel, 2)
                waitUntil("the frames show", 10_000) { onMain { frames(controller).size >= 2 } }
                shot("p8-$theme-call-stack")
                selectTab(panel, 3)
                shot("p8-$theme-breakpoints")
                // A data breakpoint (P10.2e): its group on the breakpoint page and its dialog. zh-CN: 数据断点 (P10.2e): 断点页中的分组与其对话框.
                selectTab(panel, 0)
                addDataBreakpoint(panel, controller, "deep", 1, "deep")
                selectTab(panel, 3)
                waitUntil("the data breakpoint watches") { onMain { controller.dataBreakpoints.list.single().info?.verified == true } }
                shot("p10-$theme-breakpoints")
                clickDataBreakpointItem(panel, controller, "deep") { it }
                val dataDialog = dialogRoot { root -> descendants(root).any { it.id == R.id.breakpoint_condition && it.isShown } }
                shot("p10-$theme-dialog")
                clickIn(dataDialog, "md_buttonDefaultNegative")
                onMain { panel.settle(DebugPanelLevel.SUMMARY) }
                awaitLevel(panel, DebugPanelLevel.SUMMARY)
                shot("p8-$theme-summary")
                onMain { EditorBreakpointDialogs.showEditor(activity!!, store, sourceOf(script), LINE_OUTER_CALL, EditorBreakpointDialogs.Kind.BREAKPOINT, store.breakpoint(sourceOf(script), LINE_OUTER_CALL)) }
                val dialog = dialogRoot { root -> descendants(root).any { it.id == R.id.breakpoint_condition } }
                shot("p8-$theme-dialog")
                clickIn(dialog, "md_buttonDefaultNegative")
                click(R.id.force_stop)
                awaitDebuggingLeft(editorView)
                onMain { controller.removeWatch("log.length"); controller.removeWatch("deep + 1") }
                closeEditor()
            }
        } finally {
            onMain { AppCompatDelegate.setDefaultNightMode(original) }
        }
    }

    /**
     * P10.2e: "Pause when value changes..." on a property, an array element and a local variable; an accessor cannot be
     * watched and the dialog says why; the breakpoint page lists the data breakpoints first; each write stops at the line
     * after it, the summary row names the change and the line of the write, the hit row is marked.
     * zh-CN: P10.2e: 对属性, 数组元素与局部变量使用 "值改变时暂停..."; 访问器不能监视, 对话框说明原因; 断点页把数据断点排在最前; 每次写入停在其下一句,
     * 摘要行写明改变与写入所在的行, 命中的行有标记.
     */
    @Test
    fun dataBreakpointsOnAPropertyAnElementAndALocal() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        writeScript(SCRIPT_DATA)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_DATA_START)
        longClickRun()
        val controller = awaitStop(editorView, LINE_DATA_START)
        val panel = controller.panel
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 0)
        awaitRow(controller.variablesAdapter, "count") { it.depth == 1 && it.value == "0" }

        clickRow(panel.variablesView, controller.variablesAdapter) { it.name == "obj" && it.depth == 1 }
        addDataBreakpoint(panel, controller, "n", 2, "obj.n")
        clickRow(panel.variablesView, controller.variablesAdapter) { it.name == "list" && it.depth == 1 }
        addDataBreakpoint(panel, controller, "1", 2, "list[1]")
        addDataBreakpoint(panel, controller, "count", 1, "count")

        // A getter / setter property cannot be watched: the dialog says why and nothing is added.
        // zh-CN: getter / setter 属性不能监视: 对话框说明原因, 不添加任何东西.
        awaitRow(controller.variablesAdapter, "g") { it.depth == 2 }
        longClickRow(panel.variablesView, controller.variablesAdapter) { it.name == "g" && it.depth == 2 }
        clickDialogText(context.getString(R.string.text_editor_data_breakpoint_add))
        val reason = context.getString(R.string.text_editor_data_breakpoint_problem_accessor)
        val unwatchable = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString() == reason } }
        assertTrue(onMain { descendants(unwatchable).any { it is TextView && it.text?.toString() == context.getString(R.string.text_editor_data_breakpoint_unwatchable, "obj.g") } })
        shot("p10-unwatchable")
        clickIn(unwatchable, "md_buttonDefaultPositive")
        waitUntil("the three data breakpoints watch") {
            onMain {
                val list = controller.dataBreakpoints.list
                list.map { it.spec.description } == listOf("obj.n", "list[1]", "count") && list.all { it.info?.verified == true }
            }
        }

        selectTab(panel, 3)
        waitUntil("the breakpoint page lists the data breakpoints first") {
            onMain {
                val items = controller.breakpointsAdapter.items
                items.firstOrNull() is DebugBreakpointsAdapter.Item.DataGroup &&
                    items.filterIsInstance<DebugBreakpointsAdapter.Item.DataBreakpoint>().map { it.spec.description } == listOf("obj.n", "list[1]", "count") &&
                    items.any { it is DebugBreakpointsAdapter.Item.File }
            }
        }
        shot("p10-list")

        click(R.id.resume)
        awaitDataStop(editorView, controller, LINE_DATA_START + 2, "obj.n", "5", LINE_DATA_START + 1)
        onMain { panel.settle(DebugPanelLevel.SUMMARY) }
        awaitLevel(panel, DebugPanelLevel.SUMMARY)
        shot("p10-summary")
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        shot("p10-hit")
        click(R.id.resume)
        awaitDataStop(editorView, controller, LINE_DATA_START + 4, "list[1]", "99", LINE_DATA_START + 3)
        click(R.id.resume)
        awaitDataStop(editorView, controller, LINE_DATA_START + 6, "count", "7", LINE_DATA_START + 5)
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        // Data breakpoints are not kept with the file. zh-CN: 数据断点不随文件保存.
        assertEquals(listOf(EditorBreakpointSpec(LINE_DATA_START)), onMain { store.breakpoints(sourceOf(script)) })
    }

    /**
     * P10.2e: a data breakpoint edited from the breakpoint page with a condition on `$newValue` stops only when it holds; a
     * disabled one does not stop and is enabled again; a local variable whose function returned is marked gone.
     * zh-CN: P10.2e: 从断点页编辑数据断点并设置 `$newValue` 条件后只在条件成立时停下; 停用的不停下, 可重新启用; 所在函数已返回的局部变量标为失效.
     */
    @Test
    fun dataBreakpointConditionDisableAndGone() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        writeScript(SCRIPT_DATA)
        val source = sourceOf(script)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_DATA_START)
        longClickRun()
        val controller = awaitStop(editorView, LINE_DATA_START)
        val panel = controller.panel
        onMain { panel.settle(DebugPanelLevel.LARGE) }
        selectTab(panel, 0)
        clickRow(panel.variablesView, controller.variablesAdapter) { it.name == "obj" && it.depth == 1 }
        addDataBreakpoint(panel, controller, "n", 2, "obj.n")
        addDataBreakpoint(panel, controller, "count", 1, "count")

        // The condition, from the dialog of the row. zh-CN: 条件, 经该行的对话框设置.
        selectTab(panel, 3)
        clickDataBreakpointItem(panel, controller, "obj.n") { it }
        val dialog = dialogRoot { root -> descendants(root).any { it.id == R.id.breakpoint_condition && it.isShown } }
        onMain { (descendants(dialog).first { it.id == R.id.breakpoint_condition } as EditText).setText("\$newValue == 30") }
        shot("p10-dialog")
        clickIn(dialog, "md_buttonDefaultPositive")
        waitUntil("the dialog closes") { onMain { !dialog.isShown } }
        // Disabled: kept, not sent. zh-CN: 停用: 保留, 不下发.
        clickDataBreakpointItem(panel, controller, "count") { it.findViewById<CompoundButton>(R.id.breakpoint_enabled) }
        waitUntil("the condition is taken and count is disabled") {
            onMain {
                val n = controller.dataBreakpoints.list.first { it.spec.description == "obj.n" }
                val count = controller.dataBreakpoints.list.first { it.spec.description == "count" }
                n.spec.condition == "\$newValue == 30" && n.info?.verified == true && !count.spec.enabled && count.info == null
            }
        }

        // 5 does not hold, the disabled count does not stop: the stop is when 30 is written in the loop.
        // zh-CN: 5 不满足条件, 停用的 count 不停下: 在循环中写入 30 时停下.
        click(R.id.resume)
        waitUntil("the condition stops at 30", 20_000) {
            onMain { panel.subtitle.text.toString().startsWith(context.getString(R.string.text_editor_debug_data_changed, "obj.n", "30")) }
        }
        assertTrue(onMain { panel.subtitle.text.toString().contains(context.getString(R.string.text_editor_debug_data_written_at, LINE_DATA_LOOP_WRITE)) })
        waitUntil("the count row says disabled") {
            onMain { dataItem(controller, "count")?.detail?.toString() == context.getString(R.string.text_editor_breakpoint_disabled) }
        }

        // Enabled again while its frame runs; obj.n removed from its row. zh-CN: 其帧仍在运行时重新启用; 从其行删除 obj.n.
        clickDataBreakpointItem(panel, controller, "count") { it.findViewById<CompoundButton>(R.id.breakpoint_enabled) }
        waitUntil("count watches again") { onMain { controller.dataBreakpoints.list.first { it.spec.description == "count" }.info?.verified == true } }
        clickDataBreakpointItem(panel, controller, "obj.n") { it.findViewById<View>(R.id.breakpoint_remove) }
        waitUntil("obj.n is removed") { onMain { controller.dataBreakpoints.list.map { it.spec.description } == listOf("count") } }

        // The function returns: the local is gone. zh-CN: 函数返回: 局部变量失效.
        onMain { store.put(source, EditorBreakpointSpec(LINE_DATA_DONE)) }
        click(R.id.resume)
        awaitStop(editorView, LINE_DATA_DONE)
        waitUntil("count is marked gone") {
            onMain {
                val item = dataItem(controller, "count")
                controller.dataBreakpoints.list.single().info?.problem == org.autojs.autojs.core.debug.DataBreakpointProblem.GONE &&
                    item?.error == true && item.detail?.toString() == context.getString(R.string.text_editor_data_breakpoint_gone)
            }
        }
        shot("p10-gone")
        click(R.id.resume)
        waitUntil("the script writes its report", 20_000) { report.isFile && report.length() > 0 }
        assertEquals("start|n5|e99|c7|k40|done", report.readText())
        awaitDebuggingLeft(editorView)
    }

    // region Helpers. zh-CN: 辅助方法.

    // Long-presses the variable [name] at [depth], asks for a data breakpoint and confirms its dialog as it is.
    // zh-CN: 长按 [depth] 层的变量 [name], 请求数据断点, 并按原样确认其对话框.
    private fun addDataBreakpoint(panel: EditorDebugPanel, controller: EditorDebugPanelController, name: String, depth: Int, description: String) {
        awaitRow(controller.variablesAdapter, name) { it.depth == depth }
        longClickRow(panel.variablesView, controller.variablesAdapter) { it.name == name && it.depth == depth }
        clickDialogText(context.getString(R.string.text_editor_data_breakpoint_add))
        val title = context.getString(R.string.text_editor_data_breakpoint_title, description)
        val root = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString() == title } && descendants(root).any { it.id == R.id.breakpoint_condition } }
        clickIn(root, "md_buttonDefaultPositive")
        waitUntil("the dialog closes") { onMain { !root.isShown } }
        waitUntil("$description is a data breakpoint") { onMain { controller.dataBreakpoints.list.any { it.spec.description == description } } }
    }

    // A stop for the data breakpoint at [description]: the line after the write, the summary row, the marked row.
    // zh-CN: 因 [description] 的数据断点停下: 停在写入的下一句, 摘要行, 带标记的行.
    private fun awaitDataStop(editorView: EditorView, controller: EditorDebugPanelController, line: Int, description: String, value: String, writeLine: Int) {
        awaitStop(editorView, line)
        val changed = context.getString(R.string.text_editor_debug_data_changed, description, value)
        val at = context.getString(R.string.text_editor_debug_data_written_at, writeLine)
        waitUntil("the summary row names the change of $description", detail = { onMain { controller.panel.subtitle.text.toString() } }) {
            onMain { controller.panel.subtitle.text.toString().startsWith("$changed ($at)") }
        }
        waitUntil("the row of $description is marked") { onMain { dataItem(controller, description)?.hit == true } }
    }

    private fun dataItem(controller: EditorDebugPanelController, description: String) =
        controller.breakpointsAdapter.items.filterIsInstance<DebugBreakpointsAdapter.Item.DataBreakpoint>().firstOrNull { it.spec.description == description }

    private fun clickDataBreakpointItem(panel: EditorDebugPanel, controller: EditorDebugPanelController, description: String, target: (View) -> View) {
        val index = AtomicReference<Int>()
        waitUntil("the data breakpoint $description shows") {
            onMain {
                controller.breakpointsAdapter.items.indexOfFirst { it is DebugBreakpointsAdapter.Item.DataBreakpoint && it.spec.description == description }.also(index::set) >= 0
            }
        }
        val holder = holderOf(panel.breakpointsView, index.get())
        onMain { target(holder.itemView).performClick() }
        instrumentation.waitForIdleSync()
    }

    private fun writeScript(text: String) {
        script.writeText(text.replace("REPORT", "'" + report.absolutePath + "'"))
        sources += sourceOf(script)
    }

    private fun sourceOf(file: File) = DebugSourceNames.normalize(file.path)

    private fun launchEditor(): EditorView {
        EditorEnginePreferences.set(EditorEngineType.NATIVE)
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
        waitUntil("the native editor is ready with the script", 15_000) {
            onMain {
                editorView.editor.engineType == EditorEngineType.NATIVE &&
                    editorView.editor.isReady &&
                    editorView.editor.textSnapshot == script.readText() &&
                    toolbar() is NormalToolbarFragment
            }
        }
        return editorView
    }

    private fun closeEditor() {
        activity?.let { launched ->
            onMain {
                val editorView = launched.findViewById<EditorView>(R.id.editor_view)
                if (editorView?.isScriptRunning() == true) editorView.forceStop()
                if (!launched.isDestroyed) launched.finishAndRemoveTask()
            }
            instrumentation.waitForIdleSync()
            waitUntil("the editor closes", 10_000) { launched.isDestroyed }
            SystemClock.sleep(300)
        }
        activity = null
    }

    private fun addBreakpoints(editorView: EditorView, vararg lines: Int) {
        onMain {
            lines.forEach { line ->
                editorView.editor.jumpTo(line - 1, 0)
                editorView.editor.addOrRemoveBreakpointAtCurrentLine()
            }
        }
        waitUntil("the breakpoints are set and kept") {
            onMain {
                lines.all { line ->
                    editorView.editor.breakpointsSnapshot.any { it.line == line - 1 && it.enabled } &&
                        store.breakpoint(sourceOf(script), line)?.enabled == true
                }
            }
        }
    }

    private fun toolbar() = activity!!.supportFragmentManager.findFragmentById(R.id.toolbar_menu)

    private fun longClickRun() {
        assertTrue("run did not take the long click", onMain { activity!!.findViewById<View>(R.id.run).performLongClick() })
    }

    private fun click(id: Int) {
        waitUntil("${context.resources.getResourceEntryName(id)} is enabled") { onMain { activity!!.findViewById<View>(id).isEnabled } }
        onMain { activity!!.findViewById<View>(id).performClick() }
    }

    private fun debuggingLine(editorView: EditorView) = editorView.editor.createStateSnapshot().debuggingLine + 1

    private fun awaitStop(editorView: EditorView, line: Int): EditorDebugPanelController {
        waitUntil("debugging stops at line $line", 20_000) {
            onMain {
                toolbar() is DebugToolbarFragment &&
                    editorView.debugPanel.visibility == View.VISIBLE &&
                    debuggingLine(editorView) == line &&
                    activity!!.findViewById<View>(R.id.step_over).isEnabled
            }
        }
        return onMain { (toolbar() as DebugToolbarFragment).panel!! }
    }

    private fun awaitDebuggingLeft(editorView: EditorView) {
        waitUntil("the editor leaves debugging", 20_000) {
            onMain {
                toolbar() is NormalToolbarFragment &&
                    editorView.debugPanel.visibility == View.GONE &&
                    !editorView.isScriptRunning() &&
                    editorView.editor.createStateSnapshot().debuggingLine == -1
            }
        }
    }

    private fun levelHeight(panel: EditorDebugPanel, level: DebugPanelLevel) =
        onMain { DebugPanelHeights.heightOf(level, panel.room(), panel.summaryHeight()) }

    // The layout of the panel and its column, for a failure message. zh-CN: 面板及其所在列的布局, 用于失败信息.
    private fun panelState(panel: EditorDebugPanel): String = onMain {
        val column = panel.parent as android.view.ViewGroup
        val at = IntArray(2).also(panel::getLocationOnScreen)
        val children = (0 until column.childCount).map { column.getChildAt(it) }.joinToString { child ->
            val name = runCatching { child.resources.getResourceEntryName(child.id) }.getOrDefault(child.javaClass.simpleName)
            "$name:${child.visibility}:${child.height}"
        }
        "level ${panel.level}, height ${panel.height}, room ${panel.room()}, summary ${panel.summaryHeight()}, top ${at[1]}, " +
            "column ${column.height} [$children], screen ${panel.rootView.height}, orientation ${panel.resources.configuration.orientation}"
    }

    private fun awaitLevel(panel: EditorDebugPanel, level: DebugPanelLevel) {
        val state = { panelState(panel) }
        waitUntil("the panel settles at $level", 5_000, detail = state) {
            onMain { panel.level == level && abs(panel.height - DebugPanelHeights.heightOf(level, panel.room(), panel.summaryHeight())) <= 2 }
        }
    }

    // A slow drag of the header by [dy] pixels (negative: up), injected as touches of the screen. The HyperOS tablet now and
    // then drops a whole injected gesture (the panel does not move at all); such a drag is sent once more.
    // zh-CN: 以注入屏幕触摸的方式慢速拖动摘要行 [dy] 像素 (负数为向上). HyperOS 平板偶尔整段丢弃注入的手势 (面板完全没动), 此时重发一次.
    private fun drag(panel: EditorDebugPanel, dy: Int) {
        val startHeight = onMain { panel.height }
        injectDrag(panel, dy)
        if (onMain { panel.height == startHeight }) {
            android.util.Log.w(TAG, "the injected drag did not reach the panel, sent once more")
            SystemClock.sleep(500)
            injectDrag(panel, dy)
        }
    }

    private fun injectDrag(panel: EditorDebugPanel, dy: Int) {
        val location = IntArray(2)
        onMain { panel.header.getLocationOnScreen(location) }
        val x = location[0] + onMain { panel.header.width } / 2f
        val y = location[1] + onMain { panel.header.height } / 2f
        instrumentation.waitForIdleSync()
        val down = SystemClock.uptimeMillis()
        // The events carry the time they are sent at (HyperOS drops a gesture whose times run ahead of the clock); the pause
        // before the release makes it a drag, not a fling.
        // zh-CN: 事件带发送时的时间 (HyperOS 会丢弃时间超前于时钟的手势); 松手前的停顿使其成为拖拽而不是抛掷.
        fun send(action: Int, toY: Float, at: Long = SystemClock.uptimeMillis()) {
            val event = MotionEvent.obtain(down, at, action, x, toY, 0)
            try {
                instrumentation.sendPointerSync(event)
            } finally {
                event.recycle()
            }
        }
        send(MotionEvent.ACTION_DOWN, y, down)
        val steps = 30
        for (i in 1..steps) {
            SystemClock.sleep(30)
            send(MotionEvent.ACTION_MOVE, y + dy * i / steps.toFloat())
        }
        SystemClock.sleep(200)
        send(MotionEvent.ACTION_UP, y + dy)
        instrumentation.waitForIdleSync()
    }

    private fun selectTab(panel: EditorDebugPanel, index: Int) {
        onMain { panel.tabs.getTabAt(index)!!.select() }
        waitUntil("tab $index shows") { onMain { panel.currentTab.ordinal == index } }
        instrumentation.waitForIdleSync()
    }

    private fun awaitRow(adapter: DebugTreeAdapter, name: String, predicate: (DebugTreeNode) -> Boolean): DebugTreeNode {
        val row = AtomicReference<DebugTreeNode>()
        waitUntil("the row $name shows", 10_000) {
            onMain { adapter.rows.firstOrNull { it.name == name && predicate(it) }?.also(row::set) != null }
        }
        return row.get()
    }

    private fun holderOf(view: RecyclerView, index: Int): RecyclerView.ViewHolder {
        val holder = AtomicReference<RecyclerView.ViewHolder>()
        waitUntil("row $index is laid out") {
            onMain {
                view.scrollToPosition(index)
                view.findViewHolderForAdapterPosition(index)?.also(holder::set) != null
            }
        }
        return holder.get()
    }

    private fun clickRow(view: RecyclerView, adapter: DebugTreeAdapter, predicate: (DebugTreeNode) -> Boolean) {
        val index = onMain { adapter.rows.indexOfFirst(predicate) }
        assertTrue(index >= 0)
        val holder = holderOf(view, index)
        onMain { holder.itemView.performClick() }
    }

    private fun longClickRow(view: RecyclerView, adapter: DebugTreeAdapter, predicate: (DebugTreeNode) -> Boolean) {
        val index = onMain { adapter.rows.indexOfFirst(predicate) }
        assertTrue(index >= 0)
        val holder = holderOf(view, index)
        assertTrue(onMain { holder.itemView.performLongClick() })
    }

    private fun frames(controller: EditorDebugPanelController) =
        controller.threadsAdapter.items.filterIsInstance<DebugThreadsAdapter.Item.Frame>()

    private fun clickThreadItem(panel: EditorDebugPanel, controller: EditorDebugPanelController, predicate: (DebugThreadsAdapter.Item) -> Boolean) {
        val index = AtomicReference<Int>()
        waitUntil("the item shows in the call stack") { onMain { controller.threadsAdapter.items.indexOfFirst(predicate).also(index::set) >= 0 } }
        val holder = holderOf(panel.threadsView, index.get())
        onMain { holder.itemView.performClick() }
    }

    private fun clickBreakpointItem(panel: EditorDebugPanel, controller: EditorDebugPanelController, line: Int, target: (View) -> View) {
        val index = onMain {
            controller.breakpointsAdapter.items.indexOfFirst { it is DebugBreakpointsAdapter.Item.Breakpoint && it.source == sourceOf(script) && it.spec.line == line }
        }
        assertTrue(index >= 0)
        val holder = holderOf(panel.breakpointsView, index)
        onMain { target(holder.itemView).performClick() }
        instrumentation.waitForIdleSync()
    }

    private fun consoleHas(text: String): Boolean {
        val console = AutoJs.instance.globalConsole as ConsoleImpl
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (synchronized(console.logEntries) { console.logEntries.any { it.content.toString().contains(text) } }) return true
            SystemClock.sleep(100)
        }
        return false
    }

    // Dialogs of this process, found among its windows (API 29). zh-CN: 在本进程的窗口中查找对话框 (API 29).
    private fun dialogRoot(predicate: (View) -> Boolean): View {
        val found = AtomicReference<View>()
        waitUntil("the dialog shows") {
            onMain {
                android.view.inspector.WindowInspector.getGlobalWindowViews()
                    .lastOrNull { root -> root.isShown && root !== activity!!.window.decorView && predicate(root) }
                    ?.also(found::set) != null
            }
        }
        return found.get()
    }

    private fun clickDialogText(text: String) {
        val root = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString() == text } }
        onMain {
            var view: View? = descendants(root).first { it is TextView && it.text?.toString() == text }
            while (view != null && !view.isClickable) view = view.parent as? View
            assertNotNull("nothing clickable holds \"$text\"", view)
            view!!.performClick()
        }
        waitUntil("the menu closes") { onMain { !root.isShown } }
    }

    private fun fillDialogInput(title: String, text: String) {
        val root = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString() == title } && descendants(root).any { it is EditText } }
        onMain { (descendants(root).first { it is EditText } as EditText).setText(text) }
        clickIn(root, "md_buttonDefaultPositive")
        waitUntil("the dialog closes") { onMain { !root.isShown } }
    }

    private fun fillBreakpointDialog(field: Int, text: String) {
        val root = dialogRoot { root -> descendants(root).any { it.id == field && it.isShown } }
        onMain { (descendants(root).first { it.id == field } as EditText).setText(text) }
        clickIn(root, "md_buttonDefaultPositive")
        waitUntil("the dialog closes") { onMain { !root.isShown } }
    }

    private fun clickIn(root: View, entryName: String) {
        onMain {
            val button = descendants(root).first { it.id != View.NO_ID && entryNameOf(it) == entryName }
            button.performClick()
        }
    }

    private fun entryNameOf(view: View): String? = runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull()

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
        }
    }

    // The prefix of the screenshots in /data/local/tmp, from the argument p8Shots (the device and build), or null.
    // zh-CN: /data/local/tmp 中截图的前缀, 取自参数 p8Shots (设备与构建), 没有时为 null.
    private fun shotDirectory(): String? = InstrumentationRegistry.getArguments().getString("p8Shots")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }

    // The shell of the UiAutomation writes the screenshot, so adb can pull it. zh-CN: 由 UiAutomation 的 shell 写截图, 以便 adb 拉取.
    private fun shot(name: String) {
        val prefix = shotDirectory() ?: return
        instrumentation.waitForIdleSync()
        SystemClock.sleep(600L)
        val path = "/data/local/tmp/probe-p8-panel-$prefix-$name.png"
        instrumentation.uiAutomation.executeShellCommand("screencap -p $path").use { descriptor ->
            java.io.FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
        }
        android.util.Log.i(TAG, "screenshot $path")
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
        const val TAG = "EditorDebugPanelDeviceTest"
        const val LINE_X = 3
        const val LINE_PUSH_X = 5
        const val LINE_LOOP_PUSH = 10
        const val LINE_RESULT = 12
        val SCRIPT_FUNCTION = """
            var log = [];
            function work(a) {
                var x = a + 1;
                var obj = { n: 1, list: [10, 20, 30] };
                log.push(x);
                return x * 2;
            }
            var y = work(40);
            for (var i = 0; i < 5; i++) {
                log.push('i' + i);
            }
            files.write(REPORT, log.join('|') + '|' + y);
        """.trimIndent() + "\n"

        const val LINE_INNER = 4
        const val LINE_OUTER_CALL = 8
        const val LINE_WORKER_FIRST = 11
        const val LINE_WORKER_LAST = 13
        const val LINE_SLEEP = 16
        const val LINE_REPORT = 19
        val SCRIPT_THREADS = """
            var log = [];
            function inner(depth) {
                var deep = depth * 2;
                log.push(deep);
            }
            function outer() {
                var outerLocal = 'outer';
                inner(3);
            }
            var worker = threads.start(function () {
                for (var k = 0; k < 400; k++) {
                    var inThread = 'thread' + k;
                    sleep(50);
                }
            });
            sleep(300);
            outer();
            worker.interrupt();
            files.write(REPORT, log.join('|'));
        """.trimIndent() + "\n"

        const val LINE_DATA_START = 6
        const val LINE_DATA_LOOP_WRITE = 14
        const val LINE_DATA_DONE = 20

        // work() has no nested function, so its locals are register locals whose watches end with its frame; the object with
        // the getter comes from makeObj for that reason.
        // zh-CN: work() 里没有嵌套函数, 因此其局部变量是寄存器局部变量, 监视随其帧结束; 带 getter 的对象因此由 makeObj 创建.
        val SCRIPT_DATA = """
            var report = [];
            function work() {
                var count = 0;
                var obj = makeObj();
                var list = [10, 20, 30];
                report.push('start');
                obj.n = 5;
                report.push('n' + obj.n);
                list[1] = 99;
                report.push('e' + list[1]);
                count = 7;
                report.push('c' + count);
                for (var k = 0; k < 5; k++) {
                    obj.n = k * 10;
                }
                report.push('k' + obj.n);
                return count;
            }
            work();
            report.push('done');
            files.write(REPORT, report.join('|'));
            function makeObj() {
                return { n: 1, get g() { return 2; } };
            }
        """.trimIndent() + "\n"

        const val LINE_REQUIRE_CALL = 2
        const val LINE_MODULE_RETURN = 4
        val SCRIPT_REQUIRE = """
            var mod = require(MODULE);
            var result = mod.twice(21);
            files.write(REPORT, String(result));
        """.trimIndent() + "\n"
        val MODULE = """
            module.exports = {
                twice: function (v) {
                    var doubled = v * 2;
                    return doubled;
                }
            };
        """.trimIndent() + "\n"
    }
}
