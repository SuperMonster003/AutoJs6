package org.autojs.autojs.core.debug

import org.mozilla.javascript.CompilerEnvirons
import org.mozilla.javascript.Context
import org.mozilla.javascript.DataWatches
import org.mozilla.javascript.ErrorReporter
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeJavaArray
import org.mozilla.javascript.NativeJavaClass
import org.mozilla.javascript.NativeJavaMap
import org.mozilla.javascript.NativeJavaPackage
import org.mozilla.javascript.Parser
import org.mozilla.javascript.Script
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Symbol
import org.mozilla.javascript.Token
import org.mozilla.javascript.TopLevel
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.WithScope
import org.mozilla.javascript.Wrapper
import org.mozilla.javascript.ast.AstNode
import org.mozilla.javascript.ast.AstRoot
import org.mozilla.javascript.ast.ElementGet
import org.mozilla.javascript.ast.ExpressionStatement
import org.mozilla.javascript.ast.KeywordLiteral
import org.mozilla.javascript.ast.Name
import org.mozilla.javascript.ast.NumberLiteral
import org.mozilla.javascript.ast.ParenthesizedExpression
import org.mozilla.javascript.ast.PropertyGet
import org.mozilla.javascript.ast.StringLiteral
import org.mozilla.javascript.ast.UnaryExpression
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.math.BigInteger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.mozilla.javascript.Function as JsFunction

/** The kind of a scope of a frame (P1.5). zh-CN: 帧的作用域种类 (P1.5). */
enum class DebugScopeKind(val key: String) {
    LOCALS("locals"),
    CLOSURE("closure"),
    GLOBAL("global"),
}

/**
 * A scope of a frame (DAP `scopes`). [namedVariables] is null for the global scope, which is [expensive] (hundreds of names).
 * zh-CN: 帧的一个作用域 (DAP `scopes`). 全局作用域的 [namedVariables] 为 null, 且为 [expensive] (数百个名称).
 */
data class DebugScopeInfo(
    val name: String,
    val kind: DebugScopeKind,
    val variablesReference: Int,
    val namedVariables: Int?,
    val expensive: Boolean,
)

/** The children asked for by `variables.list`: indexed (elements) or named (properties). zh-CN: `variables.list` 所要的子项: 按下标 (元素) 或按名称 (属性). */
enum class VariablesFilter(val key: String) {
    INDEXED("indexed"),
    NAMED("named"),
}

/**
 * A variable or a child of a value (DAP `variables`). [variablesReference] is 0 for a value with no children; it ends when the
 * thread continues. [evaluateName] is an expression that reads the variable in the frame, null when there is none.
 * zh-CN: 一个变量或值的一个子项 (DAP `variables`). 没有子项的值 [variablesReference] 为 0; 线程继续后引用作废. [evaluateName] 为在帧中读取该变量的表达式, 没有时为 null.
 */
data class DebugVariable(
    val name: String,
    val value: String,
    val type: String?,
    val variablesReference: Int,
    val namedVariables: Int?,
    val indexedVariables: Int?,
    val evaluateName: String?,
    val valueTruncated: Boolean,
    val readOnly: Boolean,
)

/**
 * Where an evaluation comes from (DAP `evaluate` context): a hover fails with [DebugError.EVALUATION_SIDE_EFFECT] when the
 * expression may call a function or a getter written in script; the console (repl) and the clipboard also run statements;
 * a clipboard result is not cut at [DebugValueFormatter.MAX_TEXT].
 * zh-CN: 求值的来源 (DAP `evaluate` 的 context): 悬停在表达式可能调用函数或脚本编写的 getter 时以 [DebugError.EVALUATION_SIDE_EFFECT] 失败; 控制台 (repl) 与剪贴板也可执行语句;
 * 剪贴板结果不按 [DebugValueFormatter.MAX_TEXT] 截断.
 */
enum class EvaluateContext(val key: String) {
    WATCH("watch"),
    HOVER("hover"),
    REPL("repl"),
    CLIPBOARD("clipboard"),
}

/** The result of an evaluation, expandable like a variable. zh-CN: 求值结果, 可像变量一样展开. */
data class DebugEvaluation(
    val result: String,
    val type: String?,
    val variablesReference: Int,
    val namedVariables: Int?,
    val indexedVariables: Int?,
    val valueTruncated: Boolean,
)

/**
 * A completion item (DAP `completions`): [label] replaces [length] chars from the 1-based column [start] of the line.
 * zh-CN: 一个补全项 (DAP `completions`): [label] 替换该行从第 [start] 列 (从 1 开始) 起的 [length] 个字符.
 */
data class DebugCompletionItem(val label: String, val type: String?, val start: Int, val length: Int)

/** A page of the frames of a stopped thread, the innermost first. zh-CN: 已停下线程的一页帧, 最内层在前. */
data class DebugStackPage(val frames: List<DebugFrameInfo>, val totalFrames: Int)

/**
 * An id given out while a thread is stopped (P1.5): a frame, a scope of a frame, or a value with children. The ids of a thread
 * end when it continues ([DebugError.NO_SUCH_REFERENCE] / [DebugError.NO_SUCH_FRAME] after that); they are never reused.
 * zh-CN: 线程停下期间发出的 id (P1.5): 帧, 帧的作用域, 或有子项的值. 线程继续后其 id 全部作废 (之后为 [DebugError.NO_SUCH_REFERENCE] / [DebugError.NO_SUCH_FRAME]); id 不会复用.
 */
internal sealed class DebugHandle(val thread: DebugThread, val frame: DebugStackFrame?) {

    class Frame(thread: DebugThread, frame: DebugStackFrame) : DebugHandle(thread, frame)

    class Scope(thread: DebugThread, frame: DebugStackFrame, val kind: DebugScopeKind) : DebugHandle(thread, frame)

    class Value(thread: DebugThread, frame: DebugStackFrame?, val value: Any, val evaluateName: String?) : DebugHandle(thread, frame)

}

/**
 * Work of a frontend that runs on a stopped thread, in its Context ([DebugTarget.runOn]): the scope chain and the values of a
 * frame are read where they live, and an evaluation runs as the script would.
 * zh-CN: 前端交给已停下线程执行的工作, 在其 Context 中运行 ([DebugTarget.runOn]): 帧的作用域链与值在其所属线程读取, 求值与脚本自身的执行方式一致.
 */
internal class DebugTask<T>(private val block: (Context) -> T) {

    private val done = CountDownLatch(1)

    @Volatile
    private var result: Any? = null

    @Volatile
    private var error: Throwable? = null

    fun run(cx: Context) {
        try {
            result = block(cx)
        } catch (e: Throwable) {
            error = e
            // The script is being stopped: the thread leaves its stop. zh-CN: 脚本正在被停止: 线程离开停下状态.
            if (DebugEvaluator.mustPropagate(e)) Thread.currentThread().interrupt()
        } finally {
            done.countDown()
        }
    }

    fun fail(e: Throwable) {
        if (done.count == 0L) return
        error = e
        done.countDown()
    }

    @Suppress("UNCHECKED_CAST")
    fun await(timeoutMillis: Long): T {
        if (!done.await(timeoutMillis, TimeUnit.MILLISECONDS)) throw DebugException(DebugError.EVALUATION_TIMEOUT, "timeout")
        error?.let { throw it }
        return result as T
    }

}

/**
 * The entry of a variable: its value and whether it is read-only are read only for the entries of a page.
 * zh-CN: 变量条目: 其值与是否只读只对当前页的条目读取.
 */
