package org.autojs.plugin.xlsx.api;

import android.os.Bundle;

/**
 * Event channel registered with IXlsxPlugin.openViewer. onSelect carries KEY_SHEET, KEY_ROW, KEY_COL and KEY_VALUES (only
 * when the session is selectable); onClosed is the last call of a session and carries one of XlsxContract.REASONS.
 */
oneway interface IXlsxViewerCallback {
    void onSelect(String token, in Bundle event);

    void onClosed(String token, String reason);
}
