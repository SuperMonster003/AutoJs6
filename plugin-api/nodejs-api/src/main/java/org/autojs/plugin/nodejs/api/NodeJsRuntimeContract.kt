package org.autojs.plugin.nodejs.api

object NodeJsRuntimeContract {

    const val CONTRACT_VERSION = 2
    const val MIN_CONTRACT_VERSION = 2
    // Preserve the v2 handshake: published hosts require exact equality.
    const val MAX_CONTRACT_VERSION = 3
    const val POST_MESSAGE_CONTRACT_VERSION = 3
    const val START_SCRIPT_CONTRACT_VERSION = 3
    const val KEY_ACCEPTED = "accepted"
    const val KEY_MAX_CONTRACT_VERSION = "maxContractVersion"
    const val KEY_MESSAGE_KIND = "kind"
    // stdin: literal UTF-8 text; message: a JSON value encoded as a string.
    const val KEY_MESSAGE_DATA = "data"
    const val KEY_MESSAGE_EOF = "eof"
    const val MESSAGE_STDIN = "stdin"
    const val MESSAGE_HOST = "message"
    const val MAX_MESSAGE_BYTES = 64 * 1024
    const val HOST_CAPABILITY_BROKER_CONTRACT_VERSION = 1
    const val MODULE_SOURCE_PROVIDER_CONTRACT_VERSION = 3
    // Module-source transport versioning remains independent from the runtime
    // request contract so both published transport revisions stay readable.
    const val MODULE_SOURCE_PROVIDER_MIN_CONTRACT_VERSION = 1
    const val MODULE_SOURCE_PROVIDER_MAX_CONTRACT_VERSION = 3
    const val WORKSPACE_ARCHIVE_TRANSPORT_CONTRACT_VERSION = 2

    @JvmStatic
    fun supportsContractVersion(version: Int): Boolean =
        version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    @JvmStatic
    fun supportsModuleSourceProviderContractVersion(version: Int): Boolean =
        version in MODULE_SOURCE_PROVIDER_MIN_CONTRACT_VERSION..
            MODULE_SOURCE_PROVIDER_MAX_CONTRACT_VERSION

    const val KEY_CONTRACT_VERSION = "contractVersion"
    const val KEY_RUNTIME_SLOT = "runtimeSlot"
    const val KEY_NODE_VERSION = "nodeVersion"
    const val KEY_NATIVE_LIBRARY_NAME = "nativeLibraryName"
    const val KEY_BRIDGE_LIBRARY_NAME = "bridgeLibraryName"
    const val KEY_CAPABILITIES = "capabilities"
    const val KEY_ACTIVE_EXECUTION_ID = "activeExecutionId"
    const val KEY_ACTIVE_EXECUTION_FOR_MS = "activeExecutionForMs"
    const val KEY_ACTIVE_EXECUTION_CANCELLATION_REQUESTED = "activeExecutionCancellationRequested"

    const val KEY_EXECUTION_ID = "executionId"
    /** Additive worker index; -1 means the request has not been assigned a process. */
    const val KEY_SLOT_ID = "slotId"
    /** Actual configured pool capacity, independent of per-process maxConcurrentExecutions=1. */
    const val KEY_PROCESS_POOL_MAX_CONCURRENT_EXECUTIONS = "processPoolMaxConcurrentExecutions"
    /** Nonnegative for v2 hosts; Int.MAX_VALUE when queueUnlimited is true. */
    const val KEY_QUEUE_CAPACITY = "queueCapacity"
    const val KEY_QUEUE_UNLIMITED = "queueUnlimited"
    const val KEY_SOURCE = "source"
    const val KEY_SOURCE_NAME = "sourceName"
    const val KEY_WORKING_DIRECTORY = "workingDirectory"
    const val KEY_SANDBOX_ROOT = "sandboxRoot"
    const val KEY_TIMEOUT_MS = "timeoutMs"
    /** Exit the dedicated process after this much idle time; absent/nonpositive keeps it resident. */
    const val KEY_IDLE_EXIT_MS = "idleExitMs"
    /** Prewarm idle slots in the first N positions; absent retains the configured pool size. */
    const val KEY_PREWARM_SLOTS = "prewarmSlots"
    const val KEY_IDLE_FOR_MS = "idleForMs"
    const val KEY_EXECUTION_MODE = "executionMode"

