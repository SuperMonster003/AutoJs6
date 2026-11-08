package org.autojs.plugin.camera.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Snapshot of every literal of contract version 1 (3-Prism Camera roadmap D23, D29, D42, D43, appendix B.1). The
 * plugin, the host client and the script API repeat these values, so a change here is a protocol change: append new
 * values, never edit or remove frozen ones.
 *
 * zh-CN: 契约版本 1 全部字面值的快照 (3-Prism Camera 路线图 D23, D29, D42, D43, 附录 B.1). 插件, 宿主客户端与脚本 API 都重复使用这些值,
 * 因此此处的变化即协议变化: 只能追加, 不能修改或删除已冻结的值.
 */
class CameraContractTest {

    @Test
    fun discoveryAndIdentityAreFrozen() {
        assertEquals(PluginActions.INFO, CameraPluginActions.INFO)
        assertEquals("org.autojs.plugin.CAMERA", CameraPluginActions.CAMERA)
        assertEquals("camera", CameraPluginActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", CameraPluginActions.PLUGIN_PERMISSION)

        assertEquals("three-prism-camera", CameraPluginIds.OFFICIAL_PLUGIN_ID)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.prism.camera", CameraPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals("camera", CameraPluginIds.ENGINE)
        assertEquals("camera", CameraPluginIds.CATEGORY)
        assertEquals(CameraPluginActions.SERVICE_CATEGORY, CameraPluginIds.CATEGORY)
        assertEquals("default", CameraPluginIds.VARIANT_DEFAULT)
        // Roadmap D39: P1.3 temporary value, above the public 6.8.0 build 6640 that lacks the contract.
        assertEquals(6641L, CameraPluginIds.REQUIRED_HOST_VERSION_CODE)
        assertTrue(CameraPluginIds.REQUIRED_HOST_VERSION_CODE > 6640L)

        assertEquals("org.autojs.plugin.camera.api.ICameraPlugin", ICameraPlugin.DESCRIPTOR)
        assertEquals("org.autojs.plugin.camera.api.ICameraSession", ICameraSession.DESCRIPTOR)
        assertEquals("org.autojs.plugin.camera.api.ICameraFrameCallback", ICameraFrameCallback.DESCRIPTOR)
        assertEquals("org.autojs.plugin.camera.api.ICameraCaptureCallback", ICameraCaptureCallback.DESCRIPTOR)
        assertEquals("org.autojs.plugin.camera.api.ICameraSessionCallback", ICameraSessionCallback.DESCRIPTOR)
    }

    @Test
    fun contractVersionAndCommonKeysAreFrozen() {
        assertEquals(1, CameraContract.CONTRACT_VERSION)
        assertEquals(1, CameraContract.MIN_CONTRACT_VERSION)
        assertEquals(1, CameraContract.MAX_CONTRACT_VERSION)
        assertTrue(CameraContract.supportsContractVersion(1))
        assertFalse(CameraContract.supportsContractVersion(0))
        assertFalse(CameraContract.supportsContractVersion(2))

        assertEquals("contractVersion", CameraContract.KEY_CONTRACT_VERSION)
        assertEquals("errorCode", CameraContract.KEY_ERROR_CODE)
        assertEquals("errorMessage", CameraContract.KEY_ERROR_MESSAGE)
        assertEquals(3, constants("KEY_").size)
    }

    @Test
    fun capabilityKeysAreFrozen() {
        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, CameraCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals(
            mapOf(
                "REQUIRES_HOST_VERSION" to PluginCapabilityKeys.REQUIRES_HOST_VERSION,
                "CONTRACT_VERSION" to "cameraContractVersion",
                "FEATURES" to "cameraFeatures",
                "PERMISSION_GRANTED" to "cameraPermissionGranted",
                "ENGINE_VERSION" to "cameraEngineVersion",
                "CAMERA_COUNT" to "cameraCount",
                "SHARED_MEMORY" to "cameraSharedMemory",
            ),
            constantsOf(CameraCapabilityKeys::class.java, ""),
        )
    }

    @Test
    fun bundleKeysAreUniqueAndFrozen() {
        val options = constantsOf(CameraOptionKeys::class.java, "")
        assertEquals(
            mapOf(
                "FACING" to "facing",
                "CAMERA_ID" to "cameraId",
                "WIDTH" to "width",
                "HEIGHT" to "height",
                "FPS" to "fps",
                "UPRIGHT" to "upright",
                "OUTPUT_UPRIGHT" to "outputUpright",
                "MIRROR" to "mirror",
                "FLASH_MODE" to "flashMode",
                "QUALITY" to "quality",
                "ZOOM_RATIO" to "zoomRatio",
                "ZOOM_LINEAR" to "zoomLinear",
                "EXPOSURE_INDEX" to "exposureIndex",
                "FOCUS_X" to "focusX",
                "FOCUS_Y" to "focusY",
                "FOCUS_SIZE" to "focusSize",
                "AUTO_CANCEL_MILLIS" to "autoCancelMillis",
                "SURFACE_WIDTH" to "surfaceWidth",
                "SURFACE_HEIGHT" to "surfaceHeight",
                "SURFACE_ROTATION" to "surfaceRotation",
                "HOLDER_LABEL" to "holderLabel",
            ),
            options,
        )
        assertUnique(options)
        // Roadmap D13: the script path stays in the host.
        assertFalse("path" in options.values)

        val results = constantsOf(CameraResultKeys::class.java, "")
        assertEquals(
            mapOf(
                "SESSION" to "session",
                "BUFFERS" to "buffers",
                "WIDTH" to "width",
                "HEIGHT" to "height",
                "ROW_STRIDE" to "rowStride",
                "FORMAT" to "format",
                "ACTUAL_FPS" to "actualFps",
                "CAMERAS" to "cameras",
                "ID" to "id",
                "FACING" to "facing",
                "HAS_FLASH" to "hasFlash",
                "SENSOR_ROTATION" to "sensorRotation",
                "ZOOM_MIN" to "zoomMin",
                "ZOOM_MAX" to "zoomMax",
                "EXPOSURE_MIN" to "exposureMin",
                "EXPOSURE_MAX" to "exposureMax",
                "EXPOSURE_STEP" to "exposureStep",
                "ANALYSIS_RESOLUTIONS" to "analysisResolutions",
                "CAPTURE_RESOLUTIONS" to "captureResolutions",
                "STATE" to "state",
                "PREVIEWING" to "previewing",
                "ANALYZING" to "analyzing",
                "TORCH" to "torch",
                "FLASH_MODE" to "flashMode",
                "ZOOM_RATIO" to "zoomRatio",
                "ZOOM_LINEAR" to "zoomLinear",
                "EXPOSURE_INDEX" to "exposureIndex",
                "FRAMES" to "frames",
                "DROPPED" to "dropped",
                "HOLDER" to "holder",
                "STATE_PREVIEW_MIRRORED" to "previewMirrored",
                "FOCUSED" to "focused",
                "LAUNCHED" to "launched",
                "REASON" to "reason",
                "BYTE_COUNT" to "byteCount",
                "ROTATION_DEGREES" to "rotationDegrees",
                "MIRRORED" to "mirrored",
                "ERROR_CAMERA_ID" to "cameraId",
                "LIMIT" to "limit",
            ),
            results,
        )
        assertUnique(results)

        val frames = constantsOf(CameraFrameKeys::class.java, "")
        assertEquals(
            mapOf(
                "SEQ" to "seq",
                "BUFFER_INDEX" to "bufferIndex",
                "WIDTH" to "width",
                "HEIGHT" to "height",
                "ROTATION_DEGREES" to "rotationDegrees",
                "APPLIED_ROTATION_DEGREES" to "appliedRotationDegrees",
                "TIMESTAMP_NANOS" to "timestampNanos",
                "FACING" to "facing",
                "FRAME_FD" to "frameFd",
                "DROPPED_COUNT" to "droppedCount",
                "LAST_SEQ" to "lastSeq",
            ),
            frames,
        )
        assertUnique(frames)

        // Answer and callback Bundles share the common keys, so no result or frame key may shadow them.
        val common = constants("KEY_").values.toSet()
        assertTrue((results.values + frames.values).none { it in common })
    }

    @Test
    fun closedValueSetsAreFrozen() {
        assertEquals(setOf("back", "front", "external"), CameraContract.FACINGS)
        assertEquals(constants("FACING_").values.toSet(), CameraContract.FACINGS)

        assertEquals(setOf("auto", "on", "off"), CameraContract.FLASH_MODES)
        assertEquals(constants("FLASH_").values.toSet(), CameraContract.FLASH_MODES)

        assertEquals(setOf("RGBA_8888"), CameraContract.FORMATS)
        assertEquals(constants("FORMAT_").values.toSet(), CameraContract.FORMATS)

        assertEquals(setOf("opening", "ready", "closed"), CameraContract.STATES)
        assertEquals(constants("STATE_").values.toSet(), CameraContract.STATES)

        // Appendix D Q7 (a): the viewfinder's "stop this script" button closes the holding session with pluginUi.
        assertEquals("pluginUi", CameraContract.CLOSE_REASON_PLUGIN_UI)
        assertEquals(
            setOf("host", "script", "pluginUi", "cameraDisconnected", "policy", "error"),
            CameraContract.CLOSE_REASONS,
        )
        assertEquals(constants("CLOSE_REASON_").values.toSet(), CameraContract.CLOSE_REASONS)
        assertEquals("pluginUi", CameraContract.HOLDER_PLUGIN_UI)

        assertEquals(
            setOf(
                "preview", "analysis", "capture", "torch", "zoom",
                "exposure", "focus", "flash", "captureUi", "sharedMemory",
            ),
            CameraContract.FEATURES,
        )
        assertEquals(constants("FEATURE_").values.toSet(), CameraContract.FEATURES)
    }

    @Test
    fun limitsAreFrozenAndConsistent() {
        assertEquals(160, CameraLimits.MIN_ANALYSIS_WIDTH)
        assertEquals(120, CameraLimits.MIN_ANALYSIS_HEIGHT)
        assertEquals(1920, CameraLimits.MAX_ANALYSIS_WIDTH)
        assertEquals(1080, CameraLimits.MAX_ANALYSIS_HEIGHT)
        assertEquals(640, CameraLimits.DEFAULT_ANALYSIS_WIDTH)
        assertEquals(480, CameraLimits.DEFAULT_ANALYSIS_HEIGHT)
        assertEquals(1, CameraLimits.MIN_FPS)
        assertEquals(60, CameraLimits.MAX_FPS)
        assertEquals(3, CameraLimits.FRAME_BUFFER_COUNT)
        assertEquals(4, CameraLimits.BYTES_PER_PIXEL)
        assertEquals(8_294_400, CameraLimits.MAX_FRAME_BYTES)
        assertEquals(30, CameraLimits.DROPPED_REPORT_INTERVAL)
        assertEquals(64L * 1024 * 1024, CameraLimits.MAX_CAPTURE_BYTES)
        assertEquals(1, CameraLimits.MIN_QUALITY)
        assertEquals(100, CameraLimits.MAX_QUALITY)
        assertEquals(95, CameraLimits.DEFAULT_QUALITY)
        assertEquals(1, CameraLimits.MAX_SESSIONS)
        assertEquals(5_000L, CameraLimits.FOCUS_TIMEOUT_MILLIS)
        assertEquals(5_000L, CameraLimits.DEFAULT_FOCUS_AUTO_CANCEL_MILLIS)
        assertEquals(60_000L, CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS)
        assertEquals(0.15f, CameraLimits.DEFAULT_FOCUS_SIZE)
        assertEquals(15_000L, CameraLimits.CAPTURE_TIMEOUT_MILLIS)
        assertEquals(15_000L, CameraLimits.OPEN_TIMEOUT_MILLIS)
        assertEquals(10_000L, CameraLimits.CALL_TIMEOUT_MILLIS)
        assertEquals(0L, CameraLimits.CAPTURE_UI_TIMEOUT_MILLIS)
        assertEquals(512, CameraLimits.MAX_HOLDER_LABEL_CHARS)
        assertEquals(16, CameraLimits.MAX_CAMERAS)
        assertEquals(64, CameraLimits.MAX_RESOLUTIONS)
        assertEquals(4 * 1024, CameraLimits.MAX_ERROR_MESSAGE_BYTES)

        // Defaults lie inside their ranges; a synchronous focusAt answers before the host gives up on the call.
        assertTrue(CameraLimits.DEFAULT_ANALYSIS_WIDTH in CameraLimits.MIN_ANALYSIS_WIDTH..CameraLimits.MAX_ANALYSIS_WIDTH)
        assertTrue(CameraLimits.DEFAULT_ANALYSIS_HEIGHT in CameraLimits.MIN_ANALYSIS_HEIGHT..CameraLimits.MAX_ANALYSIS_HEIGHT)
        assertTrue(CameraLimits.DEFAULT_QUALITY in CameraLimits.MIN_QUALITY..CameraLimits.MAX_QUALITY)
        assertTrue(CameraLimits.DEFAULT_FOCUS_AUTO_CANCEL_MILLIS <= CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS)
        assertTrue(CameraLimits.FOCUS_TIMEOUT_MILLIS < CameraLimits.CALL_TIMEOUT_MILLIS)
        assertTrue(CameraLimits.MAX_FRAME_BYTES.toLong() * CameraLimits.FRAME_BUFFER_COUNT < CameraLimits.MAX_CAPTURE_BYTES)
    }

    @Test
    fun errorCodesAreFrozen() {
        assertEquals(
            listOf(
                "PLUGIN_NOT_INSTALLED",
                "PLUGIN_DISABLED",
                "HOST_VERSION_TOO_LOW",
                "PERMISSION_DENIED",
                "CAMERA_BUSY",
                "CAMERA_UNAVAILABLE",
                "CAMERA_DISABLED",
                "UI_REQUIRES_FOREGROUND",
                "UNSUPPORTED",
                "INVALID_ARGUMENT",
                "SESSION_CLOSED",
                "TIMEOUT",
                "LIMIT_EXCEEDED",
                "INTERNAL",
                "CANCELLED",
            ),
            CameraErrorCodes.ALL,
        )
        assertEquals(CameraErrorCodes.ALL.size, CameraErrorCodes.ALL.toSet().size)
        assertEquals(constantsOf(CameraErrorCodes::class.java, "").values.toSet(), CameraErrorCodes.ALL.toSet())
        constantsOf(CameraErrorCodes::class.java, "").forEach { (name, value) -> assertEquals(name, value) }
        assertEquals(setOf("PLUGIN_NOT_INSTALLED", "PLUGIN_DISABLED", "HOST_VERSION_TOO_LOW"), CameraErrorCodes.HOST_ONLY)
        assertEquals(setOf("CANCELLED"), CameraErrorCodes.SCRIPT_HIDDEN)
        assertTrue(CameraErrorCodes.ALL.containsAll(CameraErrorCodes.HOST_ONLY + CameraErrorCodes.SCRIPT_HIDDEN))
    }

    @Test
    fun exceptionMessagesRoundTripThroughEncodeAndDecode() {
        CameraErrorCodes.ALL.forEach { code ->
            assertEquals(code, CameraErrorCodes.encode(code))
            assertEquals(code to "", CameraErrorCodes.decode(CameraErrorCodes.encode(code)))
            assertEquals(code to "held by /sdcard/a.js", CameraErrorCodes.decode(CameraErrorCodes.encode(code, "  held by /sdcard/a.js ")))
        }
        assertEquals("CAMERA_BUSY", CameraErrorCodes.encode(CameraErrorCodes.CAMERA_BUSY, "   "))
        assertNull(CameraErrorCodes.decode(null))
        assertNull(CameraErrorCodes.decode(""))
        assertNull(CameraErrorCodes.decode("NOT_A_CODE: detail"))
        assertNull(CameraErrorCodes.decode("camera busy"))
        assertFalse(CameraErrorCodes.isKnown(null))
        assertFalse(CameraErrorCodes.isKnown("SESSION_BUSY"))
        assertTrue(runCatching { CameraErrorCodes.encode("SESSION_BUSY") }.isFailure)
    }

    private fun assertUnique(keys: Map<String, String>) {
        assertEquals("duplicate literal in $keys", keys.size, keys.values.toSet().size)
    }

    private fun constants(prefix: String): Map<String, String> = constantsOf(CameraContract::class.java, prefix)

    private fun constantsOf(type: Class<*>, prefix: String): Map<String, String> {
        return type.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith(prefix) }
            .filter { it.name != "INSTANCE" && it.name != "SEPARATOR" }
            .associate { field -> field.name to (field.apply { isAccessible = true }.get(null) as String) }
    }
}
