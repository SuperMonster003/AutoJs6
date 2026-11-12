package org.autojs.plugin.xlsx.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.xlsx.api.IXlsxProgressCallback;
import org.autojs.plugin.xlsx.api.IXlsxViewerCallback;
import org.autojs.plugin.xlsx.api.IXlsxViewerSession;
import org.autojs.plugin.xlsx.api.IXlsxWorkbook;
import org.autojs.plugin.xlsx.api.IXlsxWriter;

/**
 * Entry point of the spreadsheet plugin (contract version 1). Transaction codes follow the declaration order, so methods
 * may only ever be appended.
 *
 * Methods that do not answer with a Bundle report failures as IllegalArgumentException or IllegalStateException whose
 * message starts with an XlsxErrorCodes code followed by ": " (see XlsxErrorCodes.encode); Bundle answers carry
 * XlsxContract.KEY_ERROR_CODE instead. Every request and options Bundle carries KEY_CONTRACT_VERSION and stays below
 * XlsxContract.MAX_OPTIONS_BYTES.
 *
 * Descriptors passed in are owned by the host and closed by the host after the call returns; the plugin duplicates any it
 * keeps. Input descriptors are opened read-only, output descriptors are created empty for writing by the host, and the
 * plugin flushes an output before it reports completion. There is no default timeout: an operation ends by completing,
 * by cancel, or by the death of its callback Binder.
 */
interface IXlsxPlugin {
    /** Identity, version and capabilities of the plugin; never null. */
    PluginInfo getInfo();

    /** Live capability bundle keyed by XlsxCapabilityKeys; may be null when the plugin has nothing to add. */
    Bundle getCapabilities();

    /**
     * Opens a workbook (KEY_DISPLAY_NAME, KEY_SOURCE_FORMAT, KEY_MODE, KEY_PASSWORD, KEY_ENCODING, KEY_DELIMITER,
     * KEY_PARSE_NUMBERS, KEY_PARSE_BOOLEANS). The handle lives until close or until the host unbinds.
     */
    IXlsxWorkbook open(in ParcelFileDescriptor source, in Bundle options);

    /** Creates an empty in-memory workbook of KEY_FORMAT; IXlsxWorkbook.save writes it out. */
    IXlsxWorkbook create(in Bundle options);

    /** Creates a streaming writer into the output descriptor (KEY_FORMAT, KEY_ENCODING, KEY_DELIMITER, KEY_BOM). */
    IXlsxWriter createWriter(in ParcelFileDescriptor output, in Bundle options);

    /**
     * Starts one of XlsxOps.RUN (KEY_OP) over the inputs and outputs and returns its operation id at once; the callback
     * reports progress and the result. Unfinished outputs are deleted (truncated) on failure and cancellation.
     */
    long run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback);

    /** Cancels an operation of any handle; it ends with onError(CANCELLED). Unknown or finished ids are ignored. */
    void cancel(long opId);

    /**
     * Opens a viewer session: the plugin mints a random token, pre-opens the source (a workbook descriptor, or null with
     * KEY_SOURCE_KIND rows followed by IXlsxViewerSession.update calls) and returns the session whose getState carries
     * KEY_TOKEN. The host then starts the viewer Activity itself with XlsxActions.VIEWER_ACTIVITY_ACTION and the token as
     * its only extra (two-step launch); a session not claimed within XlsxContract.VIEWER_CLAIM_TIMEOUT_MS closes with
     * REASON_TIMEOUT. Opening a new session replaces the previous one (REASON_REPLACED).
     */
    IXlsxViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IXlsxViewerCallback callback);
}
