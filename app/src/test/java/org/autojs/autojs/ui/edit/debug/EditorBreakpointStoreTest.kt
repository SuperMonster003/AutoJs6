package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.core.debug.BreakpointRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executor

/**
 * The breakpoints and watches of the editor kept with their files (3-Probe Debugger ROADMAP P8.4, P8.2): editing, the
 * gutter rules, and what comes back when the file is opened again (a new store reading the same file).
 * zh-CN: 编辑器随文件保存的断点与监视 (3-Probe Debugger ROADMAP P8.4, P8.2): 编辑, 行号栏规则, 以及重新打开文件后恢复的内容 (新的存储读取同一文件).
 */
class EditorBreakpointStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val direct = Executor { it.run() }
    private val source = "/storage/emulated/0/脚本/demo.js"

    private val warnings = ArrayList<String>()

    private fun store(file: File? = File(folder.root, "editor-debug/state.json")) = EditorBreakpointStore(file, direct) { warnings += it }

    @Test
    fun editingABreakpoint() {
        val store = store()
        val changes = ArrayList<String>()
        store.addListener { changes += it }
        store.put(source, EditorBreakpointSpec(3))
        store.put(source, EditorBreakpointSpec(9, condition = "  i > 2 ", hitCondition = " ", logMessage = ""))
        assertEquals(listOf(3, 9), store.breakpoints(source).map { it.line })
        // Blank texts are dropped, the condition is trimmed. zh-CN: 空白文本去掉, 条件去除首尾空白.
        assertEquals(EditorBreakpointSpec(9, condition = "i > 2"), store.breakpoint(source, 9))
        assertEquals(BreakpointRequest(9, "i > 2", null, null), store.breakpoint(source, 9)!!.toRequest())
        assertTrue(store.breakpoint(source, 9)!!.isConditional)

        // The dialog moves a breakpoint to another line and turns it into a log point.
        // zh-CN: 对话框把断点移到另一行并改为日志点.
        store.replace(source, 9, EditorBreakpointSpec(12, logMessage = "i = {i}"))
        assertNull(store.breakpoint(source, 9))
        assertTrue(store.breakpoint(source, 12)!!.isLogpoint)

        store.setEnabled(source, 3, false)
        assertEquals(setOf(12), store.gutterLines(source))
        assertFalse(store.breakpoint(source, 3)!!.enabled)

        // Putting the same breakpoint again tells no one. zh-CN: 再次放入相同的断点不发出通知.
        val count = changes.size
        store.put(source, EditorBreakpointSpec(12, logMessage = "i = {i}"))
        assertEquals(count, changes.size)

        store.remove(source, 3)
        assertEquals(listOf(12), store.breakpoints(source).map { it.line })
        store.clear(source)
        assertTrue(store.breakpoints(source).isEmpty())
        assertTrue(changes.all { it == source })
    }

    @Test
    fun breakpointsComeBackWhenTheFileIsOpenedAgain() {
        val file = File(folder.root, "editor-debug/state.json")
        store(file).apply {
            put(source, EditorBreakpointSpec(2))
            put(source, EditorBreakpointSpec(5, enabled = false, condition = "x == 1"))
            put(source, EditorBreakpointSpec(7, hitCondition = ">= 3", logMessage = "hit {n}"))
            setWatches(source, listOf("x", "list.length"))
        }
        assertTrue(file.isFile)
        assertFalse(File(file.parentFile, "state.json.tmp").exists())

        val reopened = store(file)
        assertEquals(
            listOf(
                EditorBreakpointSpec(2),
                EditorBreakpointSpec(5, enabled = false, condition = "x == 1"),
                EditorBreakpointSpec(7, hitCondition = ">= 3", logMessage = "hit {n}"),
            ),
            reopened.breakpoints(source),
        )
        assertEquals(listOf("x", "list.length"), reopened.watches(source))
        assertEquals(listOf(source), reopened.sources())
    }

    @Test
    fun onlyFilesOnTheDeviceAreWritten() {
        val file = File(folder.root, "state.json")
        val store = store(file)
        store.put("eval#3", EditorBreakpointSpec(1))
        store.put("assets/modules/x.js", EditorBreakpointSpec(1))
        assertFalse(file.exists())
        assertEquals(listOf(1), store.breakpoints("eval#3").map { it.line })
        store.put(source, EditorBreakpointSpec(4))
        val reopened = store(file)
        assertEquals(listOf(source), reopened.sources())
        assertTrue(EditorBreakpointStore.isPersistent(source))
        assertFalse(EditorBreakpointStore.isPersistent("eval#3"))
        assertFalse(EditorBreakpointStore.isPersistent("assets/modules/x.js"))
        // A store without a file works in memory. zh-CN: 没有文件的存储只在内存中工作.
        val memory = store(null)
        memory.put(source, EditorBreakpointSpec(1))
        assertEquals(setOf(1), memory.gutterLines(source))
    }

    @Test
    fun sourcesListTheStartedSourceFirst() {
        val store = store()
        store.put("/sdcard/b.js", EditorBreakpointSpec(1))
        store.put("/sdcard/a.js", EditorBreakpointSpec(1))
        store.setWatches("/sdcard/w.js", listOf("x"))
        assertEquals(listOf("/sdcard/a.js", "/sdcard/b.js"), store.sources())
        assertEquals(listOf("/sdcard/b.js", "/sdcard/a.js"), store.sources("/sdcard/b.js"))
        assertEquals(listOf("/sdcard/a.js", "/sdcard/b.js"), store.sources("/sdcard/none.js"))
    }

    @Test
    fun gutterRules() {
        val store = store()
        // A mark on a line without a breakpoint adds one. zh-CN: 无断点的行出现标记: 新增断点.
        store.onGutterAdded(source, 4)
        assertEquals(EditorBreakpointSpec(4), store.breakpoint(source, 4))
        // A mark on a disabled breakpoint enables it and keeps its condition. zh-CN: 停用断点出现标记: 启用, 保留条件.
        store.put(source, EditorBreakpointSpec(6, enabled = false, condition = "ok"))
        store.onGutterAdded(source, 6)
        assertEquals(EditorBreakpointSpec(6, condition = "ok"), store.breakpoint(source, 6))
        // The mark of an enabled breakpoint goes: removed. zh-CN: 已启用断点的标记消失: 移除.
        store.onGutterRemoved(source, 6)
        assertNull(store.breakpoint(source, 6))
        // A disabled breakpoint has no mark; a removal there changes nothing. zh-CN: 停用断点没有标记; 在该行的移除不改变任何内容.
        store.put(source, EditorBreakpointSpec(8, enabled = false))
        store.onGutterRemoved(source, 8)
        assertEquals(EditorBreakpointSpec(8, enabled = false), store.breakpoint(source, 8))
        store.onGutterRemoved(source, 99)
        assertEquals(listOf(4, 8), store.breakpoints(source).map { it.line })
    }

    @Test
    fun encodingKeepsTheMostRecentFiles() {
        val files = (1..EditorBreakpointStore.MAX_FILES + 5).associate { i ->
            "/sdcard/f$i.js" to EditorBreakpointStore.FileState(listOf(EditorBreakpointSpec(i)), emptyList(), i.toLong())
        } + ("/sdcard/empty.js" to EditorBreakpointStore.FileState(emptyList(), emptyList(), 10_000L))
        val decoded = EditorBreakpointStore.decode(EditorBreakpointStore.encode(files))
        assertEquals(EditorBreakpointStore.MAX_FILES, decoded.size)
        assertFalse("/sdcard/f5.js" in decoded)
        assertTrue("/sdcard/f6.js" in decoded)
        assertFalse("/sdcard/empty.js" in decoded)
        assertEquals(EditorBreakpointStore.FileState(listOf(EditorBreakpointSpec(6)), emptyList(), 6L), decoded["/sdcard/f6.js"])
    }

    @Test
    fun decodingSkipsWhatItCannotRead() {
        val text = """
            {"version":1,"files":{
              "/sdcard/a.js":{"breakpoints":[{"line":0},{"line":2},{"line":2,"condition":"dup"},"x",{"line":5,"condition":"  "}],
                              "watches":["", "y"], "usedAt": 7},
              "/sdcard/b.js": 3
            }}
        """.trimIndent()
        val decoded = EditorBreakpointStore.decode(text)
        assertEquals(setOf("/sdcard/a.js"), decoded.keys)
        assertEquals(listOf(EditorBreakpointSpec(2), EditorBreakpointSpec(5)), decoded.getValue("/sdcard/a.js").breakpoints)
        assertEquals(listOf("y"), decoded.getValue("/sdcard/a.js").watches)
        assertTrue(EditorBreakpointStore.decode("{}").isEmpty())
    }

    @Test
    fun aDamagedFileStartsEmpty() {
        val file = File(folder.root, "state.json").apply { writeText("{not json") }
        val store = store(file)
        assertTrue(store.sources().isEmpty())
        assertEquals(listOf("decode: JSONException"), warnings)
        store.put(source, EditorBreakpointSpec(1))
        assertEquals(listOf(source), store(file).sources())
    }

}
