package org.autojs.autojs.runtime.api.modules.debugging

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.mozilla.javascript.Context

/**
 * `debugging` / `$debugging` (3-Probe Debugger roadmap P2.5, appendix C, D18, T21): whether the script is debugged, waiting
 * for a debugger, a breakpoint in code, and the events `attach` / `detach` / `pause` / `resume`. Rhino only: on Node.js the
 * `inspector` module of the runtime does this. Every member hands its arguments to [Debugging].
 *
 * zh-CN: `debugging` / `$debugging` (3-Probe Debugger 路线图 P2.5, 附录 C, D18, T21): 脚本是否正被调试, 等待调试器, 代码中的断点, 以及
 * `attach` / `detach` / `pause` / `resume` 事件. 仅 Rhino: Node.js 上由运行时自带的 `inspector` 模块承担. 每个成员把参数交给 [Debugging].
 */
@ScriptModule(name = "debugging")
class DebuggingModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { Debugging(runtime) }

    /** Whether a frontend (the editor or a remote one) is attached. zh-CN: 是否有前端 (编辑器内或远程) 附加. */
    @ScriptFunction
    fun isAttached(): Boolean = impl.isAttached()

    /** [Debugging.waitForAttach]; [timeout] in milliseconds, omitted for no limit. zh-CN: 见 [Debugging.waitForAttach]; [timeout] 为毫秒, 省略为不限. */
    @ScriptFunction
    fun waitForAttach(timeout: Long? = null): Boolean = impl.waitForAttach(timeout)

    /** [Debugging.breakpoint]. zh-CN: 见 [Debugging.breakpoint]. */
    @ScriptFunction
    fun breakpoint(cx: Context) = impl.breakpoint(cx)

    @ScriptFunction
    fun on(event: Any?, listener: Any?): Any = impl.on(event, listener)

    @ScriptFunction
    fun once(event: Any?, listener: Any?): Any = impl.once(event, listener)

    /** [Debugging.off]. zh-CN: 见 [Debugging.off]. */
    @ScriptFunction
    fun off(event: Any? = null, listener: Any? = null) = impl.off(event, listener)

}
