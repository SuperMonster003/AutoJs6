package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.core.image.capture.ScreenCaptureRecordingBusyException
import org.autojs.autojs.core.record.AudioOutputFormat
import org.autojs.autojs.core.record.AudioRecordingOptions
import org.autojs.autojs.core.record.AudioRecordingResult
import org.autojs.autojs.core.record.AudioRecordingStatus
import org.autojs.autojs.core.record.AudioTrackOptions
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingOptions
import org.autojs.autojs.core.record.RecordingVideoSizes
import org.autojs.autojs.core.record.ScreenRecordingOptions
import org.autojs.autojs.core.record.ScreenRecordingResult
import org.autojs.autojs.core.record.ScreenRecordingStatus
import org.autojs.autojs.core.record.VideoEncoderSource
import org.autojs.autojs.core.record.VideoSize
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import java.io.File
import java.io.IOException
import java.util.TimeZone

/**
 * The options, default paths, results and errors of `video.record` / `audio.record` (3-Slate Studio roadmap P1.3,
 * appendix B; Q1 defaults): option trees as the script layer converts them (numbers as Double, objects as maps) become
 * the core/record kernel's options, kernel values become plain maps for the script, and kernel failures become
 * [MediaStudioPluginException]. Pure Kotlin, so the JVM tests cover it.
 *
 * - `audio` of `video.record`: `"none"` / false / null (default), `"mic"` / `"microphone"`, `"playback"`, `"mixed"`, or an
 *   object `{source, sampleRate?, channels?, bitRate?}`; playback and mixed tracks default to stereo 48 kHz at 192 kbit/s,
 *   the microphone to mono 48 kHz at 128 kbit/s ([RecordingOptions.defaultTrack]).
 * - Width and height go together; the default is the capture size fitted to the H.264 encoders ([RecordingVideoSizes], 3-Slate
 *   Studio Q33 (A)).
 * - `maxDuration` is in milliseconds, 0 (default) for no limit up to the kernel's 24 hours.
 * - Explicit outputs end with `.mp4` (screen) or `.m4a` / `.wav` (audio, `format` follows the extension when omitted); the
 *   default goes to `Movies/AutoJs6/screen-<yyyyMMdd-HHmmss>.mp4` or `Music/AutoJs6/audio-<yyyyMMdd-HHmmss>.<ext>`.
 *
 * zh-CN: `video.record` / `audio.record` 的选项, 默认路径, 结果与错误 (3-Slate Studio 路线图 P1.3, 附录 B; 默认值见 Q1): 脚本层转换后的选项树
 * (数字为 Double, 对象为 map) 变为 core/record 内核的选项, 内核的值变为交给脚本的普通 map, 内核失败变为 [MediaStudioPluginException]. 纯 Kotlin,
 * JVM 测试可覆盖.
 *
 * - `video.record` 的 `audio`: `"none"` / false / null (默认), `"mic"` / `"microphone"`, `"playback"`, `"mixed"`, 或对象
 *   `{source, sampleRate?, channels?, bitRate?}`; 内录与混合默认立体声 48 kHz 192 kbit/s, 麦克风默认单声道 48 kHz 128 kbit/s
 *   ([RecordingOptions.defaultTrack]).
 * - 宽高须同时给出; 默认为按 H.264 编码器能力对齐的截图尺寸 ([RecordingVideoSizes], 3-Slate Studio Q33 (A)).
 * - `maxDuration` 以毫秒计, 0 (默认) 表示不限, 上限为内核的 24 小时.
 * - 显式输出以 `.mp4` (录屏) 或 `.m4a` / `.wav` (录音, 省略 `format` 时随扩展名) 结尾; 默认输出到 `Movies/AutoJs6/screen-<yyyyMMdd-HHmmss>.mp4`
 *   或 `Music/AutoJs6/audio-<yyyyMMdd-HHmmss>.<ext>`.
 */
object MediaStudioRecordingOptions {

