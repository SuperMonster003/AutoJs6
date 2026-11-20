package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs.runtime.api.xlsx.xlsxErrorOf
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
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
 * How an XLSX failure reaches JavaScript (3-Tally Sheet roadmap P1.3, D42, appendix B.6): every host or plugin failure
 * becomes an instance of the script-visible `XlsxError` class (`name`, `code`, `message`, and `cause` / `sheet` / `ref`
 * when known, `maxScale` on a render beyond the ceilings (Q228 (a)), plus the Kotlin error as a hidden `javaException`), so
 * `e instanceof xlsx.XlsxError` and `e.code` work in `catch` and in Promise rejections. A value thrown by script code (an
 * `eachRow` callback, say) stays what it was; a Rhino error is wrapped the way `catch` wraps it. The constructor is
 * defined once per top-level scope and cached on the scope.
 * zh-CN: XLSX 失败如何到达 JavaScript (3-Tally Sheet 路线图 P1.3, D42, 附录 B.6): 宿主或插件的每个失败都成为脚本可见的 `XlsxError` 类实例 (`name`,
 * `code`, `message`, 已知时还有 `cause` / `sheet` / `ref`, 超出上限的渲染另有 `maxScale` (Q228 (a)), 外加作为隐藏 `javaException` 的 Kotlin 错误),
 * 因此 `catch` 与 Promise 拒绝里
 * `e instanceof xlsx.XlsxError` 和 `e.code` 都可用. 脚本代码抛出的值 (例如 `eachRow` 回调) 保持原样; Rhino 错误按 `catch` 的方式包装.
 * 构造器按顶层作用域定义一次并缓存在作用域上.
 */
internal object XlsxJsErrors {

    const val NAME = "XlsxError"

    private val constructorKey = Any()

    private const val SOURCE = """(function () {
    function XlsxError(message, code) {
        if (!(this instanceof XlsxError)) {
            return new XlsxError(message, code);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL' : String(code);
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    XlsxError.prototype = Object.create(Error.prototype, {
        constructor: { value: XlsxError, writable: true, configurable: true },
        name: { value: 'XlsxError', writable: true, configurable: true },
        toString: {
            value: function () { return this.name + ' [' + this.code + ']: ' + this.message; },
            writable: true,
            configurable: true
        }
    });
    return XlsxError;
})()"""

    /** The `XlsxError` constructor of [scope], created on first use. zh-CN: [scope] 的 `XlsxError` 构造器, 首次使用时创建. */
    fun constructor(cx: Context, scope: VarScope): Function {
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(constructorKey) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, SOURCE, "xlsx-error.js", 1, null) as Function
        return holder?.associateValue(constructorKey, created) as? Function ?: created
    }

    fun constructor(scriptRuntime: ScriptRuntime): Function =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> constructor(cx, scriptRuntime.topLevelScope) }

    /** An `XlsxError` instance for [error]; [cause] rides along as `javaException`. zh-CN: [error] 的 `XlsxError` 实例; [cause] 作为 `javaException` 随行. */
    fun newXlsxError(cx: Context, scope: VarScope, error: XlsxError, cause: Throwable?): Scriptable {
        val instance = constructor(cx, scope).construct(cx, scope, arrayOf(error.message, error.code))
        error.cause?.let { instance.put("cause", instance, it) }
        error.sheet?.let { instance.put("sheet", instance, it) }
        error.ref?.let { instance.put("ref", instance, it) }
        error.maxScale?.let { instance.put("maxScale", instance, it) }
        if (cause != null) {
            ScriptableObject.defineProperty(instance, "javaException", Context.javaToJS(cause, scope), DONTENUM or READONLY or PERMANENT)
        }
        return instance
    }

    /** The JavaScript value [error] is delivered as. zh-CN: [error] 交给 JavaScript 时的值. */
    fun toJs(cx: Context, scope: VarScope, error: Throwable): Any? = when (error) {
        is JavaScriptException -> error.value
        // Argument guards of the host raise this Rhino error; scripts expect an XlsxError with INVALID_ARGUMENT.
        // zh-CN: 宿主的参数守卫抛出这个 Rhino 错误; 脚本期望带 INVALID_ARGUMENT 的 XlsxError.
        is WrappedIllegalArgumentException -> newXlsxError(cx, scope, XlsxErrorMapper.normalize(XlsxErrorCodes.INVALID_ARGUMENT, error.details()), error)
        is EcmaError, is WrappedException, is EvaluatorException -> RhinoScriptRuntime.wrapException(error, scope, cx)
        is RhinoException -> newXlsxError(cx, scope, XlsxErrorMapper.normalize(null, error.details()), error)
        else -> newXlsxError(cx, scope, xlsxErrorOf(error), error)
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
}
