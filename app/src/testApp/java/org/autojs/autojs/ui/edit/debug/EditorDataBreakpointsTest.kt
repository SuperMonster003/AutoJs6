package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.core.debug.DataAccessType
import org.autojs.autojs.core.debug.DataBreakpointHit
import org.autojs.autojs.core.debug.DataBreakpointInfo
import org.autojs.autojs.core.debug.DataBreakpointProblem
import org.autojs.autojs.core.debug.DataBreakpointRequest
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The data breakpoints of the debug panel (3-Probe Debugger ROADMAP P10.2e): the table of the session (adding, the limit,
 * enabling, what is sent and which answer is taken, the changes the debugger tells, the hits of a stop) and their texts
 * (the problems of the breakpoint page and the reason of the summary row).
 * zh-CN: 调试面板的数据断点 (3-Probe Debugger ROADMAP P10.2e): 会话中的表 (添加, 上限, 启用, 下发什么, 采用哪一次答复, 调试器告知的变化, 停顿命中的条目)
 * 及其文案 (断点页的问题与摘要行的原因).
 */
class EditorDataBreakpointsTest {

    private fun spec(n: Int, vararg flags: String) = EditorDataBreakpointSpec(
        dataId = "1/data-$n",
        description = "obj.p$n",
        enabled = "off" !in flags,
        condition = if ("cond" in flags) " \$newValue > $n " else null,
        hitCondition = if ("hit" in flags) ">= 2" else null,
    )

    private fun info(id: Int, n: Int, problem: DataBreakpointProblem? = null, detail: String? = null) =
        DataBreakpointInfo(id, "1/data-$n", "obj.p$n", problem == null, problem, detail)

    @Test
    fun addingKeepsTheOrderAndAnEditKeepsThePlace() {
        val table = EditorDataBreakpoints()
        assertTrue(table.isEmpty)
        assertTrue(table.put(spec(1)))
        assertTrue(table.put(spec(2, "cond")))
        assertTrue(table.put(spec(3, "hit")))
        assertEquals(listOf("1/data-1", "1/data-2", "1/data-3"), table.list.map { it.spec.dataId })
        // Blank texts are dropped, the condition is trimmed. zh-CN: 空白文本去掉, 条件去除首尾空白.
        assertEquals("\$newValue > 2", table.find("1/data-2")!!.spec.condition)
        assertTrue(table.put(spec(1).copy(condition = "  ", hitCondition = "")))
        assertNull(table.find("1/data-1")!!.spec.condition)
        // An edit of the first keeps it first. zh-CN: 编辑第一个后仍排在第一.
        assertTrue(table.put(spec(1, "cond")))
        assertEquals(listOf("1/data-1", "1/data-2", "1/data-3"), table.list.map { it.spec.dataId })
        assertTrue(table.find("1/data-1")!!.spec.isConditional)
        assertTrue(table.remove("1/data-2"))
        assertFalse(table.remove("1/data-2"))
        assertEquals(listOf("1/data-1", "1/data-3"), table.list.map { it.spec.dataId })
    }

    @Test
    fun theLimitIsThatOfTheCore() {
        assertEquals(32, EditorDataBreakpoints.MAX)
        val table = EditorDataBreakpoints()
        repeat(EditorDataBreakpoints.MAX) { assertTrue(table.put(spec(it))) }
        assertTrue(table.isFull)
        assertFalse(table.put(spec(99)))
        // A disabled one counts too, and an existing one can still be edited. zh-CN: 停用的也计数, 已有的仍可编辑.
        assertTrue(table.setEnabled("1/data-0", false))
        assertFalse(table.put(spec(99)))
        assertTrue(table.put(spec(5, "cond")))
        assertTrue(table.remove("1/data-5"))
        assertTrue(table.put(spec(99)))
    }

    @Test
    fun theEnabledOnesAreSentInOrderAsWrites() {
        val table = EditorDataBreakpoints()
        table.put(spec(1))
        table.put(spec(2, "off"))
        table.put(spec(3, "cond", "hit"))
        val (_, requests) = table.snapshot()
        assertEquals(
            listOf(
                DataBreakpointRequest("1/data-1", DataAccessType.WRITE, null, null),
                DataBreakpointRequest("1/data-3", DataAccessType.WRITE, "\$newValue > 3", ">= 2"),
            ),
            requests,
        )
    }

    @Test
    fun onlyTheAnswerOfTheLatestTableIsTaken() {
        val table = EditorDataBreakpoints()
        table.put(spec(1))
        table.put(spec(2))
        val (first, _) = table.snapshot()
        table.setEnabled("1/data-1", false)
        val (second, requests) = table.snapshot()
        assertEquals(1, requests.size)
        // The answer of the first table comes late: dropped. zh-CN: 第一张表的答复迟到: 丢弃.
        assertFalse(table.applied(first, listOf(info(7, 1), info(8, 2))))
        assertNull(table.find("1/data-2")!!.info)
        assertTrue(table.applied(second, listOf(info(9, 2))))
        assertNull(table.find("1/data-1")!!.info)
        assertEquals(9, table.find("1/data-2")!!.info!!.id)
        // Enabling unchanged sends nothing new. zh-CN: 状态不变的启用不产生新表.
        assertTrue(table.setEnabled("1/data-2", true))
        assertEquals(second, table.snapshot().first)
        // An edit drops the old state: the core makes a new breakpoint. zh-CN: 编辑后丢弃旧状态: 调试核心会新建断点.
        table.put(spec(2, "cond"))
        assertNull(table.find("1/data-2")!!.info)
    }

