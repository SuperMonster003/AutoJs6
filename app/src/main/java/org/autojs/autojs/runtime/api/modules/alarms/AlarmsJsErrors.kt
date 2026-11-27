package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs6.R
import org.autojs.plugin.alarm.api.AlarmErrorCodes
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
 * How an alarm failure reaches JavaScript (3-Chime Alarm roadmap P1.4, appendix A 10): every host or plugin failure becomes
 * an instance of the script-visible `AlarmError` class (`name`, `code`, `message`, `hint`, plus the Kotlin error as a hidden
 * `javaException`), so `e instanceof alarms.AlarmError`, `e.code` and `e.hint` work in `catch`. `hint` tells the user where
 * to act: the install wizard for `PLUGIN_UNAVAILABLE` / `PLUGIN_INCOMPATIBLE`, the plugin center for `PLUGIN_DISABLED`,
 * `alarms.openPlugin('permissions')` for `PERMISSION_REQUIRED`, `alarms.system.handlers()` for `NO_HANDLER`, null
 * otherwise. A value thrown by script code stays what it was; a Rhino error is wrapped the way `catch` wraps it. The
 * constructor is defined once per top-level scope from [SOURCE] and cached on the scope.
 *
 * zh-CN: 闹钟失败如何到达 JavaScript (3-Chime Alarm 路线图 P1.4, 附录 A 10): 宿主或插件的每个失败都成为脚本可见的 `AlarmError` 类实例 (`name`,
 * `code`, `message`, `hint`, 外加作为隐藏 `javaException` 的 Kotlin 错误), 因此 `catch` 里 `e instanceof alarms.AlarmError`, `e.code` 与
 * `e.hint` 都可用. `hint` 告诉用户去哪里处理: `PLUGIN_UNAVAILABLE` / `PLUGIN_INCOMPATIBLE` 指向安装向导, `PLUGIN_DISABLED` 指向插件中心,
 * `PERMISSION_REQUIRED` 指向 `alarms.openPlugin('permissions')`, `NO_HANDLER` 指向 `alarms.system.handlers()`, 其余为 null. 脚本代码抛出的值
 * 保持原样; Rhino 错误按 `catch` 的方式包装. 构造器按顶层作用域从 [SOURCE] 定义一次并缓存在作用域上.
 */
internal object AlarmsJsErrors {

    const val NAME = "AlarmError"

    private val constructorKey = Any()

    private const val SOURCE = """(function () {
    function AlarmError(message, code, hint) {
        if (!(this instanceof AlarmError)) {
            return new AlarmError(message, code, hint);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL' : String(code);
        this.hint = hint === undefined || hint === null ? null : String(hint);
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    AlarmError.prototype = Object.create(Error.prototype, {
        constructor: { value: AlarmError, writable: true, configurable: true },
        name: { value: 'AlarmError', writable: true, configurable: true },
        toString: {
            value: function () { return this.name + ' [' + this.code + ']: ' + this.message; },
            writable: true,
            configurable: true
        }
    });
    return AlarmError;
})()"""

    /** The `AlarmError` constructor of [scope], created on first use. zh-CN: [scope] 的 `AlarmError` 构造器, 首次使用时创建. */
    fun constructor(cx: Context, scope: VarScope): Function {
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(constructorKey) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, SOURCE, "alarm-error.js", 1, null) as Function
        return holder?.associateValue(constructorKey, created) as? Function ?: created
    }

    fun constructor(scriptRuntime: ScriptRuntime): Function =
        RhinoUtils.withRhinoContext(scriptRuntime) { cx -> constructor(cx, scriptRuntime.topLevelScope) }

    /**
     * The `hint` of [code] in the app language; the names of the Plugin Center are read only for the codes that use them.
     * zh-CN: [code] 在应用语言下的 `hint`; 只有用到插件中心名称的错误码才读取这些名称.
     */
    fun hint(code: String): String? = when (code) {
        AlarmErrorCodes.PLUGIN_UNAVAILABLE, AlarmErrorCodes.PLUGIN_INCOMPATIBLE, AlarmErrorCodes.PLUGIN_DISABLED -> GlobalAppContext.get().let { context ->
            hint(code, context.getString(R.string.text_plugin_center), context.getString(R.string.text_plugin_install_wizard))
        }
        else -> hint(code, "", "")
    }

    /**
     * The `hint` of an `AlarmError` with [code], or null: where a person fixes it. [pluginCenter] and [installWizard] are
     * the localized names of the Plugin Center and its install wizard.
     *
     * zh-CN: 带 [code] 的 `AlarmError` 的 `hint`, 或 null: 在哪里修复. [pluginCenter] 与 [installWizard] 为插件中心及其安装向导的本地化名称.
     */
    fun hint(code: String, pluginCenter: String, installWizard: String): String? = when (code) {
        AlarmErrorCodes.PLUGIN_UNAVAILABLE, AlarmErrorCodes.PLUGIN_INCOMPATIBLE -> "$pluginCenter > $installWizard > $PLUGIN_TITLE"
        AlarmErrorCodes.PLUGIN_DISABLED -> "$pluginCenter > $PLUGIN_TITLE"
        AlarmErrorCodes.PERMISSION_REQUIRED -> "alarms.openPlugin('permissions')"
        AlarmErrorCodes.NO_HANDLER -> "alarms.system.handlers()"
        else -> null
    }

    const val PLUGIN_TITLE = "3-Chime Alarm"

    /**
     * An `AlarmError` instance for [error]; [cause] rides along as `javaException`, [hints] answers `hint` (the JVM tests
     * pass their own).
     *
     * zh-CN: [error] 的 `AlarmError` 实例; [cause] 作为 `javaException` 随行, [hints] 给出 `hint` (JVM 测试传入自己的).
     */
    fun newAlarmError(cx: Context, scope: VarScope, error: AlarmError, cause: Throwable?, hints: (String) -> String? = ::hint): Scriptable {
        val instance = constructor(cx, scope).construct(cx, scope, arrayOf(error.message, error.code, hints(error.code)))
        if (cause != null) {
            ScriptableObject.defineProperty(instance, "javaException", Context.javaToJS(cause, scope), DONTENUM or READONLY or PERMANENT)
        }
        return instance
    }

    /** The JavaScript value [error] is delivered as. zh-CN: [error] 交给 JavaScript 时的值. */
    fun toJs(cx: Context, scope: VarScope, error: Throwable, hints: (String) -> String? = ::hint): Any? = when (error) {
        is JavaScriptException -> error.value
        is AlarmPluginException -> newAlarmError(cx, scope, error.error, error, hints)
        // Argument guards of the host raise this Rhino error; scripts expect an AlarmError with INVALID_OPTIONS.
        // zh-CN: 宿主的参数守卫抛出这个 Rhino 错误; 脚本期望带 INVALID_OPTIONS 的 AlarmError.
        is WrappedIllegalArgumentException -> newAlarmError(cx, scope, AlarmErrorMapper.normalize(AlarmErrorCodes.INVALID_OPTIONS, error.details()), error, hints)
        is EcmaError, is WrappedException, is EvaluatorException -> RhinoScriptRuntime.wrapException(error, scope, cx)
        is RhinoException -> newAlarmError(cx, scope, AlarmErrorMapper.normalize(null, error.details()), error, hints)
        else -> newAlarmError(cx, scope, AlarmErrorMapper.fromThrowable(error, AlarmErrorMapper.Phase.CALL), error, hints)
    }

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
    fun failure(code: String, message: String): AlarmPluginException = AlarmErrorMapper.failure(code, message)
}
