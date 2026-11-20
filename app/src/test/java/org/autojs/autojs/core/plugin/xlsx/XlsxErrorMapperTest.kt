package org.autojs.autojs.core.plugin.xlsx

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * The host error mapping of the XLSX plugin (3-Tally Sheet roadmap P1.2): known codes, the codes a plugin may not answer, bounded
 * texts, exceptions encoded as `CODE: detail` and the per-phase mapping of plain exceptions. `RemoteException` and
 * `DeadObjectException` are framework stubs on the JVM and are left to the device tests of batch 2.
 * zh-CN: XLSX 插件的宿主错误映射 (3-Tally Sheet 路线图 P1.2): 已知错误码, 插件不得应答的错误码, 有界文本, 以 `CODE: detail` 编码的异常, 以及普通异常按阶段的映射.
 * `RemoteException` 与 `DeadObjectException` 在 JVM 上是框架桩, 留给批次 2 的设备测试.
 */
class XlsxErrorMapperTest {

    private val discovery = XlsxErrorMapper.Phase.DISCOVERY
    private val open = XlsxErrorMapper.Phase.OPEN
    private val call = XlsxErrorMapper.Phase.CALL
    private val transfer = XlsxErrorMapper.Phase.TRANSFER

    @Test
    fun everyKnownCodeNormalizesToItselfWithItsOwnDefaultMessage() {
        XlsxErrorCodes.ALL.forEach { code ->
            assertEquals(XlsxError(code, "m"), XlsxErrorMapper.normalize(code, "m"))
            assertEquals(XlsxError(code, "m"), XlsxErrorMapper.normalize(" $code ", " m "))
            val blank = XlsxErrorMapper.normalize(code, "  ")
            assertEquals(code, blank.code)
            assertEquals(XlsxErrorMapper.defaultMessage(code), blank.message)
            assertTrue(code, blank.message.isNotBlank())
        }
        assertEquals(XlsxErrorCodes.ALL.size, XlsxErrorCodes.ALL.map(XlsxErrorMapper::defaultMessage).toSet().size)
        assertTrue(XlsxErrorCodes.isKnown(XlsxErrorCodes.LIMIT_EXCEEDED))
        assertTrue(XlsxErrorCodes.isKnown(XlsxErrorCodes.TOO_MANY_HANDLES))
    }

    @Test
    fun unknownCodesCollapseToInternalAndKeepTheOriginalCodeInTheMessage() {
        val error = XlsxErrorMapper.normalize("TELEPORT_FAILED", "no pad")
        assertEquals(XlsxErrorCodes.INTERNAL, error.code)
        assertEquals("unknown error code TELEPORT_FAILED: no pad", error.message)
        assertEquals(XlsxError(XlsxErrorCodes.INTERNAL, "unknown error code X"), XlsxErrorMapper.normalize(" X ", null))
        assertEquals(XlsxErrorCodes.INTERNAL, XlsxErrorMapper.normalize("limit_exceeded", "case matters").code)
        val none = XlsxErrorMapper.normalize(null, null)
        assertEquals(XlsxError(XlsxErrorCodes.INTERNAL, XlsxErrorMapper.defaultMessage(XlsxErrorCodes.INTERNAL)), none)
    }

    @Test
    fun aPluginMayNotAnswerHostOnlyCodesOrTheStoragePermissionCode() {
        assertEquals(XlsxErrorCodes.HOST_ONLY + XlsxErrorCodes.STORAGE_PERMISSION_DENIED, XlsxErrorMapper.PLUGIN_REFUSED)
        XlsxErrorMapper.PLUGIN_REFUSED.forEach { code ->
            val answered = XlsxErrorMapper.normalize(code, "x", fromPlugin = true)
            assertEquals(code, XlsxErrorCodes.INTERNAL, answered.code)
            assertEquals("the plugin answered the host-only error code $code: x", answered.message)
            assertEquals("the plugin answered the host-only error code $code", XlsxErrorMapper.normalize(code, null, fromPlugin = true).message)
            assertEquals(code, XlsxErrorMapper.normalize(code, "x").code)
        }
        XlsxErrorCodes.ALL.filterNot { it in XlsxErrorMapper.PLUGIN_REFUSED }.forEach { code ->
            assertEquals(code, XlsxErrorMapper.normalize(code, "x", fromPlugin = true).code)
        }
    }

    @Test
    fun detailsAreTrimmedAndBlankDetailsDropped() {
        val error = XlsxErrorMapper.normalize(XlsxErrorCodes.FORMULA_ERROR, "#DIV/0!", cause = " ArithmeticException ", sheet = " Data ", ref = "B2")
        assertEquals(XlsxError(XlsxErrorCodes.FORMULA_ERROR, "#DIV/0!", "ArithmeticException", "Data", "B2"), error)
        val blank = XlsxErrorMapper.normalize(XlsxErrorCodes.SHEET_NOT_FOUND, "no sheet", cause = " ", sheet = "", ref = null)
        assertNull(blank.cause)
        assertNull(blank.sheet)
        assertNull(blank.ref)
        assertNull(blank.maxScale)
    }

