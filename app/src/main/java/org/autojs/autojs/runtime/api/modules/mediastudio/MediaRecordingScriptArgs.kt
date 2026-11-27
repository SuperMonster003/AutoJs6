package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/**
 * The `video` / `audio` methods of the Node and Bun runtimes on the host, the part a packaged app keeps
 * (docs/inrt-slim/ROADMAP.md P6.26, D55): the method surface, the recording methods (`video.record`, `audio.record` and
 * the `record.*` controls of a handle) and the argument rules every method shares (3-Slate Studio roadmap P1.6, board
 * Q22 (B), Q27). After the required arguments a string is the output path, null the default output and an object the
 * options; a second string or a second object is INVALID_OPTIONS. Functions cannot cross the bridge: the facade keeps them
 * and sends `{"__autojs6Callback": true}` in their place, which is what `options.onProgress` and `options.onStop` accept;
 * anywhere else it is INVALID_OPTIONS, as a function is in Rhino. The processing methods are mapped by the plugin part of
 * AutoJs6 (`MediaStudioScriptArgs`). Pure Kotlin over org.json.
 *
 * zh-CN: 宿主上 Node 与 Bun 运行时的 `video` / `audio` 方法中打包应用保留的部分 (docs/inrt-slim/ROADMAP.md P6.26, D55): 方法表, 录制方法
 * (`video.record`, `audio.record` 与句柄的 `record.*` 控制) 以及所有方法共用的参数规则 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B), Q27). 必需参数之后,
 * 字符串为输出路径, null 为默认输出, 对象为选项; 第二个字符串或第二个对象为 INVALID_OPTIONS. 函数无法跨越桥接: 门面保留函数, 在原位置发送
 * `{"__autojs6Callback": true}`, `options.onProgress` 与 `options.onStop` 接受它; 出现在其他位置时为 INVALID_OPTIONS, 与 Rhino 中的函数一致.
 * 加工方法由 AutoJs6 的插件部分 (`MediaStudioScriptArgs`) 映射. 基于 org.json 的纯 Kotlin.
 */
object MediaRecordingScriptArgs {

    /** The key of the placeholder the facade sends for a function. zh-CN: 门面代替函数发送的占位对象的键. */
    const val CALLBACK_MARKER = "__autojs6Callback"

    const val ON_PROGRESS = "onProgress"
    const val ON_STOP = "onStop"

    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val SUBTITLES = "video.subtitles"

    const val VIDEO_RECORD = "video.record"
    const val AUDIO_RECORD = "audio.record"

    /** The methods of a recording handle; the first argument is the id `record` resolved with. zh-CN: 录制句柄的方法; 第一个参数为 `record` 解析出的 id. */
    const val RECORD_STOP = "record.stop"
    const val RECORD_CANCEL = "record.cancel"
    const val RECORD_STATUS = "record.status"
    const val RECORD_CAPTURE = "record.capture"

    val RECORD_CONTROLS: List<String> = listOf(RECORD_STOP, RECORD_CANCEL, RECORD_STATUS, RECORD_CAPTURE)

    /** The suffix of the Promise form of a processing method. zh-CN: 加工方法 Promise 形态的后缀. */
    const val ASYNC = "Async"

    private const val MAX_DEPTH = 32

    /** `isAvailable`, `version`, `tasks` and `cancelAll` of both modules. zh-CN: 两个模块的 `isAvailable`, `version`, `tasks` 与 `cancelAll`. */
    val HOST_METHODS: List<String> = listOf(VIDEO, AUDIO).flatMap { module -> listOf("isAvailable", "version", "tasks", "cancelAll").map { "$module.$it" } }

    /** The `tasks` and `cancelAll` methods, which need `media` like the processing methods. zh-CN: `tasks` 与 `cancelAll` 方法, 与加工方法一样需要 `media`. */
    val TASK_METHODS: List<String> = listOf("video.tasks", "video.cancelAll", "audio.tasks", "audio.cancelAll")

    /**
     * The processing methods: a copy of the script methods of the plugin contract whose operation is a processing one, in
     * their order (the contract is not in packaged apps; a test of AutoJs6 compares the two).
     * zh-CN: 加工方法: 插件契约中操作属于加工的脚本方法的副本, 顺序相同 (打包应用中没有契约; AutoJs6 的测试比对两者).
     */
    val PROCESSING_METHODS: List<String> = listOf(
        "video.probe", "video.trim", "video.concat", "video.speed", "video.transform", "video.overlay", "video.frames", "video.frame",
        "video.thumbnail", "video.toGif", "video.extractAudio", "video.removeAudio", "video.transcode", "video.compose",
        "video.burnSubtitles", "video.subtitles.parse", "video.subtitles.write",
        "audio.probe", "audio.trim", "audio.concat", "audio.mix", "audio.volume", "audio.convert", "audio.speed",
    )

    /** Every method name the facade may send. zh-CN: 门面可能发送的全部方法名. */
    val METHODS: Set<String> = LinkedHashSet<String>().apply {
        addAll(HOST_METHODS)
        add(VIDEO_RECORD)
        add(AUDIO_RECORD)
        addAll(PROCESSING_METHODS)
        PROCESSING_METHODS.forEach { add(it + ASYNC) }
        addAll(RECORD_CONTROLS)
    }

