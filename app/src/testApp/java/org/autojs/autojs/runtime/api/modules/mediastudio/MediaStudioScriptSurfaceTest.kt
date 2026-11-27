package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The script surface the UI thread rule of `video` / `audio` applies to (3-Slate Studio roadmap P1.3): every processing
 * method of contract version 1 (except the plugin 1.1.0 `video.ffmpeg`, board Q27) has a synchronous form, refused on the
 * UI thread, and an `Async` form, allowed there. The modules of AutoJs6 are the plugin part, so the check runs in the app
 * flavor (docs/inrt-slim/ROADMAP.md P6.26); the rule itself is in `MediaStudioScriptPolicyTest`.
 *
 * zh-CN: `video` / `audio` 的 UI 线程规则适用的脚本表面 (3-Slate Studio 路线图 P1.3): 契约版本 1 的每个加工方法 (插件 1.1.0 的 `video.ffmpeg`
 * 除外, 看板 Q27) 都有同步形态 (在 UI 线程上被拒绝) 与 `Async` 形态 (可在 UI 线程上调用). AutoJs6 的模块属于插件部分, 所以检查在 app 风味中进行
 * (docs/inrt-slim/ROADMAP.md P6.26); 规则本身在 `MediaStudioScriptPolicyTest` 中.
 */
class MediaStudioScriptSurfaceTest {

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
