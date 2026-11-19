package org.autojs.autojs.pluginclient

import com.google.gson.JsonObject
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.pluginclient.RemoteScriptLifecycle.Companion.COMMAND_RERUN
import org.autojs.autojs.pluginclient.RemoteScriptLifecycle.Companion.COMMAND_RUN
import org.autojs.autojs.pluginclient.RemoteScriptLifecycle.Companion.COMMAND_RUN_PROJECT
import org.autojs.autojs.pluginclient.RemoteScriptLifecycle.Companion.COMMAND_SCRIPT_RUN
import org.autojs.autojs.pluginclient.RemoteScriptLifecycle.Companion.NOT_STARTED
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.ScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * JetBrains plugin roadmap P7.4: the `script.lifecycle` events of the dev connection (start, success, error, stop, rerun order,
 * the race of a short script, only connections that declared the feature, closed connections, `script.list`).
 * zh-CN: JetBrains 插件路线图 P7.4: 开发连接的 `script.lifecycle` 事件 (开始, 成功, 出错, 停止, 重新运行的顺序, 短脚本的竞态, 只发给声明了能力的连接,
 * 关闭的连接, `script.list`).
 */
class RemoteScriptLifecycleTest {

    private class FakePeer(private val declares: Boolean = true) : RemoteScriptLifecycle.Peer {
        val events = ArrayList<JsonObject>()
        override fun acceptsScriptLifecycle() = declares
        override fun writeScriptEvent(data: JsonObject) {
            events += data
        }

        /** "started 7 a.js run @1010", "ended 7 a.js run success 3000ms @4010". */
        fun lines() = events.map { e ->
            val execution = e["executionId"].let { if (it.isJsonNull) "null" else it.asInt.toString() }
            val head = "${e["event"].asString} $execution ${e["id"].asString} ${e["command"].asString}"
            if (e["event"].asString == "started") "$head @${e["ts"].asLong}"
            else "$head ${e["reason"].asString} ${e["durationMs"].asLong}ms @${e["ts"].asLong}"
        }
    }

    private class FakeExecution(private val id: Int) : ScriptExecution {
        override fun getEngine(): ScriptEngine<out ScriptSource>? = null
        override fun getSource(): ScriptSource? = null
        override fun getListener(): ScriptExecutionListener? = null
        override fun getConfig(): ExecutionConfig? = null
        override fun getId() = id
    }

    /** Stands for ScriptEngineService and its global listeners. zh-CN: 代替 ScriptEngineService 及其全局监听器. */
    private class Harness {
        var now = 1_000L
        val known = HashSet<Int>()
        val registered = ArrayList<ScriptExecutionListener>()
        val lifecycle = RemoteScriptLifecycle(
            isKnown = { it in known },
            register = { registered += it },
            nameOf = { "\$remote/s${it.id}.js" },
            clock = { now },
        )

        /** Launches execution [executionId] for [peer]; [inside] runs on "the script thread" before the launch returns. */
        fun run(peer: FakePeer?, id: String, executionId: Int, command: String = COMMAND_RUN, inside: () -> Unit = {}): ScriptExecution? =
            lifecycle.launch(peer, id, command) {
                known += executionId
                inside()
                FakeExecution(executionId)
            }

        fun start(executionId: Int) = lifecycle.listener.onStart(FakeExecution(executionId))

        fun succeed(executionId: Int) {
            lifecycle.listener.onSuccess(FakeExecution(executionId), null)
            known -= executionId
        }

        fun fail(executionId: Int, e: Throwable) {
            lifecycle.listener.onException(FakeExecution(executionId), e)
            known -= executionId
        }
    }

    @Test
    fun startedThenSucceeded() {
        val h = Harness()
        val peer = FakePeer()
        val execution = h.run(peer, "D:\\demo\\main.js", 7)
        assertEquals(7, execution!!.id)
        assertEquals("nothing before the script starts", emptyList<String>(), peer.lines())
        h.now += 10
        h.start(7)
        h.now += 3_000
        h.succeed(7)
        assertEquals(listOf("started 7 D:\\demo\\main.js run @1010", "ended 7 D:\\demo\\main.js run success 3000ms @4010"), peer.lines())
        val ended = peer.events[1]
        assertEquals("\$remote/s7.js", ended["name"].asString)
        assertFalse("no error on success", ended.has("error"))
        assertEquals(0, h.lifecycle.size)
    }

