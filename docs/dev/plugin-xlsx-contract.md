# XLSX Plugin Contract V1

Status: contract version 2 (3-Tally Sheet 1.1.0, roadmap P6.1, decisions D234 and D243), which only appends to
version 1; everything up to "Versioning" describes version 1 as published with 3-Tally Sheet 1.0.0, and "Contract
Version 2" below lists what version 2 adds. Version 1 was frozen with the host contract module `plugin-api/xlsx-api`
(3-Tally Sheet roadmap P1.1, decisions D29 to D35, D47, appendix C). The implementation is the 3-Tally Sheet plugin (package
`io.github.supermonster003.autojs6.plugin.three.tally.sheet`, plugin id `three-tally-sheet`, repository
`AutoJs6-Plugin-Three-Tally-Sheet`). The module carries seven AIDL interfaces and the constant tables `XlsxActions`,
`XlsxIds`, `XlsxContract`, `XlsxCapabilityKeys`, `XlsxErrorCodes` and `XlsxOps`; `XlsxAidlOrderTest` freezes the
transaction order and the `oneway` markers, `XlsxContractTest` snapshots the literals. Transactions are numbered in
declaration order, so a later contract version may only append methods and optional keys. The host side (discovery,
binding, handles, row transport, viewer launch) is roadmap P1.2 and lives in `org.autojs.autojs.core.plugin.xlsx`; the
script module `xlsx` (roadmap P1.3, P1.4) is documented in AutoJs6-Documentation, not here; the file manager entry
(roadmap P1.5) is described in "File Manager Previewer" below.

## Decision

Reading, writing, converting, encrypting and viewing xlsx, xlsm, xls, csv and tsv files (Apache POI 5.5.1 relocated
inside the plugin) stay in a separate plugin APK with its own UID and process; nothing of them is loaded into the
AutoJs6 process (roadmap D1, D2). The host contributes discovery, a Binder client per workbook, writer and viewer
session, the row transport between script values and JSON chunks, file transfer through descriptors, the two-step viewer
launch and the script objects.

The plugin never reads script paths. The host resolves every path of a script against the script directory, opens
inputs read-only and creates outputs itself, and passes descriptors. Rows never travel inline in a Bundle: they go
through shared memory or a descriptor as UTF-8 JSON chunks (D31), so no request exceeds `MAX_OPTIONS_BYTES`.

## Discovery And Binding

| Item | Value |
| --- | --- |
| Service action / category | `org.autojs.plugin.XLSX` / `xlsx` (`XlsxActions.SERVICE_ACTION`, `SERVICE_CATEGORY`) |
| Permission | the signature permission `org.autojs.permission.PLUGIN`, declared by the service |
| `PluginInfo.engine` / `variant` | `xlsx` / `default` (`XlsxIds.ENGINE`, `VARIANT_DEFAULT`) |
| Viewer Activity | exported, action `org.autojs.plugin.XLSX_VIEWER_OPEN`, extra `org.autojs.plugin.xlsx.extra.SESSION_TOKEN` |
| Minimum host | `requiresHostVersion` of the plugin; the host refuses a plugin below its own `XlsxIds.REQUIRED_HOST_VERSION_CODE` floor (6641, the first local build after the 6.8.1 baseline 6640, confirmed at roadmap P1.5 together with the plugin `requiredHostVersion`, `ThreeTallySheetContract.REQUIRED_HOST_VERSION` and `.readme/common.json`; roadmap P5.4 writes the local build that carries every host item, D45) |
| Bind flags | `BIND_AUTO_CREATE` as the EPUB host, plus `BIND_ALLOW_ACTIVITY_STARTS` on API 34+ so the plugin can show its storage authorization screen while AutoJs6 is in the background (D32, D58; the EPUB host does not set it) |
| Packaged apps | separate entry appended to version 1 (roadmap Q20 (b), D60, as the EPUB contract): service action `org.autojs.plugin.XLSX_PACKAGED` with category `xlsx` (`XlsxActions.PACKAGED_SERVICE_ACTION`), viewer action `org.autojs.plugin.XLSX_PACKAGED_VIEWER_OPEN` (`PACKAGED_VIEWER_ACTIVITY_ACTION`), both protected by the normal permission `org.autojs.plugin.xlsx.permission.RUNTIME` (`PACKAGED_PERMISSION`) the plugin defines |

Before binding, the host requires an exported and enabled service in the candidate package that declares the plugin
permission and answers the action plus category query of its own package. The plugin info must carry engine `xlsx`,
variant `default`, an `xlsxContractVersion` inside `XlsxContract.MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION` and a
`requiresHostVersion` the running host satisfies. The package name is not pinned (`XlsxIds.DEFAULT_PACKAGE_NAME` names
the official implementation and the missing plugin guide); the plugin center authorization and enable records decide
which installed implementation is used. A plugin turned off in the plugin center answers `PLUGIN_DISABLED` before any
bind.

AutoJs6 itself holding `org.autojs.permission.PLUGIN` binds the signed entry above. Every other application (a packaged
app carrying the runtime, or AutoJs6 without that permission) binds the packaged entry instead: the host requires the
packaged service to declare `PACKAGED_PERMISSION` and answer `PACKAGED_SERVICE_ACTION` plus `xlsx`, and starts the viewer
through the packaged viewer action (`XlsxEntry`, `XlsxViewerLauncher.action`). The host manifest requests
`PACKAGED_PERMISSION` and lists both packaged intents in `<queries>`, so packaged apps built from it inherit them. In the
plugin, the packaged service is a second exported service (a subclass of the signed one) and the packaged viewer an
`activity-alias` of the viewer Activity; its caller check accepts a caller holding `PACKAGED_PERMISSION` instead of the
host signature, and every workbook, writer, viewer session and operation it returns serves only the uid that created it.
The literals were appended to version 1 without changing `CONTRACT_VERSION`: a plugin without the packaged entry simply
stays invisible to packaged apps.

## V1 Binder Surface

```text
IXlsxPlugin
  PluginInfo getInfo()
  Bundle getCapabilities()
  IXlsxWorkbook open(in ParcelFileDescriptor source, in Bundle options)
  IXlsxWorkbook create(in Bundle options)
  IXlsxWriter createWriter(in ParcelFileDescriptor output, in Bundle options)
  long run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)
  void cancel(long opId)
  IXlsxViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IXlsxViewerCallback callback)

IXlsxWorkbook
  Bundle getInfo()
  Bundle getSheetInfo(in Bundle request)
  Bundle readRows(in Bundle request, in ParcelFileDescriptor fallbackOutput)
  long streamRows(in Bundle request, IXlsxRowCallback callback)
  void ackRows(long opId, int chunkIndex)
  Bundle getCell(in Bundle request)
  Bundle find(in Bundle request)
  Bundle writeRows(in Bundle request, in ParcelFileDescriptor input)
  Bundle setCells(in Bundle request)
  Bundle setStyles(in Bundle request)
  Bundle setSheetProps(in Bundle request)
  Bundle addImage(in Bundle request, in ParcelFileDescriptor image)
  Bundle addRule(in Bundle request)
  Bundle getRules(in Bundle request)
  Bundle clearRules(in Bundle request)
  Bundle sheetOps(in Bundle request)
  Bundle rowColumnOps(in Bundle request)
  Bundle recalc(in Bundle request)
  Bundle planSplit(in Bundle request)
  long split(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)
  long save(in Bundle request, in ParcelFileDescriptor output, IXlsxProgressCallback callback)
  void close()

IXlsxWriter
  Bundle addSheet(in Bundle options)
  Bundle addRows(in Bundle request, in ParcelFileDescriptor input)
  long close(in Bundle request, IXlsxProgressCallback callback)
  void abort()

IXlsxViewerSession
  Bundle getState()
  Bundle update(in Bundle request, in ParcelFileDescriptor source)
  void select(in Bundle request)
  void close(in Bundle options)

oneway IXlsxProgressCallback  onProgress(long opId, in Bundle progress), onComplete(long opId, in Bundle result), onError(long opId, in Bundle error)
oneway IXlsxRowCallback       onRows(long opId, in Bundle chunk), onEnd(long opId, in Bundle summary), onError(long opId, in Bundle error)
oneway IXlsxViewerCallback    onSelect(String token, in Bundle event), onClosed(String token, String reason)
```

## Conventions

- Every Bundle the host writes carries `contractVersion` (the negotiated version, see Versioning); every Bundle answer,
  progress, completion, chunk and event bundle of the plugin carries the version of the request.
- A Bundle answer carries either its result keys or `errorCode` plus `errorMessage` (optionally `errorCause`,
  `errorSheet`, `errorRef`). Methods that do not answer with a Bundle (`open`, `create`, `createWriter`, `run`,
  `streamRows`, `split`, `save`, `openViewer`, `select`, the writer `close`) throw across Binder with the message
  `CODE: detail` (`XlsxErrorCodes.encode`). The plugin throws only `IllegalArgumentException`,
  `IllegalStateException` or `SecurityException` (the exception types Binder carries); the host decodes the code from
  the message whatever the class (`XlsxErrorCodes.decode`) and reports a message without a known code as `INTERNAL`.
  `cancel`, `ackRows`, `abort` and the workbook `close` never throw for a stale id or a closed handle.
- Readers ignore Bundle keys they do not know, so later versions can append optional keys. Unknown script option keys
  are refused by the host with `INVALID_ARGUMENT` before any call.
