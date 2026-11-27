package org.autojs.autojs.engine

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.autojs.runtime.api.modules.mediastudio.PackagedAppMediaStudio
import org.json.JSONArray
import java.io.Closeable

/**
 * The part of `video` / `audio` on the Node and Bun bridge that needs the 3-Slate Studio plugin (docs/inrt-slim/ROADMAP.md
 * P6.26, D55): `isAvailable`, `version`, `tasks`, `cancelAll` and the processing methods with their `Async` forms.
 * [RuntimeMediaStudioBridge] answers the recording methods itself and gives every other method of
 * [MediaRecordingScriptArgs.METHODS] to this part: the plugin's in AutoJs6, [PACKAGED_APP] in packaged apps.
 *
 * zh-CN: Node 与 Bun 桥接上 `video` / `audio` 中需要 3-Slate Studio 插件的部分 (docs/inrt-slim/ROADMAP.md P6.26, D55): `isAvailable`, `version`,
 * `tasks`, `cancelAll` 以及加工方法与其 `Async` 形态. [RuntimeMediaStudioBridge] 自己应答录制方法, 把 [MediaRecordingScriptArgs.METHODS] 中的其他方法
 * 交给本部分: AutoJs6 中为插件的实现, 打包应用中为 [PACKAGED_APP].
 */
internal interface RuntimeMediaStudioProcessing : Closeable {

    /** Whether [path] is the output of an unfinished call, which a default output avoids. zh-CN: [path] 是否为未完成调用的输出, 默认输出会避开它. */
    fun isOutput(path: String): Boolean

    /**
     * Answers [method] with the script arguments [args]; [progress] receives the progress events the call asked for with
     * `options.onProgress`. A failure is a `MediaStudioError` the bridge rejects with.
     * zh-CN: 以脚本参数 [args] 应答 [method]; [progress] 接收调用以 `options.onProgress` 要求的进度事件. 失败为桥接用于拒绝的 `MediaStudioError`.
     */
    suspend fun invoke(method: String, args: JSONArray, env: MediaRecordingScriptArgs.Env, progress: (Any?) -> Unit): Any?

    companion object {

        /**
         * The part of a packaged app: every call fails with `MediaStudioError` `PACKAGED_APP_UNAVAILABLE` and the text of
         * P6.10 for the method as the script called it, whether or not the plugin is installed. The facades answer
         * `isAvailable()` false and `cancelAll()` 0 from that code (D65).
         * zh-CN: 打包应用的实现: 每个调用都以 `PACKAGED_APP_UNAVAILABLE` 的 `MediaStudioError` 失败, 文字为 P6.10 的文字, 成员名为脚本调用的方法名,
         * 与插件是否安装无关. 门面据此错误码让 `isAvailable()` 为 false, `cancelAll()` 为 0 (D65).
         */
        val PACKAGED_APP: RuntimeMediaStudioProcessing = object : RuntimeMediaStudioProcessing {
            override fun isOutput(path: String) = false

            override suspend fun invoke(method: String, args: JSONArray, env: MediaRecordingScriptArgs.Env, progress: (Any?) -> Unit): Any? =
                throw PackagedAppMediaStudio.failure(method)

            override fun close() = Unit
        }
    }
}
