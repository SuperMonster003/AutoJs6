package org.autojs.autojs.core.debug

import android.os.SystemClock
import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Device acceptance of frames, scopes, variables and evaluation of the debug core (3-Probe Debugger ROADMAP P1.5): at a
 * breakpoint a UiObject and a java.util.ArrayList expand, page 3 of a 10 000-item array reads, and a local variable changed
 * by the frontend is what the script reads after it continues; the ids end then.
 * zh-CN: 调试核心帧, 作用域, 变量与求值的设备验收 (3-Probe Debugger ROADMAP P1.5): 在断点处展开 UiObject 与 java.util.ArrayList, 读取一万项数组的第 3 页,
 * 前端修改的局部变量在继续之后被脚本读到; 此时 id 作废.
 */
class DebugInspectionDeviceTest {

    private class Recorder(override val label: String) : DebugFrontend {
        val events = LinkedBlockingQueue<DebugEvent>()
        override fun onEvent(event: DebugEvent) {
            events += event
        }

        inline fun <reified T : DebugEvent> await(timeoutMs: Long = 10_000, predicate: (T) -> Boolean = { true }): T {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (true) {
                val left = deadline - System.nanoTime()
                val event = events.poll(left.coerceAtLeast(0), TimeUnit.NANOSECONDS)
                    ?: throw AssertionError("no matching ${T::class.simpleName} within $timeoutMs ms")
                if (event is T && predicate(event)) return event
            }
        }
    }

    private class Targets : DebugCoreListener {
        val registered = LinkedBlockingQueue<DebugTarget>()
        override fun onTargetRegistered(target: DebugTarget) {
            registered += target
        }

