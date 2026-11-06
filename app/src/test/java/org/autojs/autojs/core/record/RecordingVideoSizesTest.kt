package org.autojs.autojs.core.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The size rule of screen recordings (3-Slate Studio Q33 (A)): defaults fitted to the encoders, shrinking past the upper
 * bounds and the macroblock limits, and the message of an explicit size no encoder accepts.
 *
 * zh-CN: 录屏尺寸规则 (3-Slate Studio Q33 (A)): 按编码器取默认尺寸, 超过上限与宏块限制时缩小, 以及显式尺寸不被接受时的消息.
 */
class RecordingVideoSizesTest {

    private fun encoder(
        name: String = "c2.test.avc.encoder",
        alignment: Int = 16,
        widths: IntRange = 128..4096,
        heights: IntRange = 128..4096,
        maxBlocks: Long = Long.MAX_VALUE,
        rotates: Boolean = true,
    ) = VideoEncoderLimits(name, alignment, alignment, widths, heights) { w, h ->
        // Like VideoCapabilities.areSizeAndRateSupported: alignment, the ranges (or their rotation) and the macroblocks.
        // zh-CN: 同 VideoCapabilities.areSizeAndRateSupported: 对齐, 范围 (或其旋转) 与宏块数.
        w % alignment == 0 && h % alignment == 0 &&
            ((w in widths && h in heights) || (rotates && h in widths && w in heights)) &&
            ((w + 15) / 16).toLong() * ((h + 15) / 16) <= maxBlocks
    }

    @Test
    fun alignedTo16The720x1650ScreenBecomes720x1648() {
        assertEquals(VideoSize(720, 1648), RecordingVideoSizes.fit(720, 1650, encoder()))
        assertEquals(VideoSize(720, 1648), RecordingVideoSizes.defaultSize(720, 1650, listOf(encoder())))
    }

    @Test
    fun redmi22120RN86CPicksTheHardwareEncoder() {
        // c2.mtk.avc.encoder (16 x 16) and c2.android.avc.encoder (2 x 2, at most 1620 macroblocks) as on the Redmi 22120RN86C.
        // zh-CN: 同 Redmi 22120RN86C 上的 c2.mtk.avc.encoder (16 x 16) 与 c2.android.avc.encoder (2 x 2, 最多 1620 个宏块).
        // Values read on the device (Android 13): the hardware encoder reports heights up to 1440 and accepts 720x1648 rotated.
        // zh-CN: 设备上读出的值 (Android 13): 硬件编码器报告高度上限 1440, 按旋转接受 720x1648.
        val software = encoder("c2.android.avc.encoder", alignment = 2, widths = 16..1808, heights = 16..1808, maxBlocks = 1620)
        val hardware = encoder("c2.mtk.avc.encoder", widths = 128..2560, heights = 128..1440)
        assertEquals(VideoSize(720, 1648), RecordingVideoSizes.defaultSize(720, 1650, listOf(software, hardware)))
        // Alone, the software encoder shrinks to its macroblock limit. zh-CN: 只有软件编码器时缩小到其宏块上限.
        val small = checkNotNull(RecordingVideoSizes.fit(720, 1650, software))
        assertTrue(small.width % 2 == 0 && small.height % 2 == 0)
        assertTrue(((small.width + 15) / 16) * ((small.height + 15) / 16) <= 1620)
    }

    @Test
    fun oddAlignmentsAreRaisedToEvenNumbers() {
        assertEquals(VideoSize(1080, 2400), RecordingVideoSizes.fit(1081, 2401, encoder(alignment = 1)))
        assertEquals(2, RecordingVideoSizes.evenAlignment(1))
        assertEquals(6, RecordingVideoSizes.evenAlignment(3))
        assertEquals(16, RecordingVideoSizes.evenAlignment(16))
    }

