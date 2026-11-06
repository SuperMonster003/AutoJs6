package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The host checks the options of the `camera` scripting API before any plugin call (3-Prism Camera roadmap P1.4,
 * appendix A.1 - A.3): defaults, unknown keys named with the method, `resolution` as `"WIDTHxHEIGHT"`, `facing` / `id`
 * excluding each other, `analyze` options overriding those of `open` one by one, and relative paths resolved by the
 * script's working directory.
 *
 * zh-CN: 宿主在任何插件调用之前检查 `camera` 脚本 API 的选项 (3-Prism Camera 路线图 P1.4, 附录 A.1 - A.3): 默认值, 未知键连同方法名报出,
 * `resolution` 为 `"WIDTHxHEIGHT"`, `facing` / `id` 二选一, `analyze` 的选项逐项覆盖 `open` 的选项, 相对路径按脚本工作目录解析.
 */
class CameraScriptOptionsTest {

    private val options = CameraScriptOptions { path -> if (path.startsWith("/")) path else "/sdcard/Scripts/$path" }

    private fun invalid(block: () -> Unit): CameraError {
        try {
            block()
        } catch (e: CameraPluginException) {
            assertEquals(e.error.message, CameraErrorCodes.INVALID_ARGUMENT, e.code)
            return e.error
        }
        fail("expected INVALID_ARGUMENT")
        throw AssertionError()
    }

    /**
     * 3-Prism Camera roadmap Q41 (b): what the script leaves out is not sent, so the plugin opens the camera, size and
     * frame rate of its own settings, and later analyses take them too.
     * zh-CN: 3-Prism Camera 路线图 Q41 (b): 脚本未给出的选项不发送, 由插件按自身设置选择相机, 尺寸与帧率, 之后的分析也沿用.
     */
    @Test
    fun openLeavesOutWhatTheScriptLeftOut() {
        val parsed = options.open(null)
        assertNull(parsed.request.facing)
        assertNull(parsed.request.cameraId)
        assertNull(parsed.request.width)
        assertNull(parsed.request.height)
        assertNull(parsed.request.fps)
        assertNull(parsed.request.flashMode)
        assertEquals(CameraSessionDefaults(), parsed.defaults)
        assertNull(parsed.defaults.width)
        assertNull(parsed.defaults.height)
        assertNull(parsed.defaults.fps)
        assertTrue(parsed.defaults.upright)
        assertFalse(parsed.defaults.mirror)
        assertEquals(parsed, options.open(emptyMap<String, Any?>()))
    }

    @Test
    fun openReadsEveryKey() {
        val parsed = options.open(
            mapOf(
                "facing" to "front", "resolution" to "1280x720", "fps" to 15.0,
                "upright" to false, "mirror" to true, "flashMode" to CameraContract.FLASH_MODES.first(),
            ),
        )
        assertEquals(CameraContract.FACING_FRONT, parsed.request.facing)
        assertEquals(1280, parsed.request.width)
        assertEquals(720, parsed.request.height)
        assertEquals(15, parsed.request.fps)
        assertEquals(CameraContract.FLASH_MODES.first(), parsed.request.flashMode)
        assertEquals(CameraSessionDefaults(1280, 720, 15, upright = false, mirror = true), parsed.defaults)
        val byId = options.open(mapOf("id" to "2"))
        assertNull(byId.request.facing)
        assertEquals("2", byId.request.cameraId)
    }

