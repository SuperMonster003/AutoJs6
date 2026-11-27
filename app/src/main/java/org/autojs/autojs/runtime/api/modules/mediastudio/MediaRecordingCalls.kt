package org.autojs.autojs.runtime.api.modules.mediastudio

import android.os.Environment
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.mozilla.javascript.ScriptRuntime as RhinoScriptRuntime

/**
 * The arguments after the required ones of a processing method (roadmap appendix B.1; positional mapping, board Q27): a
 * string is the output path, null or undefined stands for the default output, an object is the options (`onProgress`
 * taken out); a second string or a second object is INVALID_OPTIONS.
 * zh-CN: 加工方法必需参数之后的参数 (路线图附录 B.1; 位置映射, 看板 Q27): 字符串为输出路径, null 或 undefined 表示默认输出, 对象为选项 (取出
 * `onProgress`); 第二个字符串或第二个对象为 INVALID_OPTIONS.
 */
internal class MediaStudioTail(val options: Map<String, Any?>, val output: String?, val onProgress: Function?, val holder: Scriptable?)

/**
 * The Rhino-side plumbing that `video.record` / `audio.record` ([MediaRecordings]) and the processing methods share
 * (docs/inrt-slim/ROADMAP.md P6.26, D55): every failure leaves as `MediaStudioError`, a form that may block refuses the UI
 * thread, paths resolve against the script's working directory, and the arguments after the required ones are mapped by
 * type (3-Slate Studio board Q27). Packaged apps use it as it is, since recording needs no plugin; `MediaStudioCalls` adds
 * the plugin calls of AutoJs6 and makes [isTaken] also see the outputs of its unfinished calls.
 *
 * zh-CN: `video.record` / `audio.record` ([MediaRecordings]) 与加工方法共用的 Rhino 侧管道 (docs/inrt-slim/ROADMAP.md P6.26, D55): 每个失败都以
 * `MediaStudioError` 离开, 可能阻塞的形态拒绝 UI 线程, 路径按脚本工作目录解析, 必需参数之后的参数按类型映射 (3-Slate Studio 看板 Q27).
 * 打包应用直接使用它, 因为录制不需要插件; `MediaStudioCalls` 加上 AutoJs6 的插件调用, 并让 [isTaken] 也能看到其未完成调用的输出.
 */
internal open class MediaRecordingCalls(val scriptRuntime: ScriptRuntime) {

    val context: android.content.Context
        get() = GlobalAppContext.get()

