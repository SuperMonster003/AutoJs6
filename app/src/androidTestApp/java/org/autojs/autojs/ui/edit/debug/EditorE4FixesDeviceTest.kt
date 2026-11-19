package org.autojs.autojs.ui.edit.debug

import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.debug.DebugSourceNames
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.editor.AceEditorPluginStateMonitor
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineType
import org.autojs.autojs.ui.edit.theme.AceEditorThemes
import org.autojs.autojs.ui.edit.toolbar.DebugToolbarFragment
import org.autojs.autojs.ui.edit.toolbar.NormalToolbarFragment
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import org.autojs.plugin.editor.api.EditorPluginContract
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
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of the three fixes the maintainer's look at the debug panel asked for (3-Probe Debugger ROADMAP P8.5, E4),
 * in the native and the Ace editor: breakpoints move with their lines when lines are inserted or deleted before them (with
 * undo, redo, saving, leaving without saving and opening the file again); the text in the editor is debugged, saved or not,
 * also while it is edited during the run; the panel is light or dark like the editor, and the buttons of its dialogs take the
 * color of the editor settings dialog, in the four looks of the app and the editor. An undo of a deleted line brings its
 * breakpoint back (Q222 B, T292); the screenshots show the amber stop line (Q226 A, T293); a breakpoint past the end of the
 * document leaves the gutter and the store still (T295).
 * Run with the argument p8Shots=<prefix> to also save screenshots as /data/local/tmp/probe-p8-panel-<prefix>-*.png.
 * zh-CN: 维护者目检调试面板后要求的三项修正的设备验收 (3-Probe Debugger ROADMAP P8.5, E4), 原生与 Ace 两种编辑器: 在断点之前插入或删除行时断点随所在行移动
 * (含撤销, 重做, 保存, 不保存而离开与重新打开文件); 调试的是编辑器中的文本, 无论是否已保存, 运行期间被编辑时也对得上; 面板的亮暗跟随编辑器, 其对话框的按钮
 * 与编辑器设置对话框同色, 覆盖应用与编辑器亮暗的四种组合. 撤销删除的行时其断点回来 (Q222 B, T292); 截图显示琥珀色的停下行 (Q226 A, T293);
 * 超出文档末尾的断点不会让行号栏与存储来回变化 (T295).
 * 带参数 p8Shots=<前缀> 运行时另存截图为 /data/local/tmp/probe-p8-panel-<前缀>-*.png.
 */