internal class DebugEntry(
    val name: String,
    val evaluateName: String?,
    val read: () -> Any?,
    val readOnly: () -> Boolean = NO,
) {
    companion object {
        val YES: () -> Boolean = { true }
        val NO: () -> Boolean = { false }
    }
}

/**
 * The public members of the Java classes seen by a target, read once per class: fields, and bean properties of getters
 * (`getX` / `isX` with no argument) with their setters (P1.5). Kept by the target, so the classes of a script are not held
 * after it ends.
 * zh-CN: 目标见过的 Java 类的公开成员, 每个类只读取一次: 字段, 以及 getter (无参的 `getX` / `isX`) 的 bean 属性与其 setter (P1.5). 由目标持有, 脚本结束后不再引用其类.
 */
internal class DebugJavaMembers {

    class Member(val name: String, val field: Field?, val getter: Method?, val setter: Method?, val shadowedByMethod: Boolean) {

        // `this.field`: a bare `field` in an accessor is the backing field. zh-CN: `this.field`: 访问器中单独的 `field` 指幕后字段.
        val readOnly: Boolean get() = this.field?.let { Modifier.isFinal(it.modifiers) } ?: (setter == null)

        fun read(obj: Any?): Any? = try {
            if (field != null) field.get(obj) else getter!!.invoke(obj)
        } catch (e: InvocationTargetException) {
            throw e.targetException ?: e
        }

        fun write(obj: Any?, value: Any?) {
            try {
                if (field != null) {
                    field.set(obj, Context.jsToJava(value, field.type))
                } else {
                    val setter = setter ?: throw DebugException(DebugError.INVALID_ARGUMENTS, "$name is read-only")
                    setter.invoke(obj, Context.jsToJava(value, setter.parameterTypes[0]))
                }
            } catch (e: InvocationTargetException) {
                throw e.targetException ?: e
            }
        }

        // A bean property whose name is also the name of a method reads as the method in script. zh-CN: 与方法同名的 bean 属性在脚本中读到的是方法.
        fun evaluateName(path: String) = if (shadowedByMethod && getter != null) "$path.${getter.name}()" else "$path.$name"

    }

    private val instance = ConcurrentHashMap<Class<*>, List<Member>>()
    private val statics = ConcurrentHashMap<Class<*>, List<Member>>()

    fun of(type: Class<*>, static: Boolean): List<Member> {
        val cache = if (static) statics else instance
        cache[type]?.let { return it }
        val members = try {
            scan(type, static)
        } catch (e: Exception) {
            emptyList()
        } catch (e: LinkageError) {
            emptyList()
        }
        return cache.putIfAbsent(type, members) ?: members
    }

    /** Whether reading [name] of [type] in script calls a getter (a bean property). zh-CN: 在脚本中读取 [type] 的 [name] 是否会调用 getter (bean 属性). */
    fun isBean(type: Class<*>, name: String): Boolean {
        val methods = type.methods
        if (type.fields.any { it.name == name } || methods.any { it.name == name }) return false
        return methods.any { m -> arity(m) == 0 && beanSuffix(m)?.let(::decapitalize) == name }
    }

    private fun scan(type: Class<*>, static: Boolean): List<Member> {
        val members = LinkedHashMap<String, Member>()
        for (f in type.fields) {
            if (Modifier.isStatic(f.modifiers) != static) continue
            accessible(f)
            members.putIfAbsent(f.name, Member(f.name, f, null, null, false))
        }
        if (!static) {
            val methods = type.methods
            val methodNames = methods.mapTo(HashSet()) { it.name }
            for (m in methods) {
                if (Modifier.isStatic(m.modifiers) || arity(m) != 0) continue
                val suffix = beanSuffix(m) ?: continue
                val name = decapitalize(suffix)
                if (members.containsKey(name)) continue
                val setter = methods.firstOrNull {
                    it.name == "set$suffix" && arity(it) == 1 && !Modifier.isStatic(it.modifiers)
                }
                accessible(m)
                setter?.let(::accessible)
                members[name] = Member(name, null, m, setter, name in methodNames)
            }
        }
        return members.values.sortedWith { a, b -> NAME_ORDER.compare(a.name, b.name) }
    }

    // A method whose signature names a class this Android version lacks (on API 28, the getter of
    // AccessibilityNodeInfo.ExtraRenderingInfo inherited by UiObject) is skipped, not the whole class.
    // zh-CN: 签名中含当前 Android 版本缺少的类的方法 (API 28 上 UiObject 继承的 AccessibilityNodeInfo.ExtraRenderingInfo getter) 跳过, 而不是整个类.
    private fun arity(m: Method): Int = try {
        m.parameterTypes.size
    } catch (e: LinkageError) {
        -1
    }

    private fun beanSuffix(m: Method): String? {
        val n = m.name
        val ret = try {
            m.returnType
        } catch (e: LinkageError) {
            return null
        }
        val suffix = when {
            n.length > 3 && n.startsWith("get") && ret != Void.TYPE && n != "getClass" -> n.substring(3)
            n.length > 2 && n.startsWith("is") && (ret == java.lang.Boolean.TYPE || ret == java.lang.Boolean::class.java) -> n.substring(2)
            else -> return null
        }
        return if (suffix[0].isUpperCase()) suffix else null
    }

    // The rule of Rhino and of java.beans.Introspector: "URL" stays, "Text" becomes "text". zh-CN: Rhino 与 java.beans.Introspector 的规则: "URL" 不变, "Text" 变为 "text".
    private fun decapitalize(suffix: String): String {
        if (suffix.length > 1 && suffix[1].isUpperCase()) return suffix
        return suffix[0].lowercaseChar() + suffix.substring(1)
    }

    // A public member of a class that is not public needs it to be called. zh-CN: 非公开类的公开成员需要它才能调用.
    @Suppress("DEPRECATION")
    private fun accessible(member: java.lang.reflect.AccessibleObject) {
        try {
            member.isAccessible = true
        } catch (e: RuntimeException) {
            // The member stays as it is; a read shows the error. zh-CN: 保持原样; 读取时显示错误.
        }
    }

    companion object {
        val NAME_ORDER = Comparator<String> { a, b ->
            val c = a.compareTo(b, ignoreCase = true)
            if (c != 0) c else a.compareTo(b)
        }
    }

}

/**
 * Reads and changes the state of a stopped thread for a frontend (3-Probe Debugger ROADMAP P1.5): scopes, variables and their
 * children, evaluation and completions. It runs on that thread ([DebugTarget.runOn]) while the debugger is off its Context, so
 * nothing here stops at a breakpoint (Q57); getters written in script are not called while listing (Q56).
 * zh-CN: 为前端读取与修改已停下线程的状态 (3-Probe Debugger ROADMAP P1.5): 作用域, 变量及其子项, 求值与补全. 在该线程上运行 ([DebugTarget.runOn]), 其 Context 上暂时没有调试器,
 * 因此这里的代码不会在断点处停下 (Q57); 列出变量时不调用脚本编写的 getter (Q56).
 */
internal class DebugInspector(private val cx: Context, private val target: DebugTarget, private val thread: DebugThread) {

    private class Place(val scope: VarScope, val thisObj: Any?)

    private class Shape(val named: Int?, val indexed: Int?)

    // The named children are listed only when a page needs them: the ids of a large array are not read for its elements.
    // zh-CN: 具名子项只在某页需要时才列出: 读取大数组的元素时不读取其全部 id.
    private class Children(named: () -> List<DebugEntry>, val indexedCount: Int, val indexed: (Int, Int) -> List<DebugEntry>) {

