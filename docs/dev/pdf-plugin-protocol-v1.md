# PDF Plugin Protocol V1

Status: contract version 1, frozen with the host contract module `plugin-api/pdf-api` (3-Paper PDF roadmap P1.1,
decisions D27, D28, appendix C). The implementation is the 3-Paper PDF plugin (package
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

`run` starts one of `PdfOps.RUN_OPS`, named by `op`; inputs and keys per operation:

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
| `UNSUPPORTED` | plugin | the feature is not available on this device or plugin build |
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

`PdfContract.CONTRACT_VERSION`, `MIN_CONTRACT_VERSION` and `MAX_CONTRACT_VERSION` are 1. The host accepts a plugin
whose `pdfContractVersion` lies in its own range, negotiates the smaller of `pdfMaxContractVersion` (or the baseline)
and its own maximum, and writes that version into every request. A later version only appends AIDL methods at the end
of an interface, optional keys and values of open sets; a host must not call a method of a version it did not
negotiate. The Maven library version (`autojs6-pdf-api` 1.0.0) is independent of the contract version.

Before the first release, `displayNames` (merge) and `javaScript` with `DEFAULT_JAVA_SCRIPT` (fromHtml) were added to
version 1 in place (plugin roadmap appendix D Q60): no plugin or host with the earlier keys was published, so there is
no version 2 and no negotiation branch for them; the re-issued `pdf-api.aar` carries both keys. A reader that does not
know them ignores them like any unknown key. The packaged entry literals `PACKAGED_SERVICE_ACTION`,
`PACKAGED_PERMISSION` and `PACKAGED_VIEWER_ACTIVITY_ACTION` were appended to version 1 the same way (roadmap Q145 (b),
D43); a host binds the packaged entry only from a packaged app, so no negotiation is involved.

## Host Client (P1.2)

The host side lives in `org.autojs.autojs.core.plugin.pdf`.

- `PdfPluginHost` wraps one `AidlPluginHost` with the action, category and checks of "Discovery And Binding"
  (`preBindValidator` for the service, `validatePluginInfo` for engine, variant, contract version and minimum host),
  the binding flags of `EpubPluginHost` plus `allowActivityStarts` (D29: on API 34 and newer a visible host lets the
  plugin raise its own screens, such as a permission page; appendix D Q21). It offers `discover`, `probe`,
  `queryServiceCount`, `getCapabilities`, `peer`, `openDocument`, `startRun` and `openViewer`. It keeps one
  `AidlPluginHost` per entry and picks it with `PdfEntry` ("Packaged apps (P5.5)"). `open`, `run` and
  `openViewer` bind on a dedicated lease without the `RemoteException` retry; a document or operation that answers
  after its caller gave up is closed or cancelled at once. `peer` negotiates the contract version
  (`PdfPeer.negotiate`) and reads `pdfFeatures`; every request is stamped with the negotiated version and every answer
  passes `PdfBundles.answer` (missing answer `INTERNAL`, carried error code as it is, unspoken version
  `PLUGIN_INCOMPATIBLE`).
- `PdfDocumentClient` holds one `IPdfDocument` and its lease: `info`, `outline`, `text`, `search`, `render`,
  `renderToFile`, `planImages`, `extractImage`, `planSplit`, `split`, `save`, `close`. A death of the plugin process
  releases the lease and ends the document's running operations with `SESSION_CLOSED`; `close` closes the remote
  document (unless it died) and releases the lease once.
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
`PdfViewerLauncherTest`, `PdfScriptCapabilitiesTest`. The cross-process check of the binding runs on a device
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
