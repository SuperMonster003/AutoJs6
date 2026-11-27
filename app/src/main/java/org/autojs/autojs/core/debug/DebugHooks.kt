package org.autojs.autojs.core.debug

import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.rhino.AutoJsContext
import org.mozilla.javascript.Context
import java.util.function.BooleanSupplier

/**
 * The debug target of one execution as the code shared with packaged applications holds it (docs/inrt-slim/ROADMAP.md
 * P6.19, D48): [RhinoJavaScriptEngine.debugTarget] and the console of the execution keep it, the hooks of [DebugHooks] get
 * it back. Only the debug core of the app flavor makes one (3-Probe Debugger P1.1); a packaged application has none (D14).
 * zh-CN: 打包应用与宿主共用的代码所持有的一个执行的调试目标 (docs/inrt-slim/ROADMAP.md P6.19, D48): 由 [RhinoJavaScriptEngine.debugTarget] 与执行的控制台持有,
 * 再交回 [DebugHooks] 的钩子. 只有 app 风味的调试核心创建它 (3-Probe Debugger P1.1); 打包应用中没有 (D14).
 */
interface ScriptDebugTarget

/**
 * The debugging request an execution carries in its config ([ExecutionConfig.debugRequest]) to the debugger, which takes it
 * when the execution starts ([DebugHooks.startExecution]). Only the debug core of the app flavor makes one.
 * zh-CN: 执行在其配置中携带给调试器的调试请求 ([ExecutionConfig.debugRequest]), 执行启动时由调试器取走 ([DebugHooks.startExecution]). 只有 app 风味的调试核心创建它.
 */
interface ScriptDebugRequest

/**
 * What the `debugging` module of a script reads from the debug target of its own execution (3-Probe Debugger P2.5): it never
 * controls the target. See [org.autojs.autojs.runtime.api.modules.debugging.Debugging].
 * zh-CN: 脚本的 `debugging` 模块从其自身执行的调试目标读取的内容 (3-Probe Debugger P2.5): 从不控制目标. 见
 * [org.autojs.autojs.runtime.api.modules.debugging.Debugging].
 */
interface ScriptDebuggee {

    /** Whether a frontend is attached. zh-CN: 是否有前端附加. */
    val isAttached: Boolean

    /**
     * Waits until a frontend has attached and ended its configuration, at most [timeout] milliseconds (null: no limit);
     * whether a frontend is attached when the wait ends.
     * zh-CN: 等待前端附加并结束配置, 最多 [timeout] 毫秒 (null 为不限); 返回等待结束时是否有前端附加.
     */
    fun waitForAttach(timeout: Long?): Boolean

    /** Stops on the current line of [cx] like a `debugger` statement while a frontend is attached. zh-CN: 有前端附加时像 `debugger` 语句一样在 [cx] 的当前行停下. */
    fun breakpoint(cx: Context)

    /**
     * Tells [sink] the events of the target (`attach` / `detach` / `pause` / `resume` with their values) until the result is
     * closed.
     * zh-CN: 把目标的事件 (`attach` / `detach` / `pause` / `resume` 及其值) 告诉 [sink], 直到结果被关闭.
     */
    fun watch(sink: (event: String, values: Map<String, Any?>?) -> Unit): AutoCloseable

}