        constructor(named: List<DebugEntry>, indexedCount: Int, indexed: (Int, Int) -> List<DebugEntry>) : this({ named }, indexedCount, indexed)

        val named: List<DebugEntry> by lazy(LazyThreadSafetyMode.NONE, named)

        fun page(filter: VariablesFilter?, start: Int, count: Int): List<DebugEntry> = when (filter) {
            VariablesFilter.NAMED -> slice(named, start, count)
            VariablesFilter.INDEXED -> indexedPage(start, count)
            null -> if (start < named.size) {
                val head = slice(named, start, count)
                if (head.size < count) head + indexedPage(0, count - head.size) else head
            } else {
                indexedPage(start - named.size, count)
            }
        }

        fun indexedPage(start: Int, count: Int): List<DebugEntry> =
            if (start >= indexedCount || count <= 0) emptyList() else indexed(start, minOf(count, indexedCount - start))

        private fun slice(list: List<DebugEntry>, start: Int, count: Int): List<DebugEntry> =
            if (start >= list.size) emptyList() else list.subList(start, minOf(list.size, start + count))

    }

    // The scopes of a frame from the inside out: the current scope of the interpreter frame (block scopes in front), up to the
    // declaration scope of the function (locals), then up to the top level (closure). A frame with no activation keeps its
    // variables in registers, read through the register view of Rhino; a script keeps them in its scopes and the top level.
    // zh-CN: 帧的作用域, 由内向外: 解释器帧的当前作用域 (块作用域在前), 到函数的声明作用域为止是局部, 再到顶层为止是闭包. 没有 activation 的帧把变量放在寄存器中,
    // 通过 Rhino 的寄存器视图读取; 脚本的变量在其作用域与顶层中.
    private inner class ScopeLayout(val frame: DebugStackFrame) {
        val isFunction = frame.script.isFunction
        val view: VarScope?
        val top: TopLevel?
        val locals = ArrayList<VarScope>()
        val closure = ArrayList<VarScope>()

        init {
            val scope = frame.scope
            view = if (isFunction && scope != null && scope.javaClass === DebugStackFrame.registerView) scope else null
            val call = frame.interpreterFrame(cx)
            val current: VarScope? = call?.scope ?: view?.parentScope ?: scope
            val declaration: VarScope? = when {
                !isFunction -> null
                call != null -> call.fnOrScript?.declarationScope
                view == null -> scope?.parentScope
                else -> null
            }
            var s = current
            var inClosure = false
            var found: TopLevel? = null
            var depth = 0
            while (s != null && depth++ < MAX_SCOPE_DEPTH) {
                if (s is TopLevel) {
                    found = s
                    break
                }
                if (s === declaration) inClosure = true
                if (s !== view) (if (inClosure) closure else locals).add(s)
                s = s.parentScope
            }
            top = found ?: current?.let(::topLevelOf)
        }

        val topOwn: Set<String> by lazy { ownNames(top) }

        fun entries(kind: DebugScopeKind): List<DebugEntry> = when (kind) {
            DebugScopeKind.LOCALS -> localEntries()
            DebugScopeKind.CLOSURE -> ArrayList<DebugEntry>().also { out ->
                val seen = HashSet<String>()
                for (s in closure) addScope(s, seen, out, function = true)
            }
            DebugScopeKind.GLOBAL -> top?.let { globalEntries(it, topOwn) } ?: emptyList()
        }

        private fun localEntries(): List<DebugEntry> {
            val out = ArrayList<DebugEntry>()
            val seen = HashSet<String>()
            if (isFunction) {
                seen += THIS
                out += DebugEntry(THIS, THIS, { frame.thisObj }, DebugEntry.YES)
            }
            for (s in locals) addScope(s, seen, out, isFunction)
            view?.let { addView(it, seen, out) }
            val top = top
            if (!isFunction && top != null) {
                for (name in topOwn) if (seen.add(name)) out += topEntry(top, name)
                val script = frame.script
                for (i in 0 until script.paramAndVarCount) {
                    val name = script.getParamOrVarName(i) ?: continue
                    if (seen.add(name)) out += topEntry(top, name)
                }
            }
            return out
        }

        private fun topEntry(top: TopLevel, name: String) = DebugEntry(
            name,
            name,
            { if (name in topOwn) top.get(name, top) else DebugValueFormatter.peek(top.globalThis, name) },
            { if (name in topOwn) top.isConst(cx, name) else isReadOnlyProperty(top.globalThis, name) },
        )

        private fun addView(view: VarScope, seen: MutableSet<String>, out: MutableList<DebugEntry>) {
            val names = LinkedHashSet<String>()
            val script = frame.script
            for (i in 0 until script.paramAndVarCount) script.getParamOrVarName(i)?.let { names += it }
            for (id in view.ids) if (id is String) names += id
            for (name in names) {
                if (isTemporary(name) || !view.has(name, view) || !seen.add(name)) continue
                out += DebugEntry(name, name, { view.get(name, view) }, { view.isConst(cx, name) })
            }
        }

        // Whether [name] is a variable of these scopes, to change it there. zh-CN: [name] 是否为这些作用域的变量, 用于在那里修改它.
        fun assign(kind: DebugScopeKind, name: String, value: Any?): Boolean {
            when (kind) {
                DebugScopeKind.LOCALS -> {
                    for (s in locals) if (assignIn(s, name, value)) return true
                    view?.let { if (assignIn(it, name, value)) return true }
                    val top = top
                    if (!isFunction && top != null && (name in topOwn || isDeclared(name))) {
                        assignTop(top, topOwn, name, value)
                        return true
                    }
                }
                DebugScopeKind.CLOSURE -> for (s in closure) if (assignIn(s, name, value)) return true
                DebugScopeKind.GLOBAL -> {
                    val top = top ?: return false
                    if (name in topOwn || ScriptableObject.hasProperty(top.globalThis, name)) {
                        assignTop(top, topOwn, name, value)
                        return true
                    }
                }
            }
            return false
        }

        private fun isDeclared(name: String): Boolean {
            val script = frame.script
            for (i in 0 until script.paramAndVarCount) if (script.getParamOrVarName(i) == name) return true
            return false
        }

        // Where [name] of these scopes lives, for a data breakpoint (P10.2b), found as [assign] finds it.
        // zh-CN: [name] 在这些作用域中的位置, 用于数据断点 (P10.2b), 查找方式与 [assign] 相同.
        fun locate(kind: DebugScopeKind, name: String): DataResolution? {
            when (kind) {
                DebugScopeKind.LOCALS -> {
                    for (s in locals) locateIn(s, name, null)?.let { return it }
                    view?.let { v -> locateIn(v, name, frame)?.let { return it } }
                    val top = top
                    if (!isFunction && top != null && (name in topOwn || isDeclared(name))) return variableAt(top, name, null)
                }
                DebugScopeKind.CLOSURE -> for (s in closure) locateIn(s, name, null)?.let { return it }
                DebugScopeKind.GLOBAL -> {
                    val top = top ?: return null
                    if (name in topOwn || ScriptableObject.hasProperty(top.globalThis, name)) return variableAt(top, name, null)
                }
            }
            return null
        }
    }

