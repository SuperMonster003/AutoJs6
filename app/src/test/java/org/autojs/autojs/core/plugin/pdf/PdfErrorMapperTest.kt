package org.autojs.autojs.core.plugin.pdf

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

/**
 * Appendix C.3 error mapping of the PDF host client (3-Paper PDF roadmap P1.2).
 * zh-CN: PDF 宿主客户端的附录 C.3 错误映射 (3-Paper PDF 路线图 P1.2).
 */
class PdfErrorMapperTest {

    private val call = PdfErrorMapper.Phase.CALL
    private val transfer = PdfErrorMapper.Phase.TRANSFER
    private val open = PdfErrorMapper.Phase.OPEN
    private val discovery = PdfErrorMapper.Phase.DISCOVERY

    @Test
    fun everyKnownCodeNormalizesToItselfWithADefaultMessage() {
        assertEquals(20, PdfErrorCodes.ALL.size)
        PdfErrorCodes.ALL.forEach { code ->
            assertEquals(PdfError(code, "m"), PdfErrorMapper.normalize(code, "m"))
            val blank = PdfErrorMapper.normalize(code, "  ")
            assertEquals(code, blank.code)
            assertEquals(PdfErrorMapper.defaultMessage(code), blank.message)
            assertTrue(code, blank.message.isNotBlank())
        }
        // Every code has its own default message. zh-CN: 每个码都有自己的默认消息.
        assertEquals(PdfErrorCodes.ALL.size, PdfErrorCodes.ALL.map(PdfErrorMapper::defaultMessage).toSet().size)
    }

    @Test
    fun unknownCodesCollapseToInternalAndKeepTheOriginalCodeInTheMessage() {
        val error = PdfErrorMapper.normalize("TELEPORT_FAILED", "no pad")
        assertEquals(PdfErrorCodes.INTERNAL, error.code)
        assertEquals("unknown error code TELEPORT_FAILED: no pad", error.message)
        assertEquals("unknown error code X", PdfErrorMapper.normalize(" X ", null).message)
        assertEquals(PdfError(PdfErrorCodes.INTERNAL, PdfErrorMapper.defaultMessage(PdfErrorCodes.INTERNAL)), PdfErrorMapper.normalize(null, null))
        assertEquals(PdfErrorCodes.SESSION_CLOSED, PdfErrorMapper.normalize(" SESSION_CLOSED ", "gone").code)
    }

    @Test
    fun messagesAreTruncatedToTheContractCeilingWithoutSplittingSurrogatePairs() {
        val document = String(Character.toChars(0x1F4C4))
        val long = document.repeat(PdfContract.MAX_ERROR_MESSAGE_BYTES)
        val error = PdfErrorMapper.normalize(PdfErrorCodes.INVALID_PDF, long)
        // 1024 four-byte code points fill the ceiling exactly. zh-CN: 1024 个四字节码点正好填满上限.
        assertEquals(PdfContract.MAX_ERROR_MESSAGE_BYTES, error.message.toByteArray(StandardCharsets.UTF_8).size)
        assertTrue(!Character.isHighSurrogate(error.message.last()))
        val ascii = "a".repeat(PdfContract.MAX_ERROR_MESSAGE_BYTES + 10)
        assertEquals(PdfContract.MAX_ERROR_MESSAGE_BYTES, PdfErrorMapper.normalize(PdfErrorCodes.INTERNAL, ascii).message.length)
        assertEquals("short", PdfErrorMapper.truncate("short", 8))
        // A pair that does not fit whole is dropped whole. zh-CN: 放不下整个代理对时整个丢弃.
        assertEquals("abc$document", PdfErrorMapper.truncate("abc$document$document", 8))
        assertEquals("abc", PdfErrorMapper.truncate("abc$document", 6))
        // Two- and three-byte characters. zh-CN: 两字节与三字节字符.
        val accent = String(Character.toChars(0xE9))
        val han = String(Character.toChars(0x6587))
        assertEquals(accent.repeat(2), PdfErrorMapper.truncate(accent.repeat(3), 5))
        assertEquals(han, PdfErrorMapper.truncate(han.repeat(2), 5))
        // A lone surrogate counts as three bytes, so the result stays within the bound. zh-CN: 孤立代理按三字节计, 结果不超限.
        val lone = "ab" + document[0]
        assertEquals("ab", PdfErrorMapper.truncate(lone, 4))
        assertEquals(lone, PdfErrorMapper.truncate(lone, 5))
        assertEquals("", PdfErrorMapper.truncate("abc", 0))
    }