    @Test
    fun maxScaleStaysOnlyOnALimitExceededWithinTheRenderScales() {
        // Q228 (a): the largest scale that fits, from the plugin's error Bundle. zh-CN: 插件错误 Bundle 中可容纳的最大比例.
        val limit = XlsxErrorMapper.normalize(XlsxErrorCodes.LIMIT_EXCEEDED, "16,384 pixels wide; the largest scale that fits is 0.36", fromPlugin = true, maxScale = 0.36)
        assertEquals(XlsxError(XlsxErrorCodes.LIMIT_EXCEEDED, "16,384 pixels wide; the largest scale that fits is 0.36", maxScale = 0.36), limit)
        assertEquals(XlsxContract.MIN_RENDER_SCALE, XlsxErrorMapper.normalize(XlsxErrorCodes.LIMIT_EXCEEDED, "m", maxScale = XlsxContract.MIN_RENDER_SCALE).maxScale!!, 0.0)
        assertEquals(XlsxContract.MAX_RENDER_SCALE, XlsxErrorMapper.renderScale(XlsxErrorCodes.LIMIT_EXCEEDED, XlsxContract.MAX_RENDER_SCALE)!!, 0.0)
        // Another code, or a value outside the scales, drops it. zh-CN: 其他错误码或超出比例范围的值都被丢弃.
        assertNull(XlsxErrorMapper.normalize(XlsxErrorCodes.INVALID_ARGUMENT, "m", maxScale = 1.0).maxScale)
        assertNull(XlsxErrorMapper.normalize("TELEPORT_FAILED", "m", maxScale = 1.0).maxScale)
        listOf(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0, 0.24, 4.01).forEach { scale ->
            assertNull("$scale", XlsxErrorMapper.renderScale(XlsxErrorCodes.LIMIT_EXCEEDED, scale))
        }
        assertNull(XlsxErrorMapper.renderScale(XlsxErrorCodes.LIMIT_EXCEEDED, null))
        // A host-side failure keeps it when copied with another message (XlsxService prefixes hints). zh-CN: 宿主改写消息时 copy 保留它.
        assertEquals(0.36, limit.copy(message = "hint (${limit.message})").maxScale!!, 0.0)
        assertEquals(0.36, XlsxErrorMapper.fromThrowable(XlsxPluginException(limit), call).maxScale!!, 0.0)
    }

    @Test
    fun textsAreTruncatedToTheContractCeilingOnACharacterBoundary() {
        val max = XlsxContract.MAX_ERROR_MESSAGE_BYTES
        val long = "表".repeat(max)
        val error = XlsxErrorMapper.normalize(XlsxErrorCodes.IO_ERROR, long, cause = long, sheet = long, ref = long)
        listOf(error.message, error.cause!!, error.sheet!!, error.ref!!).forEach { text ->
            assertTrue(text.toByteArray(StandardCharsets.UTF_8).size <= max)
            assertTrue(text.isNotEmpty())
            assertTrue(long.startsWith(text))
        }
        val emoji = "📊".repeat(max)
        val cut = XlsxErrorMapper.truncate(emoji, 10)
        assertEquals("📊📊", cut)
        assertFalse(Character.isHighSurrogate(XlsxErrorMapper.truncate("a" + emoji, 6).last()))
        assertEquals("short", XlsxErrorMapper.truncate("short", 5))
        assertEquals("sho", XlsxErrorMapper.truncate("short", 3))
        assertEquals("", XlsxErrorMapper.truncate("表", 2))
    }

    @Test
    fun encodedExceptionsCarryTheirCode() {
        val invalid = IllegalArgumentException(XlsxErrorCodes.encode(XlsxErrorCodes.LIMIT_EXCEEDED, "row above 32 MiB"))
        assertEquals(XlsxError(XlsxErrorCodes.LIMIT_EXCEEDED, "row above 32 MiB"), XlsxErrorMapper.fromThrowable(invalid, call))
        val closed = IllegalStateException(XlsxErrorCodes.encode(XlsxErrorCodes.SESSION_CLOSED))
        assertEquals(
            XlsxError(XlsxErrorCodes.SESSION_CLOSED, XlsxErrorMapper.defaultMessage(XlsxErrorCodes.SESSION_CLOSED)),
            XlsxErrorMapper.fromThrowable(closed, discovery),
        )
        val wrong = SecurityException("WRONG_PASSWORD: the password does not open the file")
        assertEquals(XlsxErrorCodes.WRONG_PASSWORD, XlsxErrorMapper.fromThrowable(wrong, call).code)
        assertEquals(XlsxErrorCodes.TOO_MANY_HANDLES, XlsxErrorMapper.fromThrowable(RuntimeException("TOO_MANY_HANDLES: 16"), call).code)
        assertNull(XlsxErrorMapper.encoded(IllegalStateException("plain message")))
        assertNull(XlsxErrorMapper.encoded(IllegalStateException()))
        val madeUp = XlsxErrorMapper.fromThrowable(IllegalStateException("MADE_UP: detail"), call)
        assertEquals(XlsxError(XlsxErrorCodes.INTERNAL, "XLSX host failure: MADE_UP: detail"), madeUp)
    }