    private fun addScope(s: VarScope, seen: MutableSet<String>, out: MutableList<DebugEntry>, function: Boolean) {
        if (s is WithScope) {
            val obj = s.getObject()
            if (DebugValueFormatter.isProxy(obj)) return
            for (id in obj.ids) {
                val key = DebugValueFormatter.normalizeId(id)
                val name = key.toString()
                if (seen.add(name)) out += DebugEntry(name, identifierOrNull(name), { DebugValueFormatter.peek(obj, key) }, { isReadOnlyProperty(obj, key) })
            }
            return
        }
        for (id in s.ids) {
            if (id !is String || (function && isTemporary(id)) || !seen.add(id)) continue
            out += DebugEntry(id, id, { s.get(id, s) }, { s.isConst(cx, id) })
        }
    }

    // [registers] is the frame of a register view (its locals end with the frame). zh-CN: [registers] 为寄存器视图所属的帧 (其局部变量随帧结束).
    private fun locateIn(s: VarScope, name: String, registers: DebugStackFrame?): DataResolution? {
        if (s is WithScope) {
            val obj = s.getObject()
            if (DebugValueFormatter.isProxy(obj) || !ScriptableObject.hasProperty(obj, name)) return null
            return propertyAt(obj, name, name)
        }
        if (!s.has(name, s)) return null
        return variableAt(s, name, registers)
    }

    private fun variableAt(s: VarScope, name: String, registers: DebugStackFrame?): DataResolution {
        val problem = dataProblemOf(DataWatches.checkVariable(s, name))
        if (problem != null) return DataResolution(null, name, problem)
        return DataResolution(DataLocation(s, name, true, registers, thread, name), name, null)
    }

    private fun propertyAt(obj: Scriptable, key: Any, description: String): DataResolution {
        val problem = dataProblemOf(DataWatches.checkProperty(obj, key))
        if (problem != null) return DataResolution(null, description, problem)
        return DataResolution(DataLocation(obj, key, false, null, thread, description), description, null)
    }

    private fun assignIn(s: VarScope, name: String, value: Any?): Boolean {
        if (s is WithScope) {
            val obj = s.getObject()
            if (DebugValueFormatter.isProxy(obj) || !ScriptableObject.hasProperty(obj, name)) return false
            if (isReadOnlyProperty(obj, name)) throw readOnly(name)
            ScriptableObject.putProperty(obj, name, value)
            return true
        }
        if (!s.has(name, s)) return false
        if (s.isConst(cx, name)) throw readOnly(name)
        s.put(name, s, value)
        return true
    }

    private fun assignTop(top: TopLevel, own: Set<String>, name: String, value: Any?) {
        if (name in own) {
            if (top.isConst(cx, name)) throw readOnly(name)
            top.put(name, top, value)
        } else {
            if (isReadOnlyProperty(top.globalThis, name)) throw readOnly(name)
            ScriptableObject.putProperty(top.globalThis, name, value)
        }
    }

    private fun globalEntries(top: TopLevel, own: Set<String>): List<DebugEntry> {
        val global = top.globalThis
        val names = java.util.TreeMap<String, Any>(DebugJavaMembers.NAME_ORDER)
        for (name in own) names[name] = name
        for (id in global.allIds) {
            val key = DebugValueFormatter.normalizeId(id)
            names.putIfAbsent(key.toString(), key)
        }
        return names.map { (name, key) ->
            DebugEntry(
                name,
                globalPath(name, key),
                { if (name in own) top.get(name, top) else DebugValueFormatter.peek(global, key) },
                { if (name in own) top.isConst(cx, name) else isReadOnlyProperty(global, key) },
            )
        }
    }

    // The names of the top level itself (top-level let, const and class), not those of the global object.
    // zh-CN: 顶层自身的名称 (顶层的 let, const 与 class), 不含全局对象的名称.
    private fun ownNames(top: TopLevel?): Set<String> = top?.ids?.filterIsInstanceTo(LinkedHashSet<String>()) ?: emptySet()

    fun scopes(frame: DebugStackFrame): List<DebugScopeInfo> {
        val layout = ScopeLayout(frame)
        val scopes = ArrayList<DebugScopeInfo>(3)
        val locals = layout.entries(DebugScopeKind.LOCALS).size
        scopes += DebugScopeInfo(LOCAL_NAME, DebugScopeKind.LOCALS, scopeHandle(frame, DebugScopeKind.LOCALS), locals, false)
        if (layout.closure.isNotEmpty()) {
            val closure = layout.entries(DebugScopeKind.CLOSURE).size
            if (closure > 0) scopes += DebugScopeInfo(CLOSURE_NAME, DebugScopeKind.CLOSURE, scopeHandle(frame, DebugScopeKind.CLOSURE), closure, false)
        }
        if (layout.top != null) scopes += DebugScopeInfo(GLOBAL_NAME, DebugScopeKind.GLOBAL, scopeHandle(frame, DebugScopeKind.GLOBAL), null, true)
        return scopes
    }

    private fun scopeHandle(frame: DebugStackFrame, kind: DebugScopeKind) = target.newHandle(DebugHandle.Scope(thread, frame, kind))

    fun variables(handle: DebugHandle, filter: VariablesFilter?, start: Int, count: Int): List<DebugVariable> {
        val children = childrenOf(handle) ?: return emptyList()
        return children.page(filter, start, count).map { variable(it, handle.frame) }
    }

    private fun childrenOf(handle: DebugHandle): Children? = when (handle) {
        is DebugHandle.Scope -> ScopeLayout(handle.frame!!).let { layout -> Children({ layout.entries(handle.kind) }, 0, NO_INDEXED) }
        is DebugHandle.Value -> childrenOf(handle.value, handle.evaluateName)
        is DebugHandle.Frame -> throw DebugException(DebugError.NO_SUCH_REFERENCE)
    }

    private fun variable(entry: DebugEntry, frame: DebugStackFrame?): DebugVariable {
        val value = readEntry(entry.read)
        val readOnly = (value is DebugHidden && value.type == DebugHidden.ACCESSOR && !value.writable) || readOnlyOf(entry)
        return describe(entry.name, value, entry.evaluateName, readOnly, frame)
    }

    private fun readOnlyOf(entry: DebugEntry): Boolean = try {
        entry.readOnly()
    } catch (e: RuntimeException) {
        if (DebugEvaluator.mustPropagate(e) || e is DebugEvalTimeoutException) throw e
        false
    }

    private fun readEntry(read: () -> Any?): Any? = try {
        read()
    } catch (e: InvocationTargetException) {
        DebugHidden.error(e.targetException ?: e)
    } catch (e: DebugException) {
        throw e
    } catch (e: DebugEvalTimeoutException) {
        throw e
    } catch (e: Exception) {
        if (DebugEvaluator.mustPropagate(e)) throw e
        DebugHidden.error(e)
    } catch (e: LinkageError) {
        DebugHidden.error(e)
    }

    private fun describe(name: String, value: Any?, evaluateName: String?, readOnly: Boolean, frame: DebugStackFrame?): DebugVariable {
        val text = DebugValueFormatter.text(value)
        val shape = shapeOf(value)
        val reference = if (shape != null && value != null) target.newHandle(DebugHandle.Value(thread, frame, value, evaluateName)) else 0
        return DebugVariable(
            name = name,
            value = text.text,
            type = DebugValueFormatter.typeOf(value),
            variablesReference = reference,
            namedVariables = shape?.named,
            indexedVariables = shape?.indexed,
            evaluateName = evaluateName,
            valueTruncated = text.truncated,
            readOnly = readOnly,
        )
    }