    @Test
    fun openRefusesWrongKeysTypesAndValues() {
        assertTrue(invalid { options.open(mapOf("resolutoin" to "640x480")) }.message.contains("camera.open: unknown option resolutoin"))
        assertTrue(invalid { options.open(mapOf("a" to 1.0, "b" to 2.0)) }.message.contains("unknown options a, b"))
        invalid { options.open("back") }
        invalid { options.open(listOf("back")) }
        invalid { options.open(mapOf("facing" to "external")) }
        invalid { options.open(mapOf("facing" to 1.0)) }
        invalid { options.open(mapOf("id" to " ")) }
        assertTrue(invalid { options.open(mapOf("facing" to "back", "id" to "0")) }.message.contains("exclude each other"))
        invalid { options.open(mapOf("resolution" to "640*480")) }
        invalid { options.open(mapOf("resolution" to 640.0)) }
        invalid { options.open(mapOf("resolution" to "0x480")) }
        invalid { options.open(mapOf("resolution" to "100x100")) }
        invalid { options.open(mapOf("resolution" to "3840x2160")) }
        invalid { options.open(mapOf("fps" to 0.0)) }
        invalid { options.open(mapOf("fps" to 61.0)) }
        invalid { options.open(mapOf("fps" to 29.97)) }
        invalid { options.open(mapOf("fps" to Double.NaN)) }
        invalid { options.open(mapOf("upright" to "yes")) }
        invalid { options.open(mapOf("flashMode" to "torch")) }
        invalid { options.open(mapOf("facing" to CameraScriptOpaque("a function"))) }
    }

    @Test
    fun nullValuesCountAsNotGiven() {
        assertEquals(options.open(null), options.open(mapOf("facing" to null, "fps" to null)))
    }

    @Test
    fun resolutionsAreWidthByHeight() {
        assertEquals(640 to 480, CameraScriptOptions.parseResolution("640x480"))
        assertEquals(1920 to 1080, CameraScriptOptions.parseResolution(" 1920 X 1080 "))
        assertNull(CameraScriptOptions.parseResolution("640x"))
        assertNull(CameraScriptOptions.parseResolution("0x480"))
        assertNull(CameraScriptOptions.parseResolution("640x480x3"))
        assertNull(CameraScriptOptions.parseResolution("-640x480"))
    }

    @Test
    fun analyzeOverridesTheDefaultsOfOpenOneByOne() {
        val defaults = CameraSessionDefaults(1280, 720, 15, upright = false, mirror = true)
        val inherited = options.analyze(null, defaults)
        assertEquals(1280, inherited.width)
        assertEquals(720, inherited.height)
        assertEquals(15, inherited.fps)
        assertFalse(inherited.upright)
        assertTrue(inherited.mirror)
        val overridden = options.analyze(mapOf("fps" to 5.0, "mirror" to false), defaults)
        assertEquals(1280, overridden.width)
        assertEquals(5, overridden.fps)
        assertFalse(overridden.upright)
        assertFalse(overridden.mirror)
        assertEquals(480, options.analyze(mapOf("resolution" to "640x480"), defaults).height)
        val unset = options.analyze(null, options.open(null).defaults)
        assertNull(unset.width)
        assertNull(unset.height)
        assertNull(unset.fps)
        assertEquals(640 to 480, options.analyze(mapOf("resolution" to "640x480"), options.open(null).defaults).let { it.width to it.height })
        invalid { options.analyze(mapOf("facing" to "front"), defaults) }
        invalid { options.analyze(mapOf("fps" to 120.0), defaults) }
    }

    @Test
    fun sessionCaptureResolvesThePathAndChecksTheQuality() {
        val plain = options.sessionCapture(null)
        assertEquals(CameraLimits.DEFAULT_QUALITY, plain.quality)
        assertNull(plain.path)
        assertFalse(plain.mirror)
        assertNull(plain.facing)
        val full = options.sessionCapture(mapOf("path" to "pics/a.jpg", "quality" to 80.0, "resolution" to "4000x3000", "mirror" to true))
        assertEquals(File("/sdcard/Scripts/pics/a.jpg"), full.path)
        assertEquals(80, full.quality)
        assertEquals(4000, full.width)
        assertEquals(3000, full.height)
        assertTrue(full.mirror)
        assertEquals(File("/sdcard/DCIM/b.jpg"), options.sessionCapture(mapOf("path" to "/sdcard/DCIM/b.jpg")).path)
        invalid { options.sessionCapture(mapOf("quality" to 0.0)) }
        invalid { options.sessionCapture(mapOf("quality" to 101.0)) }
        invalid { options.sessionCapture(mapOf("path" to " ")) }
        invalid { options.sessionCapture(mapOf("path" to 1.0)) }
        invalid { options.sessionCapture(mapOf("facing" to "front")) }
        invalid { options.sessionCapture(mapOf("ui" to true)) }
    }