    @Suppress("DEPRECATION")
    val storageRoot: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    /** Runs [block]; every failure except a script interrupt is thrown into the script as `MediaStudioError`. zh-CN: 运行 [block]; 除脚本中断外的失败都以 `MediaStudioError` 抛给脚本. */
    fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        MediaStudioJsErrors.throwInto(scriptRuntime, t)
    }

    /** [value] as a script value. zh-CN: [value] 的脚本值. */
    fun js(value: Any?): Any? = RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value)

    /** Fails on the UI thread for a form that may block ([method] names it, e.g. `video.trim`). zh-CN: 可能阻塞的形态在 UI 线程上失败 ([method] 为其名称, 例如 `video.trim`). */
    fun refuseUiThread(method: String) {
        MediaStudioScriptPolicy.checkThread(method, RhinoUtils.isUiThread()) { str(R.string.error_function_called_in_ui_thread, it) }
    }

    // ------------------------------------------------------------------ arguments

    /** An absolute path of a script argument, resolved against the script's working directory. zh-CN: 脚本参数的绝对路径, 按脚本工作目录解析. */
    fun path(value: Any?, label: String): String {
        val text = when (val unwrapped = (value as? Wrapper)?.unwrap() ?: value) {
            is CharSequence -> unwrapped.toString()
            is File -> unwrapped.path
            else -> throw invalid("$label must be a path string, got ${value.jsBrief()}")
        }
        if (text.isBlank()) throw invalid("$label must not be blank")
        return scriptRuntime.files.path(text) ?: text
    }

    /** The paths of an array argument. zh-CN: 数组参数中的路径. */
    fun paths(value: Any?, label: String): List<String> {
        val array = value as? NativeArray ?: throw invalid("$label must be an array of paths, got ${value.jsBrief()}")
        return (0 until array.length.toInt()).map { index -> path(array.get(index, array), "$label[$index]") }
    }

    /** The plain value tree of a script argument; functions stay as they are. zh-CN: 脚本参数的普通值树; 函数保持原样. */
    fun tree(value: Any?): Any? = treeOf(value, 0)

    /** The options map of an object argument (`onProgress` / `onStop` left out), or empty for nullish. zh-CN: 对象参数的选项 map (略去 `onProgress` / `onStop`), nullish 时为空. */
    fun optionsOf(value: Any?, label: String): Map<String, Any?> {
        if (value.isJsNullish()) return emptyMap()
        if (value !is ScriptableObject || value is Function || value is NativeArray) throw invalid("$label must be an object, got ${value.jsBrief()}")
        @Suppress("UNCHECKED_CAST")
        val tree = tree(value) as Map<String, Any?>
        return tree.filterKeys { it != ON_PROGRESS && it != ON_STOP }
    }

    /** The function [name] of an options object, or null; any other value is INVALID_OPTIONS. zh-CN: 选项对象中名为 [name] 的函数或 null; 其他值为 INVALID_OPTIONS. */
    fun callbackOf(options: Any?, name: String, label: String = "options"): Function? {
        val holder = options as? Scriptable ?: return null
        if (holder is Function || holder is NativeArray) return null
        val value = ScriptableObject.getProperty(holder, name)
        if (value === Scriptable.NOT_FOUND || value.isJsNullish()) return null
        return value as? Function ?: throw invalid("$label.$name must be a function, got ${value.jsBrief()}")
    }

    /** The trailing output / options arguments from [from] on. zh-CN: 从 [from] 开始的尾部输出 / 选项参数. */
    fun tail(args: Array<out Any?>, from: Int, method: String): MediaStudioTail {
        var options: Scriptable? = null
        var output: String? = null
        for (index in from until args.size) {
            val value = args[index]
            when {
                value.isJsNullish() -> Unit
                value is CharSequence || (value as? Wrapper)?.unwrap() is File -> {
                    if (output != null) throw invalid("$method takes at most one output path")
                    output = path(value, "output")
                }
                value is ScriptableObject && value !is Function && value !is NativeArray -> {
                    if (options != null) throw invalid("$method takes at most one options object")
                    options = value
                }
                else -> throw invalid("argument ${index + 1} of $method must be an output path or an options object, got ${value.jsBrief()}")
            }
        }
        return MediaStudioTail(optionsOf(options, "options"), output, callbackOf(options, ON_PROGRESS), options)
    }

    /** Whether [path] is taken for a default output name: here, whether it exists. zh-CN: [path] 是否已被占用 (用于默认输出名): 这里即是否已存在. */
    open fun isTaken(path: String): Boolean = File(path).exists()

    // ------------------------------------------------------------------ promises

    /**
     * `Promise.reject(error)` with [error] as `MediaStudioError` and the global `Promise` of the script: a failure known
     * before any work starts, so nothing waits on the script's looper (as the placeholder objects of P6.24 reject).
     *
     * zh-CN: 以 `MediaStudioError` 形式的 [error] 调用脚本全局 `Promise` 的 `Promise.reject(error)`: 失败在任何工作开始前就已确定, 所以不占用脚本
     * looper 的等待 (与 P6.24 的占位对象拒绝的方式相同).
     */
    fun rejected(error: Throwable): Any? = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        val scope = scriptRuntime.topLevelScope
        val promise = RhinoScriptRuntime.toObject(cx, scope, RhinoScriptRuntime.name(cx, scope, "Promise"))
        (ScriptableObject.getProperty(promise, "reject") as Callable).call(cx, scope, promise, arrayOf(MediaStudioJsErrors.toJs(cx, scope, error)))
    }

    /** Settles [adapter] with [outcome] (or with the failure of a progress callback) on the script thread. zh-CN: 在脚本线程上以 [outcome] (或进度回调的失败) 落定 [adapter]. */
    fun deliver(dispatcher: ScriptAsyncDispatcher, adapter: ScriptPromiseAdapter, outcome: Result<Any?>, callbackError: AtomicReference<Throwable?>?) {
        try {
            val error = callbackError?.get() ?: outcome.exceptionOrNull()
            if (error == null) {
                dispatcher.resolve(adapter, outcome.getOrNull())
            } else {
                dispatcher.terminalValues(emptyArray()) { adapter.reject(MediaStudioJsErrors.toJs(scriptRuntime, error)) }
            }
        } catch (_: Throwable) {
            // The script is gone (its looper no longer accepts work): nothing is left to settle.
            // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可落定的对象了.
            runCatching { dispatcher.cancelSilently() }
        }
    }

    companion object {

        const val ON_PROGRESS = "onProgress"
        const val ON_STOP = "onStop"

        private const val MAX_DEPTH = 32

        fun invalid(detail: String) = MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INVALID_OPTIONS, detail)

        private fun treeOf(value: Any?, depth: Int): Any? {
            if (depth > MAX_DEPTH) throw invalid("options are nested deeper than $MAX_DEPTH levels")
            return when (value) {
                null, is Undefined, Scriptable.NOT_FOUND -> null
                is CharSequence -> value.toString()
                is Boolean -> value
                is Number -> value.toDouble()
                is Char -> value.toString()
                is NativeArray -> (0 until value.length.toInt()).map { treeOf(value.get(it, value), depth + 1) }
                is Function -> value
                is Wrapper -> treeOf(value.unwrap(), depth)
                is ScriptableObject -> LinkedHashMap<String, Any?>().also { out ->
                    for (id in value.ids) {
                        val item = when (id) {
                            is Int -> ScriptableObject.getProperty(value, id)
                            else -> ScriptableObject.getProperty(value, id.toString())
                        }
                        if (item is Undefined || item === Scriptable.NOT_FOUND) continue
                        out[id.toString()] = treeOf(item, depth + 1)
                    }
                }
                is File -> value.path
                is Map<*, *> -> LinkedHashMap<String, Any?>().also { out -> value.forEach { (k, v) -> if (v !is Undefined) out[k.toString()] = treeOf(v, depth + 1) } }
                is Iterable<*> -> value.map { treeOf(it, depth + 1) }
                is Array<*> -> value.map { treeOf(it, depth + 1) }
                else -> value
            }
        }
    }
}
