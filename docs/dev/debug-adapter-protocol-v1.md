# Debug Adapter Plugin Protocol V1

Status: versioned V1 contract. The host contract module `plugin-api/debug-adapter-api`
(3-Probe roadmap P2.1) freezes the six AIDL interfaces, the Bundle keys, the JSON field
names, the vocabularies and the ceilings listed here. Transaction numbers are frozen in
declaration order; a later contract version may only append methods, optional keys,
optional JSON fields and vocabulary values (roadmap T2). The host side (debug broker,
session controller, drawer, development connection tunnel, `debugging` module) lands with
roadmap P2.2 - P2.6; the delivering host build is `DebugAdapterIds.REQUIRED_HOST_VERSION_CODE`.

Every constant of the five contract objects appears in exactly one table below whose first
header cell names the object; `DebugAdapterProtocolDocTest` fails when a constant is missing,
unknown, or documented with another value.

## Decision

The debug adapter is a separate plugin APK (3-Probe Debugger,
`io.github.supermonster003.autojs6.plugin.three.probe.debugger`) with its own UID and process.
The DAP listener (default port 8347), the Node.js Inspector relay (default port 8348), the
pairing store and the DAP state machine live in that plugin and are never loaded into the
AutoJs6 process. The host contributes one debug broker Binder per opened server. The broker
maps a small set of methods onto the host debug core (`org.autojs.autojs.core.debug`) and
pushes debug events through its own oneway event sink (roadmap T3), because the generic
`host-capability-api` broker only has request / response.

Version 1 defines every method and key that plugin releases 1.0.0 - 1.1.0 need (roadmap T2).
Optional behaviour is announced by feature bits: the plugin reads `debugBrokerFeatures` and
the host reads `debugAdapterFeatures`; neither side calls a method the other did not announce.
Data breakpoints are such an optional slot, announced from 3-Probe P10.2c on (see "Data Breakpoints").

Additions to version 1 stay inside that rule and keep `contractVersion` at 1 (roadmap T127): full
source names (Q104 B, feature `source_names`) and Rhino child scripts of a Node.js launch
(Q99 B, feature `node_child_targets`) are optional JSON fields and one optional launch argument,
announced by features. A plugin that finds a feature missing keeps the version 1 behaviour
described next to it; a host never applies `nodeChildTargets` unless the launch asks for it.
Data breakpoints (3-Probe P10.2c, T229, feature `data_breakpoints`) fill the slot version 1 kept
for them: the constants were in the contract from the start, so the plugin needs no new AAR.
Two later additions follow the same rule: the address of the development connection in tunnel
`open` frames (Q137 A, T179: optional key `tunnelPeerAddress`, feature `tunnel_peer_address`) and
the continue reason `ui_thread_kept_running` (Q143 B, T178), a vocabulary value that an older plugin
treats like any other continue. AIDL, transaction order and `contractVersion` stay unchanged; an old
plugin ignores the extra key, and a new plugin on an older host sees no feature and no key.
The wait a Node.js launch may ask for (Q236, host 6.8.1: `inspectorWaitForFrontendTimeoutMs` as an
argument of `target.launch`, a field name of version 1) needs no feature: an older host ignores the
argument and answers with the wait that applies.

## V1 Binder Surface

Package `org.autojs.plugin.debug.adapter.api`:

```aidl
interface IDebugAdapterPlugin {
    PluginInfo getInfo();
    Bundle getCapabilities();
    IDebugAdapterSession openServer(in Bundle config, IDebugHostBroker broker, IDebugAdapterCallback callback);
}

interface IDebugAdapterSession {
    Bundle getStatus();
    void updateConfig(in Bundle config);
    void sendTunnelFrame(in Bundle frame);
    void stop(in Bundle reason);
    void close();
}

oneway interface IDebugAdapterCallback {
    void onStatus(in Bundle status);
    void onEvent(in Bundle event);
    void onTunnelFrame(in Bundle frame);
}

interface IDebugHostBroker {
    Bundle getBrokerInfo();
    void dispatch(in Bundle request, IDebugHostCallback callback);
    void subscribe(IDebugHostEventSink sink);
    void destroy(in Bundle reason);
}

oneway interface IDebugHostCallback { void onResponse(in Bundle response); }
oneway interface IDebugHostEventSink { void onEvent(in Bundle event); }
```

- Control plane (host -> plugin): `IDebugAdapterPlugin`, `IDebugAdapterSession`; the plugin
  answers through `IDebugAdapterCallback`.
- Data plane (plugin -> host): `IDebugHostBroker`; the host answers each `dispatch` exactly once
  through `IDebugHostCallback` and pushes debug events through `IDebugHostEventSink`.
- `dispatch` returns at once; the answer may arrive on any host thread. Both sides must accept
  Binder calls on binder threads and must never block on the peer.
- `DebugAdapterAidlOrderTest` freezes the method order and the `oneway` flags.

## Discovery And Identity

| DebugAdapterActions | Value | Meaning |
|---|---|---|
| `INFO` | `org.autojs.plugin.INFO` | Generic plugin-discovery action of the `IPluginInfoProvider` service |
| `SERVICE_ACTION` | `org.autojs.plugin.DEBUG_ADAPTER` | Action of the `IDebugAdapterPlugin` service (roadmap T1) |
| `SERVICE_CATEGORY` | `debug-adapter` | Category paired with the service action |
| `PLUGIN_PERMISSION` | `org.autojs.permission.PLUGIN` | Signature permission every plugin entry point requires |
| `OPEN_SETTINGS` | `org.autojs.plugin.debug.adapter.action.OPEN_SETTINGS` | Parameterless settings activity, behind the permission |

| DebugAdapterIds | Value | Meaning |
|---|---|---|
| `PLUGIN_ID` | `three-probe-debugger` | `PluginInfo` id |
| `ENGINE` | `debug-adapter` | `PluginInfo` engine |
| `VARIANT_DEFAULT` | `default` | `PluginInfo` variant |
| `DEFAULT_PACKAGE_NAME` | `io.github.supermonster003.autojs6.plugin.three.probe.debugger` | Only this package is bound |
| `REQUIRED_HOST_VERSION_CODE` | `6641` | Smallest host `versionCode` the plugin may require (6.8.1, roadmap T28) |

| DebugAdapterCapabilityKeys | Value | Meaning |
|---|---|---|
| `REQUIRES_HOST_VERSION` | `requiresHostVersion` | Long: host `versionCode` the plugin requires |
| `CONTRACT_VERSION` | `debugAdapterContractVersion` | Int: contract version the plugin implements |
| `DAP_SPEC_VERSION` | `debugAdapterDapSpecVersion` | String: DAP specification version, for example `1.70` |
| `ENGINES` | `debugAdapterEngines` | String array: engines the plugin can debug |
| `FEATURES` | `debugAdapterFeatures` | String array: optional features the plugin implements |
| `SETTINGS_VERSION` | `debugAdapterSettingsVersion` | Int: 1 = `OPEN_SETTINGS` and saved configuration |
| `USER_STOPPED` | `debugAdapterUserStopped` | Boolean, `getCapabilities` only: the user stopped the listener |

The capability keys appear both in `PluginInfo.capabilities` and in `getCapabilities()`, so the
plugin center and the drawer can show compatibility without opening a server.

## Bundle Keys

All keys live in `DebugAdapterContract`. Unknown keys are ignored; a missing optional key takes
the documented default.

### Contract version and ports

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `CONTRACT_VERSION` | `1` | Version of the control plane and the broker; they move together |
| `MIN_CONTRACT_VERSION` | `1` | Oldest version this module accepts |
| `MAX_CONTRACT_VERSION` | `1` | Newest version this module accepts |
| `KEY_CONTRACT_VERSION` | `contractVersion` | Int: sender's version, in config, status and broker info |
| `DEFAULT_DAP_PORT` | `8347` | Default DAP listener port (roadmap D10) |
| `DEFAULT_RELAY_PORT` | `8348` | Default Node.js Inspector relay port (roadmap P3.7) |
| `MIN_PORT` | `1024` | Lowest configurable port |
| `MAX_PORT` | `65535` | Highest configurable port |

### Server config (`openServer`, `updateConfig`)

