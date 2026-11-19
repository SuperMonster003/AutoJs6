package org.autojs.autojs.ui.edit.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/**
 * The gutter follows the breakpoint store (3-Probe Debugger ROADMAP P8.4): it shows the enabled breakpoints of the source on
 * screen, takes a tap on a line number as an edit, and does not take the echoes of its own marks (Ace tells them
 * asynchronously) for taps.
 * zh-CN: 行号栏跟随断点存储 (3-Probe Debugger ROADMAP P8.4): 显示屏幕上那个源已启用的断点, 把点按行号当作编辑, 而不把自己放置标记的回声 (Ace 异步告知) 当作点按.
 */
class EditorBreakpointGutterTest {

    private val store = EditorBreakpointStore(null, Executor { it.run() }) {}
    private val marks = HashSet<Int>()
    private val set = ArrayList<Pair<Int, Boolean>>()
    private val scheduled = ArrayList<() -> Unit>()
    private var ready = true
    private var now = 0L

    private val gutter = EditorBreakpointGutter(
        store = store,
        marks = { marks.toSet() },
        setMark = { line, enabled ->
            set += line to enabled
            if (enabled) marks += line else marks -= line
        },
        lines = { 100 },
        ready = { ready },
        schedule = { _, task -> scheduled += task },
        clock = { now },
    ).also { store.addListener(it) }

    // The engine tells the change asynchronously, as Ace does. zh-CN: 引擎异步告知变化, 与 Ace 相同.
    private fun echo() {
        val pending = set.toList()
        set.clear()
        pending.forEach { (line, enabled) -> gutter.onBreakpointChange(line, enabled) }
    }

    @Test
    fun showsTheEnabledBreakpointsOfTheSourceOnScreen() {
        store.put("/a.js", EditorBreakpointSpec(2))
        store.put("/a.js", EditorBreakpointSpec(5, enabled = false))
        store.put("/b.js", EditorBreakpointSpec(9))
        gutter.source = "/a.js"
        assertEquals(setOf(1), marks)
        echo()
        // The echo is not an edit. zh-CN: 回声不是编辑.
        assertEquals(listOf(2, 5), store.breakpoints("/a.js").map { it.line })

        // Another file of a frame. zh-CN: 帧所在的另一个文件.
        gutter.source = "/b.js"
        assertEquals(setOf(8), marks)
        echo()
        assertEquals(listOf(9), store.breakpoints("/b.js").map { it.line })
        assertEquals(listOf(2, 5), store.breakpoints("/a.js").map { it.line })
    }

    @Test
    fun tapsAreEdits() {
        gutter.source = "/a.js"
        // A tap adds a mark in the engine, which tells the gutter. zh-CN: 点按在引擎中添加标记, 引擎告知行号栏.
        marks += 3
        gutter.onBreakpointChange(3, true)
        assertEquals(EditorBreakpointSpec(4), store.breakpoint("/a.js", 4))
        marks -= 3
        gutter.onBreakpointChange(3, false)
        assertTrue(store.breakpoints("/a.js").isEmpty())
        // "Remove all breakpoints" of the editor. zh-CN: 编辑器的 "删除所有断点".
        store.put("/a.js", EditorBreakpointSpec(1))
        store.put("/a.js", EditorBreakpointSpec(7, enabled = false))
        echo()
        marks.clear()
        gutter.onAllBreakpointRemoved(1)
        assertTrue(store.breakpoints("/a.js").isEmpty())
    }

    @Test
    fun disablingInTheListTakesTheMarkOff() {
        gutter.source = "/a.js"
        store.put("/a.js", EditorBreakpointSpec(6, condition = "x"))
        assertEquals(setOf(5), marks)
        echo()
        store.setEnabled("/a.js", 6, false)
        assertTrue(marks.isEmpty())
        echo()
        // The echo of the removed mark keeps the disabled breakpoint. zh-CN: 撤下标记的回声保留停用的断点.
        assertEquals(EditorBreakpointSpec(6, enabled = false, condition = "x"), store.breakpoint("/a.js", 6))
    }

