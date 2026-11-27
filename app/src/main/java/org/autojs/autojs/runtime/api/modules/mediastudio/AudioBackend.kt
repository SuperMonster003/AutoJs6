package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime

/**
 * The members of the `audio` module object that [AudioModule] hands its arguments to (docs/inrt-slim/ROADMAP.md P6.26,
 * D55): [Audio] in AutoJs6, whose processing methods call the 3-Slate Studio plugin, and [PackagedAppAudio] in packaged
 * apps, where `record` works as in AutoJs6 and the members that need the plugin fail with the code
 * `PACKAGED_APP_UNAVAILABLE`.
 *
 * zh-CN: [AudioModule] 把参数交给的 `audio` 模块对象成员 (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为加工方法调用 3-Slate Studio 插件的
 * [Audio], 打包应用中为 [PackagedAppAudio], 其 `record` 与 AutoJs6 中相同, 需要插件的成员以错误码 `PACKAGED_APP_UNAVAILABLE` 失败.
 */
interface AudioBackend {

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

    fun mix(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun mixAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun volume(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun volumeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun convert(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun convertAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any?
}