    // Whether a value has children, with their counts when cheap to know. zh-CN: 值是否有子项, 以及容易得到时的子项数目.
    private fun shapeOf(value: Any?): Shape? = when {
        value == null || value is DebugHidden || isPrimitive(value) -> null
        value === Scriptable.NOT_FOUND || Undefined.isUndefined(value) -> null
        DebugValueFormatter.isProxy(value) -> null
        value is NativeJavaClass -> target.javaMembers.of(value.classObject, true).size.takeIf { it > 0 }?.let { Shape(it, null) }
        value is Wrapper -> javaShape(value.unwrap())
        value is NativeArray -> Shape(null, clamp(value.length))
        value is Scriptable && value is List<*> -> Shape(null, value.size)
        value is Scriptable -> Shape(null, null)
        else -> javaShape(value)
    }

    private fun javaShape(obj: Any?): Shape? = when {
        obj == null || isPrimitive(obj) -> null
        obj.javaClass.isArray -> Shape(1, java.lang.reflect.Array.getLength(obj))
        obj is Map<*, *> -> Shape(1, obj.size)
        obj is Collection<*> -> Shape(1, obj.size)
        else -> target.javaMembers.of(obj.javaClass, false).size.takeIf { it > 0 }?.let { Shape(it, null) }
    }

    private fun childrenOf(value: Any, path: String?): Children? = when {
        value is DebugHidden || DebugValueFormatter.isProxy(value) -> null
        value is NativeJavaClass -> javaMembers(null, value.classObject, true, path)
        value is Wrapper -> value.unwrap()?.let { javaChildren(it, path) }
        value is NativeArray -> arrayChildren(value, path)
        value is Scriptable && value is List<*> -> listLikeChildren(value, value.size, path)
        value is Scriptable -> objectChildren(value, path)
        isPrimitive(value) -> null
        else -> javaChildren(value, path)
    }

    private fun objectChildren(obj: Scriptable, path: String?): Children = Children({
        val ids = idsOf(obj)
        val named = ArrayList<DebugEntry>(ids.size + 1)
        for (id in ids) named += propertyEntry(obj, DebugValueFormatter.normalizeId(id), path)
        named += prototypeEntry(obj, path)
        named
    }, 0, NO_INDEXED)

    private fun arrayChildren(array: NativeArray, path: String?): Children = Children({
        val named = ArrayList<DebugEntry>()
        named += DebugEntry(LENGTH, childPath(path, LENGTH), { DebugValueFormatter.peek(array, LENGTH) })
        for (id in idsOf(array)) {
            val key = DebugValueFormatter.normalizeId(id)
            if (key is Int || key == LENGTH) continue
            named += propertyEntry(array, key, path)
        }
        named += prototypeEntry(array, path)
        named
    }, clamp(array.length), elements(array, path))

    private fun listLikeChildren(obj: Scriptable, size: Int, path: String?): Children = Children({
        val named = ArrayList<DebugEntry>()
        for (id in idsOf(obj)) {
            val key = DebugValueFormatter.normalizeId(id)
            if (key !is Int) named += propertyEntry(obj, key, path)
        }
        named += prototypeEntry(obj, path)
        named
    }, size, elements(obj, path))

    private fun elements(obj: Scriptable, path: String?): (Int, Int) -> List<DebugEntry> = { start, count ->
        (start until start + count).map { i ->
            DebugEntry(i.toString(), path?.let { "$it[$i]" }, { DebugValueFormatter.peek(obj, i) }, { isReadOnlyProperty(obj, i) })
        }
    }

    private fun idsOf(obj: Scriptable): Array<Any> = try {
        if (obj is ScriptableObject) obj.allIds else obj.ids
    } catch (e: RuntimeException) {
        if (DebugEvaluator.mustPropagate(e) || e is DebugEvalTimeoutException) throw e
        emptyArray()
    }

    private fun propertyEntry(obj: Scriptable, key: Any, path: String?) =
        DebugEntry(key.toString(), childPath(path, key), { DebugValueFormatter.peek(obj, key) }, { isReadOnlyProperty(obj, key) })

    private fun prototypeEntry(obj: Scriptable, path: String?) =
        DebugEntry(PROTOTYPE, path?.let { "Object.getPrototypeOf($it)" }, { obj.prototype }, DebugEntry.YES)

    private fun javaChildren(obj: Any, path: String?): Children? {
        val type = obj.javaClass
        return when {
            type.isArray -> {
                val length = java.lang.reflect.Array.getLength(obj)
                Children(listOf(DebugEntry(LENGTH, childPath(path, LENGTH), { length }, DebugEntry.YES)), length) { start, count ->
                    (start until start + count).map { i -> DebugEntry(i.toString(), path?.let { "$it[$i]" }, { java.lang.reflect.Array.get(obj, i) }) }
                }
            }
            obj is List<*> -> Children(listOf(sizeEntry(path) { obj.size }), obj.size) { start, count ->
                (start until start + count).map { i -> DebugEntry(i.toString(), path?.let { "$it.get($i)" }, { obj[i] }) }
            }
            obj is Map<*, *> -> Children(listOf(sizeEntry(path) { obj.size }), obj.size) { start, count ->
                val out = ArrayList<DebugEntry>(count)
                var i = 0
                for (e in obj.entries) {
                    if (i >= start + count) break
                    if (i++ < start) continue
                    val key = e.key
                    val value = e.value
                    val evaluateName = if (path != null && key is String) "$path.get(${DebugValueFormatter.quoted(key)})" else null
                    out += DebugEntry(DebugValueFormatter.text(key, MAX_KEY_BYTES).text, evaluateName, { value }, DebugEntry.YES)
                }
                out
            }
            obj is Collection<*> -> Children(listOf(sizeEntry(path) { obj.size }), obj.size) { start, count ->
                val out = ArrayList<DebugEntry>(count)
                var i = 0
                for (item in obj) {
                    if (i >= start + count) break
                    val index = i++
                    if (index < start) continue
                    out += DebugEntry(index.toString(), null, { item }, DebugEntry.YES)
                }
                out
            }
            else -> javaMembers(obj, type, false, path)
        }
    }

    private fun sizeEntry(path: String?, size: () -> Int) = DebugEntry(SIZE, path?.let { "$it.size()" }, { size() }, DebugEntry.YES)

    private fun javaMembers(obj: Any?, type: Class<*>, static: Boolean, path: String?): Children? {
        val members = target.javaMembers.of(type, static)
        if (members.isEmpty()) return null
        return Children(members.map { m -> DebugEntry(m.name, path?.let(m::evaluateName), { m.read(obj) }, { m.readOnly }) }, 0, NO_INDEXED)
    }

    /**
     * Sets [name] in the scope or the value of [handle] to the value of [expression], evaluated in the frame of the handle
     * (the top level of the thread for a value with no frame); returns the variable read back.
     * zh-CN: 把 [handle] 所指作用域或值中的 [name] 设为 [expression] 的值 (在句柄所属帧中求值, 没有帧的值用线程的顶层); 返回重新读取的变量.
     */
    fun setVariable(handle: DebugHandle, name: String, expression: String): DebugVariable {
        if (handle is DebugHandle.Frame) throw DebugException(DebugError.NO_SUCH_REFERENCE)
        val value = DebugEvaluator.compileExpression(cx, expression, EVAL_SOURCE).let { script ->
            val place = placeOf(handle.frame)
            script.exec(cx, place.scope, place.thisObj)
        }
        when (handle) {
            is DebugHandle.Scope -> {
                if (name == THIS) throw readOnly(name)
                if (!ScopeLayout(handle.frame!!).assign(handle.kind, name, value)) throw noVariable(name)
            }
            is DebugHandle.Value -> assignChild(handle.value, name, value)
            is DebugHandle.Frame -> Unit
        }
        val children = childrenOf(handle) ?: throw noVariable(name)
        val entry = children.named.firstOrNull { it.name == name }
            ?: (DebugValueFormatter.normalizeId(name) as? Int)?.let { children.indexedPage(it, 1).firstOrNull() }
            ?: throw noVariable(name)
        return variable(entry, handle.frame)
    }

