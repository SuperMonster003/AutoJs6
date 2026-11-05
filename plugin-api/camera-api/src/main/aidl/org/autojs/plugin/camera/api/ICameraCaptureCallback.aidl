package org.autojs.plugin.camera.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

/**
 * Result channel of one capture (ICameraSession.capture or ICameraPlugin.openCaptureUi). The plugin calls exactly one
 * of the two methods once.
 */
oneway interface ICameraCaptureCallback {
    /**
     * jpeg is a read-only descriptor of an already deleted file (roadmap D45) holding the JPEG with its EXIF
     * orientation; the host owns it and closes it. meta: CameraResultKeys BYTE_COUNT, WIDTH, HEIGHT,
     * ROTATION_DEGREES, MIRRORED, FACING.
     */
    void onCaptured(in ParcelFileDescriptor jpeg, in Bundle meta);

    /** CameraContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE; CANCELLED when the user closed the viewfinder. */
    void onError(in Bundle error);
}
