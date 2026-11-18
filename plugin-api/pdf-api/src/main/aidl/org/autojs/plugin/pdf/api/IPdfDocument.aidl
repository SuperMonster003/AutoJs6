package org.autojs.plugin.pdf.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.pdf.api.IPdfProgressCallback;

/**
 * One open document (contract version 1; version 2 appends getFormFields). Calls on one document run one at a time in
 * the plugin (roadmap D10); close releases the document, cancels its running split and save operations and makes every
 * later call fail with SESSION_CLOSED. A synchronous call in flight when the document closes ends with SESSION_CLOSED,
 * which is how the host aborts it when the script stops (there is no default timeout, appendix D Q7).
 *
 * Every Bundle answer carries PdfContract.KEY_CONTRACT_VERSION and, on failure, KEY_ERROR_CODE and KEY_ERROR_MESSAGE;
 * the request and answer keys of each method are listed in docs/dev/pdf-plugin-protocol-v1.md.
 */
interface IPdfDocument {
    /** Page count, page sizes and rotations, metadata, PDF version, encryption and permissions, file size. */
    Bundle getInfo();

    /** The outline flattened in document order (PdfContract.KEY_ITEMS: title, page, level). */
    Bundle getOutline();

    /** Page texts (KEY_PAGES, KEY_OFFSET, KEY_MAX_CHARS, KEY_LAYOUT), at most PdfContract.MAX_TEXT_CHARS_PER_CALL per answer. */
    Bundle getText(in Bundle request);

    /** One page of hits (KEY_KEYWORD, KEY_CASE_SENSITIVE, KEY_WHOLE_WORD, KEY_PAGES, KEY_OFFSET, KEY_LIMIT). */
    Bundle search(in Bundle request);

    /**
     * Renders one page to an ARGB_8888 bitmap (KEY_PAGE, KEY_DPI | KEY_SCALE | KEY_WIDTH | KEY_HEIGHT, KEY_TRANSPARENT,
     * KEY_TRANSPORT). The answer carries KEY_SHARED_MEMORY with KEY_WIDTH, KEY_HEIGHT and KEY_ROW_BYTES, or, below
     * API 27 or when SharedMemory fails, a PNG written to fallbackOutput (KEY_TRANSPORT file, KEY_SIZE_BYTES).
     */
    Bundle render(in Bundle request, in ParcelFileDescriptor fallbackOutput);

    /** Renders one page and encodes it into output (KEY_FORMAT png, jpeg or webp, KEY_QUALITY). */
    Bundle renderToFile(in Bundle request, in ParcelFileDescriptor output);

    /** One page of the embedded image manifest (KEY_PAGES, KEY_OFFSET, KEY_LIMIT; KEY_ITEMS: page, index, width, height, format). */
    Bundle planImages(in Bundle request);

    /** Writes one embedded image (KEY_PAGE, KEY_INDEX) to output: JPEG as stored, other encodings as PNG (roadmap D33). */
    Bundle extractImage(in Bundle request, in ParcelFileDescriptor output);

    /** The parts a split request produces (KEY_RANGES | KEY_EVERY; KEY_ITEMS: index, pages, pageCount); nothing is written. */
    Bundle planSplit(in Bundle request);

    /**
     * Writes the parts of planSplit with the same request, one output per part in manifest order, and returns the
     * operation id; completion and progress arrive through the callback.
     */
    int split(in Bundle request, in ParcelFileDescriptor[] outputs, IPdfProgressCallback callback);

    /**
     * Writes the document after deleting (KEY_DELETE_PAGES), keeping (KEY_PAGES), reordering (KEY_ORDER) and rotating
     * (KEY_DEGREES, KEY_ROTATE_PAGES) pages, in that order, and returns the operation id.
     */
    int save(in Bundle request, in ParcelFileDescriptor output, IPdfProgressCallback callback);

    /** Releases the document; calling it again does nothing. */
    void close();

    // Contract version 2 (3-Paper PDF 1.1.0, roadmap D58). A host calls these only with a negotiated version of 2 or
    // more (PdfOps.isAvailable); a plugin answers UNSUPPORTED to a request of a lower version.

    /**
     * One page of the AcroForm fields (KEY_OFFSET, KEY_LIMIT up to PdfContract.MAX_FORM_FIELD_ITEMS; KEY_ITEMS: name,
     * type, value, defaultValue, options, label, readOnly, required, multiline, password, maxLength, multiSelect, page,
     * rect, widgets, signed; KEY_HAS_MORE, KEY_NEXT_OFFSET). A document without a form answers an empty page.
     */
    Bundle getFormFields(in Bundle request);
}