    /**
     * Legacy no-op request metadata. Runtime selection is discovered from the
     * bound plugin service and cannot be overridden per execution.
     */
    @Deprecated("Ignored since runtime contract v2; select the installed runtime service instead")
    const val KEY_RUNTIME_ADAPTER = "runtimeAdapter"

    /**
     * Request-scoped, seekable archive transport for a sandbox that lives in
     * the host app's private storage. The host supplies an input snapshot and
     * an empty output file descriptor. The plugin executes in its own private
     * mirror and writes the final snapshot to the output descriptor. Contract
     * v2 adds an explicit-input manifest plus a final tombstone manifest so
     * only named input files can have deletions synchronized back.
     */
    const val KEY_WORKSPACE_ARCHIVE_TRANSPORT_VERSION = "workspaceArchiveTransportVersion"
    const val KEY_WORKSPACE_ARCHIVE_INPUT_FD = "workspaceArchiveInputFd"
    const val KEY_WORKSPACE_ARCHIVE_OUTPUT_FD = "workspaceArchiveOutputFd"
    const val KEY_WORKSPACE_RELATIVE_WORKING_DIRECTORY = "workspaceRelativeWorkingDirectory"
    const val KEY_WORKSPACE_ARCHIVE_MAX_FILES = "workspaceArchiveMaxFiles"
    const val KEY_WORKSPACE_ARCHIVE_MAX_BYTES = "workspaceArchiveMaxBytes"

    const val KEY_ENV_NAMES = "envNames"
    const val KEY_ENV_VALUES = "envValues"
    const val KEY_MODULE_SOURCE_NAMES = "moduleSourceNames"
    const val KEY_MODULE_SOURCES = "moduleSources"
    const val KEY_RUNTIME_MODULE_SOURCE_NAMES = "runtimeModuleSourceNames"
    const val KEY_RUNTIME_MODULE_SOURCES = "runtimeModuleSources"

    /**
     * Marks a request whose TypeScript graph was compiled from a closed host
     * snapshot. In this mode the runtime maps .ts/.mts/.cts specifiers only to
     * matching JavaScript records already present in moduleSources.
     */
    const val KEY_TYPESCRIPT_PRECOMPILED_SNAPSHOT = "typeScriptPrecompiledSnapshot"
    const val KEY_TYPESCRIPT_PRECOMPILED_SOURCE_NAMES = "typeScriptPrecompiledSourceNames"

    const val KEY_ESM_ENABLED = "esmEnabled"
    const val KEY_DYNAMIC_IMPORT_ENABLED = "dynamicImportEnabled"
    const val KEY_RAW_NODE_NETWORK_MODULES_ENABLED = "rawNodeNetworkModulesEnabled"
    /** Explicitly allows localhost-only Inspector for this execution in Debug or Release; absent means false. */
    const val KEY_INSPECTOR_ENABLED = "inspectorEnabled"

    /**
     * Debug launch (3-Probe P2.6): the Inspector port for this execution; 0 picks a free port. The plugin listens on
     * 127.0.0.1 only, and a debug launch implies [KEY_INSPECTOR_ENABLED]. Plugins without
     * [CAPABILITY_INSPECTOR_DEBUG_LAUNCH] ignore every debug-launch key, so hosts check that capability first.
     * zh-CN: 调试启动 (3-Probe P2.6) 时本次执行的 Inspector 端口, 0 表示自动选择空闲端口; 插件只监听 127.0.0.1,
     * 调试启动隐含 [KEY_INSPECTOR_ENABLED]. 不具备 [CAPABILITY_INSPECTOR_DEBUG_LAUNCH] 的旧插件忽略全部调试启动键,
     * 宿主须先核对该能力.
     */
    const val KEY_INSPECTOR_PORT = "inspectorPort"