    @Test
    fun anEncodedHostOnlyCodeFromThePluginIsInternal() {
        val foreground = IllegalStateException(XlsxErrorCodes.encode(XlsxErrorCodes.UI_REQUIRES_FOREGROUND, "no activity"))
        val error = XlsxErrorMapper.fromThrowable(foreground, call)
        assertEquals(XlsxErrorCodes.INTERNAL, error.code)
        assertEquals("the plugin answered the host-only error code UI_REQUIRES_FOREGROUND: no activity", error.message)
        val storage = IllegalArgumentException(XlsxErrorCodes.encode(XlsxErrorCodes.STORAGE_PERMISSION_DENIED))
        assertEquals(XlsxErrorCodes.INTERNAL, XlsxErrorMapper.fromThrowable(storage, open).code)
    }

    @Test
    fun plainExceptionsMapPerPhase() {
        assertEquals(XlsxError(XlsxErrorCodes.INVALID_ARGUMENT, "invalid argument: bad"), XlsxErrorMapper.fromThrowable(IllegalArgumentException("bad"), call))
        assertEquals(XlsxErrorCodes.PLUGIN_UNAVAILABLE, XlsxErrorMapper.fromThrowable(IllegalStateException("no plugin"), discovery).code)
        assertEquals(XlsxErrorCodes.PLUGIN_UNAVAILABLE, XlsxErrorMapper.fromThrowable(IllegalStateException("binding died"), open).code)
        assertEquals(XlsxErrorCodes.INTERNAL, XlsxErrorMapper.fromThrowable(IllegalStateException("oops"), call).code)
        assertEquals(XlsxErrorCodes.INTERNAL, XlsxErrorMapper.fromThrowable(IllegalStateException("oops"), transfer).code)
        val refused = XlsxErrorMapper.fromThrowable(SecurityException("uid 10123"), call)
        assertEquals(XlsxError(XlsxErrorCodes.PLUGIN_UNAVAILABLE, "XLSX plugin refused the caller: uid 10123"), refused)
        assertEquals(XlsxErrorCodes.FILE_NOT_FOUND, XlsxErrorMapper.fromThrowable(FileNotFoundException("/sdcard/a.xlsx"), open).code)
        assertEquals(XlsxError(XlsxErrorCodes.IO_ERROR, "XLSX transfer failed: pipe"), XlsxErrorMapper.fromThrowable(IOException("pipe"), transfer))
        assertEquals(XlsxError(XlsxErrorCodes.IO_ERROR, "XLSX transfer failed"), XlsxErrorMapper.fromThrowable(IOException(), transfer))
        assertEquals(XlsxErrorCodes.CANCELLED, XlsxErrorMapper.fromThrowable(CancellationException("c"), call).code)
        assertEquals(XlsxErrorCodes.CANCELLED, XlsxErrorMapper.fromThrowable(InterruptedException(), call).code)
        assertEquals(XlsxErrorCodes.CANCELLED, XlsxErrorMapper.fromThrowable(InterruptedIOException(), transfer).code)
        assertEquals(XlsxError(XlsxErrorCodes.INTERNAL, "XLSX host failure: boom"), XlsxErrorMapper.fromThrowable(RuntimeException("boom"), call))
        val timeout = runCatching { runBlocking { withTimeout(1) { delay(1000) } } }.exceptionOrNull()
        assertTrue(timeout is TimeoutCancellationException)
        assertEquals(XlsxErrorCodes.TIMEOUT, XlsxErrorMapper.fromThrowable(timeout!!, call).code)
    }