    /**
     * Where child [name] of a scope or a value lives, for a data breakpoint (3-Probe P10.2b, T228): a variable of a scope or an
     * own data property (or element) of a script object, found as [setVariable] finds what it changes. Runs no script code;
     * `this`, Java objects, proxies and the prototype entry cannot be watched.
     * zh-CN: 作用域或值的子项 [name] 所在的位置, 用于数据断点 (3-Probe P10.2b, T228): 作用域的变量, 或脚本对象的自有数据属性 (或元素), 查找方式与 [setVariable]
     * 查找修改对象的方式相同. 不运行脚本代码; `this`, Java 对象, Proxy 与原型项不能监视.
     */
    fun dataLocation(handle: DebugHandle, name: String): DataResolution = when (handle) {
        is DebugHandle.Scope -> if (name == THIS) {
            DataResolution(null, name, DataBreakpointProblem.READ_ONLY)
        } else {
            ScopeLayout(handle.frame!!).locate(handle.kind, name) ?: DataResolution(null, name, DataBreakpointProblem.NOT_FOUND)
        }
        is DebugHandle.Value -> childLocation(handle.value, name, handle.evaluateName)
        is DebugHandle.Frame -> throw DebugException(DebugError.NO_SUCH_REFERENCE)
    }

    private fun childLocation(owner: Any, name: String, path: String?): DataResolution {
        if (owner !is Scriptable || owner is Wrapper || DebugValueFormatter.isProxy(owner) || name == PROTOTYPE) {
            return DataResolution(null, name, DataBreakpointProblem.NOT_SUPPORTED)
        }
        var key = DebugValueFormatter.normalizeId(name)
        // A symbol key is listed by its text. zh-CN: 符号键按其文本列出.
        if (key is String && owner is ScriptableObject && !owner.has(key, owner)) {
            idsOf(owner).firstOrNull { it is Symbol && DebugValueFormatter.normalizeId(it).toString() == name }?.let { key = it }
        }
        return propertyAt(owner, key, childPath(path, key) ?: name)
    }

    private fun assignChild(owner: Any, name: String, value: Any?) {
        when {
            owner is DebugHidden || DebugValueFormatter.isProxy(owner) -> throw readOnly(name)
            owner is NativeJavaClass -> assignMember(null, owner.classObject, true, name, value)
            owner is Wrapper -> assignJava(owner.unwrap() ?: throw readOnly(name), name, value)
            owner is Scriptable -> {
                if (name == PROTOTYPE) throw readOnly(name)
                val key = DebugValueFormatter.normalizeId(name)
                if (isReadOnlyProperty(owner, key)) throw readOnly(name)
                val current = DebugValueFormatter.peek(owner, key)
                if (current is DebugHidden && current.type == DebugHidden.ACCESSOR && !current.writable) throw readOnly(name)
                if (key is Int) ScriptableObject.putProperty(owner, key, value) else ScriptableObject.putProperty(owner, key.toString(), value)
            }
            else -> assignJava(owner, name, value)
        }
    }

    private fun assignJava(obj: Any, name: String, value: Any?) {
        val type = obj.javaClass
        val index = DebugValueFormatter.normalizeId(name) as? Int
        when {
            type.isArray -> java.lang.reflect.Array.set(obj, index ?: throw readOnly(name), Context.jsToJava(value, type.componentType!!))
            obj is MutableList<*> -> {
                @Suppress("UNCHECKED_CAST")
                (obj as MutableList<Any?>)[index ?: throw readOnly(name)] = Context.jsToJava(value, Any::class.java)
            }
            obj is Map<*, *> || obj is Collection<*> -> throw readOnly(name)
            else -> assignMember(obj, type, false, name, value)
        }
    }

    private fun assignMember(obj: Any?, type: Class<*>, static: Boolean, name: String, value: Any?) {
        val member = target.javaMembers.of(type, static).firstOrNull { it.name == name } ?: throw noVariable(name)
        if (member.readOnly) throw readOnly(name)
        member.write(obj, value)
    }

    /**
     * Evaluates [expression] in [frame], or at the top level of the thread when it is null. A hover reads names and properties
     * without calling script code ([Hover]); the console and the clipboard run statements when it is not an expression.
     * zh-CN: 在 [frame] 中求 [expression] 的值, [frame] 为 null 时在线程的顶层求值. 悬停只读取名称与属性, 不调用脚本代码 ([Hover]); 不是表达式时, 控制台与剪贴板按语句执行.
     */
    fun evaluate(frame: DebugStackFrame?, expression: String, context: EvaluateContext): DebugEvaluation {
        val place = placeOf(frame)
        val trimmed = expression.trim()
        var evaluateName: String? = trimmed
        val value: Any? = if (context == EvaluateContext.HOVER) {
            Hover(place).evaluate(expression)
        } else {
            val script: Script = try {
                DebugEvaluator.compileExpression(cx, expression, EVAL_SOURCE)
            } catch (e: EvaluatorException) {
                if (context == EvaluateContext.WATCH) throw e
                evaluateName = null
                cx.compileString(expression, EVAL_SOURCE, 1, null)
            }
            if (evaluateName != null && !isSimplePath(trimmed)) evaluateName = "($trimmed)"
            script.exec(cx, place.scope, place.thisObj)
        }
        val text = if (context == EvaluateContext.CLIPBOARD) {
            DebugValueFormatter.displayText(value, DebugValueFormatter.CLIPBOARD_MAX_BYTES)
        } else {
            DebugValueFormatter.text(value)
        }
        val shape = shapeOf(value)
        val reference = if (shape != null && value != null) target.newHandle(DebugHandle.Value(thread, frame, value, evaluateName)) else 0
        return DebugEvaluation(text.text, DebugValueFormatter.typeOf(value), reference, shape?.named, shape?.indexed, text.truncated)
    }

    private fun placeOf(frame: DebugStackFrame?): Place {
        if (frame != null) {
            val scope = frame.evalScope(cx) ?: throw DebugException(DebugError.EVALUATION_FAILED, "the frame has no scope")
            return Place(scope, frame.thisObj)
        }
        val top = thread.frames.lastOrNull()?.evalScope(cx)?.let(::topLevelOf)
            ?: try {
                ScriptRuntime.getTopCallScope(cx)
            } catch (e: IllegalStateException) {
                null
            }
            ?: throw DebugException(DebugError.EVALUATION_FAILED, "no scope")
        return Place(top, top.globalThis)
    }

