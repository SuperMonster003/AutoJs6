package org.autojs.autojs.core.debug

import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContinuationPending
import org.mozilla.javascript.EcmaError
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.NativeError
import org.mozilla.javascript.NativeGenerator
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.WrappedException
import org.mozilla.javascript.Wrapper
import java.lang.ref.WeakReference

/**
 * The exception breakpoint filters (DAP `exceptionBreakpointFilters`, P1.4). [key] is the filter id of the DAP adapter.
 * zh-CN: 异常断点过滤器 (DAP `exceptionBreakpointFilters`, P1.4). [key] 为 DAP 适配器使用的过滤器 id.
 */
enum class ExceptionFilter(val key: String) {
    /** Every exception, where it is thrown. zh-CN: 全部异常, 停在抛出点. */
    ALL("all"),

    /**
     * An exception that no JavaScript handler catches (T53 - T55), where it is thrown; the outermost frame that exits by it
     * and an unhandled rejection stop for one that was not stopped where it was thrown.
     * zh-CN: 没有 JavaScript 处理器捕获的异常 (T53 - T55), 停在抛出点; 抛出点没停过的, 由最外层帧因它退出与未处理的拒绝兜底停下.
     */
    UNCAUGHT("uncaught"),
}

/**
 * Where an exception stop happened (P1.4). zh-CN: 异常停下的位置 (P1.4).
 */
enum class ExceptionStopKind(val key: String) {
    /** Where it was thrown. zh-CN: 抛出点. */
    THROWN("thrown"),

    /** At the call in user code that the exception of an internal source left (justMyCode). zh-CN: 内部源的异常离开时所在的用户代码调用处 (justMyCode). */
    USER_FRAME("user_frame"),

    /** At the outermost frame that it leaves (fallback). zh-CN: 它离开的最外层帧 (兜底). */
    OUTERMOST_FRAME("outermost_frame"),

    /** At the microtask checkpoint that found the rejection unhandled, with no frame (fallback). zh-CN: 发现拒绝未处理的微任务检查点, 无帧 (兜底). */
    UNHANDLED_REJECTION("unhandled_rejection"),
}

/**
 * The exception of a stop (DAP `exceptionInfo`, P1.4). [typeName] is the JavaScript error name (`TypeError`), the type of a
 * thrown value that is not an object (`string`), or the simple name of a Java exception; [javaClassName] is the class of a
 * Java exception, also when it reached JavaScript wrapped in an error. [stackTrace] has a line `at <function> (<source>:<line>)`
 * per frame, innermost first, with normalized source names. [uncaught] is true when no JavaScript handler catches it (the
 * prediction at the throw, or a fallback).
 * zh-CN: 停下时的异常 (DAP `exceptionInfo`, P1.4). [typeName] 为 JavaScript 错误名 (`TypeError`), 非对象抛出值的类型 (`string`), 或 Java 异常的简单类名;
 * [javaClassName] 为 Java 异常的类名, 被包装成错误后到达 JavaScript 时也给出. [stackTrace] 每帧一行 `at <函数> (<源>:<行>)`, 最内层在前, 源名已规范化.
 * [uncaught] 为 true 表示没有 JavaScript 处理器捕获它 (抛出时的预测, 或兜底).
 */
data class DebugExceptionDetails(
    val typeName: String,
    val message: String,
    val javaClassName: String?,
    val stackTrace: String,
    val uncaught: Boolean,
    val filter: ExceptionFilter,
    val stopKind: ExceptionStopKind,
) {
    /** `TypeError: message`, or the type alone when the message is empty. zh-CN: `TypeError: message`, 消息为空时只有类型. */
    val description: String get() = if (message.isEmpty()) typeName else "$typeName: $message"
}

/**
 * One exception seen by the exception breakpoints of a target, kept weakly by its keys (P1.4): the throwable, the value it
 * throws, and the throwable an error object was made from. A rethrow at `finally`, the next dispatch after a Java frame and an
 * `await` of the rejection find it again, so one exception is judged and stops once (T55).
 * zh-CN: 目标的异常断点见过的一个异常, 按其键弱引用保存 (P1.4): 异常对象本身, 它抛出的值, 以及错误对象所由来的异常. finally 重抛, 跨过 Java 帧后的再次分派,
 * 对拒绝的 `await` 都能再次找到它, 因此同一异常只判断一次, 只停一次 (T55).
 */
internal class SeenException(keys: List<Any>, val willBeCaught: Boolean, val stackTrace: String, val sourceName: String, val line: Int) {

