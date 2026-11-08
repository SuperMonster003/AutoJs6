package org.autojs.autojs.core.plugin.camera

import android.os.Bundle
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraOptionKeys

/**
 * The checked requests of the camera client (`docs/dev/camera-plugin-protocol-v1.md`, "Per method"): the host checks
 * every argument before a transaction (3-Prism Camera roadmap D24), so a script error never reaches the plugin.
 * `validated` is pure Kotlin and throws `INVALID_ARGUMENT` with the bound as `limit` where one applies; `toBundle`
 * stamps the agreed contract version.
 * zh-CN: 相机客户端经检查的请求 (协议文档 "Per method" 一节): 宿主在任何事务之前检查全部参数 (3-Prism Camera 路线图 D24), 脚本错误不会到达插件.
 * `validated` 为纯 Kotlin, 抛出 `INVALID_ARGUMENT`, 有上下限时以 `limit` 携带; `toBundle` 写入商定的契约版本.
 */
data class CameraOpenRequest(
    val facing: String? = null,
    val cameraId: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val flashMode: String? = null,
    val exposureIndex: Int? = null,
    val holderLabel: String? = null,
) {

    /** This request checked, with [holderLabel] cut to [CameraLimits.MAX_HOLDER_LABEL_CHARS]. zh-CN: 经检查的本请求, [holderLabel] 截断到 [CameraLimits.MAX_HOLDER_LABEL_CHARS]. */
    fun validated(): CameraOpenRequest {
        CameraRequestChecks.lens(facing, cameraId)
        CameraRequestChecks.analysisSize(width, height)
        CameraRequestChecks.fps(fps)
        CameraRequestChecks.flashMode(flashMode)
        return copy(holderLabel = holderLabel?.let { CameraErrorMapper.truncateChars(it, CameraLimits.MAX_HOLDER_LABEL_CHARS) })
    }

    internal fun toBundle(contractVersion: Int): Bundle = CameraBundles.request(contractVersion) {
        facing?.let { putString(CameraOptionKeys.FACING, it) }
        cameraId?.let { putString(CameraOptionKeys.CAMERA_ID, it) }
        width?.let { putInt(CameraOptionKeys.WIDTH, it) }
        height?.let { putInt(CameraOptionKeys.HEIGHT, it) }
        fps?.let { putInt(CameraOptionKeys.FPS, it) }
        flashMode?.let { putString(CameraOptionKeys.FLASH_MODE, it) }
        exposureIndex?.let { putInt(CameraOptionKeys.EXPOSURE_INDEX, it) }
        holderLabel?.let { putString(CameraOptionKeys.HOLDER_LABEL, it) }
    }
}

/**
 * `startAnalysis`: the target size and frame rate, plus how the host hands frames to the script ([upright], [mirror];
 * both also sent to the plugin as information). A null size or frame rate is not sent: the plugin takes that of the
 * session, then its own settings, and the answer carries the size it chose (3-Prism Camera roadmap Q41 (b)).
 * zh-CN: `startAnalysis`: 目标尺寸与帧率, 以及宿主交给脚本的帧形态 ([upright], [mirror]; 两者也作为信息发送给插件). 尺寸或帧率为 null 时不发送:
 * 插件先取会话的值, 再取自身设置, 应答携带它选定的尺寸 (3-Prism Camera 路线图 Q41 (b)).
 */
data class CameraAnalysisRequest(
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val upright: Boolean = true,
    val mirror: Boolean = false,
    val pluginUpright: Boolean = true,
) {

    fun validated(): CameraAnalysisRequest = also {
        CameraRequestChecks.analysisSize(width, height)
        CameraRequestChecks.fps(fps)
    }

    /**
     * The `startAnalysis` request. Upright frames ask the plugin to turn them itself (`outputUpright`, roadmap appendix D
     * Q66 (a)): the turn costs CameraX's native conversion almost nothing, while the host's copy on a slow core took
     * most of the frame time; [pluginUpright] false (device timings only) keeps the turn on the host. A plugin that does
     * not know the key ignores it and the host turns its frames as before.
     * zh-CN: `startAnalysis` 请求. 要旋正的帧请插件自行旋转 (`outputUpright`, 路线图附录 D Q66 (a)): 旋转在 CameraX 的原生转换里几乎不花时间, 而宿主在小核上
     * 的拷贝占了大部分帧时间; [pluginUpright] 为 false (只用于设备计时) 时仍由宿主旋转. 不认识该键的插件忽略它, 宿主照旧旋正其帧.
     */
    internal fun toBundle(contractVersion: Int): Bundle = CameraBundles.request(contractVersion) {
        width?.let { putInt(CameraOptionKeys.WIDTH, it) }
        height?.let { putInt(CameraOptionKeys.HEIGHT, it) }
        fps?.let { putInt(CameraOptionKeys.FPS, it) }
        putBoolean(CameraOptionKeys.UPRIGHT, upright)
        putBoolean(CameraOptionKeys.OUTPUT_UPRIGHT, upright && pluginUpright)
        putBoolean(CameraOptionKeys.MIRROR, mirror)
    }
}

/**
 * `capture` of a session and the viewfinder of `openCaptureUi` ([facing] and [cameraId] apply to the viewfinder
 * only). [path] stays with the host (roadmap D13) and is never sent.
 * zh-CN: 会话的 `capture` 与 `openCaptureUi` 的取景页 ([facing] 与 [cameraId] 只用于取景页). [path] 留在宿主 (路线图 D13), 从不发送.
 */
