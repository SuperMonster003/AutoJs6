package org.autojs.autojs.core.debug

import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.BoundFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.JSFunction
import org.mozilla.javascript.LambdaFunction
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Symbol
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.math.BigInteger
import org.mozilla.javascript.Function as JsFunction

/**
 * A value the debugger shows without reading it (P1.5): an accessor whose getter is written in script (it is not called, Q56),
 * or a read that failed. [writable] tells whether a new value can be set (a setter exists).
 * zh-CN: 调试器不读取而直接显示的值 (P1.5): getter 由脚本编写的访问器 (不调用, Q56), 或读取失败. [writable] 表示能否设置新值 (有 setter).
 */
internal class DebugHidden(val text: String, val type: String?, val writable: Boolean) {

    companion object {
        fun accessor(getter: Boolean, setter: Boolean) = DebugHidden(
            text = when {
                getter && setter -> "[Getter/Setter]"
                getter -> "[Getter]"
                else -> "[Setter]"
            },
            type = ACCESSOR,
            writable = setter,
        )

        const val ACCESSOR = "accessor"

        fun error(e: Throwable) = DebugHidden("<error: ${DebugEvaluator.messageOf(e)}>", null, false)
    }

}

/**
 * The text of a value for the debugger (log points, the value column of variables, evaluation results). Run it while the
 * debugger is off the Context ([DebugEvaluator.withoutDebugger]): reading a property may call a getter of Rhino or of the host,
 * never one written in script ([peek]). Texts are cut by UTF-8 bytes ([cutText]).
 * zh-CN: 调试器显示的值文本 (日志点, 变量的值列, 求值结果). 在 Context 暂时没有调试器时调用 ([DebugEvaluator.withoutDebugger]): 读取属性可能调用 Rhino 或宿主的 getter,
 * 但不调用脚本编写的 getter ([peek]). 文本按 UTF-8 字节截断 ([cutText]).
 */
internal object DebugValueFormatter {

    /** Texts longer than this many UTF-8 bytes are cut (contract MAX_VALUE_BYTES). zh-CN: 超过此 UTF-8 字节数的文本被截断 (契约 MAX_VALUE_BYTES). */
    const val MAX_TEXT = 4096

    /**
     * The bound of a clipboard evaluation, which is not cut at [MAX_TEXT]: 1 MiB of text stays within the 8 MiB payload of the
     * contract even when every character is escaped in JSON.
     * zh-CN: 剪贴板求值的上限, 不按 [MAX_TEXT] 截断: 1 MiB 文本即使每个字符在 JSON 中都被转义, 也在契约的 8 MiB 载荷之内.
     */
    const val CLIPBOARD_MAX_BYTES = 1024 * 1024

    private const val PREVIEW_ITEMS = 10
    private const val ELLIPSIS = "..."

    class Text(val text: String, val truncated: Boolean)

    /** The text of [value] as `console.log` would put it, strings without quotes. zh-CN: [value] 的文本, 与 `console.log` 相近, 字符串不加引号. */
    fun display(value: Any?, maxBytes: Int = MAX_TEXT): String = cut(describe(value, 0, false, maxBytes), maxBytes)

    /** Like [display], strings quoted (the value column), and whether it was cut. zh-CN: 与 [display] 相同但字符串加引号 (值列使用), 并给出是否被截断. */
    fun text(value: Any?, maxBytes: Int = MAX_TEXT): Text = cutText(describe(value, 0, true, maxBytes), maxBytes)

    /** Like [display], and whether it was cut (a clipboard evaluation). zh-CN: 与 [display] 相同, 并给出是否被截断 (剪贴板求值使用). */
    fun displayText(value: Any?, maxBytes: Int): Text = cutText(describe(value, 0, false, maxBytes), maxBytes)

    fun cut(text: String, maxBytes: Int): String = cutText(text, maxBytes).text

