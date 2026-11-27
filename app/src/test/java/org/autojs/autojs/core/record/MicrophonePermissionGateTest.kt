package org.autojs.autojs.core.record

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioRecordingOptions
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Branches of the RECORD_AUDIO gate of `audio.record` / `video.record` (3-Slate Studio roadmap appendix D Q123 (b), Q130 (a)).
 *
 * zh-CN: `audio.record` / `video.record` 的 RECORD_AUDIO 权限门的各分支 (3-Slate Studio 路线图附录 D Q123 (b), Q130 (a)).
 */
class MicrophonePermissionGateTest {

    /** A fake Android: [answer] runs on its own thread after the request UI "opened" (unless [show] is false). */
    private class FakeAndroid(
        granted: Boolean,
        private val show: Boolean = true,
        private val answer: (FakeAndroid) -> Unit = {},
        private val refuseStart: RuntimeException? = null,
    ) {
        val granted = AtomicBoolean(granted)
        val launches = AtomicInteger()
        val cancels = AtomicInteger()
        val shownLatch = CountDownLatch(1)
        @Volatile var listener: MicrophonePermissionGate.Listener? = null

        fun gate(mainThread: Boolean = false, launchTimeoutMillis: Long = 200) = MicrophonePermissionGate(
            isGranted = { granted.get() },
            isMainThread = { mainThread },
            requester = { listener ->
                refuseStart?.let { throw it }
                launches.incrementAndGet()
                this.listener = listener
                if (show) {
                    Thread {
                        listener.onShown()
                        shownLatch.countDown()
                        answer(this)
                    }.start()
                }
                MicrophonePermissionGate.Request { cancels.incrementAndGet() }
            },
            launchTimeoutMillis = launchTimeoutMillis,
            pollMillis = 10,
        )

        fun end() = checkNotNull(listener).onEnded()
    }

    @Test
    fun grantedPermissionNeverAsks() {
        val android = FakeAndroid(granted = true)
        android.gate().ensure()
        assertEquals(0, android.launches.get())
    }

    @Test
    fun grantedInTheRequestContinues() {
        val android = FakeAndroid(granted = false, answer = { it.granted.set(true); it.end() })
        android.gate().ensure()
        assertEquals(1, android.launches.get())
        assertEquals(0, android.cancels.get())
    }

    @Test
    fun deniedRequestPointsToSettings() {
        val android = FakeAndroid(granted = false, answer = { it.end() })
        val error = refusal { android.gate().ensure() }
        assertTrue(error.message, error.message!!.contains(MicrophonePermissionGate.DENIED_REASON))
        assertTrue(error.message!!.endsWith(MicrophonePermissionGate.SETTINGS_HINT))
        assertEquals(1, android.launches.get())
        assertEquals(0, android.cancels.get())
        // Scripts see it as PERMISSION_DENIED with the same message. zh-CN: 脚本看到的是带同一消息的 PERMISSION_DENIED.
        val failure = MediaStudioRecordingOptions.errorOf(error)
        assertEquals(MediaStudioErrorCodes.PERMISSION_DENIED, failure.code)
        assertTrue(failure.message!!.contains("in Android settings"))
    }

    @Test
    fun requestThatNeverOpensIsNoWindow() {
        val android = FakeAndroid(granted = false, show = false)
        val started = System.nanoTime()
        val error = refusal { android.gate(launchTimeoutMillis = 150).ensure() }
        val waited = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        assertTrue("waited $waited ms", waited in 150..5000)
        assertTrue(error.message, error.message!!.contains(MicrophonePermissionGate.noWindowReason(150)))
        assertTrue(error.message!!.endsWith(MicrophonePermissionGate.SETTINGS_HINT))
        // The late activity finds its request withdrawn. zh-CN: 迟到的 Activity 发现请求已撤回.
        assertEquals(1, android.cancels.get())
    }

    @Test
    fun refusedStartIsNoWindow() {
        val cause = SecurityException("Android refused to start the activity")
        val android = FakeAndroid(granted = false, refuseStart = cause)
        val error = refusal { android.gate().ensure() }
        assertTrue(error.message!!.contains("did not open the permission request"))
        assertSame(cause, error.cause)
    }

    @Test
    fun mainThreadNeverAsks() {
        val android = FakeAndroid(granted = false)
        val error = refusal { android.gate(mainThread = true).ensure() }
        assertTrue(error.message!!.contains(MicrophonePermissionGate.MAIN_THREAD_REASON))
        assertEquals(0, android.launches.get())
    }

    @Test
    fun cancelledCallerWithdrawsTheRequest() {
        val stop = AtomicBoolean(false)
        val android = FakeAndroid(granted = false, answer = { stop.set(true) })
        try {
            android.gate().ensure { stop.get() }
            fail("ensure returned")
        } catch (expected: CancellationException) {
            assertEquals(MicrophonePermissionGate.CANCELLED_MESSAGE, expected.message)
        }
        assertEquals(1, android.cancels.get())
    }

    @Test
    fun interruptedCallerWithdrawsTheRequest() {
        val android = FakeAndroid(granted = false)
        val failure = AtomicReference<Throwable>()
        val caller = Thread { failure.set(runCatching { android.gate().ensure() }.exceptionOrNull()) }
        caller.start()
        assertTrue(android.shownLatch.await(5, TimeUnit.SECONDS))
        caller.interrupt()
        caller.join(5000)
        assertFalse(caller.isAlive)
        assertTrue(failure.get().toString(), failure.get() is InterruptedException)
        assertEquals(1, android.cancels.get())
    }

    @Test
    fun secondCallerWaitsForTheFirstRequest() {
        val release = CountDownLatch(1)
        val android = FakeAndroid(granted = false, answer = { release.await(5, TimeUnit.SECONDS); it.granted.set(true); it.end() })
        val gate = android.gate()
        val errors = AtomicReference<Throwable>()
        val first = Thread { runCatching { gate.ensure() }.exceptionOrNull()?.let(errors::set) }
        first.start()
        assertTrue(android.shownLatch.await(5, TimeUnit.SECONDS))
        val second = Thread { runCatching { gate.ensure() }.exceptionOrNull()?.let(errors::set) }
        second.start()
        Thread.sleep(50)
        assertTrue("the second caller waits while the first asks", second.isAlive)
        release.countDown()
        first.join(5000)
        second.join(5000)
        assertEquals(null, errors.get())
        assertEquals(1, android.launches.get())
    }

    private fun refusal(block: () -> Unit): SecurityException {
        try {
            block()
        } catch (error: SecurityException) {
            return error
        }
        fail("expected a SecurityException")
        throw AssertionError()
    }
}
