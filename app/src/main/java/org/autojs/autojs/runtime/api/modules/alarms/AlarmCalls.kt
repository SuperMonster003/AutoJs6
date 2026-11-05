package org.autojs.autojs.runtime.api.modules.alarms

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.automator.filter.JsRegexUtils
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeDate
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import org.mozilla.javascript.regexp.NativeRegExp
import java.io.File
import java.math.BigInteger
import java.time.ZoneId
import java.util.Date

/**
 * The Rhino-side plumbing shared by `alarms`, `alarms.ringtones` and `alarms.system` (3-Chime Alarm roadmap P1.4): a method
 * blocks the script thread inside the runtime's coroutine context (stopping the script cancels the plugin call), every
 * failure except a script interrupt leaves as `AlarmError`, and the options normalizer resolves relative paths against the
 * script's working directory.
 *
 * zh-CN: `alarms`, `alarms.ringtones` 与 `alarms.system` 共用的 Rhino 侧管道 (3-Chime Alarm 路线图 P1.4): 方法在运行时的协程上下文里阻塞脚本
 * 线程 (停止脚本即取消插件调用), 除脚本中断外的每个失败都以 `AlarmError` 离开, 选项规范化按脚本工作目录解析相对路径.
 */
internal class AlarmCalls(val scriptRuntime: ScriptRuntime) {

    val context: android.content.Context
        get() = GlobalAppContext.get()

    val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> scriptRuntime.files.path(path) ?: path },
            fileSize = { path -> File(path).takeIf { it.isFile && it.canRead() }?.length() },
            deviceZone = { ZoneId.systemDefault() },
        )
    )

    /** Runs [block]; every failure except a script interrupt is thrown into the script as `AlarmError`. zh-CN: 运行 [block]; 除脚本中断外的失败都以 `AlarmError` 抛给脚本. */
    fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        AlarmsJsErrors.throwInto(scriptRuntime, t)
    }

    /** Runs a plugin call on the script thread until it completes. zh-CN: 在脚本线程上运行插件调用直到完成. */
    fun <T> call(work: suspend () -> T): T = runBlocking(scriptRuntime.coroutineContext) { work() }

    /** [value] as a script value. zh-CN: [value] 的脚本值. */
    fun js(value: Any?): Any? = RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value)

    /** Script arguments without the trailing `undefined` ones. zh-CN: 去掉末尾 `undefined` 的脚本参数. */
    fun trimmed(args: Array<out Any?>): Array<out Any?> {
        var size = args.size
        while (size > 0 && args[size - 1] is Undefined) size--
        return if (size == args.size) args else args.copyOf(size)
    }

    companion object {

        private const val MAX_DEPTH = 32

        /**
         * The value tree of a script argument (see [AlarmScriptOptions]): `undefined` properties are left out (an
         * `undefined` argument or array item becomes null), numbers and dates become Double (a date as its epoch
         * milliseconds), a RegExp becomes [AlarmScriptRegex], arrays become lists, plain objects become maps with their
         * enumerable own string keys, Java wrappers are unwrapped, and anything else becomes [AlarmScriptOpaque].
         *
         * zh-CN: 脚本参数的值树 (见 [AlarmScriptOptions]): 略去 `undefined` 属性 (`undefined` 参数或数组项成为 null), 数字与日期成为 Double
         * (日期取其纪元毫秒), RegExp 成为 [AlarmScriptRegex], 数组成为列表, 普通对象成为以可枚举自有字符串键组成的映射, Java 包装对象被拆开,
         * 其余成为 [AlarmScriptOpaque].
         */
        fun tree(value: Any?): Any? = tree(value, 0)

        private fun tree(value: Any?, depth: Int): Any? {
            if (depth > MAX_DEPTH) throw AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, "options are nested deeper than $MAX_DEPTH levels")
            return when (value) {
                null, is Undefined, Scriptable.NOT_FOUND -> null
                is CharSequence -> value.toString()
                is Boolean -> value
                is BigInteger -> value.toDouble()
                is Number -> value.toDouble()
                is Char -> value.toString()
                is NativeDate -> value.date
                is Date -> value.time.toDouble()
                is NativeRegExp -> regex(value)
                is NativeArray -> (0 until value.length.toInt()).map { tree(value.get(it, value), depth + 1) }
                is Function -> AlarmScriptOpaque("a function")
                is Wrapper -> tree(value.unwrap(), depth)
                is ScriptableObject -> objectTree(value, depth)
                is Map<*, *> -> LinkedHashMap<String, Any?>().also { out ->
                    value.forEach { (key, item) -> if (item !is Undefined) out[key.toString()] = tree(item, depth + 1) }
                }
                is Iterable<*> -> value.map { tree(it, depth + 1) }
                is Array<*> -> value.map { tree(it, depth + 1) }
                else -> AlarmScriptOpaque(value.javaClass.simpleName.ifEmpty { "a Java object" })
            }
        }

        private fun objectTree(value: ScriptableObject, depth: Int): Map<String, Any?> = LinkedHashMap<String, Any?>().also { out ->
            for (id in value.ids) {
                val item = when (id) {
                    is Int -> ScriptableObject.getProperty(value, id)
                    else -> ScriptableObject.getProperty(value, id.toString())
                }
                if (item is Undefined || item === Scriptable.NOT_FOUND) continue
                out[id.toString()] = tree(item, depth + 1)
            }
        }

        private fun regex(value: NativeRegExp): AlarmScriptRegex {
            val literal = value.toString()
            val pattern = try {
                JsRegexUtils.compileJsOrPlainRegex(literal).toPattern()
            } catch (t: Throwable) {
                throw AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, "unsupported RegExp $literal: ${t.message}", t)
            }
            return AlarmScriptRegex(pattern, literal)
        }
    }
}
