package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps

/**
 * The option rules of the operations whose schema the plugin has frozen (3-Slate Studio roadmap P2.1 / P2.2, appendix
 * B.1), applied by the host before it submits; the plugin checks again (roadmap 5.2). Copied from the plugin's
 * `core/OperationOptions.kt` (AutoJs6-Plugin-Three-Slate-Studio, 2026-11-05) with the same messages: unknown keys and
 * values out of range are INVALID_OPTIONS, a null value counts as absent, numbers may arrive as Double, integer options
 * need an integral value. Operations outside [CHECKED_OPS] are checked by the plugin alone until their card adds them
 * here (board Q24).
 * zh-CN: 插件已冻结选项模式的操作的选项规则 (3-Slate Studio 路线图 P2.1 / P2.2, 附录 B.1), 宿主提交前校验, 插件再校验一次 (路线图 5.2).
 * 照插件 `core/OperationOptions.kt` (AutoJs6-Plugin-Three-Slate-Studio, 2026-11-05) 复制, 消息相同: 未知键与越界值为 INVALID_OPTIONS,
 * 值为 null 视为未提供, 数字可能是 Double, 整数选项要求整数值. [CHECKED_OPS] 以外的操作在其卡片把规则加到这里之前只由插件校验 (看板 Q24).
 */
object MediaStudioOptionRules {

    const val MIN_DIMENSION = 16
    const val MAX_DIMENSION = 8192
    const val MAX_SCALE = 8.0
    const val MIN_VIDEO_BIT_RATE = 100_000
    const val MAX_VIDEO_BIT_RATE = 200_000_000
    const val MIN_AUDIO_BIT_RATE = 8_000
    const val MAX_AUDIO_BIT_RATE = 512_000
    const val MIN_FRAME_RATE = 1.0
    const val MAX_FRAME_RATE = 120.0

    /** 2^53: larger JSON numbers are not exact. zh-CN: 2^53: 更大的 JSON 数字不精确. */
    const val MAX_TIME_MILLIS = 9_007_199_254_740_992L

    const val CODEC_H264 = "h264"
    const val CODEC_H265 = "h265"
    val CODECS: List<String> = listOf(CODEC_H264, CODEC_H265)
    val FITS: List<String> = listOf("contain", "cover", "stretch")
    val FLIPS: List<String> = listOf("none", "horizontal", "vertical", "both")

    /** Containers of `extractAudio` and `audio.convert`. zh-CN: `extractAudio` 与 `audio.convert` 的容器. */
    val AUDIO_FORMATS: List<String> = listOf("m4a", "wav", "flac", "ogg")

    val SAMPLE_RATES: List<Int> = listOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
    val OPUS_SAMPLE_RATES: List<Int> = listOf(8_000, 12_000, 16_000, 24_000, 48_000)

    val SINGLE_INPUT_OPS: Set<String> = setOf(
        MediaStudioOps.TRIM,
        MediaStudioOps.SPEED,
        MediaStudioOps.TRANSFORM,
        MediaStudioOps.TRANSCODE,
        MediaStudioOps.REMOVE_AUDIO,
        MediaStudioOps.EXTRACT_AUDIO,
    )

    /** Operations whose options the host checks (the submit operations of plugin P2.1). zh-CN: 宿主校验选项的操作 (插件 P2.1 的 submit 操作). */
    val CHECKED_OPS: List<String> = listOf(
        MediaStudioOps.TRIM,
        MediaStudioOps.CONCAT,
        MediaStudioOps.SPEED,
        MediaStudioOps.TRANSFORM,
        MediaStudioOps.TRANSCODE,
        MediaStudioOps.REMOVE_AUDIO,
        MediaStudioOps.EXTRACT_AUDIO,
    )

