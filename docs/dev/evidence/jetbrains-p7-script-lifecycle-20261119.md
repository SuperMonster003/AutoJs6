# Dev connection script lifecycle (JetBrains plugin roadmap P7.4), 2026-11-19

Roadmap: `D:/idea-projects/AutoJs6-JetBrains-Plugin/ROADMAP.md` P7.4, Q31 = A (results are merged there from the board notes `notes/jetbrains/p7-4-roadmap-patch.md`). Protocol text: `AutoJs6-VSCode-Extension/protocol.md` section 12. Draft: `notes/jetbrains/spike-run-session.md` ("宿主事件的帧格式草案").

## What changed

- New feature `script.lifecycle`, announced in the host hello (and `sys.info`). When the peer declares it too, the scripts that connection's commands start (`run`, `rerun`, `run_project`, request `script.run`) are reported to it as `script` frames: one `started` (at `onStart`, after TypeScript compilation and engine creation) and one `ended` (`reason` success / error / stopped, `error` one-line summary, `durationMs`) per execution, with `id` (as sent), `command`, `executionId`, `name`, `ts`. A launch that gives no execution is a single `ended` with `executionId: null`; an execution that fails before `onStart` gets `started` and `ended` with the same `ts`.
- `pluginclient/RemoteScriptLifecycle.kt` (new): one global `ScriptExecutionListener`, registered on the first tracked launch; records hold plain values and the connection weakly, are dropped when the execution ends, and lose their connection when it closes (`JsonSocket.releaseResources`). Race of short scripts: while a launch is in progress, events of executions nobody claimed yet are kept (values only, at most 64) and replayed when the launch claims its execution. Rerun: before a `started`, executions of the same id whose stop was requested and that have not reported their end yet get their `ended (stopped)` first; their late real end is ignored.
- `script.list` (new request): running scripts started by declaring connections, with `own`; a declaring requester takes over the scripts of closed connections. `script.run` results carry `executionId` for declaring connections.
- Routing: `JsonSocketServer` / `JsonSocketClient` / `JsonSocket.handleBytes` pass the connection to `DevPluginResponseHandler.handle(source, data)`; `run_project` uses the `ProjectLauncher.launch(service, prepare)` overload that returns the execution (no change to `ProjectLauncher`). Connections that do not declare the feature are not tracked; nothing changes for them (VSCode extension, the 6.8.0 behaviour).

## E1

- `:app:testAppDebugUnitTest` with `RemoteScriptLifecycleTest`, `RemoteScriptExecutionsTest`, `DevClientIdentityTest`, `StaticReferenceGuardTest` (shared tree, `--no-daemon`, in-process Kotlin): BUILD SUCCESSFUL in 2m 23s; 17 + 5 + 9 + 9 tests, 0 failures. `RemoteScriptLifecycleTest`: start and success with durations, error summary, interruption and requested stop, rerun order (old end before new start, late old end ignored), rerun after the old one ended, a script that ended or started before its launch returned, failure before `onStart`, events of other executions never reported, only declaring connections tracked and only the starter hears, listener registered once, closed connection, `script.list` with take-over, launches without an execution, an execution that never runs, `stopAll`, reason and summary helpers.
- `StaticReferenceGuardTest` 9 / 9 with no whitelist change: the new state is instance state of `DevPluginService` (no static field, no registration call of the guarded kinds).
- `:app:assembleAppDebug`: BUILD SUCCESSFUL in 2m 17s (versionCode 6642).
- `.python/check_translations.py --record-sync` then `check_translations.py`: `CHANGELOG_TRANSLATIONS_OK languages=10`; `generate_markdown.py --check`: `MARKDOWN_OK languages=10 artifacts=22 mode=check`. The 10 new changelog lines (host) and 10 (extension) checked by script for non-ASCII punctuation: 0 problems.

## E3

Device: XQ-AT72 (QV710AF65F), Android 12 (API 31), this build (versionCode 6642, debug), USB, server mode through `adb forward` to 7347. Script: `py -3.12 -I -u tools/jetbrains-p7/dev_script_lifecycle_check.py -s QV710AF65F` (reuses `tools/issue597/protocol_client.py`). Run 1: 27 / 27 PASS (TypeScript Compiler plugin not installed). Run 2, with TypeScript Engine 0.7.1 (debug) installed for the run: 28 / 28 PASS.

| Item | Result (run 2) |
|---|---|
| Host hello | declares `script.lifecycle` (8 features) |
| Script ending after 3 s | `started` then `ended (success)`, durationMs 3015 (run 1: 3018); command to `started` 61 ms; name `$remote/success.js`; `executionId` 17 equals `engines.myEngine().id` logged by the script (confirms `ScriptExecution.getId()` is the id scripts see) |
| Script throwing `new Error("p74 boom")` | `ended (error)`, error `Error: p74 boom ($remote/error.js#1)` |
| `stop` of a long script | `ended (stopped)`, durationMs 473 |
| `rerun` of a running script | `started run`, `ended stopped`, `started rerun`, `ended success`; no late event of the old execution |
| Script ending at once (`1 + 1;`) | full pair, durationMs 3 |
| `.ts` script | command to `started` 1875 ms (compilation runs before `onStart`), `started` to `ended` 312 ms for `sleep(300)`. Run 1 without the compiler plugin: `started` and `ended (error)` at the same `ts`, error "TypeScript Compiler plugin is unavailable. Install or enable it in Plugin Center, then try again." |
| `.node.js` script (Node.js Runtime plugin) | command to `started` 78 ms, `started` to `ended` 1252 ms for a 500 ms timer: the plugin runtime start counts in the duration |
| Connection without the feature | no `script` frame; its scripts are not reported to the declaring connection |
| `script.list` with two running scripts | both listed with `own: true` and `startedAt`; `own: false` for the connection without the feature; empty after they ended |
| `stopAll` | one `ended (stopped)` per running script |
| `script.run` of a device file | result carries `executionId` 28, events carry `command: "script.run"` and the path as sent |
| `run_project` (zip with project.json and main.js) | pair with `command: "run_project"` and the id as sent |
| Reconnect | a new declaring connection takes over the still running script of a closed one through `script.list` (`own: true`) and gets its `ended`; a script that ended while its connection was closed is not listed and not replayed |

The unconfirmed points of the draft are settled: `executionId` = `ScriptExecution.getId()` = engine id; `started` comes after TypeScript compilation; executions started by these commands never carry a debugging request, so the held debugging start of 3-Probe does not apply to them. The device was given back with the original host (versionCode 6641, md5 checked), TypeScript Engine uninstalled (it was not installed), server mode stopped again (it was not running), no device file, probe file or adb forward left. The run sends `stopAll`, which stops every script on the device.