    @Test
    fun moduleCaptureSendsTheLensToTheViewfinderOrToTheShortSession() {
        val viewfinder = options.moduleCapture(mapOf("ui" to true, "facing" to "front"))
        assertTrue(viewfinder.ui)
        assertTrue(viewfinder.lensGiven)
        assertEquals(CameraContract.FACING_FRONT, viewfinder.capture.facing)
        val session = options.moduleCapture(mapOf("facing" to "front", "quality" to 70.0))
        assertFalse(session.ui)
        assertTrue(session.lensGiven)
        assertNull(session.capture.facing)
        assertEquals(CameraContract.FACING_FRONT, session.open.facing)
        assertEquals(70, session.capture.quality)
        val plain = options.moduleCapture(null)
        assertFalse(plain.ui)
        assertFalse(plain.lensGiven)
        assertNull(plain.open.facing)
        assertNull(plain.open.cameraId)
        val plainViewfinder = options.moduleCapture(mapOf("ui" to true))
        assertNull(plainViewfinder.capture.facing)
        assertNull(plainViewfinder.capture.cameraId)
        invalid { options.moduleCapture(mapOf("ui" to "true")) }
        invalid { options.moduleCapture(mapOf("fps" to 30.0)) }
        invalid { options.moduleCapture(mapOf("facing" to "front", "id" to "1")) }
    }

    @Test
    fun focusTakesAPointOfTheUprightFrame() {
        val request = options.focus(0.5, 0.25, null)
        assertEquals(0.5f, request.x)
        assertEquals(0.25f, request.y)
        assertEquals(CameraLimits.DEFAULT_FOCUS_SIZE, request.size)
        assertEquals(CameraLimits.DEFAULT_FOCUS_AUTO_CANCEL_MILLIS, request.autoCancelMillis)
        val custom = options.focus(0.0, 1.0, mapOf("size" to 0.3, "autoCancelMillis" to 0.0))
        assertEquals(0.3f, custom.size)
        assertEquals(0L, custom.autoCancelMillis)
        invalid { options.focus(1.5, 0.5, null) }
        invalid { options.focus("0.5", 0.5, null) }
        invalid { options.focus(0.5, 0.5, mapOf("size" to 0.0)) }
        invalid { options.focus(0.5, 0.5, mapOf("autoCancelMillis" to 1.5)) }
        invalid { options.focus(0.5, 0.5, mapOf("autoCancelMillis" to 120_000.0)) }
        invalid { options.focus(0.5, 0.5, mapOf("mode" to "auto")) }
    }

    @Test
    fun controlValuesAreTypedAndNamed() {
        assertTrue(options.booleanValue(true, "torch"))
        assertTrue(invalid { options.booleanValue(1.0, "torch") }.message.contains("torch must be a boolean, got 1"))
        assertEquals(2.5, options.numberValue(2.5, "zoom"), 0.0)
        invalid { options.numberValue(Double.POSITIVE_INFINITY, "zoom") }
        assertEquals(-2, options.intValue(-2.0, "exposure"))
        invalid { options.intValue(0.5, "exposure") }
        assertEquals(CameraContract.FLASH_MODES.last(), options.flashModeValue(CameraContract.FLASH_MODES.last(), "flashMode"))
        invalid { options.flashModeValue("torch", "flashMode") }
        invalid { options.flashModeValue(null, "flashMode") }
        options.preview(null)
        options.preview(emptyMap<String, Any?>())
        invalid { options.preview(mapOf("mirror" to true)) }
    }

    @Test
    fun describeNamesTheScriptValue() {
        assertEquals("null", CameraScriptOptions.describe(null))
        assertEquals("\"a\"", CameraScriptOptions.describe("a"))
        assertEquals("3", CameraScriptOptions.describe(3.0))
        assertEquals("3.5", CameraScriptOptions.describe(3.5))
        assertEquals("an object", CameraScriptOptions.describe(emptyMap<String, Any>()))
        assertEquals("an array", CameraScriptOptions.describe(emptyList<Any>()))
        assertEquals("a function", CameraScriptOptions.describe(CameraScriptOpaque("a function")))
    }
}
