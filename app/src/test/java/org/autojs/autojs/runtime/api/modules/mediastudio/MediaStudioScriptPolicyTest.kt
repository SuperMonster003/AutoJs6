package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.Audio
import org.autojs.autojs.runtime.api.modules.mediastudio.Video
import org.autojs.autojs.runtime.api.modules.mediastudio.VideoSubtitles
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The UI thread rule of `video` / `audio` (3-Slate Studio roadmap P1.3) and the script surface it applies to: every
 * processing method of contract version 1 (except the plugin 1.1.0 `video.ffmpeg`, board Q27) has a synchronous form,
 * refused on the UI thread, and an `Async` form, allowed there.
 *
 * zh-CN: `video` / `audio` 的 UI 线程规则 (3-Slate Studio 路线图 P1.3) 及其适用的脚本表面: 契约版本 1 的每个加工方法 (插件 1.1.0 的
 * `video.ffmpeg` 除外, 看板 Q27) 都有同步形态 (在 UI 线程上被拒绝) 与 `Async` 形态 (可在 UI 线程上调用).
 */
class MediaStudioScriptPolicyTest {

    @Test
    fun blockingFormsAreRefusedOnTheUiThread() {
        val blocking = listOf(
            "video.trim", "video.probe", "video.record", "video.tasks", "video.version", "video.frame",
            "video.subtitles.parse", "audio.mix", "audio.record", "audio.tasks",
        )
        blocking.forEach { assertTrue(it, MediaStudioScriptPolicy.blocksUiThread(it)) }
        val allowed = listOf(
            "video.trimAsync", "video.probeAsync", "video.subtitles.writeAsync", "audio.mixAsync",
            "video.isAvailable", "audio.isAvailable", "video.cancelAll", "audio.cancelAll",
        )
        allowed.forEach { assertFalse(it, MediaStudioScriptPolicy.blocksUiThread(it)) }
        // A bare "Async" is not an asynchronous form. zh-CN: 单独的 "Async" 不是异步形态.
        assertTrue(MediaStudioScriptPolicy.blocksUiThread("video.Async"))
    }

    @Test
    fun checkThreadThrowsInvalidOptionsWithTheLocalizedMessage() {
        val error = assertThrows(MediaStudioPluginException::class.java) {
            MediaStudioScriptPolicy.checkThread("video.trim", onUiThread = true) { "$it cannot be called on the UI thread" }
        }
        assertEquals(MediaStudioErrorCodes.INVALID_OPTIONS, error.code)
        assertEquals("video.trim cannot be called on the UI thread", error.error.message)
        MediaStudioScriptPolicy.checkThread("video.trim", onUiThread = false) { fail("no message off the UI thread"); "" }
        MediaStudioScriptPolicy.checkThread("video.trimAsync", onUiThread = true) { fail("no message for an Async form"); "" }
        MediaStudioScriptPolicy.checkThread("audio.cancelAll", onUiThread = true) { fail("cancelAll is allowed"); "" }
    }

    @Test
    fun everyProcessingMethodHasASynchronousAndAnAsyncForm() {
        val classes = mapOf(
            "video" to Video::class.java,
            "video.subtitles" to VideoSubtitles::class.java,
            "audio" to Audio::class.java,
        )
        val methods = classes.mapValues { (_, type) ->
            type.declaredMethods
                .filter { it.parameterTypes.contentEquals(arrayOf(ScriptRuntime::class.java, Array<Any>::class.java)) }
                .map { it.name }
                .toSet()
        }
        val expected = MediaStudioOps.SCRIPT_METHODS.filterValues { it in MediaStudioOps.PROCESSING }.keys
        assertEquals(24, expected.size)
        expected.forEach { method ->
            val module = method.substringBeforeLast('.')
            val name = MediaStudioScriptPolicy.nameOf(method)
            val names = methods.getValue(module)
            assertTrue("$method is missing", name in names)
            assertTrue("${method}Async is missing", "${name}Async" in names)
            assertTrue(MediaStudioScriptPolicy.blocksUiThread(method))
            assertFalse(MediaStudioScriptPolicy.blocksUiThread("${method}Async"))
        }
        // Plugin 1.1.0 operations are not part of the 1.0.0 surface (board Q27). zh-CN: 插件 1.1.0 的操作不在 1.0.0 表面中 (看板 Q27).
        assertFalse("ffmpeg" in methods.getValue("video"))
        // The host methods. zh-CN: 宿主自行实现的方法.
        listOf("isAvailable", "version", "record", "tasks", "cancelAll").forEach { name ->
            assertTrue("video.$name", name in methods.getValue("video"))
            assertTrue("audio.$name", name in methods.getValue("audio"))
        }
    }
}
