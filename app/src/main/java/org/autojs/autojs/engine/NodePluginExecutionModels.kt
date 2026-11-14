package org.autojs.autojs.engine

import org.autojs.plugin.nodejs.api.INodeJsModuleSourceProvider
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract

/** Host-side request model for the external Node.js runtime plugin. */
data class NodePluginScriptRequest(
    val source: String,
    val sourceName: String,
    /** Host-only prologue lines prepended before [source]'s generated TypeScript entry. */
    val sourceLineOffset: Int = 0,
    /**
     * Host-only width of a prologue put in front of the first line of the entry, on the same line (a debug launch, 3-Probe Q101 C).
     * zh-CN: 仅宿主使用: 放在入口第一行之前同一行的前置代码的宽度 (调试启动, 3-Probe Q101 C).
     */
    val sourceColumnOffset: Int = 0,
    val workingDirectory: String? = null,
    val sandboxRoot: String? = null,
    val executionId: String? = null,
    val executionMode: String = NodeExecutionModePolicy.MODE_ONE_SHOT,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    val env: Map<String, String> = emptyMap(),
    val moduleSources: Map<String, String> = emptyMap(),
    /** Host-only immutable files published through the private workspace, never through Binder. */
    val workspaceModuleSources: Map<String, String> = emptyMap(),
    val runtimeModuleSources: Map<String, String> = emptyMap(),
    val typeScriptPrecompiledSnapshot: Boolean = false,
    val typeScriptPrecompiledSourceNames: Set<String> = emptySet(),
    /** Optional compatibility override; absent values are owned and defaulted by the plugin. */
    val esmEnabled: Boolean? = null,
    val dynamicImportEnabled: Boolean? = null,
    val rawNodeNetworkModulesEnabled: Boolean? = null,
    /** Null follows the host developer preference; true/false explicitly overrides it. */
    val inspectorEnabled: Boolean? = null,
    val workerThreadsEnabled: Boolean? = null,
    val childProcessEnabled: Boolean? = null,
    val javaInteropEnabled: Boolean? = null,
    val spawnDepth: Int = 0,
    val moduleSourceProvider: INodeJsModuleSourceProvider? = null,
    val moduleSourceProviderVersion: Int? = null,
    /** Optional process idle exit after this request completes; 0 keeps it resident. */
    val idleExitMs: Long = 0L,
    /**
     * Debug launch (3-Probe P2.6); non-null implies [inspectorEnabled] = true for this execution, whatever the
     * developer preference says, and needs a plugin that declares the debug-launch capability.
     * zh-CN: 调试启动 (3-Probe P2.6); 非空时本次执行隐含 [inspectorEnabled] = true (不看开发者偏好), 且要求插件声明调试启动能力.
     */
    val inspectorDebugLaunch: NodeInspectorDebugLaunch? = null,
) {
    companion object {
        /**
         * No limit: the plugin runs a request whose [timeoutMs] is 0 or less until it ends or is stopped, as Rhino scripts
         * run; Node scripts and projects are limited only by an explicit budget (`node.timeoutMs`, api-coverage Q126).
         */
        const val DEFAULT_TIMEOUT_MS = 0L
    }
}

/** Host-side terminal result returned by the external Node.js runtime plugin. */
data class NodePluginScriptResult(
    val succeeded: Boolean,
    val exitCode: Int?,
    val resultText: String?,
    val stdout: String,
    val stderr: String,
    val errorName: String?,
    val errorMessage: String?,
    val errorStack: String?,
    val elapsedMs: Long,
    val processName: String,
    val pid: Int,
    val sourceName: String,
    val nativeValues: Map<String, String>,
    val errorCode: String? = null,
    val timedOut: Boolean = false,
    val timeoutMs: Long? = null,
    val workingDirectory: String? = null,
)

