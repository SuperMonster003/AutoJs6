package org.autojs.autojs.core.debug

import org.mozilla.javascript.Context
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Script
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.debug.Debugger

/**
 * Runs script code for the debugger (conditions, log points, evaluations; P1.3 / P1.5) without the debugger on the Context
 * and with a time limit. The context factories call [observe] from `observeInstructionCount`, which ends the code past its
 * deadline with [DebugEvalTimeoutException]; a JavaScript `catch` does not catch it, `finally` blocks still run.
 * While the code runs, the debugger data slot of the Context holds its [Run] in place of the removed debugger's data, so the
 * check needs no thread-local lookup; the clock is first read at the first check, so code that ends within one observation
 * interval (a short condition) reads no clock at all. On a debuggable build a thread-local lookup and a clock read cost about
 * 0.3 us each (G8441), as much as a short condition itself.
 * zh-CN: 不挂调试器且有时限地为调试器运行脚本代码 (条件, 日志点, 求值; P1.3 / P1.5). Context 工厂在 `observeInstructionCount` 中调用 [observe], 超过截止时间的
 * 代码以 [DebugEvalTimeoutException] 结束; JavaScript 的 `catch` 不会捕获它, `finally` 块照常执行. 代码运行期间, Context 的调试器数据位放的是它的 [Run]
 * (代替被暂时去掉的调试器的数据), 检查因此不需要查线程局部变量; 时钟在第一次检查时才读, 一个观察间隔内就结束的代码 (短条件) 完全不读时钟. 可调试构建中一次线程局部
 * 变量查找与一次读时钟各约 0.3 us (G8441), 与一个短条件本身相当.
 */
object DebugEvalGuard {

    /**
     * One guarded run: the time limit, the deadline once known (`System.nanoTime`, 0 before the first check), and the debugger
     * and its data to put back.
     * zh-CN: 一次受保护的运行: 时限, 已知后的截止时间 (`System.nanoTime`, 首次检查前为 0), 以及要放回的调试器与其数据.
     */
    class Run @PublishedApi internal constructor(
        @JvmField internal val limitNanos: Long,
        @JvmField @PublishedApi internal val debugger: Debugger?,
        @JvmField @PublishedApi internal val data: Any?,
    ) {
        @JvmField
        internal var deadline = 0L
    }

    /** Called by the context factories every few thousand instructions. zh-CN: 由 Context 工厂每隔数千条指令调用一次. */
    @JvmStatic
    fun observe(cx: Context) {
        val run = cx.debuggerContextData as? Run ?: return
        val now = System.nanoTime()
        if (run.deadline == 0L) run.deadline = now + run.limitNanos else if (now - run.deadline > 0) throw DebugEvalTimeoutException()
    }

    /** Runs [block] without the debugger of [cx] and with a time limit of [timeoutMillis]. zh-CN: 不挂 [cx] 的调试器, 以 [timeoutMillis] 为时限运行 [block]. */
    inline fun <T> run(cx: Context, timeoutMillis: Long, block: () -> T): T {
        val run = enter(cx, timeoutMillis)
        try {
            return block()
        } finally {
            cx.setDebugger(run.debugger, run.data)
        }
    }

    @PublishedApi
    internal fun enter(cx: Context, timeoutMillis: Long): Run {
        val debugger = cx.debugger
        val data = cx.debuggerContextData
        val run = Run(timeoutMillis * 1_000_000L, debugger, data)
        // A nested run keeps the earlier deadline of the outer one; only nesting reads the clock here.
        // zh-CN: 嵌套的运行沿用外层更早的截止时间; 只有嵌套时才在这里读时钟.
        if (data is Run) {
            val now = System.nanoTime()
            if (data.deadline == 0L) data.deadline = now + data.limitNanos
            val own = now + run.limitNanos
            run.deadline = if (data.deadline - own < 0) data.deadline else own
        }
        cx.setDebugger(null, run)
        return run
    }

}

/** The evaluation ran past its deadline. zh-CN: 求值超过了时限. */
class DebugEvalTimeoutException : RuntimeException("timeout")

/**
 * Runs script code for the debugger in a stopped or running frame: without the debugger on the Context (no frames, no
 * breakpoints, no exception stops inside), with a deadline.
 * zh-CN: 在已停下或正在运行的帧中为调试器运行脚本代码: Context 上暂时没有调试器 (内部不建帧, 不命中断点, 不因异常停下), 并有时限.
 */
internal object DebugEvaluator {

    /** The deadline of a condition or a log point. zh-CN: 条件或日志点的时限. */
    const val BREAKPOINT_TIMEOUT_MILLIS = 5_000L

    inline fun <T> withoutDebugger(cx: Context, timeoutMillis: Long, block: () -> T): T = DebugEvalGuard.run(cx, timeoutMillis, block)

    /** Compiles an expression (already checked for syntax). zh-CN: 编译表达式 (语法已检查过). */
    fun compileExpression(cx: Context, expression: String, name: String): Script =
        cx.compileString(Breakpoint.expressionSource(expression), name, 0, null)

    fun exec(cx: Context, script: Script, frame: DebugStackFrame): Any? {
        val scope = frame.evalScope(cx) ?: throw IllegalStateException("no scope")
        return script.exec(cx, scope, frame.thisObj)
    }

    /** A short message for an error of script code run by the debugger. zh-CN: 调试器运行的脚本代码出错时的简短信息. */
    fun messageOf(e: Throwable): String = when (e) {
        is DebugEvalTimeoutException -> "timeout"
        is RhinoException -> e.details() ?: e.toString()
        else -> e.toString()
    }

    /** Whether [e] must not be turned into an evaluation error (the script is being stopped). zh-CN: [e] 是否不能转为求值错误 (脚本正在被停止). */
    fun mustPropagate(e: Throwable) = e is org.autojs.autojs.runtime.exception.ScriptInterruptedException

    fun toBoolean(value: Any?) = ScriptRuntime.toBoolean(value)

}
