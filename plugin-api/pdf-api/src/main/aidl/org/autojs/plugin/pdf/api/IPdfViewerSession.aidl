package org.autojs.plugin.pdf.api;

import android.os.Bundle;

/**
 * A viewer session opened by IPdfPlugin.openViewer (contract version 1, roadmap D21, D23). Calls after the session
 * closed throw an encoded SESSION_CLOSED.
 */
interface IPdfViewerSession {
    /** PdfContract.KEY_TOKEN, KEY_PAGE, KEY_PAGE_COUNT, KEY_ZOOM and KEY_VISIBLE. */
    Bundle getState();

    /** Moves the viewer to a page counted from 1; PAGE_OUT_OF_RANGE outside 1..pageCount. */
    void goTo(int page);

    /**
     * Ends the session. With finish false the viewer stays open and only stops sending events to the host (roadmap
     * D23); with finish true the viewer Activity finishes and the callback receives onClosed with REASON_FINISHED.
     */
    void close(boolean finish);
}
