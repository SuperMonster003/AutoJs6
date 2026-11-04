package org.autojs.autojs.runtime.api

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.accessibility.AccessibilityService
import org.autojs.autojs.core.notification.Notification
import org.autojs.autojs.engine.BunAutomationFixtureActivity
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.project.ScriptConfig
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.*
import org.junit.Test
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * #590: real Rhino runtimes and Android loopers, with the host's accessibility service enabled.
 * The find/click case taps the button in the owned test APK's fixture activity; the fixtures start in a cleared task,
 * since a task left by an earlier run would be brought to the front as it was.
 * Key events enter through the same observer used by AccessibilityService.onKeyEvent.
 * With the continuation feature a listener is the top of a coroutine (docs/augment/ROADMAP.md Q23).
 */
class EventsDispatchDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun keyCallbackUsesItsScriptLooper() {
        withScript("""
            events.onKeyDown('comma', function () {
                runtime.putProperty('callbackThread', java.lang.Thread.currentThread());
            });
        """) { run ->
            dispatchKey(KeyEvent.ACTION_DOWN)
            await("key callback delivered") { run.runtime.getProperty("callbackThread") != null }
            assertSame("key callback belongs to the script looper", run.runtime.loopers.getMainLooper()!!.thread,
                run.runtime.getProperty("callbackThread"))
        }
    }

    @Test
    fun keyCallbacksCanFindAndClickRepeatedly() {
        await("Enable the test host's accessibility service") { AccessibilityService.instance != null }
        instrumentation.targetContext.startActivity(
            Intent().setClassName(instrumentation.context.packageName, BunAutomationFixtureActivity::class.java.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        withScript("""
            var owner = java.lang.Thread.currentThread();
            var count = 0;
            events.onKeyDown('comma', function () {
                check(java.lang.Thread.currentThread().equals(owner), 'key callback changed threads');
                check(!android.os.Looper.getMainLooper().isCurrentThread(), 'key callback runs on UI');
                check(text('issue590-missing-node').findOne(50) === null, 'findOne should time out');
                var button = desc('Bun fixture button').findOne(3000);
                check(button !== null, 'fixture button missing');
                check(click(button.centerX(), button.centerY()), 'gesture did not complete');
                count++;
                check(text('Bun clicks ' + count).findOne(3000) !== null, 'tap was not received');
                runtime.putProperty('count', count);
            });
        """) { run ->
            repeat(2) { index ->
                dispatchKey(KeyEvent.ACTION_DOWN)
                dispatchKey(KeyEvent.ACTION_UP)
                run.awaitProperty("count", (index + 1).toDouble())
            }
            val responsive = CountDownLatch(1)
            Handler(Looper.getMainLooper()).post { responsive.countDown() }
            assertTrue("UI remains responsive", responsive.await(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun inactiveWindowNodeClickWorksInAKeyCallback() {
        instrumentation.targetContext.startActivity(
            Intent().setClassName(instrumentation.context.packageName, EventsWindowFixtureActivity::class.java.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        withScript("""
            events.onKeyDown('comma', function () {
                check(text('Issue 590 active window').findOne(3000) !== null, 'active dialog missing');
                auto.setWindowFilter(function (window) { return !window.isActive(); });
                var button = desc('Bun fixture button').findOne(3000);
                check(button !== null, 'inactive window button missing');
                check(button.click(), 'inactive window node click failed');
                check(text('Bun clicks 1').findOne(3000) !== null, 'inactive window click was not received');
                runtime.putProperty('clicked', true);
            });
        """) { run ->
            dispatchKey(KeyEvent.ACTION_DOWN)
            dispatchKey(KeyEvent.ACTION_UP)
            run.awaitProperty("clicked", true)
        }
    }

    @Test
    fun queuedKeysKeepTheirDataAndListenerOrder() {
        withScript("""
            var order = [], saved;
            events.on('comma', function (event) { order.push('comma:' + event.getAction()); });
            events.onKeyDown('comma', function (event) {
                check(event.getSource() !== android.view.InputDevice.SOURCE_GAMEPAD, 'framework event was reused');
                saved = event;
                order.push('down');
            });
            events.onceKeyDown('comma', function () { order.push('once'); });
            events.on('key_down', function (code) { check(code === 55, 'key code'); order.push('key_down'); });
            events.onKeyUp('comma', function () { order.push('up'); });
            events.on('key_up', function () { order.push('key_up'); });
            events.on('key', function () {
                check(saved.getSource() !== android.view.InputDevice.SOURCE_GAMEPAD && saved.getAction() === 0, 'saved snapshot changed');
                order.push('key');
                runtime.putProperty('order', order.join('|'));
            });
        """) { run ->
            holdScript(run) {
                repeat(2) {
                    for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                        instrumentation.runOnMainSync {
                            val original = KeyEvent(action, KeyEvent.KEYCODE_COMMA)
                            run.runtime.events.onKeyEvent(original.keyCode, original)
                            original.source = InputDevice.SOURCE_GAMEPAD
                        }
                    }
                }
            }
            run.awaitProperty("order", "comma:0|down|once|key_down|key|comma:1|up|key_up|key|" +
                "comma:0|down|key_down|key|comma:1|up|key_up|key")
        }
    }

    @Test
    fun recycleCancelsQueuedEventsAndRejectsLateDelivery() {
        withScript("""
            events.onKeyDown('comma', function () { throw Error('key delivered after recycle'); });
            events.on('touch', function () { throw Error('touch delivered after recycle'); });
        """) { run ->
            holdScript(run) {
                run.runtime.events.onKeyEvent(KeyEvent.KEYCODE_COMMA, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA))
                run.runtime.events.onTouch(1, 2)
                run.runtime.events.recycle()
                run.runtime.events.onKeyEvent(KeyEvent.KEYCODE_COMMA, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA))
                run.runtime.events.onTouch(3, 4)
            }
            val drained = CountDownLatch(1)
            run.runtime.timers.mainTimer.postDelayed({ drained.countDown() }, 0)
            assertTrue("unrelated script timers survive events.recycle", drained.await(5, TimeUnit.SECONDS))
            assertNull(run.failure.get())
        }
    }

    @Test
    fun observationCallbacksShareTheScriptThread() {
        withScript("""
            var owner = java.lang.Thread.currentThread(), order = [];
            function received(name) {
                check(java.lang.Thread.currentThread().equals(owner), name + ' changed threads');
                order.push(name);
                runtime.putProperty('order', order.join('|'));
            }
            events.on('touch', function () { received('touch'); });
            events.on('gesture', function () { received('gesture'); });
            events.on('toast', function () { received('toast'); });
            events.on('notification', function () { received('notification'); });
        """) { run ->
            instrumentation.runOnMainSync {
                run.runtime.events.onTouch(1, 2)
                run.runtime.events.onGesture(android.accessibilityservice.AccessibilityService.GESTURE_SWIPE_UP)
                run.runtime.events.onToast(AutoJs.instance.notificationObserver.Toast("issue590", listOf("toast")))
                run.runtime.events.onNotification(Notification.create(android.app.Notification(), "issue590"))
            }
            run.awaitProperty("order", "touch|gesture|toast|notification")
        }
    }

    @Test
    fun listenerFailureEndsOnlyItsScript() {
        assertListenerFailure(uiMode = false)
    }

    @Test
    fun uiModeListenerFailureEndsOnlyItsScript() {
        assertListenerFailure(uiMode = true)
    }

    private fun assertListenerFailure(uiMode: Boolean) {
        withScript("""
            events.onKeyDown('comma', function () { throw Error('issue590-listener-failure'); });
        """, expectFailure = true, uiMode = uiMode) { run ->
            instrumentation.runOnMainSync {
                run.runtime.events.onKeyEvent(KeyEvent.KEYCODE_COMMA, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA))
            }
            assertTrue("failed script exits", run.finished.await(5, TimeUnit.SECONDS))
            assertTrue(run.failure.get().toString(), run.failure.get().toString().contains("issue590-listener-failure"))
            val responsive = CountDownLatch(1)
            Handler(Looper.getMainLooper()).post { responsive.countDown() }
            assertTrue("listener failure leaves UI alive", responsive.await(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun keyListenerCanSuspendWithContinuation() {
        assertListenerSuspends(uiMode = false)
    }

    @Test
    fun uiModeKeyListenerCanSuspendWithContinuation() {
        assertListenerSuspends(uiMode = true)
    }

    // An event delivered inside a top call of its own (a timer callback) cannot suspend: continuation.delay
    // throws "TypeError: A coroutine cannot suspend here" and ends the script.
    private fun assertListenerSuspends(uiMode: Boolean) {
        withScript("""
            var owner = java.lang.Thread.currentThread(), resumed = 0;
            events.onKeyDown('comma', function () {
                continuation.delay(20);
                check(java.lang.Thread.currentThread().equals(owner), 'listener resumed on another thread');
                runtime.putProperty('resumed', ++resumed);
            });
        """, uiMode = uiMode, coroutines = true) { run ->
            repeat(2) { index ->
                instrumentation.runOnMainSync {
                    run.runtime.events.onKeyEvent(KeyEvent.KEYCODE_COMMA, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA))
                }
                run.awaitProperty("resumed", (index + 1).toDouble())
            }
        }
    }

    @Test
    fun interceptionReturnsBeforeTheScriptCallbackRuns() {
        withScript("""
            events.setKeyInterceptionEnabled('comma', true);
            events.onKeyDown('comma', function () { runtime.putProperty('delivered', true); });
        """) { run ->
            holdScript(run) {
                val intercepted = AtomicReference<Boolean>()
                instrumentation.runOnMainSync {
                    intercepted.set(AccessibilityService.keyBus.dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA)))
                }
                assertEquals(true, intercepted.get())
                assertNull("listener still waits on the script", run.runtime.getProperty("delivered"))
            }
            run.awaitProperty("delivered", true)
        }
    }

    @Test
    fun stoppedObserversDoNotRetainTheirRuntimes() {
        val runtimes = (1..5).map { stoppedRuntime() }
        await("stopped event runtimes are collected") {
            System.gc()
            System.runFinalization()
            runtimes.all { it.get() == null }
        }
    }

    private fun stoppedRuntime(): WeakReference<ScriptRuntime> {
        lateinit var reference: WeakReference<ScriptRuntime>
        withScript("events.onKeyDown('comma', function () {});") { run ->
            reference = WeakReference(run.runtime)
            holdScript(run) {
                repeat(20) {
                    run.runtime.events.onKeyEvent(KeyEvent.KEYCODE_COMMA, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_COMMA))
                }
                run.runtime.events.recycle()
            }
        }
        return reference
    }

    private fun dispatchKey(action: Int) = instrumentation.runOnMainSync {
        val event = KeyEvent(action, KeyEvent.KEYCODE_COMMA)
        AccessibilityService.keyObserver.onKeyEvent(event.keyCode, event)
    }

    private fun holdScript(run: Run, action: () -> Unit) {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        run.runtime.timers.mainTimer.postDelayed({
            entered.countDown()
            check(release.await(10, TimeUnit.SECONDS)) { "test did not release script" }
        }, 0)
        assertTrue("script is held", entered.await(5, TimeUnit.SECONDS))
        try { action() } finally { release.countDown() }
    }

    private fun withScript(
        body: String,
        expectFailure: Boolean = false,
        uiMode: Boolean = false,
        coroutines: Boolean = false,
        test: (Run) -> Unit,
    ) {
        await("Enable the test host's accessibility service") { AccessibilityService.instance != null }
        val finished = CountDownLatch(1)
        val failure = AtomicReference<Throwable>()
        val listener = object : SimpleScriptExecutionListener() {
            override fun onSuccess(execution: ScriptExecution, result: Any?) = finished.countDown()
            override fun onException(execution: ScriptExecution, error: Throwable) {
                failure.set(error)
                finished.countDown()
            }
        }
        val source = StringScriptSource("issue590-events", (if (uiMode) "\"ui\";\n" else "") + """
            function check(value, message) { if (!value) throw Error(message); }
            setInterval(function () {}, 1000);
            events.observeKey();
            $body
            runtime.putProperty('ready', true);
        """.trimIndent())
        val config = when {
            coroutines -> ExecutionConfig(scriptConfig = ScriptConfig(features = listOf(ScriptConfig.FEATURE_CONTINUATION)))
            else -> ExecutionConfig()
        }
        val execution = AutoJs.instance.scriptEngineService.execute(source, listener, config)
        val run = Run(execution, finished, failure)
        // A UI-mode execution drops its engine when it ends. zh-CN: UI 模式的执行结束时会丢弃其引擎.
        lateinit var ownerId: String
        try {
            run.awaitProperty("ready", true)
            ownerId = run.runtime.ownerId
            test(run)
        } finally {
            execution.engine?.forceStop()
            assertTrue("script exits after stop", finished.await(10, TimeUnit.SECONDS))
        }
        if (!expectFailure) {
            val error = failure.get()
            assertTrue("script failed: $error", error == null || ScriptInterruptedException.causedByInterrupt(error))
        }
        await("key subscriptions released") { AccessibilityService.countOwnedBy(ownerId) == 0 }
    }

    private class Run(
        val execution: ScriptExecution,
        val finished: CountDownLatch,
        val failure: AtomicReference<Throwable>,
    ) {
        val runtime: ScriptRuntime get() = (execution.engine as RhinoJavaScriptEngine).runtime

        fun awaitProperty(name: String, expected: Any) = await("property $name = $expected") {
            failure.get()?.let { throw AssertionError("script failed", it) }
            val engine = execution.engine as? RhinoJavaScriptEngine
            val actual = engine?.runtime?.getProperty(name)
            if (actual is Number && expected is Number) actual.toDouble() == expected.toDouble() else actual == expected
        }
    }

    companion object {
        private fun await(message: String, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 20_000
            while (!condition()) {
                assertTrue(message, SystemClock.uptimeMillis() < deadline)
                Thread.sleep(20)
            }
        }
    }
}
