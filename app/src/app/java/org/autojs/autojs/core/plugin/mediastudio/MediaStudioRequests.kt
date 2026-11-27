package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioOutputKind
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioOutputPaths
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import java.util.TimeZone

/**
 * One checked submit request (`docs/dev/media-studio-plugin-protocol.md`, "submit"): [options] and [timeline] hold the
 * normalized values of [MediaStudioValues]; [output] is the explicit or default path, a folder for `frames` (null only
 * for operations the host does not check yet, whose default the plugin fills, board Q24); the [inputs] of
 * `compose` are the files its timeline clips read.
 * zh-CN: 一个经校验的 submit 请求 (协议文档 "submit" 一节): [options] 与 [timeline] 为 [MediaStudioValues] 规整后的值; [output] 为显式或默认路径,
 * `frames` 为文件夹 (只有宿主尚未校验的操作为 null, 由插件填默认值, 看板 Q24); `compose` 的 [inputs] 为其时间线片段读取的文件.
 */
data class MediaStudioRequest(
    val op: String,
    val inputs: List<String>,
    val output: String?,
    val options: Map<String, Any>,
    val hostToken: String,
    val timeline: Map<String, Any>? = null,
    val registerMedia: Boolean = true,
    val origin: String = MediaStudioContract.ORIGIN_SCRIPT,
    /**
     * The audio container of the audio operations (`extractAudio`, `audio*`: `m4a`, `wav`, `flac` or `ogg`), null for
     * other operations.
     * zh-CN: 音频操作 (`extractAudio`, `audio*`) 的音频容器 (`m4a`, `wav`, `flac` 或 `ogg`), 其他操作为 null.
     */
    val audioFormat: String? = null,
)

/**
 * The submit checks the host runs before any Binder call, in the plugin's order (hand-over note `3-slate-p2-notes.md`,
 * section 2, checks 1 - 10 and 14) and with its messages: the envelope (op, inputs, host token), absolute input paths,
 * the explicit output and its extension, the options ([MediaStudioOptionRules]), the default output of roadmap D14, and
 * the encoders the plugin advertises. Files, storage access and the task queue are the plugin's to judge. Copied from
 * the plugin's `core/RequestPlanner.kt` (2026-11-06, P2.1 - P2.5). Pure Kotlin.
 * zh-CN: 宿主在任何 Binder 调用之前进行的 submit 检查, 顺序与消息同插件 (交接笔记 `3-slate-p2-notes.md` 第 2 节第 1 - 10 与 14 项): 外层字段
 * (op, 输入, 宿主 token), 输入为绝对路径, 显式输出及其扩展名, 选项 ([MediaStudioOptionRules]), 路线图 D14 的默认输出, 插件声明的编码器. 文件,
 * 存储权限与任务队列由插件判断. 照插件 `core/RequestPlanner.kt` 复制 (2026-11-06, P2.1 - P2.5). 纯 Kotlin.
 */
object MediaStudioRequests {

    const val VIDEO_EXTENSION = "mp4"
    const val GIF_EXTENSION = "gif"

    /** Encoder ids of `mediaStudioVideoEncoders` / `mediaStudioAudioEncoders`. zh-CN: 能力键中的编码器 id. */
    const val ENCODER_H264 = "h264"
    const val ENCODER_H265 = "h265"
    const val ENCODER_AAC = "aac"
    const val ENCODER_FLAC = "flac"
    const val ENCODER_OPUS = "opus"

    /** Video operations whose `codec` option needs an encoder. zh-CN: `codec` 选项需要编码器的视频操作. */
    private val VIDEO_ENCODING_OPS = setOf(
        MediaStudioOps.CONCAT, MediaStudioOps.SPEED, MediaStudioOps.TRANSFORM, MediaStudioOps.TRANSCODE, MediaStudioOps.OVERLAY,
        MediaStudioOps.COMPOSE,
    )

    /**
     * Checks one request; [taken] says whether a default candidate is in use (an existing file or folder, or the output
     * of an unfinished task of this script), [encoders] are the advertised encoder ids or null when the plugin did not
     * say.
     * zh-CN: 校验一个请求; [taken] 判断默认候选路径是否已被占用 (文件或文件夹已存在, 或本脚本未完成任务的输出), [encoders] 为插件声明的编码器 id,
     * 未说明时为 null.
     */
    fun plan(
        op: String?,
        inputs: List<String?>,
        output: String?,
        options: Map<String, Any?>,
        hostToken: String,
        storageRoot: String,
        taken: (String) -> Boolean,
        clock: () -> Long = System::currentTimeMillis,
        zone: () -> TimeZone = TimeZone::getDefault,
        encoders: Set<String>? = null,
        timeline: Map<String, Any>? = null,
        registerMedia: Boolean = true,
    ): MediaStudioRequest {
        if (op.isNullOrBlank()) throw invalid("op is required")
        if (!MediaStudioOps.isKnown(op)) throw invalid("unknown op $op")
        if (inputs.size > MediaStudioLimits.MAX_INPUTS) {
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, "${inputs.size} inputs, at most ${MediaStudioLimits.MAX_INPUTS}")
        }
        if (inputs.any { it.isNullOrBlank() }) throw invalid("inputs must be non-empty paths")
        if (hostToken.length > MediaStudioLimits.MAX_HOST_TOKEN_CHARS) {
            throw invalid("hostToken longer than ${MediaStudioLimits.MAX_HOST_TOKEN_CHARS} characters")
        }
        val paths = inputs.map { it!! }
        paths.firstOrNull { !it.startsWith("/") }?.let { throw invalid("inputs must be absolute paths, got $it") }