    @Test
    fun beyondTheUpperBoundsTheSizeShrinksWithTheAspectRatio() {
        assertEquals(VideoSize(1072, 1920), RecordingVideoSizes.fit(2160, 3840, encoder(widths = 128..1920, heights = 128..1920)))
        assertEquals(VideoSize(1080, 1920), RecordingVideoSizes.fit(2160, 3840, encoder(alignment = 8, widths = 128..1920, heights = 128..1920)))
        assertEquals(VideoSize(864, 1920), RecordingVideoSizes.fit(1440, 3200, encoder(widths = 128..1920, heights = 128..1920)))
        // Landscape bounds on a portrait screen: rotated they fit at 0.6, without rotation the width steps down to 496.
        // zh-CN: 竖屏遇到横向上限: 旋转后按 0.6 放得下, 不旋转时宽度逐步降到 496.
        assertEquals(VideoSize(864, 1920), RecordingVideoSizes.fit(1440, 3200, encoder(widths = 128..1920, heights = 128..1088)))
        assertEquals(VideoSize(496, 1088), RecordingVideoSizes.fit(1440, 3200, encoder(widths = 128..1920, heights = 128..1088, rotates = false)))
    }

    @Test
    fun macroblockLimitsShrinkStepByStep() {
        // 1280 x 720 = 3600 macroblocks. zh-CN: 1280 x 720 = 3600 个宏块.
        val limited = encoder(maxBlocks = 3600)
        assertEquals(VideoSize(640, 1408), RecordingVideoSizes.fit(1080, 2400, limited))
        assertFalse(limited.supports(656, 1456))
    }

    @Test
    fun theLargestAreaWinsAndTheFirstOnATie() {
        val big = encoder("big")
        val small = encoder("small", widths = 128..1280, heights = 128..1280)
        assertEquals(VideoSize(1072, 2400), RecordingVideoSizes.fit(1080, 2400, listOf(small, big)))
        assertEquals(VideoSize(576, 1280), RecordingVideoSizes.fit(1080, 2400, listOf(small)))
    }

    @Test
    fun withoutEncodersTheDefaultFallsBackToEvenNumbers() {
        assertEquals(VideoSize(1080, 2400), RecordingVideoSizes.defaultSize(1081, 2401, emptyList()))
        assertNull(RecordingVideoSizes.fit(100, 100, encoder()))
        assertEquals(VideoSize(100, 100), RecordingVideoSizes.defaultSize(100, 100, listOf(encoder())))
    }

    @Test
    fun explicitUnsupportedSizesNameTheNearestSupportedSize() {
        val encoders = listOf(encoder(widths = 128..1920, heights = 128..1920))
        assertFalse(RecordingVideoSizes.isSupported(721, 1280, encoders))
        assertTrue(RecordingVideoSizes.isSupported(720, 1280, encoders))
        assertEquals(
            "No H.264 encoder supports 721x1280 at 30 fps and 8000000 bit/s; nearest supported size: 720x1280 " +
                "(c2.test.avc.encoder: widths 128 - 1920 in steps of 16, heights 128 - 1920 in steps of 16).",
            RecordingVideoSizes.unsupportedMessage(RecordingVideoSizes.MIME_AVC, 721, 1280, 30, 8_000_000, encoders),
        )
        assertEquals(
            "No H.265 encoder supports 720x1650 at 60 fps and 8000000 bit/s; nearest supported size: 720x1648 " +
                "(c2.test.avc.encoder: widths 128 - 1920 in steps of 16, heights 128 - 1920 in steps of 16).",
            RecordingVideoSizes.unsupportedMessage(RecordingVideoSizes.MIME_HEVC, 720, 1650, 60, 8_000_000, encoders),
        )
        assertEquals(
            "No H.264 encoder supports 720x1650 at 30 fps and 8000000 bit/s; no H.264 encoder accepts this frame rate and bit rate.",
            RecordingVideoSizes.unsupportedMessage(RecordingVideoSizes.MIME_AVC, 720, 1650, 30, 8_000_000, emptyList()),
        )
        assertEquals(
            "No H.264 encoder supports 64x64 at 30 fps and 8000000 bit/s; supported: " +
                "c2.test.avc.encoder: widths 128 - 1920 in steps of 16, heights 128 - 1920 in steps of 16.",
            RecordingVideoSizes.unsupportedMessage(RecordingVideoSizes.MIME_AVC, 64, 64, 30, 8_000_000, encoders),
        )
    }
}
