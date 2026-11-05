# Plugin Settings Transfer Protocol V1

Status: normative since common-plugin-api 1.1.0, `purpose` of `importSettings` since 1.1.1 (docs/settings/ROADMAP.md section 6: D24-D33, T22-T24; P15.1; appendix C Q70 / Q73). The
constants live in `plugin-api:common-plugin-api` as `AutoJs6PluginSettingsTransferContract`; the same library ships
the plugin side as `PluginSettingsTransferProvider` and `SharedPreferencesSettingsTransfer` (P15.2). A plugin that
takes part needs no newer host than its current minimum: the provider is passive and hosts before 6.8.1 never call it
(D31).

## Purpose

The settings archive (`autojs6-settings-<yyyymmdd-hhmmss>.zip`, appendix B of the roadmap) holds the host settings by
category. An official plugin keeps its own settings in its own process (its SharedPreferences, files or database),
which the host cannot and must not read. This protocol lets the plugin give its settings to the host as one JSON
document (`exportSettings`) and take such a document back (`importSettings`). The host stores the document as
`plugins/<packageName>/settings.json`, verbatim or sealed when the plugin marks it sensitive (see Secrets), and never
interprets the plugin's own fields.

The direction is the reverse of `official-plugin-settings-contract-v1.md` (`AutoJs6HostSettingsContract`, the host's
read-only appearance snapshot for plugins): here the plugin exposes the ContentProvider and AutoJs6 is the caller.

## Pieces

| Piece | Where | Roadmap |
| --- | --- | --- |
| Constants | `AutoJs6PluginSettingsTransferContract` (`common-plugin-api`) | T22, P15.2 |
| Plugin provider base class | `PluginSettingsTransferProvider` (`common-plugin-api`) | D28, T30, P15.2 |
| SharedPreferences helper | `SharedPreferencesSettingsTransfer` (`common-plugin-api`) | D28, P15.2 |
| Discovery, calls, host provider | `core/pref/plugin/`: `PluginSettingsDiscovery`, `PluginSettingsTransferClient`, `ContentProviderPluginSettingsProvider` | D26, D27, T25, P16.1 |
| Extension point and registry | `core/pref/PluginSettingsProvider` (`Exported.sensitive`, `Imported.restartNeeded`), `SettingsRegistry.pluginSettingsProviders` (discovered on demand) | T25, P16.1 |
| Archive | Manifest field `plugins` (`SettingsArchiveManifest.PluginEntry`), plugin file `plugins/<packageName>/settings.json`, sealed files (`SettingsSealedFile`) | T24, P16.2 |
| Wizards, deployment items | Export and import wizards, `InstallPluginItem` / `EnablePluginItem` | T26, T27, P16.3-P16.5 |
| Backups, script API | Periodic and pre-import backups, `settings.categories()` / `settings.export` | D30, T28, T29, P17 |

## Constants

All names are `const val` members of `AutoJs6PluginSettingsTransferContract` (T22):

| Constant | Value |
| --- | --- |
| `META_DATA_SETTINGS_TRANSFER` | `org.autojs.plugin.contract.SETTINGS_TRANSFER` (application meta-data, `Int`: the highest protocol version the plugin serves) |
| `AUTHORITY_SUFFIX` | `.autojs6.settings` (authority `<packageName>.autojs6.settings`; `authorityOf` / `contentUriOf`) |
| `PLUGIN_PERMISSION` | `org.autojs.permission.PLUGIN` |
| `PROTOCOL_VERSION` | `1` |
| `METHOD_EXPORT_SETTINGS`, `METHOD_IMPORT_SETTINGS` | `exportSettings`, `importSettings` |
| Request keys | `protocolVersion`, `hostPackageName`, `hostVersionCode`, `purpose`, `payload` |
| Result keys | `protocolVersion`, `payload`, `entries`, `sensitive`, `written`, `skipped`, `restartNeeded`, `error` |
| `PURPOSE_EXPORT`, `PURPOSE_BACKUP` | `export`, `backup` |
| Error codes | `UNSUPPORTED_PROTOCOL`, `INVALID_PAYLOAD`, `NEWER_FORMAT`, `TOO_LARGE`, `BUSY`, `FAILED` |
| `PAYLOAD_FORMAT`, `PAYLOAD_FORMAT_VERSION` | `autojs6-plugin-settings`, `1` |
| Payload keys | `format`, `formatVersion`, `packageName`, `versionCode`, `versionName`, `exportedAt`, `entries`, `settings` |
| Typed value keys and tags | `t`, `v`; `bool`, `int`, `long`, `float`, `string`, `stringSet`, `json` |
| `MAX_PAYLOAD_BYTES` | `262144` (256 KiB in UTF-8) |
| `CALL_TIMEOUT_MILLIS` | `10000` |

