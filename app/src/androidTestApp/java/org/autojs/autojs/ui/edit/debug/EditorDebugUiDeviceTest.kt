package org.autojs.autojs.ui.edit.debug

import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugProgram
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.debug.DebugTargetState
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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the debugging flow of the editor through its own views (3-Probe Debugger ROADMAP P1.9): a long click on
 * "run" starts debugging, the toolbar steps, resumes and force stops, the debug panel (P8, before it the debug bar) shows
 * watches and the variable under the cursor, a breakpoint of a child thread stops, and a run controlled by another frontend is told in a dialog first.
 * zh-CN: 通过编辑器自身界面验收调试流程 (3-Probe Debugger ROADMAP P1.9): 长按 "运行" 开始调试, 工具栏单步, 继续与强制停止,
 * 调试面板 (P8, 此前为调试栏) 显示监视值与光标处的变量, 子线程断点会停下, 由其他前端控制的运行先以对话框提示.
 */
class EditorDebugUiDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val originalEnginePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE)
    private val originalSelectionModePreference = StoredString.capture(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
    private lateinit var directory: File
    private lateinit var script: File
    private lateinit var report: File
    private var activity: EditActivity? = null

    private class Remote(override val label: String) : DebugFrontend {
        override fun onEvent(event: DebugEvent) = Unit
    }

    @Before
    fun setUp() {
        // Connects the UiAutomation before any window shows (see the AVD notes of the host). zh-CN: 在任何窗口出现前连接 UiAutomation.
        instrumentation.uiAutomation
        directory = File(context.cacheDir, "editor-debug-ui-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        report = File(directory, "report.txt")
        script = File(directory, "editor-ui-debugged.js")
        script.writeText(SCRIPT.replace("REPORT", "'" + report.absolutePath + "'"))
    }

    @After
    fun tearDown() {
        activity?.let { launched ->
            onMain {
                val editorView = launched.findViewById<EditorView>(R.id.editor_view)
                if (editorView?.isScriptRunning() == true) editorView.forceStop()
                if (!launched.isDestroyed) launched.finishAndRemoveTask()
            }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(500)
        }
        activity = null
        val editor = Pref.get().edit()
        originalEnginePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE)
        originalSelectionModePreference.restore(editor, EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
        editor.commit()
        // Breakpoints and watches are kept with the file since P8.4. zh-CN: 自 P8.4 起断点与监视随文件保存.
        onMain {
            EditorBreakpointStore.get(context).clear(DebugSourceNames.normalize(script.path))
            EditorBreakpointStore.get(context).setWatches(DebugSourceNames.normalize(script.path), emptyList())
        }
        directory.deleteRecursively()
    }

    /**
     * Breakpoint, step, watches, the variable under the cursor, a breakpoint of a child thread and force stop, all from the views.
     * zh-CN: 断点, 单步, 监视, 光标处的变量, 子线程断点与强制停止, 全部经由界面操作.
     */
    @Test
    fun toolbarStepsWatchesStopsInChildThreadAndForceStops() {
        val enabledBefore = DebugCore.instance.isEnabled
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_MAIN, LINE_THREAD)

        longClickRun()
        awaitDebugStop(editorView, LINE_MAIN)
        assertEquals(
            context.getString(R.string.text_editor_debug_panel_paused_at, script.name, LINE_MAIN),
            onMain { editorView.debugPanel.title.text.toString() },
        )

        onMain {
            panel().addWatch("x")
            panel().addWatch("log.length")
        }
        awaitWatch(editorView, "x", "41")
        awaitWatch(editorView, "log.length", "0")

        click(R.id.step_over)
        awaitDebugStop(editorView, LINE_MAIN + 1)
        awaitWatch(editorView, "log.length", "1")

        click(R.id.resume)
        awaitDebugStop(editorView, LINE_THREAD)
        // The cursor on "inThread" of "    log.push(inThread);". zh-CN: 光标放在 "    log.push(inThread);" 的 "inThread" 上.
        onMain { editorView.editor.jumpTo(LINE_THREAD - 1, 16) }
        waitUntil("the variable under the cursor is shown") {
            onMain {
                val current = panel().cursorRow
                current?.name == "inThread" && current.value?.contains("thread") == true
            }
        }

        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        assertFalse("the script went on after force stop", report.exists())
        assertEquals(enabledBefore, DebugCore.instance.isEnabled)
    }

    /**
     * A run controlled by another frontend is told in a dialog; "cancel" keeps the editor as it is, "continue" debugs a separate run.
     * zh-CN: 由其他前端控制的运行先以对话框提示; "取消" 保持编辑器不变, "继续" 调试另外一次运行.
     */
    @Test
    fun runControlledByAnotherFrontendAsksFirst() {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        val editorView = launchEditor()
        addBreakpoints(editorView, LINE_MAIN)
        val lease = DebugCore.instance.enableDebugging()
        try {
            val remote = DebugCore.instance.launch(DebugProgram.File(script.path), Remote(REMOTE_LABEL))
            assertEquals(DebugTargetState.HELD, remote.target.state)

            longClickRun()
            clickDialogButton("md_buttonDefaultNegative")
            SystemClock.sleep(1_000)
            assertTrue(onMain { toolbar() is NormalToolbarFragment })
            assertEquals(View.GONE, onMain { editorView.debugPanel.visibility })
            assertTrue(ownTargets().isEmpty())

            longClickRun()
            clickDialogButton("md_buttonDefaultPositive")
            awaitDebugStop(editorView, LINE_MAIN)
            assertEquals(EditorDebugger.LABEL, ownTargets().single().controllerLabel)
            assertEquals(DebugTargetState.HELD, remote.target.state)

            click(R.id.force_stop)
            awaitDebuggingLeft(editorView)
            remote.terminate()
            waitUntil("the remote run ends") { DebugCore.instance.targets().none { it.executionId == remote.target.executionId } }
        } finally {
            lease.close()
        }
    }

    /**
     * Q111 B: a breakpoint of the UI thread (the thread of the editor) does not hold the editor: the script goes on and a toast
     * says where it stopped. The script reads the count of its UI thread callback after 1.5 s, so a held UI thread shows as 0.
     * zh-CN: Q111 B: 界面线程 (编辑器所在的线程) 上的断点不会占住编辑器: 脚本继续运行, Toast 说明停下的位置. 脚本在 1.5 s 后读取界面线程回调的计数,
     * 界面线程被占住时为 0.
     */
    @Test
    fun aStopOfTheUiThreadGoesOnWithAToast() {
        script.writeText(UI_THREAD_SCRIPT.replace("REPORT", "'" + report.absolutePath + "'"))
        val toasts = LinkedBlockingQueue<String>()
        val automation = instrumentation.uiAutomation
        automation.setOnAccessibilityEventListener { event ->
            if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) toasts += event.text.joinToString("")
        }
        try {
            val editorView = launchEditor()
            addBreakpoints(editorView, LINE_UI_CALLBACK)
            longClickRun()
            waitUntil("the script writes its report", 30_000) { report.isFile && report.length() > 0 }
            assertEquals("1", report.readText())
            val expected = context.getString(R.string.text_editor_debug_ui_thread_continued, script.name, LINE_UI_CALLBACK)
            val deadline = SystemClock.uptimeMillis() + 10_000
            var shown = false
            while (!shown && SystemClock.uptimeMillis() < deadline) {
                shown = toasts.poll(200, TimeUnit.MILLISECONDS)?.contains(expected) == true
            }
            assertTrue("no toast: $expected", shown)
            awaitDebuggingLeft(editorView)
        } finally {
            automation.setOnAccessibilityEventListener(null)
        }
    }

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

    private fun addBreakpoints(editorView: EditorView, vararg lines: Int) {
        onMain {
            lines.forEach { line ->
                editorView.editor.jumpTo(line - 1, 0)
                editorView.editor.addOrRemoveBreakpointAtCurrentLine()
            }
        }
        waitUntil("the breakpoints are set") {
            onMain { lines.all { line -> editorView.editor.breakpointsSnapshot.any { it.line == line - 1 && it.enabled } } }
        }
    }

    private fun toolbar() = activity!!.supportFragmentManager.findFragmentById(R.id.toolbar_menu)

    private fun panel() = (toolbar() as DebugToolbarFragment).panel!!

    private fun longClickRun() {
        assertTrue("run did not take the long click", onMain { activity!!.findViewById<View>(R.id.run).performLongClick() })
    }

    private fun click(id: Int) {
        waitUntil("${context.resources.getResourceEntryName(id)} is enabled") { onMain { activity!!.findViewById<View>(id).isEnabled } }
        onMain { activity!!.findViewById<View>(id).performClick() }
    }

    private fun awaitDebugStop(editorView: EditorView, line: Int) {
        waitUntil("debugging stops at line $line", 20_000) {
            onMain {
                toolbar() is DebugToolbarFragment &&
                    editorView.debugPanel.visibility == View.VISIBLE &&
                    editorView.editor.createStateSnapshot().debuggingLine == line - 1 &&
                    activity!!.findViewById<View>(R.id.step_over).isEnabled
            }
        }
    }

    private fun awaitWatch(editorView: EditorView, name: String, value: String) {
        waitUntil("the watch shows the value") {
            onMain { panel().watchesAdapter.rows.any { it.depth == 0 && it.name == name && it.value == value } }
        }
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
        waitUntil("the run of the editor leaves the core") { ownTargets().isEmpty() }
    }

    private fun ownTargets() = DebugCore.instance.targets().filter {
        it.sourceName == DebugSourceNames.normalize(script.path) && it.controllerLabel == EditorDebugger.LABEL
    }

    // Finds the dialog that names the remote frontend among the windows of this process and clicks one of its buttons.
    // zh-CN: 在本进程的窗口中找到提及远程前端的对话框, 点击其中一个按钮.
    private fun clickDialogButton(entryName: String) {
        val button = AtomicReference<View>()
        waitUntil("the dialog naming the remote frontend shows") {
            onMain {
                val root = android.view.inspector.WindowInspector.getGlobalWindowViews().firstOrNull { root ->
                    root.isShown && descendants(root).any { it is TextView && it.text?.contains("\"$REMOTE_LABEL\"") == true }
                }
                val found = root?.let { descendants(it).firstOrNull { view -> view.id != View.NO_ID && entryNameOf(view) == entryName } }
                button.set(found)
                found != null && found.isShown
            }
        }
        onMain { button.get().performClick() }
        waitUntil("the dialog closes") { onMain { !button.get().isShown } }
    }

    private fun entryNameOf(view: View): String? = runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull()

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
        }
    }

    private fun waitUntil(message: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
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
        lastError?.let { throw AssertionError("$message: ${it.message}", it) }
        fail(message)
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

    private companion object {
        const val REMOTE_LABEL = "remote-ide"
        const val LINE_MAIN = 3
        const val LINE_THREAD = 7
        val SCRIPT = """
            var log = [];
            var x = 41;
            log.push(x + 1);
            var y = x * 2;
            var worker = threads.start(function () {
                var inThread = 'thread';
                log.push(inThread);
            });
            worker.join();
            files.write(REPORT, log.join('|') + '|' + y);
        """.trimIndent() + "\n"

        const val LINE_UI_CALLBACK = 3

        // Line 3 runs on the UI thread. zh-CN: 第 3 行运行在界面线程上.
        val UI_THREAD_SCRIPT = """
            var hits = new java.util.concurrent.atomic.AtomicInteger(0);
            ui.post(function () {
                hits.incrementAndGet();
            });
            sleep(1500);
            files.write(REPORT, String(hits.get()));
        """.trimIndent() + "\n"
    }
}