    @Test
    fun oldEchoesExpire() {
        gutter.source = "/a.js"
        store.put("/a.js", EditorBreakpointSpec(2))
        val pending = set.toList()
        set.clear()
        now += EditorBreakpointGutter.EXPECTED_FOR_MS + 1
        // A change told after the window counts as the user's. zh-CN: 超过时限才告知的变化算作用户操作.
        pending.forEach { (line, enabled) -> gutter.onBreakpointChange(line, enabled) }
        marks -= 1
        gutter.onBreakpointChange(1, false)
        assertTrue(store.breakpoints("/a.js").isEmpty())
    }

    @Test
    fun waitsForTheEditor() {
        store.put("/a.js", EditorBreakpointSpec(4))
        ready = false
        gutter.source = "/a.js"
        assertTrue(marks.isEmpty())
        assertEquals(1, scheduled.size)
        ready = true
        scheduled.removeAt(0)()
        assertEquals(setOf(3), marks)
        // At most MAX_RETRIES tries while the editor never gets ready. zh-CN: 编辑器始终未就绪时最多重试 MAX_RETRIES 次.
        ready = false
        gutter.source = "/b.js"
        var tries = 0
        while (scheduled.isNotEmpty()) {
            scheduled.removeAt(0)()
            tries++
        }
        assertEquals(EditorBreakpointGutter.MAX_RETRIES, tries)
    }

    // A page like the one of the Ace editor plugin (T295): a row asked for past the end is its last row, its marks do not move
    // with their lines, and it tells each change later, with its marks at that time.
    // zh-CN: 与 Ace 编辑器插件相同的页面 (T295): 要求的行超出末尾时按最后一行处理, 标记不随行移动, 每次变化稍后告知, 并附上当时的标记.
    private class AceLikePage(var lineCount: Int, rows: Set<Int>) {
        val rows = HashSet(rows)
        var known: Set<Int> = rows.toSet()
        private val calls = ArrayList<Pair<Int, Boolean>>()
        private val told = ArrayList<Triple<Int, Boolean, Set<Int>>>()

        fun set(line: Int, enabled: Boolean) {
            calls += line to enabled
        }

        // Runs what was asked for and tells the gutter, until nothing is left; the number of rounds. zh-CN: 执行请求并告知行号栏, 直到没有剩余; 返回轮数.
        fun settle(gutter: EditorBreakpointGutter): Int {
            var rounds = 0
            while (calls.isNotEmpty()) {
                assertTrue("the gutter and the page keep changing each other", ++rounds <= 10)
                calls.toList().also { calls.clear() }.forEach { (line, enabled) ->
                    val row = line.coerceIn(0, lineCount - 1)
                    if (if (enabled) rows.add(row) else rows.remove(row)) told += Triple(row, enabled, rows.toSet())
                }
                told.toList().also { told.clear() }.forEach { (row, enabled, now) ->
                    known = now
                    gutter.onBreakpointChange(row, enabled)
                }
            }
            return rounds
        }
    }

