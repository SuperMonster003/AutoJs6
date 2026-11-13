package org.autojs.autojs.runtime.api.modules

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext

/**
 * One background call of a script method whose outcome is handed over exactly once (3-Paper PDF board Q92 B: the shared
 * form of the `PdfCalls` fixes a681a521b3 / c3f5881fbd, used by `pdf`, `video` / `audio` and `camera`).
 *
 * [create] prepares a lazy job on a scope that runs the body in a context; `settle` receives the outcome once: from the
 * body when it ends (its value, or its failure including a cancellation inside it), or from the completion handler when
 * the job ends without the body handing anything over. The second path matters for a cancel that comes before the body
 * was dispatched: the body is then skipped entirely, and a call that settled only from its body left its Promise pending
 * and the script's looper waiting forever. Callers register [job] where their cancellation finds it (a `cancel()` of the
 * Promise, a table of unfinished calls), then call [start]. `settle` may run on any thread (the canceller's thread for an
 * early cancel), must not block, and its failures are swallowed so they never reach the scope as uncaught exceptions.
 *
 * zh-CN: 脚本方法的一次后台调用, 其结果只交出一次 (3-Paper PDF 看板 Q92 B: `PdfCalls` 修复 a681a521b3 / c3f5881fbd 的共用形式, 供 `pdf`,
 * `video` / `audio` 与 `camera` 使用).
 *
 * [create] 在作用域上准备一个惰性 Job, 在给定上下文中运行协程体; `settle` 只收到一次结果: 协程体结束时由协程体交出 (其值, 或其失败, 包括协程体内部的
 * 取消), 或在 Job 结束而协程体什么也没交出时由完成回调交出. 第二条路径针对在协程体被调度之前到达的取消: 此时协程体整个被跳过, 只由协程体落定的调用会让
 * Promise 一直悬而未决, 脚本的 looper 也一直等待. 调用方先把 [job] 登记到其取消能找到的地方 (Promise 的 `cancel()`, 未完成调用表), 再调用 [start].
 * `settle` 可能在任意线程上运行 (提前取消时为取消方的线程), 不得阻塞, 其失败会被吞掉, 不会作为未捕获异常到达作用域.
 */
internal class SettleOnceCall private constructor(private val settle: (Result<Any?>) -> Unit) {

    private val settled = AtomicBoolean(false)

    /** The job of the call; cancel it through [cancel] or directly. zh-CN: 调用的 Job; 经 [cancel] 或直接取消. */
    lateinit var job: Job
        private set

    /** Whether the outcome has been handed over. zh-CN: 结果是否已交出. */
    val isSettled: Boolean
        get() = settled.get()

    /**
     * Whether the call still runs: started, not completed, outcome not handed over yet. A call that has handed over its
     * outcome no longer runs, even while its job is still completing.
     * zh-CN: 调用是否仍在运行: 已启动, 未完成, 结果尚未交出. 已交出结果的调用不再算作运行中, 即使其 Job 仍在完成过程中.
     */
    val isRunning: Boolean
        get() = job.isActive && !settled.get()

    /** Starts the job (once registered); returns this. zh-CN: 启动 Job (登记之后); 返回自身. */
    fun start(): SettleOnceCall = apply { job.start() }

    /**
     * Cancels the call with [message]; true when it still ran ([isRunning]). The outcome is then a [CancellationException]
     * (from the body, or from the completion handler when the body never ran).
     * zh-CN: 以 [message] 取消调用; 仍在运行 ([isRunning]) 时为 true. 结果随后为 [CancellationException] (来自协程体, 或在协程体从未运行时来自完成回调).
     */
    fun cancel(message: String): Boolean {
        val running = isRunning
        job.cancel(CancellationException(message))
        return running
    }

    private fun handOver(outcome: Result<Any?>) {
        if (!settled.compareAndSet(false, true)) return
        try {
            settle(outcome)
        } catch (_: Throwable) {
            // The settle function reports its own failures; none may escape into the scope or the completion handler.
            // zh-CN: settle 函数自行报告失败; 任何失败都不得逃逸到作用域或完成回调中.
        }
    }

    companion object {

        /**
         * Prepares the call of [body] on [scope] in [context] (for example `Dispatchers.IO`); nothing runs before [start].
         * zh-CN: 在 [scope] 上以 [context] (例如 `Dispatchers.IO`) 准备 [body] 的调用; [start] 之前什么也不运行.
         */
        fun create(scope: CoroutineScope, context: CoroutineContext, body: suspend () -> Any?, settle: (Result<Any?>) -> Unit): SettleOnceCall {
            val call = SettleOnceCall(settle)
            call.job = scope.launch(context, start = CoroutineStart.LAZY) {
                call.handOver(runCatching { body() })
            }
            call.job.invokeOnCompletion { cause ->
                if (cause != null) call.handOver(Result.failure(cause))
            }
            return call
        }
    }
}