## Discovery

A plugin takes part when all of these hold (D26):

1. It is an official plugin (signer classified as official) and enabled in the plugin center. The host uses the plugin
   center's own checks (`PluginTrustManager`, `PluginEnableStore` with `PluginDefaultEnabledPolicy`) and skips a
   disabled application.
2. Its application declares the meta-data `org.autojs.plugin.contract.SETTINGS_TRANSFER` with the highest protocol
   version it supports (`Int`, `1` for this document).
3. It exports a ContentProvider with the authority `<packageName>.autojs6.settings`, protected by
   `org.autojs.permission.PLUGIN` (the permission that already protects its `org.autojs.plugin.INFO` service), and the
   provider belongs to the plugin package.

The host checks all three with `PackageManager` before any call. Third-party plugins are not admitted in v1 (appendix C
Q44); admitting them later changes only the one admission check in `PluginSettingsDiscovery`.

A plugin declares the provider and the meta-data like this:

```xml
<application>
    <provider
        android:name=".SettingsTransferProvider"
        android:authorities="${applicationId}.autojs6.settings"
        android:exported="true"
        android:permission="org.autojs.permission.PLUGIN" />
    <meta-data
        android:name="org.autojs.plugin.contract.SETTINGS_TRANSFER"
        android:value="1" />
</application>
```

## Calls

Both methods go through `ContentResolver.call(Uri.parse("content://<packageName>.autojs6.settings"), method, null,
extras)`, made synchronously from a worker thread of the host with a timeout of 10 seconds per call (D27). Every
request and every result carries `protocolVersion`.

### `exportSettings`

Request extras:

| Key | Type | Meaning |
| --- | --- | --- |
| `protocolVersion` | `Int` | `1` |
| `hostPackageName` | `String` | Application id of the calling AutoJs6 |
| `hostVersionCode` | `Long` | Version code of the calling AutoJs6 |
| `purpose` | `String` | `export` or `backup`, see below |

Result Bundle:

| Key | Type | Meaning |
| --- | --- | --- |
| `protocolVersion` | `Int` | `1` |
| `payload` | `String` | The JSON document below, at most 256 KiB in UTF-8 |
| `entries` | `Int` | Number of entries the document holds, shown by the wizards as "N items" |
| `sensitive` | `Boolean` | Optional, `false` when absent; `true` when the document holds secrets (see Secrets) |
| `error` | `String` | Present only on failure, see Errors |

`purpose` (T23):

| Value | Used for |
| --- | --- |
| `export` | A manual export from the export wizard, and `settings.export` of the script API |
| `backup` | The internal backup before an import (T9), and the periodic backup |

The plugin must return the same document for both values: `purpose` may only be used for logging or throttling.

### `importSettings`

Request extras: `protocolVersion`, `hostPackageName`, `hostVersionCode` as above, and

| Key | Type | Meaning |
| --- | --- | --- |
| `purpose` | `String` | Optional, since common-plugin-api 1.1.1: `import` or `undo`, see below |
| `payload` | `String` | A document `exportSettings` returned, on this or another device, by this or another version of the plugin |

`purpose` of an import (since common-plugin-api 1.1.1, appendix C Q70 / Q73):

| Value | Used for |
| --- | --- |
| `import` | A document of an archive the user imports with the import wizard |
| `undo` | "Undo last import": the document of the internal backup the host took on this device just before that import (`exportSettings` with `purpose = backup`) |

