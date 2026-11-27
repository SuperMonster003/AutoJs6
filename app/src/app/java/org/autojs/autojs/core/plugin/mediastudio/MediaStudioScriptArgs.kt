package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.AUDIO
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.AUDIO_RECORD
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.Env
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.HOST_METHODS
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.METHODS
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.ON_PROGRESS
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.ON_STOP
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.RECORD_CONTROLS
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.SUBTITLES
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.VIDEO
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.VIDEO_RECORD
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.arity
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.briefOf
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.callbackOf
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.canonical
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.invalid
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.moduleOf
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.path
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.tail
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs.values
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioOutputPaths
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.json.JSONArray
import java.util.UUID

/**
 * The processing part of the `video` / `audio` methods of the Node and Bun runtimes on the host (3-Slate Studio roadmap
 * P1.6, board Q22 (B)): `isAvailable`, `version`, `tasks`, `cancelAll` and the processing methods (the `Async` forms
 * included), mapped by the rules of the Rhino modules into the same requests. The method surface, the recording methods
 * and the argument rules every method shares are in [MediaRecordingScriptArgs], which packaged apps keep
 * (docs/inrt-slim/ROADMAP.md P6.26, D55). Pure Kotlin over org.json.
 *
 * zh-CN: 宿主上 Node 与 Bun 运行时 `video` / `audio` 方法的加工部分 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B)): `isAvailable`, `version`, `tasks`,
 * `cancelAll` 与加工方法 (含 `Async` 形态), 按 Rhino 模块的规则映射为相同的请求. 方法表, 录制方法以及所有方法共用的参数规则在
 * [MediaRecordingScriptArgs] 中, 打包应用保留它 (docs/inrt-slim/ROADMAP.md P6.26, D55). 基于 org.json 的纯 Kotlin.
 */
object MediaStudioScriptArgs {

    private const val FRAME_FORMAT = "png"

    /** The processing methods of plugin 1.0.0 (`video.ffmpeg` waits for plugin 1.1.0). zh-CN: 插件 1.0.0 的加工方法 (`video.ffmpeg` 等待插件 1.1.0). */
    val PROCESSING_METHODS: List<String> = MediaStudioOps.SCRIPT_METHODS.filterValues { it in MediaStudioOps.PROCESSING }.keys.toList()

    /** What the host does for one call. zh-CN: 宿主对一次调用要做的事. */
    sealed class Call {
        /** `isAvailable`, `version`, `tasks` or `cancelAll` of [module]; [name] is the bare method name. zh-CN: [module] 的宿主方法; [name] 为不带模块的方法名. */
        data class Host(val module: String, val name: String) : Call()

        /** `probe(src)`. zh-CN: `probe(src)`. */
        data class Probe(val op: String, val path: String) : Call()

        /**
         * A plugin task of [module]; [answer] shapes its result, [frame] is the temporary image of `frame`.
         * zh-CN: [module] 的插件任务; [answer] 决定结果的形态, [frame] 为 `frame` 的临时图片.
         */
        data class Task(val module: String, val request: MediaStudioRequest, val onProgress: Boolean, val answer: Answer, val frame: String? = null) : Call()
    }

    /** How the completion values of a task become its result. zh-CN: 任务完成值变为结果的方式. */
    enum class Answer {
        /** The values with the task id, as received. zh-CN: 原样的值, 外加任务号. */
        VALUES,
        /** The `paths` array of `frames`. zh-CN: `frames` 的 `paths` 数组. */
        PATHS,
        /** The `cues` array of `subtitles.parse`. zh-CN: `subtitles.parse` 的 `cues` 数组. */
        CUES,
        /** The image of `frame`. zh-CN: `frame` 的图片. */
        IMAGE,
    }

