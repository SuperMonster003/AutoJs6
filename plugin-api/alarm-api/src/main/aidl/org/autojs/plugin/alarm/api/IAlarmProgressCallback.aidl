package org.autojs.plugin.alarm.api;

import android.os.Bundle;

/**
 * Completion channel of the operations that return an operation id (refreshHolidays). The plugin reports zero or more
 * onProgress and then exactly one onCompleted or onFailed; a cancelled operation fails with
 * AlarmErrorCodes.SESSION_CLOSED.
 */
oneway interface IAlarmProgressCallback {
    /** done and total in bytes; total may be 0 when unknown. */
    void onProgress(int opId, long done, long total);

    /** The result keys of the operation (AlarmResultKeys.HOLIDAY_INFO). */
    void onCompleted(int opId, in Bundle result);

    /** AlarmContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE. */
    void onFailed(int opId, in Bundle error);
}