    /**
     * [text] cut to at most [maxBytes] bytes of UTF-8, the ellipsis included, never inside a surrogate pair.
     * zh-CN: 把 [text] 截到至多 [maxBytes] 个 UTF-8 字节 (含省略号), 不拆开代理对.
     */
    fun cutText(text: String, maxBytes: Int): Text {
        // A char takes at most 3 bytes (a surrogate pair 4 bytes for 2 chars). zh-CN: 一个 char 至多 3 字节 (代理对 2 个 char 共 4 字节).
        if (text.length.toLong() * 3 <= maxBytes) return Text(text, false)
        val budget = maxBytes - ELLIPSIS.length
        var bytes = 0
        var end = -1
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val pair = c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()
            val size = when {
                pair -> 4
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                else -> 3
            }
            if (end < 0 && bytes + size > budget) end = i
            bytes += size
            if (bytes > maxBytes) return Text(text.substring(0, maxOf(end, 0)) + ELLIPSIS, true)
            i += if (pair) 2 else 1
        }
        return Text(text, false)
    }

    /**
     * The type shown for [value]: `typeof` for primitives and functions, the class name for script objects, the Java class
     * name for Java objects.
     * zh-CN: [value] 显示的类型: 原始值与函数为 `typeof` 结果, 脚本对象为类名, Java 对象为 Java 类名.
     */
    fun typeOf(value: Any?): String? = when {
        value == null -> "null"
        value === Scriptable.NOT_FOUND || Undefined.isUndefined(value) -> "undefined"
        value is DebugHidden -> value.type
        value is CharSequence || value is Char -> "string"
        value is Boolean -> "boolean"
        value is BigInteger -> "bigint"
        value is Number -> "number"
        value is Symbol -> "symbol"
        value is Wrapper -> value.unwrap()?.javaClass?.name ?: "null"
        value is JsFunction -> "function"
        value is Scriptable -> if (isProxy(value)) "Proxy" else value.className
        else -> value.javaClass.name
    }

    /** Whether [value] is a Proxy, whose traps are script code. zh-CN: [value] 是否为 Proxy (其 trap 是脚本代码). */
    fun isProxy(value: Any?) = value != null && value.javaClass.name == PROXY_CLASS

    private const val PROXY_CLASS = "org.mozilla.javascript.NativeProxy"

    /** Whether [f] is written in script (a getter that is not called, Q56). zh-CN: [f] 是否为脚本编写的函数 (这样的 getter 不调用, Q56). */
    fun isScript(f: Any?) = f is JSFunction || f is BoundFunction

    /** A string id that is an array index becomes the index. zh-CN: 是数组下标的字符串 id 转为下标. */
    fun normalizeId(id: Any): Any {
        if (id !is String || id.isEmpty() || id.length > 10) return id
        if (id.length > 1 && id[0] == '0') return id
        for (c in id) if (c !in '0'..'9') return id
        val n = id.toLong()
        return if (n <= Int.MAX_VALUE) n.toInt() else id
    }

    fun hasOwn(obj: Scriptable, id: Any): Boolean = when (id) {
        is Int -> obj.has(id, obj)
        is Symbol -> obj.has(id, obj)
        else -> obj.has(id.toString(), obj)
    }

    private fun getOwn(obj: Scriptable, id: Any, start: Scriptable): Any? = when (id) {
        is Int -> obj.get(id, start)
        is Symbol -> obj.get(id, start)
        else -> obj.get(id.toString(), start)
    }

    /**
     * The value of property [id] of [obj], inherited too, without calling a getter written in script: in a listing such a
     * getter gives a [DebugHidden] marker and the other getters (Rhino, the host, Java beans) are called (Q56); for a hover
     * ([hover]) only the getters of Rhino's built-in objects are called, any other getter or a Proxy fails with
     * [DebugError.EVALUATION_SIDE_EFFECT] (Q58). [Scriptable.NOT_FOUND] when there is no such property.
     * zh-CN: [obj] 的属性 [id] (含继承) 的值, 不调用脚本编写的 getter: 列表中这样的 getter 得到 [DebugHidden] 标记, 其他 getter (Rhino, 宿主, Java bean) 照常调用 (Q56);
     * 悬停 ([hover]) 只调用 Rhino 内置对象的 getter, 其他 getter 或 Proxy 以 [DebugError.EVALUATION_SIDE_EFFECT] 失败 (Q58). 没有该属性时为 [Scriptable.NOT_FOUND].
     */
    fun peek(obj: Scriptable, rawId: Any, hover: Boolean = false): Any? {
        val id = normalizeId(rawId)
        val cx = Context.getCurrentContext()
        var o: Scriptable? = obj
        var depth = 0
        while (o != null && depth++ < MAX_PROTOTYPE_DEPTH) {
            if (isProxy(o)) {
                if (hover) throw sideEffect()
                return DebugHidden("[Proxy]", "Proxy", false)
            }
            if (o is ScriptableObject && cx != null) {
                val desc = try {
                    o.getOwnPropertyDescriptor(cx, id)
                } catch (e: RuntimeException) {
                    if (hover) throw sideEffect()
                    return DebugHidden.error(e)
                }
                if (desc != null) return fromDescriptor(o, obj, id, desc, hover)
            } else if (hover) {
                // Host objects that are not script objects (Java wrappers are read by the caller). zh-CN: 非脚本对象的宿主对象 (Java 包装对象由调用方读取).
                throw sideEffect()
            }
            if (hasOwn(o, id)) {
                return try {
                    getOwn(o, id, obj)
                } catch (e: RuntimeException) {
                    if (hover || DebugEvaluator.mustPropagate(e)) throw e
                    DebugHidden.error(e)
                }
            }
            o = o.prototype
        }
        return Scriptable.NOT_FOUND
    }

    private const val MAX_PROTOTYPE_DEPTH = 1000

    private fun fromDescriptor(owner: ScriptableObject, start: Scriptable, id: Any, desc: ScriptableObject.DescriptorInfo, hover: Boolean): Any? {
        val getter = desc.getter as? JsFunction
        val setter = desc.setter as? JsFunction
        if (getter == null && setter == null) {
            val value = desc.value
            return if (value === Scriptable.NOT_FOUND) Undefined.instance else value
        }
        if (getter != null && !isScript(getter)) {
            if (hover && getter !is LambdaFunction) throw sideEffect()
            return try {
                getOwn(owner, id, start)
            } catch (e: RuntimeException) {
                if (hover || DebugEvaluator.mustPropagate(e)) throw e
                DebugHidden.error(e)
            }
        }
        if (hover) throw sideEffect()
        return DebugHidden.accessor(getter != null, setter != null)
    }

    fun sideEffect() = DebugException(DebugError.EVALUATION_SIDE_EFFECT, "the expression may call a function or a getter")

    private fun describe(value: Any?, depth: Int, quote: Boolean, limit: Int): String = when {
        value == null -> "null"
        value === Scriptable.NOT_FOUND || Undefined.isUndefined(value) -> "undefined"
        value is DebugHidden -> value.text
        value is CharSequence -> string(value, quote, limit)
        value is Char -> string(value.toString(), quote, limit)
        value is Boolean -> value.toString()
        value is BigInteger -> "${value}n"
        value is Double || value is Float -> ScriptRuntime.numberToString((value as Number).toDouble(), 10)
        value is Number -> value.toString()
        value is Symbol -> value.toString()
        value is Wrapper -> java(value.unwrap(), depth, quote, limit)
        value is BaseFunction -> "function ${value.functionName.orEmpty()}()"
        isProxy(value) -> "Proxy"
        value is NativeArray -> array(value, depth, limit)
        value is Scriptable -> scriptable(value, depth, limit)
        else -> java(value, depth, quote, limit)
    }

    // A long string is shortened before it is quoted: limit + 1 chars take more than limit bytes, so the cut still marks it.
    // zh-CN: 长字符串在加引号之前先缩短: limit + 1 个 char 超过 limit 字节, 因此之后的截断仍会标记.
    private fun string(text: CharSequence, quote: Boolean, limit: Int): String {
        val s = if (text.length > limit) text.subSequence(0, limit + 1).toString() else text.toString()
        return if (quote) quoted(s) else s
    }

    private fun array(array: NativeArray, depth: Int, limit: Int): String {
        val length = array.length
        if (depth > 0) return "Array($length)"
        val count = minOf(length, PREVIEW_ITEMS.toLong()).toInt()
        val items = (0 until count).map { describe(peek(array, it), depth + 1, true, limit) }
        return items.joinToString(", ", "[", if (length > count) ", $ELLIPSIS]" else "]")
    }

    private fun scriptable(obj: Scriptable, depth: Int, limit: Int): String {
        val className = obj.className
        if (className == "Error") return errorText(obj)
        if (className == "Date" || className == "RegExp" || className == "String" || className == "Number" || className == "Boolean") {
            return try {
                ScriptRuntime.toString(obj)
            } catch (e: RuntimeException) {
                if (DebugEvaluator.mustPropagate(e)) throw e
                className
            }
        }
        if (depth > 0) return if (className == "Object") "{...}" else className
        val ids = try {
            obj.ids
        } catch (e: RuntimeException) {
            if (DebugEvaluator.mustPropagate(e)) throw e
            emptyArray()
        }
        val count = minOf(ids.size, PREVIEW_ITEMS)
        val entries = (0 until count).map { i ->
            val id = ids[i]
            "${id}: ${describe(peek(obj, id), depth + 1, true, limit)}"
        }
        val prefix = if (className == "Object") "" else "$className "
        return entries.joinToString(", ", "$prefix{", if (ids.size > count) ", $ELLIPSIS}" else "}")
    }

    private fun errorText(obj: Scriptable): String {
        val name = (peek(obj, "name") as? CharSequence)?.toString() ?: "Error"
        val message = (peek(obj, "message") as? CharSequence)?.toString().orEmpty()
        return if (message.isEmpty()) name else "$name: $message"
    }

    /** The short name of a Java class, its full name when it has none (an anonymous class). zh-CN: Java 类的短名, 没有时 (匿名类) 用全名. */
    fun javaTypeName(type: Class<*>): String = type.simpleName.ifEmpty { type.name }

    private fun java(value: Any?, depth: Int, quote: Boolean, limit: Int): String {
        if (value == null) return "null"
        if (value is CharSequence) return string(value, quote, limit)
        val type = value.javaClass
        return try {
            when {
                type.isArray -> {
                    val length = java.lang.reflect.Array.getLength(value)
                    val head = "${javaTypeName(type.componentType!!)}[$length]"
                    if (depth > 0) return head
                    val count = minOf(length, PREVIEW_ITEMS)
                    val items = (0 until count).map { describe(java.lang.reflect.Array.get(value, it), depth + 1, true, limit) }
                    items.joinToString(", ", "$head [", if (length > count) ", $ELLIPSIS]" else "]")
                }
                value is Map<*, *> -> {
                    val head = "${javaTypeName(type)}(${value.size})"
                    if (depth > 0) return head
                    val items = value.entries.asSequence().take(PREVIEW_ITEMS).map { (k, v) ->
                        "${describe(k, depth + 1, true, limit)} => ${describe(v, depth + 1, true, limit)}"
                    }.toList()
                    items.joinToString(", ", "$head {", if (value.size > items.size) ", $ELLIPSIS}" else "}")
                }
                value is Collection<*> -> {
                    val head = "${javaTypeName(type)}(${value.size})"
                    if (depth > 0) return head
                    val items = value.asSequence().take(PREVIEW_ITEMS).map { describe(it, depth + 1, true, limit) }.toList()
                    items.joinToString(", ", "$head [", if (value.size > items.size) ", $ELLIPSIS]" else "]")
                }
                else -> value.toString() ?: type.name
            }
        } catch (e: Exception) {
            if (DebugEvaluator.mustPropagate(e)) throw e
            type.name
        } catch (e: LinkageError) {
            type.name
        }
    }

    fun quoted(text: String): String {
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