data class CameraCaptureRequest(
    val quality: Int = CameraLimits.DEFAULT_QUALITY,
    val flashMode: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val mirror: Boolean = false,
    val path: java.io.File? = null,
    val facing: String? = null,
    val cameraId: String? = null,
) {

    fun validated(): CameraCaptureRequest = also {
        if (quality !in CameraLimits.MIN_QUALITY..CameraLimits.MAX_QUALITY) {
            throw CameraRequestChecks.invalid("quality $quality is outside ${CameraLimits.MIN_QUALITY} - ${CameraLimits.MAX_QUALITY}", CameraLimits.MAX_QUALITY.toLong())
        }
        CameraRequestChecks.flashMode(flashMode)
        CameraRequestChecks.lens(facing, cameraId)
        if ((width == null) != (height == null)) throw CameraRequestChecks.invalid("width and height of a capture go together")
        if (width != null && height != null && (width <= 0 || height <= 0)) throw CameraRequestChecks.invalid("capture size ${width}x$height is not positive")
        if (path != null && path.isDirectory) throw CameraRequestChecks.invalid("path ${path.path} is a directory")
    }

    internal fun toBundle(contractVersion: Int, viewfinder: Boolean): Bundle = CameraBundles.request(contractVersion) {
        putInt(CameraOptionKeys.QUALITY, quality)
        flashMode?.let { putString(CameraOptionKeys.FLASH_MODE, it) }
        width?.let { putInt(CameraOptionKeys.WIDTH, it) }
        height?.let { putInt(CameraOptionKeys.HEIGHT, it) }
        putBoolean(CameraOptionKeys.MIRROR, mirror)
        if (viewfinder) {
            facing?.let { putString(CameraOptionKeys.FACING, it) }
            cameraId?.let { putString(CameraOptionKeys.CAMERA_ID, it) }
        }
    }
}

/**
 * `focusAt`: a point of the upright frame (0 - 1 each), the size of the metering region and when the point is dropped
 * again (0 keeps it).
 * zh-CN: `focusAt`: 旋正画面中的一点 (各为 0 - 1), 测光区域大小, 以及多久后取消该点 (0 表示保持).
 */
data class CameraFocusRequest(
    val x: Float,
    val y: Float,
    val size: Float = CameraLimits.DEFAULT_FOCUS_SIZE,
    val autoCancelMillis: Long = CameraLimits.DEFAULT_FOCUS_AUTO_CANCEL_MILLIS,
) {

    fun validated(): CameraFocusRequest = also {
        if (!(x in 0f..1f) || !(y in 0f..1f)) throw CameraRequestChecks.invalid("focus point ($x, $y) is outside 0 - 1")
        if (!(size > 0f && size <= 1f)) throw CameraRequestChecks.invalid("focus size $size is outside 0 - 1")
        if (autoCancelMillis !in 0..CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS) {
            throw CameraRequestChecks.invalid("autoCancelMillis $autoCancelMillis is outside 0 - ${CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS}", CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS)
        }
    }

    internal fun toBundle(contractVersion: Int): Bundle = CameraBundles.request(contractVersion) {
        putFloat(CameraOptionKeys.FOCUS_X, x)
        putFloat(CameraOptionKeys.FOCUS_Y, y)
        putFloat(CameraOptionKeys.FOCUS_SIZE, size)
        putLong(CameraOptionKeys.AUTO_CANCEL_MILLIS, autoCancelMillis)
    }
}

/** The shared argument checks. zh-CN: 共用的参数检查. */
internal object CameraRequestChecks {

    fun invalid(message: String, limit: Long? = null): CameraPluginException =
        CameraErrorMapper.failure(CameraErrorCodes.INVALID_ARGUMENT, message, limit = limit)

    /** `facing` and `cameraId` exclude each other (roadmap appendix A.2). zh-CN: `facing` 与 `cameraId` 二选一 (路线图附录 A.2). */
    fun lens(facing: String?, cameraId: String?) {
        if (facing != null && cameraId != null) throw invalid("facing and id exclude each other")
        if (facing != null && facing !in CameraContract.FACINGS) throw invalid("facing \"$facing\" is not one of ${CameraContract.FACINGS.joinToString()}")
        if (cameraId != null && cameraId.isBlank()) throw invalid("camera id is blank")
    }

    fun analysisSize(width: Int?, height: Int?) {
        if (width == null && height == null) return
        if (width == null || height == null) throw invalid("width and height of the analysis go together")
        if (width !in CameraLimits.MIN_ANALYSIS_WIDTH..CameraLimits.MAX_ANALYSIS_WIDTH || height !in CameraLimits.MIN_ANALYSIS_HEIGHT..CameraLimits.MAX_ANALYSIS_HEIGHT) {
            throw invalid(
                "analysis size ${width}x$height is outside ${CameraLimits.MIN_ANALYSIS_WIDTH}x${CameraLimits.MIN_ANALYSIS_HEIGHT} - " +
                    "${CameraLimits.MAX_ANALYSIS_WIDTH}x${CameraLimits.MAX_ANALYSIS_HEIGHT}",
                CameraLimits.MAX_FRAME_BYTES.toLong(),
            )
        }
    }

    fun fps(fps: Int?) {
        if (fps != null && fps !in CameraLimits.MIN_FPS..CameraLimits.MAX_FPS) {
            throw invalid("fps $fps is outside ${CameraLimits.MIN_FPS} - ${CameraLimits.MAX_FPS}", CameraLimits.MAX_FPS.toLong())
        }
    }

    fun flashMode(mode: String?) {
        if (mode != null && mode !in CameraContract.FLASH_MODES) throw invalid("flash mode \"$mode\" is not one of ${CameraContract.FLASH_MODES.joinToString()}")
    }
}