A missing key means the value saved in the plugin settings. `updateConfig` takes a partial
Bundle; changing a port, the bind scope or the token mode restarts the listeners.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_SERVER_CONFIG_DAP_PORT` | `serverConfigDapPort` | Int: DAP port |
| `KEY_SERVER_CONFIG_RELAY_PORT` | `serverConfigRelayPort` | Int: relay port, different from the DAP port |
| `KEY_SERVER_CONFIG_BIND_SCOPE` | `serverConfigBindScope` | String: bind scope; `loopback` on first use |
| `KEY_SERVER_CONFIG_TOKEN_MODE` | `serverConfigTokenMode` | Boolean: require the pairing token on every connection (roadmap D12) |
| `KEY_SERVER_CONFIG_HOST_LABEL` | `serverConfigHostLabel` | String: device label shown to clients, at most 64 characters |
| `KEY_SERVER_CONFIG_START_REASON` | `serverConfigStartReason` | String: why the host opens the server |
| `BIND_SCOPE_LOOPBACK` | `loopback` | Listen on 127.0.0.1 only (ADB forwarding) |
| `BIND_SCOPE_LAN` | `lan` | Listen on all interfaces; new LAN clients need confirmation on the phone (roadmap T24) |
| `START_REASON_USER` | `user` | The user switched the listener on |
| `START_REASON_DEV_CONNECTION` | `dev_connection` | A development connection asked for debugging (`debug.start`, roadmap T18) |
| `START_REASON_DEBUG_RUN` | `debug_run` | The editor started a debug run that needs the listener |

### Status (`getStatus`, `onStatus`)

`onStatus` always carries a full snapshot.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_STATUS_STATE` | `statusState` | String: listener state |
| `KEY_STATUS_DAP_PORT` | `statusDapPort` | Int: bound DAP port while running |
| `KEY_STATUS_RELAY_PORT` | `statusRelayPort` | Int: bound relay port while running |
| `KEY_STATUS_BIND_SCOPE` | `statusBindScope` | String: bind scope in effect |
| `KEY_STATUS_TOKEN_MODE` | `statusTokenMode` | Boolean: token mode in effect |
| `KEY_STATUS_ENDPOINTS` | `statusEndpoints` | String array: reachable `host:port` addresses, loopback first |
| `KEY_STATUS_PAIRED_CLIENT_COUNT` | `statusPairedClientCount` | Int: clients that completed pairing |
| `KEY_STATUS_ACTIVE_SESSION_COUNT` | `statusActiveSessionCount` | Int: open DAP sessions, at most 4 |
| `KEY_STATUS_STARTED_AT` | `statusStartedAt` | Long: wall-clock milliseconds of reaching `running` |
| `KEY_STATUS_HOST_AVAILABLE` | `statusHostAvailable` | Boolean: false after the plugin saw the host die |
| `KEY_STATUS_LAST_ERROR_CODE` | `statusLastErrorCode` | String: code of the last failure; absent when none |
| `KEY_STATUS_LAST_ERROR` | `statusLastError` | String: detail of the last failure, at most 4096 bytes |
| `STATE_STOPPED` | `stopped` | No listener |
| `STATE_STARTING` | `starting` | Binding the ports |
| `STATE_RUNNING` | `running` | Listening; ports and endpoints are present |
| `STATE_STOPPING` | `stopping` | Closing sessions and sockets |
| `STATE_FAILED` | `failed` | Start failed; `statusLastErrorCode` says why |

### Errors and reasons (control plane)

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_ERROR_CODE` | `errorCode` | String: error or reason code |
| `KEY_ERROR_MESSAGE` | `errorMessage` | String: detail for logs and the drawer, at most 4096 bytes |
| `ERROR_UNSUPPORTED_CONTRACT` | `unsupported_contract` | The peer's contract version is outside the supported range |
| `ERROR_INVALID_CONFIG` | `invalid_config` | A config value is out of range or both ports are equal |
| `ERROR_PORT_IN_USE` | `port_in_use` | A configured port is taken |
| `ERROR_BIND_FAILED` | `bind_failed` | Any other socket failure |
| `ERROR_ALREADY_OPEN` | `already_open` | A second `openServer` while a session is open |
| `ERROR_INTERNAL` | `internal` | Unexpected failure; also a broker error code |
| `REASON_USER_REQUEST` | `user_request` | The user stopped the listener or the debug session |
| `REASON_HOST_SHUTDOWN` | `host_shutdown` | The host is closing the session (service teardown, plugin disabled) |
| `REASON_HOST_DIED` | `host_died` | Recorded by the plugin after the host process died |
| `REASON_PLUGIN_DIED` | `plugin_died` | Recorded by the host after the plugin process died |
| `REASON_CONFIG_CHANGED` | `config_changed` | Listener restart caused by `updateConfig` |

`stop` and `destroy` take a reason Bundle with `errorCode` set to a `REASON_*` value and an
optional `errorMessage`.

### Adapter events (`IDebugAdapterCallback.onEvent`)

Informational only; the host uses them for the drawer, notifications and the editor indicator.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_EVENT_TYPE` | `eventType` | String: event type |
| `KEY_EVENT_TEXT` | `eventText` | String: short description, at most 2048 bytes |
| `KEY_EVENT_TIMESTAMP` | `eventTimestamp` | Long: wall-clock milliseconds |
| `KEY_EVENT_CLIENT_NAME` | `eventClientName` | String: DAP client name, at most 256 bytes |
| `KEY_EVENT_TARGET_ID` | `eventTargetId` | String: target the event concerns |
| `EVENT_PAIRING_REQUESTED` | `pairing_requested` | A LAN client asks to pair; the phone shows the confirmation |
| `EVENT_CLIENT_PAIRED` | `client_paired` | A client completed pairing |
| `EVENT_CLIENT_REVOKED` | `client_revoked` | A paired client was revoked |
| `EVENT_SESSION_STARTED` | `session_started` | A DAP session started (launch or attach) |
| `EVENT_SESSION_ENDED` | `session_ended` | A DAP session ended |
| `EVENT_WARNING` | `warning` | Anything the user should see, for example a rejected token |

### Tunnel frames (`sendTunnelFrame`, `onTunnelFrame`)

The development connection (VSCode extension, JetBrains plugin) may carry DAP messages inside
its existing connection instead of the DAP port (roadmap D11, T18). The host already
authenticated that connection, so a tunnel needs no pairing or token. The host opens a tunnel
with an `open` frame; both sides then exchange `message` frames in order; either side ends it
with `close`. A DAP message longer than `MAX_TUNNEL_FRAME_BYTES` is split into consecutive
`message` frames with `tunnelMore = true` on every part but the last. The host sends parts of at most
64 KiB of UTF-8 (Q103 = A); the development connection side is described in
"Development Connection Tunnel".

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_TUNNEL_ID` | `tunnelId` | Long: tunnel id chosen by the host |
| `KEY_TUNNEL_FRAME_KIND` | `tunnelFrameKind` | String: frame kind |
| `KEY_TUNNEL_PAYLOAD` | `tunnelPayload` | String: DAP message JSON or a part of it |
| `KEY_TUNNEL_MORE` | `tunnelMore` | Boolean: the message continues in the next frame; default false |
| `KEY_TUNNEL_CLIENT_NAME` | `tunnelClientName` | String, open frames: development connection client name |
| `KEY_TUNNEL_PEER_ADDRESS` | `tunnelPeerAddress` | String, open frames: IP address of the development connection's other end, when known (Q137 A) |
| `TUNNEL_FRAME_OPEN` | `open` | Host -> plugin: a tunnel opened |
| `TUNNEL_FRAME_MESSAGE` | `message` | Either direction: DAP message bytes |
| `TUNNEL_FRAME_CLOSE` | `close` | Either direction: the tunnel ends; may carry `errorCode` / `errorMessage` |

`tunnelPeerAddress` (Q137 A, T179, feature `tunnel_peer_address`) is the address the host sees
for the computer at the other end of the development connection: the textual form of
`InetAddress.getHostAddress()` without port or brackets, an IPv4-mapped IPv6 address in its IPv4
form (an IPv6 address may carry a `%scope`). The host leaves it out when it does not know the
address. It lets the plugin admit the computer of a tunnel session at its Node.js relay as it
admits the address of a DAP session that passed pairing (the computer runs the DAP session in
the tunnel and connects to the relay itself); the host already authenticated the connection, so
the plugin needs no pairing for it. A loopback address (`127.0.0.0/8`, `::1`) means the
connection came over `adb forward` (or from the phone itself): the computer reaches the relay
the same way, through its own `adb forward` of the relay port, so the plugin does not record a
loopback address as a local network address and applies its usual loopback rule. The address
says where the connection came from; it is not a credential, and a plugin in token mode keeps
asking for the token at the relay.

### Broker info (`getBrokerInfo`)

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_BROKER_ID` | `debugBrokerId` | String: opaque broker id for logs |
| `KEY_BROKER_HOST_VERSION_CODE` | `debugBrokerHostVersionCode` | Long: host `versionCode` |
| `KEY_BROKER_HOST_VERSION_NAME` | `debugBrokerHostVersionName` | String: host `versionName` |
| `KEY_BROKER_METHODS` | `debugBrokerMethods` | String array: methods the broker serves |
| `KEY_BROKER_ENGINES` | `debugBrokerEngines` | String array: engines debuggable right now |
| `KEY_BROKER_FEATURES` | `debugBrokerFeatures` | String array: optional features of the host |
| `KEY_BROKER_EXCEPTION_FILTERS` | `debugBrokerExceptionFilters` | String array: exception filters |
| `KEY_BROKER_EVALUATE_CONTEXTS` | `debugBrokerEvaluateContexts` | String array: evaluate contexts |
| `KEY_BROKER_MAX_SESSIONS` | `debugBrokerMaxSessions` | Int: sessions accepted at once |
| `KEY_BROKER_MAX_CONCURRENT_CALLS` | `debugBrokerMaxConcurrentCalls` | Int: dispatches in flight per session |
| `KEY_BROKER_MAX_INLINE_JSON_BYTES` | `debugBrokerMaxInlineJsonBytes` | Int: largest inline JSON |
| `KEY_BROKER_MAX_PAYLOAD_BYTES` | `debugBrokerMaxPayloadBytes` | Int: largest descriptor payload |

The broker info also carries `contractVersion`. The plugin turns these values into its DAP
`initialize` capabilities, so a client never sees a capability the host cannot serve.

### Optional features

