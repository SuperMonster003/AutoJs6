package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptableObject

/**
 * `video.subtitles` of 3-Slate Studio (roadmap P1.3, appendix B.1): reading and writing subtitle files (SRT, basic ASS)
 * through the plugin. `parse` answers the array of cues; `write` answers the result object of the written file.
 *
 * zh-CN: 3-Slate Studio 的 `video.subtitles` (路线图 P1.3, 附录 B.1): 经插件读写字幕文件 (SRT, ASS 基础子集). `parse` 返回 cue 数组;
 * `write` 返回所写文件的结果对象.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class VideoSubtitles internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = MediaStudioCalls(scriptRuntime, MODULE)

    @RhinoRuntimeFunctionInterface
    fun parse(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.parse") {
        ensureArgumentsOnlyOne(args) { path -> parseWork(path) }
    }

    @RhinoRuntimeFunctionInterface
    fun parseAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsOnlyOne(args) { path -> parseWork(path) }
    }

    @RhinoRuntimeFunctionInterface
    fun write(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.write") {
        ensureArgumentsLengthInRange(args, 2..3) { a -> writeWork("$MODULE.write", a) }
    }

    @RhinoRuntimeFunctionInterface
    fun writeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 2..3) { a -> writeWork("$MODULE.writeAsync", a) }
    }

    private fun parseWork(path: Any?): MediaStudioWork {
        val src = calls.path(path, "path")
        val request = calls.plan(MediaStudioOps.SUBTITLES_PARSE, listOf(src), null, emptyMap(), registerMedia = false)
        return calls.submit(request, null) { values -> values[MediaStudioResultKeys.CUES] ?: emptyList<Any?>() }
    }

    /**
     * `write(path, cues[], [format])`: the third argument is the format (`"srt"` / `"ass"`) or an options object
     * (`{format, onProgress}`); without one the plugin takes the format from the extension.
     * zh-CN: `write(path, cues[], [format])`: 第三个参数为格式 (`"srt"` / `"ass"`) 或选项对象 (`{format, onProgress}`); 省略时插件按扩展名决定格式.
     */
    private fun writeWork(method: String, a: Array<Any?>): MediaStudioWork {
        val output = calls.path(a[0], "path")
        val cues = a[1] as? NativeArray ?: throw MediaRecordingCalls.invalid("cues must be an array, got ${a[1].jsBrief()}")
        val third = a.getOrNull(2)
        val options = LinkedHashMap<String, Any?>()
        var onProgress: Function? = null
        when {
            third.isJsNullish() -> Unit
            third is CharSequence -> options[OPTION_FORMAT] = third.toString()
            third is ScriptableObject && third !is Function && third !is NativeArray -> {
                options.putAll(calls.optionsOf(third, "options"))
                onProgress = calls.callbackOf(third, MediaRecordingCalls.ON_PROGRESS)
            }
            else -> throw MediaRecordingCalls.invalid("argument 3 of $method must be a format string or an options object, got ${third.jsBrief()}")
        }
        options[OPTION_CUES] = calls.tree(cues)
        val request = calls.plan(MediaStudioOps.SUBTITLES_WRITE, emptyList(), output, options, registerMedia = false)
        return calls.submit(request, onProgress)
    }

    internal companion object {
        const val MODULE = "video.subtitles"
        const val OPTION_CUES = "cues"
        const val OPTION_FORMAT = "format"
    }
}