    /** The tree value of the callback marker. zh-CN: 回调标记的树值. */
    object Callback {
        override fun toString() = "function"
    }

    /** A `video.record` or `audio.record` call. zh-CN: `video.record` 或 `audio.record` 调用. */
    data class Record(val audio: Boolean, val tail: Tail)

    /** A `record.*` call on the recording [id]. zh-CN: 对录制 [id] 的 `record.*` 调用. */
    data class Control(val action: String, val id: String)

    /** The output path and options after the required arguments. zh-CN: 必需参数之后的输出路径与选项. */
    data class Tail(val options: Map<String, Any?>, val output: String?, val onProgress: Boolean, val onStop: Boolean)

    /**
     * What a call needs from its execution: the host token, the storage root of default outputs, how a script path becomes an
     * absolute one, and whether a default candidate is taken (an existing file, or the output of an unfinished call).
     * zh-CN: 调用需要从所在执行获得的内容: 宿主 token, 默认输出的存储根目录, 脚本路径如何变为绝对路径, 以及默认候选是否已被占用 (已存在的文件, 或未完成调用的输出).
     */
    class Env(
        val hostToken: String,
        val storageRoot: String,
        val resolve: (String) -> String,
        val taken: (String) -> Boolean,
        val clock: () -> Long = System::currentTimeMillis,
        val zone: () -> TimeZone = TimeZone::getDefault,
    )

    /** The method an `Async` form calls; other names stay. zh-CN: `Async` 形态调用的方法; 其他名称不变. */
    fun canonical(method: String): String =
        if (method.endsWith(ASYNC) && method.removeSuffix(ASYNC) in PROCESSING_METHODS) method.removeSuffix(ASYNC) else method

    /** The module of a method name. zh-CN: 方法名所属的模块. */
    fun moduleOf(method: String): String = when {
        method.startsWith("$SUBTITLES.") -> SUBTITLES
        method.startsWith("$AUDIO.") -> AUDIO
        else -> VIDEO
    }

    /**
     * The `audio` option of `video.record` (null for other methods), for the capability check: the options object is the
     * first object argument. Never fails: a wrong argument fails later, when the call is mapped.
     * zh-CN: `video.record` 的 `audio` 选项 (其他方法为 null), 供能力检查使用: 选项对象是第一个对象参数. 从不失败: 参数错误留到映射调用时报告.
     */
    fun recordAudioOption(method: String, args: JSONArray): Any? {
        if (canonical(method) != VIDEO_RECORD) return null
        return runCatching {
            val options = (0 until args.length()).map { args.opt(it) }.firstOrNull { it is JSONObject } as JSONObject? ?: return null
            tree(options.opt("audio"), 0)
        }.getOrNull()
    }

    /** Whether the `audio` option of `video.record` records sound. zh-CN: `video.record` 的 `audio` 选项是否录制声音. */
    fun recordsSound(audio: Any?): Boolean = when (audio) {
        null, false, "none" -> false
        is Map<*, *> -> recordsSound(audio["source"] ?: "microphone")
        else -> true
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

    /**
     * The [Record] or [Control] call of a recording method, null for the other methods of [METHODS] (the processing part
     * answers them); a name outside [METHODS] is INVALID_OPTIONS.
     * zh-CN: 录制方法的 [Record] 或 [Control] 调用, [METHODS] 中的其他方法为 null (由加工部分应答); [METHODS] 之外的名称为 INVALID_OPTIONS.
     */
    fun recording(method: String, args: JSONArray, env: Env): Any? {
        if (method !in METHODS) throw invalid("unknown media studio method $method")
        val name = canonical(method)
        if (name in RECORD_CONTROLS) {
            val values = values(args)
            arity(method, values, 1..1)
            val id = values[0] as? String ?: throw invalid("$method needs the recording id, got ${briefOf(values[0])}")
            return Control(name, id)
        }
        if (name == VIDEO_RECORD || name == AUDIO_RECORD) {
            val values = values(args)
            arity(method, values, 0..2)
            return Record(name == AUDIO_RECORD, tail(values, 0, method, env))
        }
        return null
    }

    /** The tree values of the arguments. zh-CN: 各参数的树值. */
    fun values(args: JSONArray): List<Any?> = (0 until args.length()).map { tree(args.opt(it), 0) }

    /** The output path and options in [values] from index [from] on. zh-CN: [values] 中从下标 [from] 起的输出路径与选项. */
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

    /** Fails unless [method] got a number of arguments in [range]. zh-CN: [method] 的参数个数不在 [range] 内时失败. */
    fun arity(method: String, values: List<Any?>, range: IntRange) {
        if (values.size in range) return
        val expected = if (range.first == range.last) "${range.first}" else "${range.first} to ${range.last}"
        throw invalid("$method takes $expected argument${if (range.last == 1) "" else "s"}, got ${values.size}")
    }

    /** The absolute path of the path argument [value]. zh-CN: 路径参数 [value] 的绝对路径. */
    fun path(value: Any?, label: String, env: Env): String {
        val text = value as? String ?: throw invalid("$label must be a path string, got ${briefOf(value)}")
        if (text.isBlank()) throw invalid("$label must not be blank")
        return env.resolve(text)
    }
}