- Rows and columns count from 1 (D34). Columns in requests are letters (`A`, `AA`), ranges use A1 notation (`A1:D20`,
  `B:B`, `3:3`); the host turns script numbers into letters. A request addresses a sheet by `sheet` (name) or
  `sheetIndex` (1-based); with neither, the first visible sheet. A sheet that does not exist fails with
  `SHEET_NOT_FOUND`, a malformed or out-of-format range with `RANGE_INVALID`.
- JSON documents carried inline (`entries`, `rules`, `results`, `info`, `sheetInfo`, `result`, `styles`, `style`,
  `rule`) stay below `MAX_DOCUMENT_BYTES`; requests and options above `MAX_OPTIONS_BYTES` (measured as parcels) fail
  with `LIMIT_EXCEEDED`; `errorMessage` is cut to `MAX_ERROR_MESSAGE_BYTES`.

## Descriptors

- Inputs are read-only descriptors of regular files; `open` and `openViewer` need a seekable source. The host owns
  each input and closes it after the call returned; the plugin duplicates an input it keeps (an open workbook, a viewer
  session, a running operation) and closes its copy when it is done.
- Outputs are writable descriptors of empty files the host created next to their final names. The host owns each
  output and closes its copy after the call returned. A synchronous method (`readRows` into its fallback) has written
  the output when it answers. An asynchronous operation (`run`, `split`, `save`, the writer `close`) duplicates its
  outputs before it returns the operation id, and flushes and closes its copies before `onComplete`. After `onError`
  (including `CANCELLED`) the host deletes the outputs of the operation; a partly written file is never left under the
  final name. `save` always takes an output: saving back to the source path means the host writes a temporary file and
  replaces the source after `onComplete`.
- Outputs whose count depends on the content are created in two steps (D28 of the EPUB and PDF contracts, roadmap
  B.1 `split`): `planSplit` answers `plan` (one file name per output, in output order) and `planId`; the host creates
  one output per entry (it may rename them to avoid collisions) and passes them to `split` with the same `planId`,
  exactly one output per entry in plan order, else `INVALID_ARGUMENT`. A plan is valid until the next `planSplit`, any
  write or the workbook closing; a stale `planId` fails with `INVALID_ARGUMENT`.

## Row Chunks

Rows travel as UTF-8 JSON (D31). A chunk is a JSON array of rows; a row is an array of values, or an object keyed by
column name when the read request set `header` (column names come from the first row of the range, or from
`headerNames` when the request carries them; following roadmap D34, duplicates get the suffixes `_2`, `_3` and so on,
and the n-th empty name of the header row becomes `__EMPTY_n`, counting from 1). The plugin applies the naming, so
every engine of the host receives the same keys. `headerNames` become the keys as given: together with `header` the
first row of the range is still the header row and is skipped, without `header` every row of the range is data. The
header row is the first row of the range whatever `from` / `to` say, which only limit the data rows; the host pages a
header read by sending the keys of the first page as `headerNames` (with `header` still set) from `nextRow` on.

On write, `writeRows` with `header` true first writes a header row at `rowStart` (the `headerNames`, or the keys of the
first object row when absent) and then the chunk; its `rowCount` counts the header row. `headerNames` without `header`
only fixes the column order of object rows (keys not named are ignored, names without a key stay blank), so every
chunk of one write keeps the columns of the first. The writer `addRows` does the same for a sheet added without
`headerNames`: the keys of its first object row become the header row. A writer sheet added with `header` false writes
no header row at all: object rows are written by its `headerNames` (column order only) or, without them, by the keys of
its first object row, and array rows as they are; absent or true keeps the header row (appendix D Q12 (b)). The host
sends `header` false only when the script says so (writer `addSheet`, `createWriter`, and `xlsx.write` / `writeAll` to a
csv or tsv target). A write of no rows still sends one chunk `[]`, so its header row and its layout reach the plugin.

| Value | JSON |
| --- | --- |
| number, string, boolean | the JSON value; NaN and infinities are refused by the host with `INVALID_ARGUMENT` on write |
| blank cell | `null` |
| date or date-time | `{"$d": epochMillis}` (`XlsxContract.FIELD_DATE`), see below |
| error cell (value mode) | its error text, for example `"#DIV/0!"` |
| formula (value mode) | its cached result; `formatted` answers the displayed text instead |

Only a value position is decoded as a date: in an object row, a column named `$d` is an ordinary column. On write a
string starting with `=` is a formula only when the request set `formulas`.

Dates follow appendix D Q7 (a): the plugin reads a date cell in the device default time zone (the 1900 or 1904 date
system per the workbook flag) and answers the instant as epoch milliseconds; the host makes `new Date(epochMillis)`
without any time zone arithmetic. On write the host sends the epoch milliseconds of the script `Date` and the plugin
stores the local date and time of that instant in the device default time zone. Both processes run on the same device,
so the round trip is exact.

With `cells`, every cell is a `CellDetail` object instead of a value: `{"v": value, "f": "SUM(A1:A3)", "t": "n",
"text": "6", "style": 3, "ref": "B4"}`. `t` is one of `CELL_TYPES` (`n` number, `s` string, `b` boolean, `d` date,
`e` error, `z` blank); `f` is absent for constants; `style` is the workbook style id. `getCell` answers the same object
plus `merged` (the A1 range of the merged region holding the cell, absent when not merged).

Chunk sizing: the sender closes a chunk at `ROW_CHUNK_ROWS` rows or before the row that would take it past
`ROW_CHUNK_BYTES`; a single row larger than `ROW_CHUNK_BYTES` travels alone; a single row larger than `MAX_CHUNK_BYTES`
fails with `LIMIT_EXCEEDED` on whichever side encodes it. A chunk bundle carries `chunkIndex` (from 0 within the
operation), `rowStart` (sheet row of its first row), `rowCount`, `chunkBytes` (length of the JSON) and the chunk itself:

- Shared memory (API 27+, when the request set `sharedMemory` and the plugin advertises `xlsxSharedMemory`): the
  writer creates an `android.os.SharedMemory` of exactly `chunkBytes`, writes the JSON, restricts it to `PROT_READ`
  and puts it under `chunkMemory`; the receiver maps it read-only, decodes it and closes it.
- Descriptor: `readRows` writes the JSON at offset 0 of `fallbackOutput` (the host may reuse one private temporary file
  and truncates it before each call); `onRows` carries `chunkFd`, an unlinked temporary file the plugin created, read
  from offset 0; `writeRows`, the writer `addRows` and the viewer `update` take the JSON at offset 0 of their input
  descriptor. In every case exactly `chunkBytes` bytes are read.

Paging and streaming:

- `readRows` answers one chunk. When the range has more rows, the answer carries `hasMore` true and `nextRow`; the host
  repeats the request with `from = nextRow` until `hasMore` is false. A full read of a workbook above
  `MAX_CELLS_FULL_LOAD` cells (or the plugin's own `xlsxMaxCellsFullLoad`) fails with `LIMIT_EXCEEDED` (D7); `limit`,
  `from` / `to` or a streamed workbook keep large files readable.
- `streamRows` returns an operation id and sends chunks of `batch` rows (default and ceiling `ROW_CHUNK_ROWS`) through
  `onRows`, then `onEnd` (`rowCount`, rows sent in total). At most `ROW_STREAM_WINDOW` chunks are sent and not yet
  acknowledged; the host calls `ackRows(opId, chunkIndex)` after it handed a chunk to the script, which keeps memory
  bounded when the script is slower than the plugin. Stopping early is `cancel(opId)`, which ends with `onError`
  `CANCELLED`.
- `writeRows` writes one chunk starting at `rowStart`; the host splits larger arrays into several calls. The writer
  `addRows` appends one chunk to the current sheet and answers `rowCount`, the rows written so far.

## Methods

| Method | Request keys | Answer keys | Notes |
| --- | --- | --- | --- |
| `getCapabilities` | - | see Capabilities | never null; the same bundle as `PluginInfo.capabilities` |
| `open` | `displayName`, `sourceFormat`, `mode`, `password`, `encoding`, `delimiter`, `parseNumbers`, `parseBooleans` | - (returns the workbook) | `mode` one of `MODES` (default `auto`: full when the plugin can load the file within its ceilings, else stream); `PASSWORD_REQUIRED`, `WRONG_PASSWORD`, `INVALID_FILE`, `UNSUPPORTED_FORMAT`; `TOO_MANY_HANDLES` beyond `MAX_PLUGIN_HANDLES` |
| `create` | `format` | - (returns the workbook) | an empty in-memory workbook with one sheet; `save` writes it out |
| `createWriter` | `format`, `encoding`, `delimiter`, `bom`, `password` | - (returns the writer) | SXSSF for xlsx, direct text for csv and tsv; xls has no streaming writer (`UNSUPPORTED_FORMAT`) |
| `getInfo` | - | `info` | see JSON Documents |
| `getSheetInfo` | `sheet` / `sheetIndex` | `sheetInfo` | |
| `readRows` | `range`, `from`, `to`, `header`, `cells`, `formatted`, `blankRows`, `trim`, `limit`, `sharedMemory` | `chunkMemory` or the fallback output, `chunkBytes`, `chunkIndex`, `rowStart`, `rowCount`, `hasMore`, `nextRow` | see Row Chunks |
| `streamRows` | as `readRows` plus `batch` | - (returns the operation id) | chunks through `IXlsxRowCallback` |
| `getCell` | `ref`, `cells`, `formatted` | `value` | JSON of the value, or of the `CellDetail` with `cells` |
| `find` | `keyword`, `regex`, `caseSensitive`, `range`, `offset`, `limit` | `results`, `hasMore` | `limit` absent means `DEFAULT_FIND_LIMIT`, at most `MAX_FIND_RESULTS`; an invalid pattern fails with `INVALID_ARGUMENT` |
| `writeRows` | `rowStart`, `header`, `headerNames`, `styleId` / `style`, `dateFormat`, `formulas`, chunk; on the last chunk of a sheet optionally `styles`, `columnWidths`, `rowHeights`, `merges`, `freeze`, `autoFilter` with `from`, `hasHeader` | `rowCount` | layout applied after the rows, see Layout on writeRows (appendix D Q22 (b)) |
| `setCells` | `entries` | `rowCount` (cells set) | entries `{ref, v, f, style}`; `style` is a style id |
| `setStyles` | `style` or `styleId`, optional `range` | `styleId` | without `range` registers the spec and answers its id (B.2 `createStyle`); with `range` overlays it on the existing style of each cell: properties the spec leaves out keep their values, for example a date number format; the `styles` of `writeRows` overlay the same way |
| `setSheetProps` | `prop` plus its keys | - | `columnWidth`: `column`, `width` or `autoWidth`; `rowHeight`: `row`, `height`; `merge` / `unmerge` / `autoFilter`: `range`; `freeze`: `rows`, `cols`; `hyperlink`: `ref`, `url`, `label`; `comment`: `ref`, `text`, `author` |
| `addImage` | `anchorFrom`, `anchorTo` or `width` / `height` | - | the host passes the image file as is; png and jpeg are embedded as is, other formats the device can decode (gif first frame, bmp, webp, heif on API 28+) are converted to png (roadmap D36); the rest fail with `UNSUPPORTED_FORMAT` |
| `addRule` | `ruleKind`, `range`, `rule` | - | rule specs of roadmap appendix B.7 |
| `getRules` | `ruleKind` | `rules` | |
| `clearRules` | `range`, optional `ruleKind` | `count` (rules removed) | |
| `sheetOps` | `sheetOp`, `sheet` / `sheetIndex`, `name`, `index`, `hidden` | `sheetInfo` of the affected sheet (absent after `remove`) | names longer than `MAX_SHEET_NAME_CHARS` or duplicates fail with `INVALID_ARGUMENT`; removing or hiding the last visible sheet fails with `INVALID_ARGUMENT` |
| `rowColumnOps` | `rowColumnOp`, `at`, `count`, `range`, `column`, `desc`, `hasHeader` | `sheetInfo` | `clear` and `sort` use `range` (default the used range) |
| `recalc` | - | `result` | `FORMULA_ERROR` names the first failing cell in `errorRef` |
| `planSplit` | `by`, `count`, `column`, `namePattern`, `header` | `plan`, `planId` | at most `MAX_SPLIT_OUTPUTS` entries, else `LIMIT_EXCEEDED`; `header` (appendix D Q30 (b), D112) absent or true: row 1 is the header and repeats atop every output of a split by rows or by column; false: row 1 is a data row, a split by rows starts its first output at row 1 (one output per `count` rows, ceil(rows / `count`) outputs) and a split by column groups row 1 by its value like any other row; ignored with `by` `sheet`. The host sends it only when the script gives it (`xlsx.split`) |
| `split` | `planId` | - (returns the operation id) | outputs in plan order |
| `save` | `format`, `password`, `evaluate` | - (returns the operation id) | the completion carries `result`; a csv or tsv workbook saved as text keeps the encoding, delimiter and BOM it was opened with; `password`: a string encrypts the output, an absent key keeps the password the workbook was opened with, a present key with a null value (`putString(key, null)`) or an empty string removes the encryption (appendix D Q16 (a), D81). The host sends the null key only for an explicit script `password: null` of `Workbook.save`, `xlsx.write` / `writeAll` and `xlsx.append` (`undefined` counts as absent) |
| writer `addSheet` | `name`, `header` (false: no header row, Q12 (b)), `headerNames`, `columnWidths`, `freeze`, `autoFilter` | `sheetInfo` | a csv or tsv target allows one sheet (`UNSUPPORTED`) |
| writer `addRows` | optional `style` (a style spec JSON for the rows of this chunk), chunk | `rowCount` (rows written so far) | appends after the last written row; the host sends a row the script adds with its own style (B.4 `addRow(values, {style})`) as a chunk of its own |
| writer `close` | - | - (returns the operation id) | the completion carries `result` |

A workbook opened in `stream` mode answers every write and `save` with `READ_ONLY`. Calls on one workbook run one at a
time in the plugin; calls on different handles run in parallel up to `MAX_CONCURRENT_OPERATIONS` long operations, the
rest queue (D22). Calls on a closed handle fail with `SESSION_CLOSED`.

### Layout on writeRows

`writeRows` takes the optional layout keys `XlsxContract.WRITE_LAYOUT_KEYS` (`styles`, `columnWidths`, `rowHeights`,
`merges`, `freeze`, `autoFilter`, appendix D Q22 (b)). The host sends them only on the last chunk of a sheet's write,
together with `from` (the first sheet row of the whole write, the `rowStart` of its first chunk) and `hasHeader` (the row
`from` is a header row); a request without layout keys carries neither. After writing that chunk the plugin applies the
layout to the written block, rows `from` to the last row the chunk wrote and columns 1 to the last used column of the
sheet (`cols` of `sheetInfo`), in this order:

1. `styles.body` to the block without its header row;
2. each `styles.columns` entry to its column of the block, the header row included;
3. `styles.header` to the header row (only when `hasHeader`);
4. `columnWidths`: a width in characters (at most 255) or `"auto"` per column letter; the only key `*`
   (`XlsxContract.WRITTEN_COLUMNS`, `{"*": "auto"}`) means every column of the block;
5. `rowHeights` (points, at most 409, keyed by sheet row), `merges`, `freeze`;
6. `autoFilter`: an A1 range, or `*` for the block.

Steps 1 to 3 overlay each spec on the existing style of every cell of the range, like `setStyles` with `range` (a date
written with `dateFormat` keeps its number format under `styles.body`); steps 4 to 6 act like the `setSheetProps` of
the same names. An empty block (no rows and no header row) skips steps 1 to 3, the `*` widths and the `*` filter. A
layout the plugin cannot apply fails the call like those methods (`RANGE_INVALID`, `INVALID_ARGUMENT` for a style
property it does not know, `LIMIT_EXCEEDED` for an xls style ceiling); the host then discards the output. The answer
keeps `rowCount` only.

The keys carry the JSON of JSON Documents in normalized form: `styles` is `{"header", "body", "columns": {"A": spec}}`
with column letters, `columnWidths` has letter keys (or `*`), `rowHeights` row-number keys, `merges` is always an
array, `freeze` always `{"rows", "cols"}` and `autoFilter` a plain string. `xlsx.write` / `writeAll` and `xlsx.append`
(and their `Async` forms) send layout keys. For an append (appendix D Q25 (b)) the block is the appended rows: `from` is
the first row after the rows the sheet already used, `hasHeader` is true only when the sheet was empty and the append
writes its header row, and the layout goes with the last chunk of the append like a write; `rowHeights`, `merges`,
`freeze` and an A1 `autoFilter` keep sheet coordinates, so `autoFilter: true` covers the appended block only. An append
that creates the file (`createIfMissing`) is a write. The object layer (`Sheet`) still uses `setStyles` /
`setSheetProps`, and the streaming writer keeps its `addSheet` keys (D61). csv and tsv targets go through the writer
and refuse layout options on the host (D62); an append to an existing csv or tsv file refuses them too
(`INVALID_ARGUMENT`), since the text file keeps no layout.

### Run operations

`run` takes `op` (one of `XlsxOps.RUN`), the inputs and outputs in the order below, and answers through the callback.

| `op` | Inputs | Outputs | Request keys | Completion |
| --- | --- | --- | --- | --- |
| `convert` | source | target | `displayNames`, `format` (target), `sourceFormat`, `sheet` / `sheetIndex`, `sourceEncoding` (csv / tsv source, detected when absent; a text source read into a workbook falls back to `encoding`), `encoding`, `delimiter`, `bom`, `password`, `parseNumbers`, `formatted` | `result` |
| `merge` | 2 to `MAX_MERGE_INPUTS` sources | target | `displayNames`, `format`, `mergeMode` (default `sheets`), `header`, `sheetNames`, `passwords`, `outputPassword` | `result` |
| `dedupe` | source | target | `displayNames`, `sheet` / `sheetIndex`, `columns` (1-based, all columns when absent), `keep` (default `first`), `header` | `result`, `removed` |
| `encrypt` | source | target | `password` (agile encryption for xlsx and xlsm, RC4 for xls; csv fails with `UNSUPPORTED_FORMAT`) | `result` |
| `decrypt` | source | target | `password` | `result` |
| `csvRecode` | source | target | `sourceEncoding` (detected when absent), `encoding`, `delimiter`, `bom` | `result` |
| `sniff` | source | - | `displayNames` | `result` (`format`, `encoding`, `delimiter`, `hasBom`, `confidence` 0 to 1) |
| `recalc` | source | target | `password` | `result` |

A run request with the wrong number of inputs or outputs fails with `INVALID_ARGUMENT` (thrown, no operation id).

`outputPassword` of `merge` (String, appendix D Q31 (c), D113) is independent of the per-input `passwords`:

- Absent: a workbook output is encrypted with the password of the first input opened with one and the result carries a
  warning naming that input; a csv or tsv output is plain text with a warning (appendix D Q31 (a), D90).
- A non-empty string: a workbook output is encrypted with it (agile for xlsx and xlsm, RC4 CryptoAPI for xls, as
  `encrypt`), without the warning about an input's password.
- Present with a null value (`putString(key, null)`) or an empty string: the output is plain, without a warning. The
  host sends the null key for an explicit script `outputPassword: null` (`undefined` counts as absent) and `''` as is.
- A non-empty string with a csv or tsv output fails with `INVALID_ARGUMENT` ("'outputPassword' is not available for a
  csv target"): the host refuses it before calling the plugin and the plugin refuses it as well.

## Progress, Completion And Cancellation

- `run`, `streamRows`, `split`, `save` and the writer `close` return an operation id greater than 0 that is unique in
  the plugin process. A request refused up front throws instead of returning an id.
- The plugin sends zero or more `onProgress` (`percent` 0 to 100 or -1 when unknown, `stage`, `current`, `total` or -1),
  at most one per `PROGRESS_THROTTLE_MS`, then exactly one `onComplete` or `onError` (`errorCode`, `errorMessage`).
  Streams end with exactly one `onEnd` or `onError` instead.
- `cancel(opId)` cancels an operation of any handle of the calling host; it then ends with `onError` `CANCELLED` and
  its unfinished outputs are discarded. Unknown or finished ids are ignored. Closing a workbook cancels its running
  operations; closing a writer without `close` (`abort`) discards its output.
- The plugin links to every callback it receives: when a callback Binder dies, it cancels that operation and closes
  the handles of that host that have no other live client. When the host unbinds, the plugin closes every handle and
  viewer session the host opened.
- Contract version 1 has no default operation timeout (appendix D Q6 (a)): operations end only by completing, by
  `cancel`, by the script stopping (the host cancels and closes everything the script opened) or by the death of the
  host callback Binder. `VIEWER_CLAIM_TIMEOUT_MS` only bounds an unclaimed viewer session.

## Viewer Sessions

1. The host checks that it is in the foreground (else `UI_REQUIRES_FOREGROUND`, without calling the plugin) and calls
   `openViewer` with `title`, `sheet` / `sheetIndex`, `header`, `columns` or `columnSpecs`, `selectable`, `password`,
   `displayName` and `sourceKind`. `columnSpecs` (roadmap Q21 (a)) is the JSON array `[{key, title, width, align}]` a
   script passes as `columns` objects; `key` names a property of object rows or a column (letter or 1-based number). With `file` the source descriptor is the workbook; with `rows` the source is null and the host sends
   the rows through `update` before step 3 (chunk 0 replaces the content, later chunks append). `selectable` is a
   Boolean or one of `SELECTABLES` (`row`, `cell`, `none`; appendix D Q35 (a), D111), sent as the script gives it:
   `true` means `row`, `false` and an absent key `none`, and `cell` selects single cells (`onSelect` names the column
   in `col`). A visible viewer of the same script skips this check (see "Taking Over A Visible Viewer" below).
2. The plugin duplicates the source, mints a random token and returns the session; `getState` carries it as `token`.
3. The host resolves the single exported Activity of the plugin package for `VIEWER_ACTIVITY_ACTION` and starts it
   with an explicit component, `FLAG_ACTIVITY_SINGLE_TOP` (plus `FLAG_ACTIVITY_NEW_TASK` when the host context is not
   an Activity) and the token as its only extra. The Activity claims the session by its token; a session not claimed
   within `VIEWER_CLAIM_TIMEOUT_MS` closes with reason `timeout`.

`getState` answers `token`, `visible`, `sheet`, `row`, `col`, `rows` and `cols`. `update` replaces the content (a new
workbook descriptor with `sourceKind` `file`, or row chunks with `rows`). `select` scrolls to and selects `row`.
`onSelect` reports `sheet`, `row`, `col` and `values` (JSON array of the row) when the session is `selectable`;
`onClosed` ends the event stream with one of `REASONS`: `closed` (user or system), `replaced` (a later `openViewer` of
the same host replaced the session), `timeout`, `finished` (the host called `close` with `finish`, which also finishes
the Activity). `close` without `finish` only detaches the host: the viewer stays open and no further event is sent. Calls
on a closed session fail with `SESSION_CLOSED`.

### Taking Over A Visible Viewer

A second `xlsx.view` while the viewer shows the previous session of the same script replaces that session in place,
without the foreground check and without starting the Activity again (appendix D Q36 (b), D114). The plugin declares
it with the feature `viewerReplace` (`FEATURE_VIEWER_REPLACE`); the host never sends `replaceToken` to a plugin that
does not.

1. The host takes the viewer session the script opened last and has not closed. When the plugin declares
   `viewerReplace` and that session's `getState` answers `visible: true`, the host calls `openViewer` with the usual
   keys plus `replaceToken` (`KEY_REPLACE_TOKEN`, the old session's token) and does not start the Activity. Otherwise
   (no such session, not visible, `getState` failing, or no feature) the ordinary steps above apply, foreground check
   included.
2. The plugin accepts when the token is its current session, already claimed and visible (the same test as
   `getState.visible`): the new session goes to that viewer inside `openViewer` (claimed at once, no claim timeout),
   which shows it with the new options (`title`, `sheet`, `columns`, `selectable` and so on); the old session ends with
   `onClosed(oldToken, "replaced")` and the Activity keeps running. The new session's `getState` answers `visible: true`
   right away. A `rows` session shows no rows until chunk 0 of `update` arrives.
3. Otherwise (the token is not the current session, or it is unclaimed, not visible or closed) the plugin throws
   `SESSION_CLOSED`, creates no session and leaves every existing session as it was. The host then opens the session
   the ordinary way when it is in the foreground at that moment, else fails with `UI_REQUIRES_FOREGROUND`.
4. After a takeover the host reads the new session's `getState`: unless `visible` is true (a plugin that ignored
   `replaceToken`), it closes the new session with `finish` and fails with `UI_REQUIRES_FOREGROUND`.

How the old session ends: the script's old `view` handle receives its `close` event with reason `replaced`
(`REASON_REPLACED`, no new reason); later `update`, `select` and `state` calls on it fail with `SESSION_CLOSED` and
`close()` does nothing, and the handle leaves the script's handle table. The plugin sends the old session's `onClosed`
before `openViewer` returns, but the host dispatches events asynchronously, so the script may see the old handle's
`close` event before or after the new `xlsx.view` returns. The Activity neither finishes nor restarts; when the user
closes the viewer later, the new session ends with `closed`.

## File Manager Previewer

The file manager does not use a viewer session (roadmap P1.5, D40). CSV, TSV, XLS, XLSX and XLSM files have the
previewer type `SHEET` (`FileUtils.PreviewerType`); ODS stays a data file until plugin 1.1.0. Opening one starts the
viewer Activity of the plugin directly:

| Item | Value |
| --- | --- |
| Intent | `ACTION_VIEW`, `setPackage(XlsxIds.DEFAULT_PACKAGE_NAME)`, data a `FileProvider` content URI of the host (also as `ClipData`), `FLAG_ACTIVITY_NEW_TASK` only from a non-Activity context |
| MIME type | `text/csv`, `text/tab-separated-values`, `application/vnd.ms-excel`, `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `application/vnd.ms-excel.sheet.macroenabled.12` (roadmap 5.5; xlsm in lower case, D51) |
| Grants | read and write for an ordinary file, so the editor can save in place; read only for a copy extracted from an archive (D39) |
| Archive ceiling | a spreadsheet extracted from an archive is opened up to 256 MB (`MAX_ARCHIVE_SHEET_BYTES`, as EPUB) |

The host starts the viewer only when the plugin is installed, enabled in the plugin center, authorized (official
signature) and resolves the intent. Otherwise the previewer guidance dialog of the file manager names the plugin
(`plugin_three_tally_sheet_name`) and offers Plugin Center or another application (`ACTION_VIEW` with the same MIME
type and a read grant). The plugin center turns a plugin off when the running host is below its `requiresHostVersion`,
and the record survives a reinstall, so on such a host the file manager shows the guidance for a disabled plugin. The
install wizard lists the plugin under "File manager" once the official index carries it; the plugin is enabled by
default (D21, `PluginDefaultEnabledPolicy`). `tools/xlsx/device_explorer_sheet_check.py` checks the launch, the
grants, the guidance dialog and the plugin center state on a device.

## JSON Documents

- `info` (`getInfo`): `{"format", "mode", "sheets": [{"name", "index", "rows", "cols", "dimension", "hidden"}],
  "sizeBytes", "encrypted", "encoding", "delimiter", "hasBom", "dateSystem"}`. `rows` and `cols` are the last used row
  and column, `dimension` the used range in A1 notation (absent for an empty sheet), `dateSystem` 1900 or 1904;
  `encoding`, `delimiter` and `hasBom` only for csv and tsv. A created workbook has `sizeBytes` 0.
- `sheetInfo`: one entry of `info.sheets` plus `"merges": ["A1:B2"]`, `"freeze": {"rows", "cols"}` (absent when not
  frozen) and `"autoFilter"` (A1 range, absent when none).
- `result` (save, writer close, run): `{"format", "sheets": [{"name", "rows", "cols"}], "sizeBytes", "warnings": []}`;
  the host adds the output path. For `split`: `{"outputs": [{"name", "format", "sheets", "sizeBytes"}], "warnings"}`
  in plan order. For `sniff`: `{"format", "encoding", "delimiter", "hasBom", "confidence"}`. Warnings are short English
  sentences (for example a style mapped to the nearest xls palette color).
- `results` (`find`): `[{"sheet", "ref", "row", "col", "text"}]` in sheet then row-major order.
- `rules` (`getRules`): `[{"range", "rule"}]`, `rule` in the spec format of roadmap appendix B.7.
- `styles`, `style`, `rule`, `columnWidths` (`{"A": 12, "B": "auto"}`), `rowHeights` (`{"1": 24}`), `merges`
  (`["A1:C1"]`) and `freeze` (`{"rows": 1, "cols": 0}`) carry the script values of roadmap appendix B; `autoFilter` is a
  plain A1 range or `*` for the range of the rows just written. On `writeRows`, `columnWidths` may instead be
  `{"*": "auto"}`, the script value `'auto'` for every written column (see Layout on writeRows).

## Error Codes

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_UNAVAILABLE` | host | no installed and authorized implementation |
| `PLUGIN_DISABLED` | host | turned off in the plugin center |
| `PLUGIN_INCOMPATIBLE` | host | engine, variant, contract version or host version mismatch |
| `INVALID_ARGUMENT` | both | malformed request, unknown option, wrong input or output count, stale plan |
| `FILE_NOT_FOUND` | host | the script path does not exist or is not a regular file |
| `INVALID_FILE` | plugin | damaged, or not a spreadsheet |
| `UNSUPPORTED_FORMAT` | both | a format the operation does not handle |
| `PASSWORD_REQUIRED` / `WRONG_PASSWORD` | plugin | encrypted source |
| `SHEET_NOT_FOUND` / `RANGE_INVALID` | plugin | addressing |
| `LIMIT_EXCEEDED` | both | a ceiling of the contract or of the format (cells of a full load, xls rows, columns and styles, chunk or request size) |
| `TOO_MANY_HANDLES` | both | `MAX_OPEN_WORKBOOKS` per script (host) or `MAX_PLUGIN_HANDLES` (plugin) |
| `READ_ONLY` | plugin | a write on a streamed workbook or one the format cannot store |
| `FORMULA_ERROR` | plugin | evaluation failed; `errorRef` names the cell |
| `SESSION_CLOSED` | both | the handle or viewer session is closed |
| `UI_REQUIRES_FOREGROUND` | host | the viewer was requested while AutoJs6 is in the background |
| `STORAGE_PERMISSION_DENIED` | plugin screens only | never crosses the Binder contract |
| `CANCELLED` | plugin | the operation was cancelled |
| `TIMEOUT` | host | reserved for host-side waits (binding); no operation has a default timeout |
| `UNSUPPORTED` | plugin | a feature the implementation does not offer (see `xlsxFeatures`) |
| `IO_ERROR` | both | reading or writing a descriptor failed |
| `INTERNAL` | both | anything else, including messages without a known code |

`XlsxErrorCodes.HOST_ONLY` lists the four codes the plugin never answers.

## Capabilities

`PluginInfo.capabilities` and `getCapabilities` carry `requiresHostVersion` (Long), `xlsxContractVersion` (Int),
`xlsxMaxContractVersion` (Int, optional), `xlsxFeatures` (String array, a subset of `FEATURES`: `encryptionAgile`,
`encryptionRc4`, `formulaEvaluation`, `conditionalFormats`, `validations`, `images`, `viewer`, `streamWrite`,
`viewerReplace`),
`xlsxFormatsRead` and `xlsxFormatsWrite` (String arrays, subsets of `FORMATS`), `xlsxSharedMemory` (Boolean),
`xlsxMaxCellsFullLoad` (Long, optional, at most `MAX_CELLS_FULL_LOAD`) and `xlsxPoiVersion` (String, diagnostics).

## Ceilings

| Constant | Value | Enforced by |
| --- | --- | --- |
| `MAX_OPEN_WORKBOOKS` | 16 workbooks and writers per script | host (D22) |
| `MAX_PLUGIN_HANDLES` | 64 handles in the plugin process | plugin |
| `MAX_CONCURRENT_OPERATIONS` | 2 long operations at once, the rest queue | plugin (D22) |
| `MAX_CELLS_FULL_LOAD` | 1,000,000 cells | plugin (D7) |
| `ROW_CHUNK_ROWS` / `ROW_CHUNK_BYTES` | 1000 rows / 512 KiB per chunk | both |
| `MAX_CHUNK_BYTES` | 32 MiB, the largest single row | both |
| `ROW_STREAM_WINDOW` | 4 unacknowledged chunks | plugin |
| `MAX_OPTIONS_BYTES` | 64 KiB per request parcel | both |
| `MAX_DOCUMENT_BYTES` | 256 KiB per inline JSON document | both |
| `MAX_ERROR_MESSAGE_BYTES` | 4 KiB | both |
| `DEFAULT_FIND_LIMIT` / `MAX_FIND_RESULTS` | 100 / 1000 | plugin |
| `MAX_SPLIT_OUTPUTS` / `MAX_MERGE_INPUTS` | 256 / 64 | both |
| `MAX_SHEET_NAME_CHARS` | 31 | plugin |
| `MAX_ROWS_XLSX` / `MAX_COLUMNS_XLSX` | 1,048,576 / 16,384 | plugin |
| `MAX_ROWS_XLS` / `MAX_COLUMNS_XLS` | 65,536 / 256 | plugin |
| `VIEWER_CLAIM_TIMEOUT_MS` | 60 s | plugin |
| `PROGRESS_THROTTLE_MS` | 100 ms | plugin (D47) |

## Script Capability Declarations

`org.autojs.autojs.core.plugin.xlsx.XlsxScriptCapabilities` maps every script method of the `xlsx` module to the
capability names of `NodeBridgePermissionManifest`: every `xlsx.*` method (`xlsx.isAvailable` included, D32) and every
method of `Workbook`, `Sheet` and `Writer` needs `files`; `xlsx.view`, `xlsx.viewAsync` and the methods of the
`SheetViewSession` they return need `files` and `ui`. Rhino does not enforce declarations; the Node / Bun module mapping
(roadmap P1.4) reads the same table, so bare scripts, MCP and Node declare one set.

## Versioning

`XlsxContract.CONTRACT_VERSION` and `MAX_CONTRACT_VERSION` are 2 since contract version 2 (see "Contract Version 2";
they were 1 for 3-Tally Sheet 1.0.0), `MIN_CONTRACT_VERSION` stays 1. The host accepts a plugin
whose `xlsxContractVersion` lies in its own range, negotiates the smaller of `xlsxMaxContractVersion` (or the baseline)
and its own maximum, and writes that version into every request. A later version only appends AIDL methods at the end
of an interface, optional keys and values of open sets; a host must not call a method of a version it did not
negotiate. Contract 1 itself gained three optional additions before the first plugin release, without a version change:
`columnSpecs` of `openViewer` (appendix D Q21 (a)), the layout keys of `writeRows` with `from`, `hasHeader` and
`WRITTEN_COLUMNS` (appendix D Q22 (b)), `header` of the writer `addSheet` (appendix D Q12 (b)), and in batch 5 the
string values of `selectable` (Q35 (a)), `header` of `planSplit` (Q30 (b)), `outputPassword` of `merge` (Q31 (c)) and the
viewer takeover (`replaceToken` with the feature `viewerReplace`, Q36 (b)). A plugin built before Q12 ignores the key and
still writes the header row, so the host needs no new version for it; the takeover is gated by its feature, so a plugin
without it keeps the ordinary viewer launch. A contract 1
plugin must apply the layout keys: the host no longer turns them into `setStyles` / `setSheetProps` calls. The Maven library version (`autojs6-xlsx-api` 1.1.0 since contract version 2, 1.0.0 before) is independent of the contract version.

## Contract Version 2

Contract version 2 (3-Tally Sheet 1.1.0, roadmap D234, D243, appendix C.4) adds the OpenDocument spreadsheet format,
template filling, rendering a sheet to an image and charts. It only appends: every constant of version 1 keeps its name
and value (`XlsxContractV1Snapshot`, checked by `XlsxContractV1FreezeTest`), the AIDL methods of version 1 keep their
transaction codes (`XlsxAidlOrderTest`), and every constant listed in the tables of this section is checked against the
code by `XlsxContractDocTest`. The host changes ship in AutoJs6 6.8.1, the first public build carrying the xlsx contract
at all, so the pair that has users is the published plugin 1.0.0 (contract 1) on a contract 2 host.

### Negotiation And Downgrade

Negotiation is unchanged (see Versioning): a plugin advertising `xlsxContractVersion` 1 and no `xlsxMaxContractVersion`
(3-Tally Sheet 1.0.0) negotiates version 1, a plugin advertising `xlsxMaxContractVersion` 2 negotiates version 2. The host
sends a version 2 operation, key or format only when all of these hold, and otherwise fails the script call with
`UNSUPPORTED` before calling the plugin (D243):

1. the negotiated version is at least `XlsxOps.contractVersionOf(op)`;
2. `xlsxFeatures` contains `XlsxOps.featureOf(op, onWriter)` (the writer `addChart` needs `writerCharts`, the workbook
   chart methods `charts`, `fill` needs `fill`, both render operations `renderImage`);
3. for an ods source, template or target: the negotiated version is 2 and `ods` is listed in `xlsxFormatsRead` or
   `xlsxFormatsWrite`; a `password` for an ods file also needs `odsEncryption`.

The message names what is missing: for a plugin that negotiated version 1 it names the plugin version that brings
version 2, `XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME` (for example "xlsx.fill needs 3-Tally Sheet 1.1.0 or later (xlsx
contract version 2), the installed plugin speaks contract version 1"); for a version 2 plugin without the feature or
format it names the feature or format. Explorer does not hand ods files to a version 1 plugin either. A plugin of
contract 1 answers a transaction code it does not know with an empty reply (a null Bundle, operation id 0) instead of an
error, so the host must decide before the call, never after it. A version 2 plugin answers a version 2 operation whose
request carries `contractVersion` 1 with `INVALID_ARGUMENT`, and stamps every answer with the version of its request.

### Binder Surface Additions

```text
IXlsxWorkbook (appended after close, transaction codes 23 to 28)
  Bundle addChart(in Bundle request)
  Bundle getCharts(in Bundle request)
  Bundle removeChart(in Bundle request)
  Bundle updateChart(in Bundle request)
  Bundle planRenderImage(in Bundle request)
  long renderImage(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)

IXlsxWriter (appended after abort, transaction code 5)
  Bundle addChart(in Bundle request)

IXlsxPlugin.run (no new method): op fill, planRenderImage, renderImage
```

`IXlsxPlugin`, `IXlsxViewerSession` and the three callbacks are unchanged.

### Operations

| `XlsxOps` | `value` | Where | Feature |
| --- | --- | --- | --- |
| `FILL` | `fill` | `run` | `fill` |
| `ADD_CHART` | `addChart` | workbook, writer | `charts` (workbook), `writerCharts` (writer) |
| `GET_CHARTS` | `getCharts` | workbook | `charts` |
| `REMOVE_CHART` | `removeChart` | workbook | `charts` |
| `UPDATE_CHART` | `updateChart` | workbook | `charts` |
| `PLAN_RENDER_IMAGE` | `planRenderImage` | `run`, workbook | `renderImage` |
| `RENDER_IMAGE` | `renderImage` | `run`, workbook | `renderImage` |

`XlsxOps.CONTRACT_1` keeps the 31 names of version 1 (the former `ALL`), `CONTRACT_2` lists the seven above in this
order and `ALL` is both; `RUN` appends `fill`, `planRenderImage` and `renderImage` after the eight run operations of
version 1. `XlsxOps.contractVersionOf(op)` answers 1, 2, or 0 for an unknown name.

### Versions, Formats And Features

| `XlsxContract` | `value` | Meaning |
| --- | --- | --- |
| `CONTRACT_VERSION` | `2` | newest version of the vocabulary (1 in 3-Tally Sheet 1.0.0) |
| `MAX_CONTRACT_VERSION` | `2` | newest version the host negotiates (1 before); `MIN_CONTRACT_VERSION` stays 1 |
| `FORMAT_ODS` | `ods` | OpenDocument spreadsheet, appended to `FORMATS`; never a `createWriter` target |
| `FEATURE_FILL` | `fill` | the `fill` run operation |
| `FEATURE_RENDER_IMAGE` | `renderImage` | `planRenderImage` and `renderImage`, as run operations and on a workbook |
| `FEATURE_CHARTS` | `charts` | the four chart methods of a workbook |
| `FEATURE_WRITER_CHARTS` | `writerCharts` | `addChart` of a streaming writer (D251) |
| `FEATURE_ODS_ENCRYPTION` | `odsEncryption` | opening and writing password-protected ods files (D247) |

| `XlsxIds` | `value` | Meaning |
| --- | --- | --- |
| `CONTRACT_2_PLUGIN_VERSION_NAME` | `1.1.0` | first official plugin version that speaks contract 2, named in the host's `UNSUPPORTED` messages |

`FORMATS` and `FEATURES` keep the values of version 1 first and in the same order. `xlsxFeatures` of a version 2
plugin lists only the features it implements; the host trusts nothing else.

### ODS

- `ods` works wherever a workbook format works (`open`, `create`, `save`, `convert`, `merge`, `dedupe`, `encrypt`,
  `decrypt`, `recalc`, `planSplit` / `split`, `openViewer`, `fill` templates and outputs), once the plugin lists it in
  `xlsxFormatsRead` / `xlsxFormatsWrite`. The plugin recognizes ods by the zip entry `mimetype` holding
  `application/vnd.oasis.opendocument.spreadsheet`; templates (`.ots`) are not accepted (D245). `info.format` and
  `result.format` report `ods`.
- `createWriter` with `format` `ods` fails with `UNSUPPORTED` and a hint to write xlsx and `convert` it (D241).
- The plugin carries an ods file in an in-memory POI workbook (D233, D245). Reading or writing one that drops content
  puts `ODS_LOSSY` (counted by kind) and `ODS_FORMULA_KEPT_VALUE` into `warnings`; a `save` over an ods source is not
  refused (D240).
- `mode` `stream` and the automatic switch to streaming apply to ods as to xlsx (D246): the streamed workbook gives
  values only.
- Encrypted ods (D247): without `odsEncryption` the plugin answers `UNSUPPORTED`; with it an algorithm Android lacks
  fails with `UNSUPPORTED` naming the algorithm; a missing or wrong password is `PASSWORD_REQUIRED` /
  `WRONG_PASSWORD` as for xlsx.

### Template Fill

`fill` is a `run` operation (D253) that expands a template with a data document into one output.

| Inputs (in order) | Outputs | Request keys | Completion |
| --- | --- | --- | --- |
| the template (xlsx, xlsm, xls or ods); the data document unless `data` is present; one input per `images` entry | the target | `displayNames` (the template first), `format` (target), `data`, `images`, `missing`, `password`, `outputPassword`, `evaluate`, `dateFormat` | `result` |

| `XlsxContract` | `value` | Meaning |
| --- | --- | --- |
| `KEY_DATA` | `data` | String: the data as a JSON object, inline when its UTF-8 form is at most `MAX_DOCUMENT_BYTES`; absent: the data is the second input, a UTF-8 JSON object read from offset 0 to the end, at most `MAX_INPUT_DOCUMENT_BYTES` |
| `KEY_IMAGES` | `images` | String array: the image references, one per image input and in input order |
| `KEY_MISSING` | `missing` | String, one of `MISSINGS`: what a path the data lacks becomes (default `blank`) |
| `MISSING_BLANK` | `blank` | write nothing (a lone placeholder leaves the cell blank), with `TEMPLATE_MISSING_VALUE` |
| `MISSING_KEEP` | `keep` | keep the placeholder text, with `TEMPLATE_MISSING_VALUE` |
| `MISSING_ERROR` | `error` | fail with `INVALID_ARGUMENT`, `errorSheet` and `errorRef` naming the cell |
| `IMAGE_FIT_CONTAIN` | `contain` | `fit` of an image object: scale into the cell (or merged region) rectangle keeping the ratio |
| `IMAGE_FIT_COVER` | `cover` | `fit`: cover the rectangle keeping the ratio, cropping the overflow |
| `IMAGE_FIT_STRETCH` | `stretch` | `fit`: stretch to the rectangle |
| `MAX_INPUT_DOCUMENT_BYTES` | `67108864` | 64 MiB, the largest data input (and rows source of a render) |
| `MAX_FILL_IMAGES` | `64` | image inputs of one `fill` |
| `MAX_FILL_DEPTH` | `4` | nesting of the blocks of a template |

- Syntax: roadmap appendix B.10 (`{{path}}`, row blocks `{{#path}}` ... `{{/path}}`, column blocks `{{>path}}`,
  conditional blocks `{{?path}}` / `{{^path}}`, a sheet per item, `{{image:path}}`, loop variables, `\{{`), expanded in
  the order of D253; a lone placeholder writes the value by type, mixed text writes text (dates in mixed text follow
  `dateFormat`).
- Data values use the encoding of Row Chunks (`{"$d": epochMillis}` for dates, `null` blank); a formula is
  `{"f": "SUM(A1:A3)"}`; an image is a path string or `{"path", "width", "height", "fit"}` (`IMAGE_FITS`, default
  `contain`).
- Image references: the host collects every string of the data, a plain value or the `path` of an object, that ends
  with an image extension (`.png`, `.jpg`, `.jpeg`, `.gif`, `.bmp`, `.webp`, `.heic`, `.heif`, case-insensitive) and
  names an existing regular file resolved against the script directory; it sends each distinct string once, exactly as
  written in the data, in `images`, and opens the files read-only as the image inputs in the same order. More than
  `MAX_FILL_IMAGES` fails with `LIMIT_EXCEEDED` on the host. The plugin matches the value of an image placeholder to an
  entry by exact string equality; a value without an entry, or an input it cannot decode, gives
  `TEMPLATE_IMAGE_FAILED` and is then handled as `missing` says.
- Formats: the template is xlsx, xlsm, xls or ods (an ods template goes through the bridge and is lossy); csv and tsv
  templates and targets fail with `UNSUPPORTED_FORMAT`. `format` is the target format: the script option `format` of
  `xlsx.fill` (xlsx, xlsm, xls or ods; it wins over the extension, 3-Tally Sheet roadmap Q224 (b)), else the output
  extension, else the template's format for the default output.
- `password` opens the template; `outputPassword` absent keeps the template's encryption, a non-empty string encrypts
  the output (agile for xlsx and xlsm, RC4 for xls, ods per `odsEncryption`), a present key with a null value or an
  empty string writes a plain output. `evaluate` defaults to true.
- Errors: a syntax error, a nesting deeper than `MAX_FILL_DEPTH` or `missing` `error` fail with `INVALID_ARGUMENT`
  naming the sheet and cell (`errorSheet`, `errorRef`); a data input above `MAX_INPUT_DOCUMENT_BYTES` fails with
  `LIMIT_EXCEEDED`. Cancellation and failure delete the output like every run operation.
- `result`: `{"format", "sheets": [{"name", "rows", "cols"}], "sizeBytes", "warnings"}`, the shape of `save`.

### Render To Image

Rendering draws cells as the viewer does (D252, `GridPainter` without selection, guides, scroll bars or freeze lines)
into png, jpg or webp images. Three sources, each with a plan step and a render step:

| Source | Plan | Render |
| --- | --- | --- |
| a file | `run` `planRenderImage`: one input (the workbook), no output; the completion carries `renderPlan` and `planId` | `run` `renderImage`: one input, the outputs |
| rows of the script | `run` `planRenderImage` with `sourceKind` `rows`: one input, the rows document | `run` `renderImage` with `sourceKind` `rows` |
| an open workbook | `IXlsxWorkbook.planRenderImage(request)`: answers `renderPlan` and `planId` | `IXlsxWorkbook.renderImage(request, outputs, callback)` |

| `XlsxContract` | `value` | Meaning |
| --- | --- | --- |
| `KEY_SCALE` | `scale` | Double: pixels per dp, `MIN_RENDER_SCALE` to `MAX_RENDER_SCALE`, default 1 |
| `KEY_HEADINGS` | `headings` | Boolean: draw the column letters and row numbers (script option `headers`), default false |
| `KEY_GRID_LINES` | `gridLines` | Boolean: draw the grid lines, default true |
| `KEY_BACKGROUND` | `background` | String: `#RRGGBB` or `#AARRGGBB`, default `#FFFFFF` |
| `KEY_IMAGE_FORMAT` | `imageFormat` | String, one of `IMAGE_FORMATS` (script option `format`), default `png` |
| `KEY_QUALITY` | `quality` | Int: 0 to 100, jpg and webp quality, default `DEFAULT_RENDER_QUALITY` |
| `KEY_PAGES` | `pages` | Boolean: cut a render beyond the ceilings into pages by rows |
| `KEY_MAX_ROWS` | `maxRows` | Int: largest number of rows per page, the repeated rows not counted |
| `KEY_MAX_HEIGHT` | `maxHeight` | Int: largest page height in pixels (never above `MAX_RENDER_SIDE`) |
| `KEY_REPEAT_ROWS` | `repeatRows` | Int: the first rows of the range repeated atop every page after the first; absent: the frozen rows inside the range |
| `KEY_OUTPUT_NAME` | `outputName` | String: file name of the output the script named, the stem of the page names |
| `KEY_RENDER_PLAN` | `renderPlan` | String: JSON array of the pages, `[{"index", "name", "range", "width", "height"}]` in output order |
| `KEY_MAX_SCALE` | `maxScale` | Double: in a `LIMIT_EXCEEDED` error, the largest scale at which the render fits one image; the host keeps it as `maxScale` of the script's `XlsxError` (Rhino, Node.js and Bun, 3-Tally Sheet roadmap Q228 (a)) |
| `IMAGE_FORMAT_PNG` | `png` | lossless; the format of the `Image` channel |
| `IMAGE_FORMAT_JPG` | `jpg` | lossy at `quality`, no alpha (the background shows through) |
| `IMAGE_FORMAT_WEBP` | `webp` | lossy at `quality` (`WEBP_LOSSY` on API 30+, the older `WEBP` format before) |
| `MAX_RENDER_PIXELS` | `16000000` | pixels of one image (16 M, an ARGB_8888 bitmap of 64 MB) |
| `MAX_RENDER_SIDE` | `16384` | width or height of one image in pixels |
| `MAX_RENDER_PAGES` | `200` | pages of one paged render |
| `MIN_RENDER_SCALE` | `0.25` | smallest `scale` |
| `MAX_RENDER_SCALE` | `4.0` | largest `scale` |
| `DEFAULT_RENDER_QUALITY` | `90` | default `quality` |

- Request keys: `sheet` / `sheetIndex` and `range` (default the used range; hidden rows and columns are skipped), the
  keys above, `password` and `displayNames` for a file source. A rows source carries `sourceKind` `rows`, `header`,
  `columns` or `columnSpecs` and `title` as `openViewer` does; its one input is a UTF-8 JSON array of rows (arrays or
  objects, the encoding of Row Chunks) read from offset 0 to the end, at most `MAX_INPUT_DOCUMENT_BYTES`; `title`, when
  given, is drawn as a caption line above the table. A workbook handle renders its current in-memory state, unsaved
  changes included; a workbook opened in `stream` mode, a csv or tsv source and a rows source draw values without
  styles. Floating images and charts are drawn on top of the cells (D250); objects the plugin cannot draw become
  placeholder boxes with `RENDER_PLACEHOLDER`.
- `XlsxContract.RENDER_LAYOUT_KEYS` (`sheet`, `sheetIndex`, `range`, `scale`, `headings`, `pages`, `maxRows`,
  `maxHeight`, `repeatRows`, `outputName`, `sourceKind`, `header`, `columns`, `columnSpecs`, `title`) fix the pages: a
  `renderImage` with `planId` must carry the same values as the `planRenderImage` that answered it. The style keys
  (`gridLines`, `background`, `imageFormat`, `quality`) may differ.
- Plan: without `pages` the plan has exactly one page, and a render beyond `MAX_RENDER_PIXELS` or `MAX_RENDER_SIDE`
  fails with `LIMIT_EXCEEDED` carrying `maxScale` (absent when even `MIN_RENDER_SCALE` does not fit). With `pages` the
  plugin cuts by rows only, never through a merged region, repeats `repeatRows` atop every page after the first and
  keeps each page within the ceilings, `maxRows` and `maxHeight`; more than `MAX_RENDER_PAGES` pages, a single row too
  tall for a page or a width beyond the ceilings fail with `LIMIT_EXCEEDED` (with `maxScale` where a smaller scale
  helps). `index` counts from 1; `name` is the stem of `outputName` plus `-<index>` plus its extension
  (`report.png` gives `report-1.png`, `report-2.png`), the extension of `imageFormat` when `outputName` has none; the
  host may rename pages to avoid collisions (roadmap D147). `range` and the pixel `width` / `height` describe each page.
- `planId`, as for `planSplit`: a workbook plan is valid until the next `planRenderImage`, any write or the workbook
  closing; a run plan is a digest of the plan, and the plugin recomputes the plan from the inputs of the render and
  fails with `INVALID_ARGUMENT` when it differs (the file changed in between). A stale or unknown `planId` fails with
  `INVALID_ARGUMENT`.
- Render: the workbook `renderImage` returns an operation id and reports progress, completion and cancellation like
  `split` (it throws instead of answering a Bundle when refused up front); without `planId` it takes exactly one
  output, else exactly one output per plan entry in plan order, else `INVALID_ARGUMENT`. The host passes `pages` only with outputs the script named (D252); a render without `pages` may
  skip the plan step. A bitmap the plugin cannot allocate fails with `LIMIT_EXCEEDED` like the ceilings. The completion
  carries `result`: `{"format", "pages": [{"index", "range", "width", "height", "sizeBytes"}], "warnings"}`, one entry
  for a single image.
- The `Image` channel (D252): when the script names no output (`xlsx.renderImage(source, options)`,
  `sheet.renderImage(options)`), the host creates an empty temporary file in its cache directory, sends
  `renderImage` with `imageFormat` `png` and that file as the only output (no `pages`, no `planId`; a script asking
  for both fails with `INVALID_ARGUMENT` on the host), decodes the PNG after `onComplete` into the script `Image`
  (registered with the script's `RuntimeResourceScope`) and deletes the file after the completion, an error or a
  cancellation alike. Every API level takes this path; shared memory is deferred until a 16 M pixel round trip
  measures above 3 s (roadmap appendix G).
- Other errors: a `scale`, `quality`, `background`, `imageFormat`, `maxRows`, `maxHeight` or `repeatRows` out of its
  range fails with `INVALID_ARGUMENT`; addressing fails with `SHEET_NOT_FOUND` / `RANGE_INVALID`.

### Charts

| Method | Request keys | Answer keys | Notes |
| --- | --- | --- | --- |
| `addChart` | `sheet` / `sheetIndex`, `chart` | `index`, `name` | the new chart goes last in drawing order |
| `getCharts` | `sheet` / `sheetIndex` | `charts` | `ChartInfo` documents in drawing order |
| `removeChart` | `sheet` / `sheetIndex`, `index` | - | the charts after it move up by one |
| `updateChart` | `sheet` / `sheetIndex`, `index`, `chart` | `index`, `name` | the keys of `chart` overlay the current spec; a chart with `supported` false fails with `UNSUPPORTED` |
| writer `addChart` | `chart` | `index`, `name` | the current sheet of the writer (D251) |

| `XlsxContract` | `value` | Meaning |
| --- | --- | --- |
| `KEY_CHART` | `chart` | String: JSON chart spec (roadmap appendix B.9); on `updateChart` the keys to change |
| `KEY_CHARTS` | `charts` | String: JSON array of `ChartInfo` documents |
| `CHART_TYPE_COLUMN` | `column` | vertical columns |
| `CHART_TYPE_BAR` | `bar` | horizontal bars |
| `CHART_TYPE_LINE` | `line` | lines, optionally `smooth` |
| `CHART_TYPE_PIE` | `pie` | pie |
| `CHART_TYPE_DOUGHNUT` | `doughnut` | doughnut, `holeSize` in percent |
| `CHART_TYPE_AREA` | `area` | areas |
| `CHART_TYPE_SCATTER` | `scatter` | XY scatter, series take `x` instead of `categories` |
| `CHART_TYPE_RADAR` | `radar` | radar |
| `CHART_TYPE_BUBBLE` | `bubble` | bubbles, series take `x`, `values` and `size` |
| `CHART_TYPE_OTHER` | `other` | `ChartInfo.type` of a chart outside `CHART_TYPES` (stock, surface and so on); never valid in a spec |
| `CHART_LEGEND_RIGHT` | `right` | legend position, the default |
| `CHART_LEGEND_TOP` | `top` | legend position |
| `CHART_LEGEND_BOTTOM` | `bottom` | legend position |
| `CHART_LEGEND_LEFT` | `left` | legend position; `false` hides the legend |
| `CHART_STACKED_PERCENT` | `percent` | `stacked` besides `false` and `true` (column, bar, area, line) |
| `MAX_CHART_SERIES` | `255` | series of one chart (the Excel limit) |

- `index` (the existing `KEY_INDEX`) counts charts from 1 per sheet in drawing order; `name` (`KEY_NAME`) is the name
  of the drawing object, for example `Chart 1`.
- The spec carries the script values of appendix B.9 with the same field names: `type` (one of `CHART_TYPES`),
  `title`, `categories`, `series` (`[{"name", "values", "x", "size", "color"}]`, 1 to `MAX_CHART_SERIES` entries),
  `anchor` (an A1 range, or `{"from": "E2", "width", "height"}` in pixels), `stacked`, `legend` (one of
  `CHART_LEGENDS` or `false`), `dataLabels`, `axes` (`{"x": {"title", "min", "max"}, "y": {...}}`), `smooth`,
  `holeSize`, `varyColors`. References are A1 ranges and may name another sheet (`'Sheet 2'!B2:B13`); `name` of a
  series is a cell reference or literal text; `color` is `#RRGGBB` (default the six colors of the Office palette in
  turn, D248). A spec the plugin cannot accept fails with `INVALID_ARGUMENT` naming the field.
- `ChartInfo`: `{"index", "name", "type", "threeD", "title", "anchor", "categories", "series": [{"name", "values",
  "x", "size"}], "supported"}`; `anchor` is the A1 range of the cells the chart covers, `threeD` marks a 3-D chart
  read (and drawn) as its 2-D type, `supported` is false for `other` and charts the model cannot carry (they are
  kept as they are and drawn as placeholders, with `CHART_UNSUPPORTED_TYPE`).
- Formats: xlsx and xlsm (and ods through the bridge) carry charts; an xls, csv or tsv workbook answers every chart
  method with `UNSUPPORTED`. A workbook opened in `stream` mode answers `getCharts` with `UNSUPPORTED` and the three
  changes with `READ_ONLY`. The writer `addChart` needs an xlsx or xlsm writer (`UNSUPPORTED` for csv and tsv); its
  series may reference rows already written, the cached values stay empty for the reader to compute (D251).

### Warnings

`warnings` of a `result` stays an array of strings. Contract 2 adds coded warnings of the form `CODE: detail`
(`XlsxWarningCodes.encode`, the shape of `XlsxErrorCodes.encode`), so a contract 1 host shows them as the sentences it
expects and a contract 2 host can pick the code with `XlsxWarningCodes.decode` (null for the uncoded English sentences
of version 1, which stay as they are). Details are short English text.

| `XlsxWarningCodes` | `value` | Raised when |
| --- | --- | --- |
| `ODS_LOSSY` | `ODS_LOSSY` | reading or writing an ods file dropped content, counted by kind (D240, D245) |
| `ODS_FORMULA_KEPT_VALUE` | `ODS_FORMULA_KEPT_VALUE` | a formula could not be translated between ods and Excel; the cell keeps its cached value |
| `CHART_UNSUPPORTED_TYPE` | `CHART_UNSUPPORTED_TYPE` | a chart outside `CHART_TYPES` was kept, read as `other` or drawn as a placeholder |
| `TEMPLATE_MISSING_VALUE` | `TEMPLATE_MISSING_VALUE` | a template path the data lacks, handled by `missing` `blank` or `keep` |
| `TEMPLATE_IMAGE_FAILED` | `TEMPLATE_IMAGE_FAILED` | a template image without an input or that could not be decoded |
| `RENDER_PLACEHOLDER` | `RENDER_PLACEHOLDER` | a render drew placeholders for objects it cannot draw (emf / wmf images, unsupported charts) |

### Script Options And Contract Keys

The contract keys follow the `KEY_*` naming of version 1; where they differ from the script options of roadmap appendix
B.9 the host translates:

| Script option (B.9) | Contract | Why |
| --- | --- | --- |
| `headers` (render) | `headings` | `header` already means "the first row holds column names" |
| `format` (render) | `imageFormat` | `format` is the spreadsheet format of every other operation |
| `pages: true` / `{ maxRows, maxHeight, repeatRows }` | `pages` (Boolean) plus `maxRows`, `maxHeight`, `repeatRows` | Bundle keys stay flat |
| the output path of a paged render | `outputName` (its file name) | the plugin never sees paths |
| `data` (third argument of `xlsx.fill`) | `data`, or the second input | 256 KiB inline, larger through a descriptor (D253) |
| image paths inside `data` | `images` plus one input each | the plugin never sees paths |
| `index` of `removeChart` / `updateChart` | `index` (1-based) | same name |

The other options keep their names: `scale`, `gridLines`, `background`, `quality`, `password`, `outputPassword`,
`missing`, `evaluate`, `dateFormat`, `format` (fill, the target format), `sheet`, `range`, `title`, `columns`, `header`,
and every field of the chart spec. An error's `maxScale` reaches the script under the same name.

## Differences From The Roadmap Appendix C Draft

- `XlsxIds.OFFICIAL_PACKAGE` is `DEFAULT_PACKAGE_NAME` (the EPUB name); added `VARIANT_DEFAULT` and
  `REQUIRED_HOST_VERSION_CODE` (6641).
- Capability keys use the `xlsx` prefix of the other contracts instead of dotted names: `rows.sharedMemory` is
  `xlsxSharedMemory`, `formats.read` / `formats.write` are `xlsxFormatsRead` / `xlsxFormatsWrite`, `crypto.agile`,
  `crypto.rc4`, `formula.evaluate`, `rules.conditionalFormat` and `rules.validation` are values of `xlsxFeatures`, and
  `limits.*` became `xlsxMaxCellsFullLoad` (other ceilings are contract constants). Added `xlsxContractVersion`,
  `xlsxMaxContractVersion` and `xlsxPoiVersion`.
- `IXlsxPlugin.create(options)` added for the in-memory `xlsx.create` of appendix B.1 (the draft had no Binder entry for
  it).
- `IXlsxWorkbook.ackRows(opId, chunkIndex)` added for stream flow control (`ROW_STREAM_WINDOW`).
- `setCells(request, input)` became `setCells(request)` with the `entries` document; `recalc()` takes a request;
  `getSheetInfo(sheet)` takes a request; the writer `addRows` and `close` and the viewer `update` take a request
  Bundle as their first argument; the viewer `close(finish)` takes an options Bundle (`finish`).
- `split` moved from `run` to the workbook (`planSplit` plus `split`) so the host creates the outputs from the plan;
  `XlsxOps.RUN` is `convert`, `merge`, `dedupe`, `encrypt`, `decrypt`, `csvRecode`, `sniff`, `recalc`. `XlsxOps` also
  names `open` and `create`.
- `MODE_AUTO` added next to `full` and `stream` (appendix B.1 `mode: 'auto'`).
- Added keys beyond the draft list: error detail keys, `op`, `result`, `info`, `sheetInfo`, `displayNames`,
  `passwords`, `sourceFormat`, `sourceEncoding`, `sheetIndex`, `headerNames`, the chunk keys (`chunkMemory`, `chunkFd`,
  `chunkBytes`, `hasMore`, `nextRow`), `style`, `styleId`, `createIfMissing`, `entries`, `offset`, `results`,
  `ruleKind`, `rules`, the sheet and row-column operation keys, the sheet property keys, `anchorFrom` / `anchorTo`
  (image anchors, so `from` / `to` stay row numbers), `plan`, `planId`, `sheetNames`, `removed`, `sourceKind`,
  `finish`, `visible`, `row`, `col`, `values`, `outputPassword`, `replaceToken`. The draft keys `rule`, `by`, `columns` and `keep` keep their names;
  `columns` is an Int array of 1-based column numbers.
- Added closed sets (`SOURCE_KINDS`, `RULE_KINDS`, `SHEET_OPS`, `ROW_COLUMN_OPS`, `PROPS`, `SPLIT_BY`, `MERGE_MODES`,
  `KEEPS`, `SELECTABLES`, `CELL_TYPES`, `FEATURES`) and ceilings (`MAX_PLUGIN_HANDLES`, `MAX_CONCURRENT_OPERATIONS`,
  `MAX_CHUNK_BYTES`, `ROW_STREAM_WINDOW`, `MAX_DOCUMENT_BYTES`, `MAX_ERROR_MESSAGE_BYTES`, find, split, merge and
  format ceilings, `PROGRESS_THROTTLE_MS`). `MAX_OPTIONS_BYTES` is 64 KiB and `VIEWER_CLAIM_TIMEOUT_MS` 60 s.
- No default operation timeout (appendix D Q6 (a)); dates in the device default time zone (appendix D Q7 (a)).