    /**
     * Debug launch: a positive value opens the Inspector before the entry script and waits at most this many ms for a
     * frontend (capped at [MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS]); absent or nonpositive means no wait.
     * zh-CN: 调试启动: 正值表示在入口脚本之前打开 Inspector, 并最多等待前端这么多毫秒 (上限
     * [MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS]); 缺省或非正值表示不等待.
     */
    const val KEY_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS = "inspectorWaitForFrontendTimeoutMs"
    const val MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS = 600_000L

    /**
     * Debug launch: what happens when no frontend attaches in time. [INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL] (the default)
     * ends the execution with [ERROR_INSPECTOR_WAIT_TIMEOUT]; [INSPECTOR_WAIT_TIMEOUT_ACTION_CONTINUE] runs the script
     * without a frontend.
     * zh-CN: 调试启动: 前端未及时附加时的处理. [INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL] (缺省) 以
     * [ERROR_INSPECTOR_WAIT_TIMEOUT] 结束本次执行; [INSPECTOR_WAIT_TIMEOUT_ACTION_CONTINUE] 不带前端继续运行脚本.
     */
    const val KEY_INSPECTOR_WAIT_TIMEOUT_ACTION = "inspectorWaitTimeoutAction"
    const val INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL = "fail"
    const val INSPECTOR_WAIT_TIMEOUT_ACTION_CONTINUE = "continue"

    /**
     * Debug launch: pause on the first statement of the entry script once a frontend has attached (stopOnEntry).
     * zh-CN: 调试启动: 前端附加后在入口脚本的第一条语句处暂停 (stopOnEntry).
     */
    const val KEY_INSPECTOR_BREAK_ON_START = "inspectorBreakOnStart"
    const val ERROR_INSPECTOR_WAIT_TIMEOUT = "ERR_AUTOJS6_NODE_INSPECTOR_WAIT_TIMEOUT"
    const val KEY_WORKER_THREADS_ENABLED = "workerThreadsEnabled"
    const val KEY_CHILD_PROCESS_ENABLED = "childProcessEnabled"
    const val KEY_JAVA_INTEROP_ENABLED = "javaInteropEnabled"
    /** Broker info: the host Java interop allowlist as JSON (M20.2 batch 15). */
    const val KEY_JAVA_INTEROP_POLICY_JSON = "javaInteropPolicyJson"
    /**
     * Optional JS heap cap for this execution: the V8 old-generation limit in MB (absent or nonpositive keeps
     * the runtime default derived from device memory; the runtime bootstrap alone uses about 12 MB). A script that
     * exceeds it aborts its runtime slot with a V8 fatal error; the failure carries the exit record plus the
     * Node.js diagnostic report (`slotExit.crash`) and getRuntimeInfo exposes the newest report as `lastCrash`
     * (M12.5).
     */
    const val KEY_MAX_OLD_GENERATION_SIZE_MB = "maxOldGenerationSizeMb"

