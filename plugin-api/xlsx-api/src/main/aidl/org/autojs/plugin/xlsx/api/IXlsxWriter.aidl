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

    // Contract version 2 (3-Tally Sheet roadmap D243, D251): appended only. A contract 1 plugin answers it with an empty
    // reply, so the host calls it only with a version 2 plugin that reports the feature writerCharts.

    /** Adds the chart of KEY_CHART to the current sheet; answers KEY_INDEX and KEY_NAME. */
    Bundle addChart(in Bundle request);
}
