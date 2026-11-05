package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import java.util.TimeZone

/**
 * One checked submit request (`docs/dev/media-studio-plugin-protocol.md`, "submit"): [options] and [timeline] hold the
 * normalized values of [MediaStudioValues]; [output] is the explicit or default path (null only for operations the host
 * does not check yet, whose default the plugin fills, board Q24).
 * zh-CN: 一个经校验的 submit 请求 (协议文档 "submit" 一节): [options] 与 [timeline] 为 [MediaStudioValues] 规整后的值; [output] 为显式或默认路径
 * (只有宿主尚未校验的操作为 null, 由插件填默认值, 看板 Q24).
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
    /** The audio format of `extractAudio` (`m4a`, `wav`, `flac` or `ogg`), null for other operations. zh-CN: `extractAudio` 的音频格式, 其他操作为 null. */
    val audioFormat: String? = null,
)

/**
 * The submit checks the host runs before any Binder call, in the plugin's order (hand-over note `3-slate-p2-notes.md`,
 * section 2, checks 1 - 10 and 14) and with its messages: the envelope (op, inputs, host token), absolute input paths,
 * the explicit output and its extension, the options ([MediaStudioOptionRules]), the default output of roadmap D14, and
 * the encoders the plugin advertises. Files, storage access and the task queue are the plugin's to judge. Pure Kotlin.
 * zh-CN: 宿主在任何 Binder 调用之前进行的 submit 检查, 顺序与消息同插件 (交接笔记 `3-slate-p2-notes.md` 第 2 节第 1 - 10 与 14 项): 外层字段
 * (op, 输入, 宿主 token), 输入为绝对路径, 显式输出及其扩展名, 选项 ([MediaStudioOptionRules]), 路线图 D14 的默认输出, 插件声明的编码器. 文件,
 * 存储权限与任务队列由插件判断. 纯 Kotlin.
 */
object MediaStudioRequests {

    const val VIDEO_EXTENSION = "mp4"

    /** Encoder ids of `mediaStudioVideoEncoders` / `mediaStudioAudioEncoders`. zh-CN: 能力键中的编码器 id. */
    const val ENCODER_H264 = "h264"
    const val ENCODER_H265 = "h265"
    const val ENCODER_AAC = "aac"
    const val ENCODER_FLAC = "flac"
    const val ENCODER_OPUS = "opus"

    /**
     * Checks one request; [taken] says whether a default candidate is in use (an existing file, or the output of an
     * unfinished task of this script), [encoders] are the advertised encoder ids or null when the plugin did not say.
     * zh-CN: 校验一个请求; [taken] 判断默认候选路径是否已被占用 (文件已存在, 或本脚本未完成任务的输出), [encoders] 为插件声明的编码器 id, 未说明时为 null.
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
        var values = options
        val explicitOutput = output?.takeIf { it.isNotBlank() }
        if (explicitOutput != null) {
            if (!explicitOutput.startsWith("/") || (op != MediaStudioOps.FRAMES && explicitOutput.endsWith("/"))) {
                throw invalid("output must be an absolute file path, got $explicitOutput")
            }
            if (checked) values = checkOutputExtension(op, explicitOutput, values)
        }
        val normalized = values.filterValues { it != null }.mapValues { it.value!! }
        if (!checked) {
            return MediaStudioRequest(op, paths, explicitOutput, normalized, hostToken, timeline, registerMedia)
        }
        val audioFormat = MediaStudioOptionRules.check(op, paths.size, values)
        val resolved = explicitOutput ?: defaultOutput(op, paths, audioFormat, storageRoot, taken, clock(), zone())
        return MediaStudioRequest(op, paths, resolved, normalized, hostToken, timeline, registerMedia, audioFormat = audioFormat)
            .also { checkEncoders(it, encoders) }
    }

    /**
     * Check 14 of the plugin: the encoder [request] needs is among [encoders] (the advertised
     * `mediaStudioVideoEncoders` + `mediaStudioAudioEncoders`); skipped when [encoders] is null (the plugin did not say).
     * zh-CN: 插件的第 14 项检查: [request] 所需的编码器在 [encoders] (声明的视频与音频编码器) 之中; [encoders] 为 null (插件未说明) 时跳过.
     */
    fun checkEncoders(request: MediaStudioRequest, encoders: Set<String>?) {
        if (request.op in MediaStudioOptionRules.CHECKED_OPS) checkEncoders(request.op, request.options, request.audioFormat, encoders)
    }

