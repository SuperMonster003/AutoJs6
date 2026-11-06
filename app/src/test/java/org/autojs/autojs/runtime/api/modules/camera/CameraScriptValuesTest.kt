package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraCapabilities
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraResultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The script values of `camera` (3-Prism Camera roadmap P1.4, appendix A.1 - A.3): numbers are doubles, the frame
 * metadata carries `seq` / `dropped` / the timestamp in milliseconds (D11), a closed session reports nothing as running
 * and keeps its holder, and malformed plugin values are left out rather than passed on.
 *
 * zh-CN: `camera` 的脚本值 (3-Prism Camera 路线图 P1.4, 附录 A.1 - A.3): 数字为 double, 帧元数据带 `seq` / `dropped` / 以毫秒计的时间戳 (D11),
 * 已关闭的会话不报告任何运行状态并保留持有者, 格式错误的插件值被略去而不是原样传出.
 */
class CameraScriptValuesTest {

    @Test
    fun capabilitiesHaveNumbersAsDoubles() {
        val value = CameraScriptValues.capabilities(
            CameraCapabilities(1, listOf(CameraContract.FEATURE_PREVIEW), "1.6.2", true, false, 2, "org.autojs.plugin.camera", "1.0.0", 3),
        )
        assertEquals(listOf("contractVersion", "features", "engineVersion", "permissionGranted", "sharedMemory", "cameraCount"), value.keys.toList())
        assertEquals(1.0, value["contractVersion"])
        assertEquals(listOf(CameraContract.FEATURE_PREVIEW), value["features"])
        assertEquals(2.0, value["cameraCount"])
        assertNull(CameraScriptValues.capabilities(CameraCapabilities(1, emptyList(), null, null, null, null, "p", null, 1))["cameraCount"])
    }

    @Test
    fun cameraInfoDropsMalformedValues() {
        val info = CameraScriptValues.cameraInfo(
            mapOf(
                CameraResultKeys.ID to "0",
                CameraResultKeys.FACING to CameraContract.FACING_BACK,
                CameraResultKeys.HAS_FLASH to true,
                CameraResultKeys.SENSOR_ROTATION to 90,
                CameraResultKeys.ZOOM_MIN to 1f,
                CameraResultKeys.ZOOM_MAX to 8f,
                CameraResultKeys.EXPOSURE_STEP to Float.NaN,
                CameraResultKeys.ANALYSIS_RESOLUTIONS to listOf("640x480", "bad", 3, "1280x720"),
            ),
        )
        assertEquals("0", info["id"])
        assertEquals(true, info["hasFlash"])
        assertEquals(90.0, info["sensorRotation"])
        assertEquals(listOf(1.0, 8.0), info["zoomRange"])
        assertNull(info["exposureRange"])
        assertNull(info["exposureStep"])
        assertEquals(listOf("640x480", "1280x720"), info["analysisResolutions"])
        assertEquals(emptyList<String>(), info["captureResolutions"])
        val unknown = CameraScriptValues.cameraInfo(emptyMap())
        assertEquals(CameraContract.FACING_EXTERNAL, unknown["facing"])
        assertEquals(false, unknown["hasFlash"])
    }

    @Test
    fun frameMetaCarriesSequenceDropsAndMilliseconds() {
        val meta = CameraScriptValues.frameMeta(
            seq = 7, width = 640, height = 480, rotationDegrees = 90, upright = true, mirrored = false,
            timestampNanos = 1_500_000L, facing = CameraContract.FACING_FRONT, dropped = 2,
        )
        assertEquals(listOf("seq", "width", "height", "rotationDegrees", "upright", "mirrored", "timestamp", "facing", "dropped"), meta.keys.toList())
        assertEquals(7.0, meta["seq"])
        assertEquals(1.5, meta["timestamp"])
        assertEquals(2.0, meta["dropped"])
        assertEquals(CameraContract.FACING_FRONT, meta["facing"])
    }

    @Test
    fun stateOfAnOpenAndOfAClosedSession() {
        val raw = mapOf(
            CameraResultKeys.STATE to CameraContract.STATE_READY,
            CameraResultKeys.PREVIEWING to true,
            CameraResultKeys.ANALYZING to true,
            CameraResultKeys.ID to "1",
            CameraResultKeys.FACING to CameraContract.FACING_FRONT,
            CameraResultKeys.WIDTH to 640,
            CameraResultKeys.HEIGHT to 480,
            CameraResultKeys.ACTUAL_FPS to 29.5f,
            CameraResultKeys.TORCH to true,
            CameraResultKeys.ZOOM_RATIO to 2f,
            CameraResultKeys.FRAMES to 120L,
            CameraResultKeys.STATE_PREVIEW_MIRRORED to true,
        )
        val open = CameraScriptValues.state(raw, closed = false, dropped = 3, holder = "/sdcard/Scripts/a.js")
        assertEquals(true, open["open"])
        assertEquals(true, open["previewing"])
        assertEquals(true, open["previewMirrored"])
        assertEquals(true, open["analyzing"])
        assertEquals("640x480", open["resolution"])
        assertEquals(29.5, open["fps"])
        assertEquals(true, open["torch"])
        assertEquals(2.0, open["zoom"])
        assertEquals(120.0, open["frames"])
        assertEquals(3.0, open["dropped"])
        assertEquals("/sdcard/Scripts/a.js", open["holder"])

        val closed = CameraScriptValues.state(raw, closed = true, dropped = 3, holder = "/sdcard/Scripts/a.js")
        assertEquals(false, closed["open"])
        assertEquals(false, closed["previewing"])
        assertEquals(false, closed["previewMirrored"])
        assertEquals(false, closed["analyzing"])
        assertNull(closed["resolution"])
        assertNull(closed["fps"])
        assertEquals("/sdcard/Scripts/a.js", closed["holder"])

        val idle = CameraScriptValues.state(mapOf(CameraResultKeys.STATE to CameraContract.STATE_CLOSED), closed = false, dropped = 0, holder = null)
        assertFalse(idle["open"] as Boolean)
        assertEquals(0.0, idle["frames"])
        assertEquals(false, idle["previewMirrored"])
        assertTrue(CameraScriptValues.state(emptyMap(), closed = false, dropped = 0, holder = null)["open"] as Boolean)
    }

    @Test
    fun zoomAndExposureStates() {
        val zoom = CameraScriptValues.zoomState(mapOf(CameraResultKeys.ZOOM_RATIO to 1.5f, CameraResultKeys.ZOOM_MIN to 1f, CameraResultKeys.ZOOM_MAX to 10f))
        assertEquals(mapOf("ratio" to 1.5, "min" to 1.0, "max" to 10.0, "linear" to null), zoom)
        val exposure = CameraScriptValues.exposureState(mapOf(CameraResultKeys.EXPOSURE_INDEX to -1, CameraResultKeys.EXPOSURE_STEP to 0.5f))
        assertEquals(mapOf("index" to -1.0, "min" to null, "max" to null, "step" to 0.5), exposure)
        assertNull(CameraScriptValues.number("1"))
        assertNull(CameraScriptValues.number(Double.POSITIVE_INFINITY))
    }
}
