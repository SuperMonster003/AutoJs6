package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher

/**
 * The events of one camera session on the thread that opened it (3-Prism Camera roadmap D28, appendix A.4, appendix D
 * Q62 (a)). The end of the session replaces whatever still waits there (`dropped` counts, for instance) with its
 * `close`, but an `error` the script has not received yet is delivered first, in the order it came: a script thread that
 * was busy or asleep (`camera.open()` and then `sleep()`) while the plugin reported `CAMERA_DISABLED` and closed the
 * session still sees `error` before `close`, as it does when the thread is free. Each error is delivered once, by its own
 * dispatch or by the end, whichever runs first on that thread. A listener that throws does not keep the later errors or
 * the `close` from their listeners; its failure is thrown after them. [cancelSilently] (the end of the script) drops
 * everything.
 *
 * zh-CN: 一个相机会话在打开它的线程上的事件 (3-Prism Camera 路线图 D28, 附录 A.4, 附录 D Q62 (a)). 会话结束时, 仍在等待的事件 (例如 `dropped` 计数) 被其
 * `close` 替换, 但脚本尚未收到的 `error` 按到达顺序先行派发: 插件报告 `CAMERA_DISABLED` 并关闭会话时脚本线程正忙或在休眠 (`camera.open()` 之后
 * `sleep()`), 脚本仍先看到 `error` 再看到 `close`, 与线程空闲时相同. 每个 error 只派发一次, 由其自身的派发或结束动作完成, 以在该线程上先运行者为准. 抛出的
 * 监听器不会阻止后续 error 与 `close` 到达其监听器; 它的失败在这些事件之后抛出. [cancelSilently] (脚本结束) 丢弃全部事件.
 */
internal class CameraScriptEvents(private val dispatcher: ScriptAsyncDispatcher) {

    private val lock = Any()

    /** Errors posted and not delivered yet, oldest first (guarded by [lock]). zh-CN: 已投递但尚未派发的 error, 最早的在前 (受 [lock] 保护). */
    private val undelivered = ArrayList<PendingError>()

    private class PendingError(val deliver: () -> Unit)

    /** Posts an event that the end of the session replaces. zh-CN: 投递一个会被会话结束替换的事件. */
    fun post(deliver: () -> Unit) {
        runCatching { dispatcher.dispatchValues(emptyArray()) { deliver() } }
    }

    /**
     * Posts an error event; the end of the session delivers it before `close` when it has not run by then. Dropped once
     * the session ended.
     * zh-CN: 投递一个 error 事件; 若会话结束时它尚未运行, 由结束动作在 `close` 之前派发. 会话结束之后投递的 error 被丢弃.
     */
    fun postError(deliver: () -> Unit) {
        val pending = PendingError(deliver)
        synchronized(lock) { undelivered += pending }
        val queued = runCatching { dispatcher.dispatchValues(emptyArray()) { if (claim(pending)) deliver() } }.getOrDefault(false)
        if (!queued) claim(pending)
    }

    /**
     * Ends the events: the queued ones are dropped, the errors not delivered yet run in order, then [close]. False when
     * the events ended already (nothing runs then).
     * zh-CN: 结束事件: 已排队的事件被丢弃, 尚未派发的 error 依次运行, 然后运行 [close]. 事件已经结束时为 false (此时不运行任何东西).
     */
    fun end(close: () -> Unit): Boolean = runCatching {
        dispatcher.replaceQueuedWithTerminalValues(emptyArray()) {
            val backlog = synchronized(lock) { ArrayList(undelivered).also { undelivered.clear() } }
            var failure: Throwable? = null
            backlog.forEach { pending ->
                try {
                    pending.deliver()
                } catch (t: Throwable) {
                    val first = failure
                    if (first == null) failure = t else first.addSuppressed(t)
                }
            }
            try {
                close()
            } catch (t: Throwable) {
                failure?.let(t::addSuppressed)
                throw t
            }
            failure?.let { throw it }
        }
    }.getOrDefault(false)

    /** The end of the script: no event reaches it any more. zh-CN: 脚本结束: 不再有事件到达脚本. */
    fun cancelSilently() {
        runCatching { dispatcher.cancelSilently() }
        synchronized(lock) { undelivered.clear() }
    }

    private fun claim(pending: PendingError): Boolean = synchronized(lock) { undelivered.remove(pending) }
}
