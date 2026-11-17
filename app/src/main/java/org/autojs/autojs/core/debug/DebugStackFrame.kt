package org.autojs.autojs.core.debug

import org.mozilla.javascript.ACallFrame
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
class DebugStackFrame internal constructor(
    val target: DebugTarget,
    val script: DebuggableScript,
    @JvmField internal val source: DebugSourceEntry,
) : DebugFrame {

    /**
     * The normalized name of the source shown at the current line ([DebugSourceNames.normalize]): the original source of a
     * mapped line of generated code, such as TypeScript (P1.6), else the source itself.
     * zh-CN: 当前行对前端显示的源的规范化名称 ([DebugSourceNames.normalize]): 生成代码中有映射的行为原始源 (例如 TypeScript, P1.6), 否则为源本身.
     */
    val sourceName: String get() = source.shownEntry(line).name

    /** The current line as shown, in the source of [sourceName] (P1.6). zh-CN: 对前端显示的当前行, 位于 [sourceName] 所指的源中 (P1.6). */
    val shownLine: Int get() = source.shownLine(line)

    /** The name of the function, `<anonymous>` when it has none (T45). zh-CN: 函数名, 没有时为 `<anonymous>` (T45). */
    val functionName: String
        get() = script.functionName?.takeIf { it.isNotEmpty() } ?: ANONYMOUS

    /** The current line, -1 before the first. Written by the thread of the frame. zh-CN: 当前行, 首行之前为 -1. 由帧所在线程写入. */
    @Volatile
    var line = -1
        private set

    // The scope and `this` of the call, for P1.5. zh-CN: 调用的作用域与 `this`, 供 P1.5 使用.
    @JvmField
    internal var scope: VarScope? = null

    @JvmField
    internal var thisObj: Any? = null

    // Whether a data breakpoint watches a register local of this frame (P10.2b): its exit ends that watch.
    // zh-CN: 是否有数据断点监视本帧的寄存器局部变量 (P10.2b): 帧退出时结束该监视.
    @JvmField
    internal var dataWatched = false

    // The thread of the frame, set on each entry (a resumed generator may enter it again). zh-CN: 帧所在线程, 每次进入时设置 (恢复的生成器可能再次进入).
    private var owner: DebugThread? = null

    /**
     * The scope where the names of the frame resolve, read on the thread of the frame ([cx] is its Context). A frame with no
     * activation gets from Rhino a view of its registers whose parent is the current scope of the frame (block scopes
     * included); a script keeps its variables in that scope, not in registers, so for a script the current scope itself is
     * used. The activation of a function that has one stays the same while blocks add scopes in front of it, so the current
     * scope is taken from the interpreter frame of this frame.
     * zh-CN: 帧内名称的解析作用域, 在帧所在线程读取 ([cx] 为其 Context). 没有 activation 的帧从 Rhino 得到其寄存器的视图, 视图的父作用域是帧的当前作用域 (含块作用域);
     * 脚本的变量在该作用域中而不在寄存器中, 因此脚本直接使用当前作用域. 有 activation 的函数, 其 activation 不变而块作用域加在它前面, 因此当前作用域取自本帧对应的解释器帧.
     */
    internal fun evalScope(cx: Context): VarScope? {
        val scope = scope ?: return null
        if (scope.javaClass === registerView) return if (script.isFunction) scope else scope.parentScope ?: scope
        return interpreterFrame(cx)?.scope ?: scope
    }

    // The interpreter frame of this frame among those of [cx], also across Java frames. zh-CN: [cx] 的解释器帧中本帧对应的那个, 也跨过 Java 帧查找.
    internal fun interpreterFrame(cx: Context): ACallFrame<*, *>? {
        var frame: ACallFrame<*, *>? = cx.lastInterpreterFrame
        while (frame != null) {
            if (frame.debuggerFrame === this) return frame
            frame = frame.parentFrame ?: frame.previousInterpreterFrame
        }
        return null
    }

    // The first run of an async function enters the same frame twice before it exits twice (T45): one entry in the stack.
    // zh-CN: async 函数首次运行时同一帧连续进入两次, 之后退出两次 (T45): 在调用栈中只占一项.
    private var reentries = 0

    override fun onEnter(cx: Context, activation: VarScope?, thisObj: Any?, args: Array<out Any?>?) {
        val thread = threadOf(cx) ?: return
        owner = thread
        scope = activation
        this.thisObj = thisObj
        val frames = thread.frames
        if (frames.lastOrNull() === this) reentries++ else frames.add(this)
    }

    // The fast path reads three fields: nothing to do unless the thread has a pause or a step or writes seen by data
    // breakpoints (P10.2b), or the source has breakpoints (none of them without a frontend).
    // zh-CN: 快速路径只读三个字段: 线程没有暂停或单步, 也没有数据断点遇到的写入 (P10.2b), 源也没有断点时什么都不做 (没有前端时都没有).
    override fun onLineChange(cx: Context, lineNumber: Int) {
        val entry = line < 0
        line = lineNumber
        val thread = owner ?: return
        if (!thread.attention && thread.dataWrites == null && source.breakpoints == null) return
        if (target.session == null) {
            thread.dataWrites = null
            return
        }
        target.onLine(cx, thread, this, lineNumber, entry)
    }

    /**
     * Whether the first line event of this frame, at [line], is the one of the body block of a function: the fork, like
     * Rhino, gives a block its own line, so every call reports the line of the `{` before the first statement. A step or a
     * pause goes on to the first statement (P1.4), unless the function has no other line (a function on one line).
     * zh-CN: 本帧第一个行事件 ([line]) 是否是函数体块的行事件: fork 与 Rhino 一样给块单独的行号, 因此每次调用都先报告 `{` 所在行, 再到第一条语句.
     * 单步与暂停继续到第一条语句 (P1.4), 除非函数没有其他行 (写在一行内的函数).
     */
    internal fun isBodyEntry(line: Int): Boolean {
        if (!script.isFunction) return false
        val lines = script.lineNumbers ?: return false
        return lines.any { it != line }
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
        // Writes seen by data breakpoints stop before the last frame of the thread leaves (T227); the watches of the register
        // locals of this frame end with it (T228).
        // zh-CN: 数据断点遇到的写入在线程的最后一帧离开之前停下 (T227); 本帧寄存器局部变量的监视随帧结束 (T228).
        if (index == 0 && thread.dataWrites != null) target.onDataExit(cx, thread, this)
        if (dataWatched) {
            dataWatched = false
            target.dataBreakpoints.frameExited(this)
        }
        if (byThrow && target.session != null) target.onThrowExit(cx, thread, this, index, resultOrException as? Throwable)
        while (frames.size > index) frames.removeAt(frames.lastIndex)
        scope = null
        this.thisObj = null
    }

    override fun onDebuggerStatement(cx: Context) {
        if (target.session == null) return
        val thread = threadOf(cx) ?: return
        target.onDebuggerStatement(thread, this)
    }

    // Only the three-argument callback of the fork is used (T53, T55). zh-CN: 只使用 fork 的三参数回调 (T53, T55).
    override fun onExceptionThrown(cx: Context, ex: Throwable?) = Unit

    override fun onExceptionThrown(cx: Context, ex: Throwable?, willBeCaught: Boolean) {
        if (ex == null || target.session == null) return
        val thread = threadOf(cx) ?: return
        target.onException(cx, thread, this, ex, willBeCaught)
    }

    private fun threadOf(cx: Context): DebugThread? = (cx.debuggerContextData as? DebugThread)?.takeIf { it.target === target }

    companion object {
        const val ANONYMOUS = "<anonymous>"

        // The class of the register view of Rhino (AInterpreter.DebugScope, not public), looked up once: Class.getSimpleName
        // is not cached on ART and costs microseconds. A rename in the fork fails the JVM tests of the evaluation scope.
        // zh-CN: Rhino 寄存器视图的类 (AInterpreter.DebugScope, 非公开), 只查找一次: ART 不缓存 Class.getSimpleName, 每次要几微秒. fork 改名时求值作用域的
        // JVM 测试会失败.
        @JvmField
        internal val registerView: Class<*>? = runCatching { Class.forName("org.mozilla.javascript.AInterpreter\$DebugScope") }.getOrNull()
    }

}
