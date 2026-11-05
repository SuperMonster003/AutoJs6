package org.autojs.plugin.mediastudio.api

/**
 * Operation names of [MediaStudioRequestKeys.OP] (roadmap appendix C.2). Each processing method of the script modules
 * (roadmap appendix B.1 / B.2) maps to exactly one operation, listed in [SCRIPT_METHODS]; its `xxxAsync` form sends the
 * same operation. The host implements `video.record`, `audio.record`, `isAvailable`, `version`, `tasks` and `cancelAll`
 * itself, so they have no operation. Later contract releases may only append names (`MediaStudioContractTest`).
 *
 * zh-CN: [MediaStudioRequestKeys.OP] 的操作名 (路线图附录 C.2). 脚本模块的每个加工方法 (路线图附录 B.1 / B.2) 恰好对应一个操作, 见
 * [SCRIPT_METHODS]; 其 `xxxAsync` 形态发送同一操作. `video.record`, `audio.record`, `isAvailable`, `version`, `tasks` 与 `cancelAll`
 * 由宿主自行实现, 没有对应操作. 后续契约只能追加名称.
 */
object MediaStudioOps {

    // Module `video` (roadmap appendix B.1).

    const val PROBE = "probe"
    const val TRIM = "trim"
    const val CONCAT = "concat"
    const val SPEED = "speed"
    const val TRANSFORM = "transform"
    const val OVERLAY = "overlay"
    const val FRAMES = "frames"
    const val FRAME = "frame"
    const val THUMBNAIL = "thumbnail"
    const val TO_GIF = "toGif"
    const val EXTRACT_AUDIO = "extractAudio"
    const val REMOVE_AUDIO = "removeAudio"
    const val TRANSCODE = "transcode"
    const val COMPOSE = "compose"
    const val BURN_SUBTITLES = "burnSubtitles"
    const val SUBTITLES_PARSE = "subtitlesParse"
    const val SUBTITLES_WRITE = "subtitlesWrite"

    // Module `audio` (roadmap appendix B.2).

    const val AUDIO_PROBE = "audioProbe"
    const val AUDIO_TRIM = "audioTrim"
    const val AUDIO_CONCAT = "audioConcat"
    const val AUDIO_MIX = "audioMix"
    const val AUDIO_VOLUME = "audioVolume"
    const val AUDIO_CONVERT = "audioConvert"
    const val AUDIO_SPEED = "audioSpeed"

    /** Plugin 1.1.0: command passthrough to the FFmpeg library (roadmap D5); answered with `LIBRARY_MISSING` until it is installed. */
    const val FFMPEG = "ffmpeg"

    // Plugin 1.2.0: recording with the plugin's own projection (roadmap D2, P7.1); no script method maps to them.

    const val RECORD_START = "recordStart"
    const val RECORD_STOP = "recordStop"
    const val RECORD_CANCEL = "recordCancel"
    const val RECORD_STATUS = "recordStatus"

    /** The operations of plugin 1.0.0, in the order of roadmap appendix C.2. */
    val PROCESSING: List<String> = listOf(
        PROBE, TRIM, CONCAT, SPEED, TRANSFORM, OVERLAY, FRAMES, FRAME, THUMBNAIL, TO_GIF, EXTRACT_AUDIO, REMOVE_AUDIO,
        TRANSCODE, COMPOSE, BURN_SUBTITLES, SUBTITLES_PARSE, SUBTITLES_WRITE,
        AUDIO_PROBE, AUDIO_TRIM, AUDIO_CONCAT, AUDIO_MIX, AUDIO_VOLUME, AUDIO_CONVERT, AUDIO_SPEED,
    )

    /** Operations reserved for plugin 1.1.0 ([FFMPEG]) and 1.2.0 (recording); a 1.0.0 plugin answers them with `INVALID_OPTIONS`. */
    val LATER: List<String> = listOf(FFMPEG, RECORD_START, RECORD_STOP, RECORD_CANCEL, RECORD_STATUS)

    /** Every operation name of contract version 1. */
    val ALL: List<String> = PROCESSING + LATER

    /** Operations whose script method belongs to the `audio` module. */
    val AUDIO: Set<String> = setOf(AUDIO_PROBE, AUDIO_TRIM, AUDIO_CONCAT, AUDIO_MIX, AUDIO_VOLUME, AUDIO_CONVERT, AUDIO_SPEED)

    /**
     * Script method (module and method name as written in roadmap appendix B) to operation, for every method the plugin
     * implements. `video.subtitles.parse` and `video.subtitles.write` keep their namespace.
     */
    val SCRIPT_METHODS: Map<String, String> = linkedMapOf(
        "video.probe" to PROBE,
        "video.trim" to TRIM,
        "video.concat" to CONCAT,
        "video.speed" to SPEED,
        "video.transform" to TRANSFORM,
        "video.overlay" to OVERLAY,
        "video.frames" to FRAMES,
        "video.frame" to FRAME,
        "video.thumbnail" to THUMBNAIL,
        "video.toGif" to TO_GIF,
        "video.extractAudio" to EXTRACT_AUDIO,
        "video.removeAudio" to REMOVE_AUDIO,
        "video.transcode" to TRANSCODE,
        "video.compose" to COMPOSE,
        "video.burnSubtitles" to BURN_SUBTITLES,
        "video.subtitles.parse" to SUBTITLES_PARSE,
        "video.subtitles.write" to SUBTITLES_WRITE,
        "video.ffmpeg" to FFMPEG,
        "audio.probe" to AUDIO_PROBE,
        "audio.trim" to AUDIO_TRIM,
        "audio.concat" to AUDIO_CONCAT,
        "audio.mix" to AUDIO_MIX,
        "audio.volume" to AUDIO_VOLUME,
        "audio.convert" to AUDIO_CONVERT,
        "audio.speed" to AUDIO_SPEED,
    )

    fun isKnown(op: String?): Boolean = op != null && op in ALL

    /** The script method of [op], or null for the recording operations of plugin 1.2.0 and unknown names. */
    fun scriptMethodOf(op: String): String? = SCRIPT_METHODS.entries.firstOrNull { it.value == op }?.key
}
