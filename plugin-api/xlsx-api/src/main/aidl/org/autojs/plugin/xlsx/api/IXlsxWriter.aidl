package org.autojs.plugin.xlsx.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.xlsx.api.IXlsxProgressCallback;

/**
 * Streaming writer created by IXlsxPlugin.createWriter (SXSSF for xlsx, direct text for csv and tsv; roadmap D7).
 * Transaction codes follow the declaration order, so methods may only ever be appended.
 */
interface IXlsxWriter {
    /**
     * Starts a sheet: KEY_NAME, KEY_HEADER (false: no header row, appendix D Q12 (b)), KEY_HEADER_NAMES, KEY_COLUMN_WIDTHS,
     * KEY_FREEZE, KEY_AUTO_FILTER. A csv target allows one sheet.
     */
    Bundle addSheet(in Bundle options);

    /**
     * Appends one row chunk to the current sheet: the chunk travels in KEY_CHUNK_MEMORY, or in the descriptor at offset 0
     * (owned and closed by the host); KEY_STYLE_ID or KEY_STYLE styles the rows. Answers KEY_ROW_COUNT, the rows written so far.
     */
    Bundle addRows(in Bundle request, in ParcelFileDescriptor input);

    /** Finishes the output; the result bundle of the callback carries KEY_RESULT. Returns the operation id. */
    long close(in Bundle request, IXlsxProgressCallback callback);

    /** Discards the output and releases the writer. */
    void abort();
}