class EditorE4FixesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = EditorBreakpointStore.get(context)
    private val keys = listOf(
        EditorEnginePreferences.KEY_EDITOR_ENGINE,
        EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE,
        context.getString(R.string.key_editor_theme),
        context.getString(R.string.key_editor_theme_light),
        context.getString(R.string.key_editor_theme_dark),
    )
    private val stored = keys.associateWith { StoredString.capture(it) }
    private val originalPanelLevel = store.panelLevel
    private val originalNightMode = AppCompatDelegate.getDefaultNightMode()
    private lateinit var directory: File
    private lateinit var script: File
    private val sources = LinkedHashSet<String>()
    private var activity: EditActivity? = null

    @Before
    fun setUp() {
        // Connects the UiAutomation before any window shows (see the AVD notes of the host). zh-CN: 在任何窗口出现前连接 UiAutomation.
        instrumentation.uiAutomation
        directory = File(context.cacheDir, "editor-e4-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        script = File(directory, "e4-lines.js")
        store.panelLevel = DebugPanelLevel.HALF
    }

    @After
    fun tearDown() {
        closeEditor()
        onMain { AppCompatDelegate.setDefaultNightMode(originalNightMode) }
        val editor = Pref.get().edit()
        stored.forEach { (key, value) -> value.restore(editor, key) }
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

    // region Breakpoints follow their lines. zh-CN: 断点随所在行移动.

    @Test
    fun nativeBreakpointsFollowTheirLines() = breakpointsFollowTheirLines(EditorEngineType.NATIVE)

    @Test
    fun aceBreakpointsFollowTheirLines() {
        assumeAce()
        breakpointsFollowTheirLines(EditorEngineType.ACE)
    }

    /**
     * 10 / 11 / 12 become 11 / 12 / 13 when a line comes in at line 6, and come back when it goes; with their condition, hit
     * count, log message and enabled state; undo and redo; kept when the file is saved and opened again; back on the lines of
     * the file when the editor is left without saving.
     * zh-CN: 在第 6 行插入一行后 10 / 11 / 12 变为 11 / 12 / 13, 删除该行后回退; 条件, 命中次数, 日志消息与启用状态随之移动; 撤销与重做; 保存并重新打开后保持;
     * 不保存而离开编辑器时回到文件中的行.
     */
    private fun breakpointsFollowTheirLines(type: EditorEngineType) {
        writeScript((1..20).joinToString("\n") { "var v$it = $it;" })
        val source = sourceOf(script)
        onMain {
            store.put(source, EditorBreakpointSpec(10, condition = "v1 > 0"))
            store.put(source, EditorBreakpointSpec(11, enabled = false, hitCondition = ">= 1"))
            store.put(source, EditorBreakpointSpec(12, logMessage = "v2 = {v2}"))
        }
        var editorView = launchEditor(type)
        awaitLines(editorView, 10, "initial")

        onMain {
            editorView.editor.jumpTo(5, 0)
            editorView.editor.insert("var added = 0;\n")
        }
        awaitLines(editorView, 11, "a line inserted at line 6")
        onMain {
            editorView.editor.jumpTo(5, 0)
            editorView.editor.deleteLine()
        }
        awaitLines(editorView, 10, "the inserted line deleted")
        onMain { editorView.editor.undo() }
        awaitLines(editorView, 11, "undo")
        onMain { editorView.editor.redo() }
        awaitLines(editorView, 10, "redo")

        // Saved and opened again. zh-CN: 保存后重新打开.
        onMain {
            editorView.editor.jumpTo(5, 0)
            editorView.editor.insert("var added = 0;\n")
        }
        awaitLines(editorView, 11, "inserted again")
        onMain { editorView.save().subscribe({}, { error -> android.util.Log.w(TAG, "save: $error") }) }
        waitUntil("the file is saved", 10_000) { script.readText().contains("var added = 0;") }
        val file = File(context.filesDir, "editor-debug/state.json")
        waitUntil("the store is written") { file.isFile && EditorBreakpointStore(file, Executor { it.run() }).breakpoints(source).map { it.line } == listOf(11, 12, 13) }
        closeEditor()
        editorView = launchEditor(type)
        awaitLines(editorView, 11, "opened again")

        // Left without saving: the breakpoints go back to the lines of the file. zh-CN: 不保存而离开: 断点回到文件中的行.
        onMain {
            editorView.editor.jumpTo(0, 0)
            editorView.editor.insert("var first = 0;\n")
        }
        awaitLines(editorView, 12, "a line inserted at line 1, not saved")
        onMain { activity!!.finish() }
        clickDialogText(context.getString(R.string.text_exit_directly))
        waitUntil("the editor closes", 10_000) { activity!!.isDestroyed }
        activity = null
        SystemClock.sleep(300)
        assertFalse(script.readText().startsWith("var first"))
        editorView = launchEditor(type)
        awaitLines(editorView, 11, "opened after leaving without saving")
    }

    // The three breakpoints start at [first] with their properties, the gutter shows the enabled ones, the store file agrees.
    // zh-CN: 三个断点从 [first] 开始且属性不变, 行号栏显示其中已启用的, 存储文件一致.
    private fun awaitLines(editorView: EditorView, first: Int, step: String) {
        val source = sourceOf(script)
        val expected = listOf(
            EditorBreakpointSpec(first, condition = "v1 > 0"),
            EditorBreakpointSpec(first + 1, enabled = false, hitCondition = ">= 1"),
            EditorBreakpointSpec(first + 2, logMessage = "v2 = {v2}"),
        )
        waitUntil("$step: breakpoints at $first / ${first + 1} / ${first + 2}", 10_000, detail = {
            onMain { "store=${store.breakpoints(source).map { it.line }} gutter=${marks(editorView)}" }
        }) {
            onMain { store.breakpoints(source) == expected && marks(editorView) == setOf(first - 1, first + 1) }
        }
        record("$step: store ${expected.map { it.line }}, gutter ${listOf(first, first + 2)}")
    }

    private fun marks(editorView: EditorView) = editorView.editor.breakpointsSnapshot.filter { it.enabled }.mapTo(sortedSetOf()) { it.line }

    @Test
    fun nativeUndoBringsBackDeletedBreakpoints() = undoBringsBackDeletedBreakpoints(EditorEngineType.NATIVE)

    @Test
    fun aceUndoBringsBackDeletedBreakpoints() {
        assumeAce()
        undoBringsBackDeletedBreakpoints(EditorEngineType.ACE)
    }

    /**
     * Q222 B (T292): deleting line 11 takes its disabled breakpoint (with its hit count) away and moves the log point up; an
     * undo brings it back on line 11 with its properties, a redo takes it away again, another undo brings it back. Then lines
     * 10 to 12 are deleted one by one and undone (one undo or several, as the editor groups them): all three come back.
     * The store, the gutter and the store file agree at each step.
     * zh-CN: Q222 B (T292): 删除第 11 行时其停用的断点 (连同命中次数) 被移除, 日志点上移; 撤销后它连同属性回到第 11 行, 重做时再次移除, 再撤销又回来.
     * 之后逐行删除第 10 至 12 行再撤销 (编辑器可能合成一次或多次撤销): 三个断点都回来. 每一步都核对存储, 行号栏与存储文件.
     */
    private fun undoBringsBackDeletedBreakpoints(type: EditorEngineType) {
        val text = (1..20).joinToString("\n") { "var v$it = $it;" }
        writeScript(text)
        val source = sourceOf(script)
        onMain {
            store.put(source, EditorBreakpointSpec(10, condition = "v1 > 0"))
            store.put(source, EditorBreakpointSpec(11, enabled = false, hitCondition = ">= 1"))
            store.put(source, EditorBreakpointSpec(12, logMessage = "v2 = {v2}"))
        }
        val editorView = launchEditor(type)
        awaitLines(editorView, 10, "initial")
        val afterDelete = listOf(EditorBreakpointSpec(10, condition = "v1 > 0"), EditorBreakpointSpec(11, logMessage = "v2 = {v2}"))

        onMain {
            editorView.editor.jumpTo(10, 0)
            editorView.editor.deleteLine()
        }
        awaitSpecs(editorView, afterDelete, "line 11 deleted")
        onMain { editorView.editor.undo() }
        awaitLines(editorView, 10, "undo brings line 11 back")
        awaitFile(source, 10)
        onMain { editorView.editor.redo() }
        awaitSpecs(editorView, afterDelete, "redo deletes it again")
        onMain { editorView.editor.undo() }
        awaitLines(editorView, 10, "undo after the redo")

        repeat(3) {
            onMain {
                editorView.editor.jumpTo(9, 0)
                editorView.editor.deleteLine()
            }
            SystemClock.sleep(300)
        }
        waitUntil("lines 10 to 12 deleted", 10_000) { onMain { store.breakpoints(source).isEmpty() && marks(editorView).isEmpty() } }
        record("lines 10 to 12 deleted: store [], gutter []")
        var undos = 0
        while (undos < 3 && onMain { editorView.editor.textSnapshot } != text) {
            onMain { editorView.editor.undo() }
            undos++
            SystemClock.sleep(500)
        }
        record("undone in $undos step(s)")
        awaitLines(editorView, 10, "undo of the three deletions")
        awaitFile(source, 10)
    }

    // The breakpoints are [expected], the gutter shows the enabled ones. zh-CN: 断点为 [expected], 行号栏显示其中已启用的.
    private fun awaitSpecs(editorView: EditorView, expected: List<EditorBreakpointSpec>, step: String) {
        val source = sourceOf(script)
        val gutter = expected.filter { it.enabled }.mapTo(sortedSetOf()) { it.line - 1 }
        waitUntil("$step: breakpoints ${expected.map { it.line }}", 10_000, detail = {
            onMain { "store=${store.breakpoints(source)} gutter=${marks(editorView)}" }
        }) {
            onMain { store.breakpoints(source) == expected && marks(editorView) == gutter }
        }
        record("$step: store ${expected.map { it.line }}, gutter ${gutter.map { it + 1 }}")
    }

    // The store file has the three breakpoints from [first] on. zh-CN: 存储文件中三个断点从 [first] 开始.
    private fun awaitFile(source: String, first: Int) {
        val file = File(context.filesDir, "editor-debug/state.json")
        val expected = listOf(
            EditorBreakpointSpec(first, condition = "v1 > 0"),
            EditorBreakpointSpec(first + 1, enabled = false, hitCondition = ">= 1"),
            EditorBreakpointSpec(first + 2, logMessage = "v2 = {v2}"),
        )
        waitUntil("the store file has the breakpoints at $first / ${first + 1} / ${first + 2}", 10_000) {
            file.isFile && EditorBreakpointStore(file, Executor { it.run() }).breakpoints(source) == expected
        }
        record("store file: ${expected.map { it.line }}")
    }

    @Test
    fun nativeLinesPastTheEndStayStill() = linesPastTheEndStayStill(EditorEngineType.NATIVE)

    @Test
    fun aceLinesPastTheEndStayStill() {
        assumeAce()
        linesPastTheEndStayStill(EditorEngineType.ACE)
    }

    /**
     * T295: the last four of ten lines are deleted, which takes the breakpoint of line 10 away (the Ace page keeps its mark
     * past the end), then the store gets a breakpoint on line 9, past the end of the six lines left (as for a file that got
     * shorter). The breakpoint of line 6 stays, the store keeps still and the main thread stays free: before, the gutter took
     * the mark of the last line away and put it back without end. An undo brings the lines back with 6 / 9 / 10.
     * zh-CN: T295: 删除十行中的最后四行, 第 10 行的断点随之移除 (Ace 页面把它的标记留在末尾之后), 然后存储得到第 9 行的断点, 超出剩下六行的末尾
     * (与文件变短时相同). 第 6 行的断点保留, 存储不再变化, 主线程保持空闲: 此前行号栏会不停地撤下又放回最后一行的标记. 撤销后各行回来, 断点为 6 / 9 / 10.
     */
    private fun linesPastTheEndStayStill(type: EditorEngineType) {
        val text = (1..10).joinToString("\n") { "var v$it = $it;" }
        writeScript(text)
        val source = sourceOf(script)
        onMain {
            store.put(source, EditorBreakpointSpec(6))
            store.put(source, EditorBreakpointSpec(10))
        }
        val editorView = launchEditor(type)
        awaitBreakpoints(editorView, listOf(6, 10), setOf(5, 9), "initial")
        onMain { editorView.editor.replaceAllTextUndoably(text.split("\n").take(6).joinToString("\n"), "e4-past-the-end") }
        waitUntil("six lines left", 10_000, detail = { onMain { "lines=${editorView.editor.lineCountSnapshot}" } }) {
            onMain { editorView.editor.lineCountSnapshot == 6 }
        }
        awaitBreakpoints(editorView, listOf(6), setOf(5), "lines 7 to 10 deleted")
        var changes = 0
        val listener = EditorBreakpointStore.Listener { if (it == source) changes++ }
        onMain {
            store.addListener(listener)
            store.put(source, EditorBreakpointSpec(9))
        }
        try {
            var slowest = 0L
            repeat(15) {
                SystemClock.sleep(200)
                val start = SystemClock.uptimeMillis()
                onMain { }
                slowest = maxOf(slowest, SystemClock.uptimeMillis() - start)
            }
            val counted = onMain { changes }
            val shown = onMain { marks(editorView).filterTo(sortedSetOf()) { it < 6 } }
            record("line 9 past the end: $counted change(s) of the store in 3 s, the main thread answered within $slowest ms")
            assertEquals(listOf(6, 9), onMain { store.breakpoints(source).map { it.line } })
            assertTrue("the store kept changing: $counted change(s)", counted <= 2)
            assertTrue("the main thread was busy for $slowest ms", slowest < 1_000)
            assertEquals(setOf(5), shown)
        } finally {
            onMain { store.removeListener(listener) }
        }
        var undos = 0
        while (undos < 3 && onMain { editorView.editor.textSnapshot } != text) {
            onMain { editorView.editor.undo() }
            undos++
            SystemClock.sleep(500)
        }
        record("undone in $undos step(s)")
        awaitBreakpoints(editorView, listOf(6, 9, 10), setOf(5, 8, 9), "undo brings the lines back")
    }

    @Test
    fun nativeUndoNearTheEnd() = undoNearTheEnd(EditorEngineType.NATIVE)

    @Test
    fun aceUndoNearTheEnd() {
        assumeAce()
        undoNearTheEnd(EditorEngineType.ACE)
    }

    /**
     * T297 (the maintainer's check of T295): six lines and an empty last line, breakpoints on 6 (with a condition), 7 and 9
     * (past the end). Deleting line 6 takes its breakpoint away and moves the one of line 7 up; an undo brings line 6 back
     * with its condition and the gutter shows 6 / 7 again, a redo takes it away again, another undo brings it back.
     * zh-CN: T297 (维护者复验 T295 时发现): 六行加一个空的末行, 断点在 6 (带条件), 7 与 9 (超出末尾). 删除第 6 行时其断点移除, 第 7 行的断点上移;
     * 撤销后第 6 行连同条件回来, 行号栏重新显示 6 / 7, 重做时再次移除, 再撤销又回来.
     */
    private fun undoNearTheEnd(type: EditorEngineType) {
        val text = (1..6).joinToString("\n") { "var v$it = $it;" } + "\n"
        writeScript(text)
        val source = sourceOf(script)
        onMain {
            store.put(source, EditorBreakpointSpec(6, condition = "v1 > 0"))
            store.put(source, EditorBreakpointSpec(7))
            store.put(source, EditorBreakpointSpec(9))
        }
        val editorView = launchEditor(type)
        awaitBreakpoints(editorView, listOf(6, 7, 9), setOf(5, 6), "initial")
        onMain {
            editorView.editor.jumpTo(5, 0)
            editorView.editor.deleteLine()
        }
        awaitBreakpoints(editorView, listOf(6, 9), setOf(5), "line 6 deleted")
        onMain { editorView.editor.undo() }
        awaitBreakpoints(editorView, listOf(6, 7, 9), setOf(5, 6), "undo brings line 6 back")
        assertEquals("v1 > 0", onMain { store.breakpoint(source, 6)?.condition })
        onMain { editorView.editor.redo() }
        awaitBreakpoints(editorView, listOf(6, 9), setOf(5), "redo deletes it again")
        onMain { editorView.editor.undo() }
        awaitBreakpoints(editorView, listOf(6, 7, 9), setOf(5, 6), "undo after the redo")
        assertEquals("v1 > 0", onMain { store.breakpoint(source, 6)?.condition })
    }

    // The store has breakpoints on [lines], the gutter shows [gutter] within the document. zh-CN: 存储中的断点在 [lines], 行号栏在文档范围内显示 [gutter].
    private fun awaitBreakpoints(editorView: EditorView, lines: List<Int>, gutter: Set<Int>, step: String) {
        val source = sourceOf(script)
        fun shown() = marks(editorView).filterTo(sortedSetOf()) { it < editorView.editor.lineCountSnapshot }
        waitUntil("$step: breakpoints $lines", 10_000, detail = {
            onMain { "store=${store.breakpoints(source).map { it.line }} gutter=${marks(editorView)}" }
        }) {
            onMain { store.breakpoints(source).map { it.line } == lines && shown() == gutter }
        }
        record("$step: store $lines, gutter ${gutter.map { it + 1 }}")
    }

    // endregion

    // region The text in the editor is debugged. zh-CN: 调试编辑器中的文本.

    @Test
    fun nativeDebugsUnsavedText() = debugsUnsavedText(EditorEngineType.NATIVE)

    @Test
    fun aceDebugsUnsavedText() {
        assumeAce()
        debugsUnsavedText(EditorEngineType.ACE)
    }

    /**
     * A new document never saved, with the two lines of the maintainer and a breakpoint on line 2, stops at line 2 with k = 3;
     * a saved file changed and not saved runs its changed text.
     * zh-CN: 从未保存的新文档, 写入维护者的两行与第 2 行的断点, 停在第 2 行且 k = 3; 已保存的文件改动后不保存, 运行的是改动后的文本.
     */
    private fun debugsUnsavedText(type: EditorEngineType) {
        val fresh = File(directory, "e4-new.js")
        sources += sourceOf(fresh)
        var editorView = launchEditor(type, fresh, unsaved = true)
        onMain { editorView.editor.insert("let k = 3;\nconsole.log(k);") }
        waitUntil("the two lines are in the editor") { onMain { editorView.editor.textSnapshot == "let k = 3;\nconsole.log(k);" } }
        onMain {
            editorView.editor.jumpTo(1, 0)
            editorView.editor.addOrRemoveBreakpointAtCurrentLine()
        }
        // The document has no file yet, so its breakpoint is a mark of the gutter only (the store keys files, P8.4).
        // zh-CN: 文档还没有文件, 其断点只是行号栏上的标记 (存储以文件为键, P8.4).
        waitUntil("the breakpoint is on line 2") { onMain { marks(editorView) == sortedSetOf(1) } }
        longClickRun()
        var controller = awaitStop(editorView, 2)
        onMain { controller.addWatch("k") }
        awaitWatch(controller, "k", "3")
        record("new unsaved document stops at line 2, k = 3")
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        assertFalse("the new document was not saved", fresh.exists())
        onMain { controller.removeWatch("k") }
        closeEditor()

        writeScript("var a = 1;\nvar b = 2;\n")
        editorView = launchEditor(type)
        onMain {
            editorView.editor.jumpTo(2, 0)
            editorView.editor.insert("var c = a + b;\nc;")
        }
        waitUntil("the changed text is in the editor") { onMain { editorView.editor.textSnapshot.endsWith("var c = a + b;\nc;") } }
        onMain {
            editorView.editor.jumpTo(3, 0)
            editorView.editor.addOrRemoveBreakpointAtCurrentLine()
        }
        waitUntil("the breakpoint is on line 4") { onMain { store.breakpoint(sourceOf(script), 4) != null } }
        longClickRun()
        controller = awaitStop(editorView, 4)
        onMain { controller.addWatch("c") }
        awaitWatch(controller, "c", "3")
        record("changed saved file stops at line 4, c = 3")
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        assertEquals("var a = 1;\nvar b = 2;\n", script.readText())
        onMain { controller.removeWatch("c") }
    }

    /**
     * Edits during the run (T285): a line inserted before the stop moves the stop line and the breakpoints; a breakpoint set on
     * a moved line stops there; one on the new line takes effect in the next run and says so.
     * zh-CN: 运行期间的编辑 (T285): 在停下位置之前插入一行, 停下的行与断点随之移动; 在移动后的行上设的断点在该处停下; 新行上的断点下次调试时生效并写明.
     */
    @Test
    fun nativeEditsDuringTheRunKeepTheLines() {
        writeScript("var a = 1;\nvar b = 2;\nvar c = a + b;\nvar d = c * 2;\nvar e = d + 1;\nvar f = e + 1;\n")
        val source = sourceOf(script)
        onMain {
            store.put(source, EditorBreakpointSpec(3))
            store.put(source, EditorBreakpointSpec(6))
        }
        val editorView = launchEditor(EditorEngineType.NATIVE)
        longClickRun()
        val controller = awaitStop(editorView, 3)
        onMain {
            editorView.editor.jumpTo(0, 0)
            editorView.editor.insert("var note = 0;\n")
        }
        waitUntil("the stop line and the breakpoints move down") {
            onMain { debuggingLine(editorView) == 4 && store.breakpoints(source).map { it.line } == listOf(4, 7) }
        }
        onMain {
            store.put(source, EditorBreakpointSpec(6))
            store.put(source, EditorBreakpointSpec(1))
        }
        waitUntil("the breakpoint on the new line waits for the next run") {
            onMain {
                controller.breakpointsAdapter.items.filterIsInstance<DebugBreakpointsAdapter.Item.Breakpoint>()
                    .any { it.spec.line == 1 && it.detail?.toString() == context.getString(R.string.text_editor_breakpoint_next_run) }
            }
        }
        click(R.id.resume)
        awaitStop(editorView, 6)
        onMain { controller.addWatch("d") }
        awaitWatch(controller, "d", "6")
        click(R.id.resume)
        awaitStop(editorView, 7)
        record("edited during the run: stops at 6 (d = 6) and 7")
        click(R.id.force_stop)
        awaitDebuggingLeft(editorView)
        onMain { controller.removeWatch("d") }
    }

    // endregion

    // region The look follows the editor. zh-CN: 外观跟随编辑器.

    @Test
    fun nativeLookFollowsTheEditor() = lookFollowsTheEditor(EditorEngineType.NATIVE)

    @Test
    fun aceLookFollowsTheEditor() {
        assumeAce()
        lookFollowsTheEditor(EditorEngineType.ACE)
    }

    /**
     * In the four looks (app light / dark x editor light / dark) the panel is light or dark like the editor, and the buttons of
     * its dialogs have the color of the button of the editor settings dialog.
     * zh-CN: 四种外观 (应用亮 / 暗 x 编辑器亮 / 暗) 下面板的亮暗与编辑器一致, 其对话框按钮与编辑器设置对话框的按钮同色.
     */
    private fun lookFollowsTheEditor(type: EditorEngineType) {
        assumeTrue("WindowInspector needs API 29", Build.VERSION.SDK_INT >= 29)
        val engine = type.name.lowercase()
        for (appDark in listOf(false, true)) {
            for (editorDark in listOf(true, false)) {
                val look = "${engine}-app-${if (appDark) "dark" else "light"}-editor-${if (editorDark) "dark" else "light"}"
                onMain { AppCompatDelegate.setDefaultNightMode(if (appDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO) }
                setEditorTheme(type, editorDark)
                writeScript(LOOK_SCRIPT)
                onMain { store.clear(sourceOf(script)) }
                val editorView = launchEditor(type)
                onMain { editorView.editor.jumpTo(3, 0); editorView.editor.addOrRemoveBreakpointAtCurrentLine() }
                waitUntil("the breakpoint is on line 4") { onMain { store.breakpoint(sourceOf(script), 4) != null } }
                longClickRun()
                val controller = awaitStop(editorView, 4)
                val panel = controller.panel
                onMain { panel.settle(DebugPanelLevel.HALF) }
                awaitRow(controller.variablesAdapter, "obj")
                val panelDark = onMain {
                    val night = panel.uiContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                    val background = (panel.background as ColorDrawable).color
                    assertEquals("$look: the night mode of the panel", editorDark, night)
                    ColorUtils.isLuminanceDark(background)
                }
                assertEquals("$look: the panel is dark like the editor", editorDark, panelDark)
                shot("e4-$look-panel")

                // The value dialog of a variable (DISMISS, COPY VALUE) and the breakpoint dialog (OK, CANCEL, REMOVE).
                // zh-CN: 变量的值对话框 (关闭, 复制值) 与断点对话框 (确定, 取消, 移除).
                val expected = settingsButtonColor(editorView, look)
                clickRow(panel.variablesView, controller.variablesAdapter) { it.name == "k" }
                val valueDialog = dialogRoot { root -> buttonOf(root, "md_buttonDefaultNeutral") != null && root.isShown }
                assertEquals("$look: DISMISS", expected, onMain { buttonOf(valueDialog, "md_buttonDefaultPositive")!!.currentTextColor })
                assertEquals("$look: COPY VALUE", expected, onMain { buttonOf(valueDialog, "md_buttonDefaultNeutral")!!.currentTextColor })
                shot("e4-$look-value-dialog")
                onMain { buttonOf(valueDialog, "md_buttonDefaultPositive")!!.performClick() }
                waitUntil("the value dialog closes") { onMain { !valueDialog.isShown } }
                onMain { EditorBreakpointDialogs.showEditor(activity!!, store, sourceOf(script), 4, EditorBreakpointDialogs.Kind.BREAKPOINT, store.breakpoint(sourceOf(script), 4)) }
                val dialog = dialogRoot { root -> descendants(root).any { it.id == R.id.breakpoint_condition } }
                assertEquals("$look: OK", expected, onMain { buttonOf(dialog, "md_buttonDefaultPositive")!!.currentTextColor })
                assertEquals("$look: CANCEL", expected, onMain { buttonOf(dialog, "md_buttonDefaultNegative")!!.currentTextColor })
                shot("e4-$look-breakpoint-dialog")
                onMain { buttonOf(dialog, "md_buttonDefaultNegative")!!.performClick() }
                waitUntil("the breakpoint dialog closes") { onMain { !dialog.isShown } }
                record("$look: panel dark = $panelDark, buttons #${Integer.toHexString(expected)}")
                click(R.id.force_stop)
                awaitDebuggingLeft(editorView)
                closeEditor()
            }
        }
    }

    // The color of the button of the editor settings dialog, the reference of the dialogs of the panel.
    // zh-CN: 编辑器设置对话框按钮的颜色, 面板对话框的参照.
    private fun settingsButtonColor(editorView: EditorView, look: String): Int {
        onMain { editorView.showEditorSettingsDialog() }
        val title = context.getString(R.string.text_code_editor_settings)
        val root = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString() == title } }
        SystemClock.sleep(500)
        shot("e4-$look-settings-dialog")
        val color = onMain { buttonOf(root, "md_buttonDefaultPositive")!!.currentTextColor }
        assertEquals("$look: the panel dialogs use the button color of the settings dialog", EditorDebugDialogColors.button(), color)
        onMain { buttonOf(root, "md_buttonDefaultPositive")!!.performClick() }
        waitUntil("the settings dialog closes") { onMain { !root.isShown } }
        return color
    }

    private fun setEditorTheme(type: EditorEngineType, dark: Boolean) {
        val name = if (type == EditorEngineType.ACE) AceEditorThemes.getDefault(dark).name else if (dark) "Dark (Visual Studio)" else "Quiet Light"
        Pref.get().edit()
            .putString(context.getString(R.string.key_editor_theme), name)
            .putString(context.getString(R.string.key_editor_theme_light), name)
            .putString(context.getString(R.string.key_editor_theme_dark), name)
            .commit()
    }

    // endregion

    // region Helpers. zh-CN: 辅助.

    private fun assumeAce() {
        val installed = runCatching { context.packageManager.getPackageInfo(EditorPluginContract.DEFAULT_PACKAGE_NAME, 0) }.isSuccess
        assumeTrue("the Ace Editor plugin is not installed", installed)
        onMain {
            PluginEnableStore.setEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, true)
            AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PLUGIN_STATE_CHANGED)
        }
        instrumentation.waitForIdleSync()
    }

    private fun writeScript(text: String) {
        script.writeText(text)
        sources += sourceOf(script)
    }

    private fun sourceOf(file: File) = DebugSourceNames.normalize(file.path)

    private fun launchEditor(type: EditorEngineType, file: File = script, unsaved: Boolean = false): EditorView {
        if (type == EditorEngineType.ACE) {
            onMain { EditorEnginePreferences.selectByUser(context, EditorEngineType.ACE) }
        } else {
            EditorEnginePreferences.set(type)
        }
        val intent = Intent(context, EditActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EditorView.EXTRA_PATH, file.absolutePath)
            .putExtra(EditorView.EXTRA_NAME, file.nameWithoutExtension)
        if (unsaved) intent.putExtra(EditorView.EXTRA_UNSAVED, true).putExtra(EditorView.EXTRA_CONTENT, "")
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
        val expected = if (unsaved) "" else file.readText()
        waitUntil("the $type editor is ready", 30_000) {
            onMain {
                editorView.editor.engineType == type &&
                    editorView.editor.isReady &&
                    !editorView.editor.isLoadingText &&
                    editorView.editor.textSnapshot == expected &&
                    toolbar() is NormalToolbarFragment
            }
        }
        // Lets the first frames settle (the Ace page lays out its gutter after the text arrives). zh-CN: 等首帧稳定.
        SystemClock.sleep(1_000L)
        instrumentation.waitForIdleSync()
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
        waitUntil("debugging stops at line $line", 30_000, detail = { onMain { "line=${debuggingLine(editorView)} toolbar=${toolbar()?.javaClass?.simpleName}" } }) {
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
                    !editorView.isScriptRunning()
            }
        }
    }

    private fun awaitWatch(controller: EditorDebugPanelController, name: String, value: String) {
        waitUntil("the watch $name is $value", 10_000) {
            onMain { controller.watchesAdapter.rows.any { it.name == name && it.value == value } }
        }
    }

    private fun awaitRow(adapter: DebugTreeAdapter, name: String) {
        waitUntil("the row $name shows", 10_000) { onMain { adapter.rows.any { it.name == name } } }
    }

    private fun clickRow(view: RecyclerView, adapter: DebugTreeAdapter, predicate: (DebugTreeNode) -> Boolean) {
        val index = onMain { adapter.rows.indexOfFirst(predicate) }
        assertTrue(index >= 0)
        val holder = AtomicReference<RecyclerView.ViewHolder>()
        waitUntil("row $index is laid out") {
            onMain {
                view.scrollToPosition(index)
                view.findViewHolderForAdapterPosition(index)?.also(holder::set) != null
            }
        }
        onMain { holder.get().itemView.performClick() }
    }

    private fun dialogRoot(predicate: (View) -> Boolean): View {
        val found = AtomicReference<View>()
        waitUntil("the dialog shows") {
            onMain {
                android.view.inspector.WindowInspector.getGlobalWindowViews()
                    .lastOrNull { root -> root.isShown && root !== activity?.window?.decorView && predicate(root) }
                    ?.also(found::set) != null
            }
        }
        return found.get()
    }

    private fun clickDialogText(text: String) {
        val root = dialogRoot { root -> descendants(root).any { it is TextView && it.text?.toString().equals(text, ignoreCase = true) } }
        onMain {
            var view: View? = descendants(root).first { it is TextView && it.text?.toString().equals(text, ignoreCase = true) }
            while (view != null && !view.isClickable) view = view.parent as? View
            assertNotNull("nothing clickable holds \"$text\"", view)
            view!!.performClick()
        }
    }

    private fun buttonOf(root: View, entryName: String): TextView? =
        descendants(root).firstOrNull { it.id != View.NO_ID && entryNameOf(it) == entryName && it.isShown } as? TextView

    private fun entryNameOf(view: View): String? = runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull()

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
        }
    }

    private fun record(line: String) = android.util.Log.i(TAG, "E4 $line")

    private fun shotPrefix(): String? = InstrumentationRegistry.getArguments().getString("p8Shots")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }

    private fun shot(name: String) {
        val prefix = shotPrefix() ?: return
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
        const val TAG = "EditorE4FixesDeviceTest"

        // The locals obj and k show expanded at line 4. zh-CN: 第 4 行处局部变量 obj 与 k 展开显示.
        val LOOK_SCRIPT = """
            function work() {
                var obj = { n: 1 };
                var k = 3;
                k = k + obj.n;
                return k;
            }
            work();
        """.trimIndent() + "\n"
    }

}