A feature is usable only when both `debugBrokerFeatures` and `debugAdapterFeatures` list it.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `FEATURE_CONDITIONAL_BREAKPOINTS` | `conditional_breakpoints` | `condition` on breakpoints |
| `FEATURE_HIT_CONDITIONAL_BREAKPOINTS` | `hit_conditional_breakpoints` | `hitCondition` on breakpoints |
| `FEATURE_LOG_POINTS` | `log_points` | `logMessage` on breakpoints |
| `FEATURE_BREAKPOINT_LOCATIONS` | `breakpoint_locations` | `breakpoints.locations` |
| `FEATURE_EXCEPTION_INFO` | `exception_info` | `exception.info` |
| `FEATURE_SET_VARIABLE` | `set_variable` | `variables.set` |
| `FEATURE_COMPLETIONS` | `completions` | `completions` |
| `FEATURE_LOADED_SOURCES` | `loaded_sources` | `sources.list` and `sourceLoaded` events |
| `FEATURE_JUST_MY_CODE` | `just_my_code` | `justMyCode` on launch and attach (roadmap D20) |
| `FEATURE_CHILD_SESSIONS` | `child_sessions` | `childSessions` and `childTargetStarted` (roadmap T22) |
| `FEATURE_UI_THREAD_PAUSE` | `ui_thread_pause` | Pausing the UI thread with automatic continue (roadmap D9) |
| `FEATURE_TYPESCRIPT_SOURCE_MAPS` | `typescript_source_maps` | Positions in TypeScript sources are mapped by the host |
| `FEATURE_NODE_LAUNCH` | `node_launch` | `target.launch` with engine `node` (roadmap T59) |
| `FEATURE_SOURCE_NAMES` | `source_names` | `sourceName` on source objects and in `source` arguments (Q104 B) |
| `FEATURE_NODE_CHILD_TARGETS` | `node_child_targets` | `nodeChildTargets` on a Node.js launch (Q99 B) |
| `FEATURE_TUNNEL_PEER_ADDRESS` | `tunnel_peer_address` | Tunnel `open` frames carry `tunnelPeerAddress` when the host knows it (Q137 A); announced by the host only, the plugin need not list it |
| `FEATURE_DATA_BREAKPOINTS` | `data_breakpoints` | Data breakpoints (3-Probe P10.2c); hosts before it do not announce it |

### Engines and protocols

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `ENGINE_RHINO` | `rhino` | Rhino scripts, driven through the broker |
| `ENGINE_NODE` | `node` | Node.js runtime plugin scripts, debugged over the Inspector relay |
| `LAUNCH_ENGINE_AUTO` | `auto` | `target.launch` only: pick the engine from the file and project settings |
| `PROTOCOL_DAP` | `dap` | The plugin speaks DAP and the broker drives the target |
| `PROTOCOL_CDP` | `cdp` | The client attaches to the Inspector through the relay |

### Dispatch envelope (`dispatch`, `onResponse`)

