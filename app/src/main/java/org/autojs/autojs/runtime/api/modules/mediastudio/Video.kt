package org.autojs.autojs.runtime.api.modules.mediastudio

import android.graphics.BitmapFactory
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioRequests
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioValues
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptableObject
import java.io.File
import java.util.UUID

/**
 * The `video` global of 3-Slate Studio (roadmap P1.3, appendix B.1; Rhino only, board Q22). `record` runs the host's screen
 * recording kernel ([MediaRecordings]); the processing methods check their options on the host first and hand the request
 * to the plugin ([MediaStudioCalls]); each one has an `Async` form returning a Promise. Arguments after the required ones
 * are mapped by type (board Q27): a string is the output path, an object the options. Every failure is a `MediaStudioError`.
 *
 * zh-CN: 3-Slate Studio 的 `video` 全局对象 (路线图 P1.3, 附录 B.1; 仅 Rhino, 看板 Q22). `record` 运行宿主的录屏内核 ([MediaRecordings]); 加工方法
 * 先在宿主侧检查选项, 再把请求交给插件 ([MediaStudioCalls]); 每个都有返回 Promise 的 `Async` 形态. 必需参数之后的参数按类型映射 (看板 Q27):
 * 字符串为输出路径, 对象为选项. 所有失败都是 `MediaStudioError`.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Video internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards(), VideoBackend {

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
        calls.refuseUiThread(MediaRecordings.METHOD_VIDEO)
        ensureArgumentsAtMost(args, 2) { a -> recordings.video(a) }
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
        ensureArgumentsOnlyOne(args) { src -> calls.probe(MediaStudioOps.PROBE, src) }
    }

    @RhinoRuntimeFunctionInterface
    override fun probeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsOnlyOne(args) { src -> calls.probe(MediaStudioOps.PROBE, src) }
    }

    @RhinoRuntimeFunctionInterface
    override fun trim(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.trim") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRIM, "$MODULE.trim", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun trimAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRIM, "$MODULE.trimAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun concat(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.concat") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.multi(MediaStudioOps.CONCAT, "$MODULE.concat", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun concatAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.multi(MediaStudioOps.CONCAT, "$MODULE.concatAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.speed") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.SPEED, "$MODULE.speed", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.SPEED, "$MODULE.speedAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun transform(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.transform") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRANSFORM, "$MODULE.transform", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun transformAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRANSFORM, "$MODULE.transformAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun overlay(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.overlay") {
        ensureArgumentsLengthInRange(args, 2..4) { a -> overlayWork("$MODULE.overlay", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun overlayAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 2..4) { a -> overlayWork("$MODULE.overlayAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun frames(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.frames") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> framesWork("$MODULE.frames", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun framesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> framesWork("$MODULE.framesAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun frame(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.frame") {
        ensureArgumentsLengthInRange(args, 2..3) { a -> frameWork("$MODULE.frame", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun frameAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 2..3) { a -> frameWork("$MODULE.frameAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun thumbnail(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.thumbnail") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.THUMBNAIL, "$MODULE.thumbnail", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun thumbnailAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.THUMBNAIL, "$MODULE.thumbnailAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun toGif(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.toGif") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TO_GIF, "$MODULE.toGif", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun toGifAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TO_GIF, "$MODULE.toGifAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun extractAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.extractAudio") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.EXTRACT_AUDIO, "$MODULE.extractAudio", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun extractAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.EXTRACT_AUDIO, "$MODULE.extractAudioAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun removeAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.removeAudio") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.REMOVE_AUDIO, "$MODULE.removeAudio", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun removeAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.REMOVE_AUDIO, "$MODULE.removeAudioAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun transcode(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.transcode") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRANSCODE, "$MODULE.transcode", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun transcodeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> calls.single(MediaStudioOps.TRANSCODE, "$MODULE.transcodeAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun compose(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.compose") {
        ensureArgumentsLengthInRange(args, 1..3) { a -> composeWork("$MODULE.compose", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun composeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 1..3) { a -> composeWork("$MODULE.composeAsync", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun burnSubtitles(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.sync("$MODULE.burnSubtitles") {
        ensureArgumentsLengthInRange(args, 2..4) { a -> burnSubtitlesWork("$MODULE.burnSubtitles", a) }
    }

    @RhinoRuntimeFunctionInterface
    override fun burnSubtitlesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.async {
        ensureArgumentsLengthInRange(args, 2..4) { a -> burnSubtitlesWork("$MODULE.burnSubtitlesAsync", a) }
    }

    // ------------------------------------------------------------------ work

    /** `overlay(src, overlays[], [output], [options])`: the array goes to `options.overlays`. zh-CN: 数组放入 `options.overlays`. */
    private fun overlayWork(method: String, a: Array<Any?>): MediaStudioWork {
        val src = calls.path(a[0], "src")
        val overlays = a[1] as? NativeArray ?: throw MediaRecordingCalls.invalid("overlays must be an array, got ${a[1].jsBrief()}")
        val tail = calls.tail(a, 2, method)
        val options = tail.options + (OPTION_OVERLAYS to calls.tree(overlays))
        return calls.submit(calls.plan(MediaStudioOps.OVERLAY, listOf(src), tail.output, options), tail.onProgress)
    }

    /** `frames(src, [options], [outputDir])`: answers the array of frame paths. zh-CN: 返回帧路径数组. */
    private fun framesWork(method: String, a: Array<Any?>): MediaStudioWork {
        val src = calls.path(a[0], "src")
        val tail = calls.tail(a, 1, method)
        val request = calls.plan(MediaStudioOps.FRAMES, listOf(src), tail.output, tail.options)
        return calls.submit(request, tail.onProgress) { values -> values[MediaStudioResultKeys.PATHS] ?: emptyList<String>() }
    }

    /**
     * `frame(src, at, [options])`: the plugin writes one frame to a hidden temporary image beside the default outputs (not
     * registered in the media store, board Q25); the host decodes it into an `Image` and deletes the file.
     * zh-CN: `frame(src, at, [options])`: 插件把一帧写到默认输出目录中的隐藏临时图片 (不登记媒体库, 看板 Q25); 宿主解码为 `Image` 后删除文件.
     */
    private fun frameWork(method: String, a: Array<Any?>): MediaStudioWork {
        val src = calls.path(a[0], "src")
        val at = (a[1] as? Number)?.toDouble()?.takeIf { it.isFinite() }
            ?: throw MediaRecordingCalls.invalid("at must be a finite number of milliseconds, got ${a[1].jsBrief()}")
        val tail = calls.tail(a, 2, method)
        if (tail.output != null) throw MediaRecordingCalls.invalid("$method answers an Image and takes no output path")
        val extension = when (val format = tail.options[OPTION_FORMAT]) {
            null -> FRAME_FORMAT
            // Checked here: the request carries the hidden temporary name, which an error must not show.
            // zh-CN: 在此检查: 请求里是隐藏的临时文件名, 错误消息不应露出它.
            is String -> MediaStudioRequests.frameExtension(format, FRAME_FORMAT)
            else -> throw MediaRecordingCalls.invalid("options.format must be a string, got ${format.jsBrief()}")
        }
        val temp = File(MediaStudioOutputPaths.defaultDirectory(calls.storageRoot, false), ".frame-${UUID.randomUUID()}.$extension")
        val options = tail.options + (OPTION_AT to at)
        val request = calls.plan(MediaStudioOps.FRAME, listOf(src), temp.path, options, registerMedia = false)
        return calls.submit(request, tail.onProgress) { values ->
            val written = (values[MediaStudioResultKeys.PATH] as? String)?.let(::File) ?: temp
            try {
                val bitmap = BitmapFactory.decodeFile(written.path)
                    ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "cannot decode the frame image ${written.name}")
                ImageWrapper.ofBitmap(scriptRuntime, bitmap)
            } finally {
                written.delete()
                if (written != temp) temp.delete()
            }
        }
    }

    /** `compose(timeline, [output], [options])`: the timeline object of appendix B.4. zh-CN: 附录 B.4 的时间线对象. */
    private fun composeWork(method: String, a: Array<Any?>): MediaStudioWork {
        val value = a[0]
        if (value.isJsNullish() || value is NativeArray || value !is ScriptableObject || value is Function) {
            throw MediaRecordingCalls.invalid("timeline must be an object, got ${value.jsBrief()}")
        }
        @Suppress("UNCHECKED_CAST")
        val timeline = calls.tree(value) as Map<String, Any?>
        val tail = calls.tail(a, 1, method)
        val normalized = MediaStudioValues.normalizeMap(timeline, "timeline")
        return calls.submit(calls.plan(MediaStudioOps.COMPOSE, emptyList(), tail.output, tail.options, timeline = normalized), tail.onProgress)
    }

    /**
     * `burnSubtitles(src, subtitles, [style], [output])`: a subtitle file path goes to `options.subtitles`, an array of cues
     * to `options.cues`; the object after it is the style (`options.style`, its `onProgress` taken out).
     * zh-CN: 字幕文件路径放入 `options.subtitles`, cue 数组放入 `options.cues`; 其后的对象为样式 (`options.style`, 取出其中的 `onProgress`).
     */
    private fun burnSubtitlesWork(method: String, a: Array<Any?>): MediaStudioWork {
        val src = calls.path(a[0], "src")
        val subtitles: Pair<String, Any?> = when (val value = a[1]) {
            is NativeArray -> OPTION_CUES to calls.tree(value)
            is CharSequence -> OPTION_SUBTITLES to calls.path(value, "subtitles")
            else -> throw MediaRecordingCalls.invalid("subtitles must be a subtitle file path or an array of cues, got ${value.jsBrief()}")
        }
        val tail = calls.tail(a, 2, method)
        val options = buildMap<String, Any?> {
            put(subtitles.first, subtitles.second)
            if (tail.options.isNotEmpty()) put(OPTION_STYLE, tail.options)
        }
        return calls.submit(calls.plan(MediaStudioOps.BURN_SUBTITLES, listOf(src), tail.output, options), tail.onProgress)
    }

    internal companion object {

        const val MODULE = "video"

        const val OPTION_AT = "at"
        const val OPTION_CUES = "cues"
        const val OPTION_FORMAT = "format"
        const val OPTION_OVERLAYS = "overlays"
        const val OPTION_STYLE = "style"
        const val OPTION_SUBTITLES = "subtitles"

        const val FRAME_FORMAT = "png"
    }
}