A missing `purpose` and any other value are read as `import`: hosts before 6.8.1 send none. The value does not change
the document; it lets a plugin take back on `undo` entries it refuses from an archive because only this device may set
them, such as a permission the user granted here (Three-Stove-Agent takes back full access, D97 of its roadmap). A
plugin built with common-plugin-api 1.1.0 ignores the key and imports both alike. In the SDK the value is
`PluginSettingsTransferProvider.Request.purpose`, with `Request.isUndo`.

Result Bundle:

| Key | Type | Meaning |
| --- | --- | --- |
| `protocolVersion` | `Int` | `1` |
| `written` | `Int` | Entries taken |
| `skipped` | `Int` | Entries left as they were: unknown, invalid, or of a newer schema of the plugin |
| `restartNeeded` | `Boolean` | Optional, `false` when absent; the plugin applies some entries only after it restarts (see Restart) |
| `error` | `String` | Present only on failure, see Errors |

## Payload

```json
{
  "format": "autojs6-plugin-settings",
  "formatVersion": 1,
  "packageName": "org.autojs.plugin.sample",
  "versionCode": 12,
  "versionName": "1.2.0",
  "exportedAt": "2026-10-20T15:30:00+08:00",
  "entries": 3,
  "settings": {
    "default": {
      "key_sample_mode": { "t": "string", "v": "fast" },
      "key_sample_limit": { "t": "int", "v": 20 }
    }
  }
}
```

- `format`, `formatVersion`, `packageName` and `entries` are the envelope the host checks: the format name, a
  `formatVersion` it reads (1), the package name of the directory and the number listed in the manifest.
- `versionCode`, `versionName` and `exportedAt` let the plugin migrate documents of its older versions; the host only
  copies them. `exportedAt` uses `yyyy-MM-dd'T'HH:mm:ssXXX`.
- `settings` belongs to the plugin. Plugins whose settings are SharedPreferences should use the typed form of the host's
  category files (store name -> key -> `{ "t", "v" }` with the tags `bool`, `int`, `long`, `float`, `string`,
  `stringSet`, `json`), so that one tool can read both; `SharedPreferencesSettingsTransfer` writes and reads this form.
  Other shapes are allowed.

## Secrets

Secrets of a plugin (tokens, passwords, API keys, pairing keys) follow D25 (appendix C Q43, replacing the Q29 draft
rule "left out in v1"). The plugin chooses one of two ways:

- Include them and answer `sensitive = true`. The host then seals the plugin file like the `credentials` category (D23 /
  T21: device slot, and the passphrase slot of P7.7 when the export sets a passphrase), marks the manifest entry
  `sensitive`, leaves the plugin unselected by default in the export wizard and shows the D2 warning when the user
  selects it. `settings.export` of the script API leaves a sensitive plugin out and records it as skipped with the
  reason `sensitive`, as Q37 does for `credentials`.
- Leave them out and answer `sensitive = false`; the document is stored as plain JSON.

`SharedPreferencesSettingsTransfer` answers `sensitive = true` when a key of a store's sensitive key list holds a value
and is written.

### Archive shape of a sensitive plugin (T24)

- The file name stays `plugins/<packageName>/settings.json`; its content is the D23 envelope JSON, produced and read by
  the same codec as the `credentials` category file (`SettingsSealedFile`). A sealed file the device cannot open is
  `LOCKED`, handled like `credentials`.
- The manifest entry is `{ "id": "<packageName>", "entries": N, "sensitive": true }`; `sensitive` is optional and
  `false` when absent, so the archive's `formatVersion` does not change.
- A 6.8.0 host importing such an archive skips the plugin directory as a whole (`TARGET_MISSING`, the first phase
  rule) and never fails on the envelope content.

## Host behavior

Export:

- The category step of the export wizard lists every plugin found by Discovery after the host categories, under the
  group "Official plugins", titled with the plugin label and "N items" from `exportSettings` (T26). Plugin settings are
  selected by default like the host categories, except sensitive ones. A plugin whose call fails is listed as
  unavailable with the reason (timeout, denied, busy or failed) and cannot be selected.
