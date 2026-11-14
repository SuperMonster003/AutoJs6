# Runtime xlsx bridge (host side)

3-Tally Sheet roadmap P1.4. The host answers the `xlsx` module of the Node and Bun bridges with the method tables,
argument rules, outputs and per-client service of Rhino's `xlsx` (P1.3). This document records the host contract as of
the P1.4 commit. The JavaScript facades (`autojs6:xlsx`, `$autojs.xlsx`, Bun `host.xlsx`), their declarations and the
device scripts of both bridges belong to the Node / Bun Runtime repositories and the facade card (Q24); they are not part
of this change.

## Pieces

| Piece | Role |
|---|---|
| `engine/RuntimeXlsxBridge.kt` | `RuntimeOperationClients` family `xlsx`: operations, object references, `eachRow` chunks, viewer events, capabilities |
| `engine/NodeBridgeProtocol.kt` | `NodeBridgeModules.XLSX = "xlsx"`, the `open / stage / start / poll / cancel / close` method table (`RuntimeOperationClients.STAGED_METHODS`, Q41 (a)), one bridge per execution |
| `engine/NodeBridgePermissionManifest.kt` | `xlsx` requests declare `RuntimeXlsxBridge.capabilities(method, argsJson)` |
| `core/plugin/bun/BunHostCapabilityGrants.kt` | `xlsx.control` grant in `PLUGIN_FAMILY` (default off, packaged capability) |
| `engine/BunAutomationBridge.kt` | `xlsx.control` routes to the `xlsx` module with the same six methods |
| `engine/BunHostCapabilityBroker.kt` | Streaming route; the Bun provider manifest gains `files`, `files.write`, `ui` for `xlsx.control` |
| `res/xml/fragment_plugin_settings_preferences_official.xml` | Switch `plugin_bun_xlsx_control_grant` with the 11 `bun_xlsx_control_grant` strings |
| `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` | Packaged Node / Bun projects that may use `xlsx` receive the normal permission of the 3-Tally Sheet entry (Q20 (b)) |

The Rhino module and the bridge share the engine-neutral layer `runtime/api/xlsx`: `XlsxService`, `XlsxOperations`, the
handles (`XlsxWorkbookHandle`, `XlsxSheetHandle`, `XlsxWriterHandle`, `XlsxViewHandle`) with their method tables,
`XlsxOptions`, `XlsxRuns` and `XlsxScriptCapabilities`. A method added to a table reaches both runtimes;
`RuntimeXlsxBridgeTest` fails when the operation list and the Rhino method lists drift apart.

The layout options of `write` / `writeAll` (`styles`, `columnWidths`, `rowHeights`, `merges`, `freeze`, `autoFilter`,
appendix D Q22 (b), after the P1.4 commit) are checked by `XlsxLayout` and travel as optional keys of the last
`writeRows` chunk of each sheet (`XlsxRowWrite` in `XlsxOperations`); the plugin applies them after the rows. The
P1.3 implementation that called `sheetInfo`, `setStyles` and `setSheetProps` after the rows is gone. Because the change
lies in the shared layer, the Node and Bun bridges send the same requests without a change of their own; `append` takes
the same layout options for the appended block (roadmap appendix D Q25 (b)), the object layer keeps `setStyles` /
`setSheetProps` and the streaming writer keeps its `addSheet` keys (D61). See `plugin-xlsx-contract.md` > Layout on
writeRows.

## Wire protocol

The family uses the generic operation client of `RuntimeOperationClients`:

- `open []` answers `{ id }`, a client owned by the execution (Node main thread or Worker, Bun execution).
- `stage [clientId, uploadId | null, piece]` appends `piece`, Base64 of a part of the UTF-8 JSON argument array, to an
  upload (`null` starts one) and answers `{ id }` of the upload (appendix D Q41 (a)). Arguments above one bridge request
  (the Node broker takes 32 KiB of arguments, Bun 64 KiB per request; 1000 Writer rows are often more) reach the host
  this way: the facades stage a payload whose JSON exceeds 24 KiB in 16 KiB pieces. One client keeps at most 64 MiB of
  staged bytes (`MAX_STAGED_BYTES`); a piece above it drops its upload and fails with `LIMIT_EXCEEDED`. Uploads end
  with their `start` or the client. `stage` declares no capability; the `start` that takes the upload declares them.