        fun take(executionId: Int): DebugTarget {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                val target = registered.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (target.executionId == executionId) return target
            }
            throw AssertionError("execution $executionId got no target event")
        }
    }

    private class Run(val execution: ScriptExecution, val done: CountDownLatch, val failure: AtomicReference<Throwable>) {

        fun <T> awaitProperty(key: String): T {
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                @Suppress("UNCHECKED_CAST")
                ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
                failure.get()?.let { throw AssertionError("script failed before $key", it) }
                Thread.sleep(20)
            }
            throw AssertionError("script did not publish $key")
        }

        fun finish() {
            assertTrue("script did not end", done.await(10, TimeUnit.SECONDS))
            failure.get()?.let { throw AssertionError("script failed", it) }
        }

        fun stop() {
            (execution.engine as? RhinoJavaScriptEngine)?.takeIf { !it.isDestroyed }?.forceStop()
        }
    }

    private fun start(name: String, script: String): Run {
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                failure.set(e)
                done.countDown()
            }
        }
        val execution = AutoJs.instance.scriptEngineService.execute(StringScriptSource(name, script), listener, ExecutionConfig())
        return Run(execution, done, failure)
    }

    // Every named child, page by page. zh-CN: 逐页取出全部具名子项.
    private fun DebugSession.allNamed(reference: Int): Map<String, DebugVariable> {
        val out = LinkedHashMap<String, DebugVariable>()
        var start = 0
        while (true) {
            val page = variables(reference, VariablesFilter.NAMED, start, DebugInspector.MAX_PAGE)
            page.forEach { out[it.name] = it }
            if (page.size < DebugInspector.MAX_PAGE) return out
            start += page.size
        }
    }

    private fun quoted(text: String) = DebugValueFormatter.quoted(text)

    @Test
    fun expandValuesReadAPageAndChangeALocalVariable() {
        val targets = Targets()
        val lease = DebugCore.instance.enableDebugging(targets)
        val run = start("p15-inspect", MAIN)
        try {
            val target = targets.take(run.execution.id)
            val gate = run.awaitProperty<CountDownLatch>("p15.gate")
            val frontend = Recorder("device")
            val session = target.attach(frontend)
            val line = session.setBreakpoints(target.sourceName, listOf(BreakpointRequest(BREAK_LINE))).single()
            assertTrue("the breakpoint was not verified", line.verified)
            gate.countDown()

            val stopped = frontend.await<DebugEvent.Stopped>()
            assertEquals(StopReason.BREAKPOINT, stopped.reason)
            assertEquals(BREAK_LINE, stopped.line)
            val frames = session.stackFrames(stopped.threadId)
            assertEquals("work", frames.frames.first().functionName)
            val top = frames.frames.first().id
            val scopes = session.scopes(top)
            assertEquals(DebugScopeKind.LOCALS, scopes.first().kind)
            val local = scopes.first().variablesReference
            val locals = session.variables(local, VariablesFilter.NAMED).associateBy { it.name }
            assertEquals("1", locals.getValue("x").value)
            Log.i(TAG, "PASS frames total=${frames.totalFrames} scopes=${scopes.size}")

            // A UiObject: its bean properties, read through its getters. zh-CN: UiObject: 通过 getter 读取的 bean 属性.
            var begin = SystemClock.elapsedRealtime()
            val ui = session.evaluate("ui", top, EvaluateContext.WATCH)
            assertEquals("org.autojs.autojs.core.automator.UiObject", ui.type)
            assertTrue("the UiObject does not expand", ui.variablesReference > 0)
            val members = session.allNamed(ui.variablesReference)
            val uiMillis = SystemClock.elapsedRealtime() - begin
            assertEquals(quoted("p15-text"), members.getValue("text").value)
            assertEquals(quoted("android.widget.Button"), members.getValue("className").value)
            assertTrue("too few members: ${members.size}", members.size > 10)
            Log.i(TAG, "PASS uiobject members=${members.size} ms=$uiMillis")

            // A java.util.ArrayList: its size, then its elements. zh-CN: java.util.ArrayList: 先 size, 再元素.
            val list = session.evaluate("list", top, EvaluateContext.WATCH)
            assertEquals(3, list.indexedVariables)
            val items = session.variables(list.variablesReference)
            assertEquals(listOf("size", "0", "1", "2"), items.map { it.name })
            assertEquals(listOf("3", quoted("item0"), quoted("item1"), quoted("item2")), items.map { it.value })
            assertEquals("list.get(2)", items[3].evaluateName)
            Log.i(TAG, "PASS arraylist size=${list.indexedVariables}")

            // Page 3 of a 10 000-item array. zh-CN: 一万项数组的第 3 页.
            begin = SystemClock.elapsedRealtime()
            val big = session.evaluate("big", top, EvaluateContext.WATCH)
            assertEquals(10_000, big.indexedVariables)
            val page3 = session.variables(big.variablesReference, VariablesFilter.INDEXED, 200, 100)
            val pageMillis = SystemClock.elapsedRealtime() - begin
            assertEquals((200 until 300).map { it.toString() }, page3.map { it.name })
            assertEquals((200 until 300).map { (it * 3).toString() }, page3.map { it.value })
            Log.i(TAG, "PASS array-page3 first=${page3.first().name} last=${page3.last().name} ms=$pageMillis")

            // Change x; the script reads the new value after it continues. zh-CN: 修改 x; 脚本继续后读到新值.
            assertEquals("42", session.setVariable(local, "x", "6 * 7").value)
            session.resume()
            val read = run.awaitProperty<Any>("p15.x")
            assertEquals(42, (read as Number).toInt())
            // The script waits at its end gate, so the target is still there: the ids of the stop ended when it continued.
            // zh-CN: 脚本停在结尾的闸门处, 目标仍在: 本次停下的 id 在继续时已作废.
            val end = run.awaitProperty<CountDownLatch>("p15.end")
            val ended = assertThrows(DebugException::class.java) { session.variables(ui.variablesReference) }.error
            assertEquals(DebugError.NO_SUCH_REFERENCE, ended)
            assertFalse(session.threads().any { it.state == DebugThreadState.STOPPED })
            end.countDown()
            run.finish()
            Log.i(TAG, "PASS set-variable read=${read.toInt()} after-continue=${ended.name}")
        } finally {
            run.stop()
            lease.close()
        }
    }

    private companion object {

        const val TAG = "DebugInspectionDeviceTest"

        // The breakpoint is at line 15, in work(). zh-CN: 断点在第 15 行, 位于 work() 中.
        const val BREAK_LINE = 15

        val MAIN = """
            var gate = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p15.gate", gate);
            gate.await();
            var node = android.view.accessibility.AccessibilityNodeInfo.obtain();
            node.setText("p15-text");
            node.setClassName("android.widget.Button");
            var ui = new org.autojs.autojs.core.automator.UiObject(node);
            var list = new java.util.ArrayList();
            for (var i = 0; i < 3; i++) list.add("item" + i);
            var big = [];
            for (var j = 0; j < 10000; j++) big.push(j * 3);
            function work(n) {
                var x = n;
                var done = false;
                runtime.putProperty("p15.x", x);
            }
            work(1);
            var end = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("p15.end", end);
            end.await();
        """.trimIndent() + Char(10)

    }

}
