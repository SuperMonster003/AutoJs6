package org.autojs.plugin.debug.adapter.api

/**
 * Bundle keys, vocabularies, and hard ceilings of the debug adapter plugin contract (version 1).
 *
 * Conventions:
 * - Every Bundle is a snapshot owned by the receiver; senders never mutate a Bundle after handing
 *   it over, and receivers never hold a reference across transactions.
 * - Bundle keys are the `KEY_*` constants. The broker carries debugger data as JSON whose field
 *   names are [DebugAdapterFields] and whose enumerated values are the vocabularies below.
 * - All Binder methods may be invoked from binder threads; implementations must be thread-safe
 *   and must not block on the peer process.
 * - Unknown keys and unknown JSON fields are ignored; missing optional ones take the documented
 *   default. Version 1 defines every method and key of plugin releases 1.0.0 - 1.1.0 at once; the
 *   optional ones are gated by [KEY_BROKER_FEATURES] and later versions only append (roadmap T2).
 * - The protocol document `docs/dev/debug-adapter-protocol-v1.md` lists every constant of this
 *   object; a unit test keeps both in step.
 */
object DebugAdapterContract {

    // ------------------------------------------------------------------ versions

    /** Version of the control plane and of the broker ([IDebugHostBroker]); they move together. */
    const val CONTRACT_VERSION = 1
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = CONTRACT_VERSION

    @JvmStatic
    fun supportsContractVersion(version: Int): Boolean =
        version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    /** Int: contract version of the sender, present in config, status, and broker-info Bundles. */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    // ------------------------------------------------------------------ ports

    /** Default port of the DAP listener (roadmap D10). */
    const val DEFAULT_DAP_PORT = 8347

    /** Default port of the Node.js Inspector relay (roadmap P3.7). */
    const val DEFAULT_RELAY_PORT = 8348

    const val MIN_PORT = 1024
    const val MAX_PORT = 65535

    @JvmStatic
    fun isValidPort(port: Int): Boolean = port in MIN_PORT..MAX_PORT

    // ------------------------------------------------------------------ server config (openServer, updateConfig)

    /** Int in [MIN_PORT]..[MAX_PORT]; absent means the port saved in the plugin settings. */
    const val KEY_SERVER_CONFIG_DAP_PORT = "serverConfigDapPort"

    /** Int in [MIN_PORT]..[MAX_PORT], different from the DAP port; absent means the saved port. */
    const val KEY_SERVER_CONFIG_RELAY_PORT = "serverConfigRelayPort"

    /** String in [BIND_SCOPES]; absent means the saved scope ([BIND_SCOPE_LOOPBACK] on first use). */
    const val KEY_SERVER_CONFIG_BIND_SCOPE = "serverConfigBindScope"

    /** Boolean: require the pairing token on every DAP connection (roadmap D12); absent means the saved value. */
    const val KEY_SERVER_CONFIG_TOKEN_MODE = "serverConfigTokenMode"

    /** String: device label shown to clients, at most [MAX_HOST_LABEL_CHARS] characters; optional. */
    const val KEY_SERVER_CONFIG_HOST_LABEL = "serverConfigHostLabel"

    /** String in [START_REASONS]: why the host opens the server, for the plugin's status line; optional. */
    const val KEY_SERVER_CONFIG_START_REASON = "serverConfigStartReason"

    const val BIND_SCOPE_LOOPBACK = "loopback"
    const val BIND_SCOPE_LAN = "lan"

    @JvmField
    val BIND_SCOPES: Set<String> = setOf(BIND_SCOPE_LOOPBACK, BIND_SCOPE_LAN)

    /** The user switched the listener on in the drawer or the plugin page. */
    const val START_REASON_USER = "user"

    /** A development connection (VSCode, JetBrains) asked for debugging. */
    const val START_REASON_DEV_CONNECTION = "dev_connection"

    /** The editor started a debug run that needs the listener. */
    const val START_REASON_DEBUG_RUN = "debug_run"

    @JvmField
    val START_REASONS: Set<String> = setOf(START_REASON_USER, START_REASON_DEV_CONNECTION, START_REASON_DEBUG_RUN)

    // ------------------------------------------------------------------ status (getStatus, onStatus)

    /** String in [STATES]. */
    const val KEY_STATUS_STATE = "statusState"

    /** Int: bound DAP port while [STATE_RUNNING]; absent otherwise. */
    const val KEY_STATUS_DAP_PORT = "statusDapPort"

    /** Int: bound Node.js Inspector relay port while [STATE_RUNNING]; absent otherwise. */
    const val KEY_STATUS_RELAY_PORT = "statusRelayPort"

    /** String in [BIND_SCOPES]. */
    const val KEY_STATUS_BIND_SCOPE = "statusBindScope"

    /** Boolean: token mode in effect. */
    const val KEY_STATUS_TOKEN_MODE = "statusTokenMode"

    /** String array: `host:port` addresses a client can reach, loopback first. */
    const val KEY_STATUS_ENDPOINTS = "statusEndpoints"

    /** Int: clients that completed pairing. */
    const val KEY_STATUS_PAIRED_CLIENT_COUNT = "statusPairedClientCount"

    /** Int: DAP sessions currently open, at most [MAX_SESSIONS]. */
    const val KEY_STATUS_ACTIVE_SESSION_COUNT = "statusActiveSessionCount"

    /** Long: wall-clock milliseconds when the listener reached [STATE_RUNNING]; absent otherwise. */
    const val KEY_STATUS_STARTED_AT = "statusStartedAt"

    /** Boolean: false after the plugin saw the host process die; the listener stays up (roadmap T24). */
    const val KEY_STATUS_HOST_AVAILABLE = "statusHostAvailable"

