package org.autojs.autojs.core.plugin.camera

import org.autojs.autojs.runtime.api.modules.camera.CameraScriptOptions
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraOptionKeys
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 3-Prism Camera roadmap Q41 (b): the request Bundles of `camera.open()` and `analyze()` carry only the keys the script
 * gave. A missing `facing` / `cameraId`, `width` / `height` or `fps` means "the plugin fills it in from its own
 * settings", and the `STATE_*` keys of the answer return what it chose (`docs/dev/camera-plugin-protocol-v1.md`,
 * "Open"). Needs no plugin: a Bundle cannot be built on the JVM.
 *
 * zh-CN: 3-Prism Camera 路线图 Q41 (b): `camera.open()` 与 `analyze()` 的请求 Bundle 只携带脚本给出的键. 缺少 `facing` / `cameraId`,
 * `width` / `height` 或 `fps` 表示 "由插件按自身设置补齐", 应答的 `STATE_*` 键返回它的选择 (协议文档 "Open" 一节). 不需要插件: JVM 上无法构造 Bundle.
 *
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.camera.CameraRequestBundleDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 */
class CameraRequestBundleDeviceTest {

    private val options = CameraScriptOptions()

    @Test
    fun anOpenWithoutOptionsSendsNoLensSizeOrFrameRate() {
        val parsed = options.open(null)
        assertEquals(setOf(CameraContract.KEY_CONTRACT_VERSION), parsed.request.validated().toBundle(VERSION).keySet())
        val analysis = options.analyze(null, parsed.defaults).toBundle(VERSION)
        assertEquals(setOf(CameraContract.KEY_CONTRACT_VERSION, CameraOptionKeys.UPRIGHT, CameraOptionKeys.OUTPUT_UPRIGHT, CameraOptionKeys.MIRROR), analysis.keySet())
        // Roadmap appendix D Q66 (a): upright frames are asked of the plugin, frames as the sensor delivers them are not.
        // zh-CN: 路线图附录 D Q66 (a): 要旋正的帧请插件旋正, 按传感器方向的帧不请.
        assertEquals(true, analysis.getBoolean(CameraOptionKeys.OUTPUT_UPRIGHT))
        assertEquals(false, options.analyze(mapOf("upright" to false), parsed.defaults).toBundle(VERSION).getBoolean(CameraOptionKeys.OUTPUT_UPRIGHT, true))
        assertEquals(false, options.analyze(null, parsed.defaults).copy(pluginUpright = false).toBundle(VERSION).getBoolean(CameraOptionKeys.OUTPUT_UPRIGHT, true))
    }

    @Test
    fun theOptionsGivenAreSent() {
        val parsed = options.open(mapOf("facing" to "front", "resolution" to "1280x720", "fps" to 15.0))
        val open = parsed.request.validated().toBundle(VERSION)
        assertEquals(
            setOf(CameraContract.KEY_CONTRACT_VERSION, CameraOptionKeys.FACING, CameraOptionKeys.WIDTH, CameraOptionKeys.HEIGHT, CameraOptionKeys.FPS),
            open.keySet(),
        )
        assertEquals("front", open.getString(CameraOptionKeys.FACING))
        assertEquals(1280, open.getInt(CameraOptionKeys.WIDTH))
        assertEquals(720, open.getInt(CameraOptionKeys.HEIGHT))
        assertEquals(15, open.getInt(CameraOptionKeys.FPS))

        val inherited = options.analyze(null, parsed.defaults).toBundle(VERSION)
        assertEquals(1280, inherited.getInt(CameraOptionKeys.WIDTH))
        assertEquals(720, inherited.getInt(CameraOptionKeys.HEIGHT))
        assertEquals(15, inherited.getInt(CameraOptionKeys.FPS))

        val own = options.analyze(mapOf("resolution" to "320x240"), options.open(mapOf("id" to "1")).defaults).toBundle(VERSION)
        assertEquals(
            setOf(CameraContract.KEY_CONTRACT_VERSION, CameraOptionKeys.WIDTH, CameraOptionKeys.HEIGHT, CameraOptionKeys.UPRIGHT, CameraOptionKeys.OUTPUT_UPRIGHT, CameraOptionKeys.MIRROR),
            own.keySet(),
        )
        assertEquals(320, own.getInt(CameraOptionKeys.WIDTH))

        val byId = options.open(mapOf("id" to "1")).request.validated().toBundle(VERSION)
        assertEquals(setOf(CameraContract.KEY_CONTRACT_VERSION, CameraOptionKeys.CAMERA_ID), byId.keySet())
    }

    @Test
    fun aShortSessionOfCaptureAndTheViewfinderSendNoLensWithoutOne() {
        val plain = options.moduleCapture(null)
        assertEquals(setOf(CameraContract.KEY_CONTRACT_VERSION), plain.open.validated().toBundle(VERSION).keySet())
        val viewfinder = options.moduleCapture(mapOf("ui" to true)).capture.toBundle(VERSION, viewfinder = true)
        assertEquals(false, viewfinder.containsKey(CameraOptionKeys.FACING))
        assertEquals(false, viewfinder.containsKey(CameraOptionKeys.CAMERA_ID))
    }

    private companion object {
        const val VERSION = 1
    }
}
