package org.autojs.autojs.core.plugin.center.download

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.CoroutineContext

/**
 * A dispatcher that runs nothing until the test calls [runCurrent], so coroutines advance step by step on the test thread
 * without any real waiting (the virtual time of plugin-center P2.1 / P2.2: the code under test has no delays, every step
 * waits for an event the test sends).
 *
 * zh-CN: 测试调用 [runCurrent] 之前不运行任何内容的调度器, 协程在测试线程上逐步推进, 没有真实等待 (plugin-center P2.1 / P2.2 的虚拟时间:
 * 被测代码没有 delay, 每一步都等待测试发出的事件).
 */
class ManualDispatcher : CoroutineDispatcher() {

    private val queue = ArrayDeque<Runnable>()

    val scope = CoroutineScope(SupervisorJob() + this)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        synchronized(queue) { queue.addLast(block) }
    }

    /** Runs everything that is ready, including what those steps make ready. zh-CN: 运行所有就绪的任务, 包括这些任务新产生的就绪任务. */
    fun runCurrent() {
        while (true) {
            val next = synchronized(queue) { queue.removeFirstOrNull() } ?: return
            next.run()
        }
    }
}
