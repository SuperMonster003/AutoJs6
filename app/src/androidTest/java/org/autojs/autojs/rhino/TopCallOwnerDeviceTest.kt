package org.autojs.autojs.rhino

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * A top call runs for the engine that made its scope (3-Probe Debugger Q35 (a)): of two UI scripts on the main thread, each
 * gets its own engine in its ui.post / ui.run / runOnUiThread callbacks and in its View listeners, not the engine of the
 * newest UI script. Also the cost of a top call (ROADMAP T41 measurement), before and after the change.
 * zh-CN: 顶层调用按创建其作用域的引擎运行 (3-Probe Debugger Q35 (a)): 主线程上的两个 UI 脚本, 在各自的 ui.post / ui.run / runOnUiThread 回调与 View
 * 监听器中都得到自己的引擎, 而不是最新 UI 脚本的引擎. 另测顶层调用的耗时 (改动前后对比).
 */
class TopCallOwnerDeviceTest {

    private class Run(val execution: ScriptExecution, val done: CountDownLatch, val failure: AtomicReference<Throwable>) {
        val engine: RhinoJavaScriptEngine get() = execution.engine as RhinoJavaScriptEngine

        fun <T> awaitProperty(key: String): T {
            val deadline = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < deadline) {
                @Suppress("UNCHECKED_CAST")
                ((execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty(key) as T?)?.let { return it }
                failure.get()?.let { throw AssertionError("script failed before $key", it) }
                Thread.sleep(20)
            }
            throw AssertionError("script did not publish $key")
        }

