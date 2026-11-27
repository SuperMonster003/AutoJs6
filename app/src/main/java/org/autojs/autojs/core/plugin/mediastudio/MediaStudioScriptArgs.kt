package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioOutputPaths
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioRecordingOptions
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import java.util.UUID

/**
 * The `video` / `audio` methods of the Node and Bun runtimes on the host (3-Slate Studio roadmap P1.6, board Q22 (B)): the
 * facade sends the method name of Rhino (the `Async` forms included) and the script arguments as JSON, and this object maps
 * them by the rules of the Rhino modules into the same requests. After the required arguments a string is the output path,
 * null the default output and an object the options; a second string or a second object is INVALID_OPTIONS (board Q27).
 * Functions cannot cross the bridge: the facade keeps them and sends `{"__autojs6Callback": true}` in their place, which is
 * what `options.onProgress` and `options.onStop` accept; anywhere else it is INVALID_OPTIONS, as a function is in Rhino.
 * Pure Kotlin over org.json.
 *
 * zh-CN: Node 与 Bun 运行时的 `video` / `audio` 方法在宿主侧的映射 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B)): 门面发送 Rhino 的方法名 (含 `Async`
 * 形态) 与 JSON 形式的脚本参数, 本对象按 Rhino 模块的规则把它们映射为相同的请求. 必需参数之后, 字符串为输出路径, null 为默认输出, 对象为选项;
 * 第二个字符串或第二个对象为 INVALID_OPTIONS (看板 Q27). 函数无法跨越桥接: 门面保留函数, 在原位置发送 `{"__autojs6Callback": true}`,
 * `options.onProgress` 与 `options.onStop` 接受它; 出现在其他位置时为 INVALID_OPTIONS, 与 Rhino 中的函数一致. 基于 org.json 的纯 Kotlin.
 */
object MediaStudioScriptArgs {

    /** The key of the object the facade sends for a function. zh-CN: 门面代替函数发送的对象的键. */
    const val CALLBACK_MARKER = "__autojs6Callback"

    const val ON_PROGRESS = "onProgress"
    const val ON_STOP = "onStop"

    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val SUBTITLES = "video.subtitles"

    const val VIDEO_RECORD = MediaStudioScriptCapabilities.VIDEO_RECORD
    const val AUDIO_RECORD = MediaStudioScriptCapabilities.AUDIO_RECORD

    /** The methods of a recording handle; the argument is the recording id. zh-CN: 录制句柄的方法; 参数为录制 id. */
    const val RECORD_STOP = "record.stop"
    const val RECORD_CANCEL = "record.cancel"
    const val RECORD_STATUS = "record.status"
    const val RECORD_CAPTURE = "record.capture"

    val RECORD_CONTROLS: List<String> = listOf(RECORD_STOP, RECORD_CANCEL, RECORD_STATUS, RECORD_CAPTURE)

    private const val ASYNC = "Async"
    private const val FRAME_FORMAT = "png"
    private const val MAX_DEPTH = 32

    /** `isAvailable`, `version`, `tasks` and `cancelAll` of both modules. zh-CN: 两个模块的 `isAvailable`, `version`, `tasks` 与 `cancelAll`. */
    val HOST_METHODS: List<String> = listOf(VIDEO, AUDIO).flatMap { module -> listOf("isAvailable", "version", "tasks", "cancelAll").map { "$module.$it" } }

    /** The processing methods of plugin 1.0.0 (`video.ffmpeg` waits for plugin 1.1.0). zh-CN: 插件 1.0.0 的加工方法 (`video.ffmpeg` 等待插件 1.1.0). */
    val PROCESSING_METHODS: List<String> = MediaStudioOps.SCRIPT_METHODS.filterValues { it in MediaStudioOps.PROCESSING }.keys.toList()

    /** Every method the bridge answers. zh-CN: 桥接应答的全部方法. */
    val METHODS: Set<String> = LinkedHashSet<String>().apply {
        addAll(HOST_METHODS)
        add(VIDEO_RECORD)
        add(AUDIO_RECORD)
        addAll(PROCESSING_METHODS)
        PROCESSING_METHODS.forEach { add(it + ASYNC) }
        addAll(RECORD_CONTROLS)
    }

    /** A function of the script, kept by the facade. zh-CN: 门面保留的脚本函数. */
    object Callback {
        override fun toString() = "function"
    }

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

