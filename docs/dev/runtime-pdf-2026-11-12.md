# Runtime PDF bridge (host side)

3-Paper PDF roadmap P1.5. The host answers the `pdf` module of the Node and Bun bridges with the method table, argument
rules, outputs and per-script service of Rhino's `pdf` (P1.3, P1.4). This document records the host contract as of the
P1.5 commit. The JavaScript facades (`autojs6:pdf`, `$autojs.pdf`, Bun `host.pdf`), their declarations and the device
acceptance belong to the Node / Bun Runtime repositories and the integration card; they are not part of this change.

## Pieces

| Piece | Role |
|---|---|
| `engine/RuntimePdfBridge.kt` | `RuntimeOperationClients` family `pdf`: operations, render targets, documents, viewer events, capabilities |
| `engine/NodeBridgeProtocol.kt` | `NodeBridgeModules.PDF = "pdf"`, the `open / start / poll / cancel / close` method table, one bridge per execution |
| `engine/NodeBridgePermissionManifest.kt` | `pdf` requests declare `RuntimePdfBridge.capabilities(method, argsJson)` |
| `core/plugin/bun/BunHostCapabilityGrants.kt` | `pdf.control` grant in `PLUGIN_FAMILY` (default off, packaged capability) |
| `engine/BunAutomationBridge.kt` | `pdf.control` routes to the `pdf` module with the same five methods; OCR also needs `ocr.control` |
| `engine/BunHostCapabilityBroker.kt` | Streaming route; the Bun provider manifest gains `files`, `files.write`, `ui` for `pdf.control` |
| `res/xml/fragment_plugin_settings_preferences_official.xml` | Switch `plugin_bun_pdf_control_grant` with the 11 `bun_pdf_control_grant` strings |

The Rhino module and the bridge share `PdfService`, `PdfMethods` (argument parsing of the 18 table methods and the
document methods), `PdfScriptArguments`, `PdfScriptValues`, `PdfOutputPaths` and `PdfScriptCapabilities`. A method
added to the table reaches both runtimes; `RuntimePdfBridgeTest` fails when the operation list and the Rhino method list
drift apart.

## Wire protocol

The family uses the generic operation client of `RuntimeOperationClients`:

- `open []` answers `{ id }`, a client owned by the execution (Node main thread or Worker, Bun execution).
- `start [clientId, operation, args]` answers `{ id }` of the operation; `args` is the JSON array of the script
  arguments. Trailing `null` values do not count, as in Rhino.
- `poll [clientId, [operationIds]]` answers at most 3 Base64 fragments `{ id, data, last }`; the joined fragments of one
  event are the UTF-8 JSON `{ type, value }`.
- `cancel [clientId, operationId]` cancels the job, drops its queued events and releases what it created (an `open`
  closes its document, a `view` disconnects its viewer without a `close` event).
- `close [clientId]` ends the client: running jobs are cancelled, documents closed, viewers left to the user.