    @Test
    fun errorCarriesTheFirstLineOfTheMessage() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.start(1)
        h.now += 5
        h.fail(1, RuntimeException("\n  ReferenceError: \"x\" is not defined. (a.js#3)\n\tat a.js:3"))
        assertEquals("ended 1 a.js run error 5ms @1005", peer.lines()[1])
        assertEquals("ReferenceError: \"x\" is not defined. (a.js#3)", peer.events[1]["error"].asString)
    }

    @Test
    fun anInterruptionOrARequestedStopIsStopped() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.run(peer, "b.js", 2)
        h.start(1)
        h.start(2)
        h.fail(1, RuntimeException(ScriptInterruptedException()))
        h.lifecycle.stopRequested(2)
        h.fail(2, IllegalStateException("torn down"))
        assertEquals(listOf("ended 1 a.js run stopped", "ended 2 b.js run stopped"), peer.lines().filter { it.startsWith("ended") }.map { it.substringBefore(" 0ms") })
        assertFalse(peer.events.any { it.has("error") })
    }

    @Test
    fun rerunSendsTheOldEndBeforeTheNewStart() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.start(1)
        // rerun: stop the old one, then run again; the new script starts before the old thread winds down.
        // zh-CN: rerun: 先停止旧的, 再运行; 新脚本在旧线程收尾之前就开始了.
        h.lifecycle.stopRequested(1)
        h.now += 100
        h.run(peer, "a.js", 2, COMMAND_RERUN)
        h.now += 20
        h.start(2)
        h.now += 30
        h.fail(1, ScriptInterruptedException())
        h.now += 1_000
        h.succeed(2)
        assertEquals(
            listOf(
                "started 1 a.js run @1000",
                "ended 1 a.js run stopped 120ms @1120",
                "started 2 a.js rerun @1120",
                "ended 2 a.js rerun success 1030ms @2150",
            ),
            peer.lines(),
        )
    }

    @Test
    fun rerunAfterTheOldOneEndedKeepsTheNaturalOrder() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.start(1)
        h.lifecycle.stopRequested(1)
        h.fail(1, ScriptInterruptedException())
        h.run(peer, "a.js", 2, COMMAND_RERUN)
        h.start(2)
        assertEquals(listOf("started 1", "ended 1", "started 2"), peer.lines().map { it.split(' ').take(2).joinToString(" ") })
    }

    @Test
    fun aScriptThatEndedBeforeItsLaunchReturnedStillGetsItsPair() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "short.js", 3) {
            h.start(3)
            h.now += 4
            h.succeed(3)
        }
        assertEquals(listOf("started 3 short.js run @1000", "ended 3 short.js run success 4ms @1004"), peer.lines())
        assertEquals(0, h.lifecycle.size)
    }

    @Test
    fun aScriptThatStartedBeforeItsLaunchReturnedKeepsItsStartTime() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 4) {
            h.start(4)
            h.now += 50
        }
        assertEquals(listOf("started 4 a.js run @1000"), peer.lines())
        h.now += 10
        h.succeed(4)
        assertEquals("ended 4 a.js run success 60ms @1060", peer.lines()[1])
    }

    @Test
    fun aShortScriptThatFailedBeforeItStartedGetsStartedThenEnded() {
        val h = Harness()
        val peer = FakePeer()
        // Engine creation failed (e.g. TypeScript compilation): onException without onStart.
        // zh-CN: 引擎创建失败 (例如 TypeScript 编译出错): 没有 onStart 的 onException.
        h.run(peer, "bad.ts", 5) { h.fail(5, RuntimeException("TS2304: Cannot find name 'x'.")) }
        assertEquals(listOf("started 5 bad.ts run @1000", "ended 5 bad.ts run error 0ms @1000"), peer.lines())
        h.run(peer, "late.ts", 6)
        h.now += 7
        h.fail(6, RuntimeException("compile"))
        assertEquals(listOf("started 6 late.ts run @1007", "ended 6 late.ts run error 0ms @1007"), peer.lines().drop(2))
    }

    @Test
    fun eventsOfOtherExecutionsAreNeverReported() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1) {
            // Another script (started on the device) runs while the launch is in progress. zh-CN: 启动期间设备上另一个脚本在运行.
            h.start(99)
            h.succeed(99)
        }
        h.start(98)
        h.succeed(98)
        assertEquals(emptyList<String>(), peer.lines())
        assertEquals(1, h.lifecycle.size)
    }

    @Test
    fun onlyConnectionsThatDeclaredTheFeatureAreTrackedAndOnlyTheStarterHearsTheEvents() {
        val h = Harness()
        val legacy = FakePeer(declares = false)
        val ide = FakePeer()
        val other = FakePeer()
        assertEquals(1, h.run(legacy, "a.js", 1)!!.id)
        assertEquals("a connection without the feature is not tracked", 0, h.lifecycle.size)
        assertEquals("no global listener for it", 0, h.registered.size)
        assertEquals(2, h.run(null, "b.js", 2)!!.id)
        h.run(ide, "c.js", 3)
        listOf(1, 2, 3).forEach { h.start(it); h.succeed(it) }
        assertEquals(emptyList<String>(), legacy.lines())
        assertEquals(emptyList<String>(), other.lines())
        assertEquals(listOf("started 3", "ended 3"), ide.lines().map { it.split(' ').take(2).joinToString(" ") })
    }

    @Test
    fun theGlobalListenerIsRegisteredOnce() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.run(peer, "b.js", 2, COMMAND_RUN_PROJECT)
        h.run(FakePeer(), "c.js", 3, COMMAND_SCRIPT_RUN)
        assertEquals(1, h.registered.size)
        assertSame(h.lifecycle.listener, h.registered[0])
    }

    @Test
    fun aClosedConnectionHearsNothingAndItsRecordsEndWithTheirScripts() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.start(1)
        h.lifecycle.connectionClosed(peer)
        h.succeed(1)
        assertEquals(listOf("started 1 a.js run @1000"), peer.lines())
        assertEquals(0, h.lifecycle.size)
    }

    @Test
    fun scriptListShowsRunningScriptsAndHandsOverThoseOfClosedConnections() {
        val h = Harness()
        val ide = FakePeer()
        val second = FakePeer()
        val legacy = FakePeer(declares = false)
        h.run(ide, "a.js", 1)
        h.start(1)
        h.run(ide, "p", 2, COMMAND_RUN_PROJECT)

        val own = h.lifecycle.list(ide)["scripts"].asJsonArray.map { it.asJsonObject }
        assertEquals(listOf(1, 2), own.map { it["executionId"].asInt })
        assertEquals(listOf("a.js", "p"), own.map { it["id"].asString })
        assertEquals(listOf(COMMAND_RUN, COMMAND_RUN_PROJECT), own.map { it["command"].asString })
        assertEquals(1_000L, own[0]["startedAt"].asLong)
        assertFalse("not started yet", own[1].has("startedAt"))
        assertTrue(own.all { it["own"].asBoolean })
        assertTrue(h.lifecycle.list(second)["scripts"].asJsonArray.none { it.asJsonObject["own"].asBoolean })

        // The IDE reconnects as a new connection: it takes the scripts of the closed one over.
        // zh-CN: IDE 以新连接重新连上: 它接管已关闭连接的脚本.
        h.lifecycle.connectionClosed(ide)
        assertTrue("a connection without the feature only lists", h.lifecycle.list(legacy)["scripts"].asJsonArray.none { it.asJsonObject["own"].asBoolean })
        assertTrue(h.lifecycle.list(second)["scripts"].asJsonArray.all { it.asJsonObject["own"].asBoolean })
        h.succeed(1)
        h.start(2)
        h.succeed(2)
        assertEquals(listOf("ended 1", "started 2", "ended 2"), second.lines().map { it.split(' ').take(2).joinToString(" ") })
        assertEquals(emptyList<String>(), legacy.lines())
        assertEquals(0, h.lifecycle.list(second)["scripts"].asJsonArray.size())
    }

    @Test
    fun aLaunchWithoutAnExecutionIsASingleEndedWithoutExecutionId() {
        val h = Harness()
        val peer = FakePeer()
        val none = h.lifecycle.launch(peer, "a.py", COMMAND_RUN) { null }
        assertEquals(null, none)
        try {
            h.lifecycle.launch(peer, "p", COMMAND_RUN_PROJECT) { throw IllegalArgumentException("main script does not exist") }
            fail("the failure is thrown on")
        } catch (e: IllegalArgumentException) {
            assertEquals("main script does not exist", e.message)
        }
        assertEquals(listOf("ended null a.py run error 0ms @1000", "ended null p run_project error 0ms @1000"), peer.lines())
        assertEquals(NOT_STARTED, peer.events[0]["error"].asString)
        assertEquals("main script does not exist", peer.events[1]["error"].asString)
        assertTrue(peer.events[0]["executionId"].isJsonNull)
    }

    @Test
    fun anExecutionThatWillNeverRunEndsAtOnce() {
        val h = Harness()
        val peer = FakePeer()
        // Its start never came, ScriptEngineService no longer has it. zh-CN: 其启动从未到来, ScriptEngineService 已没有它.
        h.lifecycle.launch(peer, "a.js", COMMAND_RUN) { FakeExecution(8) }
        assertEquals(listOf("started 8 a.js run @1000", "ended 8 a.js run error 0ms @1000"), peer.lines())
        assertEquals(NOT_STARTED, peer.events[1]["error"].asString)
        assertEquals(0, h.lifecycle.size)
    }

    @Test
    fun stopAllMarksTheStartedScripts() {
        val h = Harness()
        val peer = FakePeer()
        h.run(peer, "a.js", 1)
        h.run(peer, "b.js", 2)
        h.start(1)
        h.lifecycle.stopAllRequested()
        h.fail(1, IllegalStateException("plugin engine closed"))
        h.fail(2, IllegalStateException("compile"))
        assertEquals(listOf("ended 1 a.js run stopped", "ended 2 b.js run error"), peer.lines().filter { it.startsWith("ended") }.map { it.substringBefore(" 0ms") })
    }

    @Test
    fun reasonsAndSummaries() {
        assertEquals("success", RemoteScriptLifecycle.reasonOf(null, true))
        assertEquals("stopped", RemoteScriptLifecycle.reasonOf(InterruptedException(), false))
        assertEquals("error", RemoteScriptLifecycle.reasonOf(RuntimeException(), false))
        assertEquals("RuntimeException", RemoteScriptLifecycle.summaryOf(RuntimeException(" \n ")))
        assertEquals(RemoteScriptLifecycle.MAX_ERROR_LENGTH, RemoteScriptLifecycle.summaryOf(RuntimeException("x".repeat(1000))).length)
    }
}
