package org.autojs.autojs.runtime.api.modules.xlsx

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.core.plugin.xlsx.RhinoRowValues
import org.autojs.autojs.core.plugin.xlsx.XlsxIncomingChunk
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.runtime.api.xlsx.XlsxHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxProgressListener
import org.autojs.autojs.runtime.api.xlsx.XlsxRenderedImage
import org.autojs.autojs.runtime.api.xlsx.XlsxSheetHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxValues
import org.autojs.autojs.runtime.api.xlsx.XlsxWork
import org.autojs.autojs.runtime.api.xlsx.XlsxWorkbookHandle
import org.autojs.autojs.runtime.api.xlsx.XlsxWriterHandle
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.NOT_CONSTRUCTABLE
import org.autojs.autojs.util.RhinoUtils.newBaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.ContinuationInterceptor

/**
 * One script call while it is built on the script thread: the arguments (plain values, row arguments as given), the
 * dispatcher of an `Async` form and the progress listener of an `Async` form that reports progress.
 * zh-CN: 在脚本线程上构建中的一次脚本调用: 参数 (普通值, 行参数保持原样), `Async` 形态的分发器, 以及会报告进度的 `Async` 形态的进度监听器.
 */
internal class XlsxCall(
    val scriptRuntime: ScriptRuntime,
    val name: String,
    val args: List<Any?>,
    val dispatcher: ScriptAsyncDispatcher?,
    val progress: XlsxProgressListener?,
) {
    operator fun get(index: Int): Any? = args.getOrNull(index)
}

/**
 * The arguments of a script method with the argument counts it accepts ([XlsxCalls.count]); checked when the call is built,
 * so that the `Async` form rejects instead of throwing.
 * zh-CN: 脚本方法的参数及其接受的参数个数 ([XlsxCalls.count]); 在构建调用时检查, 使 `Async` 形态拒绝而不是抛出.
 */
internal class XlsxCount(val name: String, val args: Array<out Any?>, val arity: IntRange)

/**
 * The Rhino side of the `xlsx` module and its objects (3-Tally Sheet roadmap P1.3, D47): the synchronous form of a method
 * blocks the script thread in an event loop of its own inside the runtime's job (stopping the script cancels it; streamed
 * rows reach their callback on the script thread), the `Async` form returns a Promise settled on the script thread with a
 * `cancel()` method, and its `onProgress` option is called on the script thread. Argument failures of an `Async` form
 * reject its Promise; every failure leaves as `XlsxError` ([XlsxJsErrors]). No timeout applies (appendix D Q6).
 * zh-CN: `xlsx` 模块及其对象的 Rhino 侧 (3-Tally Sheet 路线图 P1.3, D47): 方法的同步形态在运行时 job 内以自己的事件循环阻塞脚本线程 (停止脚本即取消;
 * 流式行在脚本线程上到达回调), `Async` 形态返回在脚本线程落定且带 `cancel()` 方法的 Promise, 其 `onProgress` 选项在脚本线程上调用. `Async` 形态的
 * 参数失败拒绝其 Promise; 每个失败都以 `XlsxError` 离开 ([XlsxJsErrors]). 不设超时 (附录 D Q6).
 */
internal object XlsxCalls {

    const val ASYNC_SUFFIX = "Async"

    /** [args] of [name] with the counts [arity] it accepts. zh-CN: [name] 的 [args] 及其接受的个数 [arity]. */
    fun count(name: String, args: Array<out Any?>, arity: IntRange) = XlsxCount(name, args, arity)

    /**
     * The synchronous form of [name]: [arity] and the `onProgress` refusal are checked, [build] makes the work on the script
     * thread, the result comes back as a script value.
     * zh-CN: [name] 的同步形态: 检查 [arity] 并拒绝 `onProgress`, [build] 在脚本线程上构建工作, 结果作为脚本值返回.
     */
    fun sync(scriptRuntime: ScriptRuntime, name: String, arity: IntRange, raw: Set<Int>, rawArgs: Array<out Any?>, build: (XlsxCall) -> XlsxWork): Any? {
        try {
            val args = arguments(name, arity, raw, rawArgs)
            if (XlsxJsValues.takeProgress(args, raw) != null) {
                throw XlsxValues.invalid("'$name' does not take '${XlsxJsValues.ON_PROGRESS}'; ${name}$ASYNC_SUFFIX reports progress")
            }
            val work = build(XlsxCall(scriptRuntime, name, args, null, null))
            return toJs(scriptRuntime, block(scriptRuntime, work))
        } catch (t: Throwable) {
            XlsxJsErrors.throwInto(scriptRuntime, t)
        }
    }

