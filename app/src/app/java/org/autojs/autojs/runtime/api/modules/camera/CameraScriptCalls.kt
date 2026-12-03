package org.autojs.autojs.runtime.api.modules.camera

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.AutoJs
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.SettleOnceCall
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper

/**
 * The Rhino-side plumbing of `camera` and `CameraSession` (3-Prism Camera roadmap P1.4): a method blocks the calling thread
 * inside the runtime's coroutine context (stopping the script cancels the plugin call), every failure except a script
 * interrupt leaves as `CameraError`, `*Async` methods answer a Promise settled on the calling script thread, and options
 * resolve relative paths against the script's working directory.
 *
 * zh-CN: `camera` 与 `CameraSession` 的 Rhino 侧管道 (3-Prism Camera 路线图 P1.4): 方法在运行时的协程上下文里阻塞调用线程 (停止脚本即取消插件调用),
 * 除脚本中断外的每个失败都以 `CameraError` 离开, `*Async` 方法返回在调用它的脚本线程上落定的 Promise, 选项按脚本工作目录解析相对路径.
 */
internal class CameraScriptCalls(val scriptRuntime: ScriptRuntime) {

    val context: android.content.Context
        get() = GlobalAppContext.get()

    val options = CameraScriptOptions { path -> scriptRuntime.files.path(path) ?: path }