    /**
     * Checks [options] of [op] (one of [CHECKED_OPS]) for [inputCount] inputs; returns the container extension of
     * `extractAudio` (m4a by default) and null for video operations.
     * zh-CN: 校验 [op] (属于 [CHECKED_OPS]) 在 [inputCount] 个输入下的 [options]; `extractAudio` 返回容器扩展名 (默认 m4a), 视频操作返回 null.
     */
    fun check(op: String, inputCount: Int, options: Map<String, Any?>): String? {
        if (op in SINGLE_INPUT_OPS && inputCount != 1) {
            throw invalid("$op takes exactly 1 input, got $inputCount")
        }
        if (op == MediaStudioOps.CONCAT && inputCount < 2) {
            throw invalid("concat takes at least 2 inputs, got $inputCount")
        }
        val reader = OptionReader(options, "options.")
        var audioFormat: String? = null
        when (op) {
            MediaStudioOps.TRIM -> trim(reader)
            MediaStudioOps.CONCAT -> {
                reader.dimension("width")
                reader.dimension("height")
                reader.choice("fit", FITS)
                reader.videoEncoding()
            }
            MediaStudioOps.SPEED -> {
                reader.double("factor", MediaStudioLimits.MIN_SPEED_FACTOR, MediaStudioLimits.MAX_SPEED_FACTOR)
                    ?: throw invalid("options.factor is required")
                reader.bool("keepPitch")
                reader.videoEncoding()
            }
            MediaStudioOps.TRANSFORM -> transform(reader)
            MediaStudioOps.TRANSCODE -> {
                reader.dimension("width")
                reader.dimension("height")
                reader.choice("fit", FITS)
                reader.videoEncoding(withFrameRate = true)
                reader.child("audio")?.let { audio ->
                    audio.audioEncoding(SAMPLE_RATES)
                    audio.finish()
                }
            }
            MediaStudioOps.REMOVE_AUDIO -> Unit
            MediaStudioOps.EXTRACT_AUDIO -> audioFormat = extractAudio(reader)
            else -> throw IllegalArgumentException("not a checked operation: $op")
        }
        reader.finish()
        return audioFormat
    }

    private fun trim(reader: OptionReader) {
        val start = reader.long("start", 0, MAX_TIME_MILLIS)
        val end = reader.long("end", 1, MAX_TIME_MILLIS)
        val duration = reader.long("duration", 1, MAX_TIME_MILLIS)
        if (start == null && end == null && duration == null) {
            throw invalid("trim needs options.start, options.end or options.duration")
        }
        if (end != null && duration != null) {
            throw invalid("options.end and options.duration are exclusive")
        }
        val startMillis = start ?: 0L
        if (end != null && end <= startMillis) {
            throw invalid("options.end ($end) must be greater than options.start ($startMillis)")
        }
        if (duration != null && startMillis + duration > MAX_TIME_MILLIS) {
            throw invalid("options.start + options.duration is too large")
        }
    }

    private fun transform(reader: OptionReader) {
        val width = reader.dimension("width")
        val height = reader.dimension("height")
        val scale = reader.double("scale", 0.0, MAX_SCALE, minExclusive = true)
        if (scale != null && (width != null || height != null)) {
            throw invalid("options.scale and options.width / options.height are exclusive")
        }
        val rotate = reader.long("rotate", -MAX_TIME_MILLIS, MAX_TIME_MILLIS)?.let { degrees ->
            if (degrees % 90L != 0L) throw invalid("options.rotate must be a multiple of 90, got $degrees")
            (((degrees % 360L) + 360L) % 360L).toInt()
        } ?: 0
        val crop = reader.child("crop")?.also { crop ->
            crop.int("x", 0, Int.MAX_VALUE)
            crop.int("y", 0, Int.MAX_VALUE)
            crop.int("width", MIN_DIMENSION, Int.MAX_VALUE) ?: throw invalid("options.crop.width is required")
            crop.int("height", MIN_DIMENSION, Int.MAX_VALUE) ?: throw invalid("options.crop.height is required")
            crop.finish()
        }
        val flip = reader.choice("flip", FLIPS) ?: "none"
        if (width == null && height == null && scale == null && rotate == 0 && crop == null && flip == "none") {
            throw invalid("transform needs one of options.width, height, scale, rotate, crop or flip")
        }
        reader.choice("fit", FITS)
        reader.videoEncoding()
    }

    private fun extractAudio(reader: OptionReader): String {
        val format = reader.choice("format", AUDIO_FORMATS) ?: "m4a"
        val rates = if (format == "ogg") OPUS_SAMPLE_RATES else SAMPLE_RATES
        val bitRate = reader.audioEncoding(rates)
        if (bitRate != null && (format == "wav" || format == "flac")) {
            throw invalid("options.bitRate does not apply to lossless $format")
        }
        return format
    }

