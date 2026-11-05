package org.autojs.plugin.camera.api;

import android.os.Bundle;

/**
 * Event channel of a session (ICameraPlugin.openSession). A oneway Binder delivers the calls in order; onClosed comes
 * exactly once and last.
 */
oneway interface ICameraSessionCallback {
    /** The state Bundle of ICameraSession.getState after a change (ready, preview, analysis, torch, zoom, ...). */
    void onStateChanged(in Bundle state);

    /** CameraContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE of a failure that does not end the session. */
    void onError(in Bundle error);

    /**
     * CameraResultKeys.REASON (CameraContract.CLOSE_REASONS) and HOLDER; KEY_ERROR_CODE and KEY_ERROR_MESSAGE when the
     * reason is CLOSE_REASON_ERROR. CLOSE_REASON_PLUGIN_UI asks the host to stop the holding script (appendix D Q7).
     */
    void onClosed(in Bundle reason);
}