    /** String in [ERRORS]: code of the last failure; absent when there was none. */
    const val KEY_STATUS_LAST_ERROR_CODE = "statusLastErrorCode"

    /** String: human-readable detail of the last failure, at most [MAX_ERROR_MESSAGE_BYTES]; optional. */
    const val KEY_STATUS_LAST_ERROR = "statusLastError"

    const val STATE_STOPPED = "stopped"
    const val STATE_STARTING = "starting"
    const val STATE_RUNNING = "running"
    const val STATE_STOPPING = "stopping"
    const val STATE_FAILED = "failed"

    @JvmField
    val STATES: Set<String> = setOf(STATE_STOPPED, STATE_STARTING, STATE_RUNNING, STATE_STOPPING, STATE_FAILED)

    @JvmStatic
    fun isKnownState(state: String?): Boolean = state in STATES

    /** True while the listener holds or is acquiring its ports. */
    @JvmStatic
    fun isActiveState(state: String?): Boolean = state == STATE_STARTING || state == STATE_RUNNING

    // ------------------------------------------------------------------ errors and reasons (control plane)

    /** String: error code, in [ERRORS] on the control plane and in [DEBUG_ERRORS] on the broker. */
    const val KEY_ERROR_CODE = "errorCode"

    /** String: detail for logs and the drawer, at most [MAX_ERROR_MESSAGE_BYTES]. */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    const val ERROR_UNSUPPORTED_CONTRACT = "unsupported_contract"
    const val ERROR_INVALID_CONFIG = "invalid_config"
    const val ERROR_PORT_IN_USE = "port_in_use"
    const val ERROR_BIND_FAILED = "bind_failed"
    const val ERROR_ALREADY_OPEN = "already_open"
    const val ERROR_INTERNAL = "internal"

    @JvmField
    val ERRORS: Set<String> = setOf(
        ERROR_UNSUPPORTED_CONTRACT,
        ERROR_INVALID_CONFIG,
        ERROR_PORT_IN_USE,
        ERROR_BIND_FAILED,
        ERROR_ALREADY_OPEN,
        ERROR_INTERNAL,
    )

    /** Reason codes carried by [KEY_ERROR_CODE] in the `stop` and `destroy` reason Bundles. */
    const val REASON_USER_REQUEST = "user_request"
    const val REASON_HOST_SHUTDOWN = "host_shutdown"
    const val REASON_HOST_DIED = "host_died"
    const val REASON_PLUGIN_DIED = "plugin_died"
    const val REASON_CONFIG_CHANGED = "config_changed"

    @JvmField
    val REASONS: Set<String> = setOf(
        REASON_USER_REQUEST,
        REASON_HOST_SHUTDOWN,
        REASON_HOST_DIED,
        REASON_PLUGIN_DIED,
        REASON_CONFIG_CHANGED,
    )

    // ------------------------------------------------------------------ adapter events (IDebugAdapterCallback.onEvent)

    /** String in [EVENTS]. */
    const val KEY_EVENT_TYPE = "eventType"

    /** String: short description, at most [MAX_EVENT_TEXT_BYTES]; optional. */
    const val KEY_EVENT_TEXT = "eventText"

    /** Long: wall-clock milliseconds. */
    const val KEY_EVENT_TIMESTAMP = "eventTimestamp"

    /** String: DAP client name (`clientName` of the initialize request), at most [MAX_CLIENT_NAME_BYTES]; optional. */
    const val KEY_EVENT_CLIENT_NAME = "eventClientName"

    /** String: target the event concerns ([DebugAdapterFields.TARGET_ID]); optional. */
    const val KEY_EVENT_TARGET_ID = "eventTargetId"

    /** A client asks to pair; the drawer shows the pairing code. */
    const val EVENT_PAIRING_REQUESTED = "pairing_requested"
    const val EVENT_CLIENT_PAIRED = "client_paired"
    const val EVENT_CLIENT_REVOKED = "client_revoked"
    const val EVENT_SESSION_STARTED = "session_started"
    const val EVENT_SESSION_ENDED = "session_ended"
    const val EVENT_WARNING = "warning"

    @JvmField
    val EVENTS: Set<String> = setOf(
        EVENT_PAIRING_REQUESTED,
        EVENT_CLIENT_PAIRED,
        EVENT_CLIENT_REVOKED,
        EVENT_SESSION_STARTED,
        EVENT_SESSION_ENDED,
        EVENT_WARNING,
    )

    // ------------------------------------------------------------------ tunnel frames (sendTunnelFrame, onTunnelFrame)

    /** Long: tunnel id chosen by the host, unique while the session lives. */
    const val KEY_TUNNEL_ID = "tunnelId"

    /** String in [TUNNEL_FRAME_KINDS]. */
    const val KEY_TUNNEL_FRAME_KIND = "tunnelFrameKind"

    /** String: one DAP message as JSON, or a part of it; at most [MAX_TUNNEL_FRAME_BYTES]. */
    const val KEY_TUNNEL_PAYLOAD = "tunnelPayload"

    /** Boolean: the DAP message continues in the next message frame of the same tunnel; default false. */
    const val KEY_TUNNEL_MORE = "tunnelMore"

    /** String: client name of the development connection, open frames only, at most [MAX_CLIENT_NAME_BYTES]. */
    const val KEY_TUNNEL_CLIENT_NAME = "tunnelClientName"

    /**
     * String: IP address of the other end of the development connection that opened the tunnel, open frames only, when the
     * host knows it (feature [FEATURE_TUNNEL_PEER_ADDRESS]; appended in version 1, Q137 A, T179). Textual form of
     * `InetAddress.getHostAddress()` without port or brackets, an IPv4-mapped IPv6 address in IPv4 form. A loopback address
     * means the connection came over `adb forward` (or from the phone itself), not from the local network.
     */
    const val KEY_TUNNEL_PEER_ADDRESS = "tunnelPeerAddress"