    val SCREEN_KEYS: Set<String> = setOf("width", "height", "frameRate", "bitRate", "audio", "maxDuration")
    val AUDIO_KEYS: Set<String> = setOf("source", "format", "sampleRate", "channels", "bitRate", "maxDuration", "overwrite")
    val TRACK_KEYS: Set<String> = setOf("source", "sampleRate", "channels", "bitRate")

    const val SCREEN_BASE_NAME = "screen"
    const val AUDIO_BASE_NAME = "audio"
    const val SCREEN_EXTENSION = "mp4"

    /** The recording source of a script key; `mic` is short for `microphone`. zh-CN: 脚本键对应的录音来源; `mic` 是 `microphone` 的简写. */
    fun source(value: Any?, name: String): RecordingAudioSource = when (value) {
        null, false -> RecordingAudioSource.NONE
        true, "mic" -> RecordingAudioSource.MICROPHONE
        is String -> RecordingAudioSource.of(value) ?: throw invalid("$name must be none, mic, microphone, playback or mixed, got $value")
        else -> throw invalid("$name must be none, mic, microphone, playback or mixed")
    }

    /** The track of the `audio` option of `video.record`, or null for no sound. zh-CN: `video.record` 的 `audio` 选项对应的音轨; 无声时为 null. */
    fun screenTrack(value: Any?): AudioTrackOptions? = when (value) {
        is Map<*, *> -> {
            unknownKey(value, TRACK_KEYS)?.let { throw invalid("unknown option audio.$it (expected ${TRACK_KEYS.joinToString()})") }
            val source = source(value["source"] ?: RecordingAudioSource.MICROPHONE.key, "options.audio.source")
            if (source == RecordingAudioSource.NONE) null else track(source, value, "options.audio.")
        }
        else -> source(value, "options.audio").takeUnless { it == RecordingAudioSource.NONE }?.let { RecordingOptions.defaultTrack(it) }
    }

    /**
     * The kernel options of `video.record`; [captureWidth] and [captureHeight] are the capture size, [encoders] gives the
     * H.264 encoders the default size is fitted to (VideoEncoderCatalog on a device).
     * zh-CN: `video.record` 的内核选项; [captureWidth] 与 [captureHeight] 为截图尺寸, 默认尺寸按 [encoders] 给出的 H.264 编码器对齐
     * (设备上为 VideoEncoderCatalog).
     */
    fun screen(options: Map<String, Any?>, captureWidth: Int, captureHeight: Int, encoders: VideoEncoderSource): ScreenRecordingOptions {
        unknownKey(options, SCREEN_KEYS)?.let { throw invalid("unknown option $it (expected ${SCREEN_KEYS.joinToString()} and onStop)") }
        if (options.containsKey("width") != options.containsKey("height")) throw invalid("options.width and options.height must be given together")
        val explicitWidth = options["width"]?.let { integer(options, "width", 0, RecordingOptions.DIMENSIONS) }
        val explicitHeight = options["height"]?.let { integer(options, "height", 0, RecordingOptions.DIMENSIONS) }
        val frameRate = integer(options, "frameRate", RecordingOptions.DEFAULT_FRAME_RATE, RecordingOptions.FRAME_RATES)
        val bitRate = integer(options, "bitRate", RecordingOptions.DEFAULT_VIDEO_BIT_RATE, RecordingOptions.VIDEO_BIT_RATES)
        val size = if (explicitWidth != null && explicitHeight != null) VideoSize(explicitWidth, explicitHeight)
        else RecordingVideoSizes.defaultSize(captureWidth, captureHeight, encoders.encoders(RecordingVideoSizes.MIME_AVC, frameRate, bitRate))
        val width = explicitWidth ?: size.width
        val height = explicitHeight ?: size.height
        val track = screenTrack(options["audio"])
        val maxDuration = maxDuration(options)
        // The data class validates itself on construction, so construction maps to INVALID_OPTIONS as well.
        // zh-CN: 数据类在构造时自行校验, 因此构造本身也映射为 INVALID_OPTIONS.
        return checked { ScreenRecordingOptions(width, height, frameRate, bitRate, track, maxDuration) }
    }

