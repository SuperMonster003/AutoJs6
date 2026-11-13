package org.autojs.autojs.rhino

import org.mozilla.javascript.Callable
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ContinuationPending
import org.mozilla.javascript.Script
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.VarScope

/**
 * Runs the microtask checkpoint when the stack of a top call is empty (roadmap P9.5 of Rhino-For-AutoJs6), whatever made the
 * call: the main script, a timer callback, an event or an interface callback, on any thread. A coroutine that suspends also
 * ends its turn. Another exception does not: on the main looper it exits the script, and elsewhere it ends the thread.
 *
 * A top call also runs for the engine that made its scope (3-Probe Debugger Q35 (a) / Q36 (a)): one Context serves every
 * engine of its thread, so on the main thread the callbacks of a UI script ran with the binding of the newest UI script, and
 * a Java thread that a script made (`new java.lang.Thread(...)`) entered a Context bound to no engine. The owner found through
 * the top-level scope is bound for the call, with its WrapFactory, standard objects and debugger, and the binding before it
 * comes back afterwards.
 *
 * zh-CN: 在顶层调用的调用栈清空时运行微任务检查点 (Rhino-For-AutoJs6 ROADMAP P9.5), 不论该调用来自主脚本, timer 回调, 事件还是接口回调, 也不论在哪个线程上.
 * 协程挂起同样结束本回合. 其他异常不算: 它们在主 Looper 上结束脚本, 在其他线程上结束线程.
 *
 * 顶层调用也按创建其作用域的引擎运行 (3-Probe Debugger Q35 (a) / Q36 (a)): 一个 Context 服务其线程上的全部引擎, 因此主线程上某个 UI 脚本的回调
 * 曾以最新 UI 脚本的绑定运行, 脚本创建的 Java 线程 (`new java.lang.Thread(...)`) 进入的 Context 则没有绑定任何引擎. 现在经顶层作用域找到所属引擎,
 * 在调用期间绑定它 (含 WrapFactory, 标准对象与调试器), 结束后恢复之前的绑定.
 */
open class EventLoopContextFactory : ContextFactory() {

    override fun doTopCall(callable: Callable, cx: Context, scope: VarScope, thisObj: Any?, args: Array<Any?>): Any? =
        callForOwner(cx, scope) { super.doTopCall(callable, cx, scope, thisObj, args) }

    override fun doTopCall(script: Script, cx: Context, scope: VarScope, thisObj: Any?): Any? =
        callForOwner(cx, scope) { super.doTopCall(script, cx, scope, thisObj) }

    // The top-level scope is looked up once, for the owner and for the event loop of the checkpoint.
    // zh-CN: 顶层作用域只查找一次, 同时用于所属引擎与检查点的事件循环.
    private inline fun callForOwner(cx: Context, scope: VarScope, call: () -> Any?): Any? {
        val top = ScriptableObject.getTopLevelScope(scope) as? TopLevelScope
        val autoJs = cx as? AutoJsContext
        val owner = top?.engine
        if (autoJs == null || owner == null || owner === autoJs.rhinoJavaScriptEngine || owner.isDestroyed) {
            return thenCheckpoint(autoJs, top, call)
        }
        val previous = autoJs.enterOwner(owner)
        try {
            return thenCheckpoint(autoJs, top, call)
        } finally {
            autoJs.exitOwner(owner, previous)
        }
    }

    private inline fun thenCheckpoint(cx: AutoJsContext?, top: TopLevelScope?, call: () -> Any?): Any? {
        val result = try {
            call()
        } catch (e: ContinuationPending) {
            cx?.microtaskCheckpoint(top?.eventLoop)
            throw e
        }
        cx?.microtaskCheckpoint(top?.eventLoop)
        return result
    }

}
