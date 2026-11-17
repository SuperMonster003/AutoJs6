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

}
