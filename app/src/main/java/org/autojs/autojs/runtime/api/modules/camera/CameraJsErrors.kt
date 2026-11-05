package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs6.R
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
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
 * How a camera failure reaches JavaScript (3-Prism Camera roadmap D29, appendix A.4): every host or plugin failure becomes
 * an instance of the script-visible `CameraError` class (`name`, `code`, `message` in the app language, `details` with
 * `holder`, `cameraId`, `limit` and the untranslated `reason`, plus the Kotlin error as a hidden `javaException`), so
 * `e instanceof camera.CameraError`, `e.code` and `e.details.holder` work in `catch`. `CANCELLED` never gets here: the
 * viewfinder answers null instead (D31). A value thrown by script code stays what it was; a Rhino error is wrapped the way
 * `catch` wraps it. The constructor is defined once per top-level scope from [SOURCE] and cached on the scope.
 *
 * zh-CN: 相机失败如何到达 JavaScript (3-Prism Camera 路线图 D29, 附录 A.4): 宿主或插件的每个失败都成为脚本可见的 `CameraError` 类实例 (`name`, `code`,
 * 应用语言的 `message`, 带 `holder`, `cameraId`, `limit` 与未翻译 `reason` 的 `details`, 外加作为隐藏 `javaException` 的 Kotlin 错误), 因此 `catch` 里
 * `e instanceof camera.CameraError`, `e.code` 与 `e.details.holder` 都可用. `CANCELLED` 不会到达这里: 取景页改为返回 null (D31). 脚本代码抛出的值保持
 * 原样; Rhino 错误按 `catch` 的方式包装. 构造器按顶层作用域从 [SOURCE] 定义一次并缓存在作用域上.
 */
internal object CameraJsErrors {

    const val NAME = "CameraError"

    private val constructorKey = Any()

    private const val SOURCE = """(function () {
    function CameraError(message, code, details) {
        if (!(this instanceof CameraError)) {
            return new CameraError(message, code, details);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL' : String(code);
        var source = details !== null && typeof details === 'object' ? details : {};
        this.details = {
            holder: source.holder === undefined ? null : source.holder,
            cameraId: source.cameraId === undefined ? null : source.cameraId,
            limit: source.limit === undefined ? null : source.limit,
            reason: source.reason === undefined ? null : source.reason
        };
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    CameraError.prototype = Object.create(Error.prototype, {
        constructor: { value: CameraError, writable: true, configurable: true },
        name: { value: 'CameraError', writable: true, configurable: true },
        toString: {
            value: function () { return this.name + ' [' + this.code + ']: ' + this.message; },
            writable: true,
            configurable: true
        }
    });
    return CameraError;
})()"""

    /**
     * The localized texts of the error codes; [Android] reads the app resources, the JVM tests pass their own.
     * zh-CN: 错误码的本地化文本; [Android] 读取应用资源, JVM 测试传入自己的实现.
     */
    interface Texts {
        /** The sentence of [code]; for `CAMERA_BUSY` [holder] names who holds the camera. zh-CN: [code] 的句子; `CAMERA_BUSY` 时 [holder] 指明占用者. */
        fun of(code: String, holder: String?): String
    }

    object Android : Texts {
        override fun of(code: String, holder: String?): String {
            val context = GlobalAppContext.get()
            if (code == CameraErrorCodes.CAMERA_BUSY) {
                return when (holder) {
                    null -> context.getString(R.string.error_camera_busy_no_holder)
                    CameraContract.HOLDER_PLUGIN_UI -> context.getString(R.string.error_camera_busy, context.getString(R.string.text_camera_holder_plugin_ui))
                    else -> context.getString(R.string.error_camera_busy, holder)
                }
            }
            return context.getString(messageResource(code))
        }
    }

    fun messageResource(code: String): Int = when (code) {
        CameraErrorCodes.PLUGIN_NOT_INSTALLED -> R.string.error_camera_plugin_not_installed
        CameraErrorCodes.PLUGIN_DISABLED -> R.string.error_camera_plugin_disabled
        CameraErrorCodes.HOST_VERSION_TOO_LOW -> R.string.error_camera_host_version_too_low
        CameraErrorCodes.PERMISSION_DENIED -> R.string.error_camera_permission_denied
        CameraErrorCodes.CAMERA_BUSY -> R.string.error_camera_busy_no_holder
        CameraErrorCodes.CAMERA_UNAVAILABLE -> R.string.error_camera_unavailable
        CameraErrorCodes.CAMERA_DISABLED -> R.string.error_camera_disabled
        CameraErrorCodes.UI_REQUIRES_FOREGROUND -> R.string.error_camera_ui_requires_foreground
        CameraErrorCodes.UNSUPPORTED -> R.string.error_camera_unsupported
        CameraErrorCodes.INVALID_ARGUMENT -> R.string.error_camera_invalid_argument
        CameraErrorCodes.SESSION_CLOSED -> R.string.error_camera_session_closed
        CameraErrorCodes.TIMEOUT -> R.string.error_camera_timeout
        CameraErrorCodes.LIMIT_EXCEEDED -> R.string.error_camera_limit_exceeded
        else -> R.string.error_camera_internal
    }

