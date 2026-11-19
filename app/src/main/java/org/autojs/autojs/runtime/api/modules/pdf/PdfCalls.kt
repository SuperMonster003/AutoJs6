package org.autojs.autojs.runtime.api.modules.pdf

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.SettleOnceCall
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.runtime.api.pdf.PdfOutline
import org.autojs.autojs.runtime.api.pdf.PdfProgressSink
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.NOT_CONSTRUCTABLE
import org.autojs.autojs.util.RhinoUtils.js_json_stringify
import org.autojs.autojs.util.RhinoUtils.newBaseFunction
import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptableObject.DONTENUM
import org.mozilla.javascript.ScriptableObject.PERMANENT
import org.mozilla.javascript.ScriptableObject.READONLY
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.ContinuationInterceptor

/** The work of one script call; the sink is present when the script passed `onProgress`. zh-CN: 一次脚本调用的工作; 脚本传了 `onProgress` 时带进度接收方. */
internal typealias PdfWork = suspend (PdfProgressSink?) -> Any?

/** A parsed call: its [work] and the `onProgress` taken out of its options. zh-CN: 已解析的调用: 其 [work] 与从选项中取出的 `onProgress`. */
internal class PdfCall(val method: String, val onProgress: Function?, val work: PdfWork)

/**
 * The Rhino-side plumbing of the `pdf` module, `PdfDocument` and `PdfViewSession` (3-Paper PDF roadmap P1.3, D4, D11):
 * the synchronous form blocks the script thread (refused on the UI thread, D4) while the work runs on the IO dispatcher
 * inside the runtime's job (stopping the script cancels it), and `onProgress` runs on the calling thread between the
 * waits; the `Async` form returns a Promise settled on the script thread, carries a non-enumerable `cancel()` (D11) and
 * delivers `onProgress` through the shared dispatcher. Script arguments become Gson trees like `JSON.stringify` sees
 * them (functions drop out, so `onProgress` is taken first), results become script values on the script thread
 * ([PdfTexts] as a string array with hidden `pages` and `sources`, Q22; [PdfOutline] as the outline array with a hidden
 * `truncated`, Q280), and every failure leaves as `PdfError`.
 * zh-CN: `pdf` 模块, `PdfDocument` 与 `PdfViewSession` 的 Rhino 侧管道 (3-Paper PDF 路线图 P1.3, D4, D11): 同步形态阻塞脚本线程 (在 UI 线程上拒绝, D4),
 * 工作在运行时 Job 之内的 IO 调度器上运行 (停止脚本即取消), `onProgress` 在等待间隙于调用线程上运行; `Async` 形态返回在脚本线程落定的 Promise, 带不可枚举的
 * `cancel()` (D11), `onProgress` 经共享分发器送达. 脚本参数像 `JSON.stringify` 所见那样成为 Gson 树 (函数会被丢弃, 所以先取出 `onProgress`), 结果在脚本线程上
 * 转为脚本值 ([PdfTexts] 转为字符串数组, 另带隐藏的 `pages` 与 `sources`, Q22; [PdfOutline] 转为大纲数组, 另带隐藏的 `truncated`, Q280), 每个失败都以
 * `PdfError` 离开.
 */
internal object PdfCalls {

    /** A result whose script value must be built on the script thread. zh-CN: 其脚本值必须在脚本线程上构建的结果. */
    fun interface OnScriptThread {
        fun produce(): Any?
    }

