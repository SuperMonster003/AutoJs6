package org.autojs.autojs.runtime.api.modules.camera

import kotlinx.coroutines.CancellationException

/**
 * The calls a `CameraSession` opened on the UI thread takes while it connects (3-Prism Camera roadmap appendix D Q44 (b)):
 * they wait in order and run with the plugin session once it is there ([drain]); afterwards [offer] declines and calls run
 * directly again. [drop] gives up the calls still waiting (the open failed or the session was closed while it connected).
 *
 * zh-CN: 在 UI 线程上打开的 `CameraSession` 在连接期间收到的调用 (3-Prism Camera 路线图附录 D Q44 (b)): 它们按顺序等待, 插件会话到达后依次以其运行
 * ([drain]); 此后 [offer] 不再接受, 调用恢复直接执行. [drop] 放弃仍在等待的调用 (打开失败, 或会话在连接期间被关闭).
 */
internal class CameraPendingCalls<C : Any> {

    /**
     * A waiting call: [work] runs with the plugin session; [onDropped] releases what the call holds when it never runs.
     * zh-CN: 一个等待中的调用: [work] 以插件会话运行; 调用始终未运行时, [onDropped] 释放它持有的资源.
     */
    class Call<C : Any>(val label: String, val onDropped: (() -> Unit)? = null, val work: suspend (C) -> Unit)

    private val lock = Any()

    private var queue: ArrayDeque<Call<C>>? = ArrayDeque()

    /** Whether calls still wait for the session. zh-CN: 调用是否仍在等待会话. */
    val isWaiting: Boolean
        get() = synchronized(lock) { queue != null }

    /** Queues [call]; false once the queue was drained or dropped. zh-CN: 把 [call] 排入队列; 队列已排空或已放弃时为 false. */
    fun offer(call: Call<C>): Boolean = synchronized(lock) {
        val waiting = queue ?: return false
        waiting.addLast(call)
        true
    }

    /**
     * Runs the waiting calls with [client] in order, also the ones queued meanwhile, then closes the queue: [offer] declines
     * from the moment the queue is found empty. A failing call goes to [failed] and the next one runs; a cancellation stops
     * the drain and leaves the rest to [drop].
     * zh-CN: 以 [client] 依次运行等待中的调用 (包括期间新排入的), 然后关闭队列: 一旦发现队列为空, [offer] 即不再接受. 失败的调用交给 [failed], 继续运行
     * 下一个; 取消会停止排空, 其余调用留给 [drop].
     */
    suspend fun drain(client: C, failed: (Call<C>, Throwable) -> Unit) {
        while (true) {
            val next = synchronized(lock) {
                val waiting = queue ?: return
                waiting.removeFirstOrNull() ?: run {
                    queue = null
                    return
                }
            }
            try {
                next.work(client)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                failed(next, t)
            }
        }
    }

    /** Closes the queue and gives up the calls still waiting. zh-CN: 关闭队列并放弃仍在等待的调用. */
    fun drop() {
        val left = synchronized(lock) { queue.also { queue = null } } ?: return
        left.forEach { call -> runCatching { call.onDropped?.invoke() } }
    }
}