    /** The kernel options of `audio.record` for [output] (the explicit or default path). zh-CN: `audio.record` 针对 [output] (显式或默认路径) 的内核选项. */
    fun audio(options: Map<String, Any?>, output: String?): AudioRecordingOptions {
        unknownKey(options, AUDIO_KEYS)?.let { throw invalid("unknown option $it (expected ${AUDIO_KEYS.joinToString()} and onStop)") }
        val source = source(options["source"] ?: RecordingAudioSource.MICROPHONE.key, "options.source")
        if (source == RecordingAudioSource.NONE) throw invalid("options.source must be mic, microphone, playback or mixed")
        val format = audioFormat(options["format"], output)
        val overwrite = when (val value = options["overwrite"]) {
            null -> false
            is Boolean -> value
            else -> throw invalid("options.overwrite must be a boolean")
        }
        val track = track(source, options, "options.")
        val maxDuration = maxDuration(options)
        val recording = checked { AudioRecordingOptions(track, format, maxDuration, overwrite) }
        return recording
    }

    /**
     * The format of `audio.record`: `format` when given (`m4a` or `wav`), else the extension of [output], else M4A; an
     * explicit output must end with `.m4a` or `.wav` and match `format`.
     * zh-CN: `audio.record` 的格式: 给出 `format` (`m4a` 或 `wav`) 时用它, 否则随 [output] 的扩展名, 再否则为 M4A; 显式输出须以 `.m4a` 或 `.wav`
     * 结尾并与 `format` 一致.
     */
    fun audioFormat(value: Any?, output: String?): AudioOutputFormat {
        val explicit = when (value) {
            null -> null
            is String -> AudioOutputFormat.of(value.lowercase()) ?: throw unsupported("options.format must be m4a or wav, got $value")
            else -> throw invalid("options.format must be m4a or wav")
        }
        if (output == null) return explicit ?: AudioOutputFormat.M4A
        val extension = extensionOf(output)
        val implied = AudioOutputFormat.of(extension)
            ?: throw unsupported("audio recording output must end with .m4a or .wav, got ${output.substringAfterLast('/')}")
        if (explicit != null && explicit != implied) throw invalid("options.format ${explicit.key} does not match the output extension .$extension")
        return implied
    }