    const val KEY_SUCCEEDED = "succeeded"
    const val KEY_EXIT_CODE = "exitCode"
    const val KEY_RESULT_TEXT = "resultText"
    const val KEY_STDOUT = "stdout"
    const val KEY_STDERR = "stderr"
    const val KEY_ERROR_NAME = "errorName"
    const val KEY_ERROR_MESSAGE = "errorMessage"
    const val KEY_ERROR_STACK = "errorStack"
    const val KEY_ERROR_CODE = "errorCode"
    const val KEY_ELAPSED_MS = "elapsedMs"
    const val KEY_PROCESS_NAME = "processName"
    const val KEY_PID = "pid"
    const val KEY_TIMED_OUT = "timedOut"
    const val KEY_NATIVE_PAYLOAD = "nativePayload"
    const val KEY_HOST_CAPABILITY_BROKER = "hostCapabilityBroker"
    const val KEY_HOST_CAPABILITY_BROKER_ID = "hostCapabilityBrokerId"
    const val KEY_HOST_CAPABILITY_BROKER_VERSION = "hostCapabilityBrokerVersion"
    const val KEY_HOST_CAPABILITY_MODULES = "hostCapabilityModules"
    const val KEY_BRIDGE_ENGINE_INFO = "bridgeEngineInfo"
    const val KEY_BRIDGE_REQUEST_JSON = "bridgeRequestJson"
    const val KEY_BRIDGE_RESPONSE_JSON = "bridgeResponseJson"
    const val KEY_BRIDGE_RESPONSE_OK = "bridgeResponseOk"
    const val KEY_BRIDGE_BINARY_PFD = "bridgeBinaryPfd"
    const val KEY_BRIDGE_BINARY_BYTE_COUNT = "bridgeBinaryByteCount"
    const val KEY_BRIDGE_REQUEST_BINARY_PFD = "bridgeRequestBinaryPfd"
    const val KEY_BRIDGE_REQUEST_BINARY_BYTE_COUNT = "bridgeRequestBinaryByteCount"
    const val KEY_BRIDGE_REQUEST_BINARY_TRANSPORT = "bridgeRequestBinaryTransport"
    const val BRIDGE_REQUEST_BINARY_TRANSPORT_PFD = "pfd"

    /**
     * Broker info: the argument file channel (3-Paper PDF Q320 (c)), a JSON object `{ "version": 1, "maxBytes": <n>,
     * "operations": { "<module>.<method>": { "inlineMaxBytes": <n>, "maxBytes": <n> } } }`; absent on hosts without it.
     * A call of a listed operation whose UTF-8 JSON arguments exceed `inlineMaxBytes` may send them as the request
     * upload instead ([KEY_BRIDGE_REQUEST_BINARY_PFD] with [KEY_BRIDGE_REQUEST_BINARY_BYTE_COUNT]): the request JSON then
     * has `"args": []` and `"argsUpload": true` ([BRIDGE_REQUEST_ARGS_UPLOAD_FIELD]), and the descriptor holds the UTF-8
     * JSON argument array, at most `maxBytes` of the operation. The host reads it before any other check, so the call
     * is checked and dispatched like the inline one.
     * zh-CN: broker info: 参数文件通道 (3-Paper PDF Q320 (c)), JSON 对象 `{ "version": 1, "maxBytes": <n>, "operations":
     * { "<模块>.<方法>": { "inlineMaxBytes": <n>, "maxBytes": <n> } } }`; 宿主没有该通道时不给. 所列操作的调用在 UTF-8 JSON 参数超过
     * `inlineMaxBytes` 时可以改由请求上传送达 ([KEY_BRIDGE_REQUEST_BINARY_PFD] 与 [KEY_BRIDGE_REQUEST_BINARY_BYTE_COUNT]): 此时请求 JSON
     * 为 `"args": []` 且 `"argsUpload": true` ([BRIDGE_REQUEST_ARGS_UPLOAD_FIELD]), 描述符里是 UTF-8 JSON 参数数组, 至多为该操作的
     * `maxBytes`. 宿主在其他检查之前读出参数, 因此调用与内联时一样检查和分发.
     */
    const val KEY_BRIDGE_ARGS_UPLOAD_JSON = "bridgeArgsUploadJson"
    const val BRIDGE_ARGS_UPLOAD_VERSION = 1
    const val BRIDGE_REQUEST_ARGS_UPLOAD_FIELD = "argsUpload"

    const val KEY_BRIDGE_ERROR_MESSAGE = "bridgeErrorMessage"