    /** Host -> plugin: a development connection opened a DAP tunnel; it is already authenticated by the host. */
    const val TUNNEL_FRAME_OPEN = "open"

    /** Either direction: DAP message bytes. */
    const val TUNNEL_FRAME_MESSAGE = "message"

    /** Either direction: the tunnel ends; may carry [KEY_ERROR_CODE] and [KEY_ERROR_MESSAGE]. */
    const val TUNNEL_FRAME_CLOSE = "close"

    @JvmField
    val TUNNEL_FRAME_KINDS: Set<String> = setOf(TUNNEL_FRAME_OPEN, TUNNEL_FRAME_MESSAGE, TUNNEL_FRAME_CLOSE)

    // ------------------------------------------------------------------ broker info (getBrokerInfo)

    /** String: opaque id of this broker instance, for logs. */
    const val KEY_BROKER_ID = "debugBrokerId"

    /** Long: host `versionCode`. */
    const val KEY_BROKER_HOST_VERSION_CODE = "debugBrokerHostVersionCode"

    /** String: host `versionName`. */
    const val KEY_BROKER_HOST_VERSION_NAME = "debugBrokerHostVersionName"

    /** String array: methods the broker serves, subset of [METHODS]. */
    const val KEY_BROKER_METHODS = "debugBrokerMethods"

    /** String array: engines the host can debug right now, subset of [ENGINES] ([ENGINE_NODE] needs the Node.js runtime plugin). */
    const val KEY_BROKER_ENGINES = "debugBrokerEngines"

    /** String array: optional features the host implements, subset of [FEATURES]. */
    const val KEY_BROKER_FEATURES = "debugBrokerFeatures"

    /** String array: exception filters, subset of [EXCEPTION_FILTERS]. */
    const val KEY_BROKER_EXCEPTION_FILTERS = "debugBrokerExceptionFilters"

    /** String array: evaluate contexts, subset of [EVALUATE_CONTEXTS]. */
    const val KEY_BROKER_EVALUATE_CONTEXTS = "debugBrokerEvaluateContexts"

    /** Int: sessions the broker accepts at once, at most [MAX_SESSIONS]. */
    const val KEY_BROKER_MAX_SESSIONS = "debugBrokerMaxSessions"

    /** Int: dispatches allowed in flight per session, at most [MAX_CONCURRENT_CALLS_PER_SESSION]. */
    const val KEY_BROKER_MAX_CONCURRENT_CALLS = "debugBrokerMaxConcurrentCalls"

    /** Int: largest inline JSON the host accepts or sends, at most [MAX_INLINE_JSON_BYTES]. */
    const val KEY_BROKER_MAX_INLINE_JSON_BYTES = "debugBrokerMaxInlineJsonBytes"

    /** Int: largest payload streamed through a file descriptor, at most [MAX_PAYLOAD_BYTES]. */
    const val KEY_BROKER_MAX_PAYLOAD_BYTES = "debugBrokerMaxPayloadBytes"

    // ------------------------------------------------------------------ optional features

    const val FEATURE_CONDITIONAL_BREAKPOINTS = "conditional_breakpoints"
    const val FEATURE_HIT_CONDITIONAL_BREAKPOINTS = "hit_conditional_breakpoints"
    const val FEATURE_LOG_POINTS = "log_points"
    const val FEATURE_BREAKPOINT_LOCATIONS = "breakpoint_locations"
    const val FEATURE_EXCEPTION_INFO = "exception_info"
    const val FEATURE_SET_VARIABLE = "set_variable"
    const val FEATURE_COMPLETIONS = "completions"
    const val FEATURE_LOADED_SOURCES = "loaded_sources"
    const val FEATURE_JUST_MY_CODE = "just_my_code"
    const val FEATURE_CHILD_SESSIONS = "child_sessions"
    const val FEATURE_UI_THREAD_PAUSE = "ui_thread_pause"
    const val FEATURE_TYPESCRIPT_SOURCE_MAPS = "typescript_source_maps"
    const val FEATURE_NODE_LAUNCH = "node_launch"

    /** Source objects carry `sourceName` and `source` arguments accept it (Q104 B). */
    const val FEATURE_SOURCE_NAMES = "source_names"

    /** Rhino child scripts of a Node.js launch with `nodeChildTargets` name the Node.js target as parent (Q99 B). */
    const val FEATURE_NODE_CHILD_TARGETS = "node_child_targets"

    /** Open frames of development connection tunnels carry [KEY_TUNNEL_PEER_ADDRESS] when the host knows it (Q137 A). */
    const val FEATURE_TUNNEL_PEER_ADDRESS = "tunnel_peer_address"

    /**
     * Data breakpoints (3-Probe P10.2c, T229): [METHOD_BREAKPOINTS_DATA_INFO], [METHOD_BREAKPOINTS_SET_DATA], stop reason
     * [STOP_REASON_DATA_BREAKPOINT]. An optional slot of version 1: hosts before 3-Probe P10.2c do not announce it.
     */
    const val FEATURE_DATA_BREAKPOINTS = "data_breakpoints"

    @JvmField
    val FEATURES: Set<String> = setOf(
        FEATURE_CONDITIONAL_BREAKPOINTS,
        FEATURE_HIT_CONDITIONAL_BREAKPOINTS,
        FEATURE_LOG_POINTS,
        FEATURE_BREAKPOINT_LOCATIONS,
        FEATURE_EXCEPTION_INFO,
        FEATURE_SET_VARIABLE,
        FEATURE_COMPLETIONS,
        FEATURE_LOADED_SOURCES,
        FEATURE_JUST_MY_CODE,
        FEATURE_CHILD_SESSIONS,
        FEATURE_UI_THREAD_PAUSE,
        FEATURE_TYPESCRIPT_SOURCE_MAPS,
        FEATURE_NODE_LAUNCH,
        FEATURE_SOURCE_NAMES,
        FEATURE_NODE_CHILD_TARGETS,
        FEATURE_TUNNEL_PEER_ADDRESS,
        FEATURE_DATA_BREAKPOINTS,
    )

