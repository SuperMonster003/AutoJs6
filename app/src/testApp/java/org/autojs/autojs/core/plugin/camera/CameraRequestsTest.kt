package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The host checks every argument before a transaction (3-Prism Camera roadmap D24): each bad option is
 * `INVALID_ARGUMENT`, with the bound as `limit` where one applies, and the holder label is cut to its limit.
 * zh-CN: 宿主在事务之前检查全部参数 (3-Prism Camera 路线图 D24): 每个错误选项都是 `INVALID_ARGUMENT`, 有上下限时以 `limit` 携带, 持有者标签截断到上限.
 */
class CameraRequestsTest {

    @get:Rule
    val folder = TemporaryFolder()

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

    @Test
    fun openRequestsCheckTheLensSizeFpsAndFlash() {
        assertEquals(CameraOpenRequest(), CameraOpenRequest().validated())
        CameraOpenRequest(facing = CameraContract.FACING_FRONT, width = 1920, height = 1080, fps = 60, flashMode = CameraContract.FLASH_MODES.first()).validated()
        invalid { CameraOpenRequest(facing = CameraContract.FACING_BACK, cameraId = "0").validated() }
        invalid { CameraOpenRequest(facing = "left").validated() }
        invalid { CameraOpenRequest(cameraId = " ").validated() }
        invalid { CameraOpenRequest(width = 640).validated() }
        assertEquals(CameraLimits.MAX_FRAME_BYTES.toLong(), invalid { CameraOpenRequest(width = 1921, height = 1080).validated() }.limit)
        invalid { CameraOpenRequest(width = 160, height = 119).validated() }
        assertEquals(CameraLimits.MAX_FPS.toLong(), invalid { CameraOpenRequest(fps = 0).validated() }.limit)
        invalid { CameraOpenRequest(fps = 61).validated() }
        invalid { CameraOpenRequest(flashMode = "strobe").validated() }
    }

    @Test
    fun theHolderLabelIsCutToItsLimit() {
        val label = "/sdcard/Scripts/" + "x".repeat(CameraLimits.MAX_HOLDER_LABEL_CHARS)
        assertEquals(CameraLimits.MAX_HOLDER_LABEL_CHARS, CameraOpenRequest(holderLabel = label).validated().holderLabel!!.length)
        assertNull(CameraOpenRequest().validated().holderLabel)
    }

    @Test
    fun analysisRequestsCheckSizeAndFps() {
        assertEquals(CameraAnalysisRequest(), CameraAnalysisRequest().validated())
        invalid { CameraAnalysisRequest(width = 100).validated() }
        invalid { CameraAnalysisRequest(fps = 120).validated() }
    }

    @Test
    fun captureRequestsCheckQualitySizeLensAndPath() {
        CameraCaptureRequest(quality = 1).validated()
        CameraCaptureRequest(quality = 100, width = 4000, height = 3000, path = folder.root.resolve("a.jpg")).validated()
        assertEquals(CameraLimits.MAX_QUALITY.toLong(), invalid { CameraCaptureRequest(quality = 0).validated() }.limit)
        invalid { CameraCaptureRequest(quality = 101).validated() }
        invalid { CameraCaptureRequest(width = 4000).validated() }
        invalid { CameraCaptureRequest(width = 0, height = 3000).validated() }
        invalid { CameraCaptureRequest(flashMode = "strobe").validated() }
        invalid { CameraCaptureRequest(facing = CameraContract.FACING_BACK, cameraId = "1").validated() }
        invalid { CameraCaptureRequest(path = folder.newFolder("out")).validated() }
    }

    @Test
    fun focusRequestsCheckThePointSizeAndAutoCancel() {
        CameraFocusRequest(0f, 1f).validated()
        CameraFocusRequest(0.5f, 0.5f, size = 1f, autoCancelMillis = 0L).validated()
        invalid { CameraFocusRequest(-0.01f, 0.5f).validated() }
        invalid { CameraFocusRequest(0.5f, Float.NaN).validated() }
        invalid { CameraFocusRequest(0.5f, 0.5f, size = 0f).validated() }
        invalid { CameraFocusRequest(0.5f, 0.5f, size = 1.5f).validated() }
        assertEquals(
            CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS,
            invalid { CameraFocusRequest(0.5f, 0.5f, autoCancelMillis = CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS + 1).validated() }.limit,
        )
        invalid { CameraFocusRequest(0.5f, 0.5f, autoCancelMillis = -1L).validated() }
    }
}
