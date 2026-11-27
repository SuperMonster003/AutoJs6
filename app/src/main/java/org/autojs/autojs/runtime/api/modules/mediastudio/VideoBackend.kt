package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime

/**
 * The members of the `video` module object that [VideoModule] hands its arguments to (docs/inrt-slim/ROADMAP.md P6.26,
 * D55): `Video` in AutoJs6, whose processing methods call the 3-Slate Studio plugin, and [PackagedAppVideo] in packaged
 * apps, where `record` works as in AutoJs6 and the members that need the plugin fail with the code
 * `PACKAGED_APP_UNAVAILABLE`.
 *
 * zh-CN: [VideoModule] 把参数交给的 `video` 模块对象成员 (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为加工方法调用 3-Slate Studio 插件的
 * `Video`, 打包应用中为 [PackagedAppVideo], 其 `record` 与 AutoJs6 中相同, 需要插件的成员以错误码 `PACKAGED_APP_UNAVAILABLE` 失败.
 */
interface VideoBackend {

    /** The data properties of the module object (the `MediaStudioError` class). zh-CN: 模块对象的数据属性 (`MediaStudioError` 类). */
    val scriptProperties: List<Pair<Any, Any?>>

    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun version(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun record(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun tasks(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun cancelAll(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun probe(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun probeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun trim(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun trimAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun concat(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun concatAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun transform(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun transformAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun overlay(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun overlayAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun frames(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun framesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun frame(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun frameAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun thumbnail(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun thumbnailAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun toGif(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun toGifAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun extractAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun extractAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun removeAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun removeAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun transcode(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun transcodeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun compose(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun composeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun burnSubtitles(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun burnSubtitlesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?
}
