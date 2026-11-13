package org.autojs.autojs.core.debug

import org.mozilla.javascript.Context
import org.mozilla.javascript.debug.DebugFrame
import org.mozilla.javascript.debug.DebuggableScript
import org.mozilla.javascript.debug.Debugger

/**
 * The debugger installed in every Context of a debugged execution (T41 / T44). Attaching and detaching only change the session
 * of its target, so no thread calls `Context.setDebugger` for a Context of another thread, and the Contexts that other threads
 * have already entered take part as soon as a frontend attaches. Its context data is the [DebugThread] of the Context.
 * zh-CN: 被调试执行的每个 Context 都挂这个调试器 (T41 / T44). 附加与分离只改其目标的会话, 因此不会有线程为其他线程的 Context 调 `Context.setDebugger`,
 * 其他线程已进入的 Context 在前端附加后随即生效. 其 contextData 为该 Context 的 [DebugThread].
 */
class ForwardingDebugger internal constructor(val target: DebugTarget) : Debugger {

    override fun handleCompilationDone(cx: Context, fnOrScript: DebuggableScript, source: String?) {
        if (fnOrScript.isTopLevel) target.noteSource(fnOrScript.sourceName)
    }

    // Always a frame while the target lives (Q37 (a)); sources are noted here too, as cached modules compile no more (T45).
    // zh-CN: 目标存续期间总是返回帧 (Q37 (a)); 源也在这里登记, 因为已缓存的模块不会再编译 (T45).
    override fun getFrame(cx: Context, fnOrScript: DebuggableScript): DebugFrame? {
        if (target.isClosed) return null
        target.noteSource(fnOrScript.sourceName)
        return DebugStackFrame(target, fnOrScript)
    }

}