    private val keys = keys.map { WeakReference(it) }

    @Volatile
    var stopped = false

    fun matches(candidates: List<Any>) = keys.any { ref -> ref.get()?.let { key -> candidates.any { it === key } } == true }

    val isCleared get() = keys.all { it.get() == null }

}

/**
 * The deferred stop of an exception thrown in an internal source with justMyCode (D20): it stops when the exception leaves for a
 * frame of user code. It holds the exception only weakly, through [seen]. Only the thread of the frames reads and writes it.
 * zh-CN: justMyCode (D20) 下内部源中抛出的异常的延后停下: 异常离开到用户代码帧时才停. 只经 [seen] 弱引用该异常. 只有帧所在线程读写.
 */
internal class DeferredException(val seen: SeenException, val filter: ExceptionFilter)

internal object DebugExceptions {

    // Kept small: a lookup compares identities. zh-CN: 保持较小: 查找按同一性逐个比较.
    const val MAX_SEEN = 32

    /**
     * Engine control flow that is not an error (T45), and the end of a script or of an evaluation.
     * zh-CN: 不是错误的引擎控制流 (T45), 以及脚本或求值的结束.
     */
    fun isControlFlow(ex: Throwable) = ex is ContinuationPending ||
            ex is NativeGenerator.GeneratorClosedException ||
            ex is ScriptInterruptedException ||
            ex is DebugEvalTimeoutException

    /**
     * The identities of an exception: the throwable, the object a `throw` threw, and the throwable an error object was made
     * from (`rhinoException` of `ScriptRuntime.wrapException`, as a rejection carries).
     * zh-CN: 异常的同一性键: 异常对象, `throw` 抛出的对象, 以及错误对象所由来的异常 (`ScriptRuntime.wrapException` 的 `rhinoException`, 拒绝携带的就是它).
     */
    fun keysOf(ex: Throwable?, value: Any? = (ex as? JavaScriptException)?.value): List<Any> {
        val keys = ArrayList<Any>(3)
        ex?.let { keys += it }
        if (value is Scriptable) {
            keys += value
            origin(value)?.let { keys += it }
        }
        return keys
    }

    // The throwable an error object made from a Rhino exception keeps (a plain data property, no script runs).
    // zh-CN: 由 Rhino 异常生成的错误对象保存的原异常 (普通数据属性, 不运行脚本).
    private fun origin(value: Scriptable): Throwable? {
        if (value !is NativeError) return null
        val wrapped = runCatching { ScriptableObject.getProperty(value, "rhinoException") }.getOrNull()
        return (wrapped as? Wrapper)?.unwrap() as? Throwable
    }

    private fun javaException(value: Scriptable): Throwable? {
        if (value !is NativeError) return null
        val wrapped = runCatching { ScriptableObject.getProperty(value, "javaException") }.getOrNull()
        return (wrapped as? Wrapper)?.unwrap() as? Throwable
    }

    /**
     * The normalized `fileName` and the `lineNumber` of an error object: its own properties when both are set, else where the
     * error was made (the first script frame of its stack provider), else whatever of the two is set (null and 0 for none).
     * zh-CN: 错误对象的 `fileName` (已规范化) 与 `lineNumber`: 两者都有时取其自身属性, 否则取错误的创建处 (其栈提供者的第一个脚本帧), 再否则取已有的部分 (都没有时为 null 与 0).
     */
    fun locationOf(value: Any?): Pair<String?, Int> {
        if (value !is NativeError) return null to 0
        val file = runCatching { ScriptableObject.getProperty(value, "fileName") }.getOrNull()
        val line = runCatching { ScriptableObject.getProperty(value, "lineNumber") }.getOrNull()
        val name = (file as? CharSequence)?.toString()?.takeIf { it.isNotEmpty() }?.let(DebugSourceNames::normalize)
        val number = (line as? Number)?.toInt() ?: 0
        if (name != null && number > 0) return name to number
        // The fork sets the two properties only from the arguments of the constructor; where the error was made is kept by
        // its stack provider (the exception that the `stack` property is made from), a private field read by reflection.
        // zh-CN: fork 只按构造参数设置这两个属性; 错误的创建处保存在其栈提供者 (生成 `stack` 属性的异常) 中, 这是私有字段, 用反射读取.
        val made = runCatching { (stackProvider?.get(value) as? RhinoException)?.scriptStack?.firstOrNull() }.getOrNull() ?: return name to number
        val madeName = made.fileName?.takeIf { it.isNotEmpty() }?.let(DebugSourceNames::normalize)
        return if (madeName != null && made.lineNumber > 0) madeName to made.lineNumber else name to number
    }

