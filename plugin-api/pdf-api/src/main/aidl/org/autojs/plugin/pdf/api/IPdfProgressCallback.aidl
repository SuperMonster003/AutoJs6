package org.autojs.plugin.pdf.api;

import android.os.Bundle;

/**
 * Completion channel of IPdfPlugin.run, IPdfDocument.split and IPdfDocument.save (roadmap D11). The plugin reports zero
 * or more onProgress, at most one per PdfContract.PROGRESS_THROTTLE_MS, and then exactly one onComplete or onError per
 * operation; a cancelled operation ends with onError carrying CANCELLED. Every bundle carries
 * PdfContract.KEY_CONTRACT_VERSION and stays below PdfContract.MAX_EVENT_BYTES.
 */
oneway interface IPdfProgressCallback {
    /** PdfContract.KEY_OP, KEY_PERCENT, KEY_STAGE, KEY_CURRENT and KEY_TOTAL. */
    void onProgress(int opId, in Bundle progress);

    /** KEY_PAGE_COUNT, KEY_SIZE_BYTES and KEY_WARNINGS; split adds KEY_ITEMS (index, pageCount, sizeBytes). */
    void onComplete(int opId, in Bundle result);

    /** PdfContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE. */
    void onError(int opId, in Bundle error);
}