    /** Features that a version 1 host may lack although it knows the contract (the data breakpoint slot, 3-Probe P10.2c). */
    @JvmField
    val RESERVED_FEATURES: Set<String> = setOf(FEATURE_DATA_BREAKPOINTS)

    // ------------------------------------------------------------------ engines and protocols

    const val ENGINE_RHINO = "rhino"
    const val ENGINE_NODE = "node"

    @JvmField
    val ENGINES: Set<String> = setOf(ENGINE_RHINO, ENGINE_NODE)

    /** target.launch only: pick the engine from the file type and the project settings. */
    const val LAUNCH_ENGINE_AUTO = "auto"

    @JvmField
    val LAUNCH_ENGINES: Set<String> = setOf(LAUNCH_ENGINE_AUTO, ENGINE_RHINO, ENGINE_NODE)

    /** The plugin speaks DAP to the client and the broker drives the target. */
    const val PROTOCOL_DAP = "dap"

    /** The client attaches to the Node.js Inspector through the relay (roadmap T59). */
    const val PROTOCOL_CDP = "cdp"

    @JvmField
    val PROTOCOLS: Set<String> = setOf(PROTOCOL_DAP, PROTOCOL_CDP)

    // ------------------------------------------------------------------ dispatch envelope (IDebugHostBroker.dispatch)

    /** Long: request id chosen by the plugin, echoed in the response. */
    const val KEY_REQUEST_ID = "requestId"

    /**
     * Int: DAP session id chosen by the plugin. The host uses it as the identity of the
     * controlling front end (roadmap T5), for [MAX_SESSIONS], and for the per-session call limit.
     */
    const val KEY_REQUEST_SESSION_ID = "requestSessionId"

    /** String in [METHODS]. */
    const val KEY_REQUEST_METHOD = "requestMethod"

    /** String: JSON object of arguments, at most [MAX_INLINE_JSON_BYTES]; absent means `{}`. */
    const val KEY_REQUEST_ARGUMENTS_JSON = "requestArgumentsJson"

    /** ParcelFileDescriptor: read side carrying the arguments JSON when it exceeds [MAX_INLINE_JSON_BYTES]. */
    const val KEY_REQUEST_ARGUMENTS_FD = "requestArgumentsFd"

    /** String: DAP client name for logs and the editor indicator, at most [MAX_CLIENT_NAME_BYTES]; optional. */
    const val KEY_REQUEST_CLIENT_NAME = "requestClientName"

    /** Boolean: true when the request succeeded; false responses carry [KEY_ERROR_CODE] in [DEBUG_ERRORS]. */
    const val KEY_RESPONSE_OK = "responseOk"

    /** String: JSON object of the result, at most [MAX_INLINE_JSON_BYTES]; absent means `{}`. */
    const val KEY_RESPONSE_RESULT_JSON = "responseResultJson"

    /** ParcelFileDescriptor: read side carrying the result JSON when it exceeds [MAX_INLINE_JSON_BYTES]. */
    const val KEY_RESPONSE_RESULT_FD = "responseResultFd"

    /** Long: byte length of the JSON behind a `*Fd` key of the same Bundle, at most [MAX_PAYLOAD_BYTES]. */
    const val KEY_PAYLOAD_BYTES = "payloadBytes"

    // ------------------------------------------------------------------ broker methods

    /** Targets (running scripts) the session may attach to. */
    const val METHOD_TARGETS_LIST = "targets.list"

    /** Starts a script held before its first line until [METHOD_TARGET_CONFIGURATION_DONE]; Node.js targets run at once. */
    const val METHOD_TARGET_LAUNCH = "target.launch"

    /** Takes control of a running or held target; with `waitForTarget` waits for the next matching start. */
    const val METHOD_TARGET_ATTACH = "target.attach"

    /** Releases the held targets of the session after breakpoints and filters are set. */
    const val METHOD_TARGET_CONFIGURATION_DONE = "target.configurationDone"

    /** Gives up control; stopped threads resume and the script keeps running unless `terminateDebuggee`. */
    const val METHOD_TARGET_DETACH = "target.detach"

    /** Stops the target's execution. */
    const val METHOD_TARGET_TERMINATE = "target.terminate"

    /** Ends the session id: detaches what it still controls and frees its slot. */
    const val METHOD_SESSION_CLOSE = "session.close"

    const val METHOD_BREAKPOINTS_SET = "breakpoints.set"
    const val METHOD_BREAKPOINTS_LOCATIONS = "breakpoints.locations"

    /**
     * What a variable can be watched as: `{variablesReference, name}` -> `{dataId, description, accessTypes}` (`dataId` null
     * with the reason in `description` and `reason`). Answered with [DEBUG_ERROR_UNSUPPORTED_METHOD] unless
     * [FEATURE_DATA_BREAKPOINTS].
     */
    const val METHOD_BREAKPOINTS_DATA_INFO = "breakpoints.dataInfo"

    /**
     * Replaces the data breakpoints of the session: `{breakpoints: [{dataId, accessType?, condition?, hitCondition?}]}` ->
     * `{breakpoints: [{id, verified, reason?, message?}]}`. Answered with [DEBUG_ERROR_UNSUPPORTED_METHOD] unless
     * [FEATURE_DATA_BREAKPOINTS].
     */
    const val METHOD_BREAKPOINTS_SET_DATA = "breakpoints.setData"

