package org.autojs.autojs.runtime.api.modules.mediastudio

import android.os.Environment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioCapabilities
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginException
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginHost
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioProgress
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioRequest
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioRequests
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptPolicy
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioTaskListener
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioValues
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.SettleOnceCall
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioProgressKeys
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.ContinuationInterceptor

/**
 * One unit of work of a `video` / `audio` method: [body] runs on the IO dispatcher and reports to the listener it gets;
 * [output] is the path it writes (null when none), so default names of later calls avoid it while it runs.
 * zh-CN: `video` / `audio` 方法的一项工作: [body] 在 IO 分发器上运行, 向得到的监听器报告; [output] 为其写入的路径 (没有时为 null), 运行期间
 * 之后调用的默认名称避开它.
 */
internal class MediaStudioWork(
    val output: String?,
    val onProgress: Function?,
    val body: suspend (MediaStudioTaskListener) -> Any?,
)

/**
 * The arguments after the required ones of a processing method (roadmap appendix B.1; positional mapping, board Q27): a
 * string is the output path, null or undefined stands for the default output, an object is the options (`onProgress`
 * taken out); a second string or a second object is INVALID_OPTIONS.
 * zh-CN: 加工方法必需参数之后的参数 (路线图附录 B.1; 位置映射, 看板 Q27): 字符串为输出路径, null 或 undefined 表示默认输出, 对象为选项 (取出
 * `onProgress`); 第二个字符串或第二个对象为 INVALID_OPTIONS.
 */
internal class MediaStudioTail(val options: Map<String, Any?>, val output: String?, val onProgress: Function?, val holder: Scriptable?)

/**
 * The Rhino-side plumbing shared by `video`, `video.subtitles` and `audio` (3-Slate Studio roadmap P1.3): the synchronous
 * form of a processing method refuses the UI thread and blocks the calling thread inside the runtime's coroutine context
 * (stopping the script cancels the wait, which cancels the plugin task), `onProgress` runs on the calling thread; the
 * `Async` form returns a Promise settled on the script thread, `onProgress` reaches the script thread through the shared
 * dispatcher. Every failure leaves as `MediaStudioError`. Each call that reaches the plugin is kept in a table of this
 * module until it ends, so `cancelAll` (from any thread) and the end of the script cancel it; `tasks` reads the plugin's
 * table of the script's host token, which `video` and `audio` share.
 *
 * zh-CN: `video`, `video.subtitles` 与 `audio` 共用的 Rhino 侧管道 (3-Slate Studio 路线图 P1.3): 加工方法的同步形态拒绝 UI 线程, 在运行时协程
 * 上下文里阻塞调用线程 (停止脚本即取消等待, 进而取消插件任务), `onProgress` 在调用线程上运行; `Async` 形态返回在脚本线程落定的 Promise,
 * `onProgress` 经共享分发器回到脚本线程. 每个失败都以 `MediaStudioError` 离开. 每个到达插件的调用在结束前记录在本模块的表里, 因此
 * `cancelAll` (任意线程) 与脚本结束都会取消它; `tasks` 读取插件中本脚本宿主 token 的任务表, `video` 与 `audio` 共用这个 token.
 */
internal class MediaStudioCalls(val scriptRuntime: ScriptRuntime, private val module: String) {

    val context: android.content.Context
        get() = GlobalAppContext.get()

    /** The host token of this script, the same for `video` and `audio`. zh-CN: 本脚本的宿主 token, `video` 与 `audio` 相同. */
    val hostToken: String = hostTokenOf(scriptRuntime)

    @Suppress("DEPRECATION")
    val storageRoot: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    private class Inflight(val output: String?) {
        @Volatile var job: Job? = null
        @Volatile var taskId: Int? = null
    }

    private val inflight = ConcurrentHashMap<Long, Inflight>()
    private val sequence = AtomicLong()