    /**
     * The [Call] of `isAvailable`, `version`, `tasks`, `cancelAll` or a processing method; the recording methods are
     * [MediaRecordingScriptArgs]'s, any other name is INVALID_OPTIONS.
     * zh-CN: `isAvailable`, `version`, `tasks`, `cancelAll` 或加工方法的 [Call]; 录制方法由 [MediaRecordingScriptArgs] 映射, 其他名称为 INVALID_OPTIONS.
     */
    fun map(method: String, args: JSONArray, env: Env): Call {
        val name = canonical(method)
        if (method !in METHODS || name in RECORD_CONTROLS || name == VIDEO_RECORD || name == AUDIO_RECORD) {
            throw invalid("unknown media studio processing method $method")
        }
        val values = values(args)
        if (name in HOST_METHODS) {
            arity(method, values, 0..0)
            return Call.Host(name.substringBefore('.'), name.substringAfter('.'))
        }
        val op = MediaStudioOps.SCRIPT_METHODS.getValue(name)
        val module = moduleOf(name)
        return when (op) {
            MediaStudioOps.PROBE, MediaStudioOps.AUDIO_PROBE -> {
                arity(method, values, 1..1)
                Call.Probe(op, path(values[0], "src", env))
            }
            MediaStudioOps.CONCAT, MediaStudioOps.AUDIO_CONCAT -> {
                arity(method, values, 1..3)
                val sources = paths(values[0], "sources", env)
                val tail = tail(values, 1, method, env)
                task(module, op, sources, tail.output, tail.options, tail.onProgress, env)
            }
            MediaStudioOps.OVERLAY -> {
                arity(method, values, 2..4)
                val src = path(values[0], "src", env)
                val overlays = values[1] as? List<*> ?: throw invalid("overlays must be an array, got ${briefOf(values[1])}")
                val tail = tail(values, 2, method, env)
                task(module, op, listOf(src), tail.output, tail.options + (OPTION_OVERLAYS to overlays), tail.onProgress, env)
            }
            MediaStudioOps.FRAMES -> {
                arity(method, values, 1..3)
                val src = path(values[0], "src", env)
                val tail = tail(values, 1, method, env)
                task(module, op, listOf(src), tail.output, tail.options, tail.onProgress, env, answer = Answer.PATHS)
            }
            MediaStudioOps.FRAME -> frame(method, values, env)
            MediaStudioOps.COMPOSE -> {
                arity(method, values, 1..3)
                val timeline = values[0] as? Map<*, *> ?: throw invalid("timeline must be an object, got ${briefOf(values[0])}")
                val tail = tail(values, 1, method, env)
                val normalized = clipSourcesResolved(MediaStudioValues.normalizeMap(timeline, "timeline"), env)
                task(module, op, emptyList(), tail.output, tail.options, tail.onProgress, env, timeline = normalized)
            }
            MediaStudioOps.BURN_SUBTITLES -> {
                arity(method, values, 2..4)
                val src = path(values[0], "src", env)
                val subtitles: Pair<String, Any?> = when (val value = values[1]) {
                    is List<*> -> OPTION_CUES to value
                    is String -> OPTION_SUBTITLES to path(value, "subtitles", env)
                    else -> throw invalid("subtitles must be a subtitle file path or an array of cues, got ${briefOf(value)}")
                }
                val tail = tail(values, 2, method, env)
                val options = buildMap<String, Any?> {
                    put(subtitles.first, subtitles.second)
                    if (tail.options.isNotEmpty()) put(OPTION_STYLE, tail.options)
                }
                task(module, op, listOf(src), tail.output, options, tail.onProgress, env)
            }
            MediaStudioOps.AUDIO_MIX -> mix(method, values, env)
            MediaStudioOps.SUBTITLES_PARSE -> {
                arity(method, values, 1..1)
                val src = path(values[0], "path", env)
                task(module, op, listOf(src), null, emptyMap(), false, env, registerMedia = false, answer = Answer.CUES)
            }
            MediaStudioOps.SUBTITLES_WRITE -> subtitlesWrite(method, values, env)
            else -> {
                arity(method, values, 1..3)
                val src = path(values[0], "src", env)
                val tail = tail(values, 1, method, env)
                task(module, op, listOf(src), tail.output, tail.options, tail.onProgress, env)
            }
        }
    }

    // ------------------------------------------------------------------ methods

    /** `frame(src, at, [options])`: a hidden temporary image beside the default outputs (board Q25). zh-CN: 默认输出目录中的隐藏临时图片 (看板 Q25). */
    private fun frame(method: String, values: List<Any?>, env: Env): Call {
        arity(method, values, 2..3)
        val src = path(values[0], "src", env)
        val at = (values[1] as? Double)?.takeIf { it.isFinite() }
            ?: throw invalid("at must be a finite number of milliseconds, got ${briefOf(values[1])}")
        val tail = tail(values, 2, method, env)
        if (tail.output != null) throw invalid("$method answers an Image and takes no output path")
        val extension = when (val format = tail.options[OPTION_FORMAT]) {
            null -> FRAME_FORMAT
            is String -> MediaStudioRequests.frameExtension(format, FRAME_FORMAT)
            else -> throw invalid("options.format must be a string, got ${briefOf(format)}")
        }
        // Joined as text, not with File, so the mapping stays the same on every JVM. zh-CN: 以文本拼接而不用 File, 使映射在任何 JVM 上都一致.
        val temp = MediaStudioOutputPaths.defaultDirectory(env.storageRoot, false) + "/.frame-${UUID.randomUUID()}.$extension"
        return task(VIDEO, MediaStudioOps.FRAME, listOf(src), temp, tail.options + (OPTION_AT to at), tail.onProgress, env,
            registerMedia = false, answer = Answer.IMAGE, frame = temp)
    }

