package org.autojs.autojs.core.record

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * A video size in pixels. zh-CN: 以像素计的视频尺寸.
 */
data class VideoSize(val width: Int, val height: Int) {
    val area: Long get() = width.toLong() * height
    override fun toString() = "${width}x$height"
}

/**
 * What one video encoder accepts: the alignment and ranges of the width and height, and [supports], the encoder's own
 * answer for a size at the requested frame rate (alignment, ranges, macroblock and level limits). [supports] is the
 * authority: Android accepts a size whose rotation fits the ranges (on the Redmi 22120RN86C c2.mtk.avc.encoder reports
 * heights up to 1440 and still accepts 720x1648). [VideoEncoderCatalog] reads these from MediaCodecList; the JVM tests
 * build them directly.
 *
 * zh-CN: 一个视频编码器接受的范围: 宽高的对齐与范围, 以及 [supports], 即编码器自己对某尺寸在所请求帧率下是否可用的回答 (对齐, 范围,
 * 宏块与 level 限制). 以 [supports] 为准: Android 接受旋转后落在范围内的尺寸 (Redmi 22120RN86C 上 c2.mtk.avc.encoder 报告高度上限
 * 1440, 仍接受 720x1648). [VideoEncoderCatalog] 从 MediaCodecList 读取; JVM 测试直接构造.
 */
class VideoEncoderLimits(
    val name: String,
    val widthAlignment: Int,
    val heightAlignment: Int,
    val widths: IntRange,
    val heights: IntRange,
    val supports: (width: Int, height: Int) -> Boolean,
) {
    override fun toString() = "$name: widths ${widths.first} - ${widths.last} in steps of $widthAlignment, heights ${heights.first} - ${heights.last} in steps of $heightAlignment"
}

/**
 * Encoders available for a recording, looked up for its frame rate and bit rate. zh-CN: 按录制的帧率与码率查到的可用编码器.
 */
fun interface VideoEncoderSource {
    fun encoders(mime: String, frameRate: Int, bitRate: Int): List<VideoEncoderLimits>
}

/**
 * The size rule of screen recordings (3-Slate Studio Q33 (A)): the default size follows what the encoder accepts, and an
 * explicit size an encoder rejects names the size the same rule suggests. Pure Kotlin; the plugin's copy of the kernel
 * (3-Slate Studio roadmap D41) copies it unchanged.
 *
 * [fit] for one encoder, with screen size W x H, alignments a_w / a_h (each raised to a multiple of 2) and upper bounds
 * maxW / maxH:
 * 1. The aligned screen size (W and H each rounded down to its alignment) when the encoder supports it.
 * 2. Otherwise s = min(1, max(min(maxW / W, maxH / H), min(maxH / W, maxW / H))): the bounds in either orientation,
 *    shrinking only when both are exceeded and keeping the aspect ratio; first candidate floor(W * s) x floor(H * s),
 *    each rounded down to its alignment.
 * 3. While the encoder rejects the candidate (macroblock or level limits), the width drops by a_w and the height becomes
 *    floor(H * w / W) rounded down to a_h, at most [MAX_SHRINK_STEPS] times or until a side drops below the smaller lower
 *    bound.
 *
 * Over several encoders the largest area wins (the first one on a tie). Without any encoder (JVM, or no encoder of the
 * type accepts the frame rate and bit rate) the default falls back to even numbers and the encoder lookup in
 * [ScreenRecorder.start] reports the failure.
 *
 * zh-CN: 录屏尺寸规则 (3-Slate Studio Q33 (A)): 默认尺寸按编码器能力取, 显式尺寸不被任何编码器接受时, 消息给出同一规则算出的建议值.
 * 纯 Kotlin; 插件的内核副本 (3-Slate Studio 路线图 D41) 原样照抄.
 *
 * 单个编码器的 [fit], 屏幕尺寸 W x H, 对齐 a_w / a_h (各自提升为 2 的倍数), 上限 maxW / maxH:
 * 1. 编码器接受对齐后的屏幕尺寸 (宽高各自向下取到对齐倍数) 时直接用它.
 * 2. 否则 s = min(1, max(min(maxW / W, maxH / H), min(maxH / W, maxW / H))): 取两个方向的上限中较宽松者, 两个方向都超出时才缩小,
 *    保持宽高比; 首个候选 floor(W * s) x floor(H * s), 各自向下取到对齐倍数.
 * 3. 编码器不接受候选 (宏块或 level 限制) 时, 宽度减 a_w, 高度取 floor(H * w / W) 并向下取到 a_h, 最多 [MAX_SHRINK_STEPS] 次,
 *    或某边低于较小的下限为止.
 *
 * 多个编码器时取面积最大的结果 (相同时取靠前的). 没有编码器 (JVM, 或没有该类型的编码器接受该帧率与码率) 时默认值退回偶数,
 * 由 [ScreenRecorder.start] 的编码器查找报告失败.
 */
object RecordingVideoSizes {

    const val MAX_SHRINK_STEPS = 512

    /** MediaFormat.MIMETYPE_VIDEO_AVC / MIMETYPE_VIDEO_HEVC. zh-CN: 同 MediaFormat.MIMETYPE_VIDEO_AVC / MIMETYPE_VIDEO_HEVC. */
    const val MIME_AVC = "video/avc"
    const val MIME_HEVC = "video/hevc"

    /** The type label of messages. zh-CN: 消息里的类型名. */
    fun label(mime: String): String = when (mime) {
        MIME_AVC -> "H.264"
        MIME_HEVC -> "H.265"
        else -> mime
    }