    /**
     * Completion items for console input (DAP `completions`): after a dot the property names of the value before it (read
     * as a hover, so no script code runs), else the names of the scopes of [frame].
     * zh-CN: 控制台输入的补全项 (DAP `completions`): 点号之后为其前面的值的属性名 (按悬停方式读取, 不运行脚本代码), 否则为 [frame] 各作用域中的名称.
     */
    fun completions(frame: DebugStackFrame?, text: String, column: Int, line: Int?): List<DebugCompletionItem> {
        val lines = text.split(NEWLINE)
        val lineText = (lines.getOrNull((line ?: 1) - 1) ?: return emptyList()).trimEnd(RETURN)
        val cursor = (column - 1).coerceIn(0, lineText.length)
        var begin = cursor
        while (begin > 0 && isIdentifierPart(lineText[begin - 1])) begin--
        val prefix = lineText.substring(begin, cursor)
        val names = LinkedHashMap<String, String>()
        if (begin > 0 && lineText[begin - 1] == '.') {
            val objectText = objectBefore(lineText, begin - 1)
            if (objectText.isBlank()) return emptyList()
            val place = placeOf(frame)
            val obj = try {
                Hover(place).evaluate(objectText)
            } catch (e: DebugEvalTimeoutException) {
                throw e
            } catch (e: RuntimeException) {
                if (DebugEvaluator.mustPropagate(e)) throw e
                return emptyList()
            }
            memberNames(obj, place, names)
        } else if (frame != null) {
            val layout = ScopeLayout(frame)
            for (kind in DebugScopeKind.entries) for (e in layout.entries(kind)) if (e.name != THIS) names.putIfAbsent(e.name, VARIABLE)
        } else {
            val top = placeOf(null).scope as? TopLevel ?: return emptyList()
            for (e in globalEntries(top, ownNames(top))) names.putIfAbsent(e.name, VARIABLE)
        }
        val items = ArrayList<DebugCompletionItem>()
        for ((label, type) in names) {
            if (!label.startsWith(prefix)) continue
            items += DebugCompletionItem(label, type, cursor + 1 - prefix.length, prefix.length)
            if (items.size >= MAX_COMPLETIONS) break
        }
        return items
    }

    // The object expression before the dot at [dot]: names, dots and bracketed keys. zh-CN: [dot] 处点号之前的对象表达式: 名称, 点号与方括号中的键.
    private fun objectBefore(lineText: String, dot: Int): String {
        var i = dot
        var depth = 0
        while (i > 0) {
            val c = lineText[i - 1]
            if (c == ']') {
                depth++
            } else if (c == '[') {
                if (depth == 0) break
                depth--
            } else if (depth == 0 && !isIdentifierPart(c) && c != '.') {
                break
            }
            i--
        }
        return lineText.substring(i, dot)
    }

    private fun memberNames(obj: Any?, place: Place, out: MutableMap<String, String>) {
        when {
            obj == null || Undefined.isUndefined(obj) -> Unit
            obj is NativeJavaClass -> javaNames(obj.classObject, true, out)
            obj is Wrapper -> obj.unwrap()?.let { javaNames(it.javaClass, false, out) }
            obj is Scriptable -> jsNames(obj, out)
            isPrimitive(obj) || obj is Symbol -> jsNames(ScriptRuntime.toObject(cx, place.scope, obj), out)
            else -> javaNames(obj.javaClass, false, out)
        }
    }

    private fun jsNames(obj: Scriptable, out: MutableMap<String, String>) {
        var o: Scriptable? = obj
        var depth = 0
        while (o != null && depth++ < MAX_SCOPE_DEPTH && !DebugValueFormatter.isProxy(o)) {
            val level = java.util.TreeMap<String, String>(DebugJavaMembers.NAME_ORDER)
            for (id in idsOf(o)) {
                if (DebugValueFormatter.normalizeId(id) is Int) continue
                val name = id.toString()
                if (!out.containsKey(name)) level[name] = kindOf(o, name)
            }
            out.putAll(level)
            o = o.prototype
        }
    }

    private fun kindOf(obj: Scriptable, name: String): String {
        if (obj !is ScriptableObject) return PROPERTY
        return try {
            if (obj.getOwnPropertyDescriptor(cx, name)?.value is JsFunction) FUNCTION else PROPERTY
        } catch (e: RuntimeException) {
            PROPERTY
        }
    }

    private fun javaNames(type: Class<*>, static: Boolean, out: MutableMap<String, String>) {
        for (m in target.javaMembers.of(type, static)) out.putIfAbsent(m.name, if (m.field != null) FIELD else PROPERTY)
        val methods = java.util.TreeSet(DebugJavaMembers.NAME_ORDER)
        for (m in type.methods) if (Modifier.isStatic(m.modifiers) == static) methods += m.name
        for (name in methods) out.putIfAbsent(name, METHOD)
    }

    /**
     * The evaluation of a hover: names, `this`, literals, and property reads with literal or plain keys, read without calling
     * script code. A getter that is not a built-in one of Rhino, a Proxy, a Java bean property, or any other expression fails
     * with [DebugError.EVALUATION_SIDE_EFFECT] (Q58).
     * zh-CN: 悬停求值: 名称, `this`, 字面量, 以及以字面量或普通值为键的属性读取, 读取时不调用脚本代码. 非 Rhino 内置的 getter, Proxy, Java bean 属性或其他任何表达式都以
     * [DebugError.EVALUATION_SIDE_EFFECT] 失败 (Q58).
     */
    private inner class Hover(private val place: Place) {

        private val owns = HashMap<TopLevel, Set<String>>(1)

        fun evaluate(expression: String): Any? = eval(singleExpression(expression) ?: throw DebugValueFormatter.sideEffect())

        private fun eval(node: AstNode): Any? = when (node) {
            is ParenthesizedExpression -> eval(node.expression)
            is Name -> lookup(node.identifier)
            is KeywordLiteral -> when (node.type) {
                Token.THIS -> place.thisObj
                Token.NULL -> null
                Token.TRUE -> true
                Token.FALSE -> false
                else -> throw DebugValueFormatter.sideEffect()
            }
            is NumberLiteral -> node.number
            is StringLiteral -> node.value
            is PropertyGet -> property(eval(node.target), node.property.identifier)
            is ElementGet -> {
                val target = eval(node.target)
                property(target, keyOf(eval(node.element)))
            }
            is UnaryExpression -> {
                val operand = node.operand
                if (node.operator == Token.NEG && operand is NumberLiteral) -operand.number else throw DebugValueFormatter.sideEffect()
            }
            else -> throw DebugValueFormatter.sideEffect()
        }

        private fun lookup(name: String): Any? {
            var s: VarScope? = place.scope
            var depth = 0
            while (s != null && depth++ < MAX_SCOPE_DEPTH) {
                when (s) {
                    is WithScope -> {
                        val obj = s.getObject()
                        if (DebugValueFormatter.isProxy(obj) || ScriptableObject.hasProperty(obj, name)) throw DebugValueFormatter.sideEffect()
                    }
                    is TopLevel -> {
                        if (name in owns.getOrPut(s) { ownNames(s) }) return s.get(name, s)
                        val value = DebugValueFormatter.peek(s.globalThis, name, hover = true)
                        if (value !== Scriptable.NOT_FOUND) return value
                        throw notDefined(name)
                    }
                    else -> if (s.has(name, s)) return s.get(name, s)
                }
                s = s.parentScope
            }
            throw notDefined(name)
        }

        private fun property(target: Any?, key: Any): Any? {
            if (target == null || target === Scriptable.NOT_FOUND || Undefined.isUndefined(target)) {
                throw DebugException(DebugError.EVALUATION_FAILED, "Cannot read property '$key' of ${DebugValueFormatter.display(target)}")
            }
            val value = when {
                target is NativeJavaPackage -> target.get(key.toString(), target)
                target is Wrapper && target is Scriptable -> javaProperty(target, key)
                target is Scriptable -> DebugValueFormatter.peek(target, key, hover = true)
                isPrimitive(target) || target is Symbol -> DebugValueFormatter.peek(ScriptRuntime.toObject(cx, place.scope, target), key, hover = true)
                else -> throw DebugValueFormatter.sideEffect()
            }
            return if (value === Scriptable.NOT_FOUND) Undefined.instance else value
        }

        // Fields, methods (not called), nested classes, array and list elements and map entries; a bean property calls its getter.
        // zh-CN: 字段, 方法 (不调用), 嵌套类, 数组与列表元素以及映射条目; bean 属性会调用其 getter.
        private fun javaProperty(wrapper: Scriptable, key: Any): Any? {
            if (key is Int) return wrapper.get(key, wrapper)
            if (key !is String) throw DebugValueFormatter.sideEffect()
            val obj = (wrapper as Wrapper).unwrap()
            if (wrapper is NativeJavaMap && (obj as? Map<*, *>)?.containsKey(key) == true) return wrapper.get(key, wrapper)
            if (wrapper !is NativeJavaArray && obj != null) {
                val type = if (wrapper is NativeJavaClass) wrapper.classObject else obj.javaClass
                if (target.javaMembers.isBean(type, key)) throw DebugValueFormatter.sideEffect()
            }
            return wrapper.get(key, wrapper)
        }

        private fun keyOf(value: Any?): Any = when {
            value is Int -> value
            value is Number -> {
                val d = value.toDouble()
                if (d >= 0 && d <= Int.MAX_VALUE && d == Math.floor(d)) d.toInt() else ScriptRuntime.numberToString(d, 10)
            }
            value is CharSequence -> DebugValueFormatter.normalizeId(value.toString())
            value is Boolean -> value.toString()
            value is Symbol -> value
            value == null -> "null"
            Undefined.isUndefined(value) -> "undefined"
            else -> throw DebugValueFormatter.sideEffect()
        }

    }

