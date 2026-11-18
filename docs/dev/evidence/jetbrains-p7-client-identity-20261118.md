# Dev connection client identity (JetBrains plugin roadmap P7.1 / P7.2), 2026-11-18

Roadmap: `D:/idea-projects/AutoJs6-JetBrains-Plugin/ROADMAP.md` P7.1, P7.2, appendix B (results are merged there from the board notes `notes/jetbrains/p7-roadmap-patch.md`). Protocol text: `AutoJs6-VSCode-Extension/protocol.md` section 3.2.

## What changed

- Hello fields `client` / `clientVersion` / `ide` are read into `pluginclient/DevClientIdentity` (kept per connection as `JsonSocket.peerIdentity`). No `client` (or `vscode`) = VSCode extension, checked by `extensionVersion >= VSCODE_EXT_REQUIRED_VERSION` (1.0.13, unchanged); `jetbrains` is checked by `clientVersion >= JETBRAINS_PLUGIN_REQUIRED_VERSION` (new in `version.properties`, 1.0.0); other values only need `protocolVersion >= 2`. The check runs in client mode only, as before; server mode never checked versions.
- Prompts name the client (`ide`, else "VSCode" / "JetBrains IDE" / `client` as sent): connect / disconnect toasts of server mode, the approval hint of client mode, the project unpack error sent back to the IDE. The rejection dialog shows the minimum version and repository of the plugin of that type.
- Managers: client mode shows a "Client" row (type and IDE) and "Client version"; server mode rows are titled "<client> - <host> [platform]", JetBrains IDEs use `drawable/ic_jetbrains_ide_black_48dp.xml`.
- Strings, 11 directories: renamed 5 (`error_failed_to_unpack_project_from_client`, `text_client_connected_format`, `text_client_disconnected_format`, `text_client_host`, `text_waiting_for_client_approval_format`), reworded 6 (`summary_lan_discovery`, `summary_notify_client_connection_changes`, `summary_reconnect_client`, `text_no_clients_connected`, `text_scan_qr_code_to_connect_hint`, `description_local_network_permission`), added 7, removed the unused `text_extension_version`; the three VSCode-specific strings stay and gained JetBrains counterparts.

## E1

- `:app:testAppDebugUnitTest --tests org.autojs.autojs.pluginclient.DevClientIdentityTest` + `:app:assembleAppDebug` (shared tree, build number auto increment off): BUILD SUCCESSFUL in 6m 54s; 9 tests, 0 failures (no client, explicit vscode, jetbrains with and without `ide`, versions too low or missing, other client by protocol version, malformed fields, long names, BuildConfig values).
- `.python/check_translations.py --record-sync` then `check_translations.py`: `CHANGELOG_TRANSLATIONS_OK languages=10`; `generate_markdown.py --check`: `MARKDOWN_OK languages=10 artifacts=22 mode=check` (22 generated files, +1 line each).
- The host has no `ApplicationTextPunctuationTest`; the new and reworded strings (17 names x 11 directories = 187 values) and the 10 changelog lines were checked by script with the `COMMON_AGENTS.md` rules (non-ASCII punctuation, arrows, full-width forms, unescaped quotes, placeholders equal across languages, name order, removed names gone): 0 problems.

## E3

Device: XQ-AT72 (QV710AF65F), Android 12 (API 31), locale en-US, this build (versionCode 6642, debug), USB. Server mode through `adb forward` to 7347, client mode through `adb reverse` to a port on the PC. Script: `py -3.12 -I -u tools/jetbrains-p7/dev_client_identity_check.py -s QV710AF65F --out <dir>` (reuses `tools/issue597/protocol_client.py`). Result 14 / 14 PASS:

| Item | Result |
|---|---|
| Server mode, hello without `client` (extensionVersion 1.3.0) | kind VSCODE, display "VSCode", version 1.3.0; toast "VSCode connected: P7-CHECK-PC" |
| Server mode, `client: "jetbrains"`, `clientVersion` 1.0.0, `ide` "WebStorm 2026.2" (extensionVersion 1.1.0) | kind JETBRAINS, display "WebStorm 2026.2", description "JetBrains IDE (WebStorm 2026.2)", version 1.0.0; toast "WebStorm 2026.2 connected: P7-CHECK-PC" |
| Server mode manager with both connected | rows "VSCode - P7-CHECK-PC [win32]" (laptop icon) and "WebStorm 2026.2 - P7-CHECK-PC [win32]" (JetBrains icon), versions v1.3.0 / v1.0.0 |
| JetBrains client sends `bye(user)` | toast "WebStorm 2026.2 disconnected: P7-CHECK-PC", the VSCode connection stays |
| Client mode, JetBrains 1.0.0 answering `pending` first | toast "Waiting for approval in WebStorm 2026.2...", then connected; manager row "Client: JetBrains IDE (WebStorm 2026.2)"; switched off with `bye(user)` |
| Client mode, JetBrains `clientVersion` 0.9.0 | rejected; dialog "The version of the JetBrains plugin does not meet the requirements. Minimum version: 1.0.0, Current version: 0.9.0, Repository URL of JetBrains plugin: https://github.com/SuperMonster003/AutoJs6-JetBrains-Plugin" |
| Client mode, no `client`, extensionVersion 1.0.12 | rejected with the VSCode extension text (minimum 1.0.13) |
| Client mode, no `client`, extensionVersion 1.3.0 | connected as before; switched off with `bye(user)` |

Screenshots (9, downscaled PNG, 952 KB): `D:/idea-projects/.claude/boards/notes/jetbrains/p7-evidence/`. The device was given back with the original host (versionCode 6641, md5 checked), server mode as found (it was running before), the client mode "closed by the person" flag restored, no probe files or adb forwards left.