    @Test
    fun theDebuggerTellsWhatBecameOfThem() {
        val table = EditorDataBreakpoints()
        table.put(spec(1))
        table.put(spec(2))
        table.put(spec(3))
        val (version, _) = table.snapshot()
        table.applied(version, listOf(info(4, 1), info(5, 2, DataBreakpointProblem.NOT_STOPPED), info(6, 3)))
        // An array element waits for a stop: the table is sent again then. zh-CN: 数组元素等待停下: 届时重新下发.
        assertTrue(table.waitsForStop)
        assertTrue(table.changed(info(6, 3, DataBreakpointProblem.GONE)))
        assertEquals(DataBreakpointProblem.GONE, table.find("1/data-3")!!.info!!.problem)
        assertFalse(table.changed(info(77, 3, DataBreakpointProblem.GONE)))
        assertEquals(listOf("1/data-1"), table.hitBy(listOf(4, 99)).map { it.spec.dataId })
        assertEquals(emptyList<String>(), table.hitBy(listOf(5)).filter { it.info?.problem == null }.map { it.spec.dataId })
        table.applied(table.snapshot().first, listOf(info(4, 1), info(10, 2), info(11, 3, DataBreakpointProblem.GONE)))
        assertFalse(table.waitsForStop)
    }

    // The resource id with its arguments, as Context.getString would get them. zh-CN: 资源 id 与参数, 与 Context.getString 收到的相同.
    private val text: (Int, Array<out Any>) -> String = { id, args -> "$id" + args.joinToString("") { "|$it" } }

    @Test
    fun everyProblemHasAText() {
        DataBreakpointProblem.entries.forEach { problem ->
            val shown = EditorDataBreakpointTexts.problem(info(1, 1, problem, "bad"), text)
            assertTrue("$problem", shown != null && shown.first.isNotEmpty())
        }
        assertNull(EditorDataBreakpointTexts.problem(info(1, 1), text))
        // Waiting for a stop is no error; a gone one is. zh-CN: 等待停下不是错误; 失效是错误.
        assertEquals(false, EditorDataBreakpointTexts.problem(info(1, 1, DataBreakpointProblem.NOT_STOPPED), text)!!.second)
        assertEquals("${R.string.text_editor_data_breakpoint_gone}" to true, EditorDataBreakpointTexts.problem(info(1, 1, DataBreakpointProblem.GONE), text))
        assertEquals("${R.string.text_editor_breakpoint_invalid_condition}|bad", EditorDataBreakpointTexts.problem(info(1, 1, DataBreakpointProblem.INVALID_CONDITION, "bad"), text)!!.first)
        assertEquals("${R.string.text_editor_data_breakpoint_over_limit}|32", EditorDataBreakpointTexts.problem(info(1, 1, DataBreakpointProblem.LIMIT), text)!!.first)
        assertEquals(R.string.text_editor_data_breakpoint_problem_accessor, EditorDataBreakpointTexts.unwatchable(DataBreakpointProblem.ACCESSOR))
        assertEquals(R.string.text_editor_data_breakpoint_problem_built_in, EditorDataBreakpointTexts.unwatchable(DataBreakpointProblem.BUILT_IN))
        assertEquals(R.string.text_editor_data_breakpoint_problem_read_only, EditorDataBreakpointTexts.unwatchable(DataBreakpointProblem.READ_ONLY))
        assertEquals(R.string.text_editor_data_breakpoint_problem_not_supported, EditorDataBreakpointTexts.unwatchable(DataBreakpointProblem.NOT_SUPPORTED))
        assertEquals(R.string.text_editor_data_breakpoint_problem_not_found, EditorDataBreakpointTexts.unwatchable(null))
    }

    @Test
    fun theReasonOfAStopNamesTheChangeAndTheWrite() {
        val main = "/storage/emulated/0/Scripts/main.js"
        val changed = R.string.text_editor_debug_data_changed
        val at = R.string.text_editor_debug_data_written_at
        val inFile = R.string.text_editor_debug_data_written_in
        val writes = R.string.text_editor_debug_data_writes
        assertEquals(
            "$changed|obj.n|5 ($at|12)",
            EditorDataBreakpointTexts.reason(DataBreakpointHit(listOf(3), "obj.n", "5", main, 12, 1), main, text),
        )
        assertEquals(
            "$changed|list[2]|'x' ($inFile|lib.js|4, $writes|3)",
            EditorDataBreakpointTexts.reason(DataBreakpointHit(listOf(3), "list[2]", "'x'", "/sdcard/lib.js", 4, 3), main, text),
        )
        assertEquals("$changed|total|1", EditorDataBreakpointTexts.reason(DataBreakpointHit(listOf(3), "total", "1", null, -1, 1), main, text))
        // A long value shows on one line, cut. zh-CN: 过长的值单行显示并截断.
        val long = EditorDataBreakpointTexts.shortValue("{a: 1,\n  b: '" + "x".repeat(80) + "'}")
        assertEquals(EditorDataBreakpointTexts.MAX_VALUE_LENGTH, long.length)
        assertTrue(long.startsWith("{a: 1, b: 'x") && long.endsWith("..."))
        assertEquals("[1, 2]", EditorDataBreakpointTexts.shortValue("[1, 2]"))
    }

}