    const val KEY_MODULE_SOURCE_PROVIDER = "moduleSourceProvider"
    const val KEY_MODULE_SOURCE_PROVIDER_VERSION = "moduleSourceProviderVersion"
    const val KEY_MODULE_SOURCE_PROVIDER_OPERATION = "moduleSourceProviderOperation"
    const val KEY_MODULE_SOURCE_PROVIDER_DEADLINE_ELAPSED_REALTIME_MS =
        "moduleSourceProviderDeadlineElapsedRealtimeMs"
    const val KEY_MODULE_SOURCE_PROVIDER_ID = "moduleSourceProviderId"
    const val KEY_MODULE_SOURCE_PROVIDER_PATH = "moduleSourceProviderPath"
    const val KEY_MODULE_SOURCE_PROVIDER_REQUEST_ID = "moduleSourceProviderRequestId"
    const val KEY_MODULE_SOURCE_PROVIDER_STATUS = "moduleSourceProviderStatus"
    const val KEY_MODULE_SOURCE_PROVIDER_RESOLVED_PATH = "moduleSourceProviderResolvedPath"
    const val KEY_MODULE_SOURCE_PROVIDER_SOURCE_FD = "moduleSourceProviderSourceFd"
    const val KEY_MODULE_SOURCE_PROVIDER_SOURCE_BYTES = "moduleSourceProviderSourceBytes"
    const val KEY_MODULE_SOURCE_PROVIDER_INPUT_FD = "moduleSourceProviderInputFd"
    const val KEY_MODULE_SOURCE_PROVIDER_INPUT_BYTES = "moduleSourceProviderInputBytes"
    const val KEY_MODULE_SOURCE_PROVIDER_INPUT_SHA256 = "moduleSourceProviderInputSha256"
    const val KEY_MODULE_SOURCE_PROVIDER_ELAPSED_MS = "moduleSourceProviderElapsedMs"
    const val KEY_MODULE_SOURCE_PROVIDER_ROOT = "moduleSourceProviderRoot"
    const val KEY_MODULE_SOURCE_PROVIDER_DENIAL_REASON = "moduleSourceProviderDenialReason"
    const val KEY_MODULE_SOURCE_PROVIDER_SOURCE_MAX_BYTES = "moduleSourceProviderSourceMaxBytes"
    const val KEY_MODULE_SOURCE_PROVIDER_TOTAL_MAX_BYTES = "moduleSourceProviderTotalMaxBytes"
    const val KEY_MODULE_SOURCE_PROVIDER_MAX_COUNT = "moduleSourceProviderMaxCount"
    const val KEY_MODULE_SOURCE_PROVIDER_REQUEST_MAX_COUNT = "moduleSourceProviderRequestMaxCount"

    const val MODULE_SOURCE_PROVIDER_STATUS_DECRYPTED = "decrypted"
    const val MODULE_SOURCE_PROVIDER_STATUS_PLAINTEXT = "plaintext"
    const val MODULE_SOURCE_PROVIDER_STATUS_COMPILED_TYPESCRIPT = "compiled_typescript"
    const val MODULE_SOURCE_PROVIDER_STATUS_NOT_ENCRYPTED = "not_encrypted"
    const val MODULE_SOURCE_PROVIDER_STATUS_NOT_FOUND = "not_found"
    const val MODULE_SOURCE_PROVIDER_STATUS_DENIED = "denied"
    const val MODULE_SOURCE_PROVIDER_STATUS_CANCELLED = "cancelled"
    const val MODULE_SOURCE_PROVIDER_STATUS_TIMED_OUT = "timed_out"
    const val MODULE_SOURCE_PROVIDER_STATUS_FAILED = "failed"

    const val MODULE_SOURCE_PROVIDER_OPERATION_RESOLVE_EXISTING = "resolve_existing"
    const val MODULE_SOURCE_PROVIDER_OPERATION_MATERIALIZE_MISSING_PLAINTEXT =
        "materialize_missing_plaintext"
    const val MODULE_SOURCE_PROVIDER_OPERATION_COMPILE_MISSING_TYPESCRIPT =
        "compile_missing_typescript"