        /** `video.record` ([audio] false) or `audio.record`. zh-CN: `video.record` ([audio] 为 false) 或 `audio.record`. */
        data class Record(val audio: Boolean, val tail: Tail) : Call()

        /** A method of the recording handle [id]. zh-CN: 录制句柄 [id] 的方法. */
        data class Control(val action: String, val id: String) : Call()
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

    /** The trailing output / options arguments. zh-CN: 尾部的输出 / 选项参数. */
    data class Tail(val options: Map<String, Any?>, val output: String?, val onProgress: Boolean, val onStop: Boolean)

    /**
     * What a call needs from its execution: the host token, the storage root of default outputs, how a script path becomes an
     * absolute one, and whether a default candidate is taken (an existing file, or the output of an unfinished call).
     * zh-CN: 调用需要从其执行得到的信息: 宿主 token, 默认输出的存储根目录, 脚本路径如何变为绝对路径, 默认候选路径是否被占用 (已存在的文件或未完成调用的输出).
     */
    class Env(
        val hostToken: String,
        val storageRoot: String,
        val resolve: (String) -> String,
        val taken: (String) -> Boolean,
        val clock: () -> Long = System::currentTimeMillis,
        val zone: () -> TimeZone = TimeZone::getDefault,
    )

    /** [method] without its `Async` suffix. zh-CN: 去掉 `Async` 后缀的 [method]. */
    fun canonical(method: String): String =
        if (method.endsWith(ASYNC) && method.removeSuffix(ASYNC) in PROCESSING_METHODS) method.removeSuffix(ASYNC) else method

    /** The module whose `cancelAll` cancels a call of [method]. zh-CN: 其 `cancelAll` 取消 [method] 调用的模块. */
    fun moduleOf(method: String): String = when {
        method.startsWith("$SUBTITLES.") -> SUBTITLES
        method.startsWith("$AUDIO.") -> AUDIO
        else -> VIDEO
    }

    /**
     * The `audio` option of `video.record` (null for other methods), for [MediaStudioScriptCapabilities.requiredFor]: the
     * options object is the first object argument. Never fails: a wrong argument fails later, when the call is mapped.
     * zh-CN: `video.record` 的 `audio` 选项 (其他方法为 null), 供 [MediaStudioScriptCapabilities.requiredFor] 使用: 选项对象为第一个对象参数.
     * 从不失败: 参数错误留到映射调用时报告.
     */
    fun recordAudioOption(method: String, args: JSONArray): Any? {
        if (canonical(method) != VIDEO_RECORD) return null
        return runCatching {
            val options = (0 until args.length()).map { args.opt(it) }.firstOrNull { it is JSONObject } as JSONObject? ?: return null
            tree(options.opt("audio"), 0)
        }.getOrNull()
    }

    /**
     * The sound source of a record call (null for other methods), for grant checks before the call is mapped: the `audio`
     * option of `video.record` (none when absent), the `source` option of `audio.record` (microphone when absent). A value
     * the options would reject counts as mixed, so a check asks for every grant; the call itself fails later.
     * zh-CN: 录制调用的声音来源 (其他方法为 null), 供映射调用之前的授权检查使用: `video.record` 的 `audio` 选项 (缺省为 none), `audio.record` 的
     * `source` 选项 (缺省为 microphone). 选项会拒绝的值按 mixed 计算, 使检查要求全部授权; 调用本身稍后失败.
     */
    fun recordSource(method: String, args: JSONArray): RecordingAudioSource? {
        val name = canonical(method)
        if (name != VIDEO_RECORD && name != AUDIO_RECORD) return null
        return runCatching {
            val options = (0 until args.length()).map { args.opt(it) }.firstOrNull { it is JSONObject } as JSONObject?
            if (name == VIDEO_RECORD) {
                MediaStudioRecordingOptions.screenTrack(options?.let { tree(it.opt("audio"), 0) })?.source ?: RecordingAudioSource.NONE
            } else {
                MediaStudioRecordingOptions.source(options?.let { tree(it.opt("source"), 0) } ?: RecordingAudioSource.MICROPHONE.key, "options.source")
            }
        }.getOrDefault(RecordingAudioSource.MIXED)
    }