/**
 * The hooks through which the script engines, the Context factories, the console and the `debugging` module reach the
 * debugger (docs/inrt-slim/ROADMAP.md S2, P6.19, D48). The shared source set holds only [Delegate], whose defaults
 * ([PACKAGED_APP]) are what a packaged application does: it is never debugged (3-Probe Debugger D14), so every hook does
 * nothing and an execution starts at once. The app flavor registers the debug core at start-up ([register], called from
 * `FlavorRegistrations`), so no class of the debug core is referenced from the main source set.
 *
 * The callers read one field before they call a hook on the paths that run for every binding of an engine or every few
 * thousand instructions (the debug target of the engine, the debugger or the debugger data of the Context): with debugging
 * off, those paths cost what they did before the hooks.
 *
 * zh-CN: 脚本引擎, Context 工厂, 控制台与 `debugging` 模块访问调试器所经的钩子 (docs/inrt-slim/ROADMAP.md S2, P6.19, D48). 共用源集只有 [Delegate],
 * 其默认值 ([PACKAGED_APP]) 即打包应用的行为: 打包应用从不被调试 (3-Probe Debugger D14), 所以每个钩子都什么也不做, 执行立即启动. app 风味在启动时注册
 * 调试核心 ([register], 由 `FlavorRegistrations` 调用), 因此 main 源集不引用调试核心的任何类.
 *
 * 在引擎每次绑定或每隔数千条指令都会运行的路径上, 调用方先读一个字段 (引擎的调试目标, Context 的调试器或调试器数据) 再调用钩子: 调试关闭时这些路径的开销与加入钩子之前相同.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
object DebugHooks {

    interface Delegate {

        /**
         * Starts [execution] whose config carried [request] (already taken from the config): may hold the start and call
         * [notStarted] when it never comes. Returns whether the execution counts as started.
         * zh-CN: 启动其配置携带了 [request] 的 [execution] (请求已从配置中取走): 可能持有该启动, 并在最终没有启动时调用 [notStarted]. 返回执行是否算作已启动.
         */
        fun startExecution(execution: ScriptExecution, request: ScriptDebugRequest, start: BooleanSupplier, notStarted: Runnable): Boolean = start.asBoolean

        /**
         * Marks [config] as the config of a child script started by the execution of [parent] (`engines.execScript` /
         * `execScriptFile`). Returns [config].
         * zh-CN: 把 [config] 标记为由 [parent] 的执行启动的子脚本的配置 (`engines.execScript` / `execScriptFile`). 返回 [config].
         */
        fun markChild(parent: ScriptDebugTarget, config: ExecutionConfig): ExecutionConfig = config

        /**
         * Marks [config] as the config of a child script started by the execution whose runtime execution id is [parentKey]
         * when a Node.js debug launch bound a parent to it (3-Probe Q99 B). Returns [config].
         * zh-CN: Node.js 调试启动为运行时执行 id 为 [parentKey] 的执行绑定了父方时 (3-Probe Q99 B), 把 [config] 标记为该执行启动的子脚本的配置. 返回 [config].
         */
        fun markExternalChild(parentKey: String?, config: ExecutionConfig): ExecutionConfig = config

        /** [target] gets [cx], a Context of the current thread its engine was bound to. zh-CN: [target] 得到其引擎绑定到的当前线程 Context [cx]. */
        fun install(target: ScriptDebugTarget, cx: Context) = Unit

        /** No debugged engine is bound to [cx], which carries a debugger. zh-CN: [cx] 挂着调试器, 但没有被调试的引擎绑定到它. */
        fun onBindingCleared(cx: Context) = Unit

        /** [thread] runs no code of the execution of [target] any more. zh-CN: [thread] 已不再运行 [target] 所属执行的代码. */
        fun threadLeft(target: ScriptDebugTarget, thread: Thread) = Unit

        /** The engine of [target] ended (it is no longer on the engine). zh-CN: [target] 的引擎已结束 (已从引擎上取下). */
        fun targetEnded(target: ScriptDebugTarget) = Unit

        /** The microtask checkpoint of [cx], which carries a debugger, found [reason] rejected with no handler. zh-CN: 挂着调试器的 [cx] 的微任务检查点发现 [reason] 被拒绝且无人处理. */
        fun onUnhandledRejection(cx: Context, reason: Any?) = Unit

        /** The instruction observer of [cx], which carries debugger data. zh-CN: 挂着调试器数据的 [cx] 的指令观察. */
        fun observeInstructions(cx: Context) = Unit

        /** [text] printed at [level] by the console of the execution of [target]. zh-CN: [target] 所属执行的控制台以 [level] 打印了 [text]. */
        fun consoleOutput(target: ScriptDebugTarget, level: Int, text: CharSequence) = Unit

        /** What the `debugging` module of the execution of [target] reads; null once the target has ended. zh-CN: [target] 所属执行的 `debugging` 模块读取的内容; 目标结束后为 null. */
        fun debuggee(target: ScriptDebugTarget): ScriptDebuggee? = null

        /** Whether the debugger holds the UI thread stopped now (3-Probe P1.8). zh-CN: 调试器当前是否让界面线程停着 (3-Probe P1.8). */
        val isUiThreadPaused: Boolean
            get() = false

    }

    /** A packaged application: never debugged (3-Probe D14). zh-CN: 打包应用: 从不被调试 (3-Probe D14). */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered debugger, [PACKAGED_APP] in a packaged application. zh-CN: 已注册的调试器, 打包应用中为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by the app flavor with the debug core. zh-CN: 由 app 风味以调试核心调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

    // The entries below read the field of their caller first; with debugging off none of them reaches the delegate.
    // zh-CN: 以下入口先读调用方的字段; 调试关闭时都不会到达委托.

    /**
     * Starts [execution] (called by [org.autojs.autojs.engine.ScriptEngineService] for every execution, 3-Probe P1.7): runs
     * [start] at once unless the config carries a debugging request; that one goes to the debugger with [notStarted].
     * Returns whether the execution counts as started.
     * zh-CN: 启动 [execution] (由 [org.autojs.autojs.engine.ScriptEngineService] 对每个执行调用, 3-Probe P1.7): 配置不带调试请求时立即运行 [start];
     * 带请求时连同 [notStarted] 交给调试器. 返回执行是否算作已启动.
     */
    @JvmStatic
    fun startExecution(execution: ScriptExecution, start: BooleanSupplier, notStarted: Runnable): Boolean {
        val config: ExecutionConfig? = execution.config
        val request = config?.debugRequest ?: return start.asBoolean
        config.debugRequest = null
        return current.startExecution(execution, request, start, notStarted)
    }

    /**
     * Marks [config] as the config of a child script started by [engine] when that engine is debugged (3-Probe P1.7, D19);
     * otherwise reads one field. Returns [config].
     * zh-CN: [engine] 被调试时, 把 [config] 标记为由它启动的子脚本的配置 (3-Probe P1.7, D19); 否则只读一个字段. 返回 [config].
     */
    @JvmStatic
    fun markChild(engine: Any?, config: ExecutionConfig): ExecutionConfig {
        val parent = (engine as? RhinoJavaScriptEngine)?.debugTarget ?: return config
        return current.markChild(parent, config)
    }

    /** See [Delegate.markExternalChild]. zh-CN: 见 [Delegate.markExternalChild]. */
    @JvmStatic
    fun markExternalChild(parentKey: String?, config: ExecutionConfig): ExecutionConfig = current.markExternalChild(parentKey, config)

    /** [engine] was bound to [cx], a Context of the current thread. zh-CN: [engine] 绑定到当前线程的 Context [cx]. */
    internal fun onBindingInstalled(engine: RhinoJavaScriptEngine, cx: Context) {
        val target = engine.debugTarget
        if (target != null) current.install(target, cx) else if (cx.debugger != null) current.onBindingCleared(cx)
    }

    /** No engine is bound to [cx] any more. zh-CN: [cx] 已不绑定任何引擎. */
    internal fun onBindingCleared(cx: Context) {
        if (cx.debugger != null) current.onBindingCleared(cx)
    }

    /** The top call that [engine] owned for a while ended on [thread], which runs no engine now. zh-CN: [engine] 临时持有的顶层调用在 [thread] 上结束, 该线程已不运行任何引擎. */
    internal fun onThreadLeft(engine: RhinoJavaScriptEngine, thread: Thread) {
        val target = engine.debugTarget ?: return
        current.threadLeft(target, thread)
    }

    /** [cx] is no longer entered on its thread. zh-CN: [cx] 已在其线程上退出. */
    internal fun onContextReleased(cx: Context) {
        val autoJs = cx as? AutoJsContext ?: return
        val target = autoJs.rhinoJavaScriptEngine?.debugTarget ?: return
        current.threadLeft(target, autoJs.thread)
    }

    /** See [Delegate.onUnhandledRejection]; only called for unhandled rejections. zh-CN: 见 [Delegate.onUnhandledRejection]; 只在有未处理的拒绝时调用. */
    internal fun onUnhandledRejection(cx: Context, reason: Any?) {
        if (cx.debugger != null) current.onUnhandledRejection(cx, reason)
    }

    /** [engine] ended: its target ends. zh-CN: [engine] 已结束: 其目标随之结束. */
    internal fun onEngineDestroyed(engine: RhinoJavaScriptEngine) {
        val target = engine.debugTarget ?: return
        engine.debugTarget = null
        current.targetEnded(target)
    }

    /** Called by the Context factories every few thousand instructions. zh-CN: 由 Context 工厂每隔数千条指令调用一次. */
    @JvmStatic
    fun observeInstructions(cx: Context) {
        if (cx.debuggerContextData != null) current.observeInstructions(cx)
    }

    /** See [Delegate.isUiThreadPaused]. zh-CN: 见 [Delegate.isUiThreadPaused]. */
    @JvmStatic
    val isUiThreadPaused: Boolean
        get() = current.isUiThreadPaused

}
