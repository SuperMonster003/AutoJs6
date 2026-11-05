package org.autojs.plugin.mediastudio.api;

import android.os.Bundle;

/**
 * Completion channel of IMediaStudioPlugin.submit. The plugin reports zero or more onProgress and then exactly one
 * onComplete or onError per task; a cancelled task ends with onError carrying MediaStudioErrorCodes.TASK_CANCELLED. Every
 * bundle stays below MediaStudioLimits.MAX_EVENT_BYTES.
 */
oneway interface IMediaStudioCallback {
    /** MediaStudioProgressKeys: PERCENT, STAGE, ETA_MILLIS and TASK_ID. */
    void onProgress(int taskId, in Bundle progress);

    /** MediaStudioResultKeys of the operation (roadmap appendix B.3), including WARNINGS. */
    void onComplete(int taskId, in Bundle result);

    /** MediaStudioContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE. */
    void onError(int taskId, in Bundle error);
}
