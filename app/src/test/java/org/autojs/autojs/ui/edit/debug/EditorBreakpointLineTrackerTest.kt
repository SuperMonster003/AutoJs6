package org.autojs.autojs.ui.edit.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executor

/**
 * Breakpoints move with their lines (3-Probe Debugger ROADMAP P8.5, E4, T284 - T286): the line map of an edit, the store
 * moving its breakpoints (with their properties), the tracker of the document (baseline, reload, leaving without saving, a
 * document without a source), the lines of a debug run while the document is edited, and the breakpoints an undo brings back
 * (Q222 B, T292).
 * zh-CN: 断点随所在行移动 (3-Probe Debugger ROADMAP P8.5, E4, T284 - T286): 编辑的行映射, 存储移动断点 (连同属性), 文档的跟踪器 (基线, 重新加载,
 * 不保存而离开, 没有源的文档), 文档被编辑时调试运行的行对应, 以及撤销带回的断点 (Q222 B, T292).
 */
class EditorBreakpointLineTrackerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val direct = Executor { it.run() }
    private val source = "/storage/emulated/0/Scripts/e4.js"

    private fun lines(count: Int) = (1..count).joinToString("\n") { "line$it();" }

    private fun EditorLineMap.all(count: Int) = (0 until count).map(::map)

    private fun insertBefore(text: String, line: Int, inserted: String): String {
        val list = text.split("\n").toMutableList()
        list.add(line - 1, inserted)
        return list.joinToString("\n")
    }

    private fun removeLine(text: String, line: Int): String {
        val list = text.split("\n").toMutableList()
        list.removeAt(line - 1)
        return list.joinToString("\n")
    }

    @Test
    fun aLineInsertedBeforeMovesTheLinesAfterIt() {
        val old = lines(20)
        val map = EditorLineDiff.between(old, insertBefore(old, 6, "added();"))
        // 0-based: line 6 (index 5) and later move down one. zh-CN: 从 0 开始: 第 6 行 (下标 5) 及之后下移一行.
        assertEquals(listOf(0, 1, 2, 3, 4, 6, 7), map.all(7))
        assertEquals(listOf(10, 11, 12), listOf(9, 10, 11).map(map::map))
        assertEquals(1, map.delta)
        assertFalse(map.isIdentity)
    }

    @Test
    fun anEmptyLineAndAnEnterAtTheStartOfALine() {
        val old = "a();\n  b();\nc();"
        // Enter at the very start of line 2 (an empty line comes before it). zh-CN: 在第 2 行行首回车 (前面多出一个空行).
        assertEquals(listOf(0, 2, 3), EditorLineDiff.between(old, "a();\n\n  b();\nc();").all(3))
        // Enter before the first character with auto indent. zh-CN: 带自动缩进在第一个字符前回车.
        assertEquals(listOf(0, 2, 3), EditorLineDiff.between(old, "a();\n  \n  b();\nc();").all(3))
        // Enter at the end of line 2: the line stays. zh-CN: 在第 2 行行尾回车: 该行不动.
        assertEquals(listOf(0, 1, 3), EditorLineDiff.between(old, "a();\n  b();\n  \nc();").all(3))
    }

    @Test
    fun splittingAndJoiningKeepTheHeadOfTheStatement() {
        val old = "a();\nfoo(); bar();\nc();"
        // Enter in the middle: the first part keeps the breakpoint. zh-CN: 在中间回车: 前半段保留断点.
        assertEquals(listOf(0, 1, 3), EditorLineDiff.between(old, "a();\nfoo();\n bar();\nc();").all(3))
        // A backspace at the start of line 3 joins it to line 2: both go to line 2. zh-CN: 在第 3 行行首退格并入第 2 行: 两行都去第 2 行.
        val joined = EditorLineDiff.between("a();\nb();\nc();\nd();", "a();\nb();c();\nd();")
        assertEquals(listOf(0, 1, 1, 2), joined.all(4))
    }

    @Test
    fun aDeletedLineTakesItsBreakpointAway() {
        val old = lines(20)
        val map = EditorLineDiff.between(old, removeLine(old, 11))
        assertEquals(listOf(9, -1, 10), listOf(9, 10, 11).map(map::map))
        // A replaced block: its first line stays where the edit started, the others are gone.
        // zh-CN: 被替换的一段: 第一行留在编辑开始处, 其余行视为已删除.
        val replaced = EditorLineDiff.between("a();\nb = 1;\nc = 2;\nd();", "a();\nx = 3;\nd();")
        assertEquals(listOf(0, 1, -1, 2), replaced.all(4))
    }

    @Test
    fun editsInsideLinesAndFarApartEdits() {
        val old = lines(60)
        // Typing in a line moves nothing. zh-CN: 在行内输入不移动任何行.
        assertTrue(EditorLineDiff.between(old, old.replace("line7();", "line7(1);")).isIdentity)
        // An indentation change of a block of the same size. zh-CN: 同样行数的一段改了缩进.
        assertTrue(EditorLineDiff.between("a\nb\nc", "a\n  b\nc").isIdentity)
        // Two changes far apart (a replace all) with one inserted line between them. zh-CN: 相距很远的两处改动 (全部替换), 其间插入一行.
        val edited = insertBefore(old.replace("line2();", "LINE2();").replace("line50();", "LINE50();"), 30, "added();")
        val map = EditorLineDiff.between(old, edited)
        assertEquals(listOf(1, 28, 30, 49, 50), listOf(1, 28, 29, 48, 49).map(map::map))
        // CRLF texts keep their lines. zh-CN: CRLF 文本的行同样跟随.
        val crlf = EditorLineDiff.between("a\r\nb\r\nc", "a\r\nx\r\nb\r\nc")
        assertEquals(listOf(0, 2, 3), crlf.all(3))
        assertTrue(EditorLineDiff.between(old, old).isIdentity)
    }

    @Test
    fun theStoreMovesBreakpointsWithTheirProperties() {
        val file = File(folder.root, "editor-debug/state.json")
        val store = EditorBreakpointStore(file, direct)
        store.put(source, EditorBreakpointSpec(10, condition = "k > 1"))
        store.put(source, EditorBreakpointSpec(11, enabled = false, hitCondition = ">= 2"))
        store.put(source, EditorBreakpointSpec(12, logMessage = "k = {k}"))
        var changes = 0
        store.addListener { changes++ }
        val old = lines(20)
        assertTrue(store.moveLines(source, EditorLineDiff.between(old, insertBefore(old, 6, "x();"))::map))
        assertEquals(1, changes)
        assertEquals(
            listOf(
                EditorBreakpointSpec(11, condition = "k > 1"),
                EditorBreakpointSpec(12, enabled = false, hitCondition = ">= 2"),
                EditorBreakpointSpec(13, logMessage = "k = {k}"),
            ),
            store.breakpoints(source),
        )
        // What is written to the file comes back when the file is opened again. zh-CN: 写入文件的内容在重新打开时恢复.
        assertEquals(listOf(11, 12, 13), EditorBreakpointStore(file, direct).breakpoints(source).map { it.line })
        // Nothing moves: no change is told. zh-CN: 没有移动时不通知变化.
        assertFalse(store.moveLines(source) { it })
        assertEquals(1, changes)
        // Two breakpoints end on one line: the earlier one stays. zh-CN: 两个断点落到同一行: 保留原先在前的那个.
        assertTrue(store.moveLines(source) { if (it == 11) 10 else it })
        assertEquals(listOf(11 to "k > 1", 13 to null), store.breakpoints(source).map { it.line to it.condition })
    }

    @Test
    fun theTrackerMovesBackAndForthAndRevertsWhenLeftUnsaved() {
        val store = EditorBreakpointStore(null, direct)
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }, { _, _ -> })
        val saved = lines(20)
        listOf(10, 11, 12).forEach { store.put(source, EditorBreakpointSpec(it)) }
        tracker.onLoaded(source, saved)
        val inserted = insertBefore(saved, 6, "x();")
        tracker.onTextChanged(source, inserted)
        assertEquals(listOf(11, 12, 13), store.breakpoints(source).map { it.line })
        // Deleting the line again (or an undo) brings them back. zh-CN: 再删掉这一行 (或撤销) 后回到原处.
        tracker.onTextChanged(source, saved)
        assertEquals(listOf(10, 11, 12), store.breakpoints(source).map { it.line })
        // Leaving without saving moves them back to the lines of the saved text. zh-CN: 不保存而离开时移回已保存文本的行.
        tracker.onTextChanged(source, inserted)
        tracker.revertToSaved()
        assertEquals(listOf(10, 11, 12), store.breakpoints(source).map { it.line })
        // After a save the saved text is the new one. zh-CN: 保存之后, 已保存文本是新的文本.
        tracker.onTextChanged(source, inserted)
        tracker.onSaved(inserted)
        tracker.revertToSaved()
        assertEquals(listOf(11, 12, 13), store.breakpoints(source).map { it.line })
        // A reload of the same source moves them like an edit; another document is a new baseline.
        // zh-CN: 同一源重新加载时像编辑一样移动; 另一个文档是新的基线.
        tracker.onLoaded(source, saved)
        assertEquals(listOf(10, 11, 12), store.breakpoints(source).map { it.line })
        tracker.onLoaded("/sdcard/other.js", inserted)
        tracker.onTextChanged(source, saved)
        assertEquals(listOf(10, 11, 12), store.breakpoints(source).map { it.line })
    }

    @Test
    fun aDocumentWithoutASourceMovesItsMarks() {
        val store = EditorBreakpointStore(null, direct)
        val marks = sortedSetOf(9, 10, 11)
        val tracker = EditorBreakpointLineTracker(store, { marks.toSet() }, { line, on -> if (on) marks += line else marks -= line })
        val text = lines(20)
        tracker.onLoaded(null, text)
        tracker.onTextChanged(null, insertBefore(text, 6, "x();"))
        assertEquals(listOf(10, 11, 12), marks.toList())
    }

    @Test
    fun theLinesOfADebugRunFollowTheEdits() {
        val store = EditorBreakpointStore(null, direct)
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }, { _, _ -> })
        val text = lines(20)
        tracker.onLoaded(source, text)
        val run = EditorRunLines.of(text)
        tracker.runLines = run
        assertTrue(run.isIdentity)
        // The run has 20 lines; line 6 is new in the editor. zh-CN: 运行的文本有 20 行; 编辑器里第 6 行是新的.
        tracker.onTextChanged(source, insertBefore(text, 6, "x();"))
        assertFalse(run.isIdentity)
        assertEquals(11, run.editorLine(10))
        assertEquals(10, run.runLine(11))
        assertEquals(-1, run.runLine(6))
        assertEquals(5, run.runLine(5))
        // A run line whose line was deleted shows at the next line still there. zh-CN: 被删除的运行行显示在后面仍存在的行.
        tracker.onTextChanged(source, removeLine(insertBefore(text, 6, "x();"), 11))
        assertEquals(11, run.editorLine(10))
        assertEquals(11, run.editorLine(11))
        assertEquals(-1, run.runLine(6))
        // Lines past the run stay as they are. zh-CN: 超出运行文本的行号不变.
        assertEquals(30, run.editorLine(30))
    }

    private val three = listOf(
        EditorBreakpointSpec(10, condition = "k > 1"),
        EditorBreakpointSpec(11, enabled = false, hitCondition = ">= 2"),
        EditorBreakpointSpec(12, logMessage = "k = {k}"),
    )

    @Test
    fun anUndoBringsBackADeletedBreakpointAndARedoTakesItAwayAgain() {
        val file = File(folder.root, "editor-debug/state.json")
        val store = EditorBreakpointStore(file, direct)
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }, { _, _ -> })
        three.forEach { store.put(source, it) }
        val text = lines(20)
        tracker.onLoaded(source, text)
        val deleted = removeLine(text, 11)
        val afterDelete = listOf(three[0], three[2].copy(line = 11))
        repeat(2) {
            tracker.onTextChanged(source, deleted)
            assertEquals(afterDelete, store.breakpoints(source))
            // The undo: line 11 is back with its disabled breakpoint and hit count. zh-CN: 撤销: 第 11 行连同其停用的断点与命中次数回来.
            tracker.onTextChanged(source, text)
            assertEquals(three, store.breakpoints(source))
        }
        assertEquals(three, EditorBreakpointStore(file, direct).breakpoints(source))
        // Every breakpoint deleted, then undone: the store had none in between. zh-CN: 删除全部断点所在行后撤销: 期间存储里没有断点.
        val all = removeLine(removeLine(removeLine(text, 12), 11), 10)
        tracker.onTextChanged(source, all)
        assertTrue(store.breakpoints(source).isEmpty())
        tracker.onTextChanged(source, text)
        assertEquals(three, store.breakpoints(source))
    }

    @Test
    fun deletionsAreUndoneOneByOneAndJoinsSplitBack() {
        val store = EditorBreakpointStore(null, direct)
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }, { _, _ -> })
        three.forEach { store.put(source, it) }
        val text = lines(20)
        tracker.onLoaded(source, text)
        val once = removeLine(text, 10)
        val twice = removeLine(once, 10)
        tracker.onTextChanged(source, once)
        tracker.onTextChanged(source, twice)
        assertEquals(listOf(three[2].copy(line = 10)), store.breakpoints(source))
        tracker.onTextChanged(source, once)
        assertEquals(listOf(three[1].copy(line = 10), three[2].copy(line = 11)), store.breakpoints(source))
        tracker.onTextChanged(source, text)
        assertEquals(three, store.breakpoints(source))
        // Joining lines 11 and 12 leaves one breakpoint; splitting them back brings the other. zh-CN: 合并第 11, 12 行后只剩一个断点; 拆回后另一个回来.
        val joined = text.replace("line11();\nline12();", "line11();line12();")
        tracker.onTextChanged(source, joined)
        assertEquals(listOf(10, 11), store.breakpoints(source).map { it.line })
        tracker.onTextChanged(source, text)
        assertEquals(three, store.breakpoints(source))
        // A breakpoint put on the line since then stays. zh-CN: 此后放到该行上的断点保留.
        store.remove(source, 11)
        store.put(source, EditorBreakpointSpec(11, condition = "new"))
        assertFalse(store.restore(source, listOf(three[1])))
        assertEquals("new", store.breakpoint(source, 11)?.condition)
        // Another document forgets what was taken away. zh-CN: 换成另一个文档后不再记得被移除的内容.
        tracker.onTextChanged(source, once)
        tracker.onLoaded("/sdcard/other.js", lines(5))
        tracker.onLoaded(source, once)
        tracker.onTextChanged(source, text)
        assertEquals(listOf(11, 12), store.breakpoints(source).map { it.line })
    }

    @Test
    fun anUndoOfSeveralEditsAtOnceBringsThemBack() {
        val store = EditorBreakpointStore(null, direct)
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }, { _, _ -> })
        three.forEach { store.put(source, it) }
        val text = lines(20)
        tracker.onLoaded(source, text)
        // Backspaces empty line 11 one character at a time, the last one joins it to line 10; then line 10 is deleted too.
        // zh-CN: 逐个字符退格清空第 11 行, 最后一次把它并入第 10 行; 之后第 10 行也被删除.
        var now = text
        val words = "line11();"
        for (k in words.length - 1 downTo 0) {
            now = now.replace("\n" + words.substring(0, k + 1) + "\n", "\n" + words.substring(0, k) + "\n")
            tracker.onTextChanged(source, now)
        }
        now = now.replace("line10();\n\n", "line10();\n")
        tracker.onTextChanged(source, now)
        assertEquals(listOf(three[0], three[2].copy(line = 11)), store.breakpoints(source))
        tracker.onTextChanged(source, removeLine(now, 10))
        assertEquals(listOf(three[2].copy(line = 10)), store.breakpoints(source))
        // One undo goes back to the text before all of them (editors group typing). zh-CN: 一次撤销回到这些编辑之前的文本 (编辑器会把输入合成一组).
        tracker.onTextChanged(source, text)
        assertEquals(three, store.breakpoints(source))
    }

    @Test
    fun aDocumentWithoutASourceGetsItsMarksBack() {
        val store = EditorBreakpointStore(null, direct)
        val marks = sortedSetOf(9, 10, 11)
        val tracker = EditorBreakpointLineTracker(store, { marks.toSet() }, { line, on -> if (on) marks += line else marks -= line })
        val text = lines(20)
        tracker.onLoaded(null, text)
        tracker.onTextChanged(null, removeLine(text, 11))
        assertEquals(listOf(9, 10), marks.toList())
        tracker.onTextChanged(null, text)
        assertEquals(listOf(9, 10, 11), marks.toList())
    }

    @Test
    fun aBreakpointPastTheEndKeepsItsNumber() {
        // The file got shorter than the breakpoint of line 9 (T295). zh-CN: 文件变得比第 9 行的断点还短 (T295).
        val store = EditorBreakpointStore(null, direct)
        store.put(source, EditorBreakpointSpec(6))
        store.put(source, EditorBreakpointSpec(9, condition = "x"))
        val tracker = EditorBreakpointLineTracker(store, { emptySet() }) { _, _ -> }
        val six = lines(6)
        tracker.onLoaded(source, six)
        // Lines added at the start or at the end do not move it (before, appending four lines took it to line 13).
        // zh-CN: 在开头或末尾新增行都不移动它 (此前在末尾追加四行会把它移到第 13 行).
        tracker.onTextChanged(source, insertBefore(six, 1, "x();"))
        assertEquals(listOf(7, 9), store.breakpoints(source).map { it.line })
        tracker.onTextChanged(source, six)
        assertEquals(listOf(6, 9), store.breakpoints(source).map { it.line })
        val ten = lines(10)
        tracker.onTextChanged(source, ten)
        assertEquals(listOf(6, 9), store.breakpoints(source).map { it.line })
        // Back in the text, it follows its line again. zh-CN: 回到文本范围内之后, 它重新随所在行移动.
        tracker.onTextChanged(source, insertBefore(ten, 1, "x();"))
        assertEquals(listOf(EditorBreakpointSpec(7), EditorBreakpointSpec(10, condition = "x")), store.breakpoints(source))
    }

    @Test
    fun aMarkPastTheEndOfTheShorterTextIsLeftAlone() {
        // A page that takes a row past the end for its last row and keeps its marks where they are, as the Ace editor
        // plugin does (T295). zh-CN: 页面把超出末尾的行当作最后一行, 标记不随行移动, 与 Ace 编辑器插件相同 (T295).
        val store = EditorBreakpointStore(null, direct)
        var count = 10
        val marks = sortedSetOf(6, 9)
        val tracker = EditorBreakpointLineTracker(store, { marks.toSet() }) { line, on ->
            val row = line.coerceIn(0, count - 1)
            if (on) marks += row else marks -= row
        }
        val text = lines(10)
        tracker.onLoaded(null, text)
        count = 7
        tracker.onTextChanged(null, text.split("\n").take(7).joinToString("\n"))
        // Row 9 stays past the end, the mark of the last line (row 6) stays too. zh-CN: 第 9 行留在末尾之后, 最后一行 (第 6 行) 的标记也保留.
        assertEquals(listOf(6, 9), marks.toList())
        count = 10
        tracker.onTextChanged(null, text)
        assertEquals(listOf(6, 9), marks.toList())
    }

}