    /** Checks an explicit screen recording output (absolute, `.mp4`, not existing). zh-CN: 检查显式录屏输出 (绝对路径, `.mp4`, 不存在). */
    fun checkScreenOutput(path: String, exists: (String) -> Boolean) {
        checkAbsolute(path)
        if (extensionOf(path) != SCREEN_EXTENSION) throw unsupported("screen recording output must end with .mp4, got ${path.substringAfterLast('/')}")
        if (exists(path)) throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "screen recording output already exists: $path")
    }

    /** Checks an explicit audio recording output (absolute, not existing unless [overwrite]). zh-CN: 检查显式录音输出 (绝对路径, 除非 [overwrite] 否则不存在). */
    fun checkAudioOutput(path: String, overwrite: Boolean, exists: (String) -> Boolean, isDirectory: (String) -> Boolean) {
        checkAbsolute(path)
        if (isDirectory(path)) throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "audio recording output is a directory: $path")
        if (!overwrite && exists(path)) throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "audio recording output already exists: $path")
    }

    /** The default output of a recording (roadmap D14). zh-CN: 录制的默认输出 (路线图 D14). */
    fun defaultOutput(storageRoot: String, audio: AudioOutputFormat?, timestampMillis: Long, zone: TimeZone, taken: (String) -> Boolean): String {
        val directory = MediaStudioOutputPaths.recordingDirectory(storageRoot, audio != null)
        val base = if (audio != null) AUDIO_BASE_NAME else SCREEN_BASE_NAME
        val extension = audio?.key ?: SCREEN_EXTENSION
        val candidate = "$directory/$base-${MediaStudioOutputPaths.timestamp(timestampMillis, zone)}.$extension"
        return MediaStudioOutputPaths.uniquePath(candidate, taken)
    }

    // ------------------------------------------------------------------ results

    fun track(track: AudioTrackOptions?): Map<String, Any?>? = track?.let {
        linkedMapOf("source" to it.source.key, "sampleRate" to it.sampleRate, "channels" to it.channels, "bitRate" to it.bitRate)
    }

    fun screenStatus(status: ScreenRecordingStatus): Map<String, Any?> = linkedMapOf(
        "id" to status.id,
        "state" to status.state,
        "path" to status.path,
        "width" to status.width,
        "height" to status.height,
        "frameRate" to status.frameRate,
        "bitRate" to status.bitRate,
        "audio" to track(status.audio),
        "elapsedMillis" to status.elapsedMillis,
        "maxDurationMillis" to status.maxDurationMillis,
        "error" to status.error,
    )

    fun screenResult(result: ScreenRecordingResult): Map<String, Any?> = linkedMapOf(
        "id" to result.id,
        "path" to result.path,
        "reason" to result.reason,
        "sizeBytes" to result.sizeBytes,
        "durationMillis" to result.durationMillis,
        "width" to result.width,
        "height" to result.height,
        "frameRate" to result.frameRate,
        "bitRate" to result.bitRate,
        "mime" to result.mimeType,
        "videoCodec" to result.videoCodec,
        "audioCodec" to result.audioCodec,
        "audio" to track(result.audio),
    )

    fun audioStatus(status: AudioRecordingStatus): Map<String, Any?> = linkedMapOf(
        "id" to status.id,
        "state" to status.state,
        "path" to status.path,
        "format" to status.format.key,
        "audio" to track(status.track),
        "elapsedMillis" to status.elapsedMillis,
        "recordedMillis" to status.recordedMillis,
        "maxDurationMillis" to status.maxDurationMillis,
        "error" to status.error,
    )

    fun audioResult(result: AudioRecordingResult): Map<String, Any?> = linkedMapOf(
        "id" to result.id,
        "path" to result.path,
        "reason" to result.reason,
        "format" to result.format.key,
        "mime" to result.mimeType,
        "sizeBytes" to result.sizeBytes,
        "durationMillis" to result.durationMillis,
        "elapsedMillis" to result.elapsedMillis,
        "audio" to track(result.track),
    )

    /** The argument of `onStop`: the result, or `{reason, error}` when the recording failed. zh-CN: `onStop` 的参数: 录制结果, 失败时为 `{reason, error}`. */
    fun stopEvent(reason: String, result: Map<String, Any?>?, error: Throwable?, path: String, id: String): Map<String, Any?> {
        if (result != null && error == null) return result
        return linkedMapOf("id" to id, "path" to path, "reason" to reason, "error" to error?.let { errorOf(it).error.message })
    }

    // ------------------------------------------------------------------ errors

    /**
     * A kernel failure as the script sees it: bad options are INVALID_OPTIONS, an existing output IO_ERROR, a missing
     * permission or capture session PERMISSION_DENIED, a shared capture session another participant records LIMIT_EXCEEDED,
     * file failures IO_ERROR, anything else INTERNAL_ERROR.
     * zh-CN: 脚本眼中的内核失败: 选项错误为 INVALID_OPTIONS, 输出已存在为 IO_ERROR, 缺少权限或截图会话为 PERMISSION_DENIED, 其他参与者正在录制的共享截图会话为
     * LIMIT_EXCEEDED, 文件失败为 IO_ERROR, 其他为 INTERNAL_ERROR.
     */
    fun errorOf(error: Throwable): MediaStudioPluginException {
        if (error is MediaStudioPluginException) return error
        val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        val code = when {
            error is SecurityException -> MediaStudioErrorCodes.PERMISSION_DENIED
            // Another participant records the shared screen capture session (docs/screen-capture/ROADMAP.md T7): one recorder at a time.
            // zh-CN: 其他参与者正在录制共享的屏幕捕获会话 (docs/screen-capture/ROADMAP.md T7): 同一时刻只有一个录制者.
            error is ScreenCaptureRecordingBusyException -> MediaStudioErrorCodes.LIMIT_EXCEEDED
            error is IllegalArgumentException && message.contains("already exists") -> MediaStudioErrorCodes.IO_ERROR
            error is IllegalArgumentException && message.contains("requires a screen capture session") -> MediaStudioErrorCodes.PERMISSION_DENIED
            error is IllegalArgumentException -> MediaStudioErrorCodes.INVALID_OPTIONS
            error is IOException -> MediaStudioErrorCodes.IO_ERROR
            else -> MediaStudioErrorCodes.INTERNAL_ERROR
        }
        val text = if (code == MediaStudioErrorCodes.INTERNAL_ERROR) "recording failed: $message" else message
        return MediaStudioErrorMapper.failure(code, text, error)
    }

    // ------------------------------------------------------------------ helpers

    private fun track(source: RecordingAudioSource, options: Map<*, *>, prefix: String): AudioTrackOptions {
        val defaults = RecordingOptions.defaultTrack(source)
        @Suppress("UNCHECKED_CAST")
        val values = options as Map<String, Any?>
        val sampleRate = integer(values, "sampleRate", defaults.sampleRate, RecordingOptions.SAMPLE_RATES, prefix)
        val channels = integer(values, "channels", defaults.channels, RecordingOptions.CHANNELS, prefix)
        val bitRate = integer(values, "bitRate", defaults.bitRate, RecordingOptions.AUDIO_BIT_RATES, prefix)
        return checked { AudioTrackOptions(source, sampleRate, channels, bitRate) }
    }

    private fun maxDuration(options: Map<String, Any?>): Long {
        val value = options["maxDuration"] ?: return 0L
        val number = (value as? Number)?.toDouble()
        if (number == null || !number.isFinite() || number % 1 != 0.0 || number < 0 || number > RecordingOptions.MAX_DURATION_LIMIT_MILLIS) {
            throw invalid("options.maxDuration must be an integer between 0 (no limit) and ${RecordingOptions.MAX_DURATION_LIMIT_MILLIS} milliseconds")
        }
        return number.toLong()
    }

    private fun integer(options: Map<String, Any?>, name: String, default: Int, range: IntRange, prefix: String = "options."): Int {
        val value = options[name] ?: return default
        val number = (value as? Number)?.toDouble()
        if (number == null || !number.isFinite() || number % 1 != 0.0 || number < range.first || number > range.last) {
            throw invalid("$prefix${RecordingOptions.integerMessage(name, range).removeSuffix(".")}")
        }
        return number.toInt()
    }

    private fun unknownKey(options: Map<*, *>, keys: Set<String>): String? = options.keys.map { it.toString() }.firstOrNull { it !in keys }

    private fun extensionOf(path: String): String {
        val name = path.substringAfterLast('/')
        return if (name.lastIndexOf('.') > 0) name.substringAfterLast('.').lowercase() else ""
    }

    private fun checkAbsolute(path: String) {
        if (!path.startsWith("/") || path.endsWith("/")) throw invalid("output must be an absolute file path, got $path")
    }

    private inline fun <T> checked(block: () -> T): T = try {
        block()
    } catch (e: IllegalArgumentException) {
        throw invalid(e.message?.removeSuffix(".") ?: "invalid recording options")
    }

    private fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

    private fun unsupported(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.UNSUPPORTED_FORMAT, detail)

    /** The file name of [path] for messages. zh-CN: 用于消息的 [path] 文件名. */
    internal fun nameOf(path: String): String = File(path).name
}