    @Test
    fun linesPastTheEndAreLeftAlone() {
        // The file got shorter: line 9 of the store and row 9 of the page are past the end of six lines.
        // zh-CN: 文件变短: 存储中的第 9 行与页面中的第 9 行 (从 0 开始) 都超出了 6 行的末尾.
        val page = AceLikePage(lineCount = 6, rows = setOf(5, 9))
        val gutter = EditorBreakpointGutter(
            store = store,
            marks = { page.known },
            setMark = page::set,
            lines = { page.lineCount },
            ready = { true },
            schedule = { _, task -> scheduled += task },
            clock = { now },
        ).also { store.addListener(it) }
        store.put("/a.js", EditorBreakpointSpec(6))
        store.put("/a.js", EditorBreakpointSpec(9))
        gutter.source = "/a.js"
        page.settle(gutter)
        assertEquals(listOf(6, 9), store.breakpoints("/a.js").map { it.line })
        assertEquals(setOf(5, 9), page.rows)

        // The breakpoint of the last line taken away and put back by a tap. zh-CN: 点按撤下并放回最后一行的断点.
        page.set(5, false)
        page.settle(gutter)
        assertEquals(listOf(9), store.breakpoints("/a.js").map { it.line })
        page.set(5, true)
        page.settle(gutter)
        assertEquals(listOf(6, 9), store.breakpoints("/a.js").map { it.line })
        assertEquals(setOf(5, 9), page.rows)

        // The document gets longer: the mark left on row 9 goes, the breakpoint of line 9 shows.
        // zh-CN: 文档变长: 留在第 9 行 (从 0 开始) 的标记撤下, 第 9 行的断点显示出来.
        page.lineCount = 12
        gutter.onTextChanged()
        page.settle(gutter)
        assertEquals(setOf(5, 8), page.rows)
        assertEquals(listOf(6, 9), store.breakpoints("/a.js").map { it.line })
        // The same number of lines again asks for nothing. zh-CN: 行数不变时不再发出请求.
        gutter.onTextChanged()
        assertEquals(0, page.settle(gutter))
    }

    @Test
    fun marksAskedForAndNotToldYetCountAsDone() {
        // An undo near the end changes the store twice before the page tells anything (T297).
        // zh-CN: 末尾附近的撤销在页面告知之前让存储变化两次 (T297).
        val page = AceLikePage(lineCount = 7, rows = setOf(5, 6))
        val gutter = EditorBreakpointGutter(
            store = store,
            marks = { page.known },
            setMark = page::set,
            lines = { page.lineCount },
            ready = { true },
            schedule = { _, task -> scheduled += task },
            clock = { now },
        ).also { store.addListener(it) }
        store.put("/a.js", EditorBreakpointSpec(6))
        store.put("/a.js", EditorBreakpointSpec(7))
        gutter.source = "/a.js"
        assertEquals(0, page.settle(gutter))
        store.remove("/a.js", 6)
        store.put("/a.js", EditorBreakpointSpec(6, condition = "x"))
        page.settle(gutter)
        assertEquals(setOf(5, 6), page.rows)
        assertEquals(listOf(6, 7), store.breakpoints("/a.js").map { it.line })
    }

    @Test
    fun theTextToldDecidesWhereTheEndIs() {
        // The line count of the engine still describes the text before the undo (T297). zh-CN: 引擎的行数仍是撤销前文本的行数 (T297).
        var engineLines = 5
        val gutter = EditorBreakpointGutter(
            store = store,
            marks = { marks.toSet() },
            setMark = { line, enabled -> if (enabled) marks += line else marks -= line },
            lines = { engineLines },
            ready = { true },
            schedule = { _, task -> scheduled += task },
            clock = { now },
        ).also { store.addListener(it) }
        gutter.source = "/a.js"
        gutter.text = (1..6).joinToString("\n") { "v$it();" }
        store.put("/a.js", EditorBreakpointSpec(6))
        assertEquals(setOf(5), marks)
        // Five lines told, the mark of line 6 is past the end and stays. zh-CN: 告知五行时, 第 6 行的标记超出末尾, 保持不动.
        gutter.text = (1..5).joinToString("\n") { "v$it();" }
        store.put("/a.js", EditorBreakpointSpec(2))
        assertEquals(setOf(1, 5), marks)
        // Without a text the gutter asks the engine. zh-CN: 没有文本时行号栏询问引擎.
        gutter.text = null
        engineLines = 7
        store.put("/a.js", EditorBreakpointSpec(7))
        assertEquals(setOf(1, 5, 6), marks)
        assertEquals(7, EditorBreakpointGutter.countLines("a\nb\n\nc\n\n\n"))
    }

}