    /** Maps one call; every argument failure is INVALID_OPTIONS (or the code of the request checks). zh-CN: 映射一次调用; 参数失败均为 INVALID_OPTIONS (或请求检查给出的错误码). */
    fun map(method: String, args: JSONArray, env: Env): Call {
        if (method !in METHODS) throw invalid("unknown media studio method $method")
        val name = canonical(method)
        val values = (0 until args.length()).map { tree(args.opt(it), 0) }
        if (name in HOST_METHODS) {
            arity(method, values, 0..0)
            return Call.Host(name.substringBefore('.'), name.substringAfter('.'))
        }
        if (name in RECORD_CONTROLS) {
            arity(method, values, 1..1)
            val id = values[0] as? String ?: throw invalid("$method needs the recording id, got ${briefOf(values[0])}")
            return Call.Control(name, id)
        }
        if (name == VIDEO_RECORD || name == AUDIO_RECORD) {
            arity(method, values, 0..2)
            return Call.Record(name == AUDIO_RECORD, tail(values, 0, method, env))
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

    /** The trailing output / options arguments from [from] on. zh-CN: 从 [from] 开始的尾部输出 / 选项参数. */
    fun tail(values: List<Any?>, from: Int, method: String, env: Env): Tail {
        var options: Map<*, *>? = null
        var output: String? = null
        for (index in from until values.size) {
            when (val value = values[index]) {
                null -> Unit
                is String -> {
                    if (output != null) throw invalid("$method takes at most one output path")
                    output = path(value, "output", env)
                }
                is Map<*, *> -> {
                    if (options != null) throw invalid("$method takes at most one options object")
                    options = value
                }
                else -> throw invalid("argument ${index + 1} of $method must be an output path or an options object, got ${briefOf(value)}")
            }
        }
        val holder = options ?: emptyMap<String, Any?>()
        @Suppress("UNCHECKED_CAST")
        val rest = (holder as Map<String, Any?>).filterKeys { it != ON_PROGRESS && it != ON_STOP }
        return Tail(rest, output, callbackOf(holder, ON_PROGRESS), callbackOf(holder, ON_STOP))
    }

    /** Whether the options ask for the callback [name]; a value other than a function is INVALID_OPTIONS. zh-CN: 选项是否要求回调 [name]; 函数以外的值为 INVALID_OPTIONS. */
    fun callbackOf(options: Map<*, *>, name: String, label: String = "options"): Boolean = when (val value = options[name]) {
        null -> false
        Callback -> true
        else -> throw invalid("$label.$name must be a function, got ${briefOf(value)}")
    }

    /**
     * The plain value tree of a JSON argument: objects become maps, arrays lists, numbers doubles (as Rhino numbers do),
     * JSON null null, and the callback marker [Callback].
     * zh-CN: JSON 参数的普通值树: 对象变为 map, 数组变为 list, 数字变为 double (同 Rhino 的数字), JSON null 为 null, 回调标记为 [Callback].
     */
    fun tree(value: Any?, depth: Int = 0): Any? {
        if (depth > MAX_DEPTH) throw invalid("options are nested deeper than $MAX_DEPTH levels")
        return when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> if (value.length() == 1 && value.optBoolean(CALLBACK_MARKER, false)) Callback else {
                LinkedHashMap<String, Any?>().also { map -> value.keys().forEach { key -> map[key] = tree(value.opt(key), depth + 1) } }
            }
            is JSONArray -> (0 until value.length()).map { tree(value.opt(it), depth + 1) }
            is Number -> value.toDouble()
            is CharSequence -> value.toString()
            else -> value
        }
    }

    /** A short description of a tree value for messages. zh-CN: 供消息使用的树值简述. */
    fun briefOf(value: Any?): String = when (value) {
        null -> "null"
        Callback -> "a function"
        is String -> "a string"
        is Boolean -> value.toString()
        is Double -> if (value == Math.floor(value) && !value.isInfinite()) value.toLong().toString() else value.toString()
        is Number -> value.toString()
        is List<*> -> "an array"
        is Map<*, *> -> "an object"
        else -> value.javaClass.simpleName
    }

    fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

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

    private fun arity(method: String, values: List<Any?>, range: IntRange) {
        if (values.size in range) return
        val expected = if (range.first == range.last) "${range.first}" else "${range.first} to ${range.last}"
        throw invalid("$method takes $expected argument${if (range.last == 1) "" else "s"}, got ${values.size}")
    }

    private fun path(value: Any?, label: String, env: Env): String {
        val text = value as? String ?: throw invalid("$label must be a path string, got ${briefOf(value)}")
        if (text.isBlank()) throw invalid("$label must not be blank")
        return env.resolve(text)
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