    /** Runs [block]; every failure except a script interrupt is thrown into the script as `MediaStudioError`. zh-CN: 运行 [block]; 除脚本中断外的失败都以 `MediaStudioError` 抛给脚本. */
    fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        MediaStudioJsErrors.throwInto(scriptRuntime, t)
    }

    /** Runs a short plugin call on the calling thread until it completes. zh-CN: 在调用线程上运行简短的插件调用直到完成. */
    fun <T> call(work: suspend () -> T): T = runBlocking(scriptRuntime.coroutineContext) { work() }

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

    /** The plain value tree of a script argument (see [MediaStudioValues]); functions stay as they are. zh-CN: 脚本参数的普通值树 (见 [MediaStudioValues]); 函数保持原样. */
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

    /** Normalizes [options] and checks one request ([MediaStudioRequests.plan]). zh-CN: 规整 [options] 并校验一个请求 ([MediaStudioRequests.plan]). */
    fun plan(
        op: String,
        inputs: List<String>,
        output: String?,
        options: Map<String, Any?>,
        timeline: Map<String, Any>? = null,
        registerMedia: Boolean = true,
    ): MediaStudioRequest = MediaStudioRequests.plan(
        op = op,
        inputs = inputs,
        output = output,
        options = MediaStudioValues.normalizeMap(options, "options"),
        hostToken = hostToken,
        storageRoot = storageRoot,
        taken = ::isTaken,
        timeline = timeline,
        registerMedia = registerMedia,
    )

    /** Whether [path] exists or is the output of an unfinished call of this module. zh-CN: [path] 是否已存在, 或是本模块未完成调用的输出. */
    fun isTaken(path: String): Boolean = File(path).exists() || inflight.values.any { it.output == path }

    /** The work of a submit request; [finish] turns the completion values into the result (IO thread). zh-CN: 提交请求的工作; [finish] 把完成值变为结果 (IO 线程). */
    fun submit(request: MediaStudioRequest, onProgress: Function?, finish: (Map<String, Any?>) -> Any? = ::result): MediaStudioWork =
        MediaStudioWork(request.output, onProgress) { listener -> finish(MediaStudioPluginHost.execute(context, request, listener).let { withTaskId(it.values, it.taskId) }) }

    /** `method(src, [output], [options])`: one input, then the tail. zh-CN: `method(src, [output], [options])`: 一个输入, 然后是尾部参数. */
    fun single(op: String, method: String, args: Array<out Any?>, extra: Map<String, Any?> = emptyMap()): MediaStudioWork {
        val src = path(args.getOrNull(0), "src")
        val tail = tail(args, 1, method)
        return submit(plan(op, listOf(src), tail.output, tail.options + extra), tail.onProgress)
    }

    /** `method(sources[], [output], [options])`: an array of inputs, then the tail. zh-CN: `method(sources[], [output], [options])`: 输入数组, 然后是尾部参数. */
    fun multi(op: String, method: String, args: Array<out Any?>): MediaStudioWork {
        val sources = paths(args.getOrNull(0), "sources")
        val tail = tail(args, 1, method)
        return submit(plan(op, sources, tail.output, tail.options), tail.onProgress)
    }

    /** `method(src)`: the media information of one file. zh-CN: `method(src)`: 一个文件的媒体信息. */
    fun probe(op: String, src: Any?): MediaStudioWork {
        val path = path(src, "src")
        return MediaStudioWork(null, null) { MediaStudioPluginHost.probeMedia(context, path, op) }
    }

    /** `isAvailable()`: whether a compatible, enabled plugin is installed. zh-CN: `isAvailable()`: 是否装有兼容且已启用的插件. */
    fun isAvailable(): Boolean = call { MediaStudioPluginHost.isAvailable(context) }

    /** `version()`: the plugin and contract versions. zh-CN: `version()`: 插件与契约版本. */
    fun version(): Map<String, Any?> = versionOf(call { MediaStudioPluginHost.capabilities(context) })

    // ------------------------------------------------------------------ execution

    /** The synchronous form of [method]: refuses the UI thread, then waits for [build]'s work. zh-CN: [method] 的同步形态: 拒绝 UI 线程, 然后等待 [build] 的工作. */
    fun sync(method: String, build: () -> MediaStudioWork): Any? = guarded {
        refuseUiThread(method)
        val work = build()
        val entry = enter(work.output)
        val callbackError = AtomicReference<Throwable?>()
        val value = try {
            // Keep the job (cancellation), drop the dispatcher: the progress loop stays on this thread.
            // zh-CN: 保留 Job (取消), 去掉调度器: 进度循环留在当前线程上.
            runBlocking(scriptRuntime.coroutineContext.minusKey(ContinuationInterceptor)) {
                val ticks = Channel<MediaStudioProgress>(Channel.CONFLATED)
                val job = async(Dispatchers.IO, start = CoroutineStart.LAZY) { work.body(listener(entry) { ticks.trySend(it) }) }
                entry.job = job
                job.invokeOnCompletion { ticks.close() }
                job.start()
                for (tick in ticks) {
                    val onProgress = work.onProgress ?: continue
                    if (callbackError.get() != null) continue
                    try {
                        RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                            val scope = scriptRuntime.topLevelScope
                            onProgress.call(cx, scope, scope, arrayOf(js(progressOf(tick))))
                        }
                    } catch (t: Throwable) {
                        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
                        callbackError.set(t)
                    }
                }
                job.await()
            }
        } catch (t: Throwable) {
            throw failureOf(t, entry)
        } finally {
            leave(entry)
        }
        callbackError.get()?.let { throw it }
        js(value)
    }

    /** The `Async` form: a Promise of [build]'s work; argument failures reject it. zh-CN: `Async` 形态: [build] 的工作的 Promise; 参数失败拒绝它. */
    fun async(build: () -> MediaStudioWork): Scriptable {
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        val work = try {
            build()
        } catch (t: Throwable) {
            if (ScriptInterruptedException.causedByInterrupt(t)) throw t
            deliver(dispatcher, adapter, Result.failure(t), null)
            return adapter.toJsPromise(scriptRuntime) as Scriptable
        }
        val entry = enter(work.output)
        val callbackError = AtomicReference<Throwable?>()
        val onProgress = work.onProgress
        val emit: (MediaStudioProgress) -> Unit = if (onProgress == null) { _ -> } else { progress ->
            runCatching {
                dispatcher.dispatchValues(arrayOf(progressOf(progress))) { values ->
                    if (callbackError.get() != null) return@dispatchValues
                    try {
                        RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                            val scope = scriptRuntime.topLevelScope
                            onProgress.call(cx, scope, scope, values)
                        }
                    } catch (t: Throwable) {
                        callbackError.set(t)
                    }
                }
            }
        }
        // The Promise settles exactly once, also when cancelAll() or the end of the script comes before the body was
        // dispatched and skips it (3-Paper PDF board Q92 B: such a Promise stayed pending and the script never ended).
        // zh-CN: Promise 只落定一次, cancelAll() 或脚本结束在协程体被调度之前到达并跳过协程体时也是如此 (3-Paper PDF 看板 Q92 B: 这样的
        // Promise 曾一直悬而未决, 脚本也不结束).
        val pending = SettleOnceCall.create(scriptRuntime.coroutineScope, Dispatchers.IO, { work.body(listener(entry, emit)) }) { outcome ->
            leave(entry)
            deliver(dispatcher, adapter, outcome.recoverCatching { throw failureOf(it, entry) }, callbackError)
        }
        entry.job = pending.job
        pending.start()
        return adapter.toJsPromise(scriptRuntime) as Scriptable
    }

    /** `tasks()`: the plugin's tasks of this script (both modules). zh-CN: `tasks()`: 插件中本脚本的任务 (两个模块). */
    fun tasks(): List<Map<String, Any?>> = call { MediaStudioPluginHost.listTasks(context, hostToken) }

    /**
     * `cancelAll()`: cancels the unfinished calls of this module, then the unfinished plugin tasks of this script it does
     * not know (those of the other module); returns how many it cancelled. A missing plugin cancels the local ones only.
     * On the UI thread the plugin-side part runs in the background and the count covers the local calls.
     * zh-CN: `cancelAll()`: 取消本模块未完成的调用, 再取消本脚本中它不知道的未完成插件任务 (另一模块的); 返回取消的数量. 缺少插件时只取消本地的.
     * 在 UI 线程上, 插件侧的部分在后台运行, 计数只含本地调用.
     */
    fun cancelAll(): Int {
        val local = inflight.values.concurrentSnapshot()
        val known = local.mapNotNull { it.taskId }.toSet()
        val count = local.count { it.job?.isActive == true }
        local.forEach { it.job?.cancel(CancellationException("$module.cancelAll")) }
        if (RhinoUtils.isUiThread()) {
            scriptRuntime.coroutineScope.launch(Dispatchers.IO) { cancelRemote(known) }
            return count
        }
        return count + call { cancelRemote(known) }
    }

    private suspend fun cancelRemote(known: Set<Int>): Int {
        val remote = try {
            MediaStudioPluginHost.listTasks(context, hostToken)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return 0
        }
        var count = 0
        remote.forEach { task ->
            val state = task[MediaStudioResultKeys.TASK_STATE]
            val taskId = (task[MediaStudioResultKeys.TASK_ID] as? Number)?.toInt() ?: return@forEach
            if (taskId in known || (state != MediaStudioContract.TASK_QUEUED && state != MediaStudioContract.TASK_RUNNING)) return@forEach
            val cancelled = try {
                MediaStudioPluginHost.cancel(context, taskId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (cancelled) count++
        }
        return count
    }

    /** Cancels the unfinished calls of this module (end of the script). zh-CN: 取消本模块未完成的调用 (脚本结束时). */
    private fun cancelLocal() {
        inflight.values.concurrentSnapshot().forEach { it.job?.cancel(CancellationException("script exit")) }
    }

    private fun enter(output: String?): Inflight {
        scriptRuntime.resourceScope.ownOnce(RuntimeResourceScope.Stage.MEDIA, "$module.tasks", Runnable { cancelLocal() })
        return Inflight(output).also { inflight[sequence.incrementAndGet()] = it }
    }

    private fun leave(entry: Inflight) {
        inflight.entries.removeIf { it.value === entry }
    }

    private fun listener(entry: Inflight, emit: (MediaStudioProgress) -> Unit) = object : MediaStudioTaskListener {
        override fun onSubmitted(taskId: Int) {
            entry.taskId = taskId
        }

        override fun onProgress(progress: MediaStudioProgress) = emit(progress)
    }

    /** A cancelled wait as TASK_CANCELLED with the task id; other failures as they are. zh-CN: 被取消的等待为带任务号的 TASK_CANCELLED; 其他失败保持原样. */
    private fun failureOf(t: Throwable, entry: Inflight): Throwable = when {
        t is MediaStudioPluginException -> t
        t is CancellationException && !ScriptInterruptedException.causedByInterrupt(t) -> {
            val taskId = entry.taskId
            val message = if (taskId != null) "task $taskId was cancelled" else "the call was cancelled before it reached the plugin"
            MediaStudioErrorMapper.failure(MediaStudioErrorCodes.TASK_CANCELLED, message, t, taskId)
        }
        else -> t
    }

    private fun deliver(dispatcher: ScriptAsyncDispatcher, adapter: ScriptPromiseAdapter, outcome: Result<Any?>, callbackError: AtomicReference<Throwable?>?) {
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
        private const val SALT_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"

        /** A per-process salt, so host tokens of earlier processes never match. zh-CN: 每个进程一个盐值, 使之前进程的宿主 token 不会相同. */
        private val salt: String = SecureRandom().let { random -> String(CharArray(8) { SALT_CHARS[random.nextInt(SALT_CHARS.length)] }) }

        fun hostTokenOf(scriptRuntime: ScriptRuntime): String = "script:$salt:${scriptRuntime.ownerId}"

        /** The `onProgress` argument: `{percent, stage, etaMillis, taskId}`. zh-CN: `onProgress` 的参数: `{percent, stage, etaMillis, taskId}`. */
        fun progressOf(progress: MediaStudioProgress): Map<String, Any?> = linkedMapOf(
            MediaStudioProgressKeys.PERCENT to progress.percent,
            MediaStudioProgressKeys.STAGE to progress.stage,
            MediaStudioProgressKeys.ETA_MILLIS to progress.etaMillis.toDouble(),
            MediaStudioProgressKeys.TASK_ID to progress.taskId.toDouble(),
        )

        /** The `version()` object: `{packageName, versionName, versionCode, contractVersion, ops}`. zh-CN: `version()` 对象. */
        fun versionOf(capabilities: MediaStudioCapabilities): Map<String, Any?> = linkedMapOf(
            "packageName" to capabilities.packageName,
            "versionName" to capabilities.pluginVersionName,
            "versionCode" to capabilities.pluginVersionCode.toDouble(),
            "contractVersion" to capabilities.contractVersion.toDouble(),
            "ops" to capabilities.ops,
        )

        /** The result of a completed task: its values as received, with the task id. zh-CN: 已完成任务的结果: 原样的值, 外加任务号. */
        fun result(values: Map<String, Any?>): Any? = values

        fun withTaskId(values: Map<String, Any?>, taskId: Int): Map<String, Any?> =
            if (values.containsKey(MediaStudioResultKeys.TASK_ID)) values else LinkedHashMap(values).apply { put(MediaStudioResultKeys.TASK_ID, taskId) }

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
