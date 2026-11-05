package org.autojs.autojs.core.plugin.camera

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bounded calls of the camera client (3-Prism Camera roadmap D24): a call that does not answer in time is `TIMEOUT`, and
 * the value it answers later (an opened session, a picture) goes to the abandon hook instead of leaking; failures map
 * as calls. The plugin binding carries the speech host's options.
 * zh-CN: 相机客户端的有界调用 (3-Prism Camera 路线图 D24): 未按时应答的调用为 `TIMEOUT`, 之后才应答的值 (已打开的会话, 照片) 交给放弃钩子而不泄漏;
 * 失败按调用阶段映射. 插件绑定带有语音宿主的选项.
 */
class CameraCallsTest {

    private fun failure(block: suspend () -> Unit): CameraPluginException {
        try {
            runBlocking { block() }
        } catch (e: CameraPluginException) {
            return e
        }
        fail("expected a CameraPluginException")
        throw AssertionError()
    }

    @Test
    fun anAnsweredCallReturnsItsValue() {
        val abandoned = AtomicInteger()
        assertEquals("ok", runBlocking { CameraCalls.bounded("getState", 5_000L, { abandoned.incrementAndGet() }) { "ok" } })
        assertEquals(0, abandoned.get())
    }

    @Test
    fun aLateAnswerIsTimeoutAndGoesToTheAbandonHook() {
        val release = CountDownLatch(1)
        val abandoned = CountDownLatch(1)
        var late: String? = null
        val timeout = failure {
            CameraCalls.bounded("openSession", 50L, { value: String -> late = value; abandoned.countDown() }) {
                release.await(5, TimeUnit.SECONDS)
                "session"
            }
        }
        assertEquals(CameraErrorCodes.TIMEOUT, timeout.code)
        assertTrue(timeout.error.message, timeout.error.message.contains("openSession did not answer within 50 ms"))
        release.countDown()
        assertTrue(abandoned.await(5, TimeUnit.SECONDS))
        assertEquals("session", late)
    }

    @Test
    fun failuresOfTheCallMapAsCalls() {
        assertEquals(CameraErrorCodes.INVALID_ARGUMENT, failure { CameraCalls.bounded<Unit>("setZoom", 5_000L) { throw IllegalArgumentException("ratio") } }.code)
        val own = CameraErrorMapper.failure(CameraErrorCodes.CAMERA_BUSY, "held")
        assertSame(own, failure { CameraCalls.bounded<Unit>("capture", 5_000L) { throw own } })
        assertEquals(CameraErrorCodes.INTERNAL, failure { CameraCalls.bounded<Unit>("getState", 5_000L) { throw IllegalStateException("odd") } }.code)
    }

    @Test
    fun quietCallsGiveUpAfterTheirBound() {
        val release = CountDownLatch(1)
        val started = System.nanoTime()
        CameraCalls.quietly(50L) { release.await(5, TimeUnit.SECONDS) }
        val waitedMs = (System.nanoTime() - started) / 1_000_000
        release.countDown()
        assertTrue("waited $waitedMs ms", waitedMs < 3_000)
        CameraCalls.quietly(1_000L) { throw IllegalStateException("ignored") }
    }

    @Test
    fun thePluginBindingCarriesTheSpeechHostOptions() {
        assertTrue(CameraPluginHost.ALLOW_ACTIVITY_STARTS)
        assertTrue(CameraPluginHost.INCLUDE_CAPABILITIES)
        assertTrue(CameraPluginHost.IMPORTANT)
        fun flags(sdk: Int) = AidlPluginHost.bindFlags(
            sdk,
            allowActivityStarts = CameraPluginHost.ALLOW_ACTIVITY_STARTS,
            includeCapabilities = CameraPluginHost.INCLUDE_CAPABILITIES,
            important = CameraPluginHost.IMPORTANT,
        )
        listOf(24, 28, 29, 33, 34, 36).forEach { sdk ->
            val speech = AidlPluginHost.bindFlags(
                sdk,
                allowActivityStarts = org.autojs.autojs.core.plugin.speech.SpeechPluginHost.ALLOW_ACTIVITY_STARTS,
                includeCapabilities = org.autojs.autojs.core.plugin.speech.SpeechPluginHost.INCLUDE_CAPABILITIES,
                important = org.autojs.autojs.core.plugin.speech.SpeechPluginHost.IMPORTANT,
            )
            assertEquals("API $sdk", speech, flags(sdk))
        }
    }
}
