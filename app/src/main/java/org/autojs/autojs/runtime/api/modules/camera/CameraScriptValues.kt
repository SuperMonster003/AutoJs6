package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraCapabilities
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraResultKeys

/**
 * The plain values the `camera` scripting API returns (3-Prism Camera roadmap appendix A.1 - A.2): plugin answers become
 * maps and lists that [CameraScriptCalls.js] turns into JavaScript objects and arrays. Numbers are doubles (JavaScript
 * numbers); a value the plugin did not report is null. Pure Kotlin for the JVM tests.
 *
 * zh-CN: `camera` 脚本 API 返回的普通值 (3-Prism Camera 路线图附录 A.1 - A.2): 插件应答转为 map 与列表, 再由 [CameraScriptCalls.js] 转为 JavaScript
 * 对象与数组. 数值为 double (JavaScript 数值); 插件未报告的值为 null. 纯 Kotlin 实现, 供 JVM 测试使用.
 */
internal object CameraScriptValues {

    /**
     * The extra boolean state key with which the plugin reports a mirrored preview (roadmap appendix D Q11 = (a)); it is not
     * part of `CameraResultKeys`, an older plugin simply omits it.
     * zh-CN: 插件报告预览镜像所用的附加布尔状态键 (路线图附录 D Q11 = (a)); 不在 `CameraResultKeys` 中, 旧插件不带此键.
     */
    const val PREVIEW_MIRRORED = "previewMirrored"

    /** `camera.capabilities()`: exactly the six keys of appendix A.1. zh-CN: `camera.capabilities()`: 恰为附录 A.1 的六个键. */
    fun capabilities(capabilities: CameraCapabilities): Map<String, Any?> = linkedMapOf(
        "contractVersion" to capabilities.contractVersion.toDouble(),
        "features" to capabilities.features.toList(),
        "engineVersion" to capabilities.engineVersion,
        "permissionGranted" to capabilities.permissionGranted,
        "sharedMemory" to capabilities.sharedMemory,
        "cameraCount" to capabilities.cameraCount?.toDouble(),
    )

    /**
     * One entry of `camera.list()`: the plugin's `zoomMin` / `zoomMax` and `exposureMin` / `exposureMax` become the ranges
     * `zoomRange` / `exposureRange` (`[min, max]`, null when the camera reports neither end).
     * zh-CN: `camera.list()` 的一项: 插件的 `zoomMin` / `zoomMax` 与 `exposureMin` / `exposureMax` 合为范围 `zoomRange` / `exposureRange` (`[min, max]`,
     * 相机两端都未报告时为 null).
     */
    fun cameraInfo(raw: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "id" to raw[CameraResultKeys.ID]?.toString(),
        "facing" to (raw[CameraResultKeys.FACING] as? String ?: CameraContract.FACING_EXTERNAL),
        "hasFlash" to (raw[CameraResultKeys.HAS_FLASH] as? Boolean ?: false),
        "sensorRotation" to number(raw[CameraResultKeys.SENSOR_ROTATION]),
        "zoomRange" to range(raw[CameraResultKeys.ZOOM_MIN], raw[CameraResultKeys.ZOOM_MAX]),
        "exposureRange" to range(raw[CameraResultKeys.EXPOSURE_MIN], raw[CameraResultKeys.EXPOSURE_MAX]),
        "exposureStep" to number(raw[CameraResultKeys.EXPOSURE_STEP]),
        "analysisResolutions" to resolutions(raw[CameraResultKeys.ANALYSIS_RESOLUTIONS]),
        "captureResolutions" to resolutions(raw[CameraResultKeys.CAPTURE_RESOLUTIONS]),
    )

    /**
     * The `meta` of a frame (appendix A.2): `timestamp` is the sensor time in milliseconds (`timestampNanos / 1e6`, the
     * clock of `SystemClock.elapsedRealtimeNanos` on most devices), `dropped` the frames dropped in this analysis so far.
     * zh-CN: 帧的 `meta` (附录 A.2): `timestamp` 为传感器时间, 单位毫秒 (`timestampNanos / 1e6`, 多数设备上与 `SystemClock.elapsedRealtimeNanos` 同一时钟),
     * `dropped` 为本次分析至今的丢帧数.
     */
    fun frameMeta(
        seq: Long,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        upright: Boolean,
        mirrored: Boolean,
        timestampNanos: Long,
        facing: String?,
        dropped: Long,
    ): Map<String, Any?> = linkedMapOf(
        "seq" to seq.toDouble(),
        "width" to width.toDouble(),
        "height" to height.toDouble(),
        "rotationDegrees" to rotationDegrees.toDouble(),
        "upright" to upright,
        "mirrored" to mirrored,
        "timestamp" to timestampNanos / 1e6,
        "facing" to facing,
        "dropped" to dropped.toDouble(),
    )

