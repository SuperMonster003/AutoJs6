package org.autojs.autojs.core.debug

import org.mozilla.javascript.Context
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.debug.DebugFrame
import org.mozilla.javascript.debug.DebuggableScript

/**
 * One call of a function or a script in a debugged execution. Rhino asks for a frame at each call ([ForwardingDebugger]), also
 * while no frontend is attached (Q37 (a)): the callbacks then only keep the stack and the line, so a frontend that attaches in
 * the middle sees the whole stack (T46). The thread is the one of the Context, as a continuation can resume on another thread.
 * zh-CN: 被调试执行中一次函数或脚本调用. Rhino 在每次调用时请求一个帧 ([ForwardingDebugger]), 未附加前端时也是如此 (Q37 (a)): 此时回调只维护调用栈与行号,
 * 中途附加的前端因此能看到完整的调用栈 (T46). 线程取自 Context, 因为续体可能在另一个线程上恢复.
 */
class DebugStackFrame internal constructor(val target: DebugTarget, val script: DebuggableScript) : DebugFrame {

    val sourceName: String = script.sourceName ?: ""

    /** The name of the function, `<anonymous>` when it has none (T45). zh-CN: 函数名, 没有时为 `<anonymous>` (T45). */
    val functionName: String
        get() = script.functionName?.takeIf { it.isNotEmpty() } ?: ANONYMOUS

    /** The current line, -1 before the first. Written by the thread of the frame. zh-CN: 当前行, 首行之前为 -1. 由帧所在线程写入. */
    @Volatile
    var line = -1
        private set

    // The scope and `this` of the call, for P1.5. zh-CN: 调用的作用域与 `this`, 供 P1.5 使用.
    internal var scope: VarScope? = null
    internal var thisObj: Any? = null

    // The first run of an async function enters the same frame twice before it exits twice (T45): one entry in the stack.
    // zh-CN: async 函数首次运行时同一帧连续进入两次, 之后退出两次 (T45): 在调用栈中只占一项.
    private var reentries = 0

    override fun onEnter(cx: Context, activation: VarScope?, thisObj: Any?, args: Array<out Any?>?) {
        val thread = threadOf(cx) ?: return
        scope = activation
        this.thisObj = thisObj
        val frames = thread.frames
        if (frames.lastOrNull() === this) reentries++ else frames.add(this)
    }

    override fun onLineChange(cx: Context, lineNumber: Int) {
        line = lineNumber
        if (target.session == null) return
        val thread = threadOf(cx) ?: return
        target.onLine(thread, this, lineNumber)
    }

    override fun onExit(cx: Context, byThrow: Boolean, resultOrException: Any?) {
        val thread = threadOf(cx) ?: return
        if (reentries > 0) {
            reentries--
            return
        }
        val frames = thread.frames
        val index = frames.lastIndexOf(this)
        if (index < 0) return
        while (frames.size > index) frames.removeAt(frames.lastIndex)
        scope = null
        this.thisObj = null
    }

    override fun onDebuggerStatement(cx: Context) {
        if (target.session == null) return
        val thread = threadOf(cx) ?: return
        target.onDebuggerStatement(thread, this)
    }

    // P1.4 adds the exception breakpoints here. zh-CN: P1.4 在此加入异常断点.
    override fun onExceptionThrown(cx: Context, ex: Throwable?) = Unit

    private fun threadOf(cx: Context): DebugThread? = (cx.debuggerContextData as? DebugThread)?.takeIf { it.target === target }

    companion object {
        const val ANONYMOUS = "<anonymous>"
    }

}