- For a selected plugin the host writes `payload` to `plugins/<packageName>/settings.json` (verbatim, or sealed when
  `sensitive`) and lists the plugin in the manifest. The host never changes the document.
- `settings.categories()` of the script API lists one item per discovered plugin after the host categories, sorted by
  package name: `{ id: "plugin:<packageName>", kind: "plugin", label, entries, defaultSelected: false, sensitive,
  available }`, with `reason` when the call failed. `settings.export` writes a plugin only when its id is requested
  (Q58); a sensitive plugin is skipped with the reason `sensitive`, a plugin that is not discovered or whose call fails
  with the reason `unavailable` (the error code goes to the log only), and the archive is written even when every
  requested plugin is skipped (Q59) (T28).
- The periodic backup and the internal backup before an import include every discovered plugin; a plugin that fails is
  recorded in the backup log and does not stop the backup (T29). The periodic backup asks with `purpose = backup`,
  leaves out a sensitive plugin (nothing in an automatic backup is sealed, R6) and logs one line per plugin: written
  with N entries, left out as sensitive, or failed with the error code, never a value (Q61). Backups triggered by a
  change of a host setting never include plugins and never wake a plugin process (D30); neither does the backup after
  an import, a reset or an undo (Q60).

Import:

- `SettingsImportPlanner` hands a plugin directory to its provider when the plugin passes Discovery. A plugin that is
  not installed, or installed but not enabled, becomes the deployment item "Install plugin X" or "Enable plugin X"
  linking to the plugin center (D29 / T27); the directory is imported after the item completes, and giving up counts
  it as `DECLINED`. The wizard lists importable plugins with the host categories.
- The host unseals a sensitive file first, then checks the envelope before calling: a document of another format, of
  another package name, or not a JSON object is skipped as `INVALID_VALUE`; a `formatVersion` above 1 is skipped as
  `NEWER_FORMAT`.
- Before calling `importSettings` the host calls `exportSettings` with `purpose = backup` and keeps that document in
  the internal backup (T9), so that "Undo last import" hands it back with `importSettings` and `purpose = undo`. A
  plugin whose backup call fails is not imported (T29).
- The result page lists `written` / `skipped` per plugin and reports failures by error code. When `restartNeeded` is
  true it says that some settings of plugin X apply after a restart; it offers no button and the host never restarts
  a plugin (D32).

## Plugin behavior

- `call` checks the caller before anything else: the calling package must be known (`getCallingPackage()` not empty)
  and must hold `org.autojs.permission.PLUGIN`, a signature permission defined by AutoJs6; otherwise it throws
  `SecurityException`. `android:permission` on the provider does not cover `call`, so the check is the provider's own.
  The provider serves no other method: `query`, `getType` and `insert` return null, `update`, `delete` and `openFile`
  are not served.
- A request whose `protocolVersion` is missing or not served is answered with `UNSUPPORTED_PROTOCOL`; a method the
  contract does not define is answered with a null Bundle.
- `exportSettings` returns settings the user chose, not caches, records of this device, downloaded files, models or
  history. Secrets follow the Secrets section.
- `importSettings` checks the envelope (format, `formatVersion`, `packageName`, `settings` is an object) and is lenient
  like the host (D9): it takes the entries it knows and that are valid, counts the others as `skipped`, and keeps the
  current value of every key the document does not mention unless the plugin documents that a missing key restores
  its default. It writes all entries at once (for example one `SharedPreferences.Editor.commit`) and is safe to repeat
  with the same document.
- `purpose = undo` follows the same rule: the backup document holds only what the plugin had before the import, so an
  entry the import added (an MCP Server token on a device whose server never issued one, a 3-Stove-Agent MCP profile
  of a new id, a paired client) stays after "Undo last import"; entries the backup holds return to their values
  (appendix C Q75 of `docs/settings/ROADMAP.md`).
- Both calls run on a Binder thread of the plugin, return within the timeout and do not show any UI.