    // Whether [expression] reads a name or a chain of properties with literal keys (its own evaluateName).
    // zh-CN: [expression] 是否读取一个名称或以字面量为键的属性链 (此时它自身就是 evaluateName).
    private fun isSimplePath(expression: String): Boolean {
        val node = try {
            singleExpression(expression)
        } catch (e: RuntimeException) {
            null
        } ?: return false
        return isPath(node)
    }

    private fun isPath(node: AstNode): Boolean = when (node) {
        is Name -> true
        is KeywordLiteral -> node.type == Token.THIS
        is PropertyGet -> isPath(node.target)
        is ElementGet -> (node.element is NumberLiteral || node.element is StringLiteral) && isPath(node.target)
        else -> false
    }

    private fun readOnly(name: String) = DebugException(DebugError.INVALID_ARGUMENTS, "$name is read-only")

    private fun noVariable(name: String) = DebugException(DebugError.INVALID_ARGUMENTS, "no variable $name")

    private fun notDefined(name: String) = DebugException(DebugError.EVALUATION_FAILED, "$name is not defined")

    companion object {
        /** The most variables of a page (contract MAX_VARIABLES_PAGE). zh-CN: 一页最多的变量数 (契约 MAX_VARIABLES_PAGE). */
        const val MAX_PAGE = 100

        /** The most frames of a page (contract MAX_STACK_FRAMES_PAGE). zh-CN: 一页最多的帧数 (契约 MAX_STACK_FRAMES_PAGE). */
        const val MAX_FRAMES = 200

        /** The most completion items (contract MAX_COMPLETION_ITEMS). zh-CN: 补全项的上限 (契约 MAX_COMPLETION_ITEMS). */
        const val MAX_COMPLETIONS = 200

        /** The time limit of an evaluation (contract MAX_EVALUATE_TIMEOUT_MS) and of reading variables. zh-CN: 求值 (契约 MAX_EVALUATE_TIMEOUT_MS) 与读取变量的时限. */
        const val MAX_EVALUATE_MILLIS = 5_000L

        const val LOCAL_NAME = "Local"
        const val CLOSURE_NAME = "Closure"
        const val GLOBAL_NAME = "Global"
        const val PROTOTYPE = "[[Prototype]]"

        private const val THIS = "this"
        private const val LENGTH = "length"
        private const val SIZE = "size"
        private const val EVAL_SOURCE = "<debug-eval>"
        private const val MAX_SCOPE_DEPTH = 10_000
        private const val MAX_KEY_BYTES = 256
        private const val VARIABLE = "variable"
        private const val PROPERTY = "property"
        private const val FUNCTION = "function"
        private const val FIELD = "field"
        private const val METHOD = "method"
        private val NEWLINE = Char(10)
        private val RETURN = Char(13)
        private val NO_INDEXED: (Int, Int) -> List<DebugEntry> = { _, _ -> emptyList() }

        private fun isPrimitive(value: Any) = value is CharSequence || value is Char || value is Number || value is Boolean || value is BigInteger

        private fun clamp(length: Long) = if (length > Int.MAX_VALUE) Int.MAX_VALUE else length.toInt()

        // Rhino's temporaries ("$0", "$1", ...) of destructuring. zh-CN: Rhino 解构用的临时变量 ("$0", "$1", ...).
        private fun isTemporary(name: String): Boolean {
            if (name.length < 2 || name[0] != '$') return false
            for (i in 1 until name.length) if (name[i] !in '0'..'9') return false
            return true
        }

        fun isIdentifierPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

        fun isIdentifier(name: String): Boolean {
            if (name.isEmpty() || name[0].isDigit()) return false
            return name.all(::isIdentifierPart)
        }

        private fun identifierOrNull(name: String) = if (isIdentifier(name)) name else null

        /** The expression that reads child [key] of the value read by [path]. zh-CN: 读取 [path] 所读值的子项 [key] 的表达式. */
        fun childPath(path: String?, key: Any): String? = when {
            path == null -> null
            key is Int -> "$path[$key]"
            key is Symbol -> null
            isIdentifier(key.toString()) -> "$path.$key"
            else -> "$path[${DebugValueFormatter.quoted(key.toString())}]"
        }

        private fun globalPath(name: String, key: Any): String? = when {
            key is Int -> "globalThis[$key]"
            isIdentifier(name) -> name
            else -> "globalThis[${DebugValueFormatter.quoted(name)}]"
        }

        fun isReadOnlyProperty(obj: Scriptable, key: Any): Boolean {
            if (obj !is ScriptableObject) return false
            return try {
                val attributes = if (key is Int) obj.getAttributes(key) else obj.getAttributes(key.toString())
                attributes and ScriptableObject.READONLY != 0
            } catch (e: RuntimeException) {
                false
            }
        }

        private fun topLevelOf(scope: VarScope): TopLevel? = try {
            ScriptableObject.getTopLevelScope(scope)
        } catch (e: RuntimeException) {
            null
        } catch (e: Error) {
            null
        }

        /** The one expression of [source], or null when it is not one expression statement. zh-CN: [source] 中唯一的表达式, 不是单个表达式语句时为 null. */
        fun singleExpression(source: String): AstNode? {
            val root = parse(source)
            val statement = root.firstChild as? ExpressionStatement ?: return null
            if (statement.next != null) return null
            return statement.expression
        }

        private fun parse(source: String): AstRoot {
            val env = CompilerEnvirons().apply {
                languageVersion = Context.VERSION_ES6
                isClassSyntaxEnabled = true
                isAsyncSyntaxEnabled = true
            }
            val reporter = object : ErrorReporter {
                override fun warning(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) = Unit
                override fun error(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) {
                    throw EvaluatorException(message ?: "syntax error", sourceName, line, lineSource, lineOffset)
                }

                override fun runtimeError(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) =
                    EvaluatorException(message, sourceName, line, lineSource, lineOffset)
            }
            return Parser(env, reporter).parse(source, "<expression>", 1)
        }
    }

}
