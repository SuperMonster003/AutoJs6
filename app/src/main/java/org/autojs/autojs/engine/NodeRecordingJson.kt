package org.autojs.autojs.engine

import org.autojs.autojs.core.record.AudioTrackOptions
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingOptions
import org.autojs.autojs.core.record.RecordingStates
import org.autojs.autojs.core.record.RecordingVideoSizes
import org.autojs.autojs.core.record.ScreenRecordingOptions
import org.autojs.autojs.core.record.ScreenRecordingResult
import org.autojs.autojs.core.record.ScreenRecordingStatus
import org.autojs.autojs.core.record.VideoEncoderSource
import org.json.JSONObject

/**
 * JSON of the Node / Bun screen recording bridge on top of the core/record kernel. The option keys, messages, defaults
 * (AAC 48 kHz mono at 128 kbit/s) and result fields are the bridge contract of runtime-node-recording-2026-10-17.
 *
 * zh-CN: 基于 core/record 内核的 Node / Bun 录屏桥接 JSON. 选项名, 消息, 默认值 (AAC 48 kHz 单声道 128 kbit/s) 与结果字段
 * 是 runtime-node-recording-2026-10-17 的桥接契约.
 */
internal object NodeRecordingJson {

    const val SAMPLE_RATE = 48_000
    const val CHANNELS = 1
    const val BIT_RATE = 128_000

    fun audioSource(options: JSONObject): String = when (val value = options.opt("audio")) {
        null, JSONObject.NULL, false, "none" -> "none"
        "microphone", "playback", "mixed" -> value as String
        else -> throw IllegalArgumentException("audio must be none, microphone, playback, mixed or false.")
    }

    /**
     * Options of `screen.record`; without width and height the capture size [captureWidth] x [captureHeight] is fitted to
     * the H.264 encoders of [encoders] ([RecordingVideoSizes], 3-Slate Studio Q33 (A)).
     * zh-CN: `screen.record` 的选项; 不给宽高时, 截图尺寸 [captureWidth] x [captureHeight] 按 [encoders] 的 H.264 编码器对齐
     * ([RecordingVideoSizes], 3-Slate Studio Q33 (A)).
     */
    fun screenOptions(options: JSONObject, captureWidth: Int, captureHeight: Int, encoders: VideoEncoderSource): ScreenRecordingOptions {
        val explicitWidth = if (options.has("width")) integer(options, "width", 0, RecordingOptions.DIMENSIONS) else null
        val explicitHeight = if (options.has("height")) integer(options, "height", 0, RecordingOptions.DIMENSIONS) else null
        val frameRate = integer(options, "frameRate", RecordingOptions.DEFAULT_FRAME_RATE, RecordingOptions.FRAME_RATES)
        val bitRate = integer(options, "bitRate", RecordingOptions.DEFAULT_VIDEO_BIT_RATE, RecordingOptions.VIDEO_BIT_RATES)
        val source = checkNotNull(RecordingAudioSource.of(audioSource(options)))
        require(options.keys().asSequence().all(::isScreenOption)) { "Recording options are width, height, frameRate, bitRate and audio." }
        require(options.has("width") == options.has("height")) { "Recording width and height must be specified together." }
        val audio = if (source == RecordingAudioSource.NONE) null else AudioTrackOptions(source, SAMPLE_RATE, CHANNELS, BIT_RATE)
        val size = if (explicitWidth != null && explicitHeight != null) null
        else RecordingVideoSizes.defaultSize(captureWidth, captureHeight, encoders.encoders(RecordingVideoSizes.MIME_AVC, frameRate, bitRate))
        return ScreenRecordingOptions(explicitWidth ?: checkNotNull(size).width, explicitHeight ?: checkNotNull(size).height, frameRate, bitRate, audio)
    }

    fun screenStatus(status: ScreenRecordingStatus): JSONObject {
        val state = when {
            status.error != null -> RecordingStates.FAILED
            status.state == RecordingStates.RECORDING -> "recording"
            else -> status.state
        }
        return JSONObject().put("state", state)
            .put("id", status.id).put("path", status.path).put("width", status.width).put("height", status.height)
            .put("frameRate", status.frameRate).put("bitRate", status.bitRate)
            .put("elapsedMs", status.elapsedMillis)
            .put("audio", status.audio != null).put("audioSource", sourceKey(status.audio))
            .put("error", status.error ?: JSONObject.NULL)
    }

    fun screenResult(result: ScreenRecordingResult): JSONObject {
        val audio = result.audio
        return JSONObject().put("id", result.id).put("path", result.path).put("size", result.sizeBytes)
            .put("durationMs", result.durationMillis).put("width", result.width).put("height", result.height)
            .put("mimeType", result.mimeType).put("videoCodec", result.videoCodec).put("audio", audio != null)
            .put("audioSource", sourceKey(audio)).put("audioCodec", result.audioCodec ?: JSONObject.NULL)
            .put("audioSampleRate", audio?.sampleRate ?: JSONObject.NULL)
            .put("audioChannels", audio?.channels ?: JSONObject.NULL)
    }

    private fun sourceKey(audio: AudioTrackOptions?): String = audio?.source?.key ?: RecordingAudioSource.NONE.key

    private fun isScreenOption(key: String): Boolean = when (key) {
        "width", "height", "frameRate", "bitRate", "audio" -> true
        else -> false
    }

    private fun integer(options: JSONObject, name: String, default: Int, range: IntRange): Int {
        if (!options.has(name)) return default
        val value = (options.opt(name) as? Number)?.toDouble()
        require(value != null && value.isFinite() && value % 1 == 0.0 && value >= range.first && value <= range.last) { RecordingOptions.integerMessage(name, range) }
        return value.toInt()
    }
}
