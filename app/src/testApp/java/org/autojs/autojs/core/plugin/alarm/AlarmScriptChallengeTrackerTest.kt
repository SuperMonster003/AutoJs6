package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.core.plugin.alarm.AlarmScriptChallengeTracker.Status
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The host side of the `script` dismiss challenge (3-Chime Alarm roadmap P9.2): the rounds the `ring` of such a challenge
 * opens, the counts the `scriptStatus` poll answers, and, replayed the way AlarmTriggerReceiver feeds the tracker, the
 * answers that make the plugin fall back for each condition of the protocol ("no bound script", "the bound scripts did
 * not start", "the bound scripts ended without dismissing", "the host process restarted").
 *
 * zh-CN: `script` 关闭挑战的宿主侧 (3-Chime Alarm 路线图 P9.2): 这种挑战的 `ring` 打开的轮次, `scriptStatus` 轮询应答的计数, 以及按
 * AlarmTriggerReceiver 喂给跟踪器的方式重放时, 让插件因协议各条件退回的应答 ("没有绑定脚本", "绑定脚本没有启动", "绑定脚本结束仍未关闭",
 * "宿主进程重启过").
 */
class AlarmScriptChallengeTrackerTest {

    private fun event(
        type: String = AlarmContract.EVENT_RING,
        occurrence: String = "a1@1000",
        alarmId: String = "a1",
        challenge: String? = AlarmContract.CHALLENGE_SCRIPT,
    ) = AlarmEvent(type = type, kind = AlarmContract.KIND_ALARM, alarmId = alarmId, occurrence = occurrence, firedAt = 1_000L, challenge = challenge)

    private fun binding(script: String, vararg events: String) = AlarmBinding.of("a1", script, events.toList().ifEmpty { null }, null)

    private fun status(running: Int, started: Int, failed: Int) = Status(tracked = true, running = running, started = started, failed = failed)

    /**
     * Feeds one event through the dispatcher and the tracker the way AlarmTriggerReceiver.onEvent does; the starts wait in
     * [posted] (the main thread) until [runPosted] tries them with [start] (an execution id, or null when it fails).
     *
     * zh-CN: 像 AlarmTriggerReceiver.onEvent 那样让一个事件经过分发器与跟踪器; 启动在 [posted] (主线程) 中等待, 直到 [runPosted] 以 [start]
     * (执行 id, 失败时为 null) 尝试它们.
     */
    private class Host(val existing: Set<String> = setOf("/x.js", "/y.js")) {
        var dispatcher = AlarmTriggerDispatcher()
        var tracker = AlarmScriptChallengeTracker()
        val posted = ArrayList<() -> Unit>()
        private var nextId = 100

        fun ring(event: AlarmEvent, bindings: List<AlarmBinding>): AlarmTriggerDispatcher.Outcome {
            val round = tracker.takeIf { AlarmScriptChallengeTracker.tracks(event) && it.open(event) }
            val outcome = dispatcher.dispatch(
                event = event,
                bindings = bindings,
                unlocked = true,
                exists = { it in existing },
                launch = { _ ->
                    round?.expect(event.occurrence)
                    posted += { round?.launched(event.occurrence, start(), finished = false) }
                },
                removeBindings = { 0 },
            )
            round?.missing(event.occurrence, outcome.missing)
            return outcome
        }

        var start: () -> Int? = { nextId++ }

        fun runPosted() {
            posted.toList().forEach { it() }
            posted.clear()
        }

        /** The host process died and a new one answers the poll: nothing in memory. zh-CN: 宿主进程死亡, 由新进程应答轮询: 内存里什么都没有. */
        fun restart() {
            dispatcher = AlarmTriggerDispatcher()
            tracker = AlarmScriptChallengeTracker()
            posted.clear()
        }

        fun poll(occurrence: String = "a1@1000", alarmId: String? = "a1") = tracker.answer(occurrence, alarmId).status
    }

    /**
     * The plugin's decision after a poll (protocol section 4.2, with the reply of chime-p9-host: a `tracked` false host
     * means `ended`); null keeps waiting.
     *
     * zh-CN: 插件在一次轮询之后的判断 (协议第 4.2 节, 采纳 chime-p9-host 的回复: 有 `tracked` false 的宿主记 `ended`); null 表示继续等.
     */
    private fun pluginDecision(answers: List<Status?>): String? {
        val replied = answers.filterNotNull()
        if (replied.isEmpty()) return "unavailable"
        if (replied.sumOf { it.running } > 0) return null
        return if (replied.sumOf { it.started } == 0 && replied.all { it.tracked }) "launchFailed" else "ended"
    }

    /** The plugin's decision from the `ring` answer (protocol section 4.1, items 3 - 5). zh-CN: 插件根据 `ring` 应答的判断 (协议第 4.1 节第 3 - 5 条). */
    private fun ringDecision(outcome: AlarmTriggerDispatcher.Outcome, liveRingListeners: Boolean = false): String? = when {
        outcome.launched + outcome.duplicates > 0 -> null
        outcome.missing > 0 -> "launchFailed"
        liveRingListeners -> null
        else -> "noScript"
    }

    @Test
    fun onlyTheRingOfAScriptChallengeOpensARound() {
        val tracker = AlarmScriptChallengeTracker()
        assertFalse(tracker.open(event(challenge = null)))
        assertFalse(tracker.open(event(challenge = AlarmContract.CHALLENGE_MATH)))
        assertFalse(tracker.open(event(type = AlarmContract.EVENT_DISMISS)))
        assertFalse(tracker.open(event(type = AlarmContract.EVENT_BEFORE_RING)))
        assertEquals(0, tracker.rounds())
        assertTrue(tracker.open(event()))
        assertEquals(1, tracker.rounds())
        // The plugin's JSON carries the challenge of the ring (protocol section 3).
        val parsed = AlarmEvent.fromJson(event().toJson())!!
        assertTrue(AlarmScriptChallengeTracker.tracks(parsed))
        assertFalse(AlarmScriptChallengeTracker.tracks(AlarmEvent.fromJson(event(challenge = null).toJson())!!))
    }

    @Test
    fun countsFollowTheStartsAndTheirEndings() {
        val tracker = AlarmScriptChallengeTracker()
        tracker.open(event())
        assertEquals(status(running = 0, started = 0, failed = 0), tracker.status("a1@1000"))
        tracker.expect("a1@1000")
        tracker.expect("a1@1000")
        tracker.expect("a1@1000")
        // Handed to the main thread, not tried yet: running.
        assertEquals(status(running = 3, started = 0, failed = 0), tracker.status("a1@1000"))
        tracker.launched("a1@1000", 7)
        tracker.launched("a1@1000", null)
        assertEquals(status(running = 2, started = 1, failed = 1), tracker.status("a1@1000"))
        tracker.launched("a1@1000", 8)
        tracker.missing("a1@1000", 2)
        assertEquals(status(running = 2, started = 2, failed = 3), tracker.status("a1@1000"))
        // Any script of the process ends: only the round's own executions count.
        tracker.ended(99)
        tracker.ended(7)
        tracker.ended(7)
        assertEquals(status(running = 1, started = 2, failed = 3), tracker.status("a1@1000"))
        tracker.ended(8)
        assertEquals(status(running = 0, started = 2, failed = 3), tracker.status("a1@1000"))
    }

    @Test
    fun anExecutionThatEndsBeforeItsStartIsRecordedIsNotLeftRunning() {
        val tracker = AlarmScriptChallengeTracker()
        tracker.open(event())
        tracker.expect("a1@1000")
        tracker.expect("a1@1000")
        // The first script ends on its own thread before the main thread records its start ...
        tracker.ended(11)
        tracker.launched("a1@1000", 11)
        // ... and the second reports finished already (AbstractScriptExecution.isFinished).
        tracker.launched("a1@1000", 12, finished = true)
        assertEquals(status(running = 0, started = 2, failed = 0), tracker.status("a1@1000"))
        // Endings heard while nothing is pending are not kept.
        tracker.ended(13)
        tracker.open(event(occurrence = "a1@2000"))
        tracker.expect("a1@2000")
        tracker.launched("a1@2000", 13)
        assertEquals(status(running = 1, started = 1, failed = 0), tracker.status("a1@2000"))
    }

    @Test
    fun thePollAnswersUnknownRoundsAndChanges() {
        val tracker = AlarmScriptChallengeTracker()
        assertEquals(AlarmScriptChallengeTracker.Answer(Status.UNTRACKED, changed = false), tracker.answer("a1@1000", "a1"))
        assertEquals(Status.UNTRACKED, tracker.answer(null, "a1").status)
        tracker.open(event())
        tracker.expect("a1@1000")
        assertEquals(AlarmScriptChallengeTracker.Answer(status(1, 0, 0), changed = true), tracker.answer("a1@1000", "a1"))
        assertEquals(AlarmScriptChallengeTracker.Answer(status(1, 0, 0), changed = false), tracker.answer("a1@1000", null))
        // A round of another alarm counts as unknown.
        assertEquals(Status.UNTRACKED, tracker.answer("a1@1000", "a2").status)
        tracker.launched("a1@1000", 5)
        assertTrue(tracker.answer("a1@1000", "a1").changed)
        tracker.ended(5)
        assertEquals(AlarmScriptChallengeTracker.Answer(status(0, 1, 0), changed = true), tracker.answer("a1@1000", "a1"))
    }

    @Test
    fun theMostRecentRoundsAreKept() {
        val tracker = AlarmScriptChallengeTracker(capacity = 3)
        (1..5).forEach { tracker.open(event(occurrence = "a1@$it")) }
        assertEquals(3, tracker.rounds())
        assertEquals(Status.UNTRACKED, tracker.status("a1@2"))
        assertEquals(status(0, 0, 0), tracker.status("a1@3"))
        // A start whose round was evicted is dropped quietly.
        tracker.expect("a1@1")
        tracker.launched("a1@1", 1)
        tracker.missing("a1@1", 1)
        assertEquals(3, tracker.rounds())
        assertEquals(64, AlarmScriptChallengeTracker.CAPACITY)
    }

    @Test
    fun noBoundScriptFallsBackFromTheRingAnswer() {
        val host = Host()
        // Only a dismiss binding: the ring starts nothing (protocol 4.1 item 2 / 4: noScript, unless a live ring listener waits).
        val outcome = host.ring(event(), listOf(binding("/x.js", "dismiss")))
        assertEquals(AlarmTriggerDispatcher.Outcome(), outcome)
        assertEquals("noScript", ringDecision(outcome))
        assertEquals(null, ringDecision(outcome, liveRingListeners = true))
        assertEquals(status(0, 0, 0), host.poll())
    }

    @Test
    fun aBoundScriptThatIsGoneOrFailsToStartFallsBackAsLaunchFailed() {
        val host = Host(existing = setOf("/x.js"))
        // The file of the only ring binding is gone: decided from the ring answer.
        val gone = host.ring(event(), listOf(binding("/gone.js")))
        assertEquals(AlarmTriggerDispatcher.Outcome(missing = 1), gone)
        assertEquals("launchFailed", ringDecision(gone))
        assertEquals(status(0, 0, 1), host.poll())
        // The file is there but the start fails on the main thread: decided by the first poll.
        host.start = { null }
        val failing = host.ring(event(occurrence = "a1@2000"), listOf(binding("/x.js"), binding("/gone.js")))
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1, missing = 1), failing)
        assertEquals(null, ringDecision(failing))
        assertEquals(status(1, 0, 1), host.poll("a1@2000"))
        assertEquals(null, pluginDecision(listOf(host.poll("a1@2000"))))
        host.runPosted()
        assertEquals(status(0, 0, 2), host.poll("a1@2000"))
        assertEquals("launchFailed", pluginDecision(listOf(host.poll("a1@2000"))))
    }

    @Test
    fun boundScriptsThatEndWithoutDismissingFallBackAsEnded() {
        val host = Host()
        val outcome = host.ring(event(), listOf(binding("/x.js"), binding("/y.js", "ring", "dismiss")))
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 2), outcome)
        assertEquals(null, ringDecision(outcome))
        host.runPosted()
        assertEquals(status(2, 2, 0), host.poll())
        assertEquals(null, pluginDecision(listOf(host.poll())))
        host.tracker.ended(100)
        assertEquals(null, pluginDecision(listOf(host.poll())))
        // The last one ends (or is stopped) and the alarm still rings.
        host.tracker.ended(101)
        assertEquals(status(0, 2, 0), host.poll())
        assertEquals("ended", pluginDecision(listOf(host.poll())))
    }

    @Test
    fun aResentRingKeepsTheRoundAndItsScripts() {
        val host = Host()
        val bindings = listOf(binding("/x.js"))
        host.ring(event(), bindings)
        host.runPosted()
        // The plugin process restarted and resends the ring of the same occurrence: nothing starts again, the round is kept.
        val resent = host.ring(event(), bindings)
        assertEquals(AlarmTriggerDispatcher.Outcome(duplicates = 1), resent)
        assertEquals(null, ringDecision(resent))
        assertEquals(status(1, 1, 0), host.poll())
        assertEquals(1, host.tracker.rounds())
        // A snooze rings again as a new occurrence: a new round, the scripts start again.
        assertEquals(AlarmTriggerDispatcher.Outcome(launched = 1), host.ring(event(occurrence = "a1@2000"), bindings))
        assertEquals(status(1, 0, 0), host.poll("a1@2000"))
        assertEquals(2, host.tracker.rounds())
    }

    @Test
    fun aRestartedHostOrAnOldHostEndTheWait() {
        val host = Host()
        host.ring(event(), listOf(binding("/x.js")))
        host.runPosted()
        // The host process died with its scripts; the poll starts a new one that knows nothing.
        host.restart()
        assertEquals(Status.UNTRACKED, host.poll())
        assertEquals("ended", pluginDecision(listOf(host.poll())))
        // No host answers at all (an old host ignores the request, or the host cannot start): unavailable.
        assertEquals("unavailable", pluginDecision(listOf(null)))
        // One answering host is enough.
        assertEquals("ended", pluginDecision(listOf(null, status(0, 1, 0))))
        assertEquals(null, pluginDecision(listOf(null, status(1, 1, 0))))
    }

    @Test
    fun theRequestAndResultNamesStayLiterals() {
        assertEquals("scriptStatus", AlarmScriptChallengeTracker.REQUEST_SCRIPT_STATUS)
        assertFalse(AlarmScriptChallengeTracker.REQUEST_SCRIPT_STATUS in AlarmContract.REQUESTS)
        assertEquals(
            listOf("tracked", "running", "started", "failed"),
            listOf(
                AlarmScriptChallengeTracker.RESULT_TRACKED,
                AlarmScriptChallengeTracker.RESULT_RUNNING,
                AlarmScriptChallengeTracker.RESULT_STARTED,
                AlarmScriptChallengeTracker.RESULT_FAILED,
            ),
        )
    }
}