A request names one method and carries a JSON object of arguments; the response echoes
`requestId`. JSON larger than `MAX_INLINE_JSON_BYTES` travels through a pipe: the sender puts
the read side in the `*Fd` key and the exact length in `payloadBytes`, writes the JSON, and closes
the write side; the receiver reads exactly that many bytes and closes the read side. Payloads
above `MAX_PAYLOAD_BYTES` are refused with `payload_too_large`.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_REQUEST_ID` | `requestId` | Long: chosen by the plugin, echoed in the response |
| `KEY_REQUEST_SESSION_ID` | `requestSessionId` | Int: DAP session id chosen by the plugin |
| `KEY_REQUEST_METHOD` | `requestMethod` | String: method name |
| `KEY_REQUEST_ARGUMENTS_JSON` | `requestArgumentsJson` | String: arguments object; absent means `{}` |
| `KEY_REQUEST_ARGUMENTS_FD` | `requestArgumentsFd` | ParcelFileDescriptor: arguments above the inline ceiling |
| `KEY_REQUEST_CLIENT_NAME` | `requestClientName` | String: DAP client name, at most 256 bytes |
| `KEY_RESPONSE_OK` | `responseOk` | Boolean: success; failures carry `errorCode` and `errorMessage` |
| `KEY_RESPONSE_RESULT_JSON` | `responseResultJson` | String: result object; absent means `{}` |
| `KEY_RESPONSE_RESULT_FD` | `responseResultFd` | ParcelFileDescriptor: result above the inline ceiling |
| `KEY_PAYLOAD_BYTES` | `payloadBytes` | Long: byte length behind the `*Fd` key of the same Bundle |

`requestSessionId` is the identity of the controlling front end (roadmap T5). The first request
with a new id opens a session slot; beyond `debugBrokerMaxSessions` the broker answers
`too_many_sessions`. More than `debugBrokerMaxConcurrentCalls` unanswered requests of one
session are answered `too_many_calls`. `session.close` frees the slot.

### Debug event envelope (`IDebugHostEventSink.onEvent`)

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `KEY_DEBUG_EVENT_TYPE` | `debugEventType` | String: event type |
| `KEY_DEBUG_EVENT_TARGET_ID` | `debugEventTargetId` | String: target the event belongs to |
| `KEY_DEBUG_EVENT_SESSION_ID` | `debugEventSessionId` | Int: controlling session; absent while uncontrolled |
| `KEY_DEBUG_EVENT_SEQUENCE` | `debugEventSequence` | Long: strictly increasing per broker, from 1 |
| `KEY_DEBUG_EVENT_TIMESTAMP` | `debugEventTimestamp` | Long: wall-clock milliseconds |
| `KEY_DEBUG_EVENT_BODY_JSON` | `debugEventBodyJson` | String: event body object |
| `KEY_DEBUG_EVENT_DROPPED_COUNT` | `debugEventDroppedCount` | Int: output events dropped before this one; absent means 0 |

## Broker Methods

Identifier scopes: `targetId` and `threadId` are unique per broker (the broker maps the debug
core's per-target thread ids, roadmap T48); `frameId` and `variablesReference` are unique per
session and valid only until the thread continues (roadmap T11); `sourceReference` is unique per
session and valid while its target lives. Breakpoints and exception filters belong to the
session: they apply to every target the session controls, including child targets merged later.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `METHOD_TARGETS_LIST` | `targets.list` | Targets (running or held scripts) |
| `METHOD_TARGET_LAUNCH` | `target.launch` | Start a script for debugging |
| `METHOD_TARGET_ATTACH` | `target.attach` | Take control of a target, optionally waiting for it |
| `METHOD_TARGET_CONFIGURATION_DONE` | `target.configurationDone` | Release the session's held targets |
| `METHOD_TARGET_DETACH` | `target.detach` | Give up control |
| `METHOD_TARGET_TERMINATE` | `target.terminate` | Stop a target's execution |
| `METHOD_SESSION_CLOSE` | `session.close` | End the session id and free its slot |
| `METHOD_BREAKPOINTS_SET` | `breakpoints.set` | Replace the breakpoints of one source |
| `METHOD_BREAKPOINTS_LOCATIONS` | `breakpoints.locations` | Breakable positions in a line range |
| `METHOD_BREAKPOINTS_DATA_INFO` | `breakpoints.dataInfo` | With `data_breakpoints`: what a variable can be watched as |
| `METHOD_BREAKPOINTS_SET_DATA` | `breakpoints.setData` | With `data_breakpoints`: replace the data breakpoints |
| `METHOD_EXCEPTIONS_SET_FILTERS` | `exceptions.setFilters` | Replace exception filters |
| `METHOD_THREADS_LIST` | `threads.list` | Threads of the session's targets |
| `METHOD_THREAD_PAUSE` | `thread.pause` | Pause a thread |
| `METHOD_THREAD_CONTINUE` | `thread.continue` | Continue a stopped thread |
| `METHOD_THREAD_NEXT` | `thread.next` | Step over |
| `METHOD_THREAD_STEP_IN` | `thread.stepIn` | Step in |
| `METHOD_THREAD_STEP_OUT` | `thread.stepOut` | Step out |
| `METHOD_STACK_FRAMES` | `stack.frames` | One page of a stopped thread's call stack |
| `METHOD_STACK_SCOPES` | `stack.scopes` | Scopes of a frame |
| `METHOD_VARIABLES_LIST` | `variables.list` | One page of a variables container |
| `METHOD_VARIABLES_SET` | `variables.set` | Assign a variable |
| `METHOD_EVALUATE` | `evaluate` | Evaluate an expression in a stopped frame |
| `METHOD_COMPLETIONS` | `completions` | Completion items for console input |
| `METHOD_EXCEPTION_INFO` | `exception.info` | Details of the exception a thread stopped on |
| `METHOD_SOURCES_LIST` | `sources.list` | Loaded sources |
| `METHOD_SOURCES_CONTENT` | `sources.content` | Text of a source |

Arguments and results (JSON field names from `DebugAdapterFields`; `?` marks optional fields):

- `targets.list` `{}` -> `{targets: [target]}`. A target object is
  `{targetId, name, engine, state, holdReason?, parentTargetId?, controller?, startTime, program?}`.
- `target.launch` `{program? or content? or project?, name?, engine?, stopOnEntry?, justMyCode?,
  stopAllThreads?, uiThreadPauseTimeoutMs?, debugChildScripts?, childSessions?,
  nodeChildTargets?, inspectorWaitForFrontendTimeoutMs?}` -> `{target, protocol, node?, relayPort?}`. `program` is a
  device path, `content` a script text
  (then `name` names it), `project` a device project directory started from its entry; exactly one
  is required. `engine` defaults to `auto`. A Rhino target is created in state `held` with
  `holdReason` `launch` and starts executing at `target.configurationDone`; `protocol` is `dap`.
  For engine `node` see "Node.js Debug Launch". Errors: `launch_failed`, `engine_unavailable`,
  `invalid_arguments`.
- `target.attach` `{targetId? or targetName?, waitForTarget?, waitTimeoutMs?, justMyCode?,
  stopAllThreads?, uiThreadPauseTimeoutMs?, debugChildScripts?, childSessions?}` -> `{target}`.
  Without `targetId` and `targetName` the most recently started attachable target is chosen.
  With `waitForTarget` the broker waits for the next matching start, at most `waitTimeoutMs`
  (default and ceiling `MAX_TARGET_WAIT_MS`), then answers `wait_timeout`. A target held for
  "wait for debugger" (roadmap D7) stays held until `target.configurationDone`. Errors:
  `no_such_target`, `already_controlled` (another front end controls it, roadmap T5),
  `not_attachable` (for example a Node.js target, which is debugged over CDP), `wait_timeout`.
- `target.configurationDone` `{}` -> `{}`. Releases every target the session holds. With
  `stopOnEntry` the main thread stops before the first line with reason `entry`.
- `target.detach` `{targetId?, terminateDebuggee?}` -> `{}`. Without `targetId` every target of
  the session. Breakpoints are removed, stopped threads continue, held targets are released; the
  scripts keep running unless `terminateDebuggee` is true.
- `target.terminate` `{targetId?}` -> `{}`. Stops the execution; `targetExited` follows.
- `session.close` `{}` -> `{}`. Same as `target.detach` without `terminateDebuggee`, then forgets
  the session's breakpoints, filters and handles and frees its slot.
- `breakpoints.set` `{source, breakpoints: [{line, column?, condition?, hitCondition?,
  logMessage?}]}` -> `{breakpoints: [{id, verified, line, column?, endLine?, endColumn?, source,
  message?, reason?}]}`. Replaces every breakpoint of that source in the session, in request order.
  A position without code moves to the next breakable line (the answer shows the adjusted line);
  an unbound breakpoint has `verified` false with `reason` `pending` (source not loaded yet) or
  `failed` (no breakable position) and a `message`. `condition` is a JS expression evaluated in
  the frame with the evaluate timeout; when it throws or times out the thread stops with reason
  `condition_error`. `hitCondition` is `N` or `>= N` (from the N-th hit), `== N` (only the N-th),
  or `% N` (every N-th). `logMessage` makes a log point: `{expression}` parts are interpolated, the
  text is sent as an `output` event of category `console`, and the thread does not stop. Later
  binding changes arrive as `breakpointChanged` events.
- `breakpoints.locations` `{source, line, endLine?}` -> `{breakpoints: [{line, column?}]}`.
- `exceptions.setFilters` `{filters: [filter]}` -> `{}`. `all` stops on every throw, `uncaught`
  only on throws that no script code catches; an empty list stops on none.
- `threads.list` `{}` -> `{threads: [thread]}`. A thread object is
  `{threadId, name, javaName, role, state, targetId}` (roadmap T47, T48).
- `thread.pause` `{threadId}` -> `{}`; the thread stops at its next JS line with reason `pause`.
  A thread in `running_blocked` state (sleep, native call) stops when it returns to JS.
- `thread.continue` `{threadId}` -> `{allThreadsContinued}`. `thread.next`, `thread.stepIn`,
  `thread.stepOut` `{threadId}` -> `{}`; the step ends with a `stopped` event of reason `step`.
  With `justMyCode` steps never stop inside internal sources.
- `stack.frames` `{threadId, startFrame?, levels?}` -> `{stackFrames: [{id, name, source?, line,
  column, presentationHint?}], totalFrames}`. `levels` defaults to and is capped at
  `MAX_STACK_FRAMES_PAGE`. Frames in internal sources carry `presentationHint` `subtle`; with
  `justMyCode` they are omitted.
- `stack.scopes` `{frameId}` -> `{scopes: [{name, kind, variablesReference, namedVariables?,
  indexedVariables?, expensive}]}`.
- `variables.list` `{variablesReference, filter?, start?, count?}` -> `{variables: [{name, value,
  type?, variablesReference, namedVariables?, indexedVariables?, evaluateName?, valueTruncated?,
  readOnly?}]}`. `count` defaults to and is capped at `MAX_VARIABLES_PAGE`; values are cut at
  `MAX_VALUE_BYTES` and flagged `valueTruncated` (the full text is available through `evaluate`
  with context `clipboard`). JS objects list own properties and a prototype entry; Java objects
  list public fields and bean properties; arrays, lists and maps page by index (roadmap T11).
- `variables.set` `{variablesReference, name, value}` -> `{value, type?, variablesReference,
  valueTruncated?}`. `value` is a JS expression. Read-only entries answer `invalid_arguments`.
- `evaluate` `{expression, frameId?, context?, timeoutMs?}` -> `{result, type?,
  variablesReference, namedVariables?, indexedVariables?, valueTruncated?}`. Allowed only while the
  frame's thread is stopped (`not_stopped` otherwise, roadmap T11). `timeoutMs` defaults to and is
  capped at `MAX_EVALUATE_TIMEOUT_MS` (`evaluation_timeout`). Context `hover` refuses expressions
  that would call functions or getters (`evaluation_side_effect`); context `clipboard` returns the
  full value. A script error answers `evaluation_failed` with the message.
- `completions` `{text, column, line?, frameId?}` -> `{items: [{label, text?, type?, start?,
  length?}]}`, at most `MAX_COMPLETION_ITEMS`.
- `exception.info` `{threadId}` -> `{exceptionId, description?, breakMode, details: {message?,
  typeName?, fullTypeName?, stackTrace?, javaClassName?, innerException?: [details]}}`. The thread
  must be stopped with reason `exception`.
- `sources.list` `{}` -> `{sources: [source]}`. A source object is `{name, path?,
  sourceReference?, sourceName?, origin, internal, language}`; `internal` sources (origin
  `builtin`) are read-only and skipped by `justMyCode` (roadmap D20). `name` is the display name
  (the last segment); with feature `source_names` every source object also carries `sourceName`,
  the full source name the host uses (Q104 B): the device path of a file (equal to `path`), the
  `name` of a text launch, `$remote/<relative path>` of a script sent by the development
  connection. Two sources that share a display name differ in `sourceName`. A `source` argument
  is a source object or a source name string; the broker reads `sourceReference`, then
  `sourceName`, then `path`, then `name`, so a plugin can name a source without a path that it
  never received a `sourceReference` for. Without the feature a plugin matches by `name` only.
- `sources.content` `{sourceReference}` or `{source}` -> `{content, mimeType}`.
- `breakpoints.dataInfo` `{variablesReference, name}` -> `{dataId, description, accessTypes,
  reason?}` and `breakpoints.setData` `{breakpoints: [{dataId, accessType?, condition?,
  hitCondition?}]}` -> `{breakpoints: [{id, verified, reason?, message?}]}` are served only with
  feature `data_breakpoints` (see "Data Breakpoints"); other hosts answer `unsupported_method`.

## Broker Errors

A failed response has `responseOk` false, `errorCode` from this table and `errorMessage`.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `DEBUG_ERROR_ALREADY_CONTROLLED` | `already_controlled` | Another front end controls the target (roadmap T5) |
| `DEBUG_ERROR_NO_SUCH_TARGET` | `no_such_target` | Unknown or exited target |
| `DEBUG_ERROR_NO_SUCH_THREAD` | `no_such_thread` | Unknown or exited thread |
| `DEBUG_ERROR_NOT_STOPPED` | `not_stopped` | The request needs a stopped thread |
| `DEBUG_ERROR_DETACHED` | `detached` | The session no longer controls the target |
| `DEBUG_ERROR_NO_SUCH_FRAME` | `no_such_frame` | Unknown or expired `frameId` |
| `DEBUG_ERROR_NO_SUCH_REFERENCE` | `no_such_reference` | Unknown or expired `variablesReference` |
| `DEBUG_ERROR_NO_SUCH_SOURCE` | `no_such_source` | Unknown `sourceReference` or path |
| `DEBUG_ERROR_UNSUPPORTED_METHOD` | `unsupported_method` | Method not served (not announced, or its feature is missing) |
| `DEBUG_ERROR_INVALID_ARGUMENTS` | `invalid_arguments` | Missing or malformed argument |
| `DEBUG_ERROR_EVALUATION_FAILED` | `evaluation_failed` | The expression threw or did not compile |
| `DEBUG_ERROR_EVALUATION_TIMEOUT` | `evaluation_timeout` | The expression ran past its timeout |
| `DEBUG_ERROR_EVALUATION_SIDE_EFFECT` | `evaluation_side_effect` | Hover evaluation would call code |
| `DEBUG_ERROR_TOO_MANY_SESSIONS` | `too_many_sessions` | Session limit reached (roadmap T23) |
| `DEBUG_ERROR_TOO_MANY_CALLS` | `too_many_calls` | Per-session call limit reached |
| `DEBUG_ERROR_PAYLOAD_TOO_LARGE` | `payload_too_large` | Payload above `MAX_PAYLOAD_BYTES` |
| `DEBUG_ERROR_WAIT_TIMEOUT` | `wait_timeout` | No matching target started in time |
| `DEBUG_ERROR_LAUNCH_FAILED` | `launch_failed` | The script could not start (missing file, compile error) |
| `DEBUG_ERROR_ENGINE_UNAVAILABLE` | `engine_unavailable` | Engine missing or too old (for example no Node.js runtime plugin with debug launch) |
| `DEBUG_ERROR_NOT_ATTACHABLE` | `not_attachable` | The target cannot be driven through the broker |
| `DEBUG_ERROR_BROKER_DESTROYED` | `broker_destroyed` | `destroy` was called; every later request fails |

`internal` (`ERROR_INTERNAL`) is also a broker error code.

## Debug Events

Events are delivered in `debugEventSequence` order to the single subscribed sink. Each broker
queues at most `MAX_PENDING_EVENTS` events for a slow sink; on overflow it drops `output` events
first and reports the count in `debugEventDroppedCount` of the next delivered event. Other events
are never dropped.

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `DEBUG_EVENT_STOPPED` | `stopped` | `{threadId, reason, description?, text?, allThreadsStopped, hitBreakpointIds?, uiThread, uiThreadPauseRemainingMs?}`; for `data_breakpoint` see "Data Breakpoints" |
| `DEBUG_EVENT_CONTINUED` | `continued` | `{threadId, allThreadsContinued, reason}` |
| `DEBUG_EVENT_THREAD_STARTED` | `threadStarted` | `{thread}` |
| `DEBUG_EVENT_THREAD_EXITED` | `threadExited` | `{threadId}` |
| `DEBUG_EVENT_OUTPUT` | `output` | `{category, output, level?, source?, line?, column?}`, split at `MAX_OUTPUT_EVENT_BYTES` |
| `DEBUG_EVENT_BREAKPOINT_CHANGED` | `breakpointChanged` | `{reason, breakpoint}`, also when a data breakpoint stops watching |
| `DEBUG_EVENT_SOURCE_LOADED` | `sourceLoaded` | `{reason, source}` |
| `DEBUG_EVENT_TARGET_STARTED` | `targetStarted` | `{target}`, also for targets no session controls |
| `DEBUG_EVENT_TARGET_EXITED` | `targetExited` | `{exitCode?, error?}` |
| `DEBUG_EVENT_CHILD_TARGET_STARTED` | `childTargetStarted` | `{target}`: a child held for its own session (roadmap T22) |

With `stopAllThreads` (default, roadmap D8) one stop pauses every thread of the target at its
next JS line and `allThreadsStopped` is true; otherwise only the hitting thread stops. A stop on
the UI thread sets `uiThread` and `uiThreadPauseRemainingMs`; after `uiThreadPauseTimeoutMs`
(default `DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS`, 0 = never) the host continues it with reason
`ui_thread_timeout` (roadmap D9). A frontend that keeps the UI thread running (the AutoJs6
editor, Q111 B; not a contract argument) gets each stop of that thread with
`uiThreadPauseRemainingMs` 0 and `allThreadsStopped` false, followed at once by `continued` with
reason `ui_thread_kept_running` (Q143 B, T178), so `ui_thread_timeout` only reports that the time
of D9 ran out.

## JSON Fields

| DebugAdapterFields | Value | Meaning |
|---|---|---|
| `TARGETS` | `targets` | Array of target objects |
| `TARGET` | `target` | Target object |
| `TARGET_ID` | `targetId` | String: target id |
| `TARGET_NAME` | `targetName` | String: attach by script name |
| `NAME` | `name` | String: display name of a target, thread, frame, scope, variable or source |
| `ENGINE` | `engine` | String: engine |
| `PROTOCOL` | `protocol` | String: protocol of a launch result |
| `START_TIME` | `startTime` | Long: wall-clock milliseconds the target started |
| `STATE` | `state` | String: target or thread state |
| `HOLD_REASON` | `holdReason` | String: why a target is held |
| `PARENT_TARGET_ID` | `parentTargetId` | String: parent of a child target |
| `CONTROLLER` | `controller` | String: front end that controls the target |
| `PROGRAM` | `program` | String: device path of the script |
| `CONTENT` | `content` | String: script text, or source text in `sources.content` |
| `PROJECT` | `project` | String: device project directory |
| `STOP_ON_ENTRY` | `stopOnEntry` | Boolean, default false |
| `JUST_MY_CODE` | `justMyCode` | Boolean, default true (roadmap D20) |
| `STOP_ALL_THREADS` | `stopAllThreads` | Boolean, default true (roadmap D8) |
| `UI_THREAD_PAUSE_TIMEOUT_MS` | `uiThreadPauseTimeoutMs` | Long, default 60000; 0 = never (roadmap D9) |
| `DEBUG_CHILD_SCRIPTS` | `debugChildScripts` | Boolean, default true (roadmap D19) |
| `CHILD_SESSIONS` | `childSessions` | Boolean, default false (roadmap D19, T22) |
| `NODE_CHILD_TARGETS` | `nodeChildTargets` | Boolean, default false: engine `node` only, Rhino child scripts join this launch (Q99 B) |
| `WAIT_FOR_TARGET` | `waitForTarget` | Boolean, default false |
| `WAIT_TIMEOUT_MS` | `waitTimeoutMs` | Long: wait ceiling, at most 600000 |
| `TERMINATE_DEBUGGEE` | `terminateDebuggee` | Boolean, default false |
| `EXIT_CODE` | `exitCode` | Int: exit code of a target |
| `ERROR` | `error` | String: error that ended a target |
| `NODE` | `node` | Object: Node.js Inspector launch info |
| `EXECUTION_ID` | `executionId` | String: Node.js runtime execution id |
| `RELAY_PORT` | `relayPort` | Int: relay port the client connects to |
| `INSPECTOR_HOST` | `inspectorHost` | String: Inspector host on the device |
| `INSPECTOR_PORT` | `inspectorPort` | Int: actual Inspector port |
| `INSPECTOR_ENTRY_URL` | `inspectorEntryUrl` | String: entry script URL |
| `INSPECTOR_REMOTE_ROOT` | `inspectorRemoteRoot` | String: per-execution sandbox directory for path mapping |
| `INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS` | `inspectorWaitForFrontendTimeoutMs` | Long: how long the runtime waits for a front end; also an optional argument of `target.launch` with engine `node` (Q236) |
| `INSPECTOR_WAIT_TIMEOUT_ACTION` | `inspectorWaitTimeoutAction` | String: what the runtime does when the wait ends |
| `SOURCE` | `source` | Source object |
| `SOURCES` | `sources` | Array of source objects |
| `SOURCE_REFERENCE` | `sourceReference` | Int: handle for sources without a usable path |
| `PATH` | `path` | String: device path |
| `SOURCE_NAME` | `sourceName` | String: full source name, also without a device path (Q104 B) |
| `ORIGIN` | `origin` | String: source origin |
| `INTERNAL` | `internal` | Boolean: host built-in source |
| `LANGUAGE` | `language` | String: source language |
| `MIME_TYPE` | `mimeType` | String: MIME type of source content |
| `BREAKPOINTS` | `breakpoints` | Array of breakpoint objects |
| `BREAKPOINT` | `breakpoint` | Breakpoint object |
| `LINE` | `line` | Int: 1-based line |
| `COLUMN` | `column` | Int: 1-based column |
| `END_LINE` | `endLine` | Int: 1-based end line |
| `END_COLUMN` | `endColumn` | Int: 1-based end column |
| `CONDITION` | `condition` | String: breakpoint condition expression |
| `HIT_CONDITION` | `hitCondition` | String: hit count condition |
| `LOG_MESSAGE` | `logMessage` | String: log point template |
| `ID` | `id` | Int: breakpoint or frame id |
| `VERIFIED` | `verified` | Boolean: breakpoint bound to code |
| `MESSAGE` | `message` | String: explanation of a breakpoint state or an exception message |
| `REASON` | `reason` | String: stop, continue, change or breakpoint reason |
| `FILTERS` | `filters` | Array of exception filters |
| `DATA_ID` | `dataId` | String or null: what a data breakpoint watches (opaque, valid in its session) |
| `ACCESS_TYPE` | `accessType` | String: data access type of a data breakpoint |
| `ACCESS_TYPES` | `accessTypes` | Array: data access types a location can be watched for |
| `THREADS` | `threads` | Array of thread objects |
| `THREAD` | `thread` | Thread object |
| `THREAD_ID` | `threadId` | Int: thread id, unique per broker |
| `JAVA_NAME` | `javaName` | String: Java thread name |
| `ROLE` | `role` | String: thread role |
| `ALL_THREADS_STOPPED` | `allThreadsStopped` | Boolean |
| `ALL_THREADS_CONTINUED` | `allThreadsContinued` | Boolean |
| `HIT_BREAKPOINT_IDS` | `hitBreakpointIds` | Int array |
| `UI_THREAD` | `uiThread` | Boolean: the stopped thread is the UI thread |
| `UI_THREAD_PAUSE_REMAINING_MS` | `uiThreadPauseRemainingMs` | Long: time left before the automatic continue |
| `START_FRAME` | `startFrame` | Int: first frame of a page, default 0 |
| `LEVELS` | `levels` | Int: frames per page |
| `STACK_FRAMES` | `stackFrames` | Array of frame objects |
| `TOTAL_FRAMES` | `totalFrames` | Int: stack depth |
| `FRAME_ID` | `frameId` | Int: frame handle |
| `PRESENTATION_HINT` | `presentationHint` | String: frame hint |
| `SCOPES` | `scopes` | Array of scope objects |
| `KIND` | `kind` | String: scope kind |
| `VARIABLES_REFERENCE` | `variablesReference` | Int: container handle; 0 = no children |
| `NAMED_VARIABLES` | `namedVariables` | Int: named children count |
| `INDEXED_VARIABLES` | `indexedVariables` | Int: indexed children count |
| `EXPENSIVE` | `expensive` | Boolean: fetching the scope is slow |
| `FILTER` | `filter` | String: variables filter |
| `START` | `start` | Int: first index of a page, or completion start |
| `COUNT` | `count` | Int: page size |
| `VARIABLES` | `variables` | Array of variable objects |
| `VALUE` | `value` | String: rendered value or new value expression |
| `TYPE` | `type` | String: value type |
| `EVALUATE_NAME` | `evaluateName` | String: expression that yields this variable |
| `VALUE_TRUNCATED` | `valueTruncated` | Boolean: value cut at `MAX_VALUE_BYTES` |
| `READ_ONLY` | `readOnly` | Boolean: the variable cannot be set |
| `EXPRESSION` | `expression` | String: expression to evaluate |
| `CONTEXT` | `context` | String: evaluate context, default `repl` |
| `TIMEOUT_MS` | `timeoutMs` | Long: evaluation timeout |
| `RESULT` | `result` | String: rendered evaluation result |
| `TEXT` | `text` | String: completion input or insert text, or stop detail |
| `ITEMS` | `items` | Array of completion items |
| `LABEL` | `label` | String: completion label |
| `LENGTH` | `length` | Int: characters a completion replaces |
| `EXCEPTION_ID` | `exceptionId` | String: exception class or JS error name |
| `DESCRIPTION` | `description` | String: human-readable description |
| `BREAK_MODE` | `breakMode` | String: exception break mode |
| `DETAILS` | `details` | Object: exception details |
| `TYPE_NAME` | `typeName` | String: short exception type |
| `FULL_TYPE_NAME` | `fullTypeName` | String: qualified exception type |
| `STACK_TRACE` | `stackTrace` | String: JS stack trace |
| `JAVA_CLASS_NAME` | `javaClassName` | String: Java exception class behind a wrapped error |
| `INNER_EXCEPTION` | `innerException` | Array of nested details |
| `CATEGORY` | `category` | String: output category |
| `OUTPUT` | `output` | String: output text |
| `LEVEL` | `level` | String: console level |

## Value Vocabularies

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `TARGET_STATE_HELD` | `held` | Created, not executing yet |
| `TARGET_STATE_RUNNING` | `running` | Executing (threads may be stopped) |
| `TARGET_STATE_EXITED` | `exited` | Finished; kept until every session forgets it |
| `HOLD_REASON_LAUNCH` | `launch` | Held by `target.launch` until configuration is done |
| `HOLD_REASON_WAIT_FOR_DEBUGGER` | `wait_for_debugger` | Held by the "wait for debugger" run option (roadmap D7) |
| `HOLD_REASON_CHILD` | `child` | Child held for its own session; merged after `CHILD_HOLD_TIMEOUT_MS` |
| `CONTROLLER_EDITOR` | `editor` | The in-app editor debugger |
| `CONTROLLER_REMOTE` | `remote` | A DAP session of the plugin |
| `THREAD_ROLE_MAIN` | `main` | Engine thread (roadmap T47) |
| `THREAD_ROLE_UI` | `ui` | Host main thread |
| `THREAD_ROLE_WORKER` | `worker` | `threads.start` thread |
| `THREAD_ROLE_THREAD` | `thread` | Other Java thread running script code |
| `THREAD_STATE_RUNNING` | `running` | Executing JS (roadmap T48) |
| `THREAD_STATE_RUNNING_BLOCKED` | `running_blocked` | In sleep or a native call; pauses when it returns to JS |
| `THREAD_STATE_STOPPED` | `stopped` | Stopped by the debugger |
| `STOP_REASON_BREAKPOINT` | `breakpoint` | A breakpoint was hit |
| `STOP_REASON_STEP` | `step` | A step finished |
| `STOP_REASON_PAUSE` | `pause` | `thread.pause`, or another thread stopped with `stopAllThreads` |
| `STOP_REASON_ENTRY` | `entry` | `stopOnEntry` |
| `STOP_REASON_EXCEPTION` | `exception` | An exception filter matched |
| `STOP_REASON_DEBUGGER_STATEMENT` | `debugger_statement` | `debugger` statement or `debugging.breakpoint()` |
| `STOP_REASON_CONDITION_ERROR` | `condition_error` | A breakpoint condition threw or timed out |
| `STOP_REASON_DATA_BREAKPOINT` | `data_breakpoint` | A data breakpoint was hit (feature `data_breakpoints`) |
| `CONTINUE_REASON_REQUEST` | `request` | Continue, step, or detach |
| `CONTINUE_REASON_UI_THREAD_TIMEOUT` | `ui_thread_timeout` | Automatic continue of the UI thread (roadmap D9) |
| `CONTINUE_REASON_UI_THREAD_KEPT_RUNNING` | `ui_thread_kept_running` | A stop of the UI thread let go at once by a frontend that keeps it running (Q111 B, Q143 B) |
| `EXCEPTION_FILTER_ALL` | `all` | Stop on every throw |
| `EXCEPTION_FILTER_UNCAUGHT` | `uncaught` | Stop on throws no script code catches |
| `BREAK_MODE_ALWAYS` | `always` | Stopped through the `all` filter |
| `BREAK_MODE_UNHANDLED` | `unhandled` | Stopped through the `uncaught` filter |
| `EVALUATE_CONTEXT_WATCH` | `watch` | Watch expressions |
| `EVALUATE_CONTEXT_HOVER` | `hover` | Hover; must not call code |
| `EVALUATE_CONTEXT_REPL` | `repl` | Debug console |
| `EVALUATE_CONTEXT_CLIPBOARD` | `clipboard` | Like `repl`, value not cut at `MAX_VALUE_BYTES` |
| `VARIABLES_FILTER_INDEXED` | `indexed` | Only indexed children |
| `VARIABLES_FILTER_NAMED` | `named` | Only named children |
| `SCOPE_KIND_LOCALS` | `locals` | Function locals and arguments |
| `SCOPE_KIND_CLOSURE` | `closure` | Enclosing function scopes |
| `SCOPE_KIND_GLOBAL` | `global` | Script global scope (expensive) |
| `SOURCE_ORIGIN_FILE` | `file` | Device file |
| `SOURCE_ORIGIN_REMOTE` | `remote` | Content pushed by the front end |
| `SOURCE_ORIGIN_CACHE` | `cache` | Compiled or cached copy, for example transpiled TypeScript |
| `SOURCE_ORIGIN_EVAL` | `eval` | `eval`, `new Function`, or engine evaluation |
| `SOURCE_ORIGIN_BUILTIN` | `builtin` | Host built-in module, always `internal` |
| `LANGUAGE_JAVASCRIPT` | `javascript` | JavaScript source |
| `LANGUAGE_TYPESCRIPT` | `typescript` | TypeScript source |
| `FRAME_HINT_NORMAL` | `normal` | Regular frame |
| `FRAME_HINT_SUBTLE` | `subtle` | Frame in internal code, shown dimmed |
| `OUTPUT_CATEGORY_CONSOLE` | `console` | `console.*` and log points |
| `OUTPUT_CATEGORY_STDOUT` | `stdout` | Standard output of the target |
| `OUTPUT_CATEGORY_STDERR` | `stderr` | Standard error of the target |
| `OUTPUT_CATEGORY_IMPORTANT` | `important` | Messages the client should surface, for example the UI thread pause notice |
| `OUTPUT_LEVEL_VERBOSE` | `verbose` | `console.verbose` |
| `OUTPUT_LEVEL_DEBUG` | `debug` | `console.log` and `console.debug` |
| `OUTPUT_LEVEL_INFO` | `info` | `console.info` |
| `OUTPUT_LEVEL_WARN` | `warn` | `console.warn` |
| `OUTPUT_LEVEL_ERROR` | `error` | `console.error` |
| `CHANGE_REASON_NEW` | `new` | Object added |
| `CHANGE_REASON_CHANGED` | `changed` | Object changed |
| `CHANGE_REASON_REMOVED` | `removed` | Object removed |
| `BREAKPOINT_REASON_PENDING` | `pending` | Source not loaded yet |
| `BREAKPOINT_REASON_FAILED` | `failed` | No breakable position |
| `DATA_ACCESS_TYPE_READ` | `read` | Data read; not served (3-Probe Q34) |
| `DATA_ACCESS_TYPE_WRITE` | `write` | Data write, the only type hosts serve |
| `DATA_ACCESS_TYPE_READ_WRITE` | `readWrite` | Read or write; not served (3-Probe Q34) |
| `NODE_WAIT_ACTION_FAIL` | `fail` | Node.js execution fails when no front end arrives (default, Q50) |
| `NODE_WAIT_ACTION_CONTINUE` | `continue` | Node.js execution runs without a front end |

## State Machine

Listener (plugin):

```
stopped -> starting -> running -> stopping -> stopped
             |                       ^
             +-> failed -------------+ (next openServer or updateConfig)
