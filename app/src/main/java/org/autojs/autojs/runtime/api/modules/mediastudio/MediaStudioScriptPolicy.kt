package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes

/**
 * Which `video` / `audio` methods may run on the UI thread (3-Slate Studio roadmap P1.3): the forms that wait for the plugin
 * or for a recorder (every synchronous processing method, `probe`, `record`, `tasks`, `version`) fail there with
 * INVALID_OPTIONS before they touch any argument; the `Async` forms, `isAvailable` (a package lookup) and `cancelAll`
 * (which hands the plugin-side cancellation to a background thread when called there) are allowed. A JVM-testable table,
 * so the rule does not depend on a looper.
 * zh-CN: 哪些 `video` / `audio` 方法可以在 UI 线程上运行 (3-Slate Studio 路线图 P1.3): 等待插件或录制器的形态 (全部同步加工方法, `probe`,
 * `record`, `tasks`, `version`) 在那里先于任何参数检查以 INVALID_OPTIONS 失败; `Async` 形态, `isAvailable` (只查询软件包) 与 `cancelAll`
 * (在 UI 线程调用时把插件侧取消交给后台线程) 可以. 这是可在 JVM 上测试的表, 规则不依赖 looper.
 */
object MediaStudioScriptPolicy {

    const val ASYNC_SUFFIX = "Async"

    /** The method names (last segment) that never block. zh-CN: 从不阻塞的方法名 (最后一段). */
    val UI_THREAD_METHODS: Set<String> = setOf("isAvailable", "cancelAll")

    /** The last segment of a dotted method name (`video.subtitles.parse` -> `parse`). zh-CN: 点分方法名的最后一段. */
    fun nameOf(method: String): String = method.substringAfterLast('.')

    /** Whether [method] (e.g. `video.trim`, `audio.mixAsync`) must not run on the UI thread. zh-CN: [method] 是否不得在 UI 线程上运行. */
    fun blocksUiThread(method: String): Boolean {
        val name = nameOf(method)
        if (name in UI_THREAD_METHODS) return false
        return !(name.endsWith(ASYNC_SUFFIX) && name.length > ASYNC_SUFFIX.length)
    }

    /**
     * Throws INVALID_OPTIONS when [method] blocks and [onUiThread]; [message] turns the method name into the localized text
     * (`error_function_called_in_ui_thread`).
     * zh-CN: [method] 会阻塞且 [onUiThread] 时抛出 INVALID_OPTIONS; [message] 把方法名变为本地化文本 (`error_function_called_in_ui_thread`).
     */
    fun checkThread(method: String, onUiThread: Boolean, message: (String) -> String) {
        if (onUiThread && blocksUiThread(method)) {
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, message(method))
        }
    }
}
