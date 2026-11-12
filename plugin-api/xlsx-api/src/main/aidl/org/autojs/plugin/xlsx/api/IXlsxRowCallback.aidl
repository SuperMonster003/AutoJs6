package org.autojs.plugin.xlsx.api;

import android.os.Bundle;

/**
 * Row channel of IXlsxWorkbook.streamRows. Every chunk carries KEY_CHUNK_INDEX, KEY_ROW_START, KEY_ROW_COUNT,
 * KEY_CHUNK_BYTES and the chunk itself in KEY_CHUNK_MEMORY or KEY_CHUNK_FD; the plugin keeps at most
 * XlsxContract.ROW_STREAM_WINDOW chunks unacknowledged (IXlsxWorkbook.ackRows). Exactly one of onEnd (summary with
 * KEY_ROW_COUNT) and onError ends the stream. When this Binder dies the plugin cancels the stream.
 */
oneway interface IXlsxRowCallback {
    void onRows(long opId, in Bundle chunk);

    void onEnd(long opId, in Bundle summary);

    void onError(long opId, in Bundle error);
}