```

- `openServer` starts in `starting`; `onStatus` reports every transition with a full snapshot.
- `updateConfig` that changes a port, the bind scope or the token mode goes
  `running -> stopping -> starting -> running` and records reason `config_changed`.
- `stop` reaches `stopped` and keeps the session; `close` stops if needed and releases the broker
  and the callback. A second `openServer` while a session is open fails with `already_open`.

Target (host):

```
held --configurationDone / merge--> running --exit / terminate--> exited
```

- `launch` holds end with `target.configurationDone`; `wait_for_debugger` holds end with the
  attached session's `target.configurationDone`; `child` holds end with the child session's
  `target.configurationDone` or after `CHILD_HOLD_TIMEOUT_MS`, when the child is merged into the
  parent session instead (roadmap T22).
- A target has at most one controller (roadmap T5). Controls end with `target.detach`,
  `session.close`, `destroy`, or the death of the plugin.

Thread (host): `running`, `running_blocked` and `stopped` as in the vocabulary above. Handles
(`frameId`, `variablesReference`) are created while a thread is stopped and expire when it
continues.

## Launch, Attach And Wait For Debugger

- Launch (roadmap D7): `target.launch` -> breakpoints and filters -> `target.configurationDone`.
  The target cannot run a line before its breakpoints are set.
- Attach: `targets.list` -> `target.attach` -> breakpoints and filters ->
  `target.configurationDone` (a no-op unless the target is held).
- Wait for debugger: the editor's "debug run" and the `debugging.waitForAttach()` API create a
  target held with `holdReason` `wait_for_debugger`; a client attaches with
  `waitForTarget = true` or by id.
- Child scripts (roadmap D19, T22): with `debugChildScripts` (default) the threads of
  `engines.execScript` children join the parent session as `<script> / <thread>`. With
  `childSessions` and a client that supports `startDebugging`, the host holds each child, emits
  `childTargetStarted`, and the plugin starts a DAP child session that attaches by `targetId`.
- Child scripts of a Node.js launch (Q99 B, feature `node_child_targets`): a launch with engine
  `node` and `nodeChildTargets` true makes the Rhino scripts that the Node.js script starts
  (`engines.execScript`, `engines.execScriptFile`) children of the Node.js target: their
  `parentTargetId` is `node:<n>`, and they follow the `debugChildScripts` and `childSessions`
  of that launch as above (joined threads, or held with `childTargetStarted` in the launching
  session and joined after `CHILD_HOLD_TIMEOUT_MS`). Their breakpoints and filters are those the
  session set; `targets.list` and the `targetStarted` / `childTargetStarted` bodies carry
  `parentTargetId` `node:<n>`. The host finds the parent through the runtime execution id of the
  launch, which the engines bridge of the Node.js runtime passes along, so a script cannot claim
  another parent. When the Node.js target leaves the session (it exits, `target.detach`,
  `session.close`), children still held start at once without a controller and later children
  are top-level targets. Children already joined keep running in the session when the Node.js
  target exits by itself, as with a Rhino parent; `target.detach` of the Node.js target detaches
  them as well. Without `nodeChildTargets`, and for Node.js scripts that were not launched for
  debugging, the children are top-level targets without a parent, as before.

## Node.js Debug Launch

`target.launch` with engine `node` (feature `node_launch`, roadmap T56, T59):

- The host starts the execution through the Node.js runtime plugin with the Inspector enabled.
  Following Q52 = A it does not pass `timeoutMs`; the runtime's own wait applies (default 30 s,
  ceiling 10 minutes, Q53; action `fail`, Q50). The launch may ask for another wait with
  `inspectorWaitForFrontendTimeoutMs` (Q236, host 6.8.1): absent or 0 is the default, a value above
  600000 counts as 600000, a negative one or one that is no whole number answers
  `invalid_arguments`. It is an optional argument without a feature flag: a host from before it
  ignores it, so the wait in the answer is the one that applies.
- The answer arrives after the runtime reports `inspector_waiting`: `{target, protocol: "cdp",
  relayPort, node: {executionId, inspectorHost, inspectorPort, inspectorEntryUrl,
  inspectorRemoteRoot, inspectorWaitForFrontendTimeoutMs, inspectorWaitTimeoutAction}}`.
  `relayPort` is the relay port of the plugin's current status. The plugin forwards the client to
  the relay; `inspectorRemoteRoot` is the per-execution sandbox directory used for path mapping.
- A runtime plugin without debug launch support answers `engine_unavailable`; the host never
  falls back to a normal run. Node.js targets are not driven through the broker:
  `target.attach` answers `not_attachable`, and `target.terminate` stops the execution.
- The launch is an execution of the script execution service (Q79 = B, T107): a file, a text or a
  Node project gets the source a normal run gets, and the launch is listed among the running
  scripts (task list, floating window). A stop there ends the target with `targetExited` (error
  `cancelled`), `target.terminate` takes it off the list, and a stop from either side while the
  Inspector waits for a frontend cancels the wait once, without a second runtime run.
- TypeScript entries (`.ts`, `.mts`, `.cts`, and Node projects with a TypeScript entry) are compiled
  by the host's TypeScript compilation, the path of a normal run (Q80 = B, T108). An entry that
  does not compile answers `launch_failed` with the compiler errors, one per line. A text whose
  `name` ends with `.ts`, `.mts` or `.cts` is written as a file of that name into a directory of
  its own in the host's cache and launched as that file (Q98 = B, T131): `.mts` / `.cts` compile,
  `.ts` is refused like a single `.ts` file, and the source map names the text by its `name`. The
  directory is removed when the launch ends.
- The host prologue of a debug launch (the project bootstrap: entry directive, `process.argv`,
  `process.env`, `process.chdir`) is one statement in front of the first line of the entry, on
  that same line, and a shebang line stays as an empty line (Q102 = B, Q101 = C, T130). Lines the
  Inspector reports are therefore the lines of the file on disk for every JavaScript entry (single
  file or project), and the pause on entry lands on line 0 in front of the entry's own code; a
  normal run keeps its bootstrap lines.
- The Node.js path does not translate CDP: the frontend maps positions by source maps. For a debug
  launch the host replaces the compiler's `//# sourceMappingURL=<module>.js.map` comment of every
  precompiled module with an inline `data:application/json;charset=utf-8;base64,` URL, so
  `Debugger.scriptParsed` carries the map as `sourceMapURL`. In the map, `sources` holds the path of
  the original `.ts` file relative to the generated script (resolved against the script URL),
  `sourcesContent` the original text when it fits. The prologue maps to the first position the
  compiler mapped, the first statement of the `.ts` file: the columns of the host prologue on line 0
  (the segments of the compiled line 0 move right by its width), host lines in front of the entry
  (a pre-execute script, which debug launches do not carry), and leading compiled lines that map
  nothing (the `"use strict"` where an ES module pauses), so the pause on entry shows on that first
  statement (T130). A project entry and an ES module pause in front of that statement (on the
  bootstrap, at the start of the module), so a plain `Debugger.stepOver` from there stops once
  more on the first statement itself; a CommonJS file pauses on its first statement (Q117).
  Generated lines keep their numbers. Modules that a project compiles on demand at runtime keep the compiler's comment and
  carry no inline map (T111); a map that would exceed the runtime's source limits is left out,
  first `sourcesContent`, then the map.