    /** Runs [work] on the script thread until it completes. zh-CN: 在脚本线程上运行 [work] 直到完成. */
    fun block(scriptRuntime: ScriptRuntime, work: XlsxWork): Any? =
        // Without the interceptor of the runtime the coroutine runs in an event loop on this thread, so the callbacks of a
        // streamed read run where the script lives; the job of the runtime stays the parent (stopping the script cancels).
        // zh-CN: 去掉运行时的拦截器后协程在本线程的事件循环中运行, 流式读取的回调因此在脚本所在线程执行; 运行时的 job 仍是父 job (停止脚本即取消).
        runBlocking(scriptRuntime.coroutineContext.minusKey(ContinuationInterceptor)) { work() }

    /**
     * The `Async` form of [name]: the Promise of the work [build] makes; with [reportsProgress] the `onProgress` function of
     * the options is called on the script thread (other methods accept and ignore it, D47).
     * zh-CN: [name] 的 `Async` 形态: [build] 所建工作的 Promise; [reportsProgress] 为真时选项中的 `onProgress` 在脚本线程上调用 (其他方法接受并忽略, D47).
     */
    fun async(scriptRuntime: ScriptRuntime, name: String, arity: IntRange, raw: Set<Int>, rawArgs: Array<out Any?>, reportsProgress: Boolean, build: (XlsxCall) -> XlsxWork): Any {
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        val work = try {
            val asyncName = name + ASYNC_SUFFIX
            val args = arguments(asyncName, arity, raw, rawArgs)
            val listener = XlsxJsValues.takeProgress(args, raw)?.takeIf { reportsProgress }?.let { progressListener(scriptRuntime, dispatcher, it) }
            build(XlsxCall(scriptRuntime, asyncName, args, dispatcher, listener))
        } catch (t: Throwable) {
            settle(scriptRuntime, dispatcher, adapter, Result.failure(t))
            return adapter.toJsPromise(scriptRuntime)
        }
        val started = AtomicBoolean(false)
        val job = scriptRuntime.coroutineScope.launch {
            started.set(true)
            val outcome = runCatching { work() }
            settle(scriptRuntime, dispatcher, adapter, outcome)
        }
        // A job cancelled before it started never ran its block: `promise.cancel()` still rejects with `CANCELLED`, and when
        // the script is exiting [settle] finds its looper gone and only releases the dispatcher.
        // zh-CN: 启动前即被取消的 job 不会执行其代码块: `promise.cancel()` 仍以 `CANCELLED` 拒绝; 脚本正在退出时 [settle] 发现其 looper 已不在, 只释放分发器.
        job.invokeOnCompletion { cause ->
            when {
                cause == null || dispatcher.isTerminal -> Unit
                !started.get() -> settle(scriptRuntime, dispatcher, adapter, Result.failure(cause))
                else -> runCatching { dispatcher.cancelSilently() }
            }
        }
        val promise = adapter.toJsPromise(scriptRuntime)
        if (promise is Scriptable) defineCancel(scriptRuntime, promise, job)
        return promise
    }

    /**
     * `promise.cancel()`: cancels the work (the plugin operation ends, unfinished outputs are discarded, the Promise rejects
     * with `CANCELLED`); returns whether it was still running.
     * zh-CN: `promise.cancel()`: 取消工作 (插件操作结束, 未完成的输出被丢弃, Promise 以 `CANCELLED` 拒绝); 返回其是否仍在运行.
     */
    private fun defineCancel(scriptRuntime: ScriptRuntime, promise: Scriptable, job: Job) {
        val cancel = newBaseFunction(scriptRuntime.topLevelScope, "cancel", { _: Array<out Any?> ->
            val running = job.isActive
            job.cancel()
            running
        }, NOT_CONSTRUCTABLE)
        ScriptableObject.defineProperty(promise, "cancel", cancel, ScriptableObject.DONTENUM or ScriptableObject.READONLY or ScriptableObject.PERMANENT)
    }

