package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptableObject

/**
 * The `audio` global of 3-Slate Studio (roadmap P1.3, appendix B.2; Rhino only, board Q22). `record` runs the host's audio
 * recording kernel ([MediaRecordings]); the processing methods hand their requests to the plugin ([MediaStudioCalls]),
 * each with an `Async` form; `tasks` / `cancelAll` see the same task table as `video` (one host token per script).
 *
 * zh-CN: 3-Slate Studio 的 `audio` 全局对象 (路线图 P1.3, 附录 B.2; 仅 Rhino, 看板 Q22). `record` 运行宿主的录音内核 ([MediaRecordings]); 加工方法
 * 把请求交给插件 ([MediaStudioCalls]), 每个都有 `Async` 形态; `tasks` / `cancelAll` 与 `video` 看到同一张任务表 (每个脚本一个宿主 token).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Audio internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards(), AudioBackend {

    private val calls = MediaStudioCalls(scriptRuntime, MODULE)

    private val recordings = MediaRecordings(calls)

    override val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(MediaStudioJsErrors.NAME to MediaStudioJsErrors.constructor(scriptRuntime))
    }

    // ------------------------------------------------------------------ host

    @RhinoRuntimeFunctionInterface
    override fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.isAvailable() }
    }

    @RhinoRuntimeFunctionInterface
    override fun version(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        calls.refuseUiThread("$MODULE.version")
        ensureArgumentsIsEmpty(args) { calls.js(calls.version()) }
    }

    @RhinoRuntimeFunctionInterface
    override fun record(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        calls.refuseUiThread(MediaRecordings.METHOD_AUDIO)
        ensureArgumentsAtMost(args, 2) { a -> recordings.audio(a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun tasks(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        calls.refuseUiThread("$MODULE.tasks")
        ensureArgumentsIsEmpty(args) { calls.js(calls.tasks()) }
    }

    @RhinoRuntimeFunctionInterface
    override fun cancelAll(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.cancelAll().toDouble() }
    }

    // ------------------------------------------------------------------ processing

    @RhinoRuntimeFunctionInterface
    override fun probe(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.probe") {
        ensureArgumentsOnlyOne(args) { src -> calls.probe(MediaStudioOps.AUDIO_PROBE, src) }
    }

    @RhinoRuntimeFunctionInterface
    override fun probeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsOnlyOne(args) { src -> calls.probe(MediaStudioOps.AUDIO_PROBE, src) }
    }

    @RhinoRuntimeFunctionInterface
    override fun trim(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.trim") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_TRIM, "$MODULE.trim", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun trimAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_TRIM, "$MODULE.trimAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun concat(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.concat") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.multi(MediaStudioOps.AUDIO_CONCAT, "$MODULE.concat", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun concatAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.multi(MediaStudioOps.AUDIO_CONCAT, "$MODULE.concatAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun mix(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.mix") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> mixWork("$MODULE.mix", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun mixAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> mixWork("$MODULE.mixAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun volume(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.volume") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_VOLUME, "$MODULE.volume", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun volumeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_VOLUME, "$MODULE.volumeAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun convert(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.convert") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_CONVERT, "$MODULE.convert", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun convertAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_CONVERT, "$MODULE.convertAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.speed") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_SPEED, "$MODULE.speed", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.AUDIO_SPEED, "$MODULE.speedAsync", a) }
    }

    // ------------------------------------------------------------------ work

    /**
     * `mix(inputs[], [output], [options])`: each input is a path or `{src, volume?, at?}`; the paths become the request
     * inputs and the per-input settings `options.tracks` (one object per input, in order, `src` left out).
     * zh-CN: 每个输入为路径或 `{src, volume?, at?}`; 路径成为请求输入, 每个输入的设置成为 `options.tracks` (按顺序每个输入一个对象, 不含 `src`).
     */
    private fun mixWork(method: String, a: Array<Any?>): MediaStudioWork {
        val array = a[0] as? NativeArray ?: throw MediaRecordingCalls.invalid("inputs must be an array, got ${a[0].jsBrief()}")
        val inputs = ArrayList<String>()
        val tracks = ArrayList<Map<String, Any?>>()
        for (index in 0 until array.length.toInt()) {
            when (val item = array.get(index, array)) {
                is CharSequence -> {
                    inputs += calls.path(item, "inputs[$index]")
                    tracks += emptyMap()
                }
                is ScriptableObject -> {
                    if (item is Function || item is NativeArray) throw MediaRecordingCalls.invalid("inputs[$index] must be a path or an object, got ${item.jsBrief()}")
                    val settings = calls.optionsOf(item, "inputs[$index]")
                    inputs += calls.path(settings[KEY_SRC], "inputs[$index].src")
                    tracks += settings - KEY_SRC
                }
                else -> throw MediaRecordingCalls.invalid("inputs[$index] must be a path or an object, got ${item.jsBrief()}")
            }
        }
        val tail = calls.tail(a, 1, method)
        val options = if (tracks.all { it.isEmpty() }) tail.options else tail.options + (OPTION_TRACKS to tracks)
        return calls.submit(calls.plan(MediaStudioOps.AUDIO_MIX, inputs, tail.output, options), tail.onProgress)
    }

    internal companion object {
        const val MODULE = "audio"
        const val KEY_SRC = "src"
        const val OPTION_TRACKS = "tracks"
    }
}