## Development Connection Tunnel

The AutoJs6 side of the tunnel and of the debug requests on the development connection
(roadmap P2.4, T18, T105, T106). The editor side of the same messages (VSCode extension, later
the JetBrains plugin) is written down in `AutoJs6-VSCode-Extension/protocol.md` (roadmap P5.5);
the two documents refer to each other, and this section is the reference for the host.

- Feature: a host that can reach 3-Probe Debugger adds `dap` to `features` in its protocol v2
  `hello`. Packaged apps never announce it; they answer `debug.info` with `supported: false`,
  `debug.start` with a `not_supported` error and every `dap` frame with a `close` frame carrying
  `not_supported`.
- Requests use the usual `request` / `response` messages. A failed request answers
  `{"ok": false, "error": "<code>: <message>"}`; the code is a `reason` below, `timeout`, or the
  `statusLastErrorCode` of the plugin.

| Request | Result |
|---|---|
| `debug.info` | `{supported, autoStart, available, reason?, pluginVersion?, pluginVersionCode?, state, dapPort?, relayPort?, lastErrorCode?, lastError?, tunnel}` |
| `debug.start` | Starts the debug service as the user's own start (it is remembered and turns the drawer switch on, like the switch itself) and answers the `debug.info` result once the listener runs; waits at most 15 s, then fails with `timeout` |

