package org.autojs.plugin.debug.adapter.api

/**
 * Field names of the JSON carried by the broker: request arguments ([DebugAdapterContract.KEY_REQUEST_ARGUMENTS_JSON]),
 * results ([DebugAdapterContract.KEY_RESPONSE_RESULT_JSON]) and event bodies ([DebugAdapterContract.KEY_DEBUG_EVENT_BODY_JSON]).
 *
 * Names follow the Debug Adapter Protocol where a DAP counterpart exists, so the plugin can forward
 * most objects unchanged. Which method and event uses which field is listed in the protocol
 * document `docs/dev/debug-adapter-protocol-v1.md`.
 *
 * Identifier scopes: `targetId` and `threadId` are unique per broker; `frameId` and
 * `variablesReference` are unique per session and valid only until the thread continues;
 * `sourceReference` is unique per session and valid while the target lives.
 */
object DebugAdapterFields {

    // ------------------------------------------------------------------ targets, launch and attach

    const val TARGETS = "targets"
    const val TARGET = "target"
    const val TARGET_ID = "targetId"
    const val TARGET_NAME = "targetName"
    const val NAME = "name"
    const val ENGINE = "engine"
    const val PROTOCOL = "protocol"
    const val START_TIME = "startTime"
    const val STATE = "state"
    const val HOLD_REASON = "holdReason"
    const val PARENT_TARGET_ID = "parentTargetId"
    const val CONTROLLER = "controller"
    const val PROGRAM = "program"
    const val CONTENT = "content"
    const val PROJECT = "project"
    const val STOP_ON_ENTRY = "stopOnEntry"
    const val JUST_MY_CODE = "justMyCode"
    const val STOP_ALL_THREADS = "stopAllThreads"
    const val UI_THREAD_PAUSE_TIMEOUT_MS = "uiThreadPauseTimeoutMs"
    const val DEBUG_CHILD_SCRIPTS = "debugChildScripts"
    const val CHILD_SESSIONS = "childSessions"

    /** Node.js launch only: Rhino child scripts of the Node.js script name it as parent (feature `node_child_targets`, Q99 B). */
    const val NODE_CHILD_TARGETS = "nodeChildTargets"
    const val WAIT_FOR_TARGET = "waitForTarget"
    const val WAIT_TIMEOUT_MS = "waitTimeoutMs"
    const val TERMINATE_DEBUGGEE = "terminateDebuggee"
    const val EXIT_CODE = "exitCode"
    const val ERROR = "error"

    // ------------------------------------------------------------------ Node.js debug launch (roadmap T56, T59)

    const val NODE = "node"
    const val EXECUTION_ID = "executionId"
    const val RELAY_PORT = "relayPort"
    const val INSPECTOR_HOST = "inspectorHost"
    const val INSPECTOR_PORT = "inspectorPort"
    const val INSPECTOR_ENTRY_URL = "inspectorEntryUrl"
    const val INSPECTOR_REMOTE_ROOT = "inspectorRemoteRoot"
    const val INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS = "inspectorWaitForFrontendTimeoutMs"
    const val INSPECTOR_WAIT_TIMEOUT_ACTION = "inspectorWaitTimeoutAction"

    // ------------------------------------------------------------------ sources and breakpoints

    const val SOURCE = "source"
    const val SOURCES = "sources"
    const val SOURCE_REFERENCE = "sourceReference"
    const val PATH = "path"

    /** Full normalized source name, also of sources without a path (feature `source_names`, Q104 B). */
    const val SOURCE_NAME = "sourceName"
    const val ORIGIN = "origin"
    const val INTERNAL = "internal"
    const val LANGUAGE = "language"
    const val MIME_TYPE = "mimeType"
    const val BREAKPOINTS = "breakpoints"
    const val BREAKPOINT = "breakpoint"
    const val LINE = "line"
    const val COLUMN = "column"
    const val END_LINE = "endLine"
    const val END_COLUMN = "endColumn"
    const val CONDITION = "condition"
    const val HIT_CONDITION = "hitCondition"
    const val LOG_MESSAGE = "logMessage"
    const val ID = "id"
    const val VERIFIED = "verified"
    const val MESSAGE = "message"
    const val REASON = "reason"
    const val FILTERS = "filters"

    /** Reserved slot: data breakpoints, only with [DebugAdapterContract.FEATURE_DATA_BREAKPOINTS]. */
    const val DATA_ID = "dataId"
    const val ACCESS_TYPE = "accessType"
    const val ACCESS_TYPES = "accessTypes"

    // ------------------------------------------------------------------ threads and stack

    const val THREADS = "threads"
    const val THREAD = "thread"
    const val THREAD_ID = "threadId"
    const val JAVA_NAME = "javaName"
    const val ROLE = "role"
    const val ALL_THREADS_STOPPED = "allThreadsStopped"
    const val ALL_THREADS_CONTINUED = "allThreadsContinued"
    const val HIT_BREAKPOINT_IDS = "hitBreakpointIds"
    const val UI_THREAD = "uiThread"
    const val UI_THREAD_PAUSE_REMAINING_MS = "uiThreadPauseRemainingMs"
    const val START_FRAME = "startFrame"
    const val LEVELS = "levels"
    const val STACK_FRAMES = "stackFrames"
    const val TOTAL_FRAMES = "totalFrames"
    const val FRAME_ID = "frameId"
    const val PRESENTATION_HINT = "presentationHint"

    // ------------------------------------------------------------------ scopes and variables

    const val SCOPES = "scopes"
    const val KIND = "kind"
    const val VARIABLES_REFERENCE = "variablesReference"
    const val NAMED_VARIABLES = "namedVariables"
    const val INDEXED_VARIABLES = "indexedVariables"
    const val EXPENSIVE = "expensive"
    const val FILTER = "filter"
    const val START = "start"
    const val COUNT = "count"
    const val VARIABLES = "variables"
    const val VALUE = "value"
    const val TYPE = "type"
    const val EVALUATE_NAME = "evaluateName"
    const val VALUE_TRUNCATED = "valueTruncated"
    const val READ_ONLY = "readOnly"

    // ------------------------------------------------------------------ evaluate and completions

    const val EXPRESSION = "expression"
    const val CONTEXT = "context"
    const val TIMEOUT_MS = "timeoutMs"
    const val RESULT = "result"
    const val TEXT = "text"
    const val ITEMS = "items"
    const val LABEL = "label"
    const val LENGTH = "length"

    // ------------------------------------------------------------------ exceptions

    const val EXCEPTION_ID = "exceptionId"
    const val DESCRIPTION = "description"
    const val BREAK_MODE = "breakMode"
    const val DETAILS = "details"
    const val TYPE_NAME = "typeName"
    const val FULL_TYPE_NAME = "fullTypeName"
    const val STACK_TRACE = "stackTrace"
    const val JAVA_CLASS_NAME = "javaClassName"
    const val INNER_EXCEPTION = "innerException"

    // ------------------------------------------------------------------ output

    const val CATEGORY = "category"
    const val OUTPUT = "output"
    const val LEVEL = "level"
}