    const val ERROR_MODULE_SOURCE_PROVIDER_INVALID_REQUEST =
        "ERR_AUTOJS6_MODULE_SOURCE_PROVIDER_INVALID_REQUEST"
    const val ERROR_MODULE_SOURCE_PROVIDER_NOT_FOUND = "ERR_AUTOJS6_MODULE_NOT_FOUND"
    const val ERROR_MODULE_SOURCE_PROVIDER_DENIED = "ERR_AUTOJS6_MODULE_SOURCE_PROVIDER_DENIED"
    const val ERROR_MODULE_SOURCE_PROVIDER_CANCELLED = "ERR_AUTOJS6_MODULE_SOURCE_PROVIDER_CANCELLED"
    const val ERROR_MODULE_SOURCE_PROVIDER_TIMED_OUT = "ERR_AUTOJS6_MODULE_SOURCE_PROVIDER_TIMEOUT"
    const val ERROR_MODULE_SOURCE_PROVIDER_BUDGET_EXCEEDED =
        "ERR_AUTOJS6_MODULE_SOURCE_BUDGET_EXCEEDED"
    const val ERROR_MODULE_SOURCE_PROVIDER_FAILED = "ERR_AUTOJS6_MODULE_SOURCE_PROVIDER_FAILED"
    const val ERROR_TYPESCRIPT_COMPILER_REQUIRED = "ERR_AUTOJS6_TYPESCRIPT_COMPILER_REQUIRED"
    const val ERROR_TYPESCRIPT_SNAPSHOT_MODULE_NOT_FOUND =
        "ERR_AUTOJS6_TYPESCRIPT_SNAPSHOT_MODULE_NOT_FOUND"
    const val ERROR_TYPESCRIPT_SNAPSHOT_MODULE_AMBIGUOUS =
        "ERR_AUTOJS6_TYPESCRIPT_SNAPSHOT_MODULE_AMBIGUOUS"
    const val ERROR_TYPESCRIPT_COMPILATION_FAILED =
        "ERR_AUTOJS6_TYPESCRIPT_COMPILATION_FAILED"

    const val RUNTIME_MODULE_SOURCE_PROVIDER_NAME = "autojs6:module-source-provider"

    const val KEY_EVENT_TYPE = "eventType"
    const val KEY_EVENT_LEVEL = "level"
    const val KEY_EVENT_TEXT = "text"
    /** Complete runScript result, present on startScript's terminal event after workspace cleanup. */
    const val KEY_EVENT_RESULT = "result"

    const val EVENT_STARTED = "started"
    const val EVENT_STDOUT = "stdout"
    const val EVENT_STDERR = "stderr"
    // text is "true" while stdin can accept another chunk, otherwise "false".
    const val EVENT_STDIN_STATE = "stdin_state"
    const val EVENT_FINISHED = "finished"

    /**
     * Debug launch: sent once, after the Inspector listens and before the entry script runs. The event carries
     * [KEY_INSPECTOR_HOST], the actual [KEY_INSPECTOR_PORT], [KEY_INSPECTOR_ENTRY_URL] (the entry script URL a frontend
     * sees), [KEY_INSPECTOR_REMOTE_ROOT] (this execution's sandbox root, for source path mapping),
     * [KEY_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS] and [KEY_INSPECTOR_WAIT_TIMEOUT_ACTION].
     * zh-CN: 调试启动: Inspector 开始监听之后, 入口脚本运行之前发送一次. 事件带 [KEY_INSPECTOR_HOST], 实际的
     * [KEY_INSPECTOR_PORT], [KEY_INSPECTOR_ENTRY_URL] (前端看到的入口脚本 URL), [KEY_INSPECTOR_REMOTE_ROOT]
     * (本次执行的沙箱根目录, 供源码路径映射), [KEY_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS] 与
     * [KEY_INSPECTOR_WAIT_TIMEOUT_ACTION].
     */
    const val EVENT_INSPECTOR_WAITING = "inspector_waiting"
    const val KEY_INSPECTOR_HOST = "inspectorHost"
    const val KEY_INSPECTOR_ENTRY_URL = "inspectorEntryUrl"
    const val KEY_INSPECTOR_REMOTE_ROOT = "inspectorRemoteRoot"

