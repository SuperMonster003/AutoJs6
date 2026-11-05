package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.core.plugin.mediastudio.MediaStudioError
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginException
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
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
 * How a media studio failure reaches JavaScript (3-Slate Studio roadmap P1.3, appendix B.3): every host, recorder or plugin
 * failure becomes an instance of the script-visible `MediaStudioError` class (`name`, `code`, `message`, `taskId`, plus the
 * Kotlin error as a hidden `javaException`), so `e instanceof video.MediaStudioError` and `e.code` work in `catch`; `taskId`
 * is null unless the failure belongs to a plugin task. A value thrown by script code stays what it was (an `onProgress`
 * callback that throws, for example); a Rhino error is wrapped the way `catch` wraps it. The constructor is defined once
 * per top-level scope from [SOURCE] and cached on the scope, so `video.MediaStudioError === audio.MediaStudioError`.
 *
 * zh-CN: 媒体加工失败如何到达 JavaScript (3-Slate Studio 路线图 P1.3, 附录 B.3): 宿主, 录制内核或插件的每个失败都成为脚本可见的
 * `MediaStudioError` 类实例 (`name`, `code`, `message`, `taskId`, 外加作为隐藏 `javaException` 的 Kotlin 错误), 因此 `catch` 里
 * `e instanceof video.MediaStudioError` 与 `e.code` 都可用; 只有属于插件任务的失败才有 `taskId`, 否则为 null. 脚本代码抛出的值保持原样
 * (例如抛出异常的 `onProgress` 回调); Rhino 错误按 `catch` 的方式包装. 构造器按顶层作用域从 [SOURCE] 定义一次并缓存在作用域上, 因此
 * `video.MediaStudioError === audio.MediaStudioError`.
 */
internal object MediaStudioJsErrors {

    const val NAME = "MediaStudioError"

    private val constructorKey = Any()

    private const val SOURCE = """(function () {
    function MediaStudioError(message, code, taskId) {
        if (!(this instanceof MediaStudioError)) {
            return new MediaStudioError(message, code, taskId);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL_ERROR' : String(code);
        this.taskId = typeof taskId === 'number' ? taskId : null;
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    MediaStudioError.prototype = Object.create(Error.prototype, {
        constructor: { value: MediaStudioError, writable: true, configurable: true },
        name: { value: 'MediaStudioError', writable: true, configurable: true },
        toString: {
            value: function () {
                return this.name + ' [' + this.code + (this.taskId === null ? '' : ', task ' + this.taskId) + ']: ' + this.message;
            },
            writable: true,
            configurable: true
        }
    });
    return MediaStudioError;
})()"""

    /** The `MediaStudioError` constructor of [scope], created on first use. zh-CN: [scope] 的 `MediaStudioError` 构造器, 首次使用时创建. */
    fun constructor(cx: Context, scope: VarScope): Function {
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(constructorKey) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, SOURCE, "media-studio-error.js", 1, null) as Function
        return holder?.associateValue(constructorKey, created) as? Function ?: created
    }

    fun constructor(scriptRuntime: ScriptRuntime): Function =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> constructor(cx, scriptRuntime.topLevelScope) }

    /** A `MediaStudioError` instance for [error]; [cause] rides along as `javaException`. zh-CN: [error] 的 `MediaStudioError` 实例; [cause] 作为 `javaException` 随行. */
    fun newError(cx: Context, scope: VarScope, error: MediaStudioError, cause: Throwable?): Scriptable {
        val taskId: Any? = error.taskId?.toDouble()
        val instance = constructor(cx, scope).construct(cx, scope, arrayOf(error.message, error.code, taskId))
        if (cause != null) {
            ScriptableObject.defineProperty(instance, "javaException", Context.javaToJS(cause, scope), DONTENUM or READONLY or PERMANENT)
        }
        return instance
    }

    /** The JavaScript value [error] is delivered as. zh-CN: [error] 交给 JavaScript 时的值. */
    fun toJs(cx: Context, scope: VarScope, error: Throwable): Any? = when (error) {
        is JavaScriptException -> error.value
        is MediaStudioPluginException -> newError(cx, scope, error.error, error)
        // Argument guards of the host raise this Rhino error; scripts expect a MediaStudioError with INVALID_OPTIONS.
        // zh-CN: 宿主的参数守卫抛出这个 Rhino 错误; 脚本期望带 INVALID_OPTIONS 的 MediaStudioError.
        is WrappedIllegalArgumentException -> newError(cx, scope, MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.INVALID_OPTIONS, error.details()), error)
        is EcmaError, is WrappedException, is EvaluatorException -> RhinoScriptRuntime.wrapException(error, scope, cx)
        is RhinoException -> newError(cx, scope, MediaStudioErrorMapper.normalize(null, error.details()), error)
        else -> newError(cx, scope, MediaStudioErrorMapper.fromThrowable(error, MediaStudioErrorMapper.Phase.CALL), error)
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
