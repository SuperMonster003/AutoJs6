# Explorer archive user message v1

## Purpose

An archive plugin may attach one plain-language sentence for the user to an archive failure. AutoJs6
shows that sentence instead of its own text for the failure reason, so a plugin that knows more than
the host's generic error codes (the archive is damaged, the compression method is unsupported, the
storage is full, a file with the new name already exists, ...) can say so in the user's language.

The English diagnostic in `errorMessage` is unchanged: hosts write it to the log and never show it.
The sentence is optional. A plugin that sends nothing keeps the host's reason-based text.

Introduced for 3-Tally Sheet Q288 (c) in AutoJs6 6.8.1. The official 3-Stack Archive plugin sends it
from version 3.1.5.

## The key

The same optional `String` key in the three archive failure Bundles:

| Failure | Bundle | Constant |
|---|---|---|
| Opening | result of `IExplorerActionPlugin.openArchiveV11` with an error code | `ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE` |
| Extraction | `IExplorerArchiveOperationCallback.onFailed` of `extractEntries` | `ExplorerArchiveOperationKeys.ERROR_USER_MESSAGE` |
| Mutation | `IExplorerArchiveOperationCallback.onFailed` of `mutateEntries` and `addEntries` | `ExplorerArchiveMutationKeys.ERROR_USER_MESSAGE` |

The value of all three constants is `errorUserMessage`. A plugin built against an older protocol
library may define the string itself.

## No protocol version change

The key is not tied to a protocol version and `ExplorerActionProtocol.VERSION` stays at 28. A host
reads the key whenever it is present, whatever protocol version the plugin declares; the official
archive plugin, for example, still declares protocol v21. The mixed-version cases are safe:

- An old host and a new plugin: the host does not read unknown keys and shows its reason-based text.
- A new host and an old plugin: the key is absent and the host shows its reason-based text.
- A new host and a new plugin: the host shows the plugin's sentence when it passes the checks below.

## What the sentence says

- One or two short sentences for the user: what went wrong and, when there is one, what to do.
- In the host's current interface language, not the system language and not the plugin's own
  language setting. An official plugin reads it from the host settings provider
  (`content://org.autojs.autojs6.plugin.settings`, method `getSettings`, key `resolvedLanguageTag`).
  When the plugin cannot tell the host's language, it sends no sentence.
- No exception class names, failure codes, paths of internal files or other diagnostics; those
  belong in `errorMessage`.
- Not sent for a cause the plugin cannot name (no generic "Something went wrong"), for a
  cancellation, or for a failure the host answers with an interaction: a required or wrong password
  when opening, and `EXTRACTION_ERROR_INTERACTION_REQUIRED` of an extraction. Hosts ignore the key in
  those cases (cancellation and interaction keep the host's own text and dialogs).
- The sentence is shown as is, without the plugin name in front of it, because the user has just
  chosen the plugin's action.

## Length

- At most `ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH` (120) Unicode code points.
- At most two lines of a text toast on a phone. Android 12 and later cut a toast after its second
  line, so the host estimates the lines with the same width model as its own failure texts: greedy
  breaks at spaces and between East Asian wide letters, letter widths of the system fonts in a few
  classes, 1751 units per line (a wide letter is 100, a Latin lower-case letter about 54). In practice
  that is about 34 Chinese, Japanese or Korean characters, or about 60 Latin or Cyrillic letters.
- A sentence over either limit is not cut and does not get an ellipsis: the host ignores it and shows
  its reason-based text instead.

## Sanitizing

The host cleans the sentence before the checks above:

1. Control characters (`\p{Cc}`, including line breaks and tabs), format characters (`\p{Cf}`,
   including bidirectional controls and zero-width characters) and line or paragraph separators
   (`\p{Zl}`, `\p{Zp}`) become spaces.
2. Runs of white space collapse to one space; leading and trailing white space is removed.
3. An empty result counts as no sentence.

A value that is not a `String` counts as no sentence. A rejected or missing sentence never makes the
failure itself invalid: the host still reads the error code and shows its reason-based text.

## Host implementation

- Parsing: `ExplorerActionPluginHost.openArchive` (opening), `ExplorerArchiveSessionConnection`
  (`decodeFailure`, `decodeMutationFailure`), all through `ExplorerArchiveUserMessage.sanitize`.
- Data: `ExplorerArchiveOpenRemoteFailure.userMessage`, `ExplorerArchiveExtractionFailure.userMessage`,
  `ExplorerArchiveMutationFailure.userMessage`.
- Display: `ExplorerActionFailureText.message` (opening) and `ExplorerActionFailureText.archiveMessage`
  (extraction and mutation, called by `ExplorerArchiveCoordinator`).
- Tests: `ExplorerArchiveUserMessageTest`, `ExplorerActionFailureTextTest`.
