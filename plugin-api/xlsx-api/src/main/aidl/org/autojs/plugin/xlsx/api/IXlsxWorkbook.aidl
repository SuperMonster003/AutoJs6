package org.autojs.plugin.xlsx.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.xlsx.api.IXlsxProgressCallback;
import org.autojs.plugin.xlsx.api.IXlsxRowCallback;

/**
 * Workbook handle opened by IXlsxPlugin.open or IXlsxPlugin.create. Transaction codes follow the declaration order, so
 * methods may only ever be appended. Calls on one workbook run one at a time; a streamed workbook (MODE_STREAM) answers
 * every write with READ_ONLY. Requests that address a sheet carry KEY_SHEET or KEY_SHEET_INDEX.
 */
interface IXlsxWorkbook {
    /** KEY_INFO: the workbook document (format, mode, sheets, encryption, csv encoding and delimiter, date system). */
    Bundle getInfo();

    /** KEY_SHEET_INFO: dimension, rows, cols, hidden, merges and freeze of one sheet. */
    Bundle getSheetInfo(in Bundle request);

    /**
     * Reads one chunk of rows (KEY_RANGE, KEY_FROM, KEY_TO, KEY_HEADER, KEY_CELLS, KEY_FORMATTED, KEY_BLANK_ROWS, KEY_TRIM,
     * KEY_LIMIT). With KEY_SHARED_MEMORY the chunk comes back in KEY_CHUNK_MEMORY; otherwise the plugin writes it at offset
     * 0 of the fallback descriptor. A chunk cut short at XlsxContract.ROW_CHUNK_ROWS or ROW_CHUNK_BYTES carries
     * KEY_HAS_MORE and KEY_NEXT_ROW.
     */
    Bundle readRows(in Bundle request, in ParcelFileDescriptor fallbackOutput);

    /** Streams rows in chunks of KEY_BATCH rows through the callback; returns the operation id. */
    long streamRows(in Bundle request, IXlsxRowCallback callback);

    /** Acknowledges a streamed chunk so the plugin may send more (flow control, XlsxContract.ROW_STREAM_WINDOW). */
    void ackRows(long opId, int chunkIndex);

    /** KEY_VALUE of KEY_REF (a CellDetail document with KEY_CELLS). */
    Bundle getCell(in Bundle request);

    /** KEY_RESULTS for KEY_KEYWORD (KEY_REGEX, KEY_CASE_SENSITIVE, KEY_RANGE, KEY_OFFSET, KEY_LIMIT). */
    Bundle find(in Bundle request);

    /**
     * Writes one row chunk from KEY_ROW_START (in KEY_CHUNK_MEMORY or the input descriptor at offset 0). The last chunk of a
     * sheet may carry XlsxContract.WRITE_LAYOUT_KEYS with KEY_FROM and KEY_HAS_HEADER; the plugin applies them after the rows.
     */
    Bundle writeRows(in Bundle request, in ParcelFileDescriptor input);

    /** Sets the cells of KEY_ENTRIES. */
    Bundle setCells(in Bundle request);

    /** Registers KEY_STYLE and answers KEY_STYLE_ID; with KEY_RANGE, applies KEY_STYLE or KEY_STYLE_ID to the range. */
    Bundle setStyles(in Bundle request);

    /** Applies one of XlsxContract.PROPS (KEY_PROP). */
    Bundle setSheetProps(in Bundle request);

    /** Anchors an image (png, jpeg) at KEY_ANCHOR_FROM / KEY_ANCHOR_TO or KEY_WIDTH / KEY_HEIGHT. */
    Bundle addImage(in Bundle request, in ParcelFileDescriptor image);

    /** Adds KEY_RULE of KEY_RULE_KIND to KEY_RANGE. */
    Bundle addRule(in Bundle request);

    /** KEY_RULES of KEY_RULE_KIND. */
    Bundle getRules(in Bundle request);

    /** Removes the rules intersecting KEY_RANGE (of KEY_RULE_KIND, or of both kinds when absent). */
    Bundle clearRules(in Bundle request);

    /** Applies one of XlsxContract.SHEET_OPS (KEY_SHEET_OP). */
    Bundle sheetOps(in Bundle request);

    /** Applies one of XlsxContract.ROW_COLUMN_OPS (KEY_ROW_COLUMN_OP). */
    Bundle rowColumnOps(in Bundle request);

    /** Recalculates every formula of the workbook. */
    Bundle recalc(in Bundle request);

    /** Plans a split (KEY_BY, KEY_COUNT, KEY_COLUMN, KEY_NAME_PATTERN) and answers KEY_PLAN and KEY_PLAN_ID. */
    Bundle planSplit(in Bundle request);

    /** Runs a planned split (KEY_PLAN_ID) into the outputs, one per KEY_PLAN entry and in the same order. */
    long split(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback);

    /** Saves to the output descriptor (KEY_FORMAT, KEY_PASSWORD, KEY_EVALUATE); the callback result carries KEY_RESULT. */
    long save(in Bundle request, in ParcelFileDescriptor output, IXlsxProgressCallback callback);

    /** Releases the workbook; running operations of it end with CANCELLED. */
    void close();

    // Contract version 2 (3-Tally Sheet roadmap D243): appended only, in this order. A contract 1 plugin answers these
    // transactions with an empty reply (a null Bundle, operation id 0), so the host calls them only with a plugin it
    // negotiated version 2 with and that reports the feature of XlsxOps.featureOf.

    /** Adds the chart of KEY_CHART to the sheet (feature charts); answers KEY_INDEX (1-based, drawing order) and KEY_NAME. */
    Bundle addChart(in Bundle request);

    /** KEY_CHARTS: the ChartInfo documents of the sheet in drawing order. */
    Bundle getCharts(in Bundle request);

    /** Removes the chart KEY_INDEX of the sheet; the charts after it move up by one. */
    Bundle removeChart(in Bundle request);

    /** Overlays the keys of KEY_CHART on the chart KEY_INDEX of the sheet; answers KEY_INDEX and KEY_NAME. */
    Bundle updateChart(in Bundle request);

    /**
     * Plans a render of the current workbook state (XlsxContract.RENDER_LAYOUT_KEYS, feature renderImage) and answers
     * KEY_RENDER_PLAN and KEY_PLAN_ID; a render that exceeds the ceilings without KEY_PAGES fails with LIMIT_EXCEEDED and
     * KEY_MAX_SCALE.
     */
    Bundle planRenderImage(in Bundle request);

    /**
     * Renders the current workbook state into the outputs: one output without KEY_PLAN_ID, else one per KEY_RENDER_PLAN
     * entry and in the same order (KEY_IMAGE_FORMAT, KEY_QUALITY, KEY_BACKGROUND, KEY_GRID_LINES); the callback result
     * carries KEY_RESULT.
     */
    long renderImage(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback);
}
