package org.autojs.autojs.runtime.api.modules.debugging

import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugTarget
import org.autojs.autojs.core.debug.StopReason
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.script.StringScriptSource
import org.autojs.autojs.ui.edit.debug.EditorDebugger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Device acceptance of the script module `debugging` (3-Probe Debugger roadmap P2.5): `waitForAttach` returns false when
 * its timeout ends and true once a frontend attached and ended its configuration, `breakpoint()` stops like a `debugger`
 * statement, the events `attach` / `pause` / `resume` / `detach` run once each on the script's thread after it goes on, and
 * without a target every member degrades safely. Scripts report through system properties named `aj6.p25.*`, so no
 * script text reaches the log.
 * zh-CN: 脚本模块 `debugging` 的设备验收 (3-Probe Debugger 路线图 P2.5): `waitForAttach` 超时返回 false, 前端附加并结束配置后返回 true, `breakpoint()`
 * 像 `debugger` 语句一样停下, `attach` / `pause` / `resume` / `detach` 事件在脚本继续之后于脚本线程上各触发一次, 没有目标时各成员安全降级.
 * 脚本通过名为 `aj6.p25.*` 的系统属性报告结果, 日志中不出现脚本文本.
 */
class DebuggingModuleDeviceTest {

    private val core = DebugCore.instance
    private val leases = ArrayList<AutoCloseable>()
    private val properties = LinkedHashSet<String>()

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        fun stopped(timeoutMs: Long): DebugEvent.Stopped? {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                if (left <= 0) return null
                val event = events.poll(left, TimeUnit.NANOSECONDS) ?: return null
                if (event is DebugEvent.Stopped) return event
            }
        }
    }

    @After
    fun tearDown() {
        properties.forEach { System.clearProperty(it) }
        leases.forEach { it.close() }
    }

    private fun key(name: String) = "aj6.p25.$name".also {
        properties += it
        System.clearProperty(it)
    }

    private fun awaitProperty(key: String, timeoutMs: Long = 20_000): String {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            System.getProperty(key)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("$key was not set within $timeoutMs ms")
    }

    private fun run(name: String, script: String): Int =
        AutoJs.instance.scriptEngineService.execute(StringScriptSource(name, script), ExecutionConfig()).id

    private fun target(executionId: Int): DebugTarget {
        val target = core.awaitTarget(10_000) { it.executionId == executionId }
        assertNotNull("no target for the execution", target)
        return target!!
    }

    // Records the events in the order the script sees them, then reports after its queue ran.
    // zh-CN: 按脚本看到的顺序记录事件, 在其队列执行完之后报告.
    private fun eventsScript(stage: String, result: String) = """
        var events = [];
        debugging.on('attach', function (info) { events.push('attach:' + info.frontend); });
        debugging.on('detach', function () { events.push('detach'); });
        debugging.on('pause', function (e) { events.push('pause:' + e.reason + ':' + typeof e.threadName); });
        debugging.on('resume', function () { events.push('resume'); });
        var early = debugging.waitForAttach(300);
        java.lang.System.setProperty('$stage', 'waiting');
        var attached = debugging.waitForAttach(20000);
        var isAttached = debugging.isAttached();
        debugging.breakpoint();
        setTimeout(function () {
            java.lang.System.setProperty('$result', [early, attached, isAttached, events.join(',')].join('|'));
        }, 800);
    """.trimIndent()

    @Test
    fun waitForAttachWaitsForTheConfigurationAndTheEventsRunOnceEach() {
        leases += core.enableDebugging()
        val stage = key("events.stage")
        val result = key("events.result")
        val target = target(run("p25-events", eventsScript(stage, result)))
        awaitProperty(stage)

        val frontend = Recorder("p25-remote")
        val session = target.attach(frontend)
        // Not ready before configurationDone: the script must not reach its breakpoint yet.
        // zh-CN: configurationDone 之前尚未就绪: 脚本此时不能走到断点.
        assertEquals(null, frontend.stopped(600))
        session.configurationDone()
        val stopped = frontend.stopped(10_000)
        assertNotNull("no stop at debugging.breakpoint()", stopped)
        assertEquals(StopReason.DEBUGGER_STATEMENT, stopped!!.reason)
        session.resume()
        session.detach()

        assertEquals("false|true|true|attach:remote,pause:debugger_statement:string,resume,detach", awaitProperty(result))
    }

    @Test
    fun theEditorIsReportedAsTheEditorFrontend() {
        leases += core.enableDebugging()
        val stage = key("editor.stage")
        val result = key("editor.result")
        val target = target(run("p25-editor", eventsScript(stage, result)))
        awaitProperty(stage)

        val frontend = Recorder(EditorDebugger.LABEL)
        val session = target.attach(frontend)
        session.configurationDone()
        assertNotNull(frontend.stopped(10_000))
        session.resume()
        session.detach()

        assertEquals("false|true|true|attach:editor,pause:debugger_statement:string,resume,detach", awaitProperty(result))
    }

    @Test
    fun withoutATargetEveryMemberDegradesSafely() {
        // A target exists only for scripts started while debugging is on (the plugin may hold a lease on this device).
        // zh-CN: 只有调试开启时开始的脚本才有目标 (本设备上插件可能持有租约).
        assumeFalse("debugging is on (a lease is held)", core.isEnabled)
        val result = key("none.result")
        run(
            "p25-none",
            """
            var t0 = Date.now();
            var timed = debugging.waitForAttach(300);
            var waited = Date.now() - t0;
            var unlimited = debugging.waitForAttach();
            var attached = debugging.isAttached();
            debugging.breakpoint();
            var handle = debugging.once('pause', function () { });
            handle.off();
            debugging.off();
            java.lang.System.setProperty('$result', [timed, waited >= 250, unlimited, attached, handle.event].join('|'));
            """.trimIndent(),
        )
        assertEquals("false|true|false|false|pause", awaitProperty(result))
    }

    @Test
    fun invalidArgumentsThrow() {
        val result = key("args.result")
        run(
            "p25-args",
            """
            function name(f) { try { f(); return 'none'; } catch (e) { return e.name; } }
            java.lang.System.setProperty('$result', [
                name(function () { debugging.on('stop', function () { }); }),
                name(function () { debugging.on('pause', 1); }),
                name(function () { debugging.waitForAttach(-1); }),
                name(function () { debugging.off(function () { }, function () { }); }),
            ].join('|'));
            """.trimIndent(),
        )
        assertEquals("RangeError|TypeError|RangeError|TypeError", awaitProperty(result))
    }

}
