package org.autojs.plugin.xlsx.api;

import android.os.Bundle;

/**
 * Completion channel of an asynchronous operation (run, split, save, writer close). Exactly one of onComplete and onError
 * ends an operation; onProgress calls come before it, at most one per XlsxContract.PROGRESS_THROTTLE_MS. A progress bundle
 * carries KEY_PERCENT, KEY_STAGE, KEY_CURRENT and KEY_TOTAL; a result bundle carries KEY_RESULT (and KEY_REMOVED for a
 * dedupe); an error bundle carries KEY_ERROR_CODE and KEY_ERROR_MESSAGE. When this Binder dies the plugin cancels the
 * operation and deletes its unfinished outputs.
 */
oneway interface IXlsxProgressCallback {
    void onProgress(long opId, in Bundle progress);

    void onComplete(long opId, in Bundle result);

    void onError(long opId, in Bundle error);
}
