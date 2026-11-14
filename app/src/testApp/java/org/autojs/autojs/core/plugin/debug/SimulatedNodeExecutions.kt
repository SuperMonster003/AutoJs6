package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.engine.NodeDebugLaunch
import org.autojs.autojs.engine.NodeInspectorLaunchInfo
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The script execution service, the Node.js plugin engine and the runtime bridge as one fake (3-Probe P2.6, Q79): each
 * started execution is listed in [running] (the task list) until it ends, its engine thread follows the order of
 * `RunnableScriptExecution` and `NodePluginJavaScriptEngine` (onStart, the stop check, the runtime registration, the
 * inspector waiting, the result, then onSuccess / onException) and [stop] is the `forceStop` of the task list.
 * zh-CN: 把脚本执行服务, Node.js 插件引擎与运行时桥接合成一个假实现 (3-Probe P2.6, Q79): 每个启动的执行在结束前都列在 [running] (任务列表) 中,
 * 其引擎线程按 `RunnableScriptExecution` 与 `NodePluginJavaScriptEngine` 的顺序运行 (onStart, 停止检查, 运行时登记, Inspector 等待,
 * 结果, 然后 onSuccess / onException), [stop] 即任务列表的 `forceStop`.
 */
internal class SimulatedNodeExecutions(
    /** How the runtime ends a launch nobody stopped; null waits until it is cancelled. zh-CN: 无人停止时运行时如何结束; null 表示等到被取消. */
    private val result: ((NodeDebugLaunch) -> NodePluginScriptResult)? = { okResult(it.executionId) },
    /** Whether the runtime reports an inspector waiting for a frontend. zh-CN: 运行时是否回报等待前端的 Inspector. */
    private val inspector: Boolean = true,
) : BridgeDebugNodeLauncher.Executions {

    val starts = CopyOnWriteArrayList<BridgeDebugNodeLauncher.Start>()
    val launches = CopyOnWriteArrayList<NodeDebugLaunch>()
    val running = ConcurrentHashMap<Int, Execution>()

    /** Every runScript call of the bridge; a restart of the runtime would add one. zh-CN: 桥接的每次 runScript 调用; 运行时重启会再加一次. */
    val runtimeRuns = AtomicInteger()

    /** Every cancelScript call of the bridge. zh-CN: 桥接的每次 cancelScript 调用. */
    val bridgeCancels = CopyOnWriteArrayList<String>()

    /** Where the engine thread is held. zh-CN: 引擎线程被挡住的位置. */
    enum class Hold {
        /** After onStart, before the stop check of the engine. zh-CN: onStart 之后, 引擎的停止检查之前. */
        BEFORE_STOP_CHECK,

        /** Inside runScript, before the bridge registered the execution id. zh-CN: runScript 内部, 桥接登记执行 id 之前. */
        BEFORE_REGISTRATION,
    }

    /** Holds the engine at [Hold] until [release] opens. zh-CN: 在 [Hold] 处挡住引擎, 直到 [release] 打开. */
    @Volatile
    var hold: Hold? = null

    val release = CountDownLatch(1)

    /** Opened once the engine waits at [hold]. zh-CN: 引擎停在 [hold] 处时打开. */
    val held = CountDownLatch(1)

    private val ids = AtomicInteger(100)

    inner class Execution(val id: Int, val launch: NodeDebugLaunch, private val listener: ScriptExecutionListener) {

        val execution = executionOf(id)
        val cancelled = CountDownLatch(1)

        @Volatile
        var engineCreated = false

        @Volatile
        var activeExecutionId: String? = null

        @Volatile
        var registered = false

        /** The engine's forceStop. zh-CN: 引擎的 forceStop. */
        fun forceStop() {
            launch.requestStop()
            activeExecutionId?.let(::cancelScript)
        }

        fun run() = Thread({
            engineCreated = true
            listener.onStart(execution)
            try {
                holdAt(Hold.BEFORE_STOP_CHECK)
                launch.checkNotStopped()
                activeExecutionId = launch.executionId
                runtimeRuns.incrementAndGet()
                holdAt(Hold.BEFORE_REGISTRATION)
                registered = true
                if (inspector) {
                    launch.inspectorWaiting(infoOf(launch.executionId)) { id -> cancelScript(id) }
                }
                val end = result
                val outcome = when {
                    cancelled.count == 0L -> cancelledResult(launch.executionId)
                    end == null -> {
                        cancelled.await(10, TimeUnit.SECONDS)
                        cancelledResult(launch.executionId)
                    }
                    else -> end(launch)
                }
                launch.finished(outcome)
                if (outcome.succeeded) listener.onSuccess(execution, outcome.exitCode) else listener.onException(execution, RuntimeException(outcome.errorMessage))
            } catch (e: ScriptInterruptedException) {
                listener.onException(execution, e)
            } finally {
                running.remove(id)
            }
        }, "simulated-node-$id").apply { isDaemon = true; start() }
    }

    private fun holdAt(at: Hold) {
        if (hold != at) return
        held.countDown()
        release.await(5, TimeUnit.SECONDS)
    }

    fun cancelScript(executionId: String): Boolean {
        bridgeCancels += executionId
        val target = running.values.firstOrNull { it.activeExecutionId == executionId && it.registered } ?: return false
        target.cancelled.countDown()
        return true
    }

    override fun execute(start: BridgeDebugNodeLauncher.Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int {
        starts += start
        launches += launch
        val execution = Execution(ids.incrementAndGet(), launch, listener)
        running[execution.id] = execution
        execution.run()
        return execution.id
    }

    override fun isRegistered(id: Int): Boolean = running.containsKey(id)

    override fun stop(id: Int): Boolean {
        val execution = running[id]?.takeIf { it.engineCreated } ?: return false
        execution.forceStop()
        return true
    }

    companion object {

        fun infoOf(executionId: String) = NodeInspectorLaunchInfo(executionId, "127.0.0.1", 40123, "ws://127.0.0.1:40123/abc", "/data/user/0/x/w", 30_000, "fail")

        fun executionOf(id: Int): ScriptExecution = Proxy.newProxyInstance(
            ScriptExecution::class.java.classLoader,
            arrayOf(ScriptExecution::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "getId" -> id
                "hashCode" -> id
                "equals" -> proxy === args?.firstOrNull()
                "toString" -> "simulated execution $id"
                else -> null
            }
        } as ScriptExecution

        fun okResult(executionId: String) = result(executionId, true)

        fun cancelledResult(executionId: String) = result(
            executionId,
            false,
            NodeRuntimeErrorCodes.NODE_QUEUE_CANCELLED,
            "Node.js runtime plugin execution was cancelled.",
            "NodeRuntimePluginExecutionCancelledError",
        )

        fun result(
            sourceName: String,
            succeeded: Boolean,
            errorCode: String? = null,
            errorMessage: String? = null,
            errorName: String? = null,
            exitCode: Int? = if (succeeded) 0 else 1,
        ) = NodePluginScriptResult(
            succeeded = succeeded,
            exitCode = exitCode,
            resultText = null,
            stdout = "",
            stderr = "",
            errorName = errorName,
            errorMessage = errorMessage,
            errorStack = null,
            elapsedMs = 1,
            processName = "node",
            pid = 1,
            sourceName = sourceName,
            nativeValues = emptyMap(),
            errorCode = errorCode,
        )
    }
}