Event types: `resolve` (the answer), `reject` (`{ code, message }`, the `PdfErrorCodes` of Rhino's `PdfError`),
`progress` (`{ opId, percent, stage, current, total }`, the object of Rhino's `onProgress`; OCR pages have stage `ocr`)
and, for `view`, `event`. A failure of the bridge call itself carries `ERR_AUTOJS6_PDF_<code>`. Progress events are
dropped while 1024 events of the operation are undrained (`MAX_PENDING_EVENTS`); there is no default timeout (Q7). The
Node and Bun facades turn `signal` and `timeoutMs` (3-Paper board Q93 C) into `cancel` on their side; the bridge never
sees either option.

## Operations

| Script method | Operation | Arguments after the operation | Answer |
|---|---|---|---|
| `pdf.<m>` for the 18 table methods (`info`, `text`, ..., `encrypt`, `decrypt`) | `<m>` | as in Rhino | as in Rhino; `text` answers `{ texts, pages, sources }` (Q22) |
| `pdf.render` | `render` | `path, page, options?` | `{ path, width, height, format, sizeBytes }` or `{ base64, width, height, format, sizeBytes }` |
| `pdf.open` | `open` | `path, options?` | `{ id, path, pageCount }` |
| `pdf.view` | `view` | `path, options?` | `{ id, path }`, then `event` events |
| `pdf.isAvailable` | `isAvailable` | none | boolean |
| `PdfDocument.<m>` (`info`, `pageCount`, `pageSize`, `text`, `outline`, `search`, `render`, `renderToFile`, `images`, `extractImages`, `save`, `close`) | `document.<m>` | `documentId, ...` | as in Rhino; `render` as `pdf.render` |
| `PdfViewSession.goTo / state / close` | `view.goTo / view.state / view.close` | `sessionId, ...` | `null`, `{ page, pageCount, zoom, token, visible }`, `null` |

`Async` names are facade aliases: every bridge operation is already asynchronous. `PdfViewSession.on` is implemented by
the facade on the event stream. `documentId` and `sessionId` are the `id` that `open` and `view` answered; they are
valid only within the client that answered them.

### Differences from Rhino

Only what JSON cannot carry differs:

- `render` returns no `ImageWrapper`. It renders PNG and writes it to `options.output`, or by default to
  `.pdf-render/<source>-render-p<page>-<time>.png` under the script's working directory. With `encoding: 'base64'`
  it answers the PNG as Base64 text; a PNG above 16 MiB is `LIMIT_EXCEEDED` (Q27). `output` and `encoding` exclude
  each other, and `encoding` accepts only `'base64'`.
- `PdfDocument.render` refuses `password`: the document is already open.
- The viewer's `page` and `close` events (`{ type: 'page', page, pageCount }`, `{ type: 'close', reason }`) arrive on
  the event stream of the `view` operation after its `resolve`. A script that leaves 1024 events undrained gets
  `close` with reason `overflow` and the viewer stays with the user (Q27).
- Paths resolve against the execution's working directory (`engineInfo.cwd`), like other Node bridge modules; default
  outputs of the other methods are those of Rhino (`/sdcard/Documents/3-Paper PDF/...`).

## Capabilities and grants

Node requests declare the capabilities of `PdfScriptCapabilities.requiredFor` for the script method of a `start`
(Q20): `files` for every method, `files.write` for writers, `ui` for `view` and the session methods, `ocr` for `text`
with `ocr: true` or `'always'`. A `render` that writes a file adds `files.write` (Q27); a Base64 `render` needs `files`
only. `open`, `poll`, `cancel` and `close` need none; an unknown or malformed `start` needs `files`.

Bun uses the separate, default-off grant `pdf.control` (D13, like `epub.control`). It covers every operation except
OCR: a `text` / `document.text` start with OCR also needs `ocr.control` (Q26). The Bun provider manifest declares
`files`, `files.write` and `ui` when `pdf.control` is granted; these do not enter `BunAutomationBridge.nodeCapabilities`,
so flow tools and packaged builds do not gain file access through `pdf.control`. A cancelled or abandoned Bun `open`
closes its client like the other streaming families.

## Tests

`RuntimePdfBridgeTest` (7 tests): the operation list against `PdfScriptCapabilities.ALL_METHODS`, the table methods
against `PdfMethods`, the declared capabilities of every operation (writers, viewer, OCR modes, `document.text`, file
and Base64 `render`, malformed requests), the Bun grant and provider capabilities, render targets, document / session
ids and the JSON encoding of arguments, results and `PdfTexts`. `RuntimePluginFamilyGrantTest` covers `pdf.control` in
the plugin family. The shared table is covered by the P1.3 / P1.4 tests (`PdfMethodsTest`, `PdfScriptArgumentsTest`,
`PdfOcrTest`, ...).

## Left to later items

- Node / Bun Runtime: JavaScript facades, `PdfError` / `PdfDocument` / `PdfViewSession` wrappers, declarations and
  conformance tests (board pending item).
- api-coverage: the `pdf` exports are pending for the Node and Bun columns until those facades land; documentation,
  declarations and Ace completion come with 3-Paper PDF P5.1 / P5.2.
- Device acceptance of both bridges belongs to the integration card.
