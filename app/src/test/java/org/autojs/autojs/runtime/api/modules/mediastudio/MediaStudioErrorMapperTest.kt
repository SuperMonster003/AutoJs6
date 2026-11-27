package org.autojs.autojs.runtime.api.modules.mediastudio

import kotlinx.coroutines.CancellationException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.util.TimeZone

/**
 * The error code mapping of `video` / `audio` (3-Slate Studio roadmap appendix C.3, P1.3) and the D14 file names the
 * host shares with the plugin.
 *
 * zh-CN: `video` / `audio` 的错误码映射 (3-Slate Studio 路线图附录 C.3, P1.3) 以及宿主与插件共用的 D14 文件名.
 */
class MediaStudioErrorMapperTest {

    @Test
    fun unknownCodesBecomeInternalErrors() {
        val unknown = MediaStudioErrorMapper.normalize("WEIRD", "detail", taskId = 7)
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, unknown.code)
        assertEquals("unknown error code WEIRD: detail", unknown.message)
        assertEquals(7, unknown.taskId)
        assertEquals("unknown error code WEIRD", MediaStudioErrorMapper.normalize("WEIRD", null).message)
        val blank = MediaStudioErrorMapper.normalize(" PLUGIN_DISABLED ", " ")
        assertEquals(MediaStudioErrorCodes.PLUGIN_DISABLED, blank.code)
        assertEquals("the media studio plugin is disabled", blank.message)
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, MediaStudioErrorMapper.normalize(null, null).code)
        val long = MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.IO_ERROR, "x".repeat(MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS + 10))
        assertEquals(MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS, long.message.length)
        // A surrogate pair is never split. zh-CN: 不拆开代理对.
        assertEquals("ab", MediaStudioErrorMapper.truncateChars("ab😀", 3))
    }

    @Test
    fun everyCodeHasADefaultMessage() {
        MediaStudioErrorCodes.ALL.forEach { code ->
            val message = MediaStudioErrorMapper.defaultMessage(code)
            assertTrue(code, message.isNotBlank())
            assertEquals(code, MediaStudioErrorMapper.normalize(code, null).code)
        }
    }

    @Test
    fun throwablesMapPerPhase() {
        fun map(throwable: Throwable, phase: MediaStudioErrorMapper.Phase = MediaStudioErrorMapper.Phase.CALL, taskId: Int? = null) =
            MediaStudioErrorMapper.fromThrowable(throwable, phase, taskId)

        assertEquals(MediaStudioErrorCodes.TASK_CANCELLED, map(CancellationException("stop")).code)
        assertEquals(MediaStudioErrorCodes.TASK_CANCELLED, map(InterruptedException()).code)
        assertEquals(MediaStudioErrorCodes.TASK_CANCELLED, map(InterruptedIOException()).code)
        assertEquals(MediaStudioErrorCodes.IO_ERROR, map(IOException("broken pipe")).code)
        assertEquals("media transfer failed: broken pipe", map(IOException("broken pipe")).message)
        assertEquals(MediaStudioErrorCodes.LIMIT_EXCEEDED, map(OutOfMemoryError()).code)
        assertEquals(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, map(SecurityException("caller")).code)
        assertEquals(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, map(UnsupportedOperationException()).code)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, map(IllegalArgumentException("bad")).code)
        assertEquals(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, map(IllegalStateException("gone"), MediaStudioErrorMapper.Phase.DISCOVERY).code)
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, map(IllegalStateException("gone"), MediaStudioErrorMapper.Phase.TASK).code)
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, map(RuntimeException("boom")).code)
        // Codes the plugin encoded into an exception message win over the exception type.
        // zh-CN: 插件编码进异常消息的错误码优先于异常类型.
        val encoded = map(IllegalArgumentException("INVALID_OPTIONS: NOT_IMPLEMENTED: overlay"), taskId = 3)
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, encoded.code)
        assertEquals("NOT_IMPLEMENTED: overlay", encoded.message)
        assertEquals(3, encoded.taskId)
        assertEquals(MediaStudioErrorCodes.STORAGE_PERMISSION_DENIED, map(SecurityException("STORAGE_PERMISSION_DENIED")).code)
        assertEquals(MediaStudioErrorCodes.TASK_LIMIT, map(IllegalStateException("TASK_LIMIT: 4 unfinished tasks")).code)
        assertNull(MediaStudioErrorMapper.encoded(RuntimeException("plain message")))
    }

    @Test
    fun wrapKeepsHostFailuresAndAddsTheTaskId() {
        val failure = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.CODEC_ERROR, "encoder died")
        assertSame(failure, MediaStudioErrorMapper.wrap(failure, MediaStudioErrorMapper.Phase.TASK))
        val tagged = MediaStudioErrorMapper.wrap(failure, MediaStudioErrorMapper.Phase.TASK, taskId = 9)
        assertEquals(9, tagged.taskId)
        assertEquals(MediaStudioErrorCodes.CODEC_ERROR, tagged.code)
        val wrapped = MediaStudioErrorMapper.wrap(IOException("eof"), MediaStudioErrorMapper.Phase.CALL)
        assertEquals("IO_ERROR: media transfer failed: eof", wrapped.message)
        assertTrue(wrapped.cause is IOException)
    }

    @Test
    fun d14FileNames() {
        val utc = TimeZone.getTimeZone("UTC")
        val at = 1_793_926_923_000L
        assertEquals("clip-trim-20261106-010203.mp4", MediaStudioOutputPaths.defaultFileName("/a/clip.mp4", "trim", ".MP4", at, utc))
        assertEquals(".hidden-trim-20261106-010203.mp4", MediaStudioOutputPaths.defaultFileName("/a/.hidden", "trim", "mp4", at, utc))
        assertEquals("a_b-trim-20261106-010203.mp4", MediaStudioOutputPaths.defaultFileName("/a/a:b.mp4", "trim", "mp4", at, utc))
        assertEquals("slate-concat-20261106-010203.mp4", MediaStudioOutputPaths.defaultFileName(null, "concat", "mp4", at, utc))
        assertThrows(IllegalArgumentException::class.java) { MediaStudioOutputPaths.defaultFileName(null, "trim", "", at, utc) }
        assertEquals("/s/Music/3-Slate Studio", MediaStudioOutputPaths.defaultDirectory("/s/", audio = true))
        assertEquals("/s/Movies/AutoJs6", MediaStudioOutputPaths.recordingDirectory("/s", audio = false))
        assertEquals("/d/x", MediaStudioOutputPaths.uniquePath("/d/x") { false })
        assertEquals("/d/x-2", MediaStudioOutputPaths.uniquePath("/d/x") { it == "/d/x" || it == "/d/x-1" })
        val full = assertThrows(MediaStudioPluginException::class.java) { MediaStudioOutputPaths.uniquePath("/d/x.mp4") { true } }
        assertEquals(MediaStudioErrorCodes.IO_ERROR, full.code)
        assertEquals("name", MediaStudioOutputPaths.sanitize(" name.. "))
    }
}
