package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.api.xlsx.XlsxValues
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeDate
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.Wrapper
import java.util.Date

/**
 * Conversion between Rhino values and the plain values of the engine-neutral `xlsx` layer (`runtime/api/xlsx`): script
 * arguments become `null`, `String`, `Boolean`, `Number`, `Date`, `List` and `Map` (functions stay functions); results come
 * back as script arrays, objects and `Date` instances (D34, local time zone, Q7). Row arguments are not converted: the row
 * codec reads Rhino arrays directly while the call is built on the script thread.
 * zh-CN: Rhino 值与引擎无关的 `xlsx` 层 (`runtime/api/xlsx`) 的普通值之间的转换: 脚本参数成为 `null`, `String`, `Boolean`, `Number`, `Date`, `List`
 * 与 `Map` (函数保持为函数); 结果以脚本数组, 对象与 `Date` 实例返回 (D34, 本地时区, Q7). 行参数不转换: 调用在脚本线程上构建时行编解码直接读取 Rhino 数组.
 */
internal object XlsxJsValues {

    const val ON_PROGRESS = "onProgress"

    private const val MAX_DEPTH = 64

    /** [value] as a plain value. zh-CN: [value] 的普通值. */
    fun toPlain(value: Any?): Any? = plain(value, 0)

    /** An object of rows by name (`writeAll`): the names are converted, the rows are not. zh-CN: 按名称的行对象 (`writeAll`): 名称转换, 行不转换. */
    fun toShallowMap(value: Any?): Any? = when (val unwrapped = unwrap(value)) {
        is NativeArray, is Function, is NativeDate -> plain(unwrapped, 0)
        is Scriptable -> LinkedHashMap<String, Any?>().also { map ->
            for (id in unwrapped.ids) {
                val key = id.toString()
                map[key] = if (id is Int) ScriptableObject.getProperty(unwrapped, id) else ScriptableObject.getProperty(unwrapped, key)
            }
        }
        else -> plain(unwrapped, 0)
    }

    private fun unwrap(value: Any?): Any? = if (value is Wrapper) value.unwrap() else value

    private fun plain(raw: Any?, depth: Int): Any? {
        if (depth > MAX_DEPTH) throw XlsxValues.invalid("argument is nested deeper than $MAX_DEPTH levels (a value that contains itself?)")
        return when (val value = if (raw is Wrapper) raw.unwrap() else raw) {
            null, is Undefined -> null
            Scriptable.NOT_FOUND -> null
            is CharSequence -> value.toString()
            is Boolean, is Number -> value
            is NativeDate -> Date(value.date.toLong())
            is Function -> value
            is NativeArray -> ArrayList<Any?>(value.length.toInt()).also { list ->
                for (index in 0 until value.length.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) list += plain(value.get(index, value), depth + 1)
            }
            is Scriptable -> LinkedHashMap<String, Any?>().also { map ->
                for (id in value.ids) {
                    val item = if (id is Int) ScriptableObject.getProperty(value, id) else ScriptableObject.getProperty(value, id.toString())
                    if (item !== Scriptable.NOT_FOUND && item !is Undefined) map[id.toString()] = plain(item, depth + 1)
                }
            }
            else -> value
        }
    }

    /**
     * Removes `onProgress` from the options (the last argument when it is an object and not one of the row arguments in
     * [exclude]) and returns it; null when absent.
     * zh-CN: 从选项 (最后一个参数为对象且不属于 [exclude] 中的行参数时) 中移除 `onProgress` 并返回它; 不存在时为 null.
     */
    fun takeProgress(args: MutableList<Any?>, exclude: Set<Int> = emptySet()): Function? {
        if (args.lastIndex in exclude) return null
        val options = args.lastOrNull() as? MutableMap<*, *> ?: return null
        if (!options.containsKey(ON_PROGRESS)) return null
        val value = options[ON_PROGRESS]
        if (value != null && value !is Function) throw XlsxValues.invalid("'options.$ON_PROGRESS' must be a function, got ${XlsxValues.describe(value)}")
        @Suppress("UNCHECKED_CAST")
        (options as MutableMap<String, Any?>).remove(ON_PROGRESS)
        return value
    }

    /** [value] as a script value; [wrap] turns the handles of the object layer into script objects. zh-CN: [value] 的脚本值; [wrap] 把对象层句柄转为脚本对象. */
    fun toJs(cx: Context, scope: VarScope, value: Any?, wrap: (Any) -> Any? = { Context.javaToJS(it, scope) }): Any? = when (value) {
        null, is Unit -> null
        is String, is Boolean -> value
        is Int -> value
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value.toDouble()
        is Number -> value.toDouble()
        is CharSequence -> value.toString()
        is Date -> cx.newObject(scope, "Date", arrayOf<Any?>(value.time.toDouble()))
        is Scriptable -> value
        is List<*> -> cx.newArray(scope, value.map { toJs(cx, scope, it, wrap) }.toTypedArray())
        is Array<*> -> cx.newArray(scope, value.map { toJs(cx, scope, it, wrap) }.toTypedArray())
        is Map<*, *> -> cx.newObject(scope).also { target ->
            for ((key, item) in value) {
                if (key != null) target.put(key.toString(), target, toJs(cx, scope, item, wrap))
            }
        }
        else -> wrap(value)
    }
}