    /** Whether [op] writes audio, so its default goes to `Music/`. zh-CN: [op] 是否输出音频, 决定默认目录是否为 `Music/`. */
    fun isAudioOutput(op: String): Boolean = op == MediaStudioOps.EXTRACT_AUDIO || op in MediaStudioOps.AUDIO

    private fun checkOutputExtension(op: String, output: String, options: Map<String, Any?>): Map<String, Any?> {
        val name = output.substringAfterLast('/')
        val extension = if (name.lastIndexOf('.') > 0) name.substringAfterLast('.').lowercase() else ""
        if (op == MediaStudioOps.EXTRACT_AUDIO) {
            if (extension !in MediaStudioOptionRules.AUDIO_FORMATS) {
                throw MediaStudioErrorMapper.failure(
                    MediaStudioErrorCodes.UNSUPPORTED_FORMAT,
                    "audio output must end with ${MediaStudioOptionRules.AUDIO_FORMATS.joinToString { ".$it" }}, got $name",
                )
            }
            val format = options["format"]
            if (format == null) return options + ("format" to extension)
            if (format is String && format != extension && format in MediaStudioOptionRules.AUDIO_FORMATS) {
                throw invalid("options.format $format does not match the output extension .$extension")
            }
            return options
        }
        if (extension != VIDEO_EXTENSION) {
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, "video output must end with .$VIDEO_EXTENSION, got $name")
        }
        return options
    }

    private fun defaultOutput(
        op: String,
        inputs: List<String>,
        audioFormat: String?,
        storageRoot: String,
        taken: (String) -> Boolean,
        now: Long,
        zone: TimeZone,
    ): String {
        val candidate = MediaStudioOutputPaths.defaultOutput(
            storageRoot = storageRoot,
            sourcePath = inputs.singleOrNull(),
            op = op,
            extension = audioFormat ?: VIDEO_EXTENSION,
            audio = audioFormat != null,
            timestampMillis = now,
            zone = zone,
        )
        return MediaStudioOutputPaths.uniquePath(candidate, taken)
    }

    private fun checkEncoders(op: String, options: Map<String, Any?>, audioFormat: String?, encoders: Set<String>?) {
        if (encoders == null) return
        when (op) {
            MediaStudioOps.CONCAT, MediaStudioOps.SPEED, MediaStudioOps.TRANSFORM, MediaStudioOps.TRANSCODE -> {
                val codec = options["codec"] as? String ?: MediaStudioOptionRules.CODEC_H264
                if (codec == MediaStudioOptionRules.CODEC_H265 && ENCODER_H265 !in encoders) {
                    throw unsupported("this device has no H.265 encoder; use codec h264")
                }
                if (codec == MediaStudioOptionRules.CODEC_H264 && ENCODER_H264 !in encoders) {
                    throw unsupported("this device has no H.264 encoder")
                }
            }
            MediaStudioOps.EXTRACT_AUDIO -> when (audioFormat) {
                "m4a" -> if (ENCODER_AAC !in encoders) throw unsupported("this device has no AAC encoder")
                "flac" -> if (ENCODER_FLAC !in encoders) throw unsupported("this device has no FLAC encoder")
                "ogg" -> if (ENCODER_OPUS !in encoders) throw unsupported("this device has no Opus encoder")
            }
        }
    }

    private fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

    private fun unsupported(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, detail)
}
