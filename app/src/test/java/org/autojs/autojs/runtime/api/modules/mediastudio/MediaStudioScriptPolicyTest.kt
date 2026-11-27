package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The UI thread rule of `video` / `audio` (3-Slate Studio roadmap P1.3): synchronous forms are refused on the UI thread,
 * `Async` forms are allowed there. The script surface it applies to is checked in the app flavor
 * (`MediaStudioScriptSurfaceTest`, docs/inrt-slim/ROADMAP.md P6.26).
 *
 * zh-CN: `video` / `audio` 的 UI 线程规则 (3-Slate Studio 路线图 P1.3): 同步形态在 UI 线程上被拒绝, `Async` 形态可在 UI 线程上调用. 规则适用的
 * 脚本表面在 app 风味中检查 (`MediaStudioScriptSurfaceTest`, docs/inrt-slim/ROADMAP.md P6.26).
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
}
