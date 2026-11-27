package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

/**
 * How plugin answers and host failures become camera errors (`docs/dev/camera-plugin-protocol-v1.md`, "Error codes"):
 * unknown codes are `INTERNAL` with the code kept, messages and holder labels are cut without splitting a surrogate pair,
 * and exceptions map per phase.
 * zh-CN: 插件应答与宿主失败如何变为相机错误 (协议文档 "Error codes" 一节): 未知错误码为 `INTERNAL` 并保留原码, 消息与持有者标签截断时不拆开代理对,
 * 异常按阶段映射.
 */
class CameraErrorMapperTest {

    @Test
    fun knownCodesKeepTheirMessageAndDetails() {
        val error = CameraErrorMapper.normalize(" CAMERA_BUSY ", " in use ", holder = "pluginUi", cameraId = "0", limit = 3L)
        assertEquals(CameraError(CameraErrorCodes.CAMERA_BUSY, "in use", "pluginUi", "0", 3L), error)
    }

    @Test
    fun unknownCodesBecomeInternalWithTheCodeKept() {
        assertEquals(CameraError(CameraErrorCodes.INTERNAL, "unknown error code NOPE: broken"), CameraErrorMapper.normalize("NOPE", "broken"))
        assertEquals("unknown error code NOPE", CameraErrorMapper.normalize("NOPE", null).message)
        assertEquals(CameraErrorMapper.defaultMessage(CameraErrorCodes.INTERNAL), CameraErrorMapper.normalize(null, " ").message)
        assertEquals(CameraErrorMapper.defaultMessage(CameraErrorCodes.TIMEOUT), CameraErrorMapper.normalize(CameraErrorCodes.TIMEOUT, null).message)
    }

    @Test
    fun everyCodeHasADefaultMessage() {
        CameraErrorCodes.ALL.forEach { code ->
            assertTrue(code, CameraErrorMapper.defaultMessage(code) != CameraErrorMapper.defaultMessage("NOPE") || code == CameraErrorCodes.INTERNAL)
        }
    }

    @Test
    fun longMessagesAreCutToTheByteLimitWithoutSplittingASurrogatePair() {
        val emoji = "😀"
        val text = "x" + emoji.repeat(CameraLimits.MAX_ERROR_MESSAGE_BYTES)
        val message = CameraErrorMapper.normalize(CameraErrorCodes.INTERNAL, text).message
        assertTrue(message.toByteArray(StandardCharsets.UTF_8).size <= CameraLimits.MAX_ERROR_MESSAGE_BYTES)
        assertTrue(message.length > 1000)
        assertTrue(!Character.isHighSurrogate(message.last()))
        assertEquals("abc", CameraErrorMapper.truncate("abc", 3))
    }

    @Test
    fun holderLabelsAreCutToTheCharacterLimit() {
        val label = "a".repeat(CameraLimits.MAX_HOLDER_LABEL_CHARS - 1) + "😀"
        val cut = CameraErrorMapper.normalize(CameraErrorCodes.CAMERA_BUSY, null, holder = label).holder!!
        assertEquals(CameraLimits.MAX_HOLDER_LABEL_CHARS - 1, cut.length)
        assertNull(CameraErrorMapper.normalize(CameraErrorCodes.CAMERA_BUSY, null, holder = " ").holder)
        assertEquals("ab", CameraErrorMapper.truncateChars("abc", 2))
    }

    @Test
    fun exceptionsMapPerPhase() {
        fun code(t: Throwable, phase: CameraErrorMapper.Phase = CameraErrorMapper.Phase.CALL) = CameraErrorMapper.fromThrowable(t, phase).code
        assertEquals(CameraErrorCodes.SESSION_CLOSED, code(CancellationException("gone")))
        assertEquals(CameraErrorCodes.SESSION_CLOSED, code(InterruptedException()))
        assertEquals(CameraErrorCodes.INVALID_ARGUMENT, code(IllegalArgumentException("bad")))
        assertEquals(CameraErrorCodes.UNSUPPORTED, code(SecurityException("no")))
        assertEquals(CameraErrorCodes.UNSUPPORTED, code(UnsupportedOperationException()))
        assertEquals(CameraErrorCodes.LIMIT_EXCEEDED, code(OutOfMemoryError()))
        assertEquals(CameraErrorCodes.INTERNAL, code(IOException("pipe")))
        assertEquals(CameraErrorCodes.INTERNAL, code(IllegalStateException("odd")))
        assertEquals(CameraErrorCodes.PLUGIN_NOT_INSTALLED, code(IllegalStateException("odd"), CameraErrorMapper.Phase.OPEN))
        assertEquals(CameraErrorCodes.INTERNAL, code(RuntimeException("odd")))
    }

    @Test
    fun codesEncodedIntoExceptionMessagesWin() {
        val error = CameraErrorMapper.fromThrowable(IllegalStateException("PERMISSION_DENIED: grant it"), CameraErrorMapper.Phase.OPEN)
        assertEquals(CameraError(CameraErrorCodes.PERMISSION_DENIED, "grant it"), error)
        assertEquals(CameraErrorCodes.CAMERA_BUSY, CameraErrorMapper.fromThrowable(RuntimeException("CAMERA_BUSY"), CameraErrorMapper.Phase.CALL).code)
        assertNull(CameraErrorMapper.encoded(RuntimeException("plain words")))
    }

    @Test
    fun hostFailuresTravelAsCameraPluginException() {
        val failure = CameraErrorMapper.failure(CameraErrorCodes.LIMIT_EXCEEDED, "too big", limit = 7L)
        assertEquals(CameraErrorCodes.LIMIT_EXCEEDED, failure.code)
        assertEquals(7L, failure.error.limit)
        assertEquals("LIMIT_EXCEEDED: too big", failure.message)
        assertSame(failure, CameraErrorMapper.wrap(failure, CameraErrorMapper.Phase.CALL))
        assertSame(failure.error, CameraErrorMapper.fromThrowable(failure, CameraErrorMapper.Phase.DISCOVERY))
        val wrapped = CameraErrorMapper.wrap(IOException("pipe"), CameraErrorMapper.Phase.CAPTURE)
        assertEquals(CameraErrorCodes.INTERNAL, wrapped.code)
        assertTrue(wrapped.cause is IOException)
    }
}
