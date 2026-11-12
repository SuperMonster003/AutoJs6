package org.autojs.autojs.core.console

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Budget trimming for console copies (docs/feedback-680/ROADMAP.md P15.1).
 * zh-CN: 控制台复制的预算裁剪 (docs/feedback-680/ROADMAP.md P15.1).
 */
class ConsoleClipBudgetTest {

    @Test
    fun countsEveryCharWithTheLargerEncoding() {
        assertEquals(0L, ConsoleClipBudget.bytesOf(""))
        // ASCII is 1 byte in UTF-8 but 2 in UTF-16. zh-CN: ASCII 在 UTF-8 中 1 字节, UTF-16 中 2 字节.
        assertEquals(6L, ConsoleClipBudget.bytesOf("abc"))
        // U+00E9 and U+07FF: 2 bytes in both. zh-CN: U+00E9 与 U+07FF 在两种编码中都是 2 字节.
        assertEquals(4L, ConsoleClipBudget.bytesOf("é߿"))
        // U+0800 and CJK: 3 bytes in UTF-8. zh-CN: U+0800 与汉字在 UTF-8 中 3 字节.
        assertEquals(9L, ConsoleClipBudget.bytesOf("ࠀ中文"))
        // A surrogate pair (U+1F600) is 4 bytes in both. zh-CN: 代理对 (U+1F600) 在两种编码中都是 4 字节.
        assertEquals(4L, ConsoleClipBudget.bytesOf("😀"))
        // A lone surrogate counts like a BMP char. zh-CN: 孤立的代理字符按 BMP 字符计.
        assertEquals(3L, ConsoleClipBudget.bytesOf("\uD83D"))
        assertEquals(5L, ConsoleClipBudget.bytesOf("\uDE00a"))
        assertEquals(2L, ConsoleClipBudget.bytesOf(ConsoleClipBudget.SEPARATOR))
    }

    @Test
    fun emptyLogGivesEmptyCompleteResult() {
        val result = ConsoleClipBudget.takeLatest(emptyList<String>(), 16) { it }
        assertEquals("", result.text)
        assertEquals(0, result.includedCount)
        assertEquals(0, result.totalCount)
        assertFalse(result.isNewestTruncated)
        assertTrue(result.isComplete)
    }

    @Test
    fun keepsEverythingWithinBudget() {
        val result = ConsoleClipBudget.takeLatest(listOf("a", "b", "c"), 1024) { it }
        assertEquals("a\nb\nc", result.text)
        assertEquals(3, result.includedCount)
        assertEquals(3, result.totalCount)
        assertTrue(result.isComplete)
    }

    @Test
    fun budgetExactlyReachedStillFits() {
        // "aa" + "\n" + "bb" = 4 + 2 + 4 bytes. zh-CN: "aa" + "\n" + "bb" = 4 + 2 + 4 字节.
        val exact = ConsoleClipBudget.takeLatest(listOf("aa", "bb"), 10) { it }
        assertEquals("aa\nbb", exact.text)
        assertTrue(exact.isComplete)

        // One byte less drops the older line together with its separator. zh-CN: 少一个字节时, 较旧的一行连同分隔符一起舍去.
        val short = ConsoleClipBudget.takeLatest(listOf("aa", "bb"), 9) { it }
        assertEquals("bb", short.text)
        assertEquals(1, short.includedCount)
        assertEquals(2, short.totalCount)
        assertFalse(short.isNewestTruncated)
        assertFalse(short.isComplete)
    }

    @Test
    fun takesTheNewestContiguousLinesInOrder() {
        val lines = listOf("old-1", "old-2", "中中中中", "x", "newest")
        // newest 12 + sep 2 + x 2 + sep 2 + CJK 12 = 30; the next line ("old-2", 10 + 2) does not fit.
        // zh-CN: newest 12 + 分隔符 2 + x 2 + 分隔符 2 + 汉字 12 = 30; 再下一行 ("old-2", 10 + 2) 放不下.
        val result = ConsoleClipBudget.takeLatest(lines, 35) { it }
        assertEquals("中中中中\nx\nnewest", result.text)
        assertEquals(3, result.includedCount)
        assertEquals(5, result.totalCount)
        assertFalse(result.isComplete)
    }

    @Test
    fun stopsAtTheFirstLineThatDoesNotFit() {
        // A short older line must not be picked after a long one is skipped. zh-CN: 跳过长行之后不能再挑更旧的短行.
        val result = ConsoleClipBudget.takeLatest(listOf("a", "long-long-long", "b"), 12) { it }
        assertEquals("b", result.text)
        assertEquals(1, result.includedCount)
    }

    @Test
    fun truncatesAnOversizedNewestLineWithoutSplittingSurrogates() {
        val emoji = "😀"
        // "ab" = 4 bytes, the emoji = 4 bytes; a budget of 10 leaves 2 bytes, not enough for the next emoji.
        // zh-CN: "ab" 4 字节, 每个表情 4 字节; 预算 10 剩 2 字节, 放不下下一个表情.
        val line = "ab$emoji$emoji$emoji"
        val result = ConsoleClipBudget.takeLatest(listOf("older", line), 10) { it }
        assertEquals("ab$emoji", result.text)
        assertEquals(1, result.includedCount)
        assertEquals(2, result.totalCount)
        assertTrue(result.isNewestTruncated)
        assertFalse(result.isComplete)
        assertTrue(ConsoleClipBudget.bytesOf(result.text) <= 10)
    }

    @Test
    fun truncatedSingleLineIsNotComplete() {
        val result = ConsoleClipBudget.takeLatest(listOf("中文日志"), 7) { it }
        assertEquals("中文", result.text)
        assertEquals(1, result.includedCount)
        assertEquals(1, result.totalCount)
        assertTrue(result.isNewestTruncated)
        assertFalse(result.isComplete)
    }

    @Test
    fun rendersOnlyTheLinesItLooksAt() {
        val rendered = ArrayList<Int>()
        val items = (0 until 1000).toList()
        val result = ConsoleClipBudget.takeLatest(items, 40) { rendered.add(it); "line-$it" }
        // Each line is 16 bytes (8 chars), plus 2 for the separator: two fit, the third is looked at and rejected.
        // zh-CN: 每行 16 字节 (8 个字符), 另加分隔符 2 字节: 放得下两行, 第三行看过后被拒绝.
        assertEquals("line-998\nline-999", result.text)
        assertEquals(listOf(999, 998, 997), rendered)
    }

    @Test
    fun resultStaysWithinTheDefaultBudgetForAFullConsole() {
        val unit = "p15 long entry abcdefghij 0123456789 中文日志 😀 "
        val line = unit.repeat(25)
        val items = List(4096) { line }
        val result = ConsoleClipBudget.takeLatest(items) { it }
        assertTrue(ConsoleClipBudget.bytesOf(result.text) <= ConsoleClipBudget.DEFAULT_MAX_BYTES)
        assertTrue(result.includedCount in 1 until 4096)
        assertEquals(result.includedCount, result.text.split(ConsoleClipBudget.SEPARATOR).size)
    }

    @Test
    fun rejectsNonPositiveBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            ConsoleClipBudget.takeLatest(listOf("a"), 0) { it }
        }
    }

}
