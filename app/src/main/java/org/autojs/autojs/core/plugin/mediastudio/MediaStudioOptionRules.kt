package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The option rules of the operations whose schema the plugin has frozen (3-Slate Studio roadmap P2.1 - P2.5, appendix
 * B.1 - B.3), applied by the host before it submits; the plugin checks again (roadmap 5.2). Copied from the plugin's
 * `core/OperationOptions.kt`, `core/OverlayOptions.kt` and `core/FrameTimes.kt` (AutoJs6-Plugin-Three-Slate-Studio,
 * 2026-11-06) with the same messages and the same order of checks: unknown keys and values out of range are
 * INVALID_OPTIONS, a null value counts as absent, numbers may arrive as Double, integer options need an integral value.
 * The `compose` timeline follows the plugin's `core/Timeline.kt` (P3.1 / P3.2, appendix B.4), `burnSubtitles` and
 * `timeline.subtitles` its `core/SubtitleOptions.kt` (P3.3); `subtitlesParse` and `subtitlesWrite` (no default output,
 * a subtitle extension) stay outside [CHECKED_OPS] and are checked by the plugin alone (board Q24, appendix D Q35).
 * zh-CN: 插件已冻结选项模式的操作的选项规则 (3-Slate Studio 路线图 P2.1 - P2.5, 附录 B.1 - B.3), 宿主提交前校验, 插件再校验一次 (路线图 5.2).
 * 照插件 `core/OperationOptions.kt`, `core/OverlayOptions.kt` 与 `core/FrameTimes.kt` (AutoJs6-Plugin-Three-Slate-Studio, 2026-11-06) 复制,
 * 消息与检查顺序相同: 未知键与越界值为 INVALID_OPTIONS, 值为 null 视为未提供, 数字可能是 Double, 整数选项要求整数值. `compose` 的时间线照插件
 * `core/Timeline.kt` (P3.1 / P3.2, 附录 B.4), `burnSubtitles` 与 `timeline.subtitles` 照插件 `core/SubtitleOptions.kt` (P3.3); `subtitlesParse`
 * 与 `subtitlesWrite` (无默认输出, 字幕扩展名) 不在 [CHECKED_OPS] 中, 只由插件校验 (看板 Q24, 附录 D Q35).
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

    /** Frames of one `frames` call (`times` or `count`). zh-CN: 一次 `frames` 调用的帧数上限 (`times` 或 `count`). */
    const val MAX_FRAMES = 1000
    const val MAX_GIF_FPS = 50

    /** The GIF NETSCAPE loop count is 16 bits. zh-CN: GIF NETSCAPE 循环次数为 16 位. */
    const val MAX_GIF_LOOP = 65_535
    const val MIN_IMAGE_QUALITY = 1
    const val MAX_IMAGE_QUALITY = 100

    /** Linear gain of `audioVolume` and the track volumes of `audioMix` (appendix D Q19 (a)). zh-CN: 线性增益上限 (附录 D Q19 (a)). */
    const val MAX_GAIN = 16.0
    const val MIN_NORMALIZE_DBFS = -60.0

    /** Decoders `audioMix` runs at once (appendix D Q18 (a)). zh-CN: `audioMix` 同时运行的解码器数 (附录 D Q18 (a)). */
    const val MAX_MIX_INPUTS = 16

    const val MAX_OVERLAYS = 64
    const val MAX_OVERLAY_TEXT_CHARS = 1000
    const val MAX_FONT_SIZE = 1000.0
    const val MAX_EFFECT_PIXELS = 100.0

    /** Overlay coordinates beyond twice the largest frame are mistakes. zh-CN: 超过最大帧两倍的叠加坐标视为错误. */
    const val MAX_OVERLAY_PIXELS = 16384.0
    const val MAX_OVERLAY_PERCENT = 1000.0

    const val CODEC_H264 = "h264"
    const val CODEC_H265 = "h265"
    val CODECS: List<String> = listOf(CODEC_H264, CODEC_H265)
    val FITS: List<String> = listOf("contain", "cover", "stretch")
    val FLIPS: List<String> = listOf("none", "horizontal", "vertical", "both")

    /** Transitions of `compose` (roadmap D30); `slide` and `wipe` take a direction. zh-CN: `compose` 的转场 (路线图 D30); `slide` 与 `wipe` 带方向. */
    val TRANSITIONS: List<String> = listOf("cut", "fade", "dissolve", "slide", "wipe", "zoom", "blur")
    val DIRECTIONAL_TRANSITIONS: Set<String> = setOf("slide", "wipe")
    val TRANSITION_DIRECTIONS: List<String> = listOf("left", "right", "up", "down")
    const val MAX_TIMELINE_FRAME_RATE = 120

    /**
     * Track limits of the `compose` timeline (appendix D Q34 (c), 2026-11-06): up to 8 x 2 + 16 = 32 sources may decode
     * together, so low-end devices may fail at random.
     * zh-CN: `compose` 时间线的轨道上限 (附录 D Q34 (c), 2026-11-06): 至多 8 x 2 + 16 = 32 个来源同时解码, 低端设备可能随机失败.
     */
    const val MAX_VIDEO_TRACKS = 8
    const val MAX_AUDIO_TRACKS = 16

    /** Containers of the audio operations (`extractAudio`, `audio.*`), M4A by default. zh-CN: 音频操作的容器, 默认 M4A. */
    val AUDIO_FORMATS: List<String> = listOf("m4a", "wav", "flac", "ogg")
    const val DEFAULT_AUDIO_FORMAT = "m4a"

    /** `format` values and extensions of still images; `jpeg` is `jpg`. zh-CN: 静态图片的 `format` 值与扩展名; `jpeg` 即 `jpg`. */
    val IMAGE_FORMATS: List<String> = listOf("png", "jpg", "jpeg")
    const val IMAGE_PNG = "png"
    const val IMAGE_JPG = "jpg"

    val SAMPLE_RATES: List<Int> = listOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
    val OPUS_SAMPLE_RATES: List<Int> = listOf(8_000, 12_000, 16_000, 24_000, 48_000)

    val OVERLAY_TYPES: List<String> = listOf("text", "image")
    val FONT_FAMILIES: List<String> = listOf("sans-serif", "serif", "monospace")
    val TEXT_ALIGNS: List<String> = listOf("left", "center", "right")
    val ANCHORS: List<String> = listOf("center", "top-left", "top", "top-right", "left", "right", "bottom-left", "bottom", "bottom-right")

    /** Cues of one array and characters of one cue text (plugin P3.3). zh-CN: 一个数组的 cue 上限与一条 cue 文本的字符上限 (插件 P3.3). */
    const val MAX_SUBTITLE_CUES = 10_000
    const val MAX_SUBTITLE_TEXT_CHARS = 1000

    /** Subtitle margins: pixels 0 - 4096 or 0 - 50 %. zh-CN: 字幕边距: 像素 0 - 4096 或 0 - 50 %. */
    const val MAX_SUBTITLE_MARGIN_PIXELS = 4096.0
    const val MAX_SUBTITLE_MARGIN_PERCENT = 50.0

    /** Color names of the overlay options (those of `android.graphics.Color`). zh-CN: 叠加选项的颜色名 (同 `android.graphics.Color`). */
    val COLOR_NAMES: Set<String> = setOf(
        "black", "darkgray", "gray", "lightgray", "white", "red", "green", "blue", "yellow", "cyan", "magenta", "aqua",
        "fuchsia", "darkgrey", "grey", "lightgrey", "lime", "maroon", "navy", "olive", "purple", "silver", "teal", "transparent",
    )

    val SINGLE_INPUT_OPS: Set<String> = setOf(
        MediaStudioOps.TRIM,
        MediaStudioOps.SPEED,
        MediaStudioOps.TRANSFORM,
        MediaStudioOps.TRANSCODE,
        MediaStudioOps.REMOVE_AUDIO,
        MediaStudioOps.EXTRACT_AUDIO,
        MediaStudioOps.OVERLAY,
        MediaStudioOps.FRAMES,
        MediaStudioOps.FRAME,
        MediaStudioOps.THUMBNAIL,
        MediaStudioOps.TO_GIF,
        MediaStudioOps.AUDIO_TRIM,
        MediaStudioOps.AUDIO_VOLUME,
        MediaStudioOps.AUDIO_CONVERT,
        MediaStudioOps.AUDIO_SPEED,
        MediaStudioOps.BURN_SUBTITLES,
    )

    /** Operations whose options the host checks (the submit operations of plugin P2.1 - P2.5). zh-CN: 宿主校验选项的操作 (插件 P2.1 - P2.5 的 submit 操作). */
    val CHECKED_OPS: List<String> = listOf(
        MediaStudioOps.TRIM,
        MediaStudioOps.CONCAT,
        MediaStudioOps.SPEED,
        MediaStudioOps.TRANSFORM,
        MediaStudioOps.TRANSCODE,
        MediaStudioOps.REMOVE_AUDIO,
        MediaStudioOps.EXTRACT_AUDIO,
        MediaStudioOps.OVERLAY,
        MediaStudioOps.FRAMES,
        MediaStudioOps.FRAME,
        MediaStudioOps.THUMBNAIL,
        MediaStudioOps.TO_GIF,
        MediaStudioOps.AUDIO_TRIM,
        MediaStudioOps.AUDIO_CONCAT,
        MediaStudioOps.AUDIO_MIX,
        MediaStudioOps.AUDIO_VOLUME,
        MediaStudioOps.AUDIO_CONVERT,
        MediaStudioOps.AUDIO_SPEED,
        MediaStudioOps.COMPOSE,
        MediaStudioOps.BURN_SUBTITLES,
    )

    /**
     * Checks [options] of [op] (one of [CHECKED_OPS]) for [inputCount] inputs, and the [timeline] of `compose`; returns the format of the output: the
     * container extension of the audio operations (m4a by default, appendix D Q16 (a)), `png` or `jpg` for `frame`,
     * `thumbnail` and `frames`, null for the video operations and `toGif`.
     * zh-CN: 校验 [op] (属于 [CHECKED_OPS]) 在 [inputCount] 个输入下的 [options], 以及 `compose` 的 [timeline]; 返回输出格式: 音频操作为容器扩展名 (默认 m4a, 附录 D Q16 (a)),
     * `frame`, `thumbnail` 与 `frames` 为 `png` 或 `jpg`, 视频操作与 `toGif` 为 null.
     */
    fun check(op: String, inputCount: Int, options: Map<String, Any?>, timeline: Map<String, Any?>? = null): String? {
        if (op in SINGLE_INPUT_OPS && inputCount != 1) {
            throw invalid("$op takes exactly 1 input, got $inputCount")
        }
        if ((op == MediaStudioOps.CONCAT || op == MediaStudioOps.AUDIO_CONCAT || op == MediaStudioOps.AUDIO_MIX) && inputCount < 2) {
            throw invalid("$op takes at least 2 inputs, got $inputCount")
        }
        if (op == MediaStudioOps.AUDIO_MIX && inputCount > MAX_MIX_INPUTS) {
            throw limit("audioMix takes at most $MAX_MIX_INPUTS inputs, got $inputCount")
        }
        val reader = OptionReader(options, "options.")
        val format: String? = when (op) {
            MediaStudioOps.TRIM -> {
                trim(reader)
                null
            }
            MediaStudioOps.CONCAT -> {
                reader.dimension("width")
                reader.dimension("height")
                reader.choice("fit", FITS)
                reader.videoEncoding()
                null
            }
            MediaStudioOps.SPEED -> {
                reader.double("factor", MediaStudioLimits.MIN_SPEED_FACTOR, MediaStudioLimits.MAX_SPEED_FACTOR)
                    ?: throw invalid("options.factor is required")
                reader.bool("keepPitch")
                reader.videoEncoding()
                null
            }
            MediaStudioOps.TRANSFORM -> {
                transform(reader)
                null
            }
            MediaStudioOps.TRANSCODE -> {
                reader.dimension("width")
                reader.dimension("height")
                reader.choice("fit", FITS)
                reader.videoEncoding(withFrameRate = true)
                reader.child("audio")?.let { audio ->
                    audio.audioEncoding(SAMPLE_RATES)
                    audio.finish()
                }
                null
            }
            MediaStudioOps.REMOVE_AUDIO -> null
            MediaStudioOps.EXTRACT_AUDIO -> reader.audioOutput(op)
            MediaStudioOps.OVERLAY -> {
                overlays(reader, "overlays")
                reader.videoEncoding()
                null
            }
            MediaStudioOps.FRAMES -> frames(reader)
            MediaStudioOps.FRAME -> {
                reader.time("at") ?: throw invalid("options.at is required")
                reader.imageEncoding(IMAGE_PNG)
            }
            MediaStudioOps.THUMBNAIL -> {
                reader.time("at")
                reader.imageEncoding(IMAGE_JPG)
            }
            MediaStudioOps.TO_GIF -> {
                toGif(reader)
                null
            }
            MediaStudioOps.AUDIO_TRIM -> {
                trim(reader, op)
                reader.audioOutput(op)
            }
            MediaStudioOps.AUDIO_CONCAT -> reader.audioOutput(op)
            MediaStudioOps.AUDIO_MIX -> mix(reader, inputCount)
            MediaStudioOps.AUDIO_VOLUME -> volume(reader)
            MediaStudioOps.AUDIO_CONVERT -> reader.audioOutput(op, formatRequired = true)
            MediaStudioOps.AUDIO_SPEED -> {
                reader.double("factor", MediaStudioLimits.MIN_SPEED_FACTOR, MediaStudioLimits.MAX_SPEED_FACTOR)
                    ?: throw invalid("options.factor is required")
                reader.bool("keepPitch")
                reader.audioOutput(op)
            }
            MediaStudioOps.COMPOSE -> {
                // The timeline first: its field paths are more specific than the two options. zh-CN: 先校验时间线: 其字段路径比两个选项更具体.
                timeline(timeline)
                reader.videoEncoding()
                null
            }
            MediaStudioOps.BURN_SUBTITLES -> {
                // The script passes one object after the subtitles; codec and bitRate travel in it. zh-CN: 脚本在字幕之后只传一个对象, codec 与 bitRate 也在其中.
                subtitles(reader, op, "subtitles", encoding = true)
                null
            }
            else -> throw IllegalArgumentException("not a checked operation: $op")
        }
        reader.finish()
        return format
    }

    /** The image format id of a `format` value or extension (`jpeg` is `jpg`). zh-CN: `format` 值或扩展名对应的图片格式 id (`jpeg` 即 `jpg`). */
    fun imageFormatOf(name: String): String? = when (name.lowercase()) {
        "png" -> IMAGE_PNG
        "jpg", "jpeg" -> IMAGE_JPG
        else -> null
    }

    /** Whether [text] is `#RGB`, `#RRGGBB`, `#AARRGGBB` or a color name, case-insensitive. zh-CN: [text] 是否为合法颜色串, 不区分大小写. */
    fun isColor(text: String): Boolean {
        val value = text.trim().lowercase()
        if (!value.startsWith("#")) return value in COLOR_NAMES
        val hex = value.substring(1)
        return hex.all { it in '0'..'9' || it in 'a'..'f' } && hex.length in setOf(3, 6, 8)
    }

    /** Frames of a GIF over [startMillis] - [endMillis] at [fps]. zh-CN: [fps] 下 [startMillis] - [endMillis] 内 GIF 的帧数. */
    fun gifFrameCount(startMillis: Double, endMillis: Double, fps: Int): Int {
        val frames = ceil((endMillis - startMillis) * fps / 1000.0 - GIF_EPSILON).toLong().coerceAtLeast(1)
        if (frames > MediaStudioLimits.MAX_GIF_FRAMES) {
            throw limit(
                "toGif would write $frames frames, at most ${MediaStudioLimits.MAX_GIF_FRAMES}; shorten options.start - options.end or lower options.fps",
            )
        }
        return frames.toInt()
    }

    private const val GIF_EPSILON = 1e-9

    private fun trim(reader: OptionReader, op: String = MediaStudioOps.TRIM) {
        val start = reader.long("start", 0, MAX_TIME_MILLIS)
        val end = reader.long("end", 1, MAX_TIME_MILLIS)
        val duration = reader.long("duration", 1, MAX_TIME_MILLIS)
        if (start == null && end == null && duration == null) {
            throw invalid("$op needs options.start, options.end or options.duration")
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

    // region Overlays (plugin `core/OverlayOptions.kt`, appendix B.1)

    private fun overlays(reader: OptionReader, key: String) {
        val items = reader.objects(key) ?: throw invalid("${reader.name(key)} is required")
        if (items.isEmpty() || items.size > MAX_OVERLAYS) {
            throw invalid("${reader.name(key)} must hold 1 to $MAX_OVERLAYS overlays, got ${items.size}")
        }
        items.forEach { item ->
            val type = item.choice("type", OVERLAY_TYPES) ?: throw invalid("${item.name("type")} is required")
            if (type == OVERLAY_TYPES[0]) textOverlay(item) else imageOverlay(item)
            item.finish()
        }
    }

    private fun textOverlay(reader: OptionReader) {
        val text = reader.string("text") ?: throw invalid("${reader.name("text")} is required")
        if (text.isEmpty() || text.length > MAX_OVERLAY_TEXT_CHARS) {
            throw invalid("${reader.name("text")} must have 1 to $MAX_OVERLAY_TEXT_CHARS characters, got ${text.length}")
        }
        reader.string("font")?.let { font ->
            if (font !in FONT_FAMILIES && !font.startsWith("/")) {
                throw invalid("${reader.name("font")} must be one of ${FONT_FAMILIES.joinToString()} or an absolute font file path, got $font")
            }
        }
        reader.double("fontSize", 0.0, MAX_FONT_SIZE, minExclusive = true)
        reader.color("stroke")
        reader.double("strokeWidth", 0.0, MAX_EFFECT_PIXELS)
        reader.color("shadow")
        reader.double("shadowRadius", 0.0, MAX_EFFECT_PIXELS)
        reader.double("shadowDx", -MAX_EFFECT_PIXELS, MAX_EFFECT_PIXELS)
        reader.double("shadowDy", -MAX_EFFECT_PIXELS, MAX_EFFECT_PIXELS)
        reader.bool("bold")
        reader.bool("italic")
        reader.color("color")
        reader.choice("align", TEXT_ALIGNS)
        placement(reader)
    }

    private fun imageOverlay(reader: OptionReader) {
        val src = reader.string("src") ?: throw invalid("${reader.name("src")} is required")
        if (!src.startsWith("/")) throw invalid("${reader.name("src")} must be an absolute path, got $src")
        val scale = reader.double("scale", 0.0, MAX_SCALE, minExclusive = true)
        val width = reader.length("width", positive = true)
        val height = reader.length("height", positive = true)
        if (scale != null && (width != null || height != null)) {
            throw invalid("${reader.name("scale")} and ${reader.name("width")} / ${reader.name("height")} are exclusive")
        }
        placement(reader)
    }

    private fun placement(reader: OptionReader) {
        val from = reader.long("from", 0, MAX_TIME_MILLIS) ?: 0L
        val to = reader.long("to", 1, MAX_TIME_MILLIS)
        if (to != null && to <= from) {
            throw invalid("${reader.name("to")} ($to) must be greater than ${reader.name("from")} ($from)")
        }
        reader.length("x", positive = false)
        reader.length("y", positive = false)
        reader.choice("anchor", ANCHORS)
        reader.double("alpha", 0.0, 1.0)
    }

    /** Pixels as a number, percent as `"NN%"`. zh-CN: 像素为数字, 百分比为 `"NN%"`. */
    private fun OptionReader.length(key: String, positive: Boolean): Double? {
        val raw = numberOrString(key) ?: return null
        val (value, percent) = when (raw) {
            is Double -> raw to false
            is String -> {
                val text = raw.trim()
                val number = text.removeSuffix("%").trim().toDoubleOrNull()
                if (!text.endsWith("%") || number == null || number.isNaN() || number.isInfinite()) {
                    throw invalid("${name(key)} must be a number of pixels or a percentage like \"50%\", got $raw")
                }
                number to true
            }
            else -> error("unreachable")
        }
        val limit = if (percent) MAX_OVERLAY_PERCENT else MAX_OVERLAY_PIXELS
        val below = if (positive) value <= 0.0 else value < -limit
        if (below || value > limit) {
            val unit = if (percent) "%" else " px"
            val lower = if (positive) "greater than 0" else "at least -${limit.roundToInt()}$unit"
            throw invalid("${name(key)} must be $lower and at most ${limit.roundToInt()}$unit, got ${if (raw is Double) format(raw) else raw}")
        }
        return value
    }

    private fun OptionReader.color(key: String) {
        when (val raw = numberOrString(key)) {
            null -> Unit
            is String -> if (!isColor(raw)) {
                throw invalid("${name(key)} must be #RGB, #RRGGBB, #AARRGGBB, a color name or an ARGB integer, got $raw")
            }
            is Double -> if (raw != Math.floor(raw) || raw < Int.MIN_VALUE.toDouble() || raw > 0xFFFF_FFFFL.toDouble()) {
                throw invalid("${name(key)} as a number must be an ARGB integer, got ${format(raw)}")
            }
        }
    }

    // endregion

    // region Subtitles (plugin `core/SubtitleOptions.kt`, P3.3)

    /**
     * `subtitles` (an absolute subtitle file path, [fileKey]) or `cues`, exactly one, then `style`; [encoding] also reads
     * `codec` / `bitRate` from the style (`burnSubtitles`).
     * zh-CN: `subtitles` (字幕文件绝对路径, [fileKey]) 或 `cues`, 二者恰好一个, 然后是 `style`; [encoding] 时另从样式读取 `codec` / `bitRate`
     * (`burnSubtitles`).
     */
    private fun subtitles(reader: OptionReader, owner: String, fileKey: String, encoding: Boolean) {
        val hasFile = reader.has(fileKey)
        val hasCues = reader.has("cues")
        if (hasFile && hasCues) throw invalid("${reader.name(fileKey)} and ${reader.name("cues")} are exclusive")
        when {
            hasFile -> {
                val path = reader.string(fileKey)!!
                if (!path.startsWith("/")) throw invalid("${reader.name(fileKey)} must be an absolute path, got $path")
            }
            hasCues -> cues(reader, "cues")
            else -> throw invalid("$owner needs ${reader.name(fileKey)} or ${reader.name("cues")}")
        }
        reader.child("style")?.let { style ->
            subtitleStyle(style)
            if (encoding) style.videoEncoding()
            style.finish()
        }
    }

    private fun cues(reader: OptionReader, key: String) {
        val items = reader.objects(key) ?: throw invalid("${reader.name(key)} is required")
        if (items.isEmpty()) throw invalid("${reader.name(key)} must hold at least 1 cue")
        if (items.size > MAX_SUBTITLE_CUES) throw limit("${reader.name(key)} holds ${items.size} cues, at most $MAX_SUBTITLE_CUES")
        items.forEach { item ->
            val start = item.long("start", 0, MAX_TIME_MILLIS) ?: throw invalid("${item.name("start")} is required")
            val end = item.long("end", 1, MAX_TIME_MILLIS) ?: throw invalid("${item.name("end")} is required")
            if (end <= start) throw invalid("${item.name("end")} ($end) must be greater than ${item.name("start")} ($start)")
            val text = item.string("text") ?: throw invalid("${item.name("text")} is required")
            if (text.isBlank() || text.length > MAX_SUBTITLE_TEXT_CHARS) {
                throw invalid("${item.name("text")} must have 1 to $MAX_SUBTITLE_TEXT_CHARS characters and not be blank, got ${text.length}")
            }
            item.finish()
        }
    }

    private fun subtitleStyle(reader: OptionReader) {
        reader.string("font")?.let { font ->
            if (font !in FONT_FAMILIES && !font.startsWith("/")) {
                throw invalid("${reader.name("font")} must be one of ${FONT_FAMILIES.joinToString()} or an absolute font file path, got $font")
            }
        }
        reader.double("fontSize", 0.0, MAX_FONT_SIZE, minExclusive = true)
        reader.bool("bold")
        reader.bool("italic")
        reader.color("color")
        reader.color("stroke")
        reader.double("strokeWidth", 0.0, MAX_EFFECT_PIXELS)
        reader.color("shadow")
        reader.double("shadowRadius", 0.0, MAX_EFFECT_PIXELS)
        reader.double("shadowDx", -MAX_EFFECT_PIXELS, MAX_EFFECT_PIXELS)
        reader.double("shadowDy", -MAX_EFFECT_PIXELS, MAX_EFFECT_PIXELS)
        reader.color("background")
        reader.choice("align", ANCHORS)
        reader.margin("marginV")
        reader.margin("marginH")
    }

    /** A margin: pixels 0 - 4096 or a percentage 0 - 50 %. zh-CN: 边距: 像素 0 - 4096 或百分比 0 - 50 %. */
    private fun OptionReader.margin(key: String) {
        when (val raw = numberOrString(key)) {
            null -> Unit
            is Double -> if (raw < 0.0 || raw > MAX_SUBTITLE_MARGIN_PIXELS) {
                throw invalid("${name(key)} must be at least 0 px and at most ${MAX_SUBTITLE_MARGIN_PIXELS.roundToInt()} px, got ${format(raw)}")
            }
            is String -> {
                val text = raw.trim()
                val number = text.removeSuffix("%").trim().toDoubleOrNull()
                if (!text.endsWith("%") || number == null || number.isNaN() || number.isInfinite()) {
                    throw invalid("${name(key)} must be a number of pixels or a percentage like \"5%\", got $raw")
                }
                if (number < 0.0 || number > MAX_SUBTITLE_MARGIN_PERCENT) {
                    throw invalid("${name(key)} must be at least 0% and at most ${MAX_SUBTITLE_MARGIN_PERCENT.roundToInt()}%, got $raw")
                }
            }
        }
    }

    // endregion

    // region Compose timeline (plugin `core/Timeline.kt`, appendix B.4)

    /**
     * The media files the clips of a checked [timeline] read, in first use order (the plugin's `TimelineSpec.sources`):
     * the inputs of `compose`.
     * zh-CN: 经校验的 [timeline] 中片段读取的媒体文件, 按首次使用的顺序 (插件的 `TimelineSpec.sources`): 即 `compose` 的输入.
     */
    fun timelineSources(timeline: Map<String, Any?>): List<String> =
        listOf("video", "audio").flatMap { kind ->
            (timeline[kind] as? List<*>).orEmpty().flatMap { track ->
                ((track as? Map<*, *>)?.get("clips") as? List<*>).orEmpty().mapNotNull { clip -> (clip as? Map<*, *>)?.get("src") as? String }
            }
        }.distinct()

    private fun timeline(timeline: Map<String, Any?>?) {
        if (timeline == null) throw invalid("timeline is required")
        val reader = OptionReader(timeline, "timeline.")
        reader.dimension("width")
        reader.dimension("height")
        reader.int("frameRate", 1, MAX_TIMELINE_FRAME_RATE)
        reader.color("background")
        reader.child("subtitles")?.let { subtitles ->
            subtitles(subtitles, subtitles.name("").removeSuffix("."), "src", encoding = false)
            subtitles.finish()
        }
        val videoClips = reader.objects("video")?.let { tracks ->
            if (tracks.size > MAX_VIDEO_TRACKS) throw limit("${reader.name("video")} holds ${tracks.size} tracks, at most $MAX_VIDEO_TRACKS")
            tracks.map { track -> track.clips { clip -> videoClip(clip) }.also { track.finish() } }
        }.orEmpty()
        val audioClips = reader.objects("audio")?.let { tracks ->
            if (tracks.size > MAX_AUDIO_TRACKS) throw limit("${reader.name("audio")} holds ${tracks.size} tracks, at most $MAX_AUDIO_TRACKS")
            tracks.map { track -> track.clips { clip -> audioClip(clip) }.also { track.finish() } }
        }.orEmpty()
        // An empty array is no overlays (the Studio editor may save one). zh-CN: 空数组表示没有叠加 (Studio 编辑器可能保存空数组).
        if ((timeline["overlays"] as? List<*>)?.isEmpty() != false) reader.objects("overlays") else overlays(reader, "overlays")
        reader.finish()
        if (videoClips.all { it == 0 }) throw invalid("${reader.name("video")} must hold at least one clip")
        val clips = videoClips.sum() + audioClips.sum()
        if (clips > MediaStudioLimits.MAX_INPUTS) throw limit("the timeline holds $clips clips, at most ${MediaStudioLimits.MAX_INPUTS}")
    }

    /** Checks the `clips` of one track; returns their count. zh-CN: 校验一条轨道的 `clips`, 返回片段数. */
    private fun OptionReader.clips(check: (OptionReader) -> Unit): Int {
        val clips = objects("clips") ?: throw invalid("${name("clips")} is required")
        clips.forEach { clip ->
            check(clip)
            clip.finish()
        }
        return clips.size
    }

    private fun videoClip(reader: OptionReader) {
        clipSource(reader)
        clipRange(reader)
        reader.child("transform")?.let { transform ->
            clipTransform(transform)
            transform.finish()
        }
        reader.child("transition")?.let { transition ->
            transition(transition)
            transition.finish()
        }
        reader.long("at", 0, MAX_TIME_MILLIS)
        reader.double("speed", MediaStudioLimits.MIN_SPEED_FACTOR, MediaStudioLimits.MAX_SPEED_FACTOR)
        reader.double("volume", 0.0, MAX_GAIN)
    }

    private fun audioClip(reader: OptionReader) {
        clipSource(reader)
        clipRange(reader)
        reader.long("at", 0, MAX_TIME_MILLIS)
        reader.double("volume", 0.0, MAX_GAIN)
        reader.long("fadeIn", 0, MAX_TIME_MILLIS)
        reader.long("fadeOut", 0, MAX_TIME_MILLIS)
    }

    private fun clipSource(reader: OptionReader) {
        val src = reader.string("src") ?: throw invalid("${reader.name("src")} is required")
        if (!src.startsWith("/")) throw invalid("${reader.name("src")} must be an absolute path, got $src")
    }

    private fun clipRange(reader: OptionReader) {
        val start = reader.long("start", 0, MAX_TIME_MILLIS) ?: 0L
        val end = reader.long("end", 1, MAX_TIME_MILLIS)
        if (end != null && end <= start) {
            throw invalid("${reader.name("end")} ($end) must be greater than ${reader.name("start")} ($start)")
        }
    }

    private fun clipTransform(reader: OptionReader) {
        reader.double("scale", 0.0, MAX_SCALE, minExclusive = true)
        reader.long("rotate", -MAX_TIME_MILLIS, MAX_TIME_MILLIS)?.let { degrees ->
            if (degrees % 90L != 0L) throw invalid("${reader.name("rotate")} must be a multiple of 90, got $degrees")
        }
        reader.child("crop")?.let { crop ->
            crop.int("x", 0, Int.MAX_VALUE)
            crop.int("y", 0, Int.MAX_VALUE)
            crop.int("width", MIN_DIMENSION, Int.MAX_VALUE) ?: throw invalid("${crop.name("width")} is required")
            crop.int("height", MIN_DIMENSION, Int.MAX_VALUE) ?: throw invalid("${crop.name("height")} is required")
            crop.finish()
        }
        reader.choice("flip", FLIPS)
        reader.choice("fit", FITS)
    }

    private fun transition(reader: OptionReader) {
        val type = reader.choice("type", TRANSITIONS) ?: throw invalid("${reader.name("type")} is required")
        reader.long("duration", MediaStudioLimits.MIN_TRANSITION_MILLIS, MediaStudioLimits.MAX_TRANSITION_MILLIS)
        val direction = reader.choice("direction", TRANSITION_DIRECTIONS)
        if (direction != null && type !in DIRECTIONAL_TRANSITIONS) {
            throw invalid("${reader.name("direction")} applies to slide and wipe only")
        }
    }

    // endregion

    // region Frames and GIF (plugin `core/OperationOptions.kt` / `core/FrameTimes.kt`, appendix B.2)

    private fun frames(reader: OptionReader): String {
        val at = reader.time("at")
        val times = reader.numbers("times")
        val every = reader.double("every", 1.0, MAX_TIME_MILLIS.toDouble())
        val count = reader.int("count", 1, Int.MAX_VALUE)
        val start = reader.time("start")
        val end = reader.double("end", 0.0, MAX_TIME_MILLIS.toDouble(), minExclusive = true)
        val points = if (at != null) "at" else if (times != null) "times" else null
        if (at != null && times != null) throw invalid("options.at and options.times are exclusive")
        if (points != null && (every != null || count != null)) {
            throw invalid("options.$points and options.every / options.count are exclusive")
        }
        if (points != null && (start != null || end != null)) {
            throw invalid("options.start and options.end apply to options.every and options.count only")
        }
        if (points == null && every == null && count == null) {
            throw invalid("frames needs options.at, times, every or count")
        }
        val startMillis = start ?: 0.0
        if (end != null && end <= startMillis) {
            throw invalid("options.end (${reader.format(end)}) must be greater than options.start (${reader.format(startMillis)})")
        }
        if (count != null && count > MAX_FRAMES) throw limit("options.count is $count, at most $MAX_FRAMES frames")
        if (times != null) {
            if (times.isEmpty()) throw invalid("options.times must hold at least 1 time")
            if (times.size > MAX_FRAMES) throw limit("options.times holds ${times.size} times, at most $MAX_FRAMES")
            times.forEachIndexed { index, time ->
                if (time < 0 || time > MAX_TIME_MILLIS) {
                    throw invalid("options.times[$index] must be at least 0 and at most $MAX_TIME_MILLIS, got ${reader.format(time)}")
                }
            }
        }
        return reader.imageEncoding(IMAGE_PNG)
    }

    private fun toGif(reader: OptionReader) {
        val start = reader.time("start") ?: 0.0
        val end = reader.double("end", 0.0, MAX_TIME_MILLIS.toDouble(), minExclusive = true)
        if (end != null && end <= start) {
            throw invalid("options.end (${reader.format(end)}) must be greater than options.start (${reader.format(start)})")
        }
        val fps = reader.int("fps", 1, MAX_GIF_FPS) ?: MediaStudioLimits.DEFAULT_GIF_FPS
        reader.int("width", MIN_DIMENSION, MAX_DIMENSION)
        reader.boolOrInt("loop", 0, MAX_GIF_LOOP)
        reader.bool("dither")
        // A known range is checked before any decoding. zh-CN: 已知范围时在解码前检查.
        if (end != null) gifFrameCount(start, end, fps)
    }

    /** `format`, `quality` (jpg only) and `width` of still images; returns the image format id. zh-CN: 静态图片的 `format`, `quality` (仅 jpg) 与 `width`; 返回图片格式 id. */
    private fun OptionReader.imageEncoding(defaultFormat: String): String {
        val format = choice("format", IMAGE_FORMATS)?.let { imageFormatOf(it) } ?: defaultFormat
        val quality = int("quality", MIN_IMAGE_QUALITY, MAX_IMAGE_QUALITY)
        if (quality != null && format != IMAGE_JPG) throw invalid("options.quality applies to jpg only")
        int("width", MIN_DIMENSION, MAX_DIMENSION)
        return format
    }

    /** A time in milliseconds, fractions allowed, 0 to 2^53. zh-CN: 毫秒时间, 可带小数, 0 至 2^53. */
    private fun OptionReader.time(key: String): Double? = double(key, 0.0, MAX_TIME_MILLIS.toDouble())

    // endregion

    // region Audio (plugin `core/OperationOptions.kt`, appendix B.3)

    /**
     * `tracks` (one object per input, `volume` and `at`), left out when no input has settings.
     * zh-CN: `tracks` (每个输入一个对象, 含 `volume` 与 `at`), 所有输入都没有设置时省略.
     */
    private fun mix(reader: OptionReader, inputCount: Int): String {
        reader.objects("tracks")?.let { entries ->
            if (entries.size != inputCount) {
                throw invalid("options.tracks has ${entries.size} entries for $inputCount inputs")
            }
            entries.forEach { track ->
                track.double("volume", 0.0, MAX_GAIN)
                track.long("at", 0, MAX_TIME_MILLIS)
                track.finish()
            }
        }
        return reader.audioOutput(MediaStudioOps.AUDIO_MIX)
    }

    /**
     * `gain` (linear) or `normalize` (`true` or a target peak in dBFS), `fadeIn` / `fadeOut` in milliseconds (0 means
     * none); at least one of them.
     * zh-CN: `gain` (线性倍数) 或 `normalize` (`true` 或目标峰值 dBFS), `fadeIn` / `fadeOut` 以毫秒计 (0 表示不淡); 至少给出一项.
     */
    private fun volume(reader: OptionReader): String {
        val gain = reader.double("gain", 0.0, MAX_GAIN)
        val normalize = when (val value = reader.boolOrDouble("normalize", MIN_NORMALIZE_DBFS, 0.0)) {
            true, is Double -> value
            else -> null
        }
        if (gain != null && normalize != null) throw invalid("options.gain and options.normalize are exclusive")
        val fadeIn = reader.long("fadeIn", 0, MAX_TIME_MILLIS)?.takeIf { it > 0 }
        val fadeOut = reader.long("fadeOut", 0, MAX_TIME_MILLIS)?.takeIf { it > 0 }
        if (gain == null && normalize == null && fadeIn == null && fadeOut == null) {
            throw invalid("audioVolume needs options.gain, normalize, fadeIn or fadeOut")
        }
        return reader.audioOutput(MediaStudioOps.AUDIO_VOLUME)
    }

    /**
     * The output keys every audio operation shares: `format` (filled from the output extension by [MediaStudioRequests],
     * M4A by default), `bitRate` (not for the lossless WAV and FLAC), `sampleRate` (the Opus rates for OGG) and
     * `channels`; returns the container.
     * zh-CN: 各音频操作共用的输出键: `format` (由 [MediaStudioRequests] 按输出扩展名补上, 默认 M4A), `bitRate` (无损的 WAV 与 FLAC 不适用),
     * `sampleRate` (OGG 只接受 Opus 采样率) 与 `channels`; 返回容器.
     */
    private fun OptionReader.audioOutput(op: String, formatRequired: Boolean = false): String {
        val chosen = choice("format", AUDIO_FORMATS)
        if (chosen == null && formatRequired) {
            throw invalid("$op needs options.format or an output ending with ${AUDIO_FORMATS.joinToString { ".$it" }}")
        }
        val format = chosen ?: DEFAULT_AUDIO_FORMAT
        val rates = if (format == "ogg") OPUS_SAMPLE_RATES else SAMPLE_RATES
        val bitRate = audioEncoding(rates)
        if (bitRate != null && (format == "wav" || format == "flac")) {
            throw invalid("options.bitRate does not apply to lossless $format")
        }
        return format
    }

    // endregion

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

    internal fun limit(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, detail)

    /**
     * Reads one options object and remembers which keys it read, so [finish] rejects the unknown ones; a null value is
     * absent for known and unknown keys alike.
     * zh-CN: 读取一个选项对象并记住读过的键, [finish] 据此拒绝未知键; 值为 null 视为未提供, 已知键与未知键都一样.
     */
    class OptionReader(private val values: Map<String, Any?>, private val prefix: String) {

        private val read = mutableSetOf<String>()

        fun name(key: String) = prefix + key

        /** True when [key] holds a value (null counts as absent); does not mark it read. zh-CN: [key] 有值时为 true (null 视为未提供); 不标记为已读. */
        fun has(key: String): Boolean = values[key] != null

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

        /** A boolean, or an integer in [min, max]. zh-CN: 布尔值, 或 [min, max] 内的整数. */
        fun boolOrInt(key: String, min: Int, max: Int): Any? = when (values[key]) {
            null, is Boolean -> bool(key)
            is Number -> int(key, min, max)
            else -> {
                read += key
                throw invalid("${name(key)} must be a boolean or an integer")
            }
        }

        /** A boolean, or a number in [min, max]. zh-CN: 布尔值, 或 [min, max] 内的数字. */
        fun boolOrDouble(key: String, min: Double, max: Double): Any? = when (values[key]) {
            null, is Boolean -> bool(key)
            is Number -> double(key, min, max)
            else -> {
                read += key
                throw invalid("${name(key)} must be a boolean or a number")
            }
        }

        fun child(key: String): OptionReader? = when (val value = raw(key)) {
            null -> null
            is Map<*, *> -> OptionReader(value.entries.associate { (k, v) -> k.toString() to v }, "${name(key)}.")
            else -> throw invalid("${name(key)} must be an object")
        }

        fun string(key: String): String? = when (val value = raw(key)) {
            null -> null
            is String -> value
            else -> throw invalid("${name(key)} must be a string")
        }

        /** A finite number as Double or a string, for options that take both. zh-CN: 有限数字 (Double) 或字符串, 用于两者皆可的选项. */
        fun numberOrString(key: String): Any? = when (val value = values[key]) {
            is String -> value.also { read += key }
            else -> number(key)
        }

        /**
         * An array of objects, one reader per element (`<key>[i].`); the caller finishes each.
         * zh-CN: 对象数组, 每个元素一个读取器 (`<key>[i].`); 由调用方逐个 finish.
         */
        fun objects(key: String): List<OptionReader>? = when (val value = raw(key)) {
            null -> null
            is List<*> -> value.mapIndexed { index, element ->
                val map = element as? Map<*, *> ?: throw invalid("${name(key)}[$index] must be an object")
                OptionReader(map.entries.associate { (k, v) -> k.toString() to v }, "${name(key)}[$index].")
            }
            else -> throw invalid("${name(key)} must be an array of objects")
        }

        /**
         * An array of finite numbers: a list, or the primitive arrays [MediaStudioValues] makes of a number array
         * (`LongArray` when every element is integral, `DoubleArray` otherwise; 3-Slate Studio Q53 (a), shared by Rhino,
         * Node and Bun).
         * zh-CN: 有限数字数组: list, 或 [MediaStudioValues] 由数字数组规整出的原始数组 (全为整数时为 `LongArray`, 否则为
         * `DoubleArray`; 3-Slate Studio Q53 (a), Rhino, Node 与 Bun 共用).
         */
        fun numbers(key: String): List<Double>? {
            val elements: List<Any?> = when (val value = raw(key)) {
                null -> return null
                is List<*> -> value
                is Array<*> -> value.asList()
                is LongArray -> value.asList()
                is DoubleArray -> value.asList()
                is IntArray -> value.asList()
                is FloatArray -> value.asList()
                is BooleanArray -> value.asList()
                else -> throw invalid("${name(key)} must be an array of numbers")
            }
            return elements.mapIndexed { index, element ->
                val number = (element as? Number)?.toDouble()
                if (number == null || number.isNaN() || number.isInfinite()) throw invalid("${name(key)}[$index] must be a finite number")
                number
            }
        }

        fun finish() {
            val unknown = values.filter { (key, value) -> key !in read && value != null }.keys.sorted()
            if (unknown.isNotEmpty()) {
                throw invalid("unknown option ${unknown.joinToString { name(it) }}")
            }
        }

        fun number(key: String): Double? = when (val value = raw(key)) {
            null -> null
            is Number -> value.toDouble().also {
                if (it.isNaN() || it.isInfinite()) throw invalid("${name(key)} must be a finite number")
            }
            else -> throw invalid("${name(key)} must be a number")
        }

        /** Integral values up to 2^53 without a fraction, for messages. zh-CN: 不超过 2^53 的整数值不带小数部分, 用于消息. */
        fun format(value: Double): String =
            if (value == Math.floor(value) && Math.abs(value) <= MAX_EXACT_INTEGER) value.toLong().toString() else value.toString()

        private companion object {
            /** 2^53, the largest integer a double holds exactly. zh-CN: 2^53, double 能精确表示的最大整数. */
            const val MAX_EXACT_INTEGER = 9_007_199_254_740_992.0
        }
    }
}