    const val METHOD_EXCEPTIONS_SET_FILTERS = "exceptions.setFilters"
    const val METHOD_THREADS_LIST = "threads.list"
    const val METHOD_THREAD_PAUSE = "thread.pause"
    const val METHOD_THREAD_CONTINUE = "thread.continue"
    const val METHOD_THREAD_NEXT = "thread.next"
    const val METHOD_THREAD_STEP_IN = "thread.stepIn"
    const val METHOD_THREAD_STEP_OUT = "thread.stepOut"
    const val METHOD_STACK_FRAMES = "stack.frames"
    const val METHOD_STACK_SCOPES = "stack.scopes"
    const val METHOD_VARIABLES_LIST = "variables.list"
    const val METHOD_VARIABLES_SET = "variables.set"
    const val METHOD_EVALUATE = "evaluate"
    const val METHOD_COMPLETIONS = "completions"
    const val METHOD_EXCEPTION_INFO = "exception.info"
    const val METHOD_SOURCES_LIST = "sources.list"
    const val METHOD_SOURCES_CONTENT = "sources.content"

    @JvmField
    val METHODS: Set<String> = setOf(
        METHOD_TARGETS_LIST,
        METHOD_TARGET_LAUNCH,
        METHOD_TARGET_ATTACH,
        METHOD_TARGET_CONFIGURATION_DONE,
        METHOD_TARGET_DETACH,
        METHOD_TARGET_TERMINATE,
        METHOD_SESSION_CLOSE,
        METHOD_BREAKPOINTS_SET,
        METHOD_BREAKPOINTS_LOCATIONS,
        METHOD_BREAKPOINTS_DATA_INFO,
        METHOD_BREAKPOINTS_SET_DATA,
        METHOD_EXCEPTIONS_SET_FILTERS,
        METHOD_THREADS_LIST,
        METHOD_THREAD_PAUSE,
        METHOD_THREAD_CONTINUE,
        METHOD_THREAD_NEXT,
        METHOD_THREAD_STEP_IN,
        METHOD_THREAD_STEP_OUT,
        METHOD_STACK_FRAMES,
        METHOD_STACK_SCOPES,
        METHOD_VARIABLES_LIST,
        METHOD_VARIABLES_SET,
        METHOD_EVALUATE,
        METHOD_COMPLETIONS,
        METHOD_EXCEPTION_INFO,
        METHOD_SOURCES_LIST,
        METHOD_SOURCES_CONTENT,
    )

    /** Methods served only with [FEATURE_DATA_BREAKPOINTS] (3-Probe P10.2c). */
    @JvmField
    val RESERVED_METHODS: Set<String> = setOf(METHOD_BREAKPOINTS_DATA_INFO, METHOD_BREAKPOINTS_SET_DATA)

    // ------------------------------------------------------------------ broker errors

    const val DEBUG_ERROR_ALREADY_CONTROLLED = "already_controlled"
    const val DEBUG_ERROR_NO_SUCH_TARGET = "no_such_target"
    const val DEBUG_ERROR_NO_SUCH_THREAD = "no_such_thread"
    const val DEBUG_ERROR_NOT_STOPPED = "not_stopped"
    const val DEBUG_ERROR_DETACHED = "detached"
    const val DEBUG_ERROR_NO_SUCH_FRAME = "no_such_frame"
    const val DEBUG_ERROR_NO_SUCH_REFERENCE = "no_such_reference"
    const val DEBUG_ERROR_NO_SUCH_SOURCE = "no_such_source"
    const val DEBUG_ERROR_UNSUPPORTED_METHOD = "unsupported_method"
    const val DEBUG_ERROR_INVALID_ARGUMENTS = "invalid_arguments"
    const val DEBUG_ERROR_EVALUATION_FAILED = "evaluation_failed"
    const val DEBUG_ERROR_EVALUATION_TIMEOUT = "evaluation_timeout"
    const val DEBUG_ERROR_EVALUATION_SIDE_EFFECT = "evaluation_side_effect"
    const val DEBUG_ERROR_TOO_MANY_SESSIONS = "too_many_sessions"
    const val DEBUG_ERROR_TOO_MANY_CALLS = "too_many_calls"
    const val DEBUG_ERROR_PAYLOAD_TOO_LARGE = "payload_too_large"
    const val DEBUG_ERROR_WAIT_TIMEOUT = "wait_timeout"
    const val DEBUG_ERROR_LAUNCH_FAILED = "launch_failed"
    const val DEBUG_ERROR_ENGINE_UNAVAILABLE = "engine_unavailable"
    const val DEBUG_ERROR_NOT_ATTACHABLE = "not_attachable"
    const val DEBUG_ERROR_BROKER_DESTROYED = "broker_destroyed"

    /** Error codes of a failed broker response; [ERROR_INTERNAL] is shared with the control plane. */
    @JvmField
    val DEBUG_ERRORS: Set<String> = setOf(
        DEBUG_ERROR_ALREADY_CONTROLLED,
        DEBUG_ERROR_NO_SUCH_TARGET,
        DEBUG_ERROR_NO_SUCH_THREAD,
        DEBUG_ERROR_NOT_STOPPED,
        DEBUG_ERROR_DETACHED,
        DEBUG_ERROR_NO_SUCH_FRAME,
        DEBUG_ERROR_NO_SUCH_REFERENCE,
        DEBUG_ERROR_NO_SUCH_SOURCE,
        DEBUG_ERROR_UNSUPPORTED_METHOD,
        DEBUG_ERROR_INVALID_ARGUMENTS,
        DEBUG_ERROR_EVALUATION_FAILED,
        DEBUG_ERROR_EVALUATION_TIMEOUT,
        DEBUG_ERROR_EVALUATION_SIDE_EFFECT,
        DEBUG_ERROR_TOO_MANY_SESSIONS,
        DEBUG_ERROR_TOO_MANY_CALLS,
        DEBUG_ERROR_PAYLOAD_TOO_LARGE,
        DEBUG_ERROR_WAIT_TIMEOUT,
        DEBUG_ERROR_LAUNCH_FAILED,
        DEBUG_ERROR_ENGINE_UNAVAILABLE,
        DEBUG_ERROR_NOT_ATTACHABLE,
        DEBUG_ERROR_BROKER_DESTROYED,
        ERROR_INTERNAL,
    )

