# PDF Plugin Protocol V1

Status: contract version 1, frozen with the host contract module `plugin-api/pdf-api` (3-Paper PDF roadmap P1.1,
decisions D27, D28, appendix C); contract version 2 (3-Paper PDF 1.1.0, roadmap P6.1, D58, D59) appends to it, see
"Version 2". The implementation is the 3-Paper PDF plugin (package
`io.github.supermonster003.autojs6.plugin.three.paper.pdf`, plugin id `three-paper-pdf`, repository
`AutoJs6-Plugin-Three-Paper-PDF`). The module carries five AIDL interfaces and the constant tables `PdfActions`,
`PdfIds`, `PdfContract`, `PdfCapabilityKeys`, `PdfErrorCodes` and `PdfOps`; `PdfAidlOrderTest` freezes the
transaction order and the `oneway` markers, `PdfContractTest` snapshots the literals. Transactions are numbered in
declaration order, so a later contract version may only append methods and optional keys. The host side (discovery,
binding, handles, viewer launch, bitmap transfer) is roadmap P1.2 and lives in `org.autojs.autojs.core.plugin.pdf`; the
script module `pdf` (roadmap P1.3 to P1.5) is documented in AutoJs6-Documentation, not here. The Plugin Center
registration, the install wizard row, the file manager type and the minimum host build are roadmap P1.6 ("Host
Registration And File Manager (P1.6)").

## Decision

PDF parsing, editing, generation and encryption (PDFBox-Android 2.0.27.0 with its BouncyCastle) and the viewer stay in
a separate plugin APK with its own UID and process; nothing of them is loaded into the AutoJs6 process (roadmap D1,
D2). Pages are rendered with the platform `PdfRenderer` inside the plugin (D30). The host contributes discovery, a
Binder client per document and per viewer session, file transfer through descriptors, the two-step viewer launch and
the script objects.

The plugin never reads script paths (D7). The host resolves every path of a script against the script directory,
opens inputs read-only and creates outputs itself, and passes descriptors; script strings that are documents in their
own right (the text of `fromText`, the HTML of `fromHtml`) are written by the host to a private temporary file and
passed as an input descriptor, so no Binder call carries more than `MAX_OPTIONS_BYTES` of request data.

## Discovery And Binding

| Item | Value |
| --- | --- |
| Service action / category | `org.autojs.plugin.PDF` / `pdf` (`PdfActions.SERVICE_ACTION`, `SERVICE_CATEGORY`) |
| Permission | the signature permission `org.autojs.permission.PLUGIN`, declared by the service |
| `PluginInfo.engine` / `variant` | `pdf` / `default` (`PdfIds.ENGINE`, `VARIANT_DEFAULT`) |
| Viewer Activity | exported, action `org.autojs.plugin.PDF_VIEWER_OPEN`, extra `org.autojs.plugin.pdf.extra.SESSION_TOKEN` |
| Packaged apps | separate entry appended to version 1 (roadmap Q145 (b), D43, as the EPUB and XLSX contracts): service action `org.autojs.plugin.PDF_PACKAGED` with category `pdf` (`PdfActions.PACKAGED_SERVICE_ACTION`), viewer action `org.autojs.plugin.PDF_PACKAGED_VIEWER_OPEN` (`PACKAGED_VIEWER_ACTIVITY_ACTION`), both protected by the normal permission `org.autojs.plugin.pdf.permission.RUNTIME` (`PACKAGED_PERMISSION`) the plugin defines |
| Minimum host | `requiresHostVersion` of the plugin; the host refuses a plugin below its own `PdfIds.REQUIRED_HOST_VERSION_CODE` floor (6641 while 6.8.1 is in development, written back at roadmap P5.4; see "Minimum host build" below) |

Before binding, the host requires an exported and enabled service in the candidate package that declares the plugin
permission and answers the action plus category query of its own package. The plugin info must carry engine `pdf`,
variant `default`, a `pdfContractVersion` inside `PdfContract.MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION` and a
`requiresHostVersion` the running host satisfies. The package name is not pinned (`PdfIds.OFFICIAL_PACKAGE` names the
official implementation and the missing plugin guide); the plugin center authorization and enable records decide
which package the host binds (`PLUGIN_DISABLED` when it is switched off).

Documents and viewer sessions keep a dedicated binding lease until they close. `open`, `run` and `openViewer` are not
retried after a `RemoteException`.

### Packaged apps (P5.5)

AutoJs6 itself holding `org.autojs.permission.PLUGIN` binds the signed entry above. Every other application (a packaged
app carrying the runtime, or AutoJs6 without that permission) binds the packaged entry instead: the host requires the
packaged service to declare `PACKAGED_PERMISSION` and answer `PACKAGED_SERVICE_ACTION` plus `pdf`, and starts the viewer
through the packaged viewer action (`PdfEntry`, `PdfViewerLauncher.action`). The host manifest requests
`PACKAGED_PERMISSION` and lists both packaged intents in `<queries>`, so packaged apps built from it inherit them; the
packaged request adds the permission to the app manifest for a Rhino project always, for a Node.js project that may
read files and for a Bun project granted `pdf.control` (D45, Q150 (a), `RemoteApkBuildRequestPreparer`). File access
does not change (D7): the runtime of a packaged app opens every path itself and passes descriptors.

In the plugin, the packaged service is a second exported service (a subclass of the signed one, both sharing one engine
per process: render pool 2, `MAX_DOCUMENTS_PER_HOST` per caller process) and the packaged viewer an `activity-alias` of
the viewer Activity that handles both viewer actions alike (the session token stays the credential). The packaged
service checks on every call that its caller holds `PACKAGED_PERMISSION` (the plugin's own uid passes), and every
document, viewer session and operation it returns serves only the uid that created it; other callers get
`PERMISSION_DENIED` (D44). Callers are keyed by uid, pid and entry, and the temporary directory of a packaged caller is
`cache/pdf/k<uid>-<pid>/`. Besides the death of the callback Binder, a sweeper checks every 60 s with `kill(pid, 0)`
the callers that hold documents or operations; only `ESRCH` counts as death, upon which their operations are cancelled,
their documents closed, their temporary directory removed and their viewer sessions detached. `onUnbind` of a service
closes only the callers of its own entry. The literals were appended to version 1 without changing
`CONTRACT_VERSION`: a plugin without the packaged entry simply stays invisible to packaged apps, which then get
`PLUGIN_UNAVAILABLE`.

## V1 Binder Surface

```aidl
IPdfPlugin
    PluginInfo getInfo()
    Bundle getCapabilities()
    IPdfDocument open(in ParcelFileDescriptor source, in Bundle options)
    int run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor output, IPdfProgressCallback callback)
    boolean cancel(int opId)
    IPdfViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IPdfViewerCallback callback)

IPdfDocument
    Bundle getInfo()
    Bundle getOutline()
    Bundle getText(in Bundle request)
    Bundle search(in Bundle request)
    Bundle render(in Bundle request, in ParcelFileDescriptor fallbackOutput)
    Bundle renderToFile(in Bundle request, in ParcelFileDescriptor output)
    Bundle planImages(in Bundle request)
    Bundle extractImage(in Bundle request, in ParcelFileDescriptor output)
    Bundle planSplit(in Bundle request)
    int split(in Bundle request, in ParcelFileDescriptor[] outputs, IPdfProgressCallback callback)
    int save(in Bundle request, in ParcelFileDescriptor output, IPdfProgressCallback callback)
    void close()

IPdfViewerSession
    Bundle getState()
    void goTo(int page)
    void close(boolean finish)

IPdfProgressCallback (oneway)
    void onProgress(int opId, in Bundle progress)
    void onComplete(int opId, in Bundle result)
    void onError(int opId, in Bundle error)

IPdfViewerCallback (oneway)
    void onPage(String token, in Bundle event)
    void onClosed(String token, String reason)
```

Contract version 2 appends `Bundle getFormFields(in Bundle request)` to `IPdfDocument` (see "Version 2").

## Conventions

- Every Bundle the host writes carries `contractVersion` (the negotiated version, see Versioning); every Bundle answer,
  progress, completion and event bundle of the plugin carries the version of the request.
- A Bundle answer carries either its result keys or `errorCode` plus `errorMessage`. Methods that do not answer with a
  Bundle (`open`, `run`, `cancel`, `openViewer`, `split`, `save`, `goTo`, the `close` methods) throw across Binder with
  the message `CODE: detail` (`PdfErrorCodes.encode`). The plugin throws only `IllegalArgumentException`,
  `IllegalStateException` or `SecurityException` (the exception types Binder carries); the host decodes the code from
  the message whatever the class (`PdfErrorCodes.decode`) and reports a message without a known code as `INTERNAL`.
- Readers ignore Bundle keys they do not know, so later versions can append optional keys. Unknown script option keys
  are refused by the host with `INVALID_ARGUMENT` before any call (D28).
- Page numbers count from 1. A page range is a String of comma-separated items `N`, `N-M` (N <= M) or `N-` (to the
  last page), for example `1-3,5,8-`; blanks are ignored, the selected pages are used in ascending order without
  duplicates, and a page outside `1..pageCount` fails with `PAGE_OUT_OF_RANGE` (D32). An absent range means every page.
  The host turns script arrays into this form.
- Page sizes, margins and search rectangles are in PDF points (1/72 inch); rectangles are `[left, top, right, bottom]`
  measured from the top-left corner of the page as displayed (after its rotation). Bitmap sizes are in pixels.
- Bundles are measured as parcels: requests and options above `MAX_OPTIONS_BYTES` fail with `LIMIT_EXCEEDED`; the
  plugin cuts list answers early (with `hasMore`) to stay below `MAX_ANSWER_BYTES`, and keeps events below
  `MAX_EVENT_BYTES`; `errorMessage` is cut to `MAX_ERROR_MESSAGE_BYTES`. The host leaves out the `displayNames` it
  derived from the file names of a `merge` request when the request with them would take more than
  `MAX_OPTIONS_BYTES - 1024` bytes (about 1000 long file names); the plugin then falls back as if they were never sent.
  Names a script gave (`displayNames` option, plugin roadmap appendix D Q81) are never left out: past that budget the
  host fails the call with `LIMIT_EXCEEDED` before sending it.

## Descriptors

- Inputs are read-only descriptors of regular files; `open` and `openViewer` need a seekable source. The host owns
  each input and closes it after the call returned; the plugin duplicates an input it keeps (an open document, a
  viewer session, a running `run` operation) and closes its copy when it is done.
- Outputs are writable descriptors of empty files the host created next to their final names. The host owns each
  output and closes its copy after the call returned. A synchronous method (`renderToFile`, `extractImage`, the
  fallback of `render`) has written and flushed the output when it answers. An asynchronous operation (`run`, `split`,
  `save`) duplicates its outputs before it returns the operation id, and flushes and closes its copies before
  `onComplete`. After `onError` (including `CANCELLED`) the host deletes the outputs of the operation; a partly
  written file is never left under the final name.
- Outputs whose count depends on the document are created in two steps (D28): `planSplit` and `planImages` return a
  manifest, the host creates one output per manifest entry (names chosen by the host) and then passes the outputs to
  `split` or one by one to `extractImage`. `split` takes the same request as its `planSplit` and exactly one output
  per manifest entry in manifest order, else `INVALID_ARGUMENT`.

## Methods

| Method | Request keys | Answer keys | Notes |
| --- | --- | --- | --- |
| `getCapabilities` | - | see Capabilities | never null; the same bundle as `PluginInfo.capabilities` |
| `open` | `displayName`, `password` | - (returns the document) | `PASSWORD_REQUIRED`, `WRONG_PASSWORD`, `INVALID_PDF`; `LIMIT_EXCEEDED` when the plugin already keeps `MAX_DOCUMENTS_PER_HOST` documents of this host open |
| `getInfo` | - | `pageCount`, `pageWidths`, `pageHeights`, `pageRotations`, `title`, `author`, `subject`, `keywords`, `creator`, `producer`, `creationDate`, `modificationDate`, `pdfVersion`, `encrypted`, `permissions`, `sizeBytes` | metadata keys are absent when the document has none; dates are ISO 8601 with offset; `permissions` lists what the password used grants |
| `getOutline` | - | `items` (`title`, `page`, `level`), `hasMore` | flat list in document order, `level` from 0; `page` 0 for an entry without a page destination |
| `getText` | `pages`, `page`, `offset`, `maxChars`, `layout` | `texts`, `pageNumbers`, `hasMore`, `nextPage`, `nextOffset` | starts at `page` (default the first page of `pages`) and character `offset` of it; at most `maxChars` (default and ceiling `MAX_TEXT_CHARS_PER_CALL`) per answer; the last entry may be part of a page; to continue, repeat the request with `page = nextPage` and `offset = nextOffset` |
| `search` | `keyword`, `caseSensitive`, `wholeWord`, `pages`, `offset`, `limit` | `items` (`page`, `rects`, `context`), `hasMore`, `nextOffset` | `keyword` of `MIN_KEYWORD_LENGTH..MAX_KEYWORD_LENGTH` characters; `offset` counts hits; `limit` 0 or absent means `DEFAULT_SEARCH_LIMIT`, at most `MAX_SEARCH_HITS` |
| `render` | `page`, one of `dpi` / `scale` / `width` / `height`, `transparent`, `transport` | see Rendering | `DEFAULT_DPI` when no size is given; two size keys fail with `INVALID_ARGUMENT`; more than `MAX_RENDER_PIXELS` fails with `LIMIT_EXCEEDED` |
| `renderToFile` | as `render` without `transport`, plus `format`, `quality` | `width`, `height`, `format`, `sizeBytes` | `format` one of `RENDER_FORMATS` (default `png`), `quality` 1 to 100 for `jpeg` and `webp` (default `DEFAULT_QUALITY`) |
| `planImages` | `pages`, `offset`, `limit` | `items` (`page`, `index`, `width`, `height`, `format`), `hasMore`, `nextOffset` | `index` counts images inside their page from 0; `limit` 0 or absent means `DEFAULT_PLAN_LIMIT`, at most `MAX_PLAN_ITEMS` |
| `extractImage` | `page`, `index` | `format`, `width`, `height`, `sizeBytes` | JPEG streams are written as stored, every other encoding as PNG (D33) |
| `planSplit` | `ranges` or `every` | `items` (`index`, `pages`, `pageCount`) | exactly one of the two keys; at most `MAX_SPLIT_OUTPUTS` parts (`LIMIT_EXCEEDED`); nothing is written |
| `split` | as `planSplit` | operation id | result `items` (`index`, `pageCount`, `sizeBytes`) |
| `save` | `deletePages`, `pages`, `order`, `degrees`, `rotatePages` | operation id | see Saving; result `pageCount`, `sizeBytes` |
| `close` (document) | - | - | idempotent; cancels the running `split` and `save` of the document; later calls fail with `SESSION_CLOSED` |

Calls on one document run one at a time in the plugin; different documents run in parallel, and renders run at most
`pdfRenderConcurrency` at a time (D10). A synchronous call in flight when the document is closed ends with
`SESSION_CLOSED`; this is how the host aborts a long `getText`, `search` or `render` when the script stops.

### Rendering

Bitmaps are ARGB_8888 with premultiplied alpha in the byte layout of `Bitmap.copyPixelsToBuffer`; the background is
white unless `transparent` is true (D17, D30). `fallbackOutput` is always a valid output in version 1.

- `transport` `sharedMemory` (default, API 27 and newer): the answer carries `transport` `sharedMemory`,
  `sharedMemory` (a read-only `SharedMemory` region), `width`, `height` and `rowBytes` (at least `width * 4`). The
  plugin releases its own reference once the answer is written; the host maps the region read-only, copies it into
  its bitmap (row by row when `rowBytes` is not `width * 4`) and closes it. The host refuses a region smaller than
  `rowBytes * height` or a size above `MAX_RENDER_PIXELS` with `INTERNAL`.
- Below API 27, when the host asks for `transport` `file`, or when creating the region fails, the plugin writes a PNG
  of at most `MAX_RENDER_FILE_BYTES` to `fallbackOutput` and answers `transport` `file`, `width`, `height` and
  `sizeBytes`. The host decodes it with the same size checks.

### Saving

All page numbers of a `save` request count pages of the opened document. The plugin removes `deletePages`, keeps only
`pages` of the rest, puts the kept pages in the order of `order` (a permutation of the kept page numbers, else
`INVALID_ARGUMENT`) and rotates `rotatePages` (default every kept page) clockwise by `degrees` (a multiple of 90, else
`INVALID_ARGUMENT`), in that order. A request without any of these keys writes an unchanged copy. Removing every page
fails with `INVALID_ARGUMENT`.

Page operations (`save`, `split`, `merge`) write unencrypted documents. An encrypted source must be opened with its
owner password; with the user password `save` and `split` are refused with `PERMISSION_DENIED`, and `merge` ends with
`PERMISSION_DENIED`. Use `encrypt` on the result to protect it again (appendix D Q30).

### Run operations

`run` starts one of `PdfOps.RUN_OPS`, named by `op`; the version-1 operations (`PdfOps.RUN_OPS_V1`) take these
inputs and keys (version 2 appends `PdfOps.RUN_OPS_V2`, see "Version 2"):

| `op` | Inputs | Keys | Notes |
| --- | --- | --- | --- |
| `merge` | 1 to `MAX_RUN_INPUTS` PDFs | `passwords` (one per input, empty for none), `displayNames` (one per input), `outline` | `outline` `merge` (default) keeps each outline under an entry per input, `none` drops them; the entry of an input is titled with its `displayNames` item (the host sends the script's `displayNames` option, a null item or no option standing for the file name without a trailing `.pdf`), else (absent or blank item) with its document title, else `Document <n>` (counted from 1); it is closed and leads to the input's first page; a `passwords` or `displayNames` array whose length is not the input count is `INVALID_ARGUMENT`; one input writes a normalized copy (appendix D Q31, Q32) |
| `fromImages` | 1 to `MAX_RUN_INPUTS` images | `pageSize`, `fit`, `margin`, `orientation`, `quality` | one page per image; `pageSize` `fit` (default) uses the image size; `quality` `lossless` keeps PNG data |
| `fromText` | UTF-8 text, optional TrueType or OpenType font | `pageSize`, `margin`, `fontSize`, `lineSpacing`, `title` | inputs of at most `MAX_TEXT_INPUT_BYTES`; the system default font when no font is passed (the plugin bundles none, appendix D Q34); `pageSize` `fit` gives A4 with a warning (Q33) |
| `fromHtml` | UTF-8 HTML | `baseUrl`, `pageSize`, `margin`, `timeout`, `javaScript` | `javaScript` (default `DEFAULT_JAVA_SCRIPT`, true) runs the page's JavaScript, false turns it off (appendix D Q35, Q61); remote URLs are never loaded either way (D8), remote requests are answered empty and counted in `warnings`; `UNSUPPORTED` when `generate.html` is not among the features; no timeout unless `timeout` is given; `pageSize` `fit` gives A4 with a warning (Q33) |
| `encrypt` | one PDF | `password`, `userPassword`, `ownerPassword`, `permissions`, `keyLength` | `password` opens an encrypted input, which must open as owner (else `PERMISSION_DENIED`); `keyLength` 128 or 256 (default); passwords of at most `MAX_PASSWORD_LENGTH` characters. Without `ownerPassword`, the user password opens as owner when every permission is granted; otherwise the plugin sets a random owner password, so the permissions stay in force and the security can no longer be removed (a warning says so). A user password equal to the owner password with a permission withheld gives a warning that the permissions are not in force. Both passwords empty is `INVALID_ARGUMENT`. `keyLength` 256 is `UNSUPPORTED` when `crypto.aes256` is not among the features (appendix D Q4, Q36) |
| `decrypt` | one PDF | `password` | `PERMISSION_DENIED` when the password does not allow removing the security (owner password needed) |

The completion bundle carries `pageCount`, `sizeBytes` and, when something was skipped or substituted, `warnings`.

## Progress, Completion And Cancellation

- `run`, `split` and `save` return an operation id greater than 0 that is unique in the plugin process. A request
  refused up front throws instead of returning an id.
- The plugin sends zero or more `onProgress` (`op`, `percent` 0 to 100, `stage` one of `STAGES`, `current`, `total`),
  at most one per `PROGRESS_THROTTLE_MS`, then exactly one `onComplete` or `onError` (`errorCode`, `errorMessage`).
- `cancel(opId)` answers true when the operation was still running; it then ends with `onError` `CANCELLED`. The
  plugin links to every callback it receives: when the callback Binder dies, it cancels every operation of that host
  (D28).
- Contract version 1 has no default operation timeout (appendix D Q7): operations end through `cancel`, the host
  closing the document, the script stopping or the callback dying. `VIEWER_CLAIM_TIMEOUT_MS` only bounds an unclaimed
  viewer session, and `timeout` is an explicit option of `fromHtml`.

## Viewer Sessions

1. The host checks that it is in the foreground (else `UI_REQUIRES_FOREGROUND`, without calling the plugin) and calls
   `openViewer` with the source, `displayName`, `password`, the start `page` and an optional `keyword` to search for.
2. The plugin duplicates the source, mints a random token and returns the session; `getState` carries it as `token`.
3. The host resolves the single exported Activity of the plugin package for the viewer action of its entry
   (`VIEWER_ACTIVITY_ACTION`, or `PACKAGED_VIEWER_ACTIVITY_ACTION` in a packaged app) and starts it with an explicit
   component and the token as its only extra (`FLAG_ACTIVITY_NEW_TASK` when the host context is not
   an Activity). The Activity claims the session by its token; a session not claimed within
   `VIEWER_CLAIM_TIMEOUT_MS` closes with reason `timeout`.

`getState` answers `token`, `page`, `pageCount`, `zoom` and `visible`. `goTo(page)` moves the viewer
(`PAGE_OUT_OF_RANGE` outside the document). `onPage` reports page changes (`page`, `pageCount`); `onClosed` ends the
event stream with one of `REASONS`: `closed` (user or system), `replaced` (a later `openViewer` of the same host
replaced the session), `timeout`, `finished` (the host called `close(true)`, which also finishes the Activity).
`close(false)` only detaches the host: the viewer stays open and no further event is sent, not even `onClosed`. Calls on
a closed session fail with `SESSION_CLOSED`.

## Error Codes

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_UNAVAILABLE` | host | no enabled, authorized and compatible plugin answers the PDF service |
| `PLUGIN_DISABLED` | host | the plugin is switched off in the plugin center |
| `PLUGIN_INCOMPATIBLE` | host | no common contract version, or the plugin requires a newer host |
| `INVALID_ARGUMENT` | both | invalid value or combination; unknown script option keys (host) |
| `FILE_NOT_FOUND` | host | an input path does not exist or is not a regular file |
| `INVALID_PDF` | plugin | the input is not a PDF (or an image, for `fromImages`) the plugin can parse |
| `PASSWORD_REQUIRED`, `WRONG_PASSWORD` | plugin | encrypted input without password, or a password that does not open it (D12) |
| `PERMISSION_DENIED` | plugin | the permission bits of the document forbid the operation |
| `PAGE_OUT_OF_RANGE` | both | a page or range outside `1..pageCount` (D32) |
| `LIMIT_EXCEEDED` | both | a ceiling of this document was exceeded |
| `SESSION_CLOSED` | both | the document or viewer session is closed, or its plugin process died |
| `UI_REQUIRES_FOREGROUND` | host | `openViewer` while the host is not in the foreground |
| `OCR_UNAVAILABLE` | host | the OCR branch found no OCR engine (roadmap P1.4) |
| `STORAGE_PERMISSION_DENIED` | plugin | standalone plugin screens only (D7), never a script call |
| `CANCELLED` | both | the operation was cancelled |
| `TIMEOUT` | both | an explicit `timeout` elapsed (`fromHtml`); there is no default timeout |
| `UNSUPPORTED` | both | the feature is not available on this device or plugin build; the host raises it for a call of a contract version the plugin did not negotiate ("Version 2") |
| `IO_ERROR` | both | reading an input or writing an output failed |
| `INTERNAL` | both | anything else, including a message without a known code |

## Capabilities

| Key | Type | Meaning |
| --- | --- | --- |
| `requiresHostVersion` | Long | host `versionCode` the plugin requires |
| `pdfContractVersion` | Int | baseline contract version the plugin implements |
| `pdfMaxContractVersion` | Int, optional | newest contract version the plugin implements (absent: the baseline) |
| `pdfFeatures` | String[] | subset of `render.sharedMemory`, `generate.html`, `crypto.aes256`, `viewer` |
| `pdfMaxOpenDocuments` | Int | documents the plugin keeps open for one host (at most `MAX_DOCUMENTS_PER_HOST`) |
| `pdfMaxRenderPixels` | Long | largest rendered bitmap (at most `MAX_RENDER_PIXELS`) |
| `pdfRenderConcurrency` | Int | renders running at the same time (D10: 2) |
| `pdfPdfboxVersion` | String | bundled PDFBox version, diagnostics only |

## Ceilings

| Constant | Value | Enforced by |
| --- | --- | --- |
| `MAX_OPEN_DOCUMENTS` | 8 per script | host (handle registry, D10) |
| `MAX_DOCUMENTS_PER_HOST` | 32 per host process | plugin |
| `DEFAULT_DPI` / `MIN_DPI` / `MAX_DPI` | 144 / 1 / 2400 | both |
| `MAX_RENDER_PIXELS` | 16,000,000 pixels (64 MB as ARGB_8888) | both |
| `MAX_RENDER_FILE_BYTES` | 96 MiB | both |
| `MAX_TEXT_CHARS_PER_CALL` | 262,144 characters (512 KiB as UTF-16) | plugin |
| `MIN_KEYWORD_LENGTH` / `MAX_KEYWORD_LENGTH` | 1 / 256 characters | both |
| `DEFAULT_SEARCH_LIMIT` / `MAX_SEARCH_HITS` | 100 / 1000 hits per page | plugin |
| `DEFAULT_PLAN_LIMIT` / `MAX_PLAN_ITEMS` | 500 / 1000 entries per page | plugin |
| `MAX_RUN_INPUTS` / `MAX_SPLIT_OUTPUTS` | 1000 / 1000 | both |
| `MAX_TEXT_INPUT_BYTES` | 16 MiB | both |
| `MAX_PASSWORD_LENGTH` | 127 characters | both |
| `MAX_OPTIONS_BYTES` / `MAX_ANSWER_BYTES` / `MAX_EVENT_BYTES` | 64 KiB / 768 KiB / 16 KiB as parcels | writer |
| `MAX_ERROR_MESSAGE_BYTES` | 4 KiB | writer |
| `PROGRESS_THROTTLE_MS` | 250 ms | plugin |
| `VIEWER_CLAIM_TIMEOUT_MS` | 60 s | plugin |

## Versioning

`PdfContract.CONTRACT_VERSION` (the baseline a plugin declares as `pdfContractVersion`) and `MIN_CONTRACT_VERSION`
are 1; `MAX_CONTRACT_VERSION` is 2 since `autojs6-pdf-api` 1.1.0 (it was 1 in 1.0.0). The host accepts a plugin whose
`pdfContractVersion` lies in its own range, negotiates the smaller of `pdfMaxContractVersion` (or the baseline) and its
own maximum, and writes that version into every request. A later version only appends AIDL methods at the end of an
interface, optional keys and values of open sets; a host must not call a method of a version it did not negotiate
(`PdfOps.isAvailable`). The Maven library version (`autojs6-pdf-api` 1.0.0 for version 1, 1.1.0 for version 2) is
independent of the contract version.

Before the first release, `displayNames` (merge) and `javaScript` with `DEFAULT_JAVA_SCRIPT` (fromHtml) were added to
version 1 in place (plugin roadmap appendix D Q60): no plugin or host with the earlier keys was published, so there is
no version 2 and no negotiation branch for them; the re-issued `pdf-api.aar` carries both keys. A reader that does not
know them ignores them like any unknown key. The packaged entry literals `PACKAGED_SERVICE_ACTION`,
`PACKAGED_PERMISSION` and `PACKAGED_VIEWER_ACTIVITY_ACTION` were appended to version 1 the same way (roadmap Q145 (b),
D43); a host binds the packaged entry only from a packaged app, so no negotiation is involved.

Once 3-Paper PDF 1.0.0 was public, changes in place stopped: forms, stamps, text layers, compression, document
information and outline editing are contract version 2 ("Version 2").

## Version 2

Status: contract version 2 (3-Paper PDF 1.1.0, plugin roadmap P6.1, decisions D58, D59, appendix C.4), published with
`autojs6-pdf-api` 1.1.0. 3-Paper PDF 1.0.0 is public, so version 2 does not change version 1 in place (the rule of
appendix D Q60 no longer applies): it only appends a method at the end of `IPdfDocument`, operation names, optional
keys, JSON fields and the stage `verifying`. Every method, key, value and ceiling of version 1 keeps its meaning, and
version 2 adds no error code, no `pdfFeatures` value and no capability key.

### What version 2 appends

- `IPdfDocument.getFormFields(in Bundle request)` after `close()` (`PdfAidlOrderTest` keeps the version-1 methods as a
  prefix of every interface).
- `PdfOps.V2`: `formFields` (the method) and the six run operations `PdfOps.RUN_OPS_V2`: `fillForm`, `stamp`,
  `addTextLayer`, `compress`, `setInfo`, `setOutline`. `PdfOps.ALL`, `RUN_OPS` and `CANCELLABLE` now span both versions
  (`V1` and `RUN_OPS_V1` keep the version-1 lists); `PAYLOAD_OPS` are the five run operations whose second input is
  the payload (all but `compress`). `PdfOps.versionOf(op)` answers the version that introduced a name (0 for an
  unknown name), `isAvailable(op, version)` whether a negotiated version may use it, `availableIn(version)` the names
  of a version.
- `getInfo` answer keys, written by version-2 plugins for documents opened with a version-2 request and absent
  otherwise: `formFieldCount` (Int, the terminal fields `getFormFields` lists, 0 without a form) and `xfa` (`static`
  or `dynamic`, absent without XFA).
- Request keys `ignoreMissing`, `force`, `imageDpi`, `imageQuality`, `removeMetadata`, `objectStreams`, `imageCount`,
  `hasFont`; completion keys `filled`, `layerPages`, `skippedPages`, `lines`, `sourceBytes`, `imagesTotal`,
  `imagesRecompressed`, `imagesSkipped`, `objectStreams`. Absent Boolean keys mean false unless a default is named.
- Completion keys `warningCodes` and `warningArgs` next to `warnings`, on every completion of a version-2 request
  that carries warnings, version-1 operations included (see "Warning codes").
- `PdfContract.CONTRACT_VERSION_1` (1), `CONTRACT_VERSION_2` (2); `MAX_CONTRACT_VERSION` is 2, `MIN_CONTRACT_VERSION`
  and the baseline `CONTRACT_VERSION` stay 1.

### Declaring and negotiating

A plugin that implements version 2 declares `pdfContractVersion` 1 (`PdfContract.CONTRACT_VERSION`) and
`pdfMaxContractVersion` 2 (`CONTRACT_VERSION_2`); its `getCapabilities` answer carries `contractVersion` 1 as before.
The host negotiates as in "Versioning" and stamps every request with the result; the plugin answers each request,
progress, completion and event with the version of the request.

| Plugin | Host before P6.1 (maximum 1, 6.8.0 and earlier 6.8.1 builds) | Host with P6.1 (maximum 2) |
| --- | --- | --- |
| 3-Paper PDF 1.0.0 (`pdfContractVersion` 1, no maximum) | version 1 | version 1: the version-1 calls work as before; every version-2 call ends with `UNSUPPORTED` and the upgrade hint, and the plugin receives nothing |
| 3-Paper PDF 1.1.0 (`pdfContractVersion` 1, `pdfMaxContractVersion` 2) | version 1: the host only knows version 1, so the plugin behaves as 1.0.0; its tool screens and file manager tools work without the host (roadmap D70) | version 2 |

The host decides before anything reaches the Binder (`PdfPeer.supports`, `PdfPeer.refusal`): a version-2 call with a
version-1 peer ends with `UNSUPPORTED` whose message starts with the localized hint `error_pdf_plugin_version_required`
("Requires 3-Paper PDF 1.1.0 or later. Update it in Plugin Center, then try again." in the eleven `values` directories,
the version filled in from `PdfPeer.pluginVersionFor`) followed by `(<op> needs PDF contract version 2, the PDF plugin
speaks version 1)`; `getFormFields` is not called and `run` is not bound. A name no version knows is `INVALID_ARGUMENT`.
A plugin that receives an operation of a version above the one its request carries answers `UNSUPPORTED` (a host
following this document never sends one).

### getFormFields

| Request keys | Answer keys | Notes |
| --- | --- | --- |
| `offset`, `limit` | `items`, `hasMore`, `nextOffset` | `offset` counts entries from 0; `limit` 0 or absent means `DEFAULT_FORM_FIELD_LIMIT` (500), at most `MAX_FORM_FIELD_ITEMS` (500); the plugin may answer fewer entries to stay below `MAX_ANSWER_BYTES` (always at least one), and an entry that alone exceeds it is `LIMIT_EXCEEDED` naming the field; a document without a form answers an empty `items` with `hasMore` false |

`items` lists the terminal fields of the AcroForm field tree depth-first in document order; a document opened with any
password that opens it may be read. Each entry (`FIELD_*` names, roadmap D62):

| Field | Type | Meaning |
| --- | --- | --- |
| `name` | String | fully qualified name, the key of the `fillForm` values |
| `type` | String | `text`, `checkbox`, `radio`, `combo`, `list`, `button`, `signature` (`FORM_FIELD_TYPES`) |
| `value` | per type | `text`, `radio` (export value) and `combo`: String or null; `checkbox`: Boolean; `list`: String array (empty when nothing is selected); `button`, `signature`: null |
| `defaultValue` | per type | typed like `value` |
| `options` | array of `{ value, label }` | `radio` (export values), `combo` and `list` (export value and shown text; the label repeats the value when the field has no separate text); absent for the other types |
| `label` | String, optional | alternate (user-facing) name |
| `readOnly`, `required` | Boolean | field flags |
| `multiline`, `password` | Boolean, `text` only | field flags (`password` is a flag of the field, not the `password` request key) |
| `maxLength` | Int, optional | `text` with a maximum length |
| `multiSelect` | Boolean, `list` only | several values may be selected |
| `page` | Int | page of the first widget, 0 when no widget lies on a page |
| `rect` | `[left, top, right, bottom]` | rectangle of the first widget in points on the displayed page (the search rectangle convention); absent when `page` is 0 |
| `widgets` | array of `{ page, rect }` | every widget on a page, in document order |
| `signed` | Boolean, `signature` only | whether the field holds a signature |

### Run operations of version 2

| `op` | Inputs (in order) | Keys | Payload | Completion keys |
| --- | --- | --- | --- | --- |
| `fillForm` | source PDF, payload | `password`, `ignoreMissing` | `{ "values": {...}, "flatten": ... }` | `filled` |
| `stamp` | source PDF, payload, `imageCount` images, a font when `hasFont` | `password`, `displayName`, `imageCount`, `hasFont` | `{ "items": [...] }` | - |
| `addTextLayer` | source PDF, payload | `password`, `force` | `{ "layers": [...] }` | `layerPages`, `skippedPages`, `lines` |
| `compress` | source PDF | `password`, `imageDpi`, `imageQuality`, `removeMetadata`, `objectStreams` | - | `sourceBytes`, `imagesTotal`, `imagesRecompressed`, `imagesSkipped`, `objectStreams` |
| `setInfo` | source PDF, payload | `password` | `{ "info": {...} }` | - |
| `setOutline` | source PDF, payload | `password` | `{ "items": [...] }` | - |

Every completion also carries `pageCount`, `sizeBytes` and, when something was skipped or substituted, `warnings`, as
in version 1, with `warningCodes` and `warningArgs` (see "Warning codes"). All six are cancellable and report
`opening`, `processing` and `writing` (and, for `compress`, `verifying`), with `current` / `total` counting pages.
Their outputs are unencrypted: an encrypted source must be opened with its owner password, else the operation ends
with `PERMISSION_DENIED` (appendix D Q30); use `encrypt` on the result to protect it again. The host helper
`PdfPluginHost.startPayloadRun` lays out the inputs of the payload operations in this order and writes `imageCount`
and `hasFont` for `stamp`; `compress` goes through `startRun` with its source alone.

- `fillForm` (D56, D62): fills the named fields, then flattens the fields `flatten` names. A name the form does not
  have is `INVALID_ARGUMENT` listing at most `MAX_LISTED_UNKNOWN_FIELDS` (5) unknown names; with `ignoreMissing` they
  are skipped and listed in `warnings` instead. A value of the wrong type, a text longer than `maxLength`, a `radio`
  or `list` value that is not among its `options` (an editable `combo` takes any text), several values for a `list`
  without `multiSelect`, a read-only field, a `button` or a `signature` is `INVALID_ARGUMENT`. Appearances come from
  PDFBox with the form's own fonts; a value the field font cannot encode (Chinese, Japanese, Korean, emoji) gets the
  Canvas appearance of D60 and `NeedAppearances`. Static XFA is filled through the AcroForm and removed; dynamic XFA
  is `UNSUPPORTED`. Field JavaScript (calculation, validation, formatting) does not run, and changing a signed
  document invalidates its signatures: each gives one warning. `filled` counts the fields whose value was set.
- `stamp` (D60, D61): draws every item on the pages of its `pages` range; see "Stamp items". `displayName` feeds
  `{name}`. Items beyond `MAX_STAMP_ITEMS` (64) or images beyond `MAX_STAMP_IMAGES` (16) are `LIMIT_EXCEEDED`, an
  empty `items` array, an unknown `type`, `layer` or position name, an `image` index outside `0..imageCount-1` or an
  input count unlike `2 + imageCount + (hasFont ? 1 : 0)` is `INVALID_ARGUMENT`; an image the plugin cannot decode is
  `INVALID_ARGUMENT`, one above `MAX_RENDER_PIXELS` pixels `LIMIT_EXCEEDED`.
- `addTextLayer` (D54, D63): writes one invisible text layer per payload layer; a page that already carries text is
  left alone unless `force` is true (`skippedPages` counts those, `layerPages` the pages written, `lines` the lines
  written). More than `MAX_TEXT_LAYER_LINES` (200,000) lines in total is `LIMIT_EXCEEDED`, a page listed twice or a
  non-positive `width` / `height` is `INVALID_ARGUMENT`, a page outside the document `PAGE_OUT_OF_RANGE`.
- `compress` (D55, D57, D64, D65): resamples images above `imageDpi` (`MIN_IMAGE_DPI` 36 to `MAX_IMAGE_DPI` 1200,
  default `DEFAULT_IMAGE_DPI` 150) and re-encodes them as JPEG with `imageQuality` (`MIN_QUALITY` to `MAX_QUALITY`,
  default `DEFAULT_IMAGE_QUALITY` 75); values outside those ranges are `INVALID_ARGUMENT`. `removeMetadata` drops
  XMP, the document information except `producer`, and page thumbnails. `objectStreams` (default
  `DEFAULT_OBJECT_STREAMS`, true) writes object streams and a cross-reference stream; when the reload or the render
  check of `verifying` fails, the plugin writes the classic way instead, adds a warning and answers `objectStreams`
  false. The output may be larger than the source: it is written anyway with a warning, and the script compares
  `sizeBytes` with `sourceBytes` (D57). The presets of D55 are script and interface shortcuts; the request carries
  only the numbers, explicit numbers win over a preset, and both sides read the pairs from `PdfContract`
  (`COMPRESS_PRESETS`, `compressPreset(name)`):

  | Preset | `imageDpi` | `imageQuality` |
  | --- | --- | --- |
  | `low` | 96 (`COMPRESS_LOW_IMAGE_DPI`) | 60 (`COMPRESS_LOW_IMAGE_QUALITY`) |
  | `medium` (`DEFAULT_COMPRESS_PRESET`) | 150 (`DEFAULT_IMAGE_DPI`) | 75 (`DEFAULT_IMAGE_QUALITY`) |
  | `high` | 220 (`COMPRESS_HIGH_IMAGE_DPI`) | 85 (`COMPRESS_HIGH_IMAGE_QUALITY`) |

- `setInfo` (D66): sets each key given, clears each key given as null and keeps the others; `producer` and
  `modificationDate` stay the plugin's. Values longer than `MAX_INFO_VALUE_LENGTH` (32,767 characters) are
  `INVALID_ARGUMENT`. A document with XMP metadata gets the matching XMP properties updated; when the XMP cannot be
  parsed it is removed with a warning.
- `setOutline` (D66): replaces the whole outline; an empty or null `items` removes it. More than
  `MAX_OUTLINE_ITEMS` (10,000) entries over every level or a depth above `MAX_OUTLINE_DEPTH` (32, top-level entries
  being depth 1) is `LIMIT_EXCEEDED`, a page outside the document `PAGE_OUT_OF_RANGE`.

### Payload

The payload is the second input (`PAYLOAD_INPUT_INDEX` 1) of the `PAYLOAD_OPS`: one UTF-8 JSON object without a byte
order mark, at most `MAX_PAYLOAD_BYTES` (16 MiB). The host writes it to a private temporary file, checks the size
before the call (`LIMIT_EXCEEDED`) and passes a read-only descriptor; ownership is that of every input (the host
closes its copy after `run` returned and deletes the file once the operation ended, the plugin duplicates it before it
returns the operation id). The plugin checks the size again (`LIMIT_EXCEEDED`); text that is not JSON, a top-level
value that is not an object, a missing required field or a field of the wrong type is `INVALID_ARGUMENT`. Readers
ignore payload fields they do not know, as they ignore Bundle keys. Structured data never travels in the Bundle,
which keeps only scalar options (D59).

```json
{ "values": { "name": "Zhang San", "agree": true, "city": "Shanghai", "langs": ["en", "zh"], "note": null }, "flatten": ["name"] }
```

- `fillForm`: `values` (required) maps fully qualified names to a String (`text`, `radio`, `combo`, a one-value
  `list`), a Boolean (`checkbox`), a String array (`list`) or null (back to the default value, or empty without one).
  `flatten` is true (every field), false or absent (none) or an array of names (unknown names as in `values`).

```json
{ "items": [
  { "type": "text", "text": "{page} / {total}", "position": "bottom-center", "fontSize": 10 },
  { "type": "image", "image": 0, "position": "top-right", "width": 72, "opacity": 0.5 }
] }
```

- `stamp`: `items` (required, 1 to `MAX_STAMP_ITEMS`), see "Stamp items".

```json
{ "layers": [ { "page": 1, "width": 2480, "height": 3508, "lines": [ { "text": "Line one", "bounds": [180, 240, 1460, 300] } ] } ] }
```

- `addTextLayer`: `layers` (required): `page` (from 1), `width` and `height` (pixels of an image that covers the
  whole displayed page, as rendered for OCR), `lines` with `text` and `bounds` (`[left, top, right, bottom]` in those
  pixels). The plugin maps the pixels onto the displayed page (rotation and crop box) and writes each line as one
  invisible text object (rendering mode 3, font size from the line height, horizontal scaling to the line width) in a
  glyphless Type 0 font embedded once per document. Bounds are clipped to the image; a line with empty text or an
  empty box after clipping is skipped. `layers` may be empty: the plugin then writes the source unchanged
  (`layerPages` 0). The host's `pdf.makeSearchable` (D63, 3-Paper PDF roadmap P6.9 row 2, appendix D Q230) sends
  that when no page of the range needs recognition, so the call still answers with its output file; it chooses the
  pages itself and always sends `force` true, and reports its own `skippedPages`.

```json
{ "info": { "title": "Guide", "author": "AutoJs6", "keywords": null } }
```

- `setInfo`: `info` (required) with any of `title`, `author`, `subject`, `keywords`, `creator`, each a String or null.

```json
{ "items": [ { "title": "Chapter 1", "page": 1, "children": [ { "title": "1.1", "page": 3 } ] }, { "title": "Appendix" } ] }
```

- `setOutline`: `items` (required, may be empty or null): entries with `title` (required), `page` (from 1; absent or 0
  for an entry without a destination, as `getOutline` reports it) and `children`; the flat `level` field of
  `getOutline` is ignored, so a script can pass a rebuilt tree back.

### Stamp items

Positions and sizes refer to the displayed page (after `/Rotate`, inside the crop box), points from its top-left
corner, x to the right and y downwards.

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `type` | String | required | `text` or `image` (`STAMP_TYPES`) |
| `text` | String | required for `text` | at most `MAX_STAMP_TEXT_LENGTH` (4096) characters; `\n` breaks lines; placeholders `{page}`, `{total}`, `{date}` (`yyyy-MM-dd` in the device time zone when the operation starts), `{name}` (`displayName` without a trailing `.pdf` in any case, empty without one); other braces stay as they are |
| `image` | Int | required for `image` | index of the image input from 0 (PNG, JPEG or WebP; transparency is kept) |
| `pages` | String | every page | page range |
| `position` | String or `[x, y]` | `center` | one of `POSITIONS` (`top-left`, `top-center`, `top-right`, `center-left`, `center`, `center-right`, `bottom-left`, `bottom-center`, `bottom-right`): the stamp box, before rotation, is aligned to that spot inset by `margin` (edges only; `center` uses none); `[x, y]`: the top-left corner of the box |
| `offsetX`, `offsetY` | Number | 0 | points added after positioning |
| `rotation` | Number | 0 | degrees counterclockwise around the center of the box |
| `opacity` | Number | 1 | 0 to 1 |
| `fontSize` | Number | fit | points; absent: the size that makes the text as wide as half the displayed page width |
| `color` | String | `#000000` | `#RRGGBB` or `#AARRGGBB` |
| `bold`, `italic` | Boolean | false | text style |
| `tile` | Boolean | false | repeat the rotated box over the whole page in a grid, one copy at the position; at most 4096 copies of one item on one page, more is `LIMIT_EXCEEDED` |
| `gapX`, `gapY` | Number | `DEFAULT_STAMP_TILE_GAP` (72) | points between tiles |
| `layer` | String | `over` | `over` the page content or `under` it (`LAYERS`; under is hidden by opaque content such as a scanned page) |
| `width`, `height` | Number | - | image size in points; one of them keeps the aspect ratio |
| `scale` | Number | - | image only: factor on its size at 72 dpi (one pixel per point), when neither `width` nor `height` is given |
| `margin` | Number | `DEFAULT_STAMP_MARGIN` (36) | points from the page edges for the named positions |
| `pageOffset` | Int | 0 | text only: added to the physical page number that `{page}` shows, from -`MAX_PAGE_OFFSET` to `MAX_PAGE_OFFSET` (1,000,000); `{total}` stays the page count, and a sum below 1 is shown as it is (`0`, `-1`). Not an integer in that range: `INVALID_ARGUMENT`, on image items too (where it does nothing) |

Text lines align to the column of the position (left, center, right; `[x, y]` aligns left). An image without `width`,
`height` or `scale` keeps its size at 72 dpi, scaled down (never up) to fit the displayed page. The text of every text
item is drawn with the font input when `hasFont`, else with the system fonts and their fallback chain (D60).

Tiling is bounded per item and page: a `tile` item whose grid needs more than 4096 copies on one page (a small font
with `gapX` and `gapY` near 0) is `LIMIT_EXCEEDED` with the field path `payload.items[i]` (plugin roadmap appendix D
Q200; the plugin's `StampGeometry.MAX_TILES`, not a contract constant). At the default gaps a 10-point text on A4 makes
about 100 copies.

`pageOffset` lets a script number pages from another start (plugin roadmap appendix D Q211): the host maps
`pdf.stamp({ pageNumbers: { start } })` to `start` minus the first page the item is drawn on, so the first selected
page shows `start`; `{ "type": "text", "text": "{page}", "pages": "3-", "pageOffset": -2 }` shows 1 on page 3, 2 on
page 4 and so on.

### Warning codes

`warnings` keeps the English text of version 1; version 2 gives each entry a stable code, so a reader can show its
own text (plugin roadmap appendix D Q264 (b), Q300 - Q304). Both keys are String arrays of the length and order of
`warnings`:

- `warningCodes` (`PdfContract.KEY_WARNING_CODES`): the code of each entry, one of `PdfWarningCodes.ALL`, or an empty
  string for an entry without code.
- `warningArgs` (`KEY_WARNING_ARGS`): for each entry one compact JSON object with the named arguments of its code
  (`PdfWarningCodes.ARGS`), `{}` for a code without arguments. Values are JSON strings (`reason`, `names`, `op`:
  `PdfWarningCodes.STRING_ARGS`) or integers (every other argument).

Writing. A version-2 plugin writes both keys with every `warnings` array of a completion whose request carries
version 2, the version-1 operations included (`save`, `split`, `encrypt`, `decrypt`, `fromText`, `fromHtml`,
`fromImages`); never without `warnings` and never for a version-1 request. When it drops duplicate warnings
(`fromImages` keeps one entry per distinct text) it drops their codes and arguments with them, so the three arrays
stay aligned. Each English entry keeps the wording and numbers of version 1. Completions stay below
`MAX_EVENT_BYTES`: when the arrays would take a completion above it, the plugin leaves out `warningArgs` first, then
`warningCodes` (Q304), and readers show the English entries.

Reading. Readers ignore Bundle keys they do not know, so a version-1 host reads `warnings` alone. A version-2 reader:

- takes the codes through `PdfWarningCodes.align(codes, warnings.size)`: an absent `warningCodes` (3-Paper PDF 1.0.x,
  a version-1 request) or an array of another length leaves every warning without code; an empty entry or one that
  is not well formed (upper-case ASCII letters, digits and underscores starting with a letter, at most
  `PdfWarningCodes.MAX_CODE_LENGTH` 64 characters) leaves that warning without code;
- shows its own text only for a code it knows (`PdfWarningCodes.isKnown`) whose arguments are all present with the
  right type, and the English entry for every other warning. An absent `warningArgs`, an array of another length or
  an entry that is not a JSON object counts as missing arguments; fields a reader does not know are ignored;
- may pass on well-formed codes it does not know (the host gives them to scripts): later plugin versions may append
  codes to this table. A code never changes its meaning and is never reused.

The host gives scripts the aligned codes as the result member `warningCodes` (a code or null per warning, next to
`warnings`) and shows no warnings itself (Q302, Q303); the tool screens of the plugin show their own text by code
(Q301).

| Code | Operations | Arguments | Meaning |
| --- | --- | --- | --- |
| `IMAGES_UNDECODABLE` | `compress` | `count` | images that cannot be decoded (JPEG 2000, a damaged stream) were kept as they were |
| `IMAGES_TOO_LARGE` | `compress` | `count` | images too large to decode on the device were kept as they were |
| `OBJECT_STREAMS_NOT_USED` | `compress` | `reason` | object streams were not used (a check of `verifying` failed or the writer failed); the output has a classic cross-reference table and `objectStreams` is false |
| `OUTPUT_NOT_SMALLER` | `compress` | `sizeBytes`, `sourceBytes` | the output is not smaller than the source; it was written anyway |
| `OUTLINE_DAMAGED` | `save`, `split` | - | the outline of the source is damaged and was dropped |
| `OUTLINE_NOT_ADJUSTED` | `save`, `split` | `reason` | the outline could not be adjusted to the new pages and was dropped |
| `OWNER_PASSWORD_RANDOM` | `encrypt` | - | no `ownerPassword` was given; a random owner password keeps the permissions in force, so they cannot be lifted and `decrypt` cannot remove the security later |
| `USER_PASSWORD_IS_OWNER` | `encrypt` | - | `userPassword` equals `ownerPassword`; the user password opens as owner, so the permissions are not in force |
| `NOT_ENCRYPTED` | `decrypt` | - | the input is not encrypted; it was copied unchanged |
| `FIELDS_IGNORED` | `fillForm` | `count`, `names`, `more` | with `ignoreMissing`, names that match no form field were ignored |
| `FORM_SCRIPTS_NOT_RUN` | `fillForm` | - | the form has JavaScript actions (format, validation, calculation) that were not run; values they would compute or reformat stay as they are |
| `SIGNATURES_INVALIDATED` | `fillForm` | `count` | the filled copy is rewritten, so its signed signature fields no longer validate |
| `XFA_REMOVED` | `fillForm` | - | the static XFA form data was removed, so readers show the AcroForm values |
| `REMOTE_RESOURCES_BLOCKED` | `fromHtml` | `count` | remote resources were not loaded (D8) |
| `FIT_PAGE_SIZE_USED_A4` | `fromText`, `fromHtml` | `op` | `pageSize` `fit` has no image to fit, A4 was used (Q33) |
| `IMAGE_DOWNSAMPLED` | `fromImages` | `image`, `width`, `height`, `decodedWidth`, `decodedHeight`, `maxPixels` | an image above `MAX_RENDER_PIXELS` was decoded at a lower size; one warning per image |
| `XMP_REMOVED` | `setInfo` | - | the XMP metadata could not be parsed and was removed, so readers do not show its old values |
| `CHARACTERS_REPLACED` | `addTextLayer` | `count`, `limit` | distinct characters outside the Basic Multilingual Plane beyond the first `limit` (2048) were written as U+FFFD |

| Argument | Type | Value |
| --- | --- | --- |
| `count` | integer | how many items the warning concerns (`FIELDS_IGNORED`: every unknown name, listed or not) |
| `reason` | string | English diagnostic of the plugin, not localized, possibly empty |
| `sizeBytes`, `sourceBytes` | integer | sizes of the output and of the source in bytes |
| `names` | string | the first `MAX_LISTED_UNKNOWN_FIELDS` (5) names, each in single quotes, joined by `, ` |
| `more` | integer | names beyond the listed ones, 0 when every name is listed |
| `op` | string | the operation name |
| `image` | integer | position of the image among the inputs, counted from 1 |
| `width`, `height` | integer | size of the image in pixels |
| `decodedWidth`, `decodedHeight` | integer | size the image was decoded at |
| `maxPixels` | integer | the ceiling that was exceeded (`MAX_RENDER_PIXELS`) |
| `limit` | integer | the ceiling the count lies beyond |

```text
warnings     = ["2 images cannot be decoded (for example JPEG 2000 or a damaged stream) and were kept as they were"]
warningCodes = ["IMAGES_UNDECODABLE"]
warningArgs  = ["{\"count\":2}"]
```

### Version 2 ceilings

| Constant | Value | Enforced by |
| --- | --- | --- |
| `MAX_PAYLOAD_BYTES` | 16 MiB | both |
| `DEFAULT_FORM_FIELD_LIMIT` / `MAX_FORM_FIELD_ITEMS` | 500 / 500 entries per page | plugin |
| `MAX_LISTED_UNKNOWN_FIELDS` | 5 names | plugin |
| `MAX_STAMP_ITEMS` / `MAX_STAMP_IMAGES` | 64 / 16 | both |
| `MAX_STAMP_TEXT_LENGTH` | 4096 characters | plugin |
| `DEFAULT_STAMP_MARGIN` / `DEFAULT_STAMP_TILE_GAP` | 36 / 72 points | plugin |
| `MAX_PAGE_OFFSET` | 1,000,000 (stamp `pageOffset` from -1,000,000 to 1,000,000) | both |
| `MAX_TEXT_LAYER_LINES` | 200,000 lines | plugin |
| `MAX_OUTLINE_ITEMS` / `MAX_OUTLINE_DEPTH` | 10,000 / 32 | plugin |
| `MAX_INFO_VALUE_LENGTH` | 32,767 characters | plugin |
| `MIN_IMAGE_DPI` / `MAX_IMAGE_DPI` / `DEFAULT_IMAGE_DPI` | 36 / 1200 / 150 | both |
| `DEFAULT_IMAGE_QUALITY` | 75 (range `MIN_QUALITY` to `MAX_QUALITY`) | both |

### Differences From The Roadmap Appendix C.4 Draft

- `CONTRACT_VERSION` stays 1 as the baseline a plugin declares; the draft named only `MIN_CONTRACT_VERSION` and
  `MAX_CONTRACT_VERSION`. Raising it would have made a plugin built against `pdf-api` 1.1.0 declare
  `pdfContractVersion` 2, which version-1 hosts refuse. `CONTRACT_VERSION_1` and `CONTRACT_VERSION_2` were added.
- The `flatten` (Boolean) and `flattenFields` (String array) keys of `fillForm` became the payload field `flatten`
  (true, false or an array of names), so the field names travel with the values (D59: the Bundle keeps only scalar
  options).
- The `addTextLayer` completion key `pages` became `layerPages` (Int) next to the new `skippedPages` (Int): `pages`
  is the String page range of the requests, and a list of page numbers could exceed `MAX_EVENT_BYTES`.
- Added: the stamp item field `margin`, `DEFAULT_STAMP_MARGIN`, `DEFAULT_STAMP_TILE_GAP`, `MAX_STAMP_TEXT_LENGTH`,
  `MAX_LISTED_UNKNOWN_FIELDS`, `MAX_INFO_VALUE_LENGTH`, `DEFAULT_FORM_FIELD_LIMIT`, the form field entry `signed`, the
  value sets (`FORM_FIELD_TYPES`, `FILLABLE_FORM_FIELD_TYPES`, `XFA_KINDS`, `STAMP_TYPES`, `LAYERS`, `POSITIONS`,
  `PLACEHOLDERS`), `COMPRESS_PRESETS`, `DEFAULT_OBJECT_STREAMS`, `PAYLOAD_INPUT_INDEX`, `PdfOps.V1`, `V2`,
  `RUN_OPS_V1`, `RUN_OPS_V2`, `PAYLOAD_OPS`, `versionOf`, `isAvailable` and `availableIn`.
- Added after P6.1, before the plugin published version 2 (plugin roadmap appendix D Q211 = A, 2026-11-19): the stamp
  item field `pageOffset` and `MAX_PAGE_OFFSET`, so the script option `pageNumbers.start` (and the start number of the
  toolbox page numbers) can be expressed; `pdf-api` stays 1.1.0 and the contract version stays 2.
- Added after P6.1, before the plugin published version 2 (plugin roadmap appendix D Q264 (b), Q300 - Q304,
  2026-11-20): the completion keys `warningCodes` and `warningArgs` with the code table `PdfWarningCodes`, so readers
  can show their own text for the English `warnings`; `pdf-api` stays 1.1.0 and the contract version stays 2.
- The draft's "at most 500 form fields per answer" is `MAX_FORM_FIELD_ITEMS`; the other initial ceilings were kept as
  drafted. Stamp items and images beyond their ceilings are `LIMIT_EXCEEDED`, as every count ceiling of version 1,
  `addTextLayer` and `setOutline` (plugin roadmap appendix D Q185 records that P6.3 drafted `INVALID_ARGUMENT`).

## Host Client (P1.2)

The host side lives in `org.autojs.autojs.core.plugin.pdf`.

- `PdfPluginHost` wraps one `AidlPluginHost` with the action, category and checks of "Discovery And Binding"
  (`preBindValidator` for the service, `validatePluginInfo` for engine, variant, contract version and minimum host),
  the binding flags of `EpubPluginHost` plus `allowActivityStarts` (D29: on API 34 and newer a visible host lets the
  plugin raise its own screens, such as a permission page; appendix D Q21). It offers `discover`, `probe`,
  `queryServiceCount`, `getCapabilities`, `peer`, `openDocument`, `startRun`, `startPayloadRun` (version 2) and
  `openViewer`. It keeps one
  `AidlPluginHost` per entry and picks it with `PdfEntry` ("Packaged apps (P5.5)"). `open`, `run` and
  `openViewer` bind on a dedicated lease without the `RemoteException` retry; a document or operation that answers
  after its caller gave up is closed or cancelled at once. `peer` negotiates the contract version
  (`PdfPeer.negotiate`) and reads `pdfFeatures`; every request is stamped with the negotiated version and every answer
  passes `PdfBundles.answer` (missing answer `INTERNAL`, carried error code as it is, unspoken version
  `PLUGIN_INCOMPATIBLE`).
- `PdfDocumentClient` holds one `IPdfDocument` and its lease: `info`, `outline`, `text`, `search`, `render`,
  `renderToFile`, `planImages`, `extractImage`, `planSplit`, `split`, `save`, `close`, and `formFields` of version 2
  (`supports(op)` asks the negotiated version). A death of the plugin process
  releases the lease and ends the document's running operations with `SESSION_CLOSED`; `close` closes the remote
  document (unless it died) and releases the lease once.
- `PdfPeer` is the negotiated version with the plugin's features: `supports(op)` and `refusal(op, hint)` (P6.1) gate
  the version-2 calls, `pluginVersionFor(version)` names the release the upgrade hint asks for. `PdfRuns.launch`
  checks a `run` operation against the peer before it binds, and `PdfRuns.arrange` lays out the inputs of the payload
  operations (see "Version 2").
- `PdfOperation` is one cancellable `run`, `split` or `save`: progress reaches the listener until the end, the end
  (`onComplete` or `onError`) is delivered once, and `cancel` passes the answered operation id to `IPdfPlugin.cancel`.
  A `run` keeps its own lease until it ends; a plugin death ends it locally with `SESSION_CLOSED`.
- `PdfBinders` is the per-script handle registry (D10): at most `MAX_OPEN_DOCUMENTS` (8) documents, counting opens in
  flight (a slot is reserved before `open` and given back when it fails), the ninth is `LIMIT_EXCEEDED`. It also tracks
  running operations and the one viewer session of the script. Closing it at script exit cancels the operations,
  detaches the viewer (`close(false)`, so the viewer stays on screen, D23) and closes the documents, each failure
  isolated; afterwards every registration is refused with `SESSION_CLOSED` and its handle released.
- `PdfViewerLauncher` decides the foreground rule of D21 before the plugin is called: the host launches when one of its
  Activities is visible, below Android 10, or with the display over other apps permission; otherwise
  `UI_REQUIRES_FOREGROUND`. After `openViewer` it resolves the single exported Activity of the plugin package for
  `VIEWER_ACTIVITY_ACTION` (none or several: `PLUGIN_INCOMPATIBLE`) and starts it with the token as its only extra; when
  the start fails, the session is closed with `finish` and the failure is `PLUGIN_UNAVAILABLE`.
- `PdfViewerClient` offers `state`, `goTo` and `close(finish)`. `PdfViewerGate` drops events that arrive before the
  token is known, carry another token or follow the end. The sink sees exactly one close: the plugin's reason
  (`closed`, `replaced`, `timeout`; an unknown reason counts as `closed`), `finished` after `close(true)`, and two
  host-local reasons that never travel over Binder: `host` after `close(false)` and `error` when the plugin process
  died.
- `PdfBitmapReceiver` turns a `render` answer into a bitmap. The host asks for `sharedMemory` only on API 27 and newer
  when the plugin lists `render.sharedMemory`, otherwise for `file`, and always passes a fallback file under
  `cacheDir/pdf-render/` (deleted after the call; leftovers older than an hour are swept). Region layout (`rowBytes` a
  multiple of 4, at least `width * 4`, region at least `rowBytes * height`), sizes above `MAX_RENDER_PIXELS`, a PNG
  above `MAX_RENDER_FILE_BYTES` or unlike its `sizeBytes`, a missing signature and a decoded size unlike the answer are
  `INTERNAL`; a bitmap that does not fit the memory is `LIMIT_EXCEEDED`. The region is closed on every path.
- `PdfErrorMapper` maps failures by phase (discovery, open, call, transfer): an encoded `CODE: message` keeps its code,
  unknown codes become `INTERNAL` with the original code in the message, a dead object or `RemoteException` is
  `PLUGIN_UNAVAILABLE` while binding or opening and `SESSION_CLOSED` afterwards, timeouts are `TIMEOUT`, cancellation
  and interruption `CANCELLED`, `FileNotFoundException` `FILE_NOT_FOUND`, other I/O `IO_ERROR`; messages are cut to
  `MAX_ERROR_MESSAGE_BYTES` without splitting a surrogate pair.
- `PdfScriptCapabilities` is the capability table of the script module (appendix D Q20): every method needs `files`;
  methods that write an output (`renderToFile`, `extractImages`, `merge`, `split`, `extract`, `delete`, `reorder`,
  `rotate`, `fromImages`, `fromText`, `fromHtml`, `encrypt`, `decrypt`, `PdfDocument.save`, ...) add `files.write`;
  `pdf.view` and the `PdfViewSession` methods add `ui`; `text` with `ocr: true` or `'always'` adds `ocr` (D19). An
  `Async` suffix needs the same capabilities. The names are those of `NodeBridgePermissionManifest`.

Wiring done by later items: the script runtime owns one `PdfService` (and its `PdfBinders`) and closes it at exit,
registered with `RuntimeResourceScope` together with the `pdf` module (P1.3); the OCR branch of `text` (P1.4,
`PdfOcr`); the Node and Bun bridges declare their `pdf` module through `PdfScriptCapabilities.requiredFor` (P1.5,
`RuntimePdfBridge`, see `runtime-pdf-2026-11-12.md`). JVM tests: `PdfErrorMapperTest`,
`PdfBindersTest`, `PdfBitmapReceiverTest` (both receiving paths), `PdfPeerTest`, `PdfOperationTest`,
`PdfViewerLauncherTest`, `PdfScriptCapabilitiesTest`, and for version 2 `PdfContractVersion2Test` (negotiation, the
`UNSUPPORTED` refusal with the hint while fake Binder objects record no call, the payload input order) and
`PdfRuntimeMessagesTest` (the hint in eleven languages). The cross-process check of the binding runs on a device
(`PdfPluginBindingDeviceTest`, driven by `tools/paper-pdf/device_check.py`): with the plugin's debug build (e1b9e8c) and a
debug host of build 6641 on AVD_API_33, `pdf.isAvailable()` is true and `getInfo` answers 3 pages for the 3-page
fixture over the real Binder (contract 1, 2026-11-13); without the plugin `isAvailable()` is false.

## Host Registration And File Manager (P1.6)

- Plugin Center: both discovery tables of `InstalledPluginRepository` (the probe branch of `PdfPluginHost.ACTION_PDF`
  and the PDF service query), the engine map of `PluginCenterViewModel` (`pdf` to `org.autojs.plugin.PDF`), the probe
  of `PluginCenterFragment`, and the manifest queries of the official package and of the PDF service. The package also
  exports the common INFO service and the Explorer Action service; the Plugin Center lists it once, keyed by the INFO
  endpoint, and scripts bind the PDF service.
- Default enable (roadmap D14): `PluginDefaultEnabledPolicy` enables every engine outside its official-signer list by
  default, so `pdf` needs no entry there; a saved user choice still wins.
- Install wizard: `entry(official("three.paper.pdf"), "Three Paper PDF", FILE_MANAGER)`, after 3-Folio EPUB and
  outside the standard and minimal presets. The wizard builds rows only for catalog entries that the official index
  lists, so the row appears once roadmap P5.4 admits the plugin. The Plugin Center description comes from the plugin's
  official index entry in ten languages (written at P5.4); the host adds only the fallback name
  `plugin_three_paper_pdf_name` in its eleven `values` directories (plugin roadmap appendix D Q41).
- File manager: `FileUtils.TYPE.PDF` uses `TypeDataHolder.PDF_VIEWER` (`IDENTITY_PREVIEWABLE`, `PreviewerType.PDF`),
  so a tap on a `.pdf` file (or a PDF entry of an archive) goes to `ExplorerPluginActionController`, which launches the
  primary open action of the plugin's Explorer Action service. Without the plugin, or with it switched off,
  `ExplorerDocumentPreviewerPluginUi.showUnavailableDialog` offers the Plugin Center or another app
  (`application/pdf`). `ExplorerDocumentPreviewerPluginUi.specFor(TYPE.PDF)` names `PdfIds.OFFICIAL_PACKAGE`
  and the fallback name. A PDF inside an archive is extracted up to 512 MiB (`MAX_ARCHIVE_PDF_BYTES`, twice the EPUB
  limit, plugin roadmap appendix D Q40). The type is not externally editable, so the edit button of the list item is gone;
  "Open by other apps" stays in the guidance dialog and the "More" menu (Q42). Opening a file with the plugin
  installed needs the primary open action of the plugin's Explorer Action service (plugin roadmap P3.1 and P3.3); a
  plugin without it shows the "upgrade required" text of the same dialog.
- File manager tools (plugin roadmap P3.3): the overflow tools of one PDF and the merge of a selection come from the
  plugin's Explorer Action catalog through the generic matcher, so a selection matches only when every item is a PDF
  (`application/pdf` or the extension `pdf` in any case) of the same directory, at most `MAX_TARGETS_PER_REQUEST` (128)
  items. The catalog has no minimum target count; `ExplorerPdfActionPolicy` lets a selection toolbar action of the
  official package match only from 2 targets, so one selected PDF offers no merge (plugin roadmap appendix D Q80).
  Archive entries and privileged items get no plugin selection action. JVM test: `ExplorerPdfEntryPointsTest`.
- Changelog: two 6.8.1 entries in the ten `.changelog/lang_*.json` files (the `pdf` module under features, the file
  manager entry next to the other file manager items). The Node.js and Bun `pdf` facades and the documentation links
  join later entries (plugin roadmap appendix D Q28, P5.1, P5.3).
- JVM tests: `DocumentPreviewerFileTypeTest` (the `.pdf` mapping regardless of content, the previewer spec, the 512 MiB
  archive limit, the guidance fallback) and `PluginCenterPdfRegistrationTest` (engine map, both discovery tables, the
  probe, the INFO endpoint of the multi-service package, the default enable, the wizard entry and its row once the
  index lists the plugin, the manifest queries, and a 6.8.0 host refused by the plugin's 6641).

### Minimum host build

`PdfIds.REQUIRED_HOST_VERSION_CODE` and the plugin's `requiresHostVersion` are both 6641. Host `VERSION_BUILD` is the
whole versionCode (no offset since `ef27581df9`); it was 6640 when the P1.1 - P1.6 commits landed and stays 6640
during 6.8.1 development, and 6640 is also the public 6.8.0 build without them, so the first build that can carry them
is 6641 (the precedent of the alarm, camera and Java Libraries modules; the alarm roadmap kept 6641 at its release
step). The plugin center therefore shows the plugin as incompatible on a public 6.8.0 host (6640 < 6641), as roadmap
D41 and Q8 intend. A local debug host stays at 6640 until `VERSION_BUILD` is raised, so device tests of the plugin
need a host build with `VERSION_BUILD` 6641. Roadmap P5.4 writes back the build the release depends on: 6641 unless
the 6.8.1 release raises `VERSION_BUILD` differently before the plugin is published (plugin roadmap appendix D Q43).

## Differences From The Roadmap Appendix C Draft

- `KEY_FONT_PATH` and `KEY_HTML` are gone: the plugin never reads script paths (D7), so the font of `fromText` is its
  second input and the HTML of `fromHtml` is its first input, both written or opened by the host.
- Added keys: `op`, `errorCode`, `errorMessage`, `warnings`, `passwords` (merge), `displayNames` (merge),
  `javaScript` (fromHtml), `transport`, the `getText` answer keys (`texts`, `pageNumbers`, `hasMore`, `nextPage`,
  `nextOffset`), `items`, `rotatePages`, `deletePages`, `index`, the `getInfo` answer keys, `zoom` and `visible`.
- Added `PdfOps` (appendix C.2 names, plus `RUN_OPS` and `CANCELLABLE`), `PdfIds.CATEGORY` and
  `PdfIds.REQUIRED_HOST_VERSION_CODE` (6641).
- The capability `limits.*` of the draft became `pdfMaxOpenDocuments`, `pdfMaxRenderPixels` and
  `pdfRenderConcurrency`; `render.sharedMemory`, `generate.html` and `crypto.aes256` (plus `viewer`) are values of
  `pdfFeatures`, next to `pdfContractVersion`, `pdfMaxContractVersion` and `pdfPdfboxVersion`.
- `MAX_TEXT_CHARS_PER_CALL` is 262,144 characters: 512 KiB as UTF-16 keeps one answer below the 1 MiB Binder buffer.
- Added ceilings: `MAX_SEARCH_HITS`, the paged `planImages`, `MAX_DOCUMENTS_PER_HOST`, `MAX_ANSWER_BYTES`,
  `MAX_EVENT_BYTES`, `MAX_RUN_INPUTS`, `MAX_SPLIT_OUTPUTS`, `MAX_TEXT_INPUT_BYTES`, `MAX_PASSWORD_LENGTH`.
- No default operation timeout (appendix D Q7).