/**
 * How a debug launch opens the Inspector (3-Probe P2.6, T56). The plugin opens it on 127.0.0.1 before the entry
 * script and waits up to [waitForFrontendTimeoutMs] for a frontend; [waitTimeoutAction] decides what a timeout does.
 * zh-CN: 调试启动如何打开 Inspector (3-Probe P2.6, T56). 插件在入口脚本之前于 127.0.0.1 打开 Inspector, 最多等待前端
 * [waitForFrontendTimeoutMs] 毫秒; 超时后的处理由 [waitTimeoutAction] 决定.
 */
data class NodeInspectorDebugLaunch(
    /** 0 picks a free port, so concurrent debug launches in different slots never collide. zh-CN: 0 表示自动选择空闲端口, 不同槽位的并发调试启动不会冲突. */
    val port: Int = 0,
    val waitForFrontendTimeoutMs: Long = DEFAULT_WAIT_FOR_FRONTEND_TIMEOUT_MS,
    val waitTimeoutAction: String = NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL,
    /** Pause on the first statement of the entry script (stopOnEntry). zh-CN: 在入口脚本的第一条语句处暂停 (stopOnEntry). */
    val breakOnStart: Boolean = false,
) {
    init {
        require(port in 0..MAX_PORT) { "Inspector port must be within 0..$MAX_PORT: $port" }
        require(waitForFrontendTimeoutMs in 1..NodeJsRuntimeContract.MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS) {
            "Inspector frontend wait must be within 1..${NodeJsRuntimeContract.MAX_INSPECTOR_WAIT_FOR_FRONTEND_TIMEOUT_MS} ms: " +
                    "$waitForFrontendTimeoutMs"
        }
        require(waitTimeoutAction in WAIT_TIMEOUT_ACTIONS) {
            "Inspector wait timeout action must be one of $WAIT_TIMEOUT_ACTIONS: $waitTimeoutAction"
        }
    }

    companion object {
        /** 3-Probe Q53 (adopted ahead of confirmation): 30 s, capped at 10 minutes. zh-CN: 3-Probe Q53 (按推荐先行): 30 秒, 上限 10 分钟. */
        const val DEFAULT_WAIT_FOR_FRONTEND_TIMEOUT_MS = 30_000L
        private const val MAX_PORT = 65_535
        private val WAIT_TIMEOUT_ACTIONS = setOf(
            NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_FAIL,
            NodeJsRuntimeContract.INSPECTOR_WAIT_TIMEOUT_ACTION_CONTINUE,
        )
    }
}

/**
 * What the plugin reports once a debug launch's Inspector listens ([NodeJsRuntimeContract.EVENT_INSPECTOR_WAITING]).
 * [remoteRoot] is this execution's sandbox root; frontends map local sources onto it (the entry URL is
 * `file://<remoteRoot>/<entry>`).
 * zh-CN: 调试启动的 Inspector 开始监听后插件报告的信息 ([NodeJsRuntimeContract.EVENT_INSPECTOR_WAITING]).
 * [remoteRoot] 是本次执行的沙箱根目录, 前端据此映射本地源码 (入口 URL 为 `file://<remoteRoot>/<entry>`).
 */
data class NodeInspectorLaunchInfo(
    val executionId: String,
    val host: String,
    val port: Int,
    val entryUrl: String?,
    val remoteRoot: String?,
    val waitForFrontendTimeoutMs: Long,
    val waitTimeoutAction: String,
)

/**
 * The launch result a debug broker hands to a Node.js debug client (3-Probe T59): engine "node", attach over CDP to
 * [relayPort]. The relay port and the mapping to the broker reply belong to 3-Probe P2.2 / P3.7.
 * zh-CN: 调试 broker 交给 Node.js 调试客户端的启动结果 (3-Probe T59): 引擎 "node", 经 CDP 附加到 [relayPort].
 * 中继端口以及到 broker 应答的映射属于 3-Probe P2.2 / P3.7.
 */
data class NodeDebugLaunchResult(
    val relayPort: Int,
    val inspector: NodeInspectorLaunchInfo,
) {
    val engine: String get() = ENGINE_NODE
    val protocol: String get() = PROTOCOL_CDP

    companion object {
        const val ENGINE_NODE = "node"
        const val PROTOCOL_CDP = "cdp"
    }
}
