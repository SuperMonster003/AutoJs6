package org.autojs.plugin.camera.api;

import android.os.Bundle;
import android.view.Surface;
import org.autojs.plugin.camera.api.ICameraCaptureCallback;
import org.autojs.plugin.camera.api.ICameraFrameCallback;

/**
 * One exclusive camera session (ICameraPlugin.openSession). Preview, analysis and capture may run together (roadmap
 * D17). Every method except releaseFrame answers a Bundle with CameraContract.KEY_CONTRACT_VERSION and, on failure,
 * KEY_ERROR_CODE; after close every method answers SESSION_CLOSED. Transaction codes follow the declaration order
 * (CameraAidlOrderTest).
 */
interface ICameraSession {
    /** Shows the preview on surface (CameraOptionKeys SURFACE_WIDTH, SURFACE_HEIGHT, SURFACE_ROTATION); replaces an earlier surface. */
    Bundle startPreview(in Surface surface, in Bundle options);

    /** Stops the preview; the host calls it before the surface is destroyed. Idempotent. */
    Bundle stopPreview();

    /**
     * Starts frame analysis (CameraOptionKeys WIDTH, HEIGHT, FPS); the answer carries CameraResultKeys BUFFERS (API 27+),
     * WIDTH, HEIGHT, ROW_STRIDE, FORMAT and ACTUAL_FPS. Frames arrive through callback (appendix C). A second call
     * restarts the analysis with new buffers.
     */
    Bundle startAnalysis(in Bundle options, in ICameraFrameCallback callback);

    /** Stops the analysis, reports the drops through onDropped and closes the buffers. Idempotent. */
    Bundle stopAnalysis();

    /** Returns the frame block (bufferIndex, seq) to the plugin; a stale pair is ignored. */
    oneway void releaseFrame(int bufferIndex, long seq);

    /**
     * Takes a picture (CameraOptionKeys WIDTH, HEIGHT, QUALITY, FLASH_MODE, MIRROR); the answer only tells whether the
     * capture started, the JPEG arrives through callback within CameraLimits.CAPTURE_TIMEOUT_MILLIS.
     */
    Bundle capture(in Bundle options, in ICameraCaptureCallback callback);

    /** UNSUPPORTED when the camera has no flash unit. */
    Bundle setTorch(boolean enabled);

    /** mode is one of CameraContract.FLASH_MODES. */
    Bundle setFlashMode(String mode);

    /** CameraOptionKeys ZOOM_RATIO or ZOOM_LINEAR; the answer carries the applied CameraResultKeys ZOOM_RATIO and ZOOM_LINEAR. */
    Bundle setZoom(in Bundle request);

    /** Exposure compensation index, clamped to the camera range; the answer carries CameraResultKeys.EXPOSURE_INDEX. */
    Bundle setExposure(int index);

    /** CameraOptionKeys FOCUS_X, FOCUS_Y, FOCUS_SIZE, AUTO_CANCEL_MILLIS; synchronous, at most CameraLimits.FOCUS_TIMEOUT_MILLIS; CameraResultKeys.FOCUSED. */
    Bundle focusAt(in Bundle request);

    /** Current state (CameraResultKeys STATE, PREVIEWING, ANALYZING, ID, FACING, WIDTH, HEIGHT, ACTUAL_FPS, TORCH, ...). */
    Bundle getState();

    /** Closes the session, the camera and the foreground service; onClosed follows with CLOSE_REASON_HOST or SCRIPT. Idempotent. */
    Bundle close();
}
