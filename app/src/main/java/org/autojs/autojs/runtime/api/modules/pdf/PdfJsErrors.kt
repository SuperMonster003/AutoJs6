package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.core.plugin.pdf.PdfError
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.mozilla.javascript.Context
import org.mozilla.javascript.EcmaError
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.Function
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptableObject.DONTENUM
import org.mozilla.javascript.ScriptableObject.PERMANENT
import org.mozilla.javascript.ScriptableObject.READONLY
import org.mozilla.javascript.SlotMapOwner
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.WrappedException
import org.mozilla.javascript.ScriptRuntime as RhinoScriptRuntime

/**
 * How a PDF failure reaches JavaScript (3-Paper PDF roadmap P1.3, D38, appendix B.4): every host or plugin failure
 * becomes an instance of the script-visible `PdfError` class (`name`, `code`, `message`, `cause`, plus the Kotlin error
 * as a hidden `javaException`), so `e instanceof pdf.PdfError` and `e.code` work in `catch` and in Promise rejections.
 * `cause` is the text of the underlying failure (a Java exception) when there is one, and absent otherwise. A value
 * thrown by script code stays what it was; a Rhino error is wrapped the way `catch` wraps it. The constructor is defined
 * once per top-level scope from [SOURCE] and cached on the scope (the `epub` precedent).
 * zh-CN: PDF 失败如何到达 JavaScript (3-Paper PDF 路线图 P1.3, D38, 附录 B.4): 宿主或插件的每个失败都成为脚本可见的 `PdfError` 类实例 (`name`, `code`,
 * `message`, `cause`, 外加作为隐藏 `javaException` 的 Kotlin 错误), 因此 `catch` 与 Promise 拒绝里 `e instanceof pdf.PdfError` 和 `e.code` 都可用.
 * 存在底层失败 (Java 异常) 时 `cause` 是它的文本, 否则不存在. 脚本代码抛出的值保持原样; Rhino 错误按 `catch` 的方式包装. 构造器按顶层作用域从 [SOURCE]
 * 定义一次并缓存在作用域上 (沿用 `epub` 的做法).
 */
internal object PdfJsErrors {

    const val NAME = "PdfError"

    private val constructorKey = Any()

    private const val SOURCE = """(function () {
    function PdfError(message, code, cause) {
        if (!(this instanceof PdfError)) {
            return new PdfError(message, code, cause);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL' : String(code);
        if (cause !== undefined) {
            Object.defineProperty(this, 'cause', { value: cause, writable: true, configurable: true, enumerable: false });
        }
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    PdfError.prototype = Object.create(Error.prototype, {
        constructor: { value: PdfError, writable: true, configurable: true },
        name: { value: 'PdfError', writable: true, configurable: true },
        toString: {
            value: function () { return this.name + ' [' + this.code + ']: ' + this.message; },
            writable: true,
            configurable: true
        }
    });
    return PdfError;
})()"""

    /** The `PdfError` constructor of [scope], created on first use. zh-CN: [scope] 的 `PdfError` 构造器, 首次使用时创建. */
    fun constructor(cx: Context, scope: VarScope): Function {
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(constructorKey) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, SOURCE, "pdf-error.js", 1, null) as Function
        return holder?.associateValue(constructorKey, created) as? Function ?: created
    }

    fun constructor(scriptRuntime: ScriptRuntime): Function =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> constructor(cx, scriptRuntime.topLevelScope) }

    /** An instance for [error]; [javaException] rides along hidden, its cause as `cause`. zh-CN: [error] 的实例; [javaException] 隐藏随行, 其原因作为 `cause`. */
    fun newPdfError(cx: Context, scope: VarScope, error: PdfError, javaException: Throwable?): Scriptable {
        val args = causeOf(javaException)?.let { arrayOf<Any?>(error.message, error.code, it) } ?: arrayOf<Any?>(error.message, error.code)
        val instance = constructor(cx, scope).construct(cx, scope, args)
        if (javaException != null) {
            ScriptableObject.defineProperty(instance, "javaException", Context.javaToJS(javaException, scope), DONTENUM or READONLY or PERMANENT)
        }
        return instance
    }

    /**
     * The text of the failure under [error]: the cause of a [PdfPluginException], or [error] itself when it is a foreign
     * exception the mapper translated; null when there is none.
     * zh-CN: [error] 之下的失败文本: [PdfPluginException] 的原因, 或者被映射器转换的外来异常本身; 没有时为 null.
     */
    fun causeOf(error: Throwable?): String? = when (error) {
        null -> null
        is PdfPluginException -> error.cause?.let(::describe)
        else -> describe(error)
    }

    private fun describe(error: Throwable): String =
        PdfErrorMapper.truncate("${error.javaClass.simpleName}: ${error.message.orEmpty()}".trimEnd(' ', ':'), 1024)

    /** The JavaScript value [error] is delivered as. zh-CN: [error] 交给 JavaScript 时的值. */
    fun toJs(cx: Context, scope: VarScope, error: Throwable): Any? = when (error) {
        is JavaScriptException -> error.value
        // Argument guards of the host raise this Rhino error; scripts expect a PdfError with INVALID_ARGUMENT.
        // zh-CN: 宿主的参数守卫抛出这个 Rhino 错误; 脚本期望带 INVALID_ARGUMENT 的 PdfError.
        is WrappedIllegalArgumentException -> newPdfError(cx, scope, PdfErrorMapper.normalize(PdfErrorCodes.INVALID_ARGUMENT, error.details()), null)
        is EcmaError, is WrappedException, is EvaluatorException -> RhinoScriptRuntime.wrapException(error, scope, cx)
        is RhinoException -> newPdfError(cx, scope, PdfErrorMapper.normalize(null, error.details()), error)
        is PdfPluginException -> newPdfError(cx, scope, error.error, error)
        else -> newPdfError(cx, scope, PdfErrorMapper.fromThrowable(error, PdfErrorMapper.Phase.CALL), error)
    }

    fun toJs(scriptRuntime: ScriptRuntime, error: Throwable): Any? =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> toJs(cx, scriptRuntime.topLevelScope, error) }

    /** The exception that throws [toJs] of [error] into the calling script. zh-CN: 把 [error] 的 [toJs] 抛给调用脚本的异常. */
    fun jsException(cx: Context, scope: VarScope, error: Throwable): JavaScriptException {
        if (error is JavaScriptException) return error
        val linep = intArrayOf(0)
        val sourceName = Context.getSourcePositionFromStack(linep)
        return JavaScriptException(toJs(cx, scope, error), sourceName, linep[0])
    }

    /** Throws [error] into the calling script. zh-CN: 把 [error] 抛给调用脚本. */
    fun throwInto(scriptRuntime: ScriptRuntime, error: Throwable): Nothing {
        if (error is JavaScriptException) throw error
        throw RhinoUtils.withRhinoContext(scriptRuntime) { cx -> jsException(cx, scriptRuntime.topLevelScope, error) }
    }

    /** A host-side failure with [code] as the script sees it. zh-CN: 脚本眼中带 [code] 的宿主侧失败. */
    fun failure(code: String, message: String): PdfPluginException = PdfErrorMapper.failure(code, message)
}