    // ------------------------------------------------------------------ debug events (IDebugHostEventSink.onEvent)

    /** String in [DEBUG_EVENTS]. */
    const val KEY_DEBUG_EVENT_TYPE = "debugEventType"

    /** String: target the event belongs to. */
    const val KEY_DEBUG_EVENT_TARGET_ID = "debugEventTargetId"

    /** Int: session that controls the target; absent while no session controls it. */
    const val KEY_DEBUG_EVENT_SESSION_ID = "debugEventSessionId"

    /** Long: strictly increasing per broker, starting at 1. */
    const val KEY_DEBUG_EVENT_SEQUENCE = "debugEventSequence"

    /** Long: wall-clock milliseconds. */
    const val KEY_DEBUG_EVENT_TIMESTAMP = "debugEventTimestamp"

    /** String: JSON object of the event body, at most [MAX_INLINE_JSON_BYTES]. */
    const val KEY_DEBUG_EVENT_BODY_JSON = "debugEventBodyJson"

    /** Int: output events dropped before this one because the queue was full; absent means 0. */
    const val KEY_DEBUG_EVENT_DROPPED_COUNT = "debugEventDroppedCount"

    const val DEBUG_EVENT_STOPPED = "stopped"
    const val DEBUG_EVENT_CONTINUED = "continued"
    const val DEBUG_EVENT_THREAD_STARTED = "threadStarted"
    const val DEBUG_EVENT_THREAD_EXITED = "threadExited"
    const val DEBUG_EVENT_OUTPUT = "output"
    const val DEBUG_EVENT_BREAKPOINT_CHANGED = "breakpointChanged"
    const val DEBUG_EVENT_SOURCE_LOADED = "sourceLoaded"
    const val DEBUG_EVENT_TARGET_STARTED = "targetStarted"
    const val DEBUG_EVENT_TARGET_EXITED = "targetExited"
    const val DEBUG_EVENT_CHILD_TARGET_STARTED = "childTargetStarted"

    @JvmField
    val DEBUG_EVENTS: Set<String> = setOf(
        DEBUG_EVENT_STOPPED,
        DEBUG_EVENT_CONTINUED,
        DEBUG_EVENT_THREAD_STARTED,
        DEBUG_EVENT_THREAD_EXITED,
        DEBUG_EVENT_OUTPUT,
        DEBUG_EVENT_BREAKPOINT_CHANGED,
        DEBUG_EVENT_SOURCE_LOADED,
        DEBUG_EVENT_TARGET_STARTED,
        DEBUG_EVENT_TARGET_EXITED,
        DEBUG_EVENT_CHILD_TARGET_STARTED,
    )

    // ------------------------------------------------------------------ JSON value vocabularies

    /** Target is created but not executing yet; see [HOLD_REASONS]. */
    const val TARGET_STATE_HELD = "held"
    const val TARGET_STATE_RUNNING = "running"
    const val TARGET_STATE_EXITED = "exited"

    @JvmField
    val TARGET_STATES: Set<String> = setOf(TARGET_STATE_HELD, TARGET_STATE_RUNNING, TARGET_STATE_EXITED)

    /** Held by target.launch until configurationDone. */
    const val HOLD_REASON_LAUNCH = "launch"

    /** Held by the "wait for debugger" run option (roadmap D7) until a session attaches and finishes configuration. */
    const val HOLD_REASON_WAIT_FOR_DEBUGGER = "wait_for_debugger"

    /** Child script held for its own session (roadmap T22); merged into the parent after [CHILD_HOLD_TIMEOUT_MS]. */
    const val HOLD_REASON_CHILD = "child"

    @JvmField
    val HOLD_REASONS: Set<String> = setOf(HOLD_REASON_LAUNCH, HOLD_REASON_WAIT_FOR_DEBUGGER, HOLD_REASON_CHILD)

    /** Controlling front end of a target (roadmap T5). */
    const val CONTROLLER_EDITOR = "editor"
    const val CONTROLLER_REMOTE = "remote"

    @JvmField
    val CONTROLLERS: Set<String> = setOf(CONTROLLER_EDITOR, CONTROLLER_REMOTE)

    /** Thread roles (roadmap T47). */
    const val THREAD_ROLE_MAIN = "main"
    const val THREAD_ROLE_UI = "ui"
    const val THREAD_ROLE_WORKER = "worker"
    const val THREAD_ROLE_THREAD = "thread"

    @JvmField
    val THREAD_ROLES: Set<String> = setOf(THREAD_ROLE_MAIN, THREAD_ROLE_UI, THREAD_ROLE_WORKER, THREAD_ROLE_THREAD)

    /** Thread states (roadmap T48). */
    const val THREAD_STATE_RUNNING = "running"
    const val THREAD_STATE_RUNNING_BLOCKED = "running_blocked"
    const val THREAD_STATE_STOPPED = "stopped"

    @JvmField
    val THREAD_STATES: Set<String> = setOf(THREAD_STATE_RUNNING, THREAD_STATE_RUNNING_BLOCKED, THREAD_STATE_STOPPED)

