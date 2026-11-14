package org.autojs.autojs.core.plugin.debug

import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runs tasks one after another on a shared executor, in the order they were handed in (3-Probe P2.2, T88).
 * zh-CN: 在共享线程池上按交入顺序逐个运行任务 (3-Probe P2.2, T88).
 */
internal class DebugBrokerLane(private val executor: Executor) {

    private val queue = ArrayDeque<Runnable>()
    private var running = false

    /** @throws RejectedExecutionException when the executor is shut down. zh-CN: 线程池已关闭时抛出. */
    fun execute(task: Runnable) {
        synchronized(this) {
            queue.addLast(task)
            if (running) return
            running = true
        }
        try {
            executor.execute(::drain)
        } catch (e: RejectedExecutionException) {
            synchronized(this) {
                queue.clear()
                running = false
            }
            throw e
        }
    }

    private fun drain() {
        while (true) {
            val next = synchronized(this) {
                queue.removeFirstOrNull() ?: run {
                    running = false
                    null
                }
            } ?: return
            try {
                next.run()
            } catch (e: RuntimeException) {
                e.printStackTrace()
            }
        }
    }

}

/**
 * The event queue of a broker (3-Probe P2.2, T90): at most [limit] pending items; when full, output items go first (a new one
 * is dropped, or the oldest pending one makes room for another event), other events are never dropped. The number dropped
 * travels with the next item taken.
 * zh-CN: broker 的事件队列 (3-Probe P2.2, T90): 至多 [limit] 个待发项; 满时先丢输出 (新来的输出直接丢弃, 新来的其他事件挤掉
 * 最早的待发输出), 其他事件从不丢弃. 丢弃数随下一个取出的项带走.
 */
internal class DebugBrokerEventQueue<T>(
    private val limit: Int = DebugAdapterContract.MAX_PENDING_EVENTS,
    private val isDroppable: (T) -> Boolean,
) {

    private val items = ArrayDeque<T>()
    private var dropped = 0

    @Synchronized
    fun offer(item: T) {
        if (items.size >= limit) {
            if (isDroppable(item)) {
                dropped++
                return
            }
            val index = items.indexOfFirst(isDroppable)
            if (index >= 0) {
                items.removeAt(index)
                dropped++
            }
        }
        items.addLast(item)
    }

    /** The next item and the number dropped before it. zh-CN: 下一个项, 以及它之前丢弃的数目. */
    @Synchronized
    fun poll(): Pair<T, Int>? {
        val item = items.removeFirstOrNull() ?: return null
        return item to dropped.also { dropped = 0 }
    }

    @get:Synchronized
    val size: Int get() = items.size

    @Synchronized
    fun clear() {
        items.clear()
        dropped = 0
    }

}

/**
 * A `target.attach` waiting for the next matching target (3-Probe P2.2).
 * zh-CN: 等待下一个匹配目标的 `target.attach` (3-Probe P2.2).
 */
internal class DebugBrokerWaiter<T>(val matches: (T) -> Boolean) {

    private val latch = CountDownLatch(1)

    @Volatile
    private var result: T? = null

    @Volatile
    private var abortCode: String? = null

    val isDone: Boolean get() = latch.count == 0L

    fun complete(value: T) {
        if (latch.count == 0L) return
        result = value
        latch.countDown()
    }

    fun abort(code: String) {
        if (latch.count == 0L) return
        abortCode = code
        latch.countDown()
    }

    /** The target, or null on timeout; throws [DebugBrokerException] when aborted. zh-CN: 返回目标, 超时返回 null; 被中止时抛出. */
    fun await(timeoutMillis: Long): T? {
        latch.await(timeoutMillis, TimeUnit.MILLISECONDS)
        abortCode?.let { throw DebugBrokerException(it) }
        return result
    }

}

/**
 * Accepts Binder calls only from the UID of the plugin the broker was handed to (3-Probe P2.2, roadmap D19 broker rules).
 * zh-CN: 只接受 broker 交给的那个插件 UID 的 Binder 调用 (3-Probe P2.2).
 */
class DebugBrokerCallerGate(val allowedUid: Int) {

    fun isAllowed(callingUid: Int): Boolean = callingUid == allowedUid

    fun check(callingUid: Int) {
        if (!isAllowed(callingUid)) throw SecurityException("debug broker refuses calls from uid $callingUid")
    }

}

internal object DebugBrokerExecutors {

    private val counter = AtomicInteger()

    /** Cached daemon threads; idle ones end after 30 s. zh-CN: 缓存的守护线程, 空闲 30 s 后结束. */
    fun newExecutor(): ExecutorService = ThreadPoolExecutor(0, Int.MAX_VALUE, 30, TimeUnit.SECONDS, SynchronousQueue()) { runnable ->
        Thread(runnable, "debug-broker-${counter.incrementAndGet()}").apply { isDaemon = true }
    }

}