    /** Runs [block]; every failure except a script interrupt is thrown into the script as `CameraError`. zh-CN: 运行 [block]; 除脚本中断外的失败都以 `CameraError` 抛给脚本. */
    fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        CameraJsErrors.throwInto(scriptRuntime, t)
    }

    /** Runs a plugin call on the calling thread until it completes. zh-CN: 在调用线程上运行插件调用直到完成. */
    fun <T> call(work: suspend () -> T): T = runBlocking(scriptRuntime.coroutineContext) { work() }

    /** [value] as a script value. zh-CN: [value] 的脚本值. */
    fun js(value: Any?): Any? = RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value)

    /**
     * The Promise of [work], which runs on the IO dispatcher; [work]'s value and failure reach the Promise on the calling
     * script thread. Must be called on a script thread.
     * zh-CN: [work] 的 Promise, [work] 在 IO 调度器上运行; 其值与失败在调用它的脚本线程上交给 Promise. 必须在脚本线程上调用.
     */
    fun async(work: suspend () -> Any?): Scriptable {
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        // Settles once, also when the end of the script skips the body (3-Paper PDF board Q92 B: the shared SettleOnceCall).
        // zh-CN: 只落定一次, 脚本结束跳过协程体时也是如此 (3-Paper PDF 看板 Q92 B: 共用的 SettleOnceCall).
        SettleOnceCall.create(scriptRuntime.coroutineScope, Dispatchers.IO, work) { outcome ->
            try {
                val error = outcome.exceptionOrNull()
                if (error == null) {
                    dispatcher.resolve(adapter, outcome.getOrNull())
                } else {
                    dispatcher.terminalValues(emptyArray()) { adapter.reject(CameraJsErrors.toJs(scriptRuntime, error)) }
                }
            } catch (_: Throwable) {
                // The script is gone (its looper no longer accepts work): nothing is left to settle.
                // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可落定的对象了.
                runCatching { dispatcher.cancelSilently() }
            }
        }.start()
        return adapter.toJsPromise(scriptRuntime) as Scriptable
    }

    /**
     * Runs [work] on the IO dispatcher and calls [callback] on the calling script thread the way `http` does:
     * `callback(value, null)`, or `callback(null, error)` with a `CameraError` (roadmap appendix D Q53 A). Must be called on a
     * script thread; returns at once.
     * zh-CN: 在 IO 调度器上运行 [work], 并像 `http` 一样在调用它的脚本线程上调用 [callback]: `callback(value, null)`, 或以 `CameraError` 调用
     * `callback(null, error)` (路线图附录 D Q53 A). 必须在脚本线程上调用; 立即返回.
     */
    fun callback(callback: Function, work: suspend () -> Any?) {
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        SettleOnceCall.create(scriptRuntime.coroutineScope, Dispatchers.IO, work) { outcome ->
            try {
                val error = outcome.exceptionOrNull()
                if (error == null) {
                    dispatcher.terminalValues(arrayOf(outcome.getOrNull())) { mapped -> scriptRuntime.bridges.call(callback, null, arrayOf(mapped[0], null)) }
                } else {
                    dispatcher.terminalValues(emptyArray()) { scriptRuntime.bridges.call(callback, null, arrayOf(null, CameraJsErrors.toJs(scriptRuntime, error))) }
                }
            } catch (_: Throwable) {
                // The script is gone (its looper no longer accepts work): nobody is left to call.
                // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可调用的对象了.
                runCatching { dispatcher.cancelSilently() }
            }
        }.start()
    }

    /** The Promise rejected with [error] (an argument failure of an `*Async` method). zh-CN: 以 [error] 拒绝的 Promise (`*Async` 方法的参数失败). */
    fun rejected(error: Throwable): Scriptable {
        if (ScriptInterruptedException.causedByInterrupt(error)) throw error
        return async { throw error }
    }

    /**
     * Blocking camera calls wait for the plugin up to [org.autojs.plugin.camera.api.CameraLimits.CAPTURE_TIMEOUT_MILLIS]
     * (or for the user); they are refused on the UI thread, like the other blocking modules.
     * zh-CN: 阻塞的相机调用最多等待插件 [org.autojs.plugin.camera.api.CameraLimits.CAPTURE_TIMEOUT_MILLIS] (或等待用户); 与其他阻塞模块一样, 在 UI 线程上拒绝调用.
     */
    fun refuseUiThread(function: String) {
        if (RhinoUtils.isUiThread()) {
            throw CameraErrorMapper.failure(CameraErrorCodes.INVALID_ARGUMENT, str(R.string.error_function_called_in_ui_thread, function))
        }
    }

    /**
     * The viewfinder and the permission screen of the plugin start from the host, so the host has to be visible (roadmap
     * D15, protocol "Visibility"): fails at once with `UI_REQUIRES_FOREGROUND` instead of letting the plugin refuse later.
     * zh-CN: 插件的取景页与授权页由宿主启动, 因此宿主须可见 (路线图 D15, 协议 "Visibility"): 立即以 `UI_REQUIRES_FOREGROUND` 失败, 而不是等插件稍后拒绝.
     */
    fun requireForeground(function: String) {
        if (!isHostVisible()) {
            throw CameraErrorMapper.failure(CameraErrorCodes.UI_REQUIRES_FOREGROUND, "$function needs AutoJs6 in the foreground")
        }
    }

    companion object {

        private const val MAX_DEPTH = 16

        /** Whether an activity of this app is resumed. zh-CN: 本应用是否有处于 resumed 状态的页面. */
        fun isHostVisible(): Boolean = runCatching { AutoJs.instance.appUtils.currentActivity != null }.getOrDefault(false)

        /**
         * The value tree of a module argument (see [CameraScriptOptions]): `undefined` becomes null and is left out of
         * objects, numbers become Double, strings become String, arrays become lists, plain objects become maps of their
         * enumerable own string keys, Java wrappers are unwrapped, functions and other objects become [CameraScriptOpaque].
         *
         * zh-CN: 模块参数的值树 (见 [CameraScriptOptions]): `undefined` 成为 null 并从对象中略去, 数字成为 Double, 字符串成为 String, 数组成为列表, 普通对象
         * 成为以可枚举自有字符串键组成的映射, Java 包装对象被拆开, 函数与其他对象成为 [CameraScriptOpaque].
         */
        fun tree(value: Any?): Any? = tree(value, 0)

        /**
         * [tree] of an argument of a `CameraSession` method. Rhino hands a Java method the string "undefined" for an
         * `undefined` argument, so that string means "not given" here; options and callbacks are never strings.
         * zh-CN: `CameraSession` 方法参数的 [tree]. Rhino 把 `undefined` 参数以字符串 "undefined" 交给 Java 方法, 因此这里该字符串表示 "未给出"; 选项与回调
         * 从来不是字符串.
         */
        fun optionArg(value: Any?): Any? = if (value == UNDEFINED_STRING) null else tree(value)

        /**
         * The callback of a discovery call of `camera` whose arguments are [args] (roadmap appendix D Q53 A): null without
         * arguments or for `undefined` / null; anything else than one function fails with `INVALID_ARGUMENT`.
         * zh-CN: 参数为 [args] 的 `camera` 发现类调用的回调 (路线图附录 D Q53 A): 无参数或为 `undefined` / null 时为 null; 除单个函数外的其他参数以
         * `INVALID_ARGUMENT` 失败.
         */
        fun callbackArg(args: Array<out Any?>, function: String): Function? {
            val given = args.singleOrNull()
            val callback = functionArg(given)
            if (args.size !in 0..1 || callback == null && optionArg(given) != null) {
                throw CameraScriptOptions.invalid("$function: the only argument is an optional callback")
            }
            return callback
        }

        /** The function among [value], unwrapped; null for `undefined` / null. zh-CN: [value] 中的函数; `undefined` / null 时为 null. */
        fun functionArg(value: Any?): Function? = when (value) {
            null, is Undefined, UNDEFINED_STRING -> null
            is Function -> value
            else -> null
        }

        private const val UNDEFINED_STRING = "undefined"

        private fun tree(value: Any?, depth: Int): Any? {
            if (depth > MAX_DEPTH) throw CameraScriptOptions.invalid("options are nested deeper than $MAX_DEPTH levels")
            return when (value) {
                null, is Undefined, Scriptable.NOT_FOUND -> null
                is CharSequence -> value.toString()
                is Boolean -> value
                is Number -> value.toDouble()
                is Char -> value.toString()
                is NativeArray -> (0 until value.length.toInt()).map { tree(value.get(it, value), depth + 1) }
                is Function -> CameraScriptOpaque("a function")
                is Wrapper -> tree(value.unwrap(), depth)
                is ScriptableObject -> LinkedHashMap<String, Any?>().also { out ->
                    for (id in value.ids) {
                        val item = when (id) {
                            is Int -> ScriptableObject.getProperty(value, id)
                            else -> ScriptableObject.getProperty(value, id.toString())
                        }
                        if (item is Undefined || item === Scriptable.NOT_FOUND) continue
                        out[id.toString()] = tree(item, depth + 1)
                    }
                }
                is Map<*, *> -> LinkedHashMap<String, Any?>().also { out ->
                    value.forEach { (key, item) -> if (item !is Undefined) out[key.toString()] = tree(item, depth + 1) }
                }
                is Iterable<*> -> value.map { tree(it, depth + 1) }
                is Array<*> -> value.map { tree(it, depth + 1) }
                else -> CameraScriptOpaque(value.javaClass.simpleName.ifEmpty { "a Java object" })
            }
        }
    }
}
