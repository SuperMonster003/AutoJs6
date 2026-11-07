package org.autojs.autojs.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerItemHighlighter] (docs/explorer/ROADMAP.md P6.4, D17 / T21): the target matched by its normalized path, the
 * opacity that holds and then fades out over 1.5 s, and the index of the target among the rows.
 *
 * zh-CN: [ExplorerItemHighlighter] (ROADMAP P6.4, D17 / T21): 按规范化路径匹配目标, 先保持再在 1.5 秒内渐隐的不透明度, 以及目标在
 * 各行中的下标.
 */
class ExplorerItemHighlighterTest {

    @Test
    fun theTargetIsMatchedByItsNormalizedPath() {
        val highlighter = ExplorerItemHighlighter()
        assertTrue(highlighter.start("/storage/emulated/0/Scripts/lib/", 1000L))
        assertEquals("/storage/emulated/0/Scripts/lib", highlighter.target)
        assertTrue(highlighter.matches("/storage/emulated/0/Scripts/lib"))
        assertFalse(highlighter.matches("/storage/emulated/0/Scripts/lib2"))
        assertFalse(highlighter.matches(null))
        highlighter.stop()
        assertNull(highlighter.target)
        assertFalse(highlighter.matches("/storage/emulated/0/Scripts/lib"))
        assertFalse(highlighter.start("", 0L))
    }

    @Test
    fun theHighlightHoldsThenFadesOutWithinOneAndAHalfSeconds() {
        val highlighter = ExplorerItemHighlighter()
        assertEquals(1500L, highlighter.durationMillis)
        assertEquals(0f, highlighter.alphaAt(0L), 0f)
        highlighter.start("/x/a.js", 10_000L)
        assertEquals(1f, highlighter.alphaAt(10_000L), 0f)
        assertEquals(1f, highlighter.alphaAt(10_000L + ExplorerItemHighlighter.HOLD_MILLIS), 0f)
        assertEquals(0.5f, highlighter.alphaAt(10_000L + 300L + 600L), 0.001f)
        assertTrue(highlighter.alphaAt(10_000L + 1400L) in 0.05f..0.1f)
        assertEquals("/x/a.js", highlighter.target)
        // Over: transparent, and the target is cleared.
        assertEquals(0f, highlighter.alphaAt(10_000L + 1500L), 0f)
        assertNull(highlighter.target)
        assertEquals(0f, highlighter.alphaAt(10_000L + 100L), 0f)
    }

    @Test
    fun theIndexOfTheTargetAmongTheRows() {
        val paths = listOf(null, "/x/lib", "/x/a.js", null, "/x/b.js")
        assertEquals(2, ExplorerItemHighlighter.indexOf(paths, "/x/a.js"))
        assertEquals(1, ExplorerItemHighlighter.indexOf(paths, "/x/lib/"))
        assertEquals(-1, ExplorerItemHighlighter.indexOf(paths, "/x/c.js"))
        assertEquals(-1, ExplorerItemHighlighter.indexOf(paths, ""))
    }
}
