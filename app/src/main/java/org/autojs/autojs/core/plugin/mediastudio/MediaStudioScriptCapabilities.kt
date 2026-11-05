package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.autojs.plugin.mediastudio.api.MediaStudioOps

/**
 * The capability declarations of the `video` / `audio` script methods (3-Slate Studio roadmap D27): `video.record`
 * needs `screen_capture`, plus `media` and `media.recording` (RECORD_AUDIO, the microphone foreground service) when it
 * records sound; `audio.record` needs `media` and `media.recording` (playback capture also needs the screen capture
 * consent the script asked for, as `video.record` does); the processing methods and `tasks` / `cancelAll` need `media`.
 * The same names as the Node bridge manifest ([NodeBridgePermissionManifest]: `screen_recorder.start` and `recorder`),
 * so a project declares one set for both engines. Rhino does not enforce declarations; the table documents them, and
 * the packager and the protocol document read it.
 * zh-CN: `video` / `audio` 脚本方法的能力声明 (3-Slate Studio 路线图 D27): `video.record` 需要 `screen_capture`, 录制声音时另需 `media` 与
 * `media.recording` (RECORD_AUDIO 与麦克风前台服务); `audio.record` 需要 `media` 与 `media.recording` (内录还需要脚本已申请的截图授权, 同
 * `video.record`); 加工方法与 `tasks` / `cancelAll` 需要 `media`. 名称与 Node 桥接清单 ([NodeBridgePermissionManifest] 的 `screen_recorder.start` 与
 * `recorder`) 相同, 项目为两种引擎声明同一组. Rhino 不强制声明; 本表记录声明, 供打包与协议文档使用.
 */
object MediaStudioScriptCapabilities {

    const val VIDEO_RECORD = "video.record"
    const val AUDIO_RECORD = "audio.record"

    /** The host methods that are neither recordings nor plugin operations. zh-CN: 既非录制也非插件操作的宿主方法. */
    val TASK_METHODS: List<String> = listOf("video.tasks", "video.cancelAll", "audio.tasks", "audio.cancelAll")

    /** Every script method this table declares. zh-CN: 本表声明的全部脚本方法. */
    val METHODS: List<String> by lazy {
        listOf(VIDEO_RECORD, AUDIO_RECORD) + MediaStudioOps.SCRIPT_METHODS.keys.filter { MediaStudioOps.SCRIPT_METHODS[it] in MediaStudioOps.PROCESSING } + TASK_METHODS
    }

    /**
     * The capabilities [method] needs; [audio] is the `audio` option of `video.record` (a source key, an object with a
     * `source`, false, null or none). Empty for a method this table does not know.
     * zh-CN: [method] 需要的能力; [audio] 为 `video.record` 的 `audio` 选项 (来源键, 带 `source` 的对象, false, null 或 none). 本表不认识的方法为空.
     */
    fun requiredFor(method: String, audio: Any? = null): List<String> = when (method) {
        VIDEO_RECORD -> if (recordsSound(audio)) {
            listOf(NodeBridgePermissionManifest.SCREEN_CAPTURE, NodeBridgePermissionManifest.MEDIA, NodeBridgePermissionManifest.MEDIA_RECORDING)
        } else {
            listOf(NodeBridgePermissionManifest.SCREEN_CAPTURE)
        }
        AUDIO_RECORD -> listOf(NodeBridgePermissionManifest.MEDIA, NodeBridgePermissionManifest.MEDIA_RECORDING)
        in TASK_METHODS -> listOf(NodeBridgePermissionManifest.MEDIA)
        else -> if (MediaStudioOps.SCRIPT_METHODS[method] in MediaStudioOps.PROCESSING) listOf(NodeBridgePermissionManifest.MEDIA) else emptyList()
    }

    /** The Android permissions of [requiredFor]. zh-CN: [requiredFor] 对应的 Android 权限. */
    fun androidPermissionsFor(method: String, audio: Any? = null): List<String> =
        NodeBridgePermissionManifest.androidPermissionsForCapabilities(requiredFor(method, audio))

    /** Whether the `audio` option of `video.record` records sound. zh-CN: `video.record` 的 `audio` 选项是否录制声音. */
    fun recordsSound(audio: Any?): Boolean = when (audio) {
        null, false, "none" -> false
        is Map<*, *> -> recordsSound(audio["source"] ?: "microphone")
        else -> true
    }
}