    const val CAPABILITY_SYNC_SCRIPT_EXECUTION = "syncScriptExecution"
    const val CAPABILITY_ASYNC_SCRIPT_EXECUTION = "asyncScriptExecution"
    const val CAPABILITY_BUNDLE_TRANSPORT = "bundleTransport"
    const val CAPABILITY_NATIVE_EMBEDDED_RUNTIME = "nativeEmbeddedRuntime"
    const val CAPABILITY_HOST_CAPABILITY_BROKER = "hostCapabilityBroker"
    const val CAPABILITY_HOST_CAPABILITY_LIVE_BRIDGE = "hostCapabilityLiveBridge"
    const val CAPABILITY_ON_DEMAND_MODULE_SOURCE_PROVIDER = "onDemandModuleSourceProvider"
    const val CAPABILITY_HOST_PLAINTEXT_MODULE_SOURCE_MATERIALIZATION =
        "hostPlaintextModuleSourceMaterialization"
    const val CAPABILITY_HOST_TYPESCRIPT_ON_DEMAND_COMPILATION =
        "hostTypeScriptOnDemandCompilation"
    const val CAPABILITY_SCOPED_WORKSPACE_ARCHIVE_TRANSPORT = "scopedWorkspaceArchiveTransport"

    /**
     * The plugin honors the debug-launch keys ([KEY_INSPECTOR_PORT] and the related `inspector*` keys) and sends
     * [EVENT_INSPECTOR_WAITING]. Hosts refuse a debug launch on plugins that do not declare it.
     * zh-CN: 插件支持调试启动键 ([KEY_INSPECTOR_PORT] 及相关 `inspector*` 键) 并发送 [EVENT_INSPECTOR_WAITING].
     * 插件未声明该能力时, 宿主拒绝调试启动.
     */
    const val CAPABILITY_INSPECTOR_DEBUG_LAUNCH = "inspectorDebugLaunch"

    /**
     * The plugin ships the multi-call terminal launcher (`libnodexe.so`) plus the npm / corepack
     * asset archive; the same facts are mirrored into runtimeInfo / PluginInfo for diagnostics.
     * zh-CN: 插件附带多入口终端启动器 (`libnodexe.so`) 与 npm / corepack 资产; 同样的信息镜像到
     * runtimeInfo / PluginInfo 供诊断.
     */
    const val CAPABILITY_NODE_CLI = "nodeCli"
    const val NODE_CLI_SCHEMA_VERSION = "1"
    const val KEY_NODE_CLI_SCHEMA = "nodeCliSchema"
    const val KEY_NODE_CLI_EXECUTABLE = "nodeCliExecutable"
    const val KEY_NODE_CLI_COMMANDS = "nodeCliCommands"
    const val KEY_NODE_CLI_ARCHIVE = "nodeCliArchive"
    const val KEY_NODE_CLI_ARCHIVE_SHA256 = "nodeCliArchiveSha256"
    const val KEY_NODE_CLI_ARCHIVE_ROOT = "nodeCliArchiveRoot"
    const val KEY_NODE_CLI_ARCHIVE_ENTRY_COUNT = "nodeCliArchiveEntryCount"
    const val KEY_NODE_CLI_ARCHIVE_BYTES = "nodeCliArchiveBytes"
    const val KEY_NODE_CLI_NPM_VERSION = "nodeCliNpmVersion"
    const val KEY_NODE_CLI_COREPACK_VERSION = "nodeCliCorepackVersion"
}
