package org.autojs.autojs.runtime.api.modules.camera

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Moves frames of one analysis run to the script thread (roadmap D11, D27): [onFrameAvailable] runs on a Binder thread
 * for every frame the host accepts and schedules at most one delivery at a time through [schedule] (the frames
 * dispatcher of the run); the delivery clears the mark first, so a frame accepted while the script callback runs
 * schedules the next delivery, and then hands one frame to [deliverOne]. Frames that arrive while the callback still
 * runs replace each other in the host slot instead of queuing (appendix A.3). After [stop] nothing is scheduled or
 * delivered. Pure Kotlin for the JVM tests.
 *
 * zh-CN: 把一次分析的帧送到脚本线程 (路线图 D11, D27): [onFrameAvailable] 在 Binder 线程上针对宿主接受的每一帧运行, 经 [schedule] (本次分析的帧分发器)
 * 同一时间至多安排一次投递; 投递先清除标记, 因此脚本回调执行期间被接受的帧会安排下一次投递, 然后把一帧交给 [deliverOne]. 回调仍在执行时到达的帧在宿主槽位中
 * 相互替换而不排队 (附录 A.3). [stop] 之后不再安排或投递. 纯 Kotlin 实现, 供 JVM 测试使用.
 */
internal class CameraFramePump(
    /** Enqueues [run] on the script thread; false once the run is terminal. zh-CN: 把 [run] 排到脚本线程; 本次分析终结后为 false. */
    private val schedule: (run: () -> Unit) -> Boolean,
    /** Takes the waiting frame and runs the callback; false when no frame waited. zh-CN: 取走等待帧并执行回调; 没有等待帧时为 false. */
    private val deliverOne: () -> Boolean,
) {

    private val scheduled = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    val isStopped: Boolean get() = stopped.get()

    fun onFrameAvailable() {
        if (stopped.get()) return
        if (!scheduled.compareAndSet(false, true)) return
        val accepted = try {
            schedule(::run)
        } catch (t: Throwable) {
            scheduled.set(false)
            throw t
        }
        if (!accepted) scheduled.set(false)
    }

    fun stop() {
        stopped.set(true)
    }

    private fun run() {
        scheduled.set(false)
        if (stopped.get()) return
        deliverOne()
    }
}