    /** The synchronous form of [call]. zh-CN: [call] 的同步形态. */
    fun sync(scriptRuntime: ScriptRuntime, service: PdfService, call: PdfCall): Any? {
        refuseUiThread(call.method)
        val callbackError = AtomicReference<Throwable?>()
        val value = try {
            // Keep the job (cancellation), drop the dispatcher: the progress loop stays on this thread.
            // zh-CN: 保留 Job (取消), 去掉调度器: 进度循环留在当前线程上.
            runBlocking(scriptRuntime.coroutineContext.minusKey(ContinuationInterceptor)) {
                val ticks = Channel<Map<String, Any?>>(Channel.CONFLATED)
                val sink = call.onProgress?.let { PdfProgressSink { progress -> ticks.trySend(progress) } }
                val job = async(Dispatchers.IO, start = CoroutineStart.LAZY) { service.guard { call.work(sink) } }
                job.invokeOnCompletion { ticks.close() }
                job.start()
                for (tick in ticks) {
                    val onProgress = call.onProgress ?: continue
                    try {
                        RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                            val scope = scriptRuntime.topLevelScope
                            onProgress.call(cx, scope, scope, arrayOf(RhinoUtils.toJsValue(scope, tick)))
                        }
                    } catch (t: Throwable) {
                        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
                        // A throwing callback ends the call with its error (the output is not kept).
                        // zh-CN: 回调抛出时以其错误结束调用 (不保留输出).
                        callbackError.set(t)
                        job.cancel(CancellationException("onProgress threw"))
                    }
                }
                job.await()
            }
        } catch (t: Throwable) {
            throw callbackError.get() ?: t
        }
        return toJs(scriptRuntime, value)
    }

    /** The `Async` form of [call]: a Promise with `cancel()`. zh-CN: [call] 的 `Async` 形态: 带 `cancel()` 的 Promise. */
    fun async(scriptRuntime: ScriptRuntime, service: PdfService, call: PdfCall): Scriptable {
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        val callbackError = AtomicReference<Throwable?>()
        val callRef = AtomicReference<SettleOnceCall?>()
        val sink = call.onProgress?.let { onProgress ->
            PdfProgressSink { progress ->
                runCatching {
                    dispatcher.dispatchValues(arrayOf(progress)) { values ->
                        if (callbackError.get() != null) return@dispatchValues
                        try {
                            RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                                val scope = scriptRuntime.topLevelScope
                                onProgress.call(cx, scope, scope, values)
                            }
                        } catch (t: Throwable) {
                            callbackError.set(t)
                            callRef.get()?.cancel("onProgress threw")
                        }
                    }
                }
            }
        }
        // The Promise settles exactly once, also when a cancel() before the body was dispatched skips the body (Q92 B).
        // zh-CN: Promise 只落定一次, 在协程体被调度之前到达的 cancel() 跳过协程体时也是如此 (Q92 B).
        val pending = SettleOnceCall.create(scriptRuntime.coroutineScope, Dispatchers.IO, { service.guard { call.work(sink) } }) { outcome ->
            deliver(scriptRuntime, dispatcher, adapter, callbackError.get()?.let { Result.failure(it) } ?: outcome)
        }
        callRef.set(pending)
        val promise = adapter.toJsPromise(scriptRuntime) as Scriptable
        defineCancel(scriptRuntime, promise, pending)
        pending.start()
        return promise
    }

    /** A Promise already rejected with [error] (its `cancel()` does nothing). zh-CN: 已用 [error] 拒绝的 Promise (其 `cancel()` 什么也不做). */
    fun rejected(scriptRuntime: ScriptRuntime, error: Throwable): Scriptable {
        if (ScriptInterruptedException.causedByInterrupt(error)) throw error
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        deliver(scriptRuntime, dispatcher, adapter, Result.failure(error))
        val promise = adapter.toJsPromise(scriptRuntime) as Scriptable
        defineCancel(scriptRuntime, promise, null)
        return promise
    }

    /** [sync] of the call [build] parses; argument failures throw as `PdfError`. zh-CN: [build] 解析出的调用的 [sync]; 参数失败以 `PdfError` 抛出. */
    fun syncOf(scriptRuntime: ScriptRuntime, service: () -> PdfService, build: () -> PdfCall): Any? = try {
        sync(scriptRuntime, service(), build())
    } catch (t: Throwable) {
        PdfJsErrors.throwInto(scriptRuntime, t)
    }

    /** [async] of the call [build] parses; argument failures reject the Promise. zh-CN: [build] 解析出的调用的 [async]; 参数失败拒绝 Promise. */
    fun asyncOf(scriptRuntime: ScriptRuntime, service: () -> PdfService, build: () -> PdfCall): Any {
        val (resolved, call) = try {
            service() to build()
        } catch (t: Throwable) {
            return rejected(scriptRuntime, t)
        }
        return async(scriptRuntime, resolved, call)
    }

    /**
     * The `onProgress` of the options objects among [args] (the last one wins); a non-function value is
     * `INVALID_ARGUMENT`.
     * zh-CN: [args] 中选项对象的 `onProgress` (以最后一个为准); 不是函数时为 `INVALID_ARGUMENT`.
     */
    fun onProgress(args: Array<out Any?>): Function? {
        var found: Function? = null
        args.forEach { arg ->
            if (arg !is NativeObject || arg is Function) return@forEach
            val value = ScriptableObject.getProperty(arg, PdfScriptArguments.ON_PROGRESS)
            if (value === Scriptable.NOT_FOUND || value.isJsNullish()) return@forEach
            found = value as? Function ?: throw PdfJsErrors.failure(PdfErrorCodes.INVALID_ARGUMENT, "'options.onProgress' must be a function, got ${value.jsBrief()}")
        }
        return found
    }

    /** A script argument as a Gson tree, like `JSON.stringify` would see it; `undefined` and null become null. zh-CN: 脚本参数的 Gson 树, 如 `JSON.stringify` 所见; `undefined` 与 null 成为 null. */
    fun json(value: Any?): JsonElement? = when (value) {
        null, is Undefined -> null
        is CharSequence -> JsonPrimitive(value.toString())
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Scriptable -> {
            val serialized = js_json_stringify(value)
            if (serialized is Undefined) throw PdfJsErrors.failure(PdfErrorCodes.INVALID_ARGUMENT, "argument must be JSON-compatible, got ${value.jsBrief()}")
            try {
                JsonParser.parseString(Context.toString(serialized))
            } catch (e: RuntimeException) {
                throw PdfJsErrors.failure(PdfErrorCodes.INVALID_ARGUMENT, "argument must be JSON-compatible: ${e.message.orEmpty()}")
            }
        }
        else -> throw PdfJsErrors.failure(PdfErrorCodes.INVALID_ARGUMENT, "unsupported argument ${value.jsBrief()}")
    }

    /** All of [args] as Gson trees. zh-CN: [args] 全部转为 Gson 树. */
    fun jsonArgs(args: Array<out Any?>): List<JsonElement?> = args.map(::json)

    /** The script value of a result; must run on the script thread. zh-CN: 结果的脚本值; 必须在脚本线程上运行. */
    fun toJs(scriptRuntime: ScriptRuntime, value: Any?): Any? = when (value) {
        is OnScriptThread -> toJs(scriptRuntime, value.produce())
        is PdfTexts -> texts(scriptRuntime, value)
        is PdfOutline -> outline(scriptRuntime.topLevelScope, value)
        else -> RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value)
    }

    /**
     * The outline array (what 1.0.0 answered) with a non-enumerable, read-only `truncated`, always true or false (Q270 (b),
     * Q280); the sync and `Async` forms both come here.
     * zh-CN: 大纲数组 (与 1.0.0 返回的相同), 另带不可枚举的只读 `truncated`, 总是 true 或 false (Q270 (b), Q280); 同步与 `Async` 形态都经过这里.
     */
    fun outline(scope: VarScope, outline: PdfOutline): Scriptable {
        val array = RhinoUtils.toJsValue(scope, outline.items) as Scriptable
        ScriptableObject.defineProperty(array, PdfOutline.TRUNCATED, outline.truncated, DONTENUM or READONLY)
        return array
    }

    /** `string[]` per page with hidden `pages` and `sources` (Q22). zh-CN: 按页的 `string[]`, 另带隐藏的 `pages` 与 `sources` (Q22). */
    fun texts(scriptRuntime: ScriptRuntime, texts: PdfTexts): Scriptable = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        val scope = scriptRuntime.topLevelScope
        val array = cx.newArray(scope, texts.texts.toTypedArray<Any?>())
        ScriptableObject.defineProperty(array, "pages", cx.newArray(scope, texts.pages.map { it as Any? }.toTypedArray()), DONTENUM or READONLY)
        ScriptableObject.defineProperty(array, "sources", cx.newArray(scope, texts.sources.toTypedArray<Any?>()), DONTENUM or READONLY)
        array
    }

    /** Defines a read-only, non-enumerable function whose failures leave as `PdfError`. zh-CN: 定义只读且不可枚举的函数, 其失败以 `PdfError` 离开. */
    fun defineFunction(scriptRuntime: ScriptRuntime, holder: ScriptableObject, name: String, body: (Array<out Any?>) -> Any?) {
        val guarded: (Array<out Any?>) -> Any? = { args ->
            try {
                body(args)
            } catch (t: Throwable) {
                PdfJsErrors.throwInto(scriptRuntime, t)
            }
        }
        holder.defineProperty(name, newBaseFunction(scriptRuntime.topLevelScope, name, guarded, NOT_CONSTRUCTABLE), READONLY or DONTENUM or PERMANENT)
    }

    private fun refuseUiThread(method: String) {
        if (RhinoUtils.isUiThread()) {
            throw PdfJsErrors.failure(PdfErrorCodes.INVALID_ARGUMENT, str(R.string.error_function_called_in_ui_thread, method))
        }
    }

    /** `promise.cancel()`: true when the call was still running. zh-CN: `promise.cancel()`: 调用仍在运行时为 true. */
    private fun defineCancel(scriptRuntime: ScriptRuntime, promise: Scriptable, call: SettleOnceCall?) {
        val cancel = newBaseFunction(scriptRuntime.topLevelScope, "cancel", { _: Array<out Any?> ->
            // A call that has delivered its outcome is no longer running, even while its job is still completing.
            // zh-CN: 已交付结果的调用不再算作运行中, 即使其 Job 仍在完成过程中.
            call?.cancel("cancelled by the script") ?: false
        }, NOT_CONSTRUCTABLE)
        ScriptableObject.defineProperty(promise, "cancel", cancel, DONTENUM or READONLY)
    }

    private fun deliver(scriptRuntime: ScriptRuntime, dispatcher: ScriptAsyncDispatcher, adapter: ScriptPromiseAdapter, outcome: Result<Any?>) {
        try {
            dispatcher.terminalValues(emptyArray()) {
                outcome.fold(
                    onSuccess = { value ->
                        val converted = try {
                            toJs(scriptRuntime, value)
                        } catch (t: Throwable) {
                            adapter.reject(PdfJsErrors.toJs(scriptRuntime, t))
                            return@terminalValues
                        }
                        adapter.resolve(converted)
                    },
                    onFailure = { error -> adapter.reject(PdfJsErrors.toJs(scriptRuntime, error)) },
                )
            }
        } catch (_: Throwable) {
            // The script is gone (its looper no longer accepts work): nothing is left to settle.
            // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可落定的对象了.
            runCatching { dispatcher.cancelSilently() }
        }
    }
}
