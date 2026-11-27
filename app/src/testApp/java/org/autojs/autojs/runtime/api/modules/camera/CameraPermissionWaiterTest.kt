package org.autojs.autojs.runtime.api.modules.camera

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.runtime.api.modules.camera.CameraPermissionWaiter.End
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `camera.requestPermission()` waits for the user (3-Prism Camera roadmap P1.4, appendix A.1): it answers when the host
 * is visible again after the permission screen covered it, as soon as the plugin holds the permission, after the
 * leave timeout when the screen never covered the host, and after the total timeout; the clock is a fake one.
 *
 * zh-CN: `camera.requestPermission()` 等待用户 (3-Prism Camera 路线图 P1.4, 附录 A.1): 授权页遮住宿主后宿主再次可见时, 插件一旦持有权限时, 授权页始终没有遮住宿主
 * 时的离开超时后, 以及总超时后作答; 时钟为假时钟.
 */
class CameraPermissionWaiterTest {

    private var time = 0L

    private fun waiter(visible: (Long) -> Boolean, granted: (Long) -> Boolean) = CameraPermissionWaiter(
        visible = { visible(time) },
        granted = { granted(time) },
        now = { time },
        pause = { time += it },
    )

    @Test
    fun answersWhenTheUserComesBack() = runBlocking {
        val outcome = waiter(visible = { it < 600 || it >= 9_000 }, granted = { it >= 8_000 }).await()
        assertEquals(End.GRANTED, outcome.end)
        assertEquals(true, outcome.granted)
        time = 0
        val denied = waiter(visible = { it < 600 || it >= 9_000 }, granted = { false }).await()
        assertEquals(End.RETURNED, denied.end)
        assertEquals(false, denied.granted)
        assertEquals(9_000L, time)
    }

    @Test
    fun answersAfterTheLeaveTimeoutWhenTheScreenNeverShowed() = runBlocking {
        val outcome = waiter(visible = { true }, granted = { false }).await()
        assertEquals(End.NEVER_LEFT, outcome.end)
        assertEquals(false, outcome.granted)
        assertEquals(5_100L, time)
    }

    @Test
    fun answersAfterTheTotalTimeout() = runBlocking {
        val outcome = waiter(visible = { it < 300 }, granted = { false }).await()
        assertEquals(End.TIMED_OUT, outcome.end)
        assertEquals(false, outcome.granted)
        assertEquals(120_000L, time)
    }
}
