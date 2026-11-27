package org.autojs.autojs.core.debug

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Learns the state of a "debug run" ([DebugWaitHandle]); called on any thread. zh-CN: 获知 "调试运行" 的状态 ([DebugWaitHandle]); 可在任意线程上调用. */
fun interface DebugWaitListener {
    fun onStateChanged(handle: DebugWaitHandle, state: DebugWaitState)
}

/**
 * A "debug run" ([DebugCore.runWaitingForDebugger], 3-Probe Debugger ROADMAP P1.7): the execution is registered as a held
 * target and starts when a frontend that attached ends its configuration, when [runNow] is called, or without a debugger when
 * [timeoutMs] passes with no frontend attached (0: no limit). A frontend that detaches before that leaves it waiting. While it
 * waits, the handle keeps a lease of debugging and the debugging service ([DebugCore.serverHost]).
 * zh-CN: 一次 "调试运行" ([DebugCore.runWaitingForDebugger], 3-Probe Debugger ROADMAP P1.7): 执行登记为被持有的目标, 在已附加的前端结束配置, 调用 [runNow],
 * 或 [timeoutMs] 内没有前端附加时 (0: 不限时) 开始运行, 最后一种不带调试器. 此前分离的前端让它继续等待. 等待期间句柄持有一个调试租约与调试服务 ([DebugCore.serverHost]).
 */
class DebugWaitHandle internal constructor(
    private val core: DebugCore,
    val program: DebugProgram,
    val timeoutMs: Long,
) : DebugHoldListener {

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val listeners = CopyOnWriteArrayList<DebugWaitListener>()
    private val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)

    // Guarded by lock. zh-CN: 由 lock 保护.
    private var lease: AutoCloseable? = null
    private var server: AutoCloseable? = null

    @Volatile
    var state: DebugWaitState = DebugWaitState.WAITING
        private set

    @Volatile
    var target: DebugTarget? = null
        private set

    /** The id of the execution, -1 until it is registered. zh-CN: 执行 id, 登记之前为 -1. */
    val executionId: Int get() = target?.executionId ?: -1

    /** Whether the debugging service listens for frontends (for the hint of the dialog). zh-CN: 调试服务是否在监听前端 (供对话框提示). */
    val isServerRunning: Boolean get() = core.serverHost?.isRunning == true

    /** The time left before it runs without a debugger, -1 with no limit. zh-CN: 不带调试器运行之前剩余的时间, 不限时为 -1. */
    fun remainingMs(): Long {
        if (timeoutMs == 0L) return -1
        return TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()).coerceAtLeast(0)
    }

    fun addListener(listener: DebugWaitListener) {
        listeners += listener
    }

    fun removeListener(listener: DebugWaitListener) {
        listeners -= listener
    }

    /** The script does not run; its execution ends. zh-CN: 脚本不运行; 其执行结束. */
    fun cancel() {
        finish(DebugWaitState.CANCELLED)
    }

    /** Runs the script now, with the frontend that attached, if any. zh-CN: 立即运行脚本, 有已附加的前端时由它调试. */
    fun runNow() {
        finish(DebugWaitState.RELEASED)
    }

    internal fun open() {
        val lease = core.enableDebugging()
        val server = runCatching { core.serverHost?.acquire(SERVER_REASON) }.onFailure { it.printStackTrace() }.getOrNull()
        lock.withLock {
            this.lease = lease
            this.server = server
        }
    }

    /** The execution did not get a target: the run failed before it waited. zh-CN: 执行没有得到目标: 运行在等待之前就失败了. */
    internal fun abort() {
        lock.withLock {
            if (!state.isFinal) state = DebugWaitState.CANCELLED
            changed.signalAll()
        }
        closeResources()
    }

    internal fun onHeld(target: DebugTarget) {
        this.target = target
        if (timeoutMs == 0L) return
        Thread(::watch, "debug-wait-${target.executionId}").apply { isDaemon = true }.start()
    }

    override fun onAttached(target: DebugTarget) {
        if (move(DebugWaitState.WAITING, DebugWaitState.ATTACHED)) notifyListeners(DebugWaitState.ATTACHED)
    }

    override fun onDetached(target: DebugTarget) {
        if (move(DebugWaitState.ATTACHED, DebugWaitState.WAITING)) notifyListeners(DebugWaitState.WAITING)
        settleResources()
    }

    // A frontend ended its configuration, or the hold ended another way: the script runs.
    // zh-CN: 前端结束了配置, 或持有以其他方式结束: 脚本开始运行.
    override fun onReleased(target: DebugTarget) {
        if (to(DebugWaitState.RELEASED)) notifyListeners(DebugWaitState.RELEASED)
        settleResources()
    }

    override fun onClosed(target: DebugTarget) {
        if (to(DebugWaitState.CANCELLED)) notifyListeners(DebugWaitState.CANCELLED)
        closeResources()
    }

    // Times out while no frontend is attached; a frontend that detached after the deadline lets it time out at once.
    // zh-CN: 没有前端附加时计时; 截止之后才分离的前端使其立即超时.
    private fun watch() {
        try {
            while (true) {
                lock.withLock {
                    while (!state.isFinal) {
                        if (state == DebugWaitState.ATTACHED) {
                            changed.await()
                            continue
                        }
                        val left = deadline - System.nanoTime()
                        if (left <= 0L) break
                        changed.awaitNanos(left)
                    }
                    if (state.isFinal) return
                }
                if (finish(DebugWaitState.TIMED_OUT, from = DebugWaitState.WAITING)) return
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    // The hold ends before the listeners learn the final state, so they see the script started (or never to start).
    // zh-CN: 先结束持有再通知监听器最终状态, 使监听器看到的是脚本已启动 (或不会再启动).
    private fun finish(final: DebugWaitState, from: DebugWaitState? = null): Boolean {
        val target = lock.withLock {
            if (state.isFinal || (from != null && state != from)) return false
            state = final
            changed.signalAll()
            target
        }
        when (final) {
            DebugWaitState.CANCELLED -> target?.cancelHold()
            else -> target?.let { runCatching { it.releaseHold() }.onFailure { e -> e.printStackTrace() } }
        }
        settleResources()
        notifyListeners(final)
        return true
    }

    private fun move(from: DebugWaitState, to: DebugWaitState): Boolean = lock.withLock {
        if (state != from) return false
        state = to
        changed.signalAll()
        true
    }

    private fun to(final: DebugWaitState): Boolean = lock.withLock {
        if (state.isFinal) return false
        state = final
        changed.signalAll()
        true
    }

    // The lease and the service end with the wait, except while a frontend debugs the script it released.
    // zh-CN: 租约与服务随等待结束, 但前端仍在调试它放行的脚本时除外.
    private fun settleResources() {
        val keep = lock.withLock { !state.isFinal || (state == DebugWaitState.RELEASED && target?.session != null && target?.isClosed == false) }
        if (!keep) closeResources()
    }

    private fun closeResources() {
        val (lease, server) = lock.withLock {
            val pair = lease to server
            lease = null
            server = null
            pair
        }
        runCatching { server?.close() }.onFailure { it.printStackTrace() }
        runCatching { lease?.close() }.onFailure { it.printStackTrace() }
    }

    private fun notifyListeners(state: DebugWaitState) {
        listeners.forEach {
            try {
                it.onStateChanged(this, state)
            } catch (e: RuntimeException) {
                e.printStackTrace()
            }
        }
    }

    companion object {
        /** The reason given to [DebugServerHost.acquire]. zh-CN: 交给 [DebugServerHost.acquire] 的原因. */
        const val SERVER_REASON = "debug_run"
    }

}