        val checked = op in MediaStudioOptionRules.CHECKED_OPS
        val kind = MediaStudioOutputKind.of(op)
        var values = options
        var explicitOutput = output?.takeIf { it.isNotBlank() }
        if (explicitOutput != null && kind == MediaStudioOutputKind.DIRECTORY) {
            if (!explicitOutput.startsWith("/")) throw invalid("output must be an absolute folder path, got $explicitOutput")
            explicitOutput = explicitOutput.trimEnd('/').ifEmpty { "/" }
        } else if (explicitOutput != null) {
            if (!explicitOutput.startsWith("/") || explicitOutput.endsWith("/")) {
                throw invalid("output must be an absolute file path, got $explicitOutput")
            }
            if (checked) values = checkOutputExtension(kind, explicitOutput.substringAfterLast('/'), values)
        }
        val normalized = values.filterValues { it != null }.mapValues { it.value!! }
        if (!checked) {
            return MediaStudioRequest(op, paths, explicitOutput, normalized, hostToken, timeline, registerMedia)
        }
        val format = MediaStudioOptionRules.check(op, paths.size, values, timeline)
        // compose reads the clips of its timeline, so they are its inputs (the plugin does the same). zh-CN: compose 读取时间线中的片段, 它们即输入 (插件亦然).
        val sources = if (op == MediaStudioOps.COMPOSE) MediaStudioOptionRules.timelineSources(timeline!!) else paths
        val audioFormat = format.takeIf { kind == MediaStudioOutputKind.AUDIO }
        val resolved = explicitOutput ?: defaultOutput(op, sources, kind, format, storageRoot, taken, clock(), zone())
        return MediaStudioRequest(op, sources, resolved, normalized, hostToken, timeline, registerMedia, audioFormat = audioFormat)
            .also { checkEncoders(it, encoders) }
    }

    /**
     * Check 14 of the plugin: the encoder [request] needs is among [encoders] (the advertised
     * `mediaStudioVideoEncoders` + `mediaStudioAudioEncoders`), skipped when [encoders] is null (the plugin did not say);
     * an OGG output also needs the MediaMuxer of Android 10 (API 29) ([oggMuxer], checked even without [encoders]).
     * zh-CN: 插件的第 14 项检查: [request] 所需的编码器在 [encoders] (声明的视频与音频编码器) 之中, [encoders] 为 null (插件未说明) 时跳过;
     * OGG 输出另需 Android 10 (API 29) 的 MediaMuxer ([oggMuxer], 没有 [encoders] 时也检查).
     */
    fun checkEncoders(request: MediaStudioRequest, encoders: Set<String>?, oggMuxer: Boolean = true) {
        if (request.op in MediaStudioOptionRules.CHECKED_OPS) checkEncoders(request.op, request.options, request.audioFormat, encoders, oggMuxer)
    }

    /**
     * The image extension of `video.frame` for its `options.format` [format] (blank or absent: [default]). The frame goes
     * to a hidden temporary image the script never sees (board Q25), so an unsupported format is reported by the option
     * value rather than by that file name.
     * zh-CN: `video.frame` 按 `options.format` ([format], 空白或缺省时为 [default]) 得到的图片扩展名. 帧写入脚本看不到的隐藏临时图片 (看板 Q25),
     * 因此不支持的格式按选项值报告, 不提该文件名.
     */
    fun frameExtension(format: String?, default: String): String {
        val extension = format?.lowercase()?.removePrefix(".")?.ifBlank { null } ?: default
        if (MediaStudioOptionRules.imageFormatOf(extension) == null) {
            throw unsupported("video.frame writes png, jpg or jpeg images, got options.format $format")
        }
        return extension
    }

    /** Whether [op] writes audio, so its default goes to `Music/`. zh-CN: [op] 是否输出音频, 决定默认目录是否为 `Music/`. */
    fun isAudioOutput(op: String): Boolean = MediaStudioOutputKind.of(op) == MediaStudioOutputKind.AUDIO

    /**
     * The options with `format` filled from the output [name], after checking its extension against [kind]; a given
     * `format` must match the extension.
     * zh-CN: 按 [kind] 检查输出 [name] 的扩展名后, 返回由扩展名补上 `format` 的选项; 已给出的 `format` 必须与扩展名一致.
     */
    private fun checkOutputExtension(kind: MediaStudioOutputKind, name: String, options: Map<String, Any?>): Map<String, Any?> {
        val extension = if (name.lastIndexOf('.') > 0) name.substringAfterLast('.').lowercase() else ""
        val format = options["format"]
        fun filled(id: String, known: Collection<String>, same: (String) -> Boolean): Map<String, Any?> = when {
            format == null -> options + ("format" to id)
            format is String && format in known && !same(format) ->
                throw invalid("options.format $format does not match the output extension .$extension")
            else -> options
        }
        return when (kind) {
            MediaStudioOutputKind.AUDIO -> {
                if (extension !in MediaStudioOptionRules.AUDIO_FORMATS) {
                    throw unsupported("audio output must end with ${MediaStudioOptionRules.AUDIO_FORMATS.joinToString { ".$it" }}, got $name")
                }
                filled(extension, MediaStudioOptionRules.AUDIO_FORMATS) { it == extension }
            }
            MediaStudioOutputKind.IMAGE -> {
                val image = MediaStudioOptionRules.imageFormatOf(extension)
                    ?: throw unsupported("image output must end with .png, .jpg or .jpeg, got $name")
                filled(extension, MediaStudioOptionRules.IMAGE_FORMATS) { MediaStudioOptionRules.imageFormatOf(it) == image }
            }
            MediaStudioOutputKind.GIF -> options.also {
                if (extension != GIF_EXTENSION) throw unsupported("GIF output must end with .$GIF_EXTENSION, got $name")
            }
            MediaStudioOutputKind.VIDEO -> options.also {
                if (extension != VIDEO_EXTENSION) throw unsupported("video output must end with .$VIDEO_EXTENSION, got $name")
            }
            MediaStudioOutputKind.DIRECTORY -> options
        }
    }

    private fun defaultOutput(
        op: String,
        inputs: List<String>,
        kind: MediaStudioOutputKind,
        format: String?,
        storageRoot: String,
        taken: (String) -> Boolean,
        now: Long,
        zone: TimeZone,
    ): String {
        // Concat and audioMix have no single source, so their default name uses the fallback (roadmap D14).
        // zh-CN: 拼接与混音没有单一来源, 默认文件名用后备名 (路线图 D14).
        val source = inputs.singleOrNull()
        val candidate = when (kind) {
            MediaStudioOutputKind.DIRECTORY ->
                MediaStudioOutputPaths.defaultDirectory(storageRoot, kind) + "/" + MediaStudioOutputPaths.defaultBaseName(source, op, now, zone)
            else -> MediaStudioOutputPaths.defaultOutput(
                storageRoot = storageRoot,
                sourcePath = source,
                op = op,
                extension = when (kind) {
                    MediaStudioOutputKind.AUDIO, MediaStudioOutputKind.IMAGE -> format ?: error("no format for $op")
                    MediaStudioOutputKind.GIF -> GIF_EXTENSION
                    else -> VIDEO_EXTENSION
                },
                kind = kind,
                timestampMillis = now,
                zone = zone,
            )
        }
        return MediaStudioOutputPaths.uniquePath(candidate, folder = kind == MediaStudioOutputKind.DIRECTORY, taken)
    }

    private fun checkEncoders(op: String, options: Map<String, Any?>, audioFormat: String?, encoders: Set<String>?, oggMuxer: Boolean) {
        if (audioFormat == "ogg" && !oggMuxer) throw unsupported("ogg output needs Android 10 (API 29) or later")
        if (encoders == null) return
        if (op in VIDEO_ENCODING_OPS) {
            val codec = options["codec"] as? String ?: MediaStudioOptionRules.CODEC_H264
            if (codec == MediaStudioOptionRules.CODEC_H265 && ENCODER_H265 !in encoders) {
                throw unsupported("this device has no H.265 encoder; use codec h264")
            }
            if (codec == MediaStudioOptionRules.CODEC_H264 && ENCODER_H264 !in encoders) {
                throw unsupported("this device has no H.264 encoder")
            }
        }
        when (audioFormat) {
            "m4a" -> if (ENCODER_AAC !in encoders) throw unsupported("this device has no AAC encoder")
            "flac" -> if (ENCODER_FLAC !in encoders) throw unsupported("this device has no FLAC encoder")
            "ogg" -> if (ENCODER_OPUS !in encoders) throw unsupported("this device has no Opus encoder")
        }
    }

    private fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

    private fun unsupported(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, detail)
}
