package org.autojs.plugin.xlsx.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

/**
 * Viewer session opened by IXlsxPlugin.openViewer. Transaction codes follow the declaration order, so methods may only ever
 * be appended. Calls on a closed session answer or throw SESSION_CLOSED.
 */
interface IXlsxViewerSession {
    /** KEY_TOKEN, KEY_VISIBLE, KEY_SHEET, KEY_ROW, KEY_COL, KEY_ROWS and KEY_COLS. */
    Bundle getState();

    /**
     * Replaces the content. With KEY_SOURCE_KIND file the descriptor is the new workbook (owned and closed by the host);
     * with KEY_SOURCE_KIND rows the request carries one row chunk (KEY_CHUNK_INDEX 0 replaces, later indexes append) in
     * KEY_CHUNK_MEMORY, or in the descriptor at offset 0 when the host cannot use shared memory.
     */
    Bundle update(in Bundle request, in ParcelFileDescriptor source);

    /** Scrolls to and selects KEY_ROW (1-based). */
    void select(in Bundle request);

    /** Closes the session; KEY_FINISH also finishes the viewer Activity. onClosed follows with REASON_FINISHED. */
    void close(in Bundle options);
}