| Field | Meaning |
|---|---|
| `supported` | false in packaged apps; then `available` is false and `reason` is `not_supported` |
| `autoStart` | The setting "start the debug service on connection" (`key_debug_adapter_auto_start`, default on) |
| `available` | 3-Probe Debugger is installed, enabled, activated, authorized and compatible |
| `reason` | Why it is not available: `not_installed`, `application_disabled`, `activation_required`, `plugin_disabled`, `authorization_required`, `incompatible`, `unavailable` |
| `pluginVersion`, `pluginVersionCode` | The installed plugin version, when installed |
| `state` | `statusState` of the plugin (`stopped`, `starting`, `running`, `stopping`, `failed`) |
| `dapPort`, `relayPort` | The bound ports, only while `state` is `running` |
| `lastErrorCode`, `lastError` | `statusLastErrorCode` / `statusLastError` of the plugin |
| `tunnel` | This connection has an open tunnel |

Tunnel frames travel as `{"type": "dap", "data": {"kind": "open" | "message" | "close",
"clientName"?, "payload"?, "errorCode"?, "errorMessage"?}}`:

- `open` (editor -> host): starts the tunnel of this connection, that is one DAP session of the
  plugin. `clientName` is optional (default: the name from the connection's `hello`) and is cut
  to `MAX_CLIENT_NAME_BYTES` of UTF-8. The host adds the address of the connection's other end
  as `tunnelPeerAddress` to the `open` frame it hands to the plugin (Q137 A); the editor does not
  send it. In server mode (the computer connected to the phone) that is the computer's address;
  in client mode (the phone connected to the computer) it is the address the phone dialled; over
  `adb forward` it is a loopback address. A connection carries at most one tunnel: a second `open`
  closes the previous session in the plugin and starts a new one. A frame before the handshake
  is answered with `close` and `handshake_required`; an `open` while the listener does not run
  with `close` and `not_running` (start it with `debug.start` first, or rely on the automatic
  start below).
- `message` (both directions): `payload` is the text of one whole DAP message, the JSON body
  without the `Content-Length` header. Towards the plugin the host cuts it into `message` frames
  of at most 64 KiB of UTF-8 each, never inside a surrogate pair, with `tunnelMore` on every part
  but the last (Q103 = A: a Bundle carries strings as UTF-16, so a part at
  `MAX_TUNNEL_FRAME_BYTES` would not fit into one Binder transaction). The plugin's parts (also at
  most 64 KiB) are joined before the host writes the frame. A message above 16 MiB of UTF-8 in
  either direction ends the tunnel on both sides with `message_too_large`.