    private val stackProvider: java.lang.reflect.Field? = runCatching {
        NativeError::class.java.getDeclaredField("stackProvider").apply { isAccessible = true }
    }.getOrNull()

    /** One line per frame, innermost first. zh-CN: 每帧一行, 最内层在前. */
    fun stackOf(frames: List<DebugStackFrame>): String = buildString {
        for (i in frames.indices.reversed()) {
            val frame = frames[i]
            if (isNotEmpty()) append('\n')
            append("    at ").append(frame.functionName).append(" (").append(frame.sourceName).append(':').append(frame.shownLine).append(')')
        }
    }

    // The script stack of a Rhino exception, when no frame of it was seen. zh-CN: 没见过其帧时, 用 Rhino 异常自带的脚本栈.
    private fun stackOf(ex: RhinoException): String = runCatching {
        ex.scriptStack.joinToString("\n") {
            "    at ${it.functionName?.takeIf { name -> name.isNotEmpty() } ?: DebugStackFrame.ANONYMOUS} (${DebugSourceNames.normalize(it.fileName ?: "")}:${it.lineNumber})"
        }
    }.getOrDefault("")

    /**
     * The details of [ex] (or of the rejected [value] when [ex] is null), read on the thread of the exception with the debugger
     * of the Context off: a getter of `name` or `message` may run script code.
     * zh-CN: [ex] 的详情 (或 [ex] 为 null 时被拒绝的 [value]), 在异常所在线程上读取, 读取期间 Context 的调试器关闭: `name` 或 `message` 的 getter 可能运行脚本代码.
     */
    fun details(
        cx: Context,
        ex: Throwable?,
        value: Any?,
        stackTrace: String?,
        uncaught: Boolean,
        filter: ExceptionFilter,
        stopKind: ExceptionStopKind,
    ): DebugExceptionDetails {
        var typeName: String
        var message: String
        var javaClass: Throwable? = null
        val thrown = if (ex is JavaScriptException) ex.value else if (ex == null) value else null
        when {
            ex is WrappedException -> {
                javaClass = ex.wrappedException
                typeName = javaClass.javaClass.simpleName
                message = javaClass.message ?: ""
            }
            ex is EcmaError -> {
                typeName = ex.name
                message = ex.errorMessage ?: ""
            }
            ex is EvaluatorException -> {
                typeName = "SyntaxError"
                message = ex.details() ?: ""
            }
            ex != null && ex !is JavaScriptException -> {
                javaClass = ex
                typeName = ex.javaClass.simpleName
                message = ex.message ?: ""
            }
            thrown is Scriptable -> {
                typeName = "Error"
                message = ""
                try {
                    DebugEvaluator.withoutDebugger(cx, DebugEvaluator.BREAKPOINT_TIMEOUT_MILLIS) {
                        val name = ScriptableObject.getProperty(thrown, "name")
                        typeName = if (name is CharSequence && name.isNotEmpty()) name.toString() else thrown.className ?: "Object"
                        val text = ScriptableObject.getProperty(thrown, "message")
                        message = if (text == Scriptable.NOT_FOUND || text == Undefined.instance) {
                            if (thrown is NativeError) "" else DebugValueFormatter.display(thrown)
                        } else {
                            DebugValueFormatter.display(text)
                        }
                    }
                } catch (e: RuntimeException) {
                    if (DebugEvaluator.mustPropagate(e)) throw e
                }
                javaClass = javaException(thrown)
            }
            else -> {
                typeName = typeOf(thrown)
                message = DebugValueFormatter.display(thrown)
            }
        }
        val stack = stackTrace?.takeIf { it.isNotEmpty() }
            ?: (ex as? RhinoException)?.let(::stackOf)
            ?: (thrown as? Scriptable)?.let { origin(it) as? RhinoException }?.let(::stackOf)
            ?: ""
        return DebugExceptionDetails(
            typeName = typeName,
            message = DebugValueFormatter.cut(message, DebugValueFormatter.MAX_TEXT),
            javaClassName = javaClass?.javaClass?.name,
            stackTrace = stack,
            uncaught = uncaught,
            filter = filter,
            stopKind = stopKind,
        )
    }

    private fun typeOf(value: Any?) = when (value) {
        null -> "null"
        Undefined.instance -> "undefined"
        is CharSequence -> "string"
        is Number -> "number"
        is Boolean -> "boolean"
        else -> value.javaClass.simpleName
    }

}
