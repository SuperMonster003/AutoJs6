package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.autojs.autojs.engine.RuntimeMediaStudioBridge
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The declaration table of the `video` / `audio` script methods (3-Slate Studio roadmap D27) lists the methods of the
 * plugin contract and declares what the bridge requires, whose rules packaged apps keep (docs/inrt-slim/ROADMAP.md P6.26).
 *
 * zh-CN: `video` / `audio` 脚本方法的声明表 (3-Slate Studio 路线图 D27) 列出插件契约中的方法, 声明的就是桥接要求的能力, 打包应用保留这些规则
 * (docs/inrt-slim/ROADMAP.md P6.26).
 */
class MediaStudioScriptCapabilitiesTest {

    @Test
    fun theTableListsTheContractMethods() {
        val methods = MediaStudioScriptCapabilities.METHODS
        assertTrue("video.record" in methods)
        assertFalse("video.ffmpeg" in methods)
        assertEquals(2 + 24 + 4, methods.size)
        val processing = MediaStudioOps.SCRIPT_METHODS.filterValues { it in MediaStudioOps.PROCESSING }.keys.toList()
        assertEquals(listOf(MediaRecordingScriptArgs.VIDEO_RECORD, MediaRecordingScriptArgs.AUDIO_RECORD) + processing + MediaRecordingScriptArgs.TASK_METHODS, methods)
    }

    @Test
    fun theTableDeclaresWhatTheBridgeRequires() {
        for (method in MediaStudioScriptCapabilities.METHODS + MediaStudioOps.SCRIPT_METHODS.keys + MediaRecordingScriptArgs.HOST_METHODS) {
            assertEquals(method, RuntimeMediaStudioBridge.requiredFor(method), MediaStudioScriptCapabilities.requiredFor(method))
        }
        // Before the split the processing methods were read from the contract. zh-CN: 拆分之前加工方法读自契约.
        for ((method, op) in MediaStudioOps.SCRIPT_METHODS) {
            val expected = if (op in MediaStudioOps.PROCESSING) listOf(NodeBridgePermissionManifest.MEDIA) else emptyList()
            assertEquals(method, expected, MediaStudioScriptCapabilities.requiredFor(method))
        }
        assertEquals(listOf("android.permission.RECORD_AUDIO"), MediaStudioScriptCapabilities.androidPermissionsFor("audio.record").filter { it == "android.permission.RECORD_AUDIO" })
    }
}