        fun end() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            (execution.engine as? RhinoJavaScriptEngine)?.let { engine ->
                (engine.getTag("activity") as? Activity)?.let { activity -> instrumentation.runOnMainSync { activity.finish() } }
                if (!done.await(5, TimeUnit.SECONDS) && !engine.isDestroyed) engine.forceStop()
            }
        }
    }

    private fun start(name: String, script: String): Run {
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = done.countDown()
            override fun onException(execution: ScriptExecution, e: Throwable) {
                // An error from another thread ends the script through an interrupt: when the script thread is still running
                // then (not yet idle in its looper), it ends with an interrupt-derived exception, while the engine keeps the error
                // itself, as the service reports it.
                // zh-CN: 其他线程的错误经中断结束脚本: 如果此时脚本线程仍在运行 (尚未在其 looper 中空闲), 它以中断派生的异常结束, 而引擎保留了错误本身,
                // 服务上报的也是它.
                failure.set(execution.engine?.uncaughtException ?: e)
                done.countDown()
            }
        }
        // From the application context a second start of the same activity in the same task only brings the task to front;
        // a task of its own keeps both UI scripts alive on the main thread, as when they are started from the editor.
        // zh-CN: 从应用 Context 在同一任务中再次启动同一活动只会把任务调到前台; 各用一个任务, 两个 UI 脚本便同时在主线程上存活, 与从编辑器启动时相同.
        val config = ExecutionConfig().apply { intentFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK }
        return Run(AutoJs.instance.scriptEngineService.execute(StringScriptSource(name, script), listener, config), done, failure)
    }

    @Test
    fun twoUiScriptsEachGetTheirOwnCallbacks() {
        val first = start("q35-first", UI_SCRIPT)
        val second: Run
        try {
            first.awaitProperty<Boolean>("q35.ready")
            second = start("q35-second", UI_SCRIPT)
        } catch (e: Throwable) {
            first.end()
            throw e
        }
        try {
            second.awaitProperty<Boolean>("q35.ready")
            // The second script entered the main thread last, so its binding is the current one there.
            // zh-CN: 第二个脚本最后进入主线程, 因此主线程当前是它的绑定.
            for (run in listOf(first, second, first)) {
                val seen = trigger(run)
                // A View got in a Java thread of the script is wrapped by the script (Q36), with its attr / on extensions.
                // zh-CN: 脚本的 Java 线程中取得的 View 由脚本包装 (Q36), 带 attr / on 等扩展.
                assertEquals("a View in a Java thread of the script", "function", seen.remove(ATTR))
                val engines = seen.mapValues { (_, engine) -> if (engine === run.engine) "own" else engine.toString() }
                assertEquals("callbacks of ${run.execution.id}", KEYS.associateWith { "own" }, engines)
            }
            Log.i(TAG, "PASS q35-two-ui-scripts callbacks=${KEYS.size}")
        } finally {
            second.end()
            first.end()
        }
    }

    /**
     * A Java interface object made in a callback of the earlier UI script belongs to that script: when it throws on the UI
     * thread, the earlier script ends with the error and the newer UI script keeps running.
     * zh-CN: 较早的 UI 脚本在回调中创建的 Java 接口对象属于该脚本: 它在 UI 线程上抛出异常时, 较早的脚本带着该异常结束, 较新的 UI 脚本继续运行.
     */
    @Test
    fun anErrorInACallbackEndsItsOwnScript() {
        val first = start("q35-first", UI_SCRIPT)
        val second: Run
        try {
            first.awaitProperty<Boolean>("q35.ready")
            second = start("q35-second", UI_SCRIPT)
        } catch (e: Throwable) {
            first.end()
            throw e
        }
        try {
            second.awaitProperty<Boolean>("q35.ready")
            first.awaitProperty<java.util.concurrent.BlockingQueue<Any>>("q35.fail").put(Unit)
            val firstEnded = first.done.await(10, TimeUnit.SECONDS)
            val secondEnded = second.done.await(1, TimeUnit.SECONDS)
            Log.i(TAG, "RESULT q35-error firstEnded=$firstEnded secondEnded=$secondEnded firstError=${describe(first.failure.get())} secondError=${describe(second.failure.get())}")
            assertTrue("the earlier script ends with its error", firstEnded && describe(first.failure.get()).contains("q35-error"))
            assertTrue("the newer script keeps running", !secondEnded)
            Log.i(TAG, "PASS q35-error-ends-own-script")
        } finally {
            second.end()
            first.end()
        }
    }

    /**
     * A Java interface object made in a Java thread of the script belongs to the script (Q36): when it throws on the UI
     * thread, the script ends with the error instead of running on as if nothing happened.
     * zh-CN: 在脚本的 Java 线程中创建的 Java 接口对象属于该脚本 (Q36): 它在 UI 线程上抛出异常时, 脚本带着该异常结束, 而不是若无其事地继续运行.
     */
    @Test
    fun anErrorOfAJavaThreadObjectEndsItsScript() {
        val run = start("q36-error", JAVA_THREAD_ERROR_SCRIPT)
        try {
            val ended = run.done.await(10, TimeUnit.SECONDS)
            Log.i(TAG, "RESULT q36-error ended=$ended error=${describe(run.failure.get())}")
            assertTrue("the script ends with the error", ended && describe(run.failure.get()).contains("q36-error"))
            Log.i(TAG, "PASS q36-error-ends-script")
        } finally {
            run.end()
        }
    }

    private fun describe(e: Throwable?) = generateSequence(e) { it.cause }.take(5).joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message}" }

    // Lets the script post its callbacks, then clicks its button from the main thread.
    // zh-CN: 让脚本投递回调, 然后在主线程上点击其按钮.
    private fun trigger(run: Run): MutableMap<String, Any> {
        val seen = run.awaitProperty<ConcurrentHashMap<String, Any>>("q35.seen")
        seen.clear()
        run.awaitProperty<java.util.concurrent.BlockingQueue<Any>>("q35.rounds").put(Unit)
        awaitKeys(seen, listOf("post", "run", "runOnUiThread", "javaThread", ATTR))
        val button = run.awaitProperty<View>("q35.btn")
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            button.performClick()
            button.performLongClick()
        }
        awaitKeys(seen, KEYS)
        return HashMap(seen)
    }

    private fun awaitKeys(seen: Map<String, Any>, keys: List<String>) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!seen.keys.containsAll(keys)) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("callbacks ran: ${seen.keys}, expected $keys")
            Thread.sleep(10)
        }
    }

    /**
     * Calls a function of a script from a thread outside it, as top calls: once with no engine bound to the Context of that
     * thread (a Java thread of Q36, the engine is bound for each call), once with the engine of the function bound (the
     * thread of the script itself). Prints the nanoseconds per call; compare the builds before and after Q35.
     * zh-CN: 从脚本之外的线程以顶层调用方式调用脚本的函数: 一次该线程的 Context 未绑定引擎 (Q36 的 Java 线程, 每次调用时绑定), 一次已绑定函数所属的引擎
     * (脚本自己的线程). 输出每次调用的纳秒数; 对比 Q35 前后的构建.
     */
    @Test
    fun topCallCost() {
        val run = start("q35-bench", BENCH_SCRIPT)
        try {
            val function = run.awaitProperty<Function>("bench.fn")
            val engine = run.engine
            val cx = engine.context.factory.enterContext() as AutoJsContext
            try {
                val scope = function.declarationScope
                val args = arrayOf<Any?>(1)
                fun measure(): Double {
                    val rounds = DoubleArray(ROUNDS + 1)
                    for (round in rounds.indices) {
                        val start = System.nanoTime()
                        repeat(CALLS) { function.call(cx, scope, engine.scriptable, args) }
                        rounds[round] = (System.nanoTime() - start).toDouble() / CALLS
                    }
                    return rounds.drop(1).sorted()[ROUNDS / 2]
                }
                assertEquals(2.0, Context.toNumber(function.call(cx, scope, engine.scriptable, args)), 0.0)
                val unbound = measure()
                cx.bind(engine) {}
                val bound = try {
                    measure()
                } finally {
                    cx.release(engine)
                }
                Log.i(TAG, "RESULT top-call unboundNsPerCall=%.0f boundNsPerCall=%.0f calls=%d rounds=%d".format(unbound, bound, CALLS, ROUNDS))
                assertTrue(unbound > 0 && bound > 0)
            } finally {
                Context.exit()
            }
        } finally {
            (run.execution.engine as? RhinoJavaScriptEngine)?.runtime?.getProperty("bench.done")?.let { (it as CountDownLatch).countDown() }
            run.end()
        }
    }

    private companion object {

        const val TAG = "TopCallOwnerDeviceTest"
        const val CALLS = 100_000
        const val ROUNDS = 5
        const val ATTR = "javaThreadViewAttr"
        val KEYS = listOf("post", "run", "runOnUiThread", "javaThread", "click", "longClick")

        val UI_SCRIPT = """
            "ui";
            ui.layout(<vertical><button id="btn" text="Q35" /></vertical>);
            var seen = new java.util.concurrent.ConcurrentHashMap();
            var rounds = new java.util.concurrent.LinkedBlockingQueue();
            var btnId = ui.btn.getId();
            function record(key) {
                seen.put(key, org.mozilla.javascript.Context.getCurrentContext().getRhinoJavaScriptEngine() || "none");
            }
            ui.btn.on("click", function () { record("click"); });
            ui.btn.setOnLongClickListener(new android.view.View.OnLongClickListener({
                onLongClick: function () { record("longClick"); return true; },
            }));
            threads.start(function () {
                while (true) {
                    rounds.take();
                    ui.post(function () { record("post"); });
                    ui.run(function () { record("run"); });
                    activity.runOnUiThread(function () { record("runOnUiThread"); });
                    var t = new java.lang.Thread(function () {
                        record("javaThread");
                        seen.put("javaThreadViewAttr", typeof activity.findViewById(btnId).attr);
                    });
                    t.start();
                    t.join();
                }
            });
            var fail = new java.util.concurrent.LinkedBlockingQueue();
            threads.start(function () {
                fail.take();
                ui.post(function () {
                    var r = new java.lang.Runnable({ run: function () { throw new Error("q35-error"); } });
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
                });
            });
            runtime.putProperty("q35.fail", fail);
            runtime.putProperty("q35.seen", seen);
            runtime.putProperty("q35.btn", ui.btn);
            runtime.putProperty("q35.rounds", rounds);
            runtime.putProperty("q35.ready", true);
        """.trimIndent()

        val JAVA_THREAD_ERROR_SCRIPT = """
            var t = new java.lang.Thread(function () {
                var r = new java.lang.Runnable({ run: function () { throw new Error("q36-error"); } });
                new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
            });
            t.start();
            t.join();
            setInterval(function () {}, 1000);
        """.trimIndent()

        val BENCH_SCRIPT = """
            function f(x) { return x + 1; }
            var done = new java.util.concurrent.CountDownLatch(1);
            runtime.putProperty("bench.done", done);
            runtime.putProperty("bench.fn", f);
            done.await();
        """.trimIndent()

    }

}