    const val STOP_REASON_BREAKPOINT = "breakpoint"
    const val STOP_REASON_STEP = "step"
    const val STOP_REASON_PAUSE = "pause"
    const val STOP_REASON_ENTRY = "entry"
    const val STOP_REASON_EXCEPTION = "exception"
    const val STOP_REASON_DEBUGGER_STATEMENT = "debugger_statement"

    /** A breakpoint condition threw or did not finish within [MAX_EVALUATE_TIMEOUT_MS]; the thread stops there. */
    const val STOP_REASON_CONDITION_ERROR = "condition_error"

    /**
     * A watched location was written (only with [FEATURE_DATA_BREAKPOINTS]); the thread stops at its next line, `text` is the
     * watched location and `description` gives the new value and the line of the write.
     */
    const val STOP_REASON_DATA_BREAKPOINT = "data_breakpoint"

    @JvmField
    val STOP_REASONS: Set<String> = setOf(
        STOP_REASON_BREAKPOINT,
        STOP_REASON_STEP,
        STOP_REASON_PAUSE,
        STOP_REASON_ENTRY,
        STOP_REASON_EXCEPTION,
        STOP_REASON_DEBUGGER_STATEMENT,
        STOP_REASON_CONDITION_ERROR,
        STOP_REASON_DATA_BREAKPOINT,
    )

    /** Resumed by a continue or step request, or by detaching. */
    const val CONTINUE_REASON_REQUEST = "request"

    /** The UI thread was resumed automatically after `uiThreadPauseTimeoutMs` (roadmap D9). */
    const val CONTINUE_REASON_UI_THREAD_TIMEOUT = "ui_thread_timeout"

    /**
     * A stop of the UI thread was resumed at once because the controlling frontend keeps that thread running (the AutoJs6
     * editor, Q111 B); appended in version 1 (Q143 B, T178). A plugin that does not know it treats it like any other
     * continue.
     */
    const val CONTINUE_REASON_UI_THREAD_KEPT_RUNNING = "ui_thread_kept_running"

    @JvmField
    val CONTINUE_REASONS: Set<String> = setOf(CONTINUE_REASON_REQUEST, CONTINUE_REASON_UI_THREAD_TIMEOUT, CONTINUE_REASON_UI_THREAD_KEPT_RUNNING)

    const val EXCEPTION_FILTER_ALL = "all"
    const val EXCEPTION_FILTER_UNCAUGHT = "uncaught"

    @JvmField
    val EXCEPTION_FILTERS: Set<String> = setOf(EXCEPTION_FILTER_ALL, EXCEPTION_FILTER_UNCAUGHT)

    const val BREAK_MODE_ALWAYS = "always"
    const val BREAK_MODE_UNHANDLED = "unhandled"

    @JvmField
    val BREAK_MODES: Set<String> = setOf(BREAK_MODE_ALWAYS, BREAK_MODE_UNHANDLED)

    const val EVALUATE_CONTEXT_WATCH = "watch"
    const val EVALUATE_CONTEXT_HOVER = "hover"
    const val EVALUATE_CONTEXT_REPL = "repl"

    /** Like [EVALUATE_CONTEXT_REPL] but the value is not cut at [MAX_VALUE_BYTES] (still bounded by [MAX_PAYLOAD_BYTES]). */
    const val EVALUATE_CONTEXT_CLIPBOARD = "clipboard"

    @JvmField
    val EVALUATE_CONTEXTS: Set<String> = setOf(
        EVALUATE_CONTEXT_WATCH,
        EVALUATE_CONTEXT_HOVER,
        EVALUATE_CONTEXT_REPL,
        EVALUATE_CONTEXT_CLIPBOARD,
    )

    const val VARIABLES_FILTER_INDEXED = "indexed"
    const val VARIABLES_FILTER_NAMED = "named"

    @JvmField
    val VARIABLES_FILTERS: Set<String> = setOf(VARIABLES_FILTER_INDEXED, VARIABLES_FILTER_NAMED)

    const val SCOPE_KIND_LOCALS = "locals"
    const val SCOPE_KIND_CLOSURE = "closure"
    const val SCOPE_KIND_GLOBAL = "global"

    @JvmField
    val SCOPE_KINDS: Set<String> = setOf(SCOPE_KIND_LOCALS, SCOPE_KIND_CLOSURE, SCOPE_KIND_GLOBAL)

    /** A file on the device, reachable by path. */
    const val SOURCE_ORIGIN_FILE = "file"

    /** Content pushed by the front end (launch `content`, project sync). */
    const val SOURCE_ORIGIN_REMOTE = "remote"

    /** Compiled or cached copy of a file, for example a transpiled TypeScript output. */
    const val SOURCE_ORIGIN_CACHE = "cache"

    /** Code from `eval`, `new Function`, or engine evaluation. */
    const val SOURCE_ORIGIN_EVAL = "eval"

    /** Host built-in modules; flagged `internal` and skipped by justMyCode (roadmap D20). */
    const val SOURCE_ORIGIN_BUILTIN = "builtin"

    @JvmField
    val SOURCE_ORIGINS: Set<String> = setOf(
        SOURCE_ORIGIN_FILE,
        SOURCE_ORIGIN_REMOTE,
        SOURCE_ORIGIN_CACHE,
        SOURCE_ORIGIN_EVAL,
        SOURCE_ORIGIN_BUILTIN,
    )

    const val LANGUAGE_JAVASCRIPT = "javascript"
    const val LANGUAGE_TYPESCRIPT = "typescript"

    @JvmField
    val LANGUAGES: Set<String> = setOf(LANGUAGE_JAVASCRIPT, LANGUAGE_TYPESCRIPT)

    const val FRAME_HINT_NORMAL = "normal"

    /** Frame in internal code, shown dimmed while justMyCode is off. */
    const val FRAME_HINT_SUBTLE = "subtle"