    /** The largest size of [encoder] with the aspect ratio of [width] x [height], not larger; null when none. zh-CN: [encoder] 可用的, 与 [width] x [height] 宽高比相同且不更大的最大尺寸; 没有时为 null. */
    fun fit(width: Int, height: Int, encoder: VideoEncoderLimits): VideoSize? {
        if (width <= 0 || height <= 0) return null
        val alignW = evenAlignment(encoder.widthAlignment)
        val alignH = evenAlignment(encoder.heightAlignment)
        val lower = min(encoder.widths.first, encoder.heights.first).coerceAtLeast(1)
        val fullW = alignDown(width, alignW)
        val fullH = alignDown(height, alignH)
        if (fullW >= lower && fullH >= lower && encoder.supports(fullW, fullH)) return VideoSize(fullW, fullH)
        val maxW = encoder.widths.last.toDouble()
        val maxH = encoder.heights.last.toDouble()
        val scale = min(1.0, max(min(maxW / width, maxH / height), min(maxH / width, maxW / height)))
        var w = alignDown(floor(width * scale + 1e-9).toInt(), alignW)
        var h = alignDown(floor(height * scale + 1e-9).toInt(), alignH)
        repeat(MAX_SHRINK_STEPS) {
            if (w < lower || h < lower) return null
            if (encoder.supports(w, h)) return VideoSize(w, h)
            w -= alignW
            h = alignDown((height.toLong() * w / width).toInt(), alignH)
        }
        return null
    }

    /** [fit] over [encoders]: the largest area, the first on a tie. zh-CN: 在 [encoders] 上取 [fit]: 面积最大者, 相同时取靠前的. */
    fun fit(width: Int, height: Int, encoders: List<VideoEncoderLimits>): VideoSize? {
        var best: VideoSize? = null
        for (encoder in encoders) {
            val size = fit(width, height, encoder) ?: continue
            if (best == null || size.area > best.area) best = size
        }
        return best
    }

    /** The default size of a capture of [width] x [height]. zh-CN: 截图尺寸 [width] x [height] 对应的默认录制尺寸. */
    fun defaultSize(width: Int, height: Int, encoders: List<VideoEncoderLimits>): VideoSize =
        fit(width, height, encoders) ?: VideoSize(even(width), even(height))

    /** Whether one of [encoders] accepts [width] x [height]. zh-CN: [encoders] 中是否有编码器接受 [width] x [height]. */
    fun isSupported(width: Int, height: Int, encoders: List<VideoEncoderLimits>): Boolean = encoders.any { it.supports(width, height) }

    /**
     * The message of a size no encoder accepts, for example
     * `No H.264 encoder supports 721x1280 at 30 fps and 8000000 bit/s; nearest supported size: 720x1264 (c2.mtk.avc.encoder: widths 128 - 2048 in steps of 16, heights 128 - 2048 in steps of 16).`
     * zh-CN: 没有编码器接受的尺寸对应的消息, 示例见上.
     */
    fun unsupportedMessage(mime: String, width: Int, height: Int, frameRate: Int, bitRate: Int, encoders: List<VideoEncoderLimits>): String {
        val head = "No ${label(mime)} encoder supports ${width}x$height at $frameRate fps and $bitRate bit/s"
        if (encoders.isEmpty()) return "$head; no ${label(mime)} encoder accepts this frame rate and bit rate."
        var best: Pair<VideoSize, VideoEncoderLimits>? = null
        for (encoder in encoders) {
            val size = fit(width, height, encoder) ?: continue
            if (best == null || size.area > best.first.area) best = size to encoder
        }
        val found = best ?: return "$head; supported: ${encoders.joinToString("; ")}."
        return "$head; nearest supported size: ${found.first} (${found.second})."
    }

    internal fun evenAlignment(alignment: Int): Int {
        val a = alignment.coerceAtLeast(1)
        return if (a % 2 == 0) a else a * 2
    }

    internal fun alignDown(value: Int, alignment: Int): Int = value - Math.floorMod(value, alignment)

    private fun even(value: Int): Int = (value - value % 2).coerceAtLeast(RecordingOptions.DIMENSIONS.first)
}

/**
 * [VideoEncoderSource] of the device: the encoders of the type in MediaCodecList (REGULAR_CODECS, list order) whose bit rate
 * range contains the bit rate and that reach the frame rate at some size.
 *
 * zh-CN: 设备的 [VideoEncoderSource]: MediaCodecList (REGULAR_CODECS, 按列表顺序) 中该类型的编码器, 码率范围包含所给码率,
 * 且在某个尺寸下能达到所给帧率.
 */
object VideoEncoderCatalog : VideoEncoderSource {

    override fun encoders(mime: String, frameRate: Int, bitRate: Int): List<VideoEncoderLimits> {
        val infos = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrNull() ?: return emptyList()
        return infos.mapNotNull { info -> limitsOf(info, mime, frameRate, bitRate) }
    }

    private fun limitsOf(info: MediaCodecInfo, mime: String, frameRate: Int, bitRate: Int): VideoEncoderLimits? {
        if (!info.isEncoder || info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) return null
        val video = runCatching { info.getCapabilitiesForType(mime).videoCapabilities }.getOrNull() ?: return null
        if (!video.bitrateRange.contains(bitRate)) return null
        if (!video.supportedFrameRates.contains(frameRate)) return null
        return VideoEncoderLimits(
            name = info.name,
            widthAlignment = video.widthAlignment,
            heightAlignment = video.heightAlignment,
            widths = video.supportedWidths.lower..video.supportedWidths.upper,
            heights = video.supportedHeights.lower..video.supportedHeights.upper,
            supports = { w, h -> runCatching { video.areSizeAndRateSupported(w, h, frameRate.toDouble()) }.getOrDefault(false) },
        )
    }
}
