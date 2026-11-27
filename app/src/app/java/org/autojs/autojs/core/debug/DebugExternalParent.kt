package org.autojs.autojs.core.debug

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A parent of child scripts that is not a target of the core (3-Probe Q99 B): a Node.js debug launch, whose front end drives
 * the Node.js script over the Inspector while the Rhino scripts it starts (`engines.execScript`, `engines.execScriptFile`) are
 * debugged through the core. Such a child names [targetId] as its parent and, while [isActive], follows [options] with
 * [frontend] as for a Rhino parent (notes 9.5): joined before its first line, or held for a session of its own until
 * [DebugCore.CHILD_HOLD_TIMEOUT_MS] ends and then joined. [close] starts the children still held.
 *
 * The Node.js execution reaches its parent through [bind]: its runtime execution id is the key that
 * [DebugCore.markExternalChild] looks up when the execution starts a script.
 *
 * zh-CN: 不是核心目标的子脚本父方 (3-Probe Q99 B): 一次 Node.js 调试启动, 其前端经 Inspector 驱动 Node.js 脚本, 而该脚本启动的 Rhino
 * 脚本 (`engines.execScript`, `engines.execScriptFile`) 经核心调试. 这类子脚本以 [targetId] 为父, 并在 [isActive] 期间像 Rhino 父执行那样
 * (笔记 9.5) 按 [options] 使用 [frontend]: 在第一行之前并入, 或为独立会话持有到 [DebugCore.CHILD_HOLD_TIMEOUT_MS] 结束后并入.
 * [close] 放行仍被持有的子目标.
 *
 * Node.js 执行经 [bind] 找到其父方: 其运行时执行 id 是该执行启动脚本时 [DebugCore.markExternalChild] 查找的键.
 */
class DebugExternalParent(
    /** The core that runs the children; null for a parent that never reaches the core (tests). zh-CN: 运行子脚本的核心; 不经过核心的父方 (测试) 为 null. */
    internal val core: DebugCore?,
    /** The id of the parent in the contract, for example `node:1`. zh-CN: 父方在契约中的 id, 例如 `node:1`. */
    val targetId: String,
    val frontend: DebugFrontend,
    val options: DebugAttachOptions,
    private val isOpen: () -> Boolean = { true },
) {

    @Volatile
    private var closed = false

    @Volatile
    private var key: String? = null

    private val heldChildren = CopyOnWriteArrayList<DebugTarget>()

    /** False once [close] ran or the owner reports the parent gone. zh-CN: [close] 之后或所有者报告父方已不在时为 false. */
    val isActive: Boolean get() = !closed && isOpen()

    /**
     * Makes this the parent of the scripts started by the execution [executionKey] (the runtime execution id of the
     * Node.js launch). zh-CN: 使本对象成为执行 [executionKey] (Node.js 启动的运行时执行 id) 所启动脚本的父方.
     */
    fun bind(executionKey: String) {
        if (executionKey.isEmpty()) return
        key = executionKey
        bound[executionKey] = this
        if (closed) bound.remove(executionKey, this)
    }

    /**
     * The parent left its session (the Node.js target exited, was detached or its session closed): children held for a
     * session of their own start now, later children are top-level targets.
     * zh-CN: 父方离开了其会话 (Node.js 目标结束, 被分离或其会话关闭): 为独立会话持有的子目标此时开始运行, 之后的子脚本是顶层目标.
     */
    fun close() {
        closed = true
        key?.let { bound.remove(it, this) }
        heldChildren.toList().forEach { core?.releaseChild(it) }
        heldChildren.clear()
    }

    internal fun addHeldChild(child: DebugTarget) {
        heldChildren += child
        if (closed && heldChildren.remove(child)) core?.releaseChild(child)
    }

    internal fun removeHeldChild(child: DebugTarget) {
        heldChildren -= child
    }

    // Sends an event about a child to the frontend, on the thread that starts the child. zh-CN: 在启动子脚本的线程上把子脚本事件发给前端.
    internal fun post(event: DebugChildEvent) {
        try {
            frontend.onChildEvent(event)
        } catch (e: RuntimeException) {
            e.printStackTrace()
        }
    }

    companion object {

        /**
         * [DebugChildEvent.parentExecutionId] of the events of an external parent, which is not an execution of the core.
         * zh-CN: 外部父方事件的 [DebugChildEvent.parentExecutionId], 该父方不是核心的执行.
         */
        const val NO_EXECUTION = -1

        private val bound = ConcurrentHashMap<String, DebugExternalParent>()

        /** The active parent bound to [executionKey]. zh-CN: 绑定到 [executionKey] 的活动父方. */
        fun of(executionKey: String?): DebugExternalParent? =
            executionKey?.takeIf { it.isNotEmpty() }?.let { bound[it] }?.takeIf { it.isActive }

    }

}
