package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.CompanionPackTestKit
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Code
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.TaskState
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedTasks.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/companion/ROADMAP.md P6.3: the task records survive the process (a record left running counts as interrupted
 * once read by another process), only the newest [CompanionUnattendedTasks.KEEP] stay, and ids outside the contract
 * never name a file.
 *
 * zh-CN: ROADMAP P6.3: 任务记录在进程结束后仍可读取 (停留在运行中的记录由另一个进程读取时视为被中断), 只保留最新的
 * [CompanionUnattendedTasks.KEEP] 条, 契约以外的 id 从不对应文件.
 */
class CompanionUnattendedTasksTest {

    private fun record(id: String, at: Long, state: TaskState = TaskState.RUNNING) =
        Record(id, state, "settings", at, at, mapOf("pack" to "p.aj6pack", "passwordFile" to true), progress = mapOf("settings" to mapOf("phase" to "RUNNING")))

    @Test
    fun recordsRoundTrip() {
        val dir = CompanionPackTestKit.tempDir("unattended-round-trip")
        val tasks = CompanionUnattendedTasks(dir)
        val done = record("a1", 1000).copy(state = TaskState.DONE, phase = "finish", code = Code.OK, result = mapOf("clean" to true, "plugins" to listOf<Any>()))
        tasks.save(done)
        assertEquals(done, CompanionUnattendedTasks(dir).load("a1"))
        assertEquals(listOf("a1.json"), dir.list()!!.toList())
    }

    @Test
    fun aRunningRecordOfAnEndedProcessIsInterrupted() {
        val dir = CompanionPackTestKit.tempDir("unattended-interrupted")
        CompanionUnattendedTasks(dir).save(record("b2", 2000))
        val other = CompanionUnattendedTasks(dir)
        val ended = other.interrupted(other.load("b2")!!, 5000)
        assertEquals(TaskState.FAILED, ended.state)
        assertEquals(Code.INTERRUPTED, ended.code)
        assertEquals(5000L, ended.updatedAt)
        assertEquals(ended, other.load("b2"))
        // A finished record stays as it is.
        val finished = record("c3", 3000, TaskState.DONE)
        assertEquals(finished, other.interrupted(finished, 6000))
    }

    @Test
    fun onlyTheNewestStay() {
        val dir = CompanionPackTestKit.tempDir("unattended-keep")
        val tasks = CompanionUnattendedTasks(dir)
        (1..CompanionUnattendedTasks.KEEP + 3).forEach { i ->
            tasks.save(record("t$i", i * 1000L, TaskState.DONE))
            File(dir, "t$i.json").setLastModified(i * 1000L)
        }
        tasks.save(record("t99", 99_000L))
        val ids = tasks.all().map { it.id }
        assertEquals(CompanionUnattendedTasks.KEEP, ids.size)
        assertEquals("t99", ids.first())
        assertEquals("t99", tasks.latest()?.id)
        assertTrue(ids.toString(), "t1" !in ids && "t2" !in ids && "t3" !in ids && "t4" !in ids)
    }

    @Test
    fun foreignIdsAndBrokenFilesAreNoRecords() {
        val dir = CompanionPackTestKit.tempDir("unattended-foreign")
        val tasks = CompanionUnattendedTasks(dir)
        File(dir, "bad.json").writeText("{not json")
        File(dir, "Upper.json").writeText("{}")
        assertNull(tasks.load("bad"))
        assertNull(tasks.load("../x"))
        assertNull(tasks.load("Upper"))
        assertNull(tasks.latest())
        assertNull(Record.fromJson(mapOf("id" to "A/B", "state" to "running", "phase" to "x", "createdAt" to 1, "updatedAt" to 1)))
        assertNull(Record.fromJson(mapOf("id" to "ok", "state" to "sleeping", "phase" to "x", "createdAt" to 1, "updatedAt" to 1)))
    }
}
