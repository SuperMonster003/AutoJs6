package org.autojs.autojs.core.debug

import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Symbol
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.math.BigInteger

/**
 * The text of a value for the debugger (log points, the value column of variables). Run it while the debugger is off the
 * Context ([DebugEvaluator.withoutDebugger]): reading a property may call a getter.
 * zh-CN: 调试器显示的值文本 (日志点, 变量的值列). 在 Context 暂时没有调试器时调用 ([DebugEvaluator.withoutDebugger]): 读取属性可能调用 getter.
 */
internal object DebugValueFormatter {

    /** Strings longer than this are cut (P1.5: 4 KiB). zh-CN: 超过此长度的字符串被截断 (P1.5: 4 KiB). */
    const val MAX_TEXT = 4096

    private const val PREVIEW_ITEMS = 10
    private const val ELLIPSIS = "..."

    /** The text of [value] as `console.log` would put it, strings without quotes. zh-CN: [value] 的文本, 与 `console.log` 相近, 字符串不加引号. */
    fun display(value: Any?, maxLength: Int = MAX_TEXT): String = cut(describe(value, depth = 0, quote = false), maxLength)

    /** Like [display], strings quoted (the value column). zh-CN: 与 [display] 相同, 但字符串加引号 (值列使用). */
    fun preview(value: Any?, maxLength: Int = MAX_TEXT): String = cut(describe(value, depth = 0, quote = true), maxLength)

    fun cut(text: String, maxLength: Int) = if (text.length <= maxLength) text else text.substring(0, maxLength) + ELLIPSIS

    private fun describe(value: Any?, depth: Int, quote: Boolean): String = when {
        value == null -> "null"
        Undefined.isUndefined(value) -> "undefined"
        value is CharSequence -> if (quote) quoted(value.toString()) else value.toString()
        value is Boolean -> value.toString()
        value is BigInteger -> "${value}n"
        value is Double || value is Float -> ScriptRuntime.numberToString((value as Number).toDouble(), 10)
        value is Number -> value.toString()
        value is Symbol -> value.toString()
        value is Wrapper && value !is Scriptable -> java(value.unwrap())
        value is Wrapper -> java(value.unwrap())
        value is BaseFunction -> "function ${value.functionName.orEmpty()}()"
        value is NativeArray -> array(value, depth)
        value is Scriptable -> scriptable(value, depth)
        else -> java(value)
    }

    private fun array(array: NativeArray, depth: Int): String {
        val length = array.length
        if (depth > 0) return "Array($length)"
        val count = minOf(length, PREVIEW_ITEMS.toLong()).toInt()
        val items = (0 until count).map { describe(ScriptableObject.getProperty(array, it), depth + 1, quote = true) }
        return items.joinToString(", ", "[", if (length > count) ", $ELLIPSIS]" else "]")
    }

    private fun scriptable(obj: Scriptable, depth: Int): String {
        val className = obj.className
        if (className == "Error") return ScriptRuntime.toString(obj)
        if (className == "Date" || className == "RegExp" || className == "String" || className == "Number" || className == "Boolean") {
            return ScriptRuntime.toString(obj)
        }
        if (depth > 0) return if (className == "Object") "{...}" else className
        val ids = obj.ids
        val count = minOf(ids.size, PREVIEW_ITEMS)
        val entries = (0 until count).map { i ->
            val id = ids[i]
            val v = when (id) {
                is Int -> ScriptableObject.getProperty(obj, id)
                is Symbol -> ScriptableObject.getProperty(obj, id)
                else -> ScriptableObject.getProperty(obj, id.toString())
            }
            "${id}: ${describe(v, depth + 1, quote = true)}"
        }
        val prefix = if (className == "Object") "" else "$className "
        return entries.joinToString(", ", "$prefix{", if (ids.size > count) ", $ELLIPSIS}" else "}")
    }

    private fun java(value: Any?): String {
        if (value == null) return "null"
        if (value is CharSequence) return value.toString()
        return try {
            value.toString()
        } catch (e: RuntimeException) {
            value.javaClass.name
        }
    }

    private fun quoted(text: String): String {
        val sb = StringBuilder(text.length + 2).append('"')
        for (c in text) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

}
