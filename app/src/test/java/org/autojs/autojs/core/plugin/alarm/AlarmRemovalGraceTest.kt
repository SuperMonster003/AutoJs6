package org.autojs.autojs.core.plugin.alarm

import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * Q14 (b) of the 3-Chime Alarm roadmap: an alarm removed by this host keeps its bindings until the `change` / `remove`
 * trigger is handled (so the `change` scripts start), and a fallback drops them [AlarmRemovalGrace.GRACE_MS] later.
 *
 * zh-CN: 3-Chime Alarm 路线图 Q14 (b): 本宿主删除的闹钟保留其绑定, 直到 `change` / `remove` 触发广播处理完毕 (使 `change` 脚本启动), 兜底在
 * [AlarmRemovalGrace.GRACE_MS] 之后删除它们.
 */
class AlarmRemovalGraceTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private fun binding(script: String, vararg events: String, alarmId: String = "a1") =
        AlarmBinding.of(alarmId, script, events.toList().ifEmpty { null }, null)

    private fun removeEvent(source: String, alarmId: String = "a1") = AlarmEvent(
        type = AlarmContract.EVENT_CHANGE,
        kind = AlarmContract.KIND_ALARM,
        alarmId = alarmId,
        occurrence = "$alarmId@change-9",
        firedAt = 9_000L,
        action = AlarmContract.CHANGE_REMOVE,
        source = source,
    )

    /** The host wiring of the store, the grace, the receiver's dispatch and the hint send, with a manual clock. zh-CN: 存储, 宽限, 接收器派发与提示表发送的宿主接线, 使用手动时钟. */
    private inner class Host {
        val store = AlarmBindingStore(File(temporary.root, "alarm/bindings.json"))
        val dispatcher = AlarmTriggerDispatcher()
        val scheduled = ArrayList<Pair<Long, () -> Unit>>()
        val grace = AlarmRemovalGrace { delayMs, task -> scheduled += delayMs to task }
        val launched = ArrayList<String>()
        var resent = 0

        /** `AlarmPluginHost.removeAlarm` after the plugin answered `removed` true. zh-CN: 插件应答 `removed` 为 true 之后的 `AlarmPluginHost.removeAlarm`. */
        fun removedByHost(alarmId: String = "a1") =
            grace.removedByHost(alarmId, store.bindingsOf(alarmId).size, drop = { store.unbind(it) }) { resent++ }

        /** `AlarmTriggerReceiver.onEvent` for an unlocked device. zh-CN: 设备已解锁时的 `AlarmTriggerReceiver.onEvent`. */
        fun receive(event: AlarmEvent) = dispatcher.dispatch(
            event = event,
            bindings = store.bindingsOf(event.alarmId),
            unlocked = true,
            exists = { true },
            launch = { launched += it.script },
            removeBindings = { alarmId -> store.unbind(alarmId).also { grace.removeEventHandled(alarmId) } },
        ).also { if (it.removed > 0) resent++ }

        /** The `unknownIds` step of `AlarmPluginHost.pushHints`. zh-CN: `AlarmPluginHost.pushHints` 的 `unknownIds` 步骤. */
        fun hintSendReportsUnknown(vararg ids: String) = store.removeAlarms(grace.droppable(ids.toList()))

        fun runFallbacks() {
            val tasks = scheduled.toList()
            scheduled.clear()
            tasks.forEach { it.second() }
        }
    }

    @Test
    fun aScriptRemovalKeepsTheBindingsUntilTheRemoveEventStartsTheChangeScripts() {
        val host = Host()
        host.store.bind(binding("/change.js", "change"))
        host.store.bind(binding("/ring.js", "ring"))
        host.store.bind(binding("/other.js", "change", alarmId = "a2"))

        assertTrue(host.removedByHost())
        assertEquals(listOf(AlarmRemovalGrace.GRACE_MS), host.scheduled.map { it.first })
        assertEquals(10_000L, AlarmRemovalGrace.GRACE_MS)
        assertEquals(2, host.store.bindingsOf("a1").size)
        assertTrue(host.grace.isWaiting("a1"))
        assertEquals(0, host.resent)

        // A hint send in between: the plugin already forgot a1, but its bindings wait; a really unknown alarm still goes.
        // zh-CN: 中途发送提示表: 插件已忘记 a1, 但其绑定在等待; 真正未知的闹钟照常删除.
        assertEquals(1, host.hintSendReportsUnknown("a1", "a2"))
        assertEquals(2, host.store.bindingsOf("a1").size)
        assertTrue(host.store.bindingsOf("a2").isEmpty())

        val outcome = host.receive(removeEvent(AlarmContract.SOURCE_SCRIPT))
        assertEquals(listOf("/change.js"), host.launched)
        assertEquals(1, outcome.launched)
        assertEquals(2, outcome.removed)
        assertTrue(host.store.bindingsOf("a1").isEmpty())
        assertFalse(host.grace.isWaiting("a1"))
        assertEquals(1, host.resent)

        // The fallback after the event deletes nothing and sends nothing.
        // zh-CN: 事件之后的兜底什么也不删, 也不发送.
        host.runFallbacks()
        assertEquals(1, host.resent)
        assertTrue(host.store.all().isEmpty())
    }

    @Test
    fun withoutTheBroadcastTheFallbackDropsTheBindingsAndSendsTheTableOnce() {
        val host = Host()
        host.store.bind(binding("/change.js", "change"))
        host.store.bind(binding("/kept.js", "ring", alarmId = "a3"))
        assertTrue(host.removedByHost())

        host.runFallbacks()
        assertTrue(host.store.bindingsOf("a1").isEmpty())
        assertEquals(listOf(binding("/kept.js", "ring", alarmId = "a3")), host.store.all())
        assertFalse(host.grace.isWaiting("a1"))
        assertEquals(1, host.resent)

        // A late broadcast finds no binding: no start, no removal, no further send.
        // zh-CN: 迟到的广播找不到绑定: 不启动, 不删除, 不再发送.
        val late = host.receive(removeEvent(AlarmContract.SOURCE_SCRIPT))
        assertEquals(0, late.launched)
        assertEquals(0, late.removed)
        assertTrue(host.launched.isEmpty())
        assertEquals(1, host.resent)
    }

    @Test
    fun anAlarmWithoutBindingsSchedulesNoFallback() {
        val host = Host()
        assertFalse(host.removedByHost())
        assertTrue(host.scheduled.isEmpty())
        assertFalse(host.grace.isWaiting("a1"))
    }

    @Test
    fun removalsFromOtherSourcesBehaveAsBefore() {
        for (source in listOf(AlarmContract.SOURCE_USER, AlarmContract.SOURCE_TOOL, AlarmContract.SOURCE_INTENT)) {
            val host = Host()
            host.store.bind(binding("/change.js", "change"))
            val outcome = host.receive(removeEvent(source))
            assertEquals(source, listOf("/change.js"), host.launched)
            assertEquals(source, 1, outcome.removed)
            assertTrue(source, host.scheduled.isEmpty())
            assertTrue(source, host.store.all().isEmpty())
        }
        // Without a removal by this host an unknown id drops its bindings at once.
        // zh-CN: 没有经本宿主删除时, 未知 id 立即删除其绑定.
        val host = Host()
        host.store.bind(binding("/change.js", "change"))
        assertEquals(1, host.hintSendReportsUnknown("a1"))
        assertTrue(host.store.all().isEmpty())
    }

    @Test
    fun aFailingFallbackStillEndsTheWait() {
        val grace = AlarmRemovalGrace(graceMs = 5L) { delayMs, task ->
            assertEquals(5L, delayMs)
            try {
                task()
                fail("expected the drop to fail")
            } catch (e: IOException) {
                assertEquals("disk full", e.message)
            }
        }
        var dropped = 0
        assertTrue(grace.removedByHost("a1", 1, drop = { throw IOException("disk full") }) { dropped++ })
        assertFalse(grace.isWaiting("a1"))
        assertEquals(0, dropped)
        assertEquals(listOf("a1"), grace.droppable(listOf("a1")))
    }
}