`PluginSettingsTransferProvider` does all of the above except the plugin's own settings: a subclass implements
`exportSettings(Request): Exported` and `importSettings(JSONObject, Source, Request): Imported`, where `Source` is the
checked envelope (package name, version code and name, `exportedAt`) for migrations. Exceptions map to error codes:
`PluginSettingsTransferException` to its code, a `JSONException` of `importSettings` to `INVALID_PAYLOAD`, anything
else (logged) to `FAILED`; a `SecurityException` goes on to the caller.

```kotlin
class SettingsTransferProvider : PluginSettingsTransferProvider() {

    private val transfer by lazy {
        val preferences = requireNotNull(context).getSharedPreferences("settings", Context.MODE_PRIVATE)
        SharedPreferencesSettingsTransfer(
            SharedPreferencesSettingsTransfer.Store(
                name = "settings",
                preferences = preferences,
                keys = listOf(Key.string("key_sample_mode"), Key.int("key_sample_limit"), Key.string("key_sample_token")),
                sensitiveKeys = setOf("key_sample_token"),
            ),
        )
    }

    override fun exportSettings(request: Request) = transfer.exportSettings()

    override fun importSettings(settings: JSONObject, source: Source, request: Request) = transfer.importSettings(settings)
}
```

### Restart

When imported entries apply only after the plugin restarts, `importSettings` answers `restartNeeded = true` and the
plugin restarts itself; AutoJs6 only tells the user (D32). `PluginSettingsTransferProvider.restartProcessAfterImport`
(T30, `false` by default) does this for the plugin: when it is true and the result has `restartNeeded`, the process
exits about 500 ms after the result is returned, unless an activity of the plugin is in the foreground; the next call
or binding starts it again.

## Errors

`error` is one of:

| Code | Meaning |
| --- | --- |
| `UNSUPPORTED_PROTOCOL` | The request's `protocolVersion` is not one the plugin serves |
| `INVALID_PAYLOAD` | `importSettings` got a document it cannot read as a whole (not JSON, another format or package, no `settings` object) |
| `NEWER_FORMAT` | The document's `formatVersion`, or the plugin schema in it, is newer than the plugin reads, and nothing could be taken |
| `TOO_LARGE` | The document exceeds the 256 KiB limit of v1 |
| `BUSY` | The plugin cannot export or import now (for example during its own migration); the host lists it as busy and the user may try again |
| `FAILED` | Any other failure; the plugin logs the cause, the host shows a generic message |

Denied callers get `SecurityException`. `PluginSettingsTransferClient` maps every error code, a `SecurityException`, a
missing result Bundle and a timeout to an `IOException` that carries the code, and the host reports the plugin as
failed; it never retries in the background. The one exception is a call the system refused because it would not start
the plugin process (ColorOS and similar systems with default settings, where `ContentResolver.call` throws
`IllegalArgumentException("Unknown authority ...")`): on a worker thread the host wakes the plugin once through
`PluginAutoWake` (enabled plugins only, with its backoff) and calls again within the same timeout (settings ROADMAP
appendix C Q72).

## Versioning

- `protocolVersion` versions the Bundles; this document is version 1. New optional keys may be added within version 1
  and are ignored by readers that do not know them; changing a key's type or meaning needs version 2. The host calls a
  plugin with the lower of the two versions; a plugin that receives a version it does not serve answers
  `UNSUPPORTED_PROTOCOL`.
- `formatVersion` versions the payload envelope. The host skips a document of a higher version (`NEWER_FORMAT`); the
  plugin's own schema inside `settings` is the plugin's business, migrated with `versionCode`.
- The manifest of the archive keeps its own `formatVersion` (appendix B); plugin directories and the optional
  `sensitive` field do not change it.
- `common-plugin-api` adds members compatibly within its major version; the constants above never change.

## Limits

- 256 KiB per payload in UTF-8, well below the Binder transaction limit; larger settings need a file-based transfer
  (`openFile`) in protocol version 2.
- The archive's limit of 16 MB (T7) applies to all plugin files together with the host categories and data files.

## Open questions

None. Plugin secrets were settled by appendix C Q43 (D25). New questions are registered in appendix C of
docs/settings/ROADMAP.md from Q53.
