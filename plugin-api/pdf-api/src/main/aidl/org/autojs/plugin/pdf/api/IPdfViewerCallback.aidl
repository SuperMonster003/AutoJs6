package org.autojs.plugin.pdf.api;

import android.os.Bundle;

/**
 * Event channel registered with IPdfPlugin.openViewer (roadmap D21). The token names the session, so the host drops
 * events of a session it no longer tracks. Bundles stay below PdfContract.MAX_EVENT_BYTES.
 */
oneway interface IPdfViewerCallback {
    /** The visible page changed: PdfContract.KEY_PAGE and KEY_PAGE_COUNT. */
    void onPage(String token, in Bundle event);

    /** The session ended; reason is one of the PdfContract.REASON_* names. No event follows. */
    void onClosed(String token, String reason);
}