    @Test
    fun pluginExceptionsPassThroughUnchanged() {
        val error = XlsxError(XlsxErrorCodes.INVALID_FILE, "not a zip archive", sheet = "Sheet1")
        val exception = XlsxPluginException(error)
        assertSame(error, XlsxErrorMapper.fromThrowable(exception, call))
        assertEquals("INVALID_FILE: not a zip archive", exception.message)
        assertEquals(XlsxErrorCodes.INVALID_FILE, exception.code)
        val cause = IOException("disk")
        val failure = XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot read", cause)
        assertEquals(XlsxError(XlsxErrorCodes.IO_ERROR, "cannot read"), failure.error)
        assertSame(cause, failure.cause)
        assertEquals(XlsxErrorMapper.defaultMessage(XlsxErrorCodes.LIMIT_EXCEEDED), XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, null).error.message)
    }

    @Test
    fun theViewerForegroundCheckFailsWithUiRequiresForeground() {
        XlsxViewerLauncher.requireForeground(XlsxScriptCapabilities.VIEW, foreground = true)
        try {
            XlsxViewerLauncher.requireForeground(XlsxScriptCapabilities.VIEW, foreground = false)
            fail("a background host must not open the viewer")
        } catch (e: XlsxPluginException) {
            assertEquals(XlsxErrorCodes.UI_REQUIRES_FOREGROUND, e.code)
            assertEquals("xlsx.view needs AutoJs6 in the foreground to show the viewer", e.error.message)
            assertSame(e.error, XlsxErrorMapper.fromThrowable(e, call))
        }
        val refusedStart = SecurityException("background activity start blocked")
        val launch = XlsxViewerLauncher.foregroundRequired("SheetViewSession.show", refusedStart)
        assertEquals(XlsxErrorCodes.UI_REQUIRES_FOREGROUND, launch.code)
        assertEquals("SheetViewSession.show needs AutoJs6 in the foreground to show the viewer: background activity start blocked", launch.error.message)
        assertSame(refusedStart, launch.cause)
    }

    @Test
    fun aVisibleViewerIsTakenOverOnlyWhenThePluginSupportsIt() {
        assertEquals("viewerReplace", XlsxContract.FEATURE_VIEWER_REPLACE)
        assertTrue(XlsxContract.FEATURE_VIEWER_REPLACE in XlsxContract.FEATURES)
        var asked = 0
        assertEquals("t1", XlsxViewerLauncher.replaceToken(true, "t1") { asked++; true })
        assertNull(XlsxViewerLauncher.replaceToken(true, "t1") { asked++; false })
        assertNull(XlsxViewerLauncher.replaceToken(true, "t1") { asked++; throw IllegalStateException("binder died") })
        assertEquals(3, asked)
        assertNull(XlsxViewerLauncher.replaceToken(false, "t1") { asked++; true })
        assertNull(XlsxViewerLauncher.replaceToken(true, null) { asked++; true })
        assertNull(XlsxViewerLauncher.replaceToken(true, " ") { asked++; true })
        assertEquals("an unsupported or missing session is not asked", 3, asked)
    }

    @Test
    fun aRefusedTakeoverFallsBackOnlyForAClosedSessionInTheForeground() {
        val closed = XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the viewer session t1 is not visible")
        XlsxViewerLauncher.checkTakeoverFallback(closed, XlsxScriptCapabilities.VIEW, foreground = true)
        try {
            XlsxViewerLauncher.checkTakeoverFallback(closed, XlsxScriptCapabilities.VIEW, foreground = false)
            fail("a background host must not fall back to a new viewer")
        } catch (e: XlsxPluginException) {
            assertEquals(XlsxErrorCodes.UI_REQUIRES_FOREGROUND, e.code)
            assertEquals("xlsx.view needs AutoJs6 in the foreground to show the viewer: the viewer session t1 is not visible", e.error.message)
            assertSame(closed, e.cause)
        }
        val io = XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot read")
        for (foreground in listOf(true, false)) {
            try {
                XlsxViewerLauncher.checkTakeoverFallback(io, XlsxScriptCapabilities.VIEW, foreground)
                fail("other failures are rethrown")
            } catch (e: XlsxPluginException) {
                assertSame(io, e)
            }
        }
        val crash = IllegalStateException("boom")
        try {
            XlsxViewerLauncher.checkTakeoverFallback(crash, XlsxScriptCapabilities.VIEW, foreground = true)
            fail("a plain exception is rethrown")
        } catch (e: IllegalStateException) {
            assertSame(crash, e)
        }
    }

    @Test
    fun aTakenOverSessionMustBeVisible() {
        XlsxViewerLauncher.requireTakenOver(true, XlsxScriptCapabilities.VIEW)
        try {
            XlsxViewerLauncher.requireTakenOver(false, XlsxScriptCapabilities.VIEW)
            fail("an unclaimed takeover must fail")
        } catch (e: XlsxPluginException) {
            assertEquals(XlsxErrorCodes.UI_REQUIRES_FOREGROUND, e.code)
            assertEquals("xlsx.view needs AutoJs6 in the foreground to show the viewer: the plugin did not take over the visible viewer", e.error.message)
        }
    }
}