    /** Returns the audio bit rate. zh-CN: 返回音频码率. */
    private fun OptionReader.audioEncoding(sampleRates: List<Int>): Int? {
        val bitRate = int("bitRate", MIN_AUDIO_BIT_RATE, MAX_AUDIO_BIT_RATE)
        int("sampleRate", 1, Int.MAX_VALUE)?.let { rate ->
            if (rate !in sampleRates) throw invalid("${name("sampleRate")} must be one of ${sampleRates.joinToString()}, got $rate")
        }
        int("channels", 1, 2)
        return bitRate
    }

    private fun OptionReader.videoEncoding(withFrameRate: Boolean = false) {
        choice("codec", CODECS)
        int("bitRate", MIN_VIDEO_BIT_RATE, MAX_VIDEO_BIT_RATE)
        if (withFrameRate) double("frameRate", MIN_FRAME_RATE, MAX_FRAME_RATE)
    }

    private fun OptionReader.dimension(key: String): Int? = int(key, MIN_DIMENSION, MAX_DIMENSION)?.let { it and 1.inv() }

    internal fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

    /**
     * Reads one options object and remembers which keys it read, so [finish] rejects the unknown ones; a null value is
     * absent for known and unknown keys alike.
     * zh-CN: 读取一个选项对象并记住读过的键, [finish] 据此拒绝未知键; 值为 null 视为未提供, 已知键与未知键都一样.
     */
    class OptionReader(private val values: Map<String, Any?>, private val prefix: String) {

        private val read = mutableSetOf<String>()

        fun name(key: String) = prefix + key

        private fun raw(key: String): Any? {
            read += key
            return values[key]
        }

        fun bool(key: String): Boolean? = when (val value = raw(key)) {
            null -> null
            is Boolean -> value
            else -> throw invalid("${name(key)} must be a boolean")
        }

        fun choice(key: String, choices: Collection<String>): String? = when (val value = raw(key)) {
            null -> null
            is String -> value.takeIf { it in choices } ?: throw invalid("${name(key)} must be one of ${choices.joinToString()}, got $value")
            else -> throw invalid("${name(key)} must be a string")
        }

        fun double(key: String, min: Double, max: Double, minExclusive: Boolean = false): Double? {
            val value = number(key) ?: return null
            val below = if (minExclusive) value <= min else value < min
            if (below || value > max) {
                val lower = if (minExclusive) "greater than ${format(min)}" else "at least ${format(min)}"
                throw invalid("${name(key)} must be $lower and at most ${format(max)}, got ${format(value)}")
            }
            return value
        }

        fun long(key: String, min: Long, max: Long): Long? {
            val value = number(key) ?: return null
            if (value != Math.floor(value)) throw invalid("${name(key)} must be an integer, got ${format(value)}")
            if (value < min.toDouble() || value > max.toDouble()) {
                throw invalid("${name(key)} must be between $min and $max, got ${format(value)}")
            }
            return value.toLong()
        }

        fun int(key: String, min: Int, max: Int): Int? = long(key, min.toLong(), max.toLong())?.toInt()

        fun child(key: String): OptionReader? = when (val value = raw(key)) {
            null -> null
            is Map<*, *> -> OptionReader(value.entries.associate { (k, v) -> k.toString() to v }, "${name(key)}.")
            else -> throw invalid("${name(key)} must be an object")
        }

        fun finish() {
            val unknown = values.filter { (key, value) -> key !in read && value != null }.keys.sorted()
            if (unknown.isNotEmpty()) {
                throw invalid("unknown option ${unknown.joinToString { name(it) }}")
            }
        }

        private fun number(key: String): Double? = when (val value = raw(key)) {
            null -> null
            is Number -> value.toDouble().also {
                if (it.isNaN() || it.isInfinite()) throw invalid("${name(key)} must be a finite number")
            }
            else -> throw invalid("${name(key)} must be a number")
        }

        private fun format(value: Double): String =
            if (value == Math.floor(value) && Math.abs(value) < 1e15) value.toLong().toString() else value.toString()
    }
}
