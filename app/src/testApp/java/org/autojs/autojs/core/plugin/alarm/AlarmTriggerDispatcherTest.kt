package org.autojs.autojs.core.plugin.alarm

import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmTriggerDispatcherTest {

    private fun event(type: String = "ring", occurrence: String = "a1@1000", alarmId: String = "a1", action: String? = null) = AlarmEvent(
        type = type,
        kind = AlarmContract.KIND_ALARM,
        alarmId = alarmId,
        occurrence = occurrence,
        firedAt = 1_000L,
        action = action,
    )

    private fun binding(script: String, vararg events: String, alarmId: String = "a1") =
        AlarmBinding.of(alarmId, script, events.toList().ifEmpty { null }, null)

    private class Run(val dispatcher: AlarmTriggerDispatcher, val existing: Set<String> = setOf("/x.js", "/y.js", "/z.js")) {
        val launched = ArrayList<String>()
        val missing = ArrayList<String>()
        val removedAlarms = ArrayList<String>()

        fun dispatch(event: AlarmEvent, bindings: List<AlarmBinding>, unlocked: Boolean = true) = dispatcher.dispatch(
            event = event,
            bindings = bindings,
            unlocked = unlocked,
            exists = { it in existing },
            launch = { launched += it.script },
            removeBindings = { alarmId ->
                removedAlarms += alarmId
                bindings.count { it.alarmId == alarmId }
            },
            onMissing = { missing += it.script },
        )
    }

    @Test
    fun theSameOccurrenceEventAndScriptStartsOnce() {
        val run = Run(AlarmTriggerDispatcher())
        val bindings = listOf(binding("/x.js"), binding("/y.js", "ring", "dismiss"), binding("/z.js", "dismiss"))
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 2), run.dispatch(event(), bindings))
        assertEquals(listOf("/x.js", "/y.js"), run.launched)
        // The plugin repeats the broadcast (retry, process restart): nothing starts again.
        assertEquals(AlarmTriggerDispatcher.Outcome(duplicates = 2), run.dispatch(event(), bindings))
        // Another event type of the same occurrence is a new key.
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 2), run.dispatch(event(type = "dismiss"), bindings))
        // The next occurrence starts the ring scripts again.
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 2), run.dispatch(event(occurrence = "a1@2000"), bindings))
        assertEquals(listOf("/x.js", "/y.js", "/y.js", "/z.js", "/x.js", "/y.js"), run.launched)
    }

    @Test
    fun beforeTheFirstUnlockNothingStartsOrIsRemembered() {
        val dispatcher = AlarmTriggerDispatcher()
        val run = Run(dispatcher)
        val bindings = listOf(binding("/x.js"))
        val locked = run.dispatch(event(), bindings, unlocked = false)
        assertEquals(AlarmContract.SCRIPT_SKIPPED_LOCKED, locked.scriptSkipped)
        assertEquals(0, locked.launched)
        assertTrue(run.launched.isEmpty())
        assertEquals(0, dispatcher.rememberedKeys())
        // A removal while locked keeps the bindings; unknownIds cleans them up later.
        run.dispatch(event(type = "change", action = AlarmContract.CHANGE_REMOVE), bindings, unlocked = false)
        assertTrue(run.removedAlarms.isEmpty())
    }

    @Test
    fun aMissingScriptIsSkippedAndCountedEveryTime() {
        val run = Run(AlarmTriggerDispatcher(), existing = setOf("/x.js"))
        val bindings = listOf(binding("/x.js"), binding("/gone.js"))
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, missing = 1), run.dispatch(event(), bindings))
        assertEquals(listOf("/gone.js"), run.missing)
        // A missing script is not remembered, so it starts once it is back.
        val restored = Run(run.dispatcher, existing = setOf("/x.js", "/gone.js"))
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, duplicates = 1), restored.dispatch(event(), bindings))
        assertEquals(listOf("/gone.js"), restored.launched)
    }

    @Test
    fun aRemovalStartsTheChangeScriptsBeforeDeletingTheBindings() {
        val run = Run(AlarmTriggerDispatcher())
        val bindings = listOf(binding("/x.js", "change"), binding("/y.js"), binding("/z.js", "change", alarmId = "a2"))
        val outcome = run.dispatch(event(type = "change", action = AlarmContract.CHANGE_REMOVE), bindings)
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, removed = 2), outcome)
        assertEquals(listOf("/x.js"), run.launched)
        assertEquals(listOf("a1"), run.removedAlarms)
        // An update keeps the bindings.
        run.dispatch(event(type = "change", occurrence = "a1@3000", action = "update"), bindings)
        assertEquals(listOf("a1"), run.removedAlarms)
    }

    @Test
    fun theRepeatCheckForgetsTheOldestKeys() {
        val dispatcher = AlarmTriggerDispatcher(capacity = 3)
        val run = Run(dispatcher)
        val bindings = listOf(binding("/x.js"))
        (1..4).forEach { run.dispatch(event(occurrence = "a1@$it"), bindings) }
        assertEquals(3, dispatcher.rememberedKeys())
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1), run.dispatch(event(occurrence = "a1@1"), bindings))
        assertEquals(AlarmTriggerDispatcher.Outcome(duplicates = 1), run.dispatch(event(occurrence = "a1@4"), bindings))
    }

    @Test
    fun keysSeparateTheirPartsUnambiguously() {
        val a = AlarmTriggerDispatcher.keyOf(event(occurrence = "a1@1"), "/x.js")
        val b = AlarmTriggerDispatcher.keyOf(event(occurrence = "a1@1ring"), "/x.js")
        assertTrue(a != b)
    }
}
