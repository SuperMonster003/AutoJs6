package org.autojs.autojs.pluginclient

import io.reactivex.exceptions.CompositeException
import org.autojs.autojs.pluginclient.ServerStartFailure.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.BindException
import java.net.SocketException

/**
 * How a failed start of server mode is classified for the dialog and the manager (docs/feedback-680/ROADMAP.md F19).
 * zh-CN: 服务端模式启动失败如何归类, 供对话框与管理器使用 (docs/feedback-680/ROADMAP.md F19).
 */
class ServerStartFailureTest {

    private val port = DevPluginService.Port.AJ_SERVER

    @Test
    fun bindExceptionIsPortInUse() {
        val failure = ServerStartFailure.classify(BindException("Address already in use"), port, permissionGranted = true, at = 1L)
        assertEquals(ServerStartFailure(Kind.PORT_IN_USE, port, "BindException: Address already in use", 1L), failure)
    }

    @Test
    fun portInUseIsFoundDeepInTheCauseChain() {
        // Android reports the bind failure as "bind failed: EADDRINUSE (Address already in use)" inside other exceptions.
        // zh-CN: Android 把绑定失败报告为其他异常中的 "bind failed: EADDRINUSE (Address already in use)".
        val error = RuntimeException("start", IOException("wrapped", SocketException("bind failed: EADDRINUSE (Address already in use)")))
        val failure = ServerStartFailure.classify(error, port, permissionGranted = true)
        assertEquals(Kind.PORT_IN_USE, failure.kind)
        assertEquals("RuntimeException: start", failure.detail)
    }

    @Test
    fun portInUseIsFoundInsideACompositeException() {
        val error = CompositeException(IllegalStateException(), BindException("bind failed: EADDRINUSE"))
        val failure = ServerStartFailure.classify(error, port, permissionGranted = true)
        assertEquals(Kind.PORT_IN_USE, failure.kind)
        // The composite only counts its members; the first member with a message describes it.
        // zh-CN: 组合异常只给出成员数量; 由第一个带消息的成员描述它.
        assertEquals("BindException: bind failed: EADDRINUSE", failure.detail)
    }

    @Test
    fun aMissingPermissionWinsOverTheException() {
        val failure = ServerStartFailure.classify(BindException("Address already in use"), port, permissionGranted = false)
        assertEquals(Kind.PERMISSION, failure.kind)
        val denied = ServerStartFailure.permissionDenied(port, "denied", at = 2L)
        assertEquals(ServerStartFailure(Kind.PERMISSION, port, "denied", 2L), denied)
        assertFalse(denied.whileRunning)
    }

    @Test
    fun otherErrorsKeepTheirText() {
        val failure = ServerStartFailure.classify(IllegalStateException("  boom  "), port, permissionGranted = true, whileRunning = true)
        assertEquals(Kind.OTHER, failure.kind)
        assertEquals("IllegalStateException: boom", failure.detail)
        assertTrue(failure.whileRunning)
        assertEquals("NullPointerException", ServerStartFailure.classify(NullPointerException(), port, permissionGranted = true).detail)
    }

    @Test
    fun aCyclicCauseChainEnds() {
        val first = SocketException("first")
        val second = IOException("second", first)
        first.initCause(second)
        val failure = ServerStartFailure.classify(first, port, permissionGranted = true)
        assertEquals(Kind.OTHER, failure.kind)
        assertEquals("SocketException: first", failure.detail)
    }

}
