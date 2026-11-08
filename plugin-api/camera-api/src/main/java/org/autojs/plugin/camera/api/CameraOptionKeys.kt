package org.autojs.plugin.camera.api

/**
 * Keys of the request Bundles the host sends to the plugin (roadmap appendix B.1). The script option `resolution`
 * ("1280x720") reaches the plugin as [WIDTH] and [HEIGHT]; the script option `path` of a capture never crosses Binder:
 * the host writes the JPEG it receives (roadmap D13).
 *
 * zh-CN: 宿主发给插件的请求 Bundle 的键 (路线图附录 B.1). 脚本选项 `resolution` ("1280x720") 以 [WIDTH] 与 [HEIGHT] 传给插件;
 * 拍照的脚本选项 `path` 不过 Binder: 由宿主写出收到的 JPEG (路线图 D13).
 */
object CameraOptionKeys {

    /**
     * String, CameraContract.FACINGS; openSession, openCaptureUi; exclusive with [CAMERA_ID]. Left out together with
     * [CAMERA_ID]: the camera of the plugin's settings page (back unless changed), returned in the state keys.
     */
    const val FACING = "facing"

    /** String, an id from listCameras; openSession. */
    const val CAMERA_ID = "cameraId"

    /**
     * Int; target analysis width (startAnalysis, openSession) or capture width (capture). Left out: openSession takes the
     * plugin's settings page, startAnalysis that of openSession; the answer and the state keys return the size in effect.
     */
    const val WIDTH = "width"

    /** Int; target analysis height or capture height. */
    const val HEIGHT = "height"

    /** Int, CameraLimits.MIN_FPS..MAX_FPS; target frame rate of startAnalysis and openSession; left out like [WIDTH]. */
    const val FPS = "fps"

    /**
     * Boolean; informational for the plugin: the script wants upright frames (roadmap D19). The host turns them upright
     * itself unless the plugin did ([OUTPUT_UPRIGHT]).
     */
    const val UPRIGHT = "upright"

    /**
     * Boolean; startAnalysis (roadmap appendix D Q66 (a)): the plugin delivers the frames already turned upright (CameraX
     * `setOutputImageRotationEnabled`) and marks every frame with CameraFrameKeys.APPLIED_ROTATION_DEGREES; the host then
     * only mirrors. Left out or false: frames keep the sensor orientation. A plugin that does not know the key ignores
     * it, and its frames carry no applied rotation, so the host turns them itself.
     */
    const val OUTPUT_UPRIGHT = "outputUpright"

    /**
     * Boolean; capture: the plugin flips the JPEG horizontally through its EXIF orientation, so the host's EXIF handling
     * covers both the decoded image and the file; analysis: informational, the host mirrors frames itself.
     */
    const val MIRROR = "mirror"

    /** String, CameraContract.FLASH_MODES; openSession and capture. */
    const val FLASH_MODE = "flashMode"

    /** Int, CameraLimits.MIN_QUALITY..MAX_QUALITY; capture. */
    const val QUALITY = "quality"

    /** Float; setZoom, clamped by the plugin to the camera's zoom range. Exclusive with [ZOOM_LINEAR]. */
    const val ZOOM_RATIO = "zoomRatio"

    /** Float, 0..1; setZoom. */
    const val ZOOM_LINEAR = "zoomLinear"

    /** Int; openSession: optional initial exposure compensation index (setExposure takes it as its argument). */
    const val EXPOSURE_INDEX = "exposureIndex"

    /** Float, 0..1, normalized to the upright frame; focusAt. */
    const val FOCUS_X = "focusX"

    /** Float, 0..1; focusAt. */
    const val FOCUS_Y = "focusY"

    /** Float, (0, 1]; focusAt; default CameraLimits.DEFAULT_FOCUS_SIZE. */
    const val FOCUS_SIZE = "focusSize"

    /** Long, 0..CameraLimits.MAX_FOCUS_AUTO_CANCEL_MILLIS; focusAt. */
    const val AUTO_CANCEL_MILLIS = "autoCancelMillis"

    /** Int; startPreview: size of the Surface in pixels. */
    const val SURFACE_WIDTH = "surfaceWidth"

    /** Int; startPreview. */
    const val SURFACE_HEIGHT = "surfaceHeight"

    /** Int, android.view.Surface.ROTATION_0..ROTATION_270; startPreview: display rotation of the Surface. */
    const val SURFACE_ROTATION = "surfaceRotation"

    /**
     * String, at most CameraLimits.MAX_HOLDER_LABEL_CHARS; openSession: who holds the session (the script path). The
     * plugin answers it as CameraResultKeys.HOLDER of CAMERA_BUSY and shows it on its viewfinder (appendix D Q7).
     */
    const val HOLDER_LABEL = "holderLabel"
}
