package org.autojs.plugin.pdf.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.pdf.api.IPdfDocument;
import org.autojs.plugin.pdf.api.IPdfProgressCallback;
import org.autojs.plugin.pdf.api.IPdfViewerCallback;
import org.autojs.plugin.pdf.api.IPdfViewerSession;

/**
 * Entry point of the PDF plugin (contract versions 1 and 2, 3-Paper PDF roadmap D27, D28, D58, appendix C). Transaction
 * codes follow the declaration order, so methods may only ever be appended (PdfAidlOrderTest).
 *
 * Requests and answers are Bundles keyed by PdfContract; every request and answer carries
 * PdfContract.KEY_CONTRACT_VERSION, and a reader ignores keys it does not know, so later contract versions can append
 * optional keys. A Bundle answer reports failure through PdfContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE; the other
 * methods throw IllegalArgumentException or IllegalStateException whose message starts with a PdfErrorCodes code
 * followed by ": " (PdfErrorCodes.encode).
 *
 * File descriptors: inputs are read-only descriptors of regular files the host opened from script paths; outputs are
 * writable descriptors of empty files the host created (roadmap D7). The host owns every descriptor it passes and closes
 * it after the call returns, so the plugin duplicates a descriptor it still needs afterwards. The plugin flushes and
 * closes its copy of an output before it reports completion; the host deletes the outputs of a failed or cancelled
 * operation.
 */
interface IPdfPlugin {
    /** Identity, version and advertised capabilities of the plugin; never null. */
    PluginInfo getInfo();

    /** Live capability bundle keyed by PdfCapabilityKeys; never null. */
    Bundle getCapabilities();

    /**
     * Opens one document (PdfContract.KEY_DISPLAY_NAME, KEY_PASSWORD). The source must be seekable; the plugin
     * duplicates it before returning. Fails with PASSWORD_REQUIRED, WRONG_PASSWORD, INVALID_PDF or LIMIT_EXCEEDED when
     * the plugin already keeps PdfContract.MAX_DOCUMENTS_PER_HOST documents of this host open.
     */
    IPdfDocument open(in ParcelFileDescriptor source, in Bundle options);

    /**
     * Starts one operation of PdfOps.RUN_OPS (PdfContract.KEY_OP; version 1: merge, fromImages, fromText, fromHtml,
     * encrypt, decrypt; version 2 appends fillForm, stamp, addTextLayer, compress, setInfo, setOutline, whose second
     * input is the JSON payload except for compress) and returns its id (> 0). An operation of a version above the one
     * the request carries is UNSUPPORTED (PdfOps.isAvailable). The plugin duplicates the inputs and the output before
     * returning; the callback then receives zero or more onProgress and exactly one onComplete or onError. A request
     * the plugin refuses up front throws instead (INVALID_ARGUMENT, LIMIT_EXCEEDED, UNSUPPORTED). When the callback
     * Binder dies the plugin cancels the operation (roadmap D28). There is no default timeout (appendix D Q7).
     */
    int run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor output, IPdfProgressCallback callback);

    /**
     * Cancels an operation started by run, IPdfDocument.split or IPdfDocument.save; false when the id is unknown or the
     * operation already ended. A cancelled operation ends with onError carrying CANCELLED.
     */
    boolean cancel(int opId);

    /**
     * Opens a viewer session (PdfContract.KEY_DISPLAY_NAME, KEY_PASSWORD, KEY_PAGE, KEY_KEYWORD): the plugin duplicates
     * the source, mints a random token and returns the session whose getState carries PdfContract.KEY_TOKEN. The host
     * then starts the viewer Activity itself with PdfActions.VIEWER_ACTIVITY_ACTION and the token as its only extra
     * (two-step launch); a session not claimed within PdfContract.VIEWER_CLAIM_TIMEOUT_MS closes with
     * PdfContract.REASON_TIMEOUT. A second session replaces the first, which closes with PdfContract.REASON_REPLACED.
     */
    IPdfViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IPdfViewerCallback callback);
}