    private fun settle(scriptRuntime: ScriptRuntime, dispatcher: ScriptAsyncDispatcher, adapter: ScriptPromiseAdapter, outcome: Result<Any?>) {
        try {
            dispatcher.terminalValues(emptyArray()) {
                outcome.fold(
                    onSuccess = { value ->
                        val converted = try {
                            toJs(scriptRuntime, value)
                        } catch (t: Throwable) {
                            adapter.reject(XlsxJsErrors.toJs(scriptRuntime, t))
                            return@fold
                        }
                        adapter.resolve(converted)
                    },
                    onFailure = { error -> adapter.reject(XlsxJsErrors.toJs(scriptRuntime, error)) },
                )
            }
        } catch (_: Throwable) {
            // The script is gone (its looper no longer accepts work): nothing is left to settle.
            // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可落定的对象了.
            runCatching { dispatcher.cancelSilently() }
        }
    }

    /** Calls [function] with the progress object on the script thread. zh-CN: 在脚本线程上以进度对象调用 [function]. */
    private fun progressListener(scriptRuntime: ScriptRuntime, dispatcher: ScriptAsyncDispatcher, function: Function): XlsxProgressListener = { event ->
        dispatcher.dispatchValues(emptyArray()) {
            RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                val scope = scriptRuntime.topLevelScope
                function.call(cx, scope, scope, arrayOf(XlsxJsValues.toJs(cx, scope, event)))
            }
        }
    }

    /**
     * The arguments of a call as plain values; the indices in [raw] (row arguments) keep their Rhino value, which the row
     * codec reads directly.
     * zh-CN: 调用参数的普通值; [raw] 中的序号 (行参数) 保留 Rhino 值, 由行编解码直接读取.
     */
    fun arguments(name: String, arity: IntRange, raw: Set<Int>, rawArgs: Array<out Any?>): MutableList<Any?> {
        if (rawArgs.size < arity.first) throw XlsxValues.invalid("$name needs at least ${arity.first} argument(s), got ${rawArgs.size}")
        if (rawArgs.size > arity.last) throw XlsxValues.invalid("$name takes at most ${arity.last} argument(s), got ${rawArgs.size}")
        return rawArgs.mapIndexedTo(ArrayList(rawArgs.size)) { index, value -> if (index in raw) rows(value) else XlsxJsValues.toPlain(value) }
    }

    /** A row argument: unwrapped, `undefined` as null, strings as strings; arrays and objects as given. zh-CN: 行参数: 解包, `undefined` 为 null, 字符串为字符串; 数组与对象原样. */
    fun rows(value: Any?): Any? = when (val unwrapped = if (value is Wrapper) value.unwrap() else value) {
        is Undefined -> null
        is CharSequence -> unwrapped.toString()
        else -> unwrapped
    }

    /**
     * The callback of `eachRow` on the script thread: each chunk is decoded into script arrays (or objects) and handed over as
     * `(rows, startRow)`; a return of `false` stops the read. The synchronous form runs in the event loop of the script thread
     * ([dispatcher] null), the `Async` form hands each chunk over through [dispatcher] and waits for the callback.
     * zh-CN: 脚本线程上的 `eachRow` 回调: 每块解码为脚本数组 (或对象) 并以 `(rows, startRow)` 交出; 返回 `false` 停止读取. 同步形态在脚本线程的事件循环中
     * 运行 ([dispatcher] 为 null), `Async` 形态经 [dispatcher] 交出每块并等待回调完成.
     */
    fun rowCallback(scriptRuntime: ScriptRuntime, callback: Function, dispatcher: ScriptAsyncDispatcher?): suspend (XlsxIncomingChunk) -> Boolean {
        fun deliver(chunk: XlsxIncomingChunk): Boolean = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
            val scope = scriptRuntime.topLevelScope
            val rows = chunk.decode(RhinoRowValues(cx, scope)).rows
            val answer = callback.call(cx, scope, scope, arrayOf(rows, chunk.rowStart))
            !(answer is Boolean && !answer)
        }
        if (dispatcher == null) return { chunk -> deliver(chunk) }
        return { chunk ->
            val done = CompletableDeferred<Boolean>()
            val accepted = dispatcher.dispatchValues(emptyArray()) {
                try {
                    done.complete(deliver(chunk))
                } catch (t: Throwable) {
                    done.completeExceptionally(t)
                }
            }
            accepted && done.await()
        }
    }

    /** [value] as a script value; handles become their script objects. zh-CN: [value] 的脚本值; 句柄成为其脚本对象. */
    fun toJs(scriptRuntime: ScriptRuntime, value: Any?): Any? = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        XlsxJsValues.toJs(cx, scriptRuntime.topLevelScope, value) { wrap(scriptRuntime, it) }
    }

    /** The script object of a handle, the same object for the same handle. zh-CN: 句柄的脚本对象, 同一句柄得到同一对象. */
    fun wrap(scriptRuntime: ScriptRuntime, value: Any): Any? {
        // A render into the Image channel becomes a script Image registered with the RuntimeResourceScope (D252).
        // zh-CN: 经 Image 通道的渲染结果成为脚本 Image, 并登记到 RuntimeResourceScope (D252).
        if (value is XlsxRenderedImage) return Context.javaToJS(ImageWrapper.ofBitmap(scriptRuntime, value.bitmap), scriptRuntime.topLevelScope)
        if (value !is XlsxHandle) return Context.javaToJS(value, scriptRuntime.topLevelScope)
        (value.attachment as? Scriptable)?.let { return it }
        val created: Scriptable = when (value) {
            is XlsxWorkbookHandle -> XlsxWorkbookNativeObject(scriptRuntime, value)
            is XlsxSheetHandle -> XlsxSheetNativeObject(scriptRuntime, value)
            is XlsxWriterHandle -> XlsxWriterNativeObject(scriptRuntime, value)
            else -> return Context.javaToJS(value, scriptRuntime.topLevelScope)
        }
        value.attachment = created
        return created
    }

    /**
     * Defines `name` and `nameAsync` on [holder] (read-only, not enumerable); [raw] lists the row arguments,
     * [reportsProgress] whether the `Async` form calls `onProgress`.
     * zh-CN: 在 [holder] 上定义 `name` 与 `nameAsync` (只读, 不可枚举); [raw] 列出行参数, [reportsProgress] 表示 `Async` 形态是否调用 `onProgress`.
     */
    fun definePair(
        scriptRuntime: ScriptRuntime,
        holder: ScriptableObject,
        name: String,
        arity: IntRange,
        raw: Set<Int> = emptySet(),
        reportsProgress: Boolean = false,
        build: (XlsxCall) -> XlsxWork,
    ) {
        defineFunction(scriptRuntime, holder, name) { args -> sync(scriptRuntime, name, arity, raw, args, build) }
        defineFunction(scriptRuntime, holder, name + ASYNC_SUFFIX) { args -> async(scriptRuntime, name, arity, raw, args, reportsProgress, build) }
    }

    /** Defines a read-only, non-enumerable function whose failures leave as `XlsxError`. zh-CN: 定义只读且不可枚举的函数, 其失败以 `XlsxError` 离开. */
    fun defineFunction(scriptRuntime: ScriptRuntime, holder: ScriptableObject, name: String, body: (Array<out Any?>) -> Any?) {
        val guarded: (Array<out Any?>) -> Any? = { args ->
            try {
                body(args)
            } catch (t: Throwable) {
                XlsxJsErrors.throwInto(scriptRuntime, t)
            }
        }
        holder.defineProperty(
            name,
            newBaseFunction(scriptRuntime.topLevelScope, name, guarded, NOT_CONSTRUCTABLE),
            ScriptableObject.READONLY or ScriptableObject.DONTENUM or ScriptableObject.PERMANENT,
        )
    }
}