    /**
     * `session.state()` (appendix A.2) from the plugin's state keys, plus `id`, `flashMode` and `previewMirrored`. `open` is
     * false once the session ended; `resolution` is the analysis size (`"WIDTHxHEIGHT"`, null without analysis); `fps` the
     * actual frame rate; `previewMirrored` whether the preview shows a mirrored image (true for a front preview, roadmap
     * D19); `dropped` is counted by the host ([dropped]).
     * zh-CN: 由插件的状态键得到 `session.state()` (附录 A.2), 另加 `id`, `flashMode` 与 `previewMirrored`. 会话结束后 `open` 为 false; `resolution` 为分析尺寸
     * (`"WIDTHxHEIGHT"`, 未分析时为 null); `fps` 为实际帧率; `previewMirrored` 表示预览是否镜像显示 (前置预览为 true, 路线图 D19); `dropped` 由宿主计数
     * ([dropped]).
     */
    fun state(raw: Map<String, Any?>, closed: Boolean, dropped: Long, holder: String?): Map<String, Any?> {
        val analyzing = !closed && raw[CameraResultKeys.ANALYZING] == true
        return linkedMapOf(
            "open" to (!closed && (raw[CameraResultKeys.STATE] ?: CameraContract.STATE_READY) != CameraContract.STATE_CLOSED),
            "previewing" to (!closed && raw[CameraResultKeys.PREVIEWING] == true),
            "analyzing" to analyzing,
            "id" to raw[CameraResultKeys.ID]?.toString(),
            "facing" to raw[CameraResultKeys.FACING] as? String,
            "resolution" to resolution(raw[CameraResultKeys.WIDTH], raw[CameraResultKeys.HEIGHT]).takeIf { analyzing },
            "fps" to number(raw[CameraResultKeys.ACTUAL_FPS]).takeIf { analyzing },
            "previewMirrored" to (!closed && raw[PREVIEW_MIRRORED] == true),
            "torch" to (raw[CameraResultKeys.TORCH] == true),
            "flashMode" to raw[CameraResultKeys.FLASH_MODE] as? String,
            "zoom" to number(raw[CameraResultKeys.ZOOM_RATIO]),
            "exposure" to number(raw[CameraResultKeys.EXPOSURE_INDEX]),
            "frames" to (number(raw[CameraResultKeys.FRAMES]) ?: 0.0),
            "dropped" to dropped.toDouble(),
            "holder" to (raw[CameraResultKeys.HOLDER] as? String ?: holder),
        )
    }

    /** `session.zoomState()`. zh-CN: `session.zoomState()`. */
    fun zoomState(raw: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "ratio" to number(raw[CameraResultKeys.ZOOM_RATIO]),
        "min" to number(raw[CameraResultKeys.ZOOM_MIN]),
        "max" to number(raw[CameraResultKeys.ZOOM_MAX]),
        "linear" to number(raw[CameraResultKeys.ZOOM_LINEAR]),
    )

    /** `session.exposureState()`. zh-CN: `session.exposureState()`. */
    fun exposureState(raw: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        "index" to number(raw[CameraResultKeys.EXPOSURE_INDEX]),
        "min" to number(raw[CameraResultKeys.EXPOSURE_MIN]),
        "max" to number(raw[CameraResultKeys.EXPOSURE_MAX]),
        "step" to number(raw[CameraResultKeys.EXPOSURE_STEP]),
    )

    fun number(value: Any?): Double? = when (value) {
        is Number -> value.toDouble().takeIf { it.isFinite() }
        else -> null
    }

    private fun range(min: Any?, max: Any?): List<Double?>? {
        val low = number(min)
        val high = number(max)
        return if (low == null && high == null) null else listOf(low, high)
    }

    private fun resolution(width: Any?, height: Any?): String? {
        val w = (width as? Number)?.toInt() ?: return null
        val h = (height as? Number)?.toInt() ?: return null
        return if (w > 0 && h > 0) "${w}x$h" else null
    }

    private fun resolutions(value: Any?): List<String> = (value as? List<*>).orEmpty().mapNotNull { item ->
        when (item) {
            is String -> item.takeIf { CameraScriptOptions.parseResolution(it) != null }
            else -> null
        }
    }
}
