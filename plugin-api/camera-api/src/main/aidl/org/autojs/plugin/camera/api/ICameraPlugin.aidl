package org.autojs.plugin.camera.api;

import android.os.Bundle;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.camera.api.ICameraCaptureCallback;
import org.autojs.plugin.camera.api.ICameraSessionCallback;

/**
 * Entry point of the camera plugin (contract version 1, docs/dev/camera-plugin-protocol-v1.md). Transaction codes
 * follow the declaration order, so methods may only ever be appended (CameraAidlOrderTest). Every method answers a
 * Bundle with CameraContract.KEY_CONTRACT_VERSION; a failure is CameraContract.KEY_ERROR_CODE plus KEY_ERROR_MESSAGE,
 * never an exception across Binder. Only one session exists per plugin process (roadmap D17).
 */
interface ICameraPlugin {
    /** Identity, version and capabilities of the plugin; never null. */
    PluginInfo getInfo();

    /** Live capability bundle keyed by CameraCapabilityKeys; never null. */
    Bundle getCapabilities();

    /** CameraResultKeys.CAMERAS (at most CameraLimits.MAX_CAMERAS); PERMISSION_DENIED without the camera permission. */
    Bundle listCameras();

    /**
     * Opens the camera exclusively (CameraOptionKeys FACING or CAMERA_ID, FLASH_MODE, HOLDER_LABEL). The answer carries
     * CameraResultKeys.SESSION or an error (CAMERA_BUSY with HOLDER, PERMISSION_DENIED, CAMERA_UNAVAILABLE,
     * CAMERA_DISABLED). The plugin links to the death of callback and closes the session when the host dies.
     */
    Bundle openSession(in Bundle request, in ICameraSessionCallback callback);

    /**
     * Starts the plugin viewfinder (roadmap D15, D31); the answer only tells whether it started. The picture arrives
     * through callback.onCaptured; a user cancel is callback.onError with CANCELLED. Needs a visible host
     * (UI_REQUIRES_FOREGROUND).
     */
    Bundle openCaptureUi(in Bundle request, in ICameraCaptureCallback callback);

    /**
     * Starts the plugin permission screen; CameraResultKeys.LAUNCHED. The host reads the result from getCapabilities
     * afterwards. Needs a visible host (UI_REQUIRES_FOREGROUND).
     */
    Bundle requestPermission(in Bundle request);
}
