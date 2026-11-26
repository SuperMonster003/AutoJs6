package org.autojs.autojs.core.plugin.center.selection

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.selection.PluginCenterBatchRun.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P25, T131: a batch runs its plugins one after another, the next one only once the step of the previous one
 * told its outcome (a prompt or the system uninstall dialog may wait), counts each outcome once and stops when cancelled.
 * zh-CN: plugin-center P25, T131: 批量操作逐个处理插件, 上一个插件的步骤告知结果后才开始下一个 (提示框或系统卸载对话框可能在等待),
 * 每个结果只计一次, 取消后停止.
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
class PluginCenterBatchRunTest {

    private fun item(name: String) = PluginCenterItem(title = name, packageName = "org.example.$name", versionName = "1.0", isInstalled = true)

    private val targets = listOf(item("alpha"), item("bravo"), item("charlie"), item("delta"))

    private val started = ArrayList<String>()
    private val pending = ArrayList<(Outcome) -> Unit>()
    private var summary: PluginCenterBatchRun.Summary? = null

    private val run = PluginCenterBatchRun(targets, { item, done ->
        started += item.title
        pending += done
    }) { summary = it }

    @Test
    fun theNextPluginStartsOnlyOnceThePreviousOneTold() {
        assertFalse(run.isRunning)
        run.start()
        assertTrue(run.isRunning)
        assertEquals(listOf("alpha"), started)
        pending[0](Outcome.DONE)
        assertEquals(listOf("alpha", "bravo"), started)
        pending[1](Outcome.FAILED)
        pending[2](Outcome.SKIPPED)
        assertNull(summary)
        pending[3](Outcome.DONE)
        assertEquals(listOf("alpha", "bravo", "charlie", "delta"), started)
        val result = summary!!
        assertEquals(2, result.done)
        assertEquals(1, result.skipped)
        assertEquals(listOf("bravo"), result.failed.map { it.title })
        assertFalse(run.isRunning)
    }

    @Test
    fun aStepTellsOnceAndALateCallIsIgnored() {
        run.start()
        pending[0](Outcome.DONE)
        pending[0](Outcome.FAILED)
        assertEquals("A second call of a step does not start another plugin", listOf("alpha", "bravo"), started)
        pending[1](Outcome.DONE)
        pending[2](Outcome.DONE)
        pending[3](Outcome.DONE)
        assertEquals(4, summary!!.done)
        assertTrue(summary!!.failed.isEmpty())
    }

    @Test
    fun cancellingStopsBeforeTheNextPluginWithoutASummary() {
        run.start()
        pending[0](Outcome.DONE)
        run.cancel()
        assertFalse(run.isRunning)
        pending[1](Outcome.DONE)
        assertEquals(listOf("alpha", "bravo"), started)
        assertNull(summary)
    }

    @Test
    fun anEmptyBatchFinishesAtOnce() {
        var finished: PluginCenterBatchRun.Summary? = null
        PluginCenterBatchRun(emptyList(), { _, _ -> error("No step for an empty batch") }) { finished = it }.start()
        assertEquals(PluginCenterBatchRun.Summary(0, 0, emptyList()), finished)
    }
}