    /** `mix(inputs[], [output], [options])`: each input is a path or `{src, volume?, at?}`. zh-CN: 每个输入为路径或 `{src, volume?, at?}`. */
    private fun mix(method: String, values: List<Any?>, env: Env): Call {
        arity(method, values, 1..3)
        val array = values[0] as? List<*> ?: throw invalid("inputs must be an array, got ${briefOf(values[0])}")
        val inputs = ArrayList<String>()
        val tracks = ArrayList<Map<String, Any?>>()
        array.forEachIndexed { index, item ->
            when (item) {
                is String -> {
                    inputs += path(item, "inputs[$index]", env)
                    tracks += emptyMap()
                }
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    val settings = (item as Map<String, Any?>).filterKeys { it != ON_PROGRESS && it != ON_STOP }
                    inputs += path(settings[KEY_SRC], "inputs[$index].src", env)
                    tracks += settings - KEY_SRC
                }
                else -> throw invalid("inputs[$index] must be a path or an object, got ${briefOf(item)}")
            }
        }
        val tail = tail(values, 1, method, env)
        val options = if (tracks.all { it.isEmpty() }) tail.options else tail.options + (OPTION_TRACKS to tracks)
        return task(AUDIO, MediaStudioOps.AUDIO_MIX, inputs, tail.output, options, tail.onProgress, env)
    }

    /** `subtitles.write(path, cues[], [format])`: the third argument is a format string or `{format, onProgress}`. zh-CN: 第三个参数为格式字符串或 `{format, onProgress}`. */
    private fun subtitlesWrite(method: String, values: List<Any?>, env: Env): Call {
        arity(method, values, 2..3)
        val output = path(values[0], "path", env)
        val cues = values[1] as? List<*> ?: throw invalid("cues must be an array, got ${briefOf(values[1])}")
        val options = LinkedHashMap<String, Any?>()
        var onProgress = false
        when (val third = values.getOrNull(2)) {
            null -> Unit
            is String -> options[OPTION_FORMAT] = third
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                options.putAll((third as Map<String, Any?>).filterKeys { it != ON_PROGRESS && it != ON_STOP })
                onProgress = callbackOf(third, ON_PROGRESS)
            }
            else -> throw invalid("argument 3 of $method must be a format string or an options object, got ${briefOf(third)}")
        }
        options[OPTION_CUES] = cues
        return task(SUBTITLES, MediaStudioOps.SUBTITLES_WRITE, emptyList(), output, options, onProgress, env, registerMedia = false)
    }

    private fun task(
        module: String,
        op: String,
        inputs: List<String>,
        output: String?,
        options: Map<String, Any?>,
        onProgress: Boolean,
        env: Env,
        timeline: Map<String, Any>? = null,
        registerMedia: Boolean = true,
        answer: Answer = Answer.VALUES,
        frame: String? = null,
    ): Call.Task {
        val request = MediaStudioRequests.plan(
            op = op,
            inputs = inputs,
            output = output,
            options = MediaStudioValues.normalizeMap(options, "options"),
            hostToken = env.hostToken,
            storageRoot = env.storageRoot,
            taken = env.taken,
            clock = env.clock,
            zone = env.zone,
            timeline = timeline,
            registerMedia = registerMedia,
        )
        return Call.Task(module, request, onProgress, answer, frame)
    }

    /**
     * The `src` of every clip in the `video` and `audio` tracks of a `compose` [timeline] resolved like the inputs of the
     * other operations (relative to the script's working folder); anything else is left to the option rules.
     * zh-CN: 把 `compose` 的 [timeline] 中 `video` 与 `audio` 轨道里每个片段的 `src` 按其他操作的输入方式解析 (相对脚本工作目录);
     * 其余内容交给选项规则校验.
     */
    private fun clipSourcesResolved(timeline: Map<String, Any>, env: Env): Map<String, Any> {
        fun map(value: Any, edit: (String, Any) -> Any): Any =
            if (value is Map<*, *>) value.entries.associate { (key, item) -> key.toString() to edit(key.toString(), item!!) } else value

        fun list(value: Any, edit: (Any) -> Any): Any = if (value is List<*>) value.map { edit(it!!) } else value
        return timeline.mapValues { (kind, tracks) ->
            if (kind != TIMELINE_VIDEO && kind != TIMELINE_AUDIO) return@mapValues tracks
            list(tracks) { track ->
                map(track) { key, clips ->
                    if (key != TIMELINE_CLIPS) clips else list(clips) { clip ->
                        map(clip) { field, value -> if (field == KEY_SRC && value is String && value.isNotBlank()) env.resolve(value) else value }
                    }
                }
            }
        }
    }

    private fun paths(value: Any?, label: String, env: Env): List<String> {
        val array = value as? List<*> ?: throw invalid("$label must be an array of paths, got ${briefOf(value)}")
        return array.mapIndexed { index, item -> path(item, "$label[$index]", env) }
    }

    private const val KEY_SRC = "src"
    private const val OPTION_AT = "at"
    private const val OPTION_CUES = "cues"
    private const val OPTION_FORMAT = "format"
    private const val OPTION_OVERLAYS = "overlays"
    private const val OPTION_STYLE = "style"
    private const val OPTION_SUBTITLES = "subtitles"
    private const val OPTION_TRACKS = "tracks"
    private const val TIMELINE_AUDIO = "audio"
    private const val TIMELINE_CLIPS = "clips"
    private const val TIMELINE_VIDEO = "video"
}