- `start [clientId, operation, args]` answers `{ id }` of the operation; `args` is the JSON array of the script
  arguments, or the id of a staged upload, which `start` takes once. Argument counts are checked as in Rhino (a
  trailing `null` counts, as a trailing `undefined` does there).
- `poll [clientId, [operationIds]]` answers at most 3 Base64 fragments `{ id, data, last }`; the joined fragments of one
  event are the UTF-8 JSON `{ type, value }`.
- `cancel [clientId, operationId]` cancels the job, drops its queued events and releases what it created (an `open` /
  `create` closes its workbook, a `createWriter` discards its output, a `view` detaches its viewer without a `close`
  event, an `eachRow` stops reading).
- `close [clientId]` ends the client: running jobs are cancelled, workbooks and writers closed (unfinished outputs
  discarded), viewers left to the user, as at Rhino's script exit.

Event types: `resolve` (the answer), `reject` (`{ code, message }`, the `XlsxErrorCodes` of Rhino's `XlsxError`),
`progress` (the object of Rhino's `onProgress`), `rows` for `sheet.eachRow` and `event` for `view`. A failure of the
bridge call itself carries `ERR_AUTOJS6_XLSX_<code>`. Progress events are dropped while 1024 events of the operation are
undrained (`MAX_PENDING_EVENTS`); there is no default timeout.

Dates travel as `{ "$d": epochMillis }` both ways (D31): in arguments, rows, cells and results. Any other value is
plain JSON.

## Operations

| Script method | Operation | Arguments after the operation | Answer |
|---|---|---|---|
| `xlsx.<m>` (`info`, `sheetNames`, `read`, `readAll`, `write`, `writeAll`, `append`, `convert`, `toCsv`, `merge`, `split`, `dedupe`, `recalc`, `encrypt`, `decrypt`, `sniff`) | `<m>` | as in Rhino | as in Rhino |
| `xlsx.open` / `xlsx.create` / `xlsx.createWriter` | `open` / `create` / `createWriter` | as in Rhino | `{ id, type: 'Workbook', format, mode }` / `{ id, type: 'Writer', format }` |
| `xlsx.view` | `view` | `pathOrRows, options?` | `{ id, type: 'SheetViewSession' }`, then `event` events |
| `xlsx.isAvailable` | `isAvailable` | none | boolean |
| `Workbook.<m>` (`info`, `sheetNames`, `sheet`, `addSheet`, `removeSheet`, `renameSheet`, `copySheet`, `moveSheet`, `setSheetHidden`, `createStyle`, `recalc`, `save`, `close`) | `workbook.<m>` | `workbookId, ...` | as in Rhino; `sheet` / `addSheet` answer `{ id, type: 'Sheet', name, workbook }` |
| `Sheet.<m>` (`read`, `cell`, `set`, `setRows`, `append`, ..., `find`, `sort`; the table of `XlsxSheetHandle` without `info`) | `sheet.<m>` | `sheetId, ...` | as in Rhino |
| `Sheet.eachRow` | `sheet.eachRow` | `sheetId, options?` | the number of rows delivered, after the `rows` events |
| `Writer.<m>` (`addSheet`, `addRow`, `addRows`, `close`, `abort`) | `writer.<m>` | `writerId, ...` | as in Rhino |
| `SheetViewSession.<m>` (`update`, `select`, `state`, `close`) | `view.<m>` | `sessionId, ...` | as in Rhino; `close` answers `null` |
| live properties | `workbook.properties` / `sheet.properties` / `writer.properties` | `id` | `{ format, mode, isClosed }` / `{ name, index, rows, cols, dimension }` / `{ format, rowCount }` |

`Async` names are facade aliases: every bridge operation is already asynchronous. `SheetViewSession.on` is implemented
by the facade on the event stream. An object id is the id of the operation that first answered the object; the same
object always answers the same id (a second `workbook.sheet` of one sheet answers the first id). Ids are valid only
within the client that answered them; an unknown or closed id is `SESSION_CLOSED`, a value that is not an id is
`INVALID_ARGUMENT`. Closing a workbook drops its sheets; closing or aborting a writer drops the writer.

### Differences from Rhino

Only what JSON cannot carry differs:

- `Sheet.eachRow(callback, options?)` becomes `sheet.eachRow(sheetId, options?)`: the rows arrive as `rows` events
  `{ rows, startRow }`, one per chunk of the plugin. The reader waits while 2 chunks are undrained
  (`EACH_ROW_PENDING_CHUNKS`), so a slow script holds the plugin back instead of filling the host. Cancelling the
  operation is the early stop of Rhino's callback returning `false`.
- The object properties of Rhino (`workbook.format`, `sheet.rows`, `writer.rowCount`, ...) are read with the
  `<kind>.properties` operations; the references carry the values that do not change.
- The viewer's `select` and `close` events (`{ type: 'select', sheet, row, col, values }`, `{ type: 'close', reason }`)
  arrive on the event stream of the `view` operation after its `resolve`. `view.close` without `{ finish: true }` ends
  the stream without a `close` event and leaves the viewer to the user, as in Rhino; with `finish` the plugin answers
  the `close` event of reason `finished`. A script that leaves 1024 events undrained gets `close` with reason
  `overflow` and the viewer stays with the user.
- Paths resolve against the execution's working directory (`engineInfo.cwd`), like other Node bridge modules; default
  outputs are those of Rhino.

## Capabilities and grants

Node requests declare the capabilities of `XlsxScriptCapabilities.requiredFor` for the script method of a `start`
(Q23 (a)): `files` for every method, `files.write` for the writing methods (`write`, `writeAll`, `append`, `convert`,
`toCsv`, `merge`, `split`, `dedupe`, `recalc`, `encrypt`, `decrypt`, `createWriter`, every `Writer` method and
`Workbook.save`), `ui` for `view` and the session methods. `open`, `poll`, `cancel` and `close` need none; an unknown or
malformed `start` needs `files`.

Bun uses the separate, default-off grant `xlsx.control`, one grant for every operation. Like `pdf.control` it is a
member of `PLUGIN_FAMILY` (stored and switched through the family's generic preference), not a grant with its own
accessors like `epub.control`, which the earlier plan named as the model. The Bun provider manifest
declares `files`, `files.write` and `ui` when `xlsx.control` is granted; these do not enter
`BunAutomationBridge.nodeCapabilities`, so flow tools and packaged builds do not gain file access through
`xlsx.control`. A cancelled or abandoned Bun `open` closes its client like the other streaming families.

Packaged builds (Q20 (b)): the shell gains `org.autojs.plugin.xlsx.permission.RUNTIME`, the normal permission of the
packaged 3-Tally Sheet entry, when a Bun project declares `xlsx.control`, when a Node project may read files (its
manifest is not enforced, or it declares `files`), and for a Rhino project always (Q86 (a), 2026-11-14, as pdf Q150 (a);
`RemoteApkBuildRequestPreparer.requiresXlsxPackagedPermission`), so a packaged Rhino app needs no `permissions` entry in
`project.json`. The `xlsx` module has no capability of its own, so the Node and Rhino rules may add the permission to a
project that never calls `xlsx`; the permission is a normal one and grants nothing without the plugin.

## Tests

`RuntimeXlsxBridgeTest` (6 tests): the operation list against the Rhino method lists of `XlsxScriptCapabilities` and the
handle tables, the declared capabilities of every operation (equal to `requiredFor`, writers, viewer, malformed and
client requests), the Bun grant, reference ids and argument counts, the JSON encoding of dates, arguments and results,
and the refusal of unknown ids before the plugin is bound. `BunAutomationPolicyTest` counts the five `xlsx.control`
methods; `RuntimePluginFamilyGrantTest` covers `xlsx.control` in the plugin family. The shared layer is covered by the
P1.3 tests (`XlsxScriptCapabilitiesTest`, `XlsxScriptArgumentsTest`, ...); `XlsxScriptArgumentsTest` also checks the
contract JSON of the layout keys, that they go only with the last chunk of a sheet and that a write without rows sends
one empty chunk with the header and the layout.

## Left to later items

- Node / Bun Runtime: JavaScript facades, `XlsxError` / `Workbook` / `Sheet` / `Writer` / `SheetViewSession` wrappers,
  declarations and conformance tests (Q24, facade card).
- Device scripts of both bridges come with the facades; P1.4 is verified by the JVM tests above.
- api-coverage: the `xlsx` exports stay pending for the Node and Bun columns until those facades land; documentation,
  declarations and Ace completion come with 3-Tally Sheet P5.