    @Test
    fun answersWithoutCodeAreSuccessesAndAnswersWithCodeAreErrors() {
        assertNull(PdfErrorMapper.fromAnswer(null, "ignored"))
        assertEquals(PdfError(PdfErrorCodes.WRONG_PASSWORD, "nope"), PdfErrorMapper.fromAnswer(PdfErrorCodes.WRONG_PASSWORD, "nope"))
        assertEquals(PdfErrorCodes.INTERNAL, PdfErrorMapper.fromAnswer("BROKEN", "x")?.code)
    }

    @Test
    fun encodedExceptionMessagesKeepThePluginCode() {
        val argument = IllegalArgumentException(PdfErrorCodes.encode(PdfErrorCodes.PAGE_OUT_OF_RANGE, "page 9 of 3"))
        assertEquals(PdfError(PdfErrorCodes.PAGE_OUT_OF_RANGE, "page 9 of 3"), PdfErrorMapper.fromThrowable(argument, call))
        val state = IllegalStateException(PdfErrorCodes.encode(PdfErrorCodes.SESSION_CLOSED))
        assertEquals(PdfErrorCodes.SESSION_CLOSED, PdfErrorMapper.fromThrowable(state, call).code)
        assertEquals(PdfErrorMapper.defaultMessage(PdfErrorCodes.SESSION_CLOSED), PdfErrorMapper.fromThrowable(state, call).message)
        val security = SecurityException(PdfErrorCodes.encode(PdfErrorCodes.PERMISSION_DENIED, "no copy"))
        assertEquals(PdfErrorCodes.PERMISSION_DENIED, PdfErrorMapper.fromThrowable(security, call).code)
        assertNull(PdfErrorMapper.encoded(IllegalArgumentException("plain")))
        assertNull(PdfErrorMapper.encoded(IllegalArgumentException()))
    }

    @Test
    fun plainExceptionsMapByTypeAndPhase() {
        assertEquals(PdfErrorCodes.INVALID_ARGUMENT, PdfErrorMapper.fromThrowable(IllegalArgumentException("bad page"), call).code)
        assertEquals("invalid argument: bad page", PdfErrorMapper.fromThrowable(IllegalArgumentException("bad page"), call).message)
        assertEquals(PdfErrorCodes.PLUGIN_UNAVAILABLE, PdfErrorMapper.fromThrowable(SecurityException("not signed"), open).code)
        assertEquals(PdfErrorCodes.PLUGIN_UNAVAILABLE, PdfErrorMapper.fromThrowable(IllegalStateException("No plugin"), discovery).code)
        assertEquals(PdfErrorCodes.PLUGIN_UNAVAILABLE, PdfErrorMapper.fromThrowable(IllegalStateException("bind timeout"), open).code)
        assertEquals(PdfErrorCodes.INTERNAL, PdfErrorMapper.fromThrowable(IllegalStateException("odd"), call).code)
        assertEquals(PdfErrorCodes.FILE_NOT_FOUND, PdfErrorMapper.fromThrowable(FileNotFoundException("/x.pdf"), transfer).code)
        assertEquals(PdfErrorCodes.IO_ERROR, PdfErrorMapper.fromThrowable(IOException("disk full"), transfer).code)
        assertEquals(PdfErrorCodes.CANCELLED, PdfErrorMapper.fromThrowable(InterruptedIOException(), call).code)
        assertEquals(PdfErrorCodes.CANCELLED, PdfErrorMapper.fromThrowable(InterruptedException(), call).code)
        assertEquals(PdfErrorCodes.CANCELLED, PdfErrorMapper.fromThrowable(CancellationException("stop"), call).code)
        assertEquals(PdfErrorCodes.INTERNAL, PdfErrorMapper.fromThrowable(NullPointerException(), call).code)
        assertEquals("PDF host failure", PdfErrorMapper.fromThrowable(RuntimeException(), call).message)
    }

    @Test
    fun timeoutsAreTimeoutNotCancelled() {
        val timeout = try {
            runBlocking { withTimeout(1) { delay(1_000) } }
            fail("withTimeout returned")
            return
        } catch (e: TimeoutCancellationException) {
            e
        }
        assertEquals(PdfErrorCodes.TIMEOUT, PdfErrorMapper.fromThrowable(timeout, call).code)
    }

    @Test
    fun hostExceptionsPassThroughUnchanged() {
        val original = PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "nine documents")
        assertSame(original.error, PdfErrorMapper.fromThrowable(original, call))
        assertEquals("LIMIT_EXCEEDED: nine documents", original.message)
        assertEquals(PdfErrorCodes.LIMIT_EXCEEDED, original.code)
    }
}