- `close` (both directions): the editor's `close` is not answered. A `close` from the host
  carries `errorCode` / `errorMessage` when the tunnel ended by an error; the plugin's own codes
  (for example `too_many_sessions`, since a tunnel counts towards `MAX_SESSIONS`, or `internal`)
  pass through unchanged. Each tunnel ends with at most one `close` towards the editor.

| Code | Meaning |
|---|---|
| `not_running` | The listener is not running (on `open`), or it left `running` while the tunnel was open |
| `not_open` | A `message` on a connection without a tunnel |
| `message_too_large` | A DAP message above 16 MiB of UTF-8 |
| `invalid_frame` | An unknown `kind`, or a `message` without `payload` |
| `not_supported` | The build has no remote debugging (packaged apps) |
| `handshake_required` | A `dap` frame before the connection completed its handshake |
| `internal` | A frame could not be handed to the plugin |

Lifetime and automatic start:

- A connection that drops closes its tunnel in the plugin. The listener leaving `running` closes
  every tunnel towards its connection with `not_running`; the plugin ends the DAP sessions on its
  side by itself.
- When a connection completes its handshake, the setting `key_debug_adapter_auto_start` is on,
  the plugin is available and the user has not stopped the service with the drawer switch, the
  host holds the listener for that connection (start reason `dev_connection`, roadmap T19). The
  hold ends with the connection; the last hold closes the listener with `host_shutdown`, which is
  not remembered as a user stop. Nothing is shown when the plugin is missing.
- `debug.start` is not tied to the connection: the service keeps running after it drops, until
  the user turns the drawer switch off.

## Data Breakpoints

A data breakpoint stops a thread after it writes a watched location (3-Probe P10.2a - P10.2c,
T226 - T229; evaluation in `docs/dev/debug-data-breakpoint-evaluation.md`). A host that serves them
announces feature `data_breakpoints` and lists both methods in `debugBrokerMethods`; without the
feature both methods answer `unsupported_method` and nothing below happens. The slot was part of
version 1 from the start, so `contractVersion` stays 1 and the AIDL is unchanged. Only Rhino
targets have data breakpoints; Node.js targets are debugged through the inspector.

What can be watched:

- An own data property of a JS object (`o.x`, a symbol key) and an element of a JS array (`a[1]`),
  from a `variables.list` entry of an object or array.
- Every JS variable from a scope: a local variable of the frame (also one kept in a register by
  the optimizer), a closure variable, a global variable, a top level or block `let`.
- Not watched: accessor properties (`accessor`), built-in properties such as `length` (`built_in`),
  `const` bindings and other read-only places (`read_only`), Java objects, proxies and prototype
  entries (`not_supported`), and names that do not exist (`not_found`).

`breakpoints.dataInfo` `{variablesReference, name}`, with a reference of the current stop and the
`name` of one of its entries, answers `{dataId, description, accessTypes}`: `dataId` is an opaque
string valid in the session, `description` names the location (for example `o.x`, `a[1]`, `g`),
`accessTypes` is `["write"]`. A location that cannot be watched answers `dataId` null,
`description` `Cannot watch <location>: <why>`, `accessTypes` `[]` and `reason` with one of the
codes above. The same location gives the same `dataId` again. A reference of an earlier stop
answers `no_such_reference`.

`breakpoints.setData` `{breakpoints: [{dataId, accessType?, condition?, hitCondition?}]}` replaces
every data breakpoint of the session and answers `{breakpoints: [{id, verified, reason?,
message?}]}` in request order; an empty list removes them. `accessType` defaults to `write`;
`read` and `readWrite` give `verified` false. An unknown `accessType` string answers
`invalid_arguments`. `id` shares the numbering of the session's line breakpoints and appears in
`hitBreakpointIds`. An entry that does not hold has `verified` false, `reason` `failed` and a
`message`:

| `message` | Meaning |
|---|---|
| `unknown_data_id` | The `dataId` is not one of this session, or its target is gone |
| `unsupported_access_type` | `accessType` is `read` or `readWrite` |
| the parser message | `condition` does not parse |
| `invalid_hit_condition` | `hitCondition` is not one of the forms of `breakpoints.set` |
| `limit` | More than 32 data breakpoints of the session in one target |
| `not_stopped` | A new array element watch needs a stopped thread; set it again while one is stopped |
| `gone` | The location stopped existing before the request (see below) |

Hitting:

- A write by a thread of the target is noted during the write; the thread stops at its next line
  event (or when its outermost frame ends), so the stop is on the statement after the write,
  never inside a built-in such as `Array.prototype.sort`. Several writes before that line count as
  hits one by one; the stop names the last one.
- `condition` is evaluated in the frame of the stop, with the read-only name `$newValue` holding
  the new value; an error stops with reason `condition_error`. `hitCondition` counts writes.
- Writes by other threads (Java threads, other scripts) do not stop: the session gets at most one
  `output` line per data breakpoint every 5 seconds saying so. Writes made by the debugger itself
  (`variables.set`, `evaluate`, conditions) never hit.
- The `stopped` event has reason `data_breakpoint`, `text` the watched location, `description`
  `Paused on data breakpoint: <location> was set to <value> at line <n>` (with ` of <file>` when the
  write was in another file and `(written <k> times)` for several writes) and `hitBreakpointIds`.
  When a line breakpoint holds on the same line its id is listed too. Writing a value equal to the
  old one still counts as a write; `Object.defineProperty` counts only when the value changes.

A data breakpoint stops watching when its location ends: the function of a local variable
returns, the property is deleted or turned into an accessor, an array is shortened past the
element, or the object is collected. The host then sends `breakpointChanged` `{reason: changed,
breakpoint: {id, verified: false, reason: failed, message: gone}}`. Detaching the session or
closing it removes every data breakpoint; data breakpoints never persist (`canPersist` is false
in DAP terms).

## Lifecycle And Death Handling

- The host binds the plugin service with `BIND_AUTO_CREATE` only while the listener should run
  (user switch, development connection `debug.start`, editor debug run), checks
  `DEFAULT_PACKAGE_NAME`, `requiresHostVersion` and `debugAdapterContractVersion`, then calls
  `openServer` with a fresh broker.
- The broker accepts calls only from the plugin's UID. The plugin never receives a host
  `Context`, and evaluation runs inside the target with the target's permissions.
- Plugin death (`binderDied` on the session): the host destroys the broker, detaches every
  session of it (stopped threads continue, held targets are released, launched scripts keep
  running), records `plugin_died`, and rebinds after 1 s, 3 s and 9 s while the listener should
  still run.
- Host death (`binderDied` on the broker): the plugin sets `statusHostAvailable` to false, ends its
  DAP sessions with an `important` output line and `terminated`, and keeps the listener up; the
  next `openServer` with a new broker sets it back to true.
- `destroy(reason)`: the broker detaches every session, answers outstanding and later requests
  with `broker_destroyed`, and drops its sink.
- A development connection that drops closes its tunnel in the plugin with a `close` frame
  (see "Development Connection Tunnel").
- Security (roadmap T24): the plugin compares tokens in constant time, handles no DAP request of
  an unpaired LAN client before the phone confirms, rate-limits failures, and neither side writes
  evaluation input, variable values or script sources to ordinary logs.

## Ceilings

| DebugAdapterContract | Value | Meaning |
|---|---|---|
| `MAX_INLINE_JSON_BYTES` | `524288` (512 KiB) | Largest inline JSON in either direction |
| `MAX_PAYLOAD_BYTES` | `8388608` (8 MiB) | Largest descriptor payload |
| `MAX_SESSIONS` | `4` | Sessions per broker (roadmap T23) |
| `MAX_CONCURRENT_CALLS_PER_SESSION` | `8` | Unanswered dispatches per session |
| `MAX_VARIABLES_PAGE` | `100` | Largest `variables.list` page (roadmap T11) |
| `MAX_VALUE_BYTES` | `4096` | Values are cut here and flagged `valueTruncated` (roadmap T11) |
| `MAX_STACK_FRAMES_PAGE` | `200` | Largest `stack.frames` page |
| `MAX_COMPLETION_ITEMS` | `200` | Largest completion list |
| `MAX_EVALUATE_TIMEOUT_MS` | `5000` | Ceiling and default of evaluation timeouts (roadmap T11) |
| `DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS` | `60000` | Default automatic continue of the UI thread (roadmap D9) |
| `MAX_TARGET_WAIT_MS` | `600000` | Ceiling and default of `waitTimeoutMs` |
| `CHILD_HOLD_TIMEOUT_MS` | `30000` | Child hold before merging into the parent (roadmap T22) |
| `MAX_OUTPUT_EVENT_BYTES` | `65536` | Output events are split here |
| `MAX_PENDING_EVENTS` | `1024` | Event queue per broker |
| `MAX_ERROR_MESSAGE_BYTES` | `4096` | `errorMessage` and `statusLastError` |
| `MAX_EVENT_TEXT_BYTES` | `2048` | `eventText` |
| `MAX_CLIENT_NAME_BYTES` | `256` | Client names |
| `MAX_HOST_LABEL_CHARS` | `64` | `serverConfigHostLabel` |
| `MAX_TUNNEL_FRAME_BYTES` | `524288` | Largest `tunnelPayload` part |
