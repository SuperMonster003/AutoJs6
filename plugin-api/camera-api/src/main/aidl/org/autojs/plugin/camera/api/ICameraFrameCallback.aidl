package org.autojs.plugin.camera.api;

import android.os.Bundle;

/**
 * Frame channel of ICameraSession.startAnalysis (roadmap D26, appendix C). The plugin calls it from its analyzer
 * thread; a oneway Binder delivers the calls in order. The host must answer every onFrame with releaseFrame.
 */
oneway interface ICameraFrameCallback {
    /** CameraFrameKeys SEQ, BUFFER_INDEX, WIDTH, HEIGHT, ROTATION_DEGREES, TIMESTAMP_NANOS, FACING and, below API 27, FRAME_FD. */
    void onFrame(in Bundle frame);

    /** CameraFrameKeys DROPPED_COUNT and LAST_SEQ; every CameraLimits.DROPPED_REPORT_INTERVAL drops and at stopAnalysis. */
    void onDropped(in Bundle info);
}
