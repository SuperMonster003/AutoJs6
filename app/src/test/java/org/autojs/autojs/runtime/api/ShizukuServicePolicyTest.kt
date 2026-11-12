package org.autojs.autojs.runtime.api

import org.autojs.autojs.runtime.api.ShizukuServiceBindGate.Attempt
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The order in which the Shizuku binder, the permission and the user service are checked, and the binds that reading
 * the state may start (docs/feedback-680/ROADMAP.md D13, P11.2).
 * zh-CN: Shizuku binder, 权限与用户服务的判定顺序, 以及读取状态时可发起的绑定 (docs/feedback-680/ROADMAP.md D13, P11.2).
 */
class ShizukuServicePolicyTest {

    @Test
    fun `a missing binder comes before the permission and the service`() {
        // Before the binder is received the permission reads as false, which must not be reported as "no permission".
        assertEquals(ShizukuUnavailability.NOT_CONNECTED, ShizukuUnavailability.of(isRunning = false, hasPermission = false, hasService = false))
        assertEquals(ShizukuUnavailability.NOT_CONNECTED, ShizukuUnavailability.of(isRunning = false, hasPermission = true, hasService = false))
        assertEquals(ShizukuUnavailability.NOT_CONNECTED, ShizukuUnavailability.of(isRunning = false, hasPermission = false, hasService = true))
        assertEquals(ShizukuUnavailability.NOT_CONNECTED, ShizukuUnavailability.of(isRunning = false, hasPermission = true, hasService = true))
    }

    @Test
    fun `the permission comes before the service once the binder is received`() {
        assertEquals(ShizukuUnavailability.NO_PERMISSION, ShizukuUnavailability.of(isRunning = true, hasPermission = false, hasService = false))
        assertEquals(ShizukuUnavailability.NO_PERMISSION, ShizukuUnavailability.of(isRunning = true, hasPermission = false, hasService = true))
        assertEquals(ShizukuUnavailability.NO_SERVICE, ShizukuUnavailability.of(isRunning = true, hasPermission = true, hasService = false))
        assertNull(ShizukuUnavailability.of(isRunning = true, hasPermission = true, hasService = true))
    }

    @Test
    fun `each reason has its own message`() {
        assertEquals(R.string.error_shizuku_is_not_running_or_not_connected_yet, ShizukuUnavailability.NOT_CONNECTED.messageRes)
        assertEquals(R.string.error_no_permission_to_access_shizuku, ShizukuUnavailability.NO_PERMISSION.messageRes)
        assertEquals(R.string.error_unable_to_use_shizuku_service, ShizukuUnavailability.NO_SERVICE.messageRes)
    }

    @Test
    fun `reading the state binds only when the binder and the permission are there and the service is not`() {
        assertTrue(ShizukuUnavailability.shouldBindOnRead(isRunning = true, hasPermission = true, hasService = false))
        assertFalse(ShizukuUnavailability.shouldBindOnRead(isRunning = true, hasPermission = true, hasService = true))
        assertFalse(ShizukuUnavailability.shouldBindOnRead(isRunning = true, hasPermission = false, hasService = false))
        assertFalse(ShizukuUnavailability.shouldBindOnRead(isRunning = false, hasPermission = true, hasService = false))
        assertFalse(ShizukuUnavailability.shouldBindOnRead(isRunning = false, hasPermission = false, hasService = false))
    }

    @Test
    fun `polling starts one bind, a rebind after the retry delay and then nothing`() {
        val gate = ShizukuServiceBindGate(retryAfterMillis = 10_000L)
        assertEquals(Attempt.BIND, gate.next(1_000L))
        // Samples every 200 ms while the service process starts.
        for (now in 1_200L..10_800L step 200L) assertNull(gate.next(now))
        assertEquals(Attempt.REBIND, gate.next(11_000L))
        for (now in 11_200L..60_000L step 200L) assertNull(gate.next(now))
    }

    @Test
    fun `a connection, a disconnection or a new binder allows a new bind`() {
        val gate = ShizukuServiceBindGate(retryAfterMillis = 10_000L)
        assertEquals(Attempt.BIND, gate.next(0L))
        gate.reset()
        assertEquals(Attempt.BIND, gate.next(100L))
        assertNull(gate.next(200L))
    }

    @Test
    fun `concurrent readers start the bind once`() {
        val gate = ShizukuServiceBindGate(retryAfterMillis = 10_000L)
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val threads = List(8) { Thread { if (gate.next(5_000L) != null) attempts.incrementAndGet() } }
        threads.forEach(Thread::start)
        threads.forEach(Thread::join)
        assertEquals(1, attempts.get())
    }

}
