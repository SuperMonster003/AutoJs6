package org.autojs.autojs.pluginclient

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

/**
 * Issue #597: the table of scripts started by the v1 `run` command keeps execution ids only.
 * zh-CN: issue #597: v1 `run` 命令启动的脚本表只记执行 id.
 */
class RemoteScriptExecutionsTest {

    /** Stands for ScriptEngineService: executions are registered while they run and forgotten when they end. */
    private class FakeService {
        val running = HashMap<Int, Any>()
        val stopped = ArrayList<Int>()
        fun start(id: Int, execution: Any = Any()) = execution.also { running[id] = it }
        fun end(id: Int) = running.remove(id)
        fun table() = RemoteScriptExecutions(
            isRunning = { running.containsKey(it) },
            stopRunning = { id -> (running.remove(id) != null).also { if (it) stopped += id } },
        )
    }

    @Test fun stopEndsTheRunningScriptOfTheId() {
        val service = FakeService()
        val table = service.table()
        service.start(1)
        table.started("a.js", 1)
        assertTrue(table.stop("a.js"))
        assertEquals(listOf(1), service.stopped)
        assertFalse("a second stop finds nothing", table.stop("a.js"))
        assertEquals(0, table.size)
    }

    @Test fun stopAfterTheScriptEndedStopsNothing() {
        val service = FakeService()
        val table = service.table()
        service.start(1)
        table.started("a.js", 1)
        service.end(1)
        assertFalse(table.stop("a.js"))
        assertEquals(emptyList<Int>(), service.stopped)
    }

    @Test fun aSecondRunWithTheSameIdReplacesTheEntryAndStopEndsTheSecondOnly() {
        val service = FakeService()
        val table = service.table()
        service.start(1)
        table.started("a.js", 1)
        service.start(2)
        table.started("a.js", 2)
        assertEquals(1, table.size)
        assertTrue(table.stop("a.js"))
        assertEquals(listOf(2), service.stopped)
        assertTrue("the first one keeps running", service.running.containsKey(1))
    }

    @Test fun idsOfEndedScriptsDoNotPileUp() {
        val service = FakeService()
        val table = service.table()
        for (id in 1..50) {
            service.start(id)
            table.started("script-$id.js", id)
            service.end(id)
        }
        // The entry of the last run stays until the next run or stop; the earlier ones are dropped on each run.
        // zh-CN: 最后一次运行的条目保留到下一次运行或停止; 更早的在每次运行时被丢弃.
        assertEquals(1, table.size)
        table.forgetFinished()
        assertEquals(0, table.size)
    }

    @Test fun anEndedExecutionIsNotReachableFromTheTable() {
        val service = FakeService()
        val table = service.table()
        var execution: Any? = service.start(7, ByteArray(1 shl 20))
        val reference = WeakReference(execution)
        table.started("big.js", 7)
        execution = null
        service.end(7)
        assertNull(execution)
        for (attempt in 1..20) {
            if (reference.get() == null) break
            System.gc()
            Thread.sleep(20)
        }
        assertNull("the table must not keep the execution of a finished script", reference.get())
        assertEquals(1, table.size)
    }
}