    /**
     * The `message` of [error]: the localized sentence of its code, followed by the detail in parentheses when the detail
     * says more than the default message of the code (an option check, a plugin answer). The detail stays untranslated: it
     * names options, values and packages.
     * zh-CN: [error] 的 `message`: 其错误码的本地化句子; 细节比该错误码的默认消息多出信息时 (选项检查, 插件应答), 在括号中附上细节. 细节不翻译: 它包含选项,
     * 取值与包名.
     */
    fun message(error: CameraError, texts: Texts): String {
        val base = texts.of(error.code, error.holder)
        val detail = error.message.trim()
        if (detail.isEmpty() || detail == base || detail == CameraErrorMapper.defaultMessage(error.code)) return base
        return "$base ($detail)"
    }

    /** The `CameraError` constructor of [scope], created on first use. zh-CN: [scope] 的 `CameraError` 构造器, 首次使用时创建. */
    fun constructor(cx: Context, scope: VarScope): Function {
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(constructorKey) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, SOURCE, "camera-error.js", 1, null) as Function
        return holder?.associateValue(constructorKey, created) as? Function ?: created
    }

    fun constructor(scriptRuntime: ScriptRuntime): Function =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> constructor(cx, scriptRuntime.topLevelScope) }

    /**
     * A `CameraError` instance for [error]; [cause] rides along as `javaException`.
     * zh-CN: [error] 的 `CameraError` 实例; [cause] 作为 `javaException` 随行.
     */
    fun newCameraError(cx: Context, scope: VarScope, error: CameraError, cause: Throwable?, texts: Texts = Android): Scriptable {
        val details = cx.newObject(scope).also { details ->
            details.put("holder", details, error.holder)
            details.put("cameraId", details, error.cameraId)
            details.put("limit", details, error.limit?.toDouble())
            details.put("reason", details, error.message)
        }
        val instance = constructor(cx, scope).construct(cx, scope, arrayOf(message(error, texts), error.code, details))
        if (cause != null) {
            ScriptableObject.defineProperty(instance, "javaException", Context.javaToJS(cause, scope), DONTENUM or READONLY or PERMANENT)
        }
        return instance
    }

    /** The [CameraError] [error] stands for. zh-CN: [error] 所代表的 [CameraError]. */
    fun errorOf(error: Throwable): CameraError = when (error) {
        is CameraPluginException -> error.error
        // Argument guards of the host raise this Rhino error; scripts expect a CameraError with INVALID_ARGUMENT.
        // zh-CN: 宿主的参数守卫抛出这个 Rhino 错误; 脚本期望带 INVALID_ARGUMENT 的 CameraError.
        is WrappedIllegalArgumentException -> CameraErrorMapper.normalize(CameraErrorCodes.INVALID_ARGUMENT, error.details())
        is RhinoException -> CameraErrorMapper.normalize(null, error.details())
        else -> CameraErrorMapper.fromThrowable(error, CameraErrorMapper.Phase.CALL)
    }

    /** The JavaScript value [error] is delivered as. zh-CN: [error] 交给 JavaScript 时的值. */
    fun toJs(cx: Context, scope: VarScope, error: Throwable, texts: Texts = Android): Any? = when (error) {
        is JavaScriptException -> error.value
        // An EvaluatorException itself: checked before the Rhino errors below.
        // zh-CN: 本身是 EvaluatorException: 须先于下面的 Rhino 错误检查.
        is WrappedIllegalArgumentException -> newCameraError(cx, scope, errorOf(error), error, texts)
        is EcmaError, is WrappedException, is EvaluatorException -> RhinoScriptRuntime.wrapException(error, scope, cx)
        else -> newCameraError(cx, scope, errorOf(error), error, texts)
    }

    fun toJs(scriptRuntime: ScriptRuntime, error: Throwable): Any? =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> toJs(cx, scriptRuntime.topLevelScope, error) }

    /** The `CameraError` of a [CameraError] value (events `error` and `close`). zh-CN: [CameraError] 值对应的 `CameraError` (事件 `error` 与 `close`). */
    fun toJs(scriptRuntime: ScriptRuntime, error: CameraError): Any? =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> newCameraError(cx, scriptRuntime.topLevelScope, error, null) }

    /** The exception that throws [toJs] of [error] into the calling script. zh-CN: 把 [error] 的 [toJs] 抛给调用脚本的异常. */
    fun jsException(cx: Context, scope: VarScope, error: Throwable, texts: Texts = Android): JavaScriptException {
        if (error is JavaScriptException) return error
        val linep = intArrayOf(0)
        val sourceName = Context.getSourcePositionFromStack(linep)
        return JavaScriptException(toJs(cx, scope, error, texts), sourceName, linep[0])
    }

    /** Throws [error] into the calling script. zh-CN: 把 [error] 抛给调用脚本. */
    fun throwInto(scriptRuntime: ScriptRuntime, error: Throwable): Nothing {
        if (error is JavaScriptException) throw error
        throw RhinoUtils.withRhinoContext(scriptRuntime) { cx -> jsException(cx, scriptRuntime.topLevelScope, error) }
    }

    /** A host-side failure with [code] as the script sees it. zh-CN: 脚本眼中带 [code] 的宿主侧失败. */
    fun failure(code: String, message: String, limit: Long? = null): CameraPluginException = CameraErrorMapper.failure(code, message, limit = limit)
}