    @JvmField
    val FRAME_HINTS: Set<String> = setOf(FRAME_HINT_NORMAL, FRAME_HINT_SUBTLE)

    const val OUTPUT_CATEGORY_CONSOLE = "console"
    const val OUTPUT_CATEGORY_STDOUT = "stdout"
    const val OUTPUT_CATEGORY_STDERR = "stderr"
    const val OUTPUT_CATEGORY_IMPORTANT = "important"

    @JvmField
    val OUTPUT_CATEGORIES: Set<String> = setOf(
        OUTPUT_CATEGORY_CONSOLE,
        OUTPUT_CATEGORY_STDOUT,
        OUTPUT_CATEGORY_STDERR,
        OUTPUT_CATEGORY_IMPORTANT,
    )

    const val OUTPUT_LEVEL_VERBOSE = "verbose"
    const val OUTPUT_LEVEL_DEBUG = "debug"
    const val OUTPUT_LEVEL_INFO = "info"
    const val OUTPUT_LEVEL_WARN = "warn"
    const val OUTPUT_LEVEL_ERROR = "error"

    @JvmField
    val OUTPUT_LEVELS: Set<String> = setOf(
        OUTPUT_LEVEL_VERBOSE,
        OUTPUT_LEVEL_DEBUG,
        OUTPUT_LEVEL_INFO,
        OUTPUT_LEVEL_WARN,
        OUTPUT_LEVEL_ERROR,
    )

    /** Reason of breakpointChanged and sourceLoaded events. */
    const val CHANGE_REASON_NEW = "new"
    const val CHANGE_REASON_CHANGED = "changed"
    const val CHANGE_REASON_REMOVED = "removed"

    @JvmField
    val CHANGE_REASONS: Set<String> = setOf(CHANGE_REASON_NEW, CHANGE_REASON_CHANGED, CHANGE_REASON_REMOVED)

    /** Why an unverified breakpoint is not bound yet. */
    const val BREAKPOINT_REASON_PENDING = "pending"
    const val BREAKPOINT_REASON_FAILED = "failed"

    @JvmField
    val BREAKPOINT_REASONS: Set<String> = setOf(BREAKPOINT_REASON_PENDING, BREAKPOINT_REASON_FAILED)

    /** Data breakpoint access types, only with [FEATURE_DATA_BREAKPOINTS]; hosts serve [DATA_ACCESS_TYPE_WRITE] only (3-Probe Q34). */
    const val DATA_ACCESS_TYPE_READ = "read"
    const val DATA_ACCESS_TYPE_WRITE = "write"
    const val DATA_ACCESS_TYPE_READ_WRITE = "readWrite"

    @JvmField
    val DATA_ACCESS_TYPES: Set<String> = setOf(DATA_ACCESS_TYPE_READ, DATA_ACCESS_TYPE_WRITE, DATA_ACCESS_TYPE_READ_WRITE)

    /** What the Node.js runtime does when no inspector front end arrives in time (`nodejs-api` T56, Q50). */
    const val NODE_WAIT_ACTION_FAIL = "fail"
    const val NODE_WAIT_ACTION_CONTINUE = "continue"

    @JvmField
    val NODE_WAIT_ACTIONS: Set<String> = setOf(NODE_WAIT_ACTION_FAIL, NODE_WAIT_ACTION_CONTINUE)

    // ------------------------------------------------------------------ ceilings

    /** Largest JSON string carried inline in a Binder Bundle in either direction. */
    const val MAX_INLINE_JSON_BYTES = 512 * 1024

    /** Largest JSON streamed through a `*Fd` key. */
    const val MAX_PAYLOAD_BYTES = 8 * 1024 * 1024

    /** Sessions a broker serves at once (roadmap T23). */
    const val MAX_SESSIONS = 4

    const val MAX_CONCURRENT_CALLS_PER_SESSION = 8

    /** Largest `count` of variables.list (roadmap T11). */
    const val MAX_VARIABLES_PAGE = 100

    /** Variable and evaluation values are cut at this size and flagged `valueTruncated` (roadmap T11). */
    const val MAX_VALUE_BYTES = 4096

    /** Largest `levels` of stack.frames. */
    const val MAX_STACK_FRAMES_PAGE = 200

    const val MAX_COMPLETION_ITEMS = 200

    /** Ceiling and default of `timeoutMs` for evaluate, completions, conditions, and log messages (roadmap T11). */
    const val MAX_EVALUATE_TIMEOUT_MS = 5000L

    /** Default `uiThreadPauseTimeoutMs` (roadmap D9); 0 disables the automatic continue. */
    const val DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS = 60_000L

    /** Ceiling of `waitTimeoutMs`; also the wait when `waitForTarget` is given without a timeout. */
    const val MAX_TARGET_WAIT_MS = 600_000L

    /** A child target held for its own session is merged into the parent after this delay (roadmap T22). */
    const val CHILD_HOLD_TIMEOUT_MS = 30_000L

    /** Output events are split at this size. */
    const val MAX_OUTPUT_EVENT_BYTES = 64 * 1024

    /** Events queued per broker before output events are dropped (counted by [KEY_DEBUG_EVENT_DROPPED_COUNT]). */
    const val MAX_PENDING_EVENTS = 1024

    const val MAX_ERROR_MESSAGE_BYTES = 4096
    const val MAX_EVENT_TEXT_BYTES = 2048
    const val MAX_CLIENT_NAME_BYTES = 256
    const val MAX_HOST_LABEL_CHARS = 64

    /** Largest [KEY_TUNNEL_PAYLOAD]; longer DAP messages continue with [KEY_TUNNEL_MORE]. */
    const val MAX_TUNNEL_FRAME_BYTES = MAX_INLINE_JSON_BYTES
}
