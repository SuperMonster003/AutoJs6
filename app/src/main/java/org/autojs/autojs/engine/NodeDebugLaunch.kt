package org.autojs.autojs.engine

import org.autojs.autojs.runtime.exception.ScriptInterruptedException

/**
 * A Node.js debug launch of 3-Probe that runs as a normal execution of the script execution service (P2.6, Q79): it rides
 * on `ExecutionConfig.nodeDebugLaunch` to the Node.js plugin engine, which turns the request of a normal run into this
 * launch ([requestOf]: the runtime execution id [executionId], no script timeout (Q52 A), the inspector launch
 * [inspector]), reports the inspector address through [inspectorWaiting] and the plugin result through [finished].
 * Stopping the execution (the task list, the floating window, DAP terminate) marks the launch stopped first, so a stop that
 * comes before the runtime registered the execution still cancels it ([checkNotStopped], [inspectorWaiting]).
 * zh-CN: 作为脚本执行服务的普通执行运行的 3-Probe Node.js 调试启动 (P2.6, Q79): 经 `ExecutionConfig.nodeDebugLaunch` 交给 Node.js
 * 插件引擎, 引擎把普通运行的请求改成本次启动 ([requestOf]: 运行时执行 id [executionId], 无脚本超时 (Q52 A), Inspector 启动参数
 * [inspector]), 经 [inspectorWaiting] 回报 Inspector 地址, 经 [finished] 回报插件结果. 停止该执行 (任务列表, 悬浮窗, DAP terminate)
 * 先把启动标记为已停止, 因此在运行时登记执行之前到来的停止也能取消它 ([checkNotStopped], [inspectorWaiting]).
 */
class NodeDebugLaunch(
    val executionId: String,
    val inspector: NodeInspectorDebugLaunch,
    private val onInspector: (NodeInspectorLaunchInfo) -> Unit,
    private val onResult: (NodePluginScriptResult) -> Unit,
) {

    /** Whether the execution was asked to stop. zh-CN: 执行是否已被要求停止. */
    @Volatile
    var isStopRequested: Boolean = false
        private set

    /**
     * The request of a normal run of the same source as this debug launch. zh-CN: 把同一源的普通运行请求改为本次调试启动.
     */
    fun requestOf(request: NodePluginScriptRequest): NodePluginScriptRequest = request.copy(
        executionId = executionId,
        timeoutMs = NO_TIMEOUT_MS,
        idleExitMs = 0L,
        inspectorDebugLaunch = inspector,
    )

    /** The execution is being stopped. zh-CN: 执行正在被停止. */
    fun requestStop() {
        isStopRequested = true
    }

    /**
     * Called right before the runtime is asked to run: a launch stopped meanwhile never starts.
     * zh-CN: 在请求运行时运行之前调用: 期间已被停止的启动不再开始.
     */
    fun checkNotStopped() {
        if (isStopRequested) throw ScriptInterruptedException()
    }

    /**
     * The inspector listens and waits for a frontend: a launch stopped before the runtime registered it is cancelled now
     * through [cancel] (the wait ends without restarting the runtime), else the address goes to the broker.
     * zh-CN: Inspector 已监听并等待前端: 在运行时登记之前就被停止的启动此时经 [cancel] 取消 (等待随之结束, 不重启运行时), 否则把地址交给 broker.
     */
    fun inspectorWaiting(info: NodeInspectorLaunchInfo, cancel: (String) -> Boolean) {
        if (isStopRequested) cancel(executionId) else onInspector(info)
    }

    /** The plugin answered [result]. zh-CN: 插件给出了结果 [result]. */
    fun finished(result: NodePluginScriptResult) = onResult(result)

    companion object {

        /** Debug launches carry no script timeout (Q52 A). zh-CN: 调试启动不带脚本超时 (Q52 A). */
        const val NO_TIMEOUT_MS = 0L

    }

}
