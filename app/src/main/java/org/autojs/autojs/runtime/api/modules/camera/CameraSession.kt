package org.autojs.autojs.runtime.api.modules.camera

import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.eventloop.EventEmitter
import org.autojs.autojs.core.plugin.camera.CameraAnalysisRequest
import org.autojs.autojs.core.plugin.camera.CameraCaptureRequest
import org.autojs.autojs.core.plugin.camera.CameraClose
import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.core.plugin.camera.CameraFrameListener
import org.autojs.autojs.core.plugin.camera.CameraSessionClient
import org.autojs.autojs.core.plugin.camera.CameraSessionListener
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Function
import org.mozilla.javascript.Wrapper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The script-visible `CameraSession` of `camera.open()` (3-Prism Camera roadmap D28, appendix A.2): an `EventEmitter` with
 * the events `frame(img, meta)`, `dropped(count, lastSeq)`, `error(err)` and `close(reason)`, the properties `dropped`
 * and `holder`, and the methods of appendix A.2. Events reach the listeners on the thread that opened the session; a
 * running analysis keeps the script alive until `stopAnalysis()`, `close()` or the end of the session.
 *
 * Frames (D11, appendix A.3): the callback of `analyze` and the `frame` listeners run on the thread that called `analyze`
 * with an image that is valid only while they run; when they return the host recycles the image and gives the buffer
 * back to the plugin. Frames that arrive while they still run replace each other instead of queuing, and `dropped` counts
 * them.
 *
 * The session ends once: `close()` (reason `script`), the end of the script, or the plugin (`pluginUi` when the viewfinder
 * of the plugin took the camera, `cameraDisconnected`, `policy`, `error`). On `pluginUi` the script that held the session
 * stops after its `close` listeners ran (roadmap appendix D Q7 = (a)); a script thread that does not get to them stops a
 * moment later anyway. An `error` reported before the end reaches the listeners before `close`, also when the script thread
 * was busy or asleep meanwhile (roadmap appendix D Q62 (a)).
 *
 * Opened on the UI thread (a ui script, roadmap appendix D Q44 (b)), the session connects in the background: `camera.open()`
 * returns at once; `preview`, `analyze`, `stopPreview`, `stopAnalysis` and the controls called on the UI thread meanwhile
 * wait in order and run once the plugin session is there (a failure then arrives as an `error` event, printed to the console
 * when no listener heard it); `state().open` stays false until then; a failed open ends the session with `error` and
 * `close("error")`. Calls from other threads wait for the connection; `capture` and `focusAt` stay refused on the UI thread,
 * and `zoomState` / `exposureState` are refused there while the session connects.
 *
 * zh-CN: `camera.open()` 返回的脚本可见 `CameraSession` (3-Prism Camera 路线图 D28, 附录 A.2): 一个 `EventEmitter`, 事件为 `frame(img, meta)`,
 * `dropped(count, lastSeq)`, `error(err)` 与 `close(reason)`, 属性为 `dropped` 与 `holder`, 方法见附录 A.2. 事件在打开会话的线程上到达监听器; 进行中的
 * 分析让脚本存活, 直到 `stopAnalysis()`, `close()` 或会话结束.
 *
 * 帧 (D11, 附录 A.3): `analyze` 的回调与 `frame` 监听器在调用 `analyze` 的线程上运行, 拿到的图像只在它们执行期间有效; 它们返回时宿主回收该图像并把缓冲还给插件.
 * 它们仍在执行时到达的帧相互替换而不排队, `dropped` 计入这些帧.
 *
 * 会话只结束一次: `close()` (原因 `script`), 脚本结束, 或插件 (取景页接管相机时为 `pluginUi`, 以及 `cameraDisconnected`, `policy`, `error`). 收到 `pluginUi`
 * 时, 持有会话的脚本在其 `close` 监听器执行之后停止 (路线图附录 D Q7 = (a)); 脚本线程没能执行到监听器时, 稍后也会停止. 结束之前报告的 `error` 先于
 * `close` 到达监听器, 期间脚本线程正忙或在休眠时也是如此 (路线图附录 D Q62 (a)).
 *
 * 在 UI 线程上打开时 (ui 脚本, 路线图附录 D Q44 (b)), 会话在后台连接: `camera.open()` 立即返回; 期间在 UI 线程上调用的 `preview`, `analyze`, `stopPreview`,
 * `stopAnalysis` 与各控制方法按顺序等待, 插件会话到达后依次执行 (此时的失败以 `error` 事件到达, 没有监听器收到时打印到控制台); 在此之前 `state().open` 为 false;
 * 打开失败时会话以 `error` 与 `close("error")` 结束. 其他线程上的调用等待连接完成; `capture` 与 `focusAt` 在 UI 线程上仍被拒绝, `zoomState` / `exposureState`
 * 在会话连接期间也在 UI 线程上被拒绝.
 */
class CameraSession internal constructor(
    private val calls: CameraScriptCalls,
    private val defaults: CameraSessionDefaults,
    /** The `holderLabel` of the session (the script path). zh-CN: 会话的 `holderLabel` (脚本路径). */
    val holder: String?,
    private val onEnded: (CameraSession) -> Unit,
) : EventEmitter(calls.scriptRuntime.bridges) {

    private val scriptRuntime: ScriptRuntime get() = calls.scriptRuntime
    private val events = CameraScriptEvents(ScriptAsyncDispatcher(scriptRuntime, keepAlive = false))
    private val lock = Any()
    private val ended = AtomicBoolean(false)
    private val previewCalls = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var client: CameraSessionClient? = null

    /**
     * Set by [connectInBackground]: completes once the open from the UI thread connected and its waiting calls ran, or once
     * it failed. zh-CN: 由 [connectInBackground] 设置: UI 线程上的打开连接完成且等待中的调用运行完毕, 或打开失败时完成.
     */
    @Volatile
    private var ready: CompletableDeferred<Unit>? = null

    /** The calls of the UI thread waiting for the connection. zh-CN: 等待连接的 UI 线程调用. */
    @Volatile
    private var pending: CameraPendingCalls<CameraSessionClient>? = null

    @Volatile
    private var connectJob: Job? = null

    /** [close] came before the plugin session (guarded by [lock]). zh-CN: [close] 先于插件会话到来 (受 [lock] 保护). */
    private var closedEarly = false

    @Volatile
    private var closeInfo: CameraClose? = null

    @Volatile
    private var lastDropped = 0L

    private var analysis: Analysis? = null
    private var preview: PreviewBinding? = null

    /** The listener of the plugin session, on Binder threads. zh-CN: 插件会话的监听器, 运行在 Binder 线程上. */
    internal val listener = object : CameraSessionListener {
        override fun onStateChanged(state: Map<String, Any?>) = Unit

        override fun onError(error: CameraError) = postError { emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, error)) }

        override fun onClosed(close: CameraClose) = ended(close)
    }

    /**
     * Attaches the plugin session; false when the session ended meanwhile (the late plugin session is closed then).
     * zh-CN: 接上插件会话; 会话已在此期间结束时为 false (此时关闭迟到的插件会话).
     */
    internal fun attach(client: CameraSessionClient): Boolean {
        val closedBefore = synchronized(lock) {
            this.client = client
            closedEarly
        }
        if (closedBefore) {
            client.close()
            return false
        }
        if (client.isClosed) {
            client.closeInfo?.let { ended(it) }
            return false
        }
        return true
    }

    /**
     * Opens the plugin session with [open] on the IO dispatcher instead of the calling UI thread (roadmap appendix D Q44 (b)):
     * the binding of the plugin answers on the main thread, which therefore must not wait for it. Calls of the UI thread wait
     * in [pending] meanwhile.
     * zh-CN: 在 IO 调度器而非调用它的 UI 线程上用 [open] 打开插件会话 (路线图附录 D Q44 (b)): 插件绑定在主线程上应答, 因此主线程不能等待它. 期间 UI
     * 线程的调用在 [pending] 中等待.
     */
    internal fun connectInBackground(open: suspend () -> CameraSessionClient) {
        val waiting = CameraPendingCalls<CameraSessionClient>()
        pending = waiting
        ready = CompletableDeferred()
        val job = scriptRuntime.coroutineScope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val opened = try {
                open()
            } catch (t: Throwable) {
                failConnect(t)
                return@launch
            }
            if (attach(opened)) {
                waiting.drain(opened) { call, t -> if (!isClosed()) postError { report(call.label, t) } }
            }
        }
        connectJob = job
        job.invokeOnCompletion { runCatching { finishConnect(waiting) } }
        job.start()
    }

    /** Frames dropped in the current analysis, or in the last one after it stopped. zh-CN: 当前分析的丢帧数, 停止后为最近一次分析的丢帧数. */
    val dropped: Double
        get() = currentDropped().toDouble()

    override fun on(eventName: String, listener: Callable): CameraSession {
        super.on(eventName, listener)
        return this
    }

    override fun once(eventName: String, listener: Callable): CameraSession {
        super.once(eventName, listener)
        return this
    }

    /** Removes every listener of [eventName]. zh-CN: 移除 [eventName] 的全部监听器. */
    fun off(eventName: String): CameraSession {
        removeAllListeners(eventName)
        return this
    }

    /** Removes [listener] from [eventName]. zh-CN: 从 [eventName] 移除 [listener]. */
    fun off(eventName: String, listener: Callable): CameraSession {
        removeListener(eventName, listener)
        return this
    }

    fun isClosed(): Boolean = ended.get() || client?.isClosed ?: !isConnecting()

    // ------------------------------------------------------------------ preview

    /**
     * `preview(view, options?)`: shows the camera in [view], a `SurfaceView` of a ui layout (`<SurfaceView id="cam"/>`) or a
     * floating window; the preview follows the surface (size changes restart it, a destroyed surface stops it). Failures
     * after the call arrive as `error` events.
     * zh-CN: `preview(view, options?)`: 在 [view] 中显示相机画面, [view] 为 ui 布局 (`<SurfaceView id="cam"/>`) 或悬浮窗中的 `SurfaceView`; 预览跟随 surface
     * (尺寸变化时重启, surface 销毁时停止). 调用之后的失败以 `error` 事件到达.
     */
    fun preview(vararg args: Any?): CameraSession = calls.guarded {
        if (args.isEmpty() || args.size > 2) throw CameraScriptOptions.invalid("preview takes (view, options?), got ${args.size} arguments")
        val view = (args[0] as? Wrapper)?.unwrap() ?: args[0]
        val surfaceView = view as? SurfaceView
            ?: throw CameraScriptOptions.invalid("preview needs a SurfaceView, got ${CameraScriptOptions.describe(CameraScriptCalls.optionArg(args[0]))}")
        calls.options.preview(CameraScriptCalls.optionArg(args.getOrNull(1)))
        if (!enqueue("preview") { showPreview(it, surfaceView) }) showPreview(awaitOpen("preview"), surfaceView)
        this
    }

    fun stopPreview(): CameraSession = calls.guarded {
        if (!enqueue("stopPreview") { stopPreviewWith(it) }) {
            waitWhileConnecting()
            calls.call { stopPreviewWith(client) }
        }
        this
    }

    private fun showPreview(session: CameraSessionClient, view: SurfaceView) {
        requireFeature(session, CameraContract.FEATURE_PREVIEW)
        val binding = PreviewBinding(view)
        val previous = synchronized(lock) {
            preview.also { preview = binding }
        }
        onMain {
            previous?.detach()
            binding.attach()
        }
    }

    private suspend fun stopPreviewWith(session: CameraSessionClient?) {
        val binding = synchronized(lock) { preview.also { preview = null } }
        binding?.let { onMain { it.detach() } }
        session?.takeUnless { it.isClosed }?.let { open -> previewCalls.withLock { open.stopPreview() } }
    }

    // ------------------------------------------------------------------ analysis

    /**
     * `analyze(callback?, options?)`: starts the analysis; options override `resolution`, `fps`, `upright` and `mirror` of
     * `camera.open`. An analysis already running stops first.
     * zh-CN: `analyze(callback?, options?)`: 开始分析; 选项覆盖 `camera.open` 的 `resolution`, `fps`, `upright` 与 `mirror`. 已在进行的分析先停止.
     */
    fun analyze(vararg args: Any?): CameraSession = calls.guarded {
        if (args.size > 2) throw CameraScriptOptions.invalid("analyze takes (callback?, options?), got ${args.size} arguments")
        val first = args.getOrNull(0)
        val callback = CameraScriptCalls.functionArg(first)
        val options = if (callback != null || args.size == 2) args.getOrNull(1) else first
        if (callback == null && args.size == 2 && CameraScriptCalls.optionArg(first) != null) {
            throw CameraScriptOptions.invalid("analyze: callback must be a function, got ${CameraScriptOptions.describe(CameraScriptCalls.optionArg(first))}")
        }
        val request = calls.options.analyze(CameraScriptCalls.optionArg(options), defaults)
        // Created on the calling thread, where the frames are delivered. zh-CN: 在调用线程上创建, 帧在该线程上交付.
        val run = Analysis(callback, ScriptAsyncDispatcher(scriptRuntime, keepAlive = true))
        try {
            if (!enqueue("analyze", onDropped = run::end) { startAnalysis(it, request, run) }) {
                val session = awaitOpen("analyze")
                calls.call { startAnalysis(session, request, run) }
            }
        } catch (t: Throwable) {
            run.end()
            throw t
        }
        this
    }

    fun stopAnalysis(): CameraSession = calls.guarded {
        if (!enqueue("stopAnalysis") { stopAnalysisWith(it) }) {
            waitWhileConnecting()
            calls.call { stopAnalysisWith(client) }
        }
        this
    }

    private suspend fun startAnalysis(session: CameraSessionClient, request: CameraAnalysisRequest, run: Analysis) {
        val previous = synchronized(lock) {
            analysis.also { analysis = run }
        }
        previous?.end()
        try {
            session.startAnalysis(request, run.listener)
        } catch (t: Throwable) {
            synchronized(lock) { if (analysis === run) analysis = null }
            run.end()
            throw t
        }
        if (session.isClosed) run.end()
    }

    private suspend fun stopAnalysisWith(session: CameraSessionClient?) {
        val run = synchronized(lock) { analysis.also { analysis = null } }
        if (run != null && session != null) lastDropped = session.dropped
        run?.end()
        session?.takeUnless { it.isClosed }?.stopAnalysis()
    }

    // ------------------------------------------------------------------ capture

    /** `capture(options?)`: a picture with the camera of the session, as an image the script recycles. zh-CN: `capture(options?)`: 用会话的相机拍照, 返回由脚本回收的图像. */
    fun capture(vararg args: Any?): Any? = calls.guarded {
        calls.refuseUiThread("capture")
        val request = calls.options.sessionCapture(captureOptions(args, "capture"))
        calls.call { captureWith(request, "capture") }
    }

    /** `captureAsync(options?)`: the Promise of [capture]. zh-CN: `captureAsync(options?)`: [capture] 的 Promise. */
    fun captureAsync(vararg args: Any?): Any? {
        val request = try {
            calls.options.sessionCapture(captureOptions(args, "captureAsync"))
        } catch (t: Throwable) {
            return calls.rejected(t)
        }
        return calls.async { captureWith(request, "captureAsync") }
    }

    /** A picture of this session, decoded upright (also `camera.capture` while the script holds this session). zh-CN: 本会话拍的照片, 已解码旋正 (脚本持有本会话时 `camera.capture` 也用它). */
    internal suspend fun captureWith(request: CameraCaptureRequest, label: String = "camera.capture"): Any? {
        // Never on the UI thread (refused there): waits while an open from the UI thread connects.
        // zh-CN: 从不在 UI 线程上 (在那里被拒绝): 等待 UI 线程上的打开完成连接.
        if (!RhinoUtils.isUiThread()) ready?.await()
        return requireOpen(label).capture(request, decode = true).toImage(scriptRuntime)
    }

    // ------------------------------------------------------------------ controls

    fun torch(vararg args: Any?): CameraSession = control("torch", args, { calls.options.booleanValue(it, "torch") }) { session, enabled ->
        session.setTorch(enabled)
    }

    fun flashMode(vararg args: Any?): CameraSession = control("flashMode", args, { calls.options.flashModeValue(it, "flashMode") }) { session, mode ->
        session.setFlashMode(mode)
    }

    fun zoom(vararg args: Any?): CameraSession = control("zoom", args, { calls.options.numberValue(it, "zoom").toFloat() }) { session, ratio ->
        session.setZoom(ratio = ratio)
    }

    fun zoomLinear(vararg args: Any?): CameraSession = control("zoomLinear", args, { calls.options.numberValue(it, "zoomLinear").toFloat() }) { session, linear ->
        session.setZoom(linear = linear)
    }

    fun exposure(vararg args: Any?): CameraSession = control("exposure", args, { calls.options.intValue(it, "exposure") }) { session, index ->
        session.setExposure(index)
    }

    /** `{ratio, min, max, linear}`. zh-CN: `{ratio, min, max, linear}`. */
    fun zoomState(): Any? = calls.guarded {
        val session = awaitOpen("zoomState", refuseWhileConnecting = true)
        calls.js(CameraScriptValues.zoomState(calls.call { session.getState() }))
    }

    /** `{index, min, max, step}`. zh-CN: `{index, min, max, step}`. */
    fun exposureState(): Any? = calls.guarded {
        val session = awaitOpen("exposureState", refuseWhileConnecting = true)
        calls.js(CameraScriptValues.exposureState(calls.call { session.getState() }))
    }

    /**
     * `focusAt(x, y, options?)`: focuses and meters at the normalized point (0 - 1 of the upright picture); whether focus
     * locked within 5 seconds.
     * zh-CN: `focusAt(x, y, options?)`: 在归一化坐标点 (旋正画面的 0 - 1) 对焦并测光; 返回是否在 5 秒内对上焦.
     */
    fun focusAt(vararg args: Any?): Boolean = calls.guarded {
        if (args.size !in 2..3) throw CameraScriptOptions.invalid("focusAt takes (x, y, options?), got ${args.size} arguments")
        calls.refuseUiThread("focusAt")
        val request = calls.options.focus(CameraScriptCalls.optionArg(args[0]), CameraScriptCalls.optionArg(args[1]), CameraScriptCalls.optionArg(args.getOrNull(2)))
        val session = awaitOpen("focusAt")
        calls.call { session.focusAt(request) }
    }

    /**
     * `state()` (appendix A.2); after the end of the session the last known state with `open` false; `open` is false as
     * well while an open from the UI thread connects.
     * zh-CN: `state()` (附录 A.2); 会话结束后为最近已知状态, `open` 为 false; UI 线程上的打开仍在连接时 `open` 同样为 false.
     */
    fun state(): Any? = calls.guarded {
        val session = client
        val raw = when {
            session == null -> emptyMap()
            isClosed() -> session.lastState
            else -> try {
                calls.call { session.getState() }
            } catch (e: org.autojs.autojs.core.plugin.camera.CameraPluginException) {
                if (e.code != CameraErrorCodes.SESSION_CLOSED) throw e
                session.lastState
            }
        }
        calls.js(CameraScriptValues.state(raw, isClosed() || session == null, currentDropped(), holder))
    }

    /** Ends the session (reason `script`); idempotent. zh-CN: 结束会话 (原因 `script`); 幂等. */
    fun close() {
        calls.guarded { closeNow() }
    }

    /** The close of the script exit ([CameraService.closeAll]): no event reaches the script any more. zh-CN: 脚本退出时的关闭 ([CameraService.closeAll]): 不再有事件到达脚本. */
    internal fun closeForExit() {
        events.cancelSilently()
        closeNow()
    }

    override fun toString(): String = buildString {
        append("CameraSession { holder: ").append(holder)
        append(", closed: ").append(isClosed())
        closeInfo?.let { append(", reason: ").append(it.reason) }
        append(" }")
    }

    // ------------------------------------------------------------------ plumbing

    private fun captureOptions(args: Array<out Any?>, label: String): Any? {
        if (args.size > 1) throw CameraScriptOptions.invalid("$label takes (options?), got ${args.size} arguments")
        return CameraScriptCalls.optionArg(args.getOrNull(0))
    }

    /** A control: [parse] checks the argument at once, [apply] sends it now or once the session connected. zh-CN: 控制方法: [parse] 立即检查参数, [apply] 立即或在会话连接后发送它. */
    private fun <T> control(label: String, args: Array<out Any?>, parse: (Any?) -> T, apply: suspend (CameraSessionClient, T) -> Unit): CameraSession = calls.guarded {
        if (args.size != 1) throw CameraScriptOptions.invalid("$label takes one argument, got ${args.size}")
        val value = parse(CameraScriptCalls.optionArg(args[0]))
        if (!enqueue(label) { apply(it, value) }) {
            val session = awaitOpen(label)
            calls.call { apply(session, value) }
        }
        this
    }

    /**
     * Queues [work] when called on the UI thread while an open from the UI thread connects; false otherwise (the caller runs
     * it now). zh-CN: 在 UI 线程上且 UI 线程上的打开仍在连接时把 [work] 排入队列; 否则为 false (由调用方立即执行).
     */
    private fun enqueue(label: String, onDropped: (() -> Unit)? = null, work: suspend (CameraSessionClient) -> Unit): Boolean {
        val waiting = pending ?: return false
        return RhinoUtils.isUiThread() && waiting.offer(CameraPendingCalls.Call(label, onDropped, work))
    }

    /** An open from the UI thread is still connecting. zh-CN: UI 线程上的打开仍在连接中. */
    private fun isConnecting(): Boolean = client == null && ready?.isCompleted == false

    /** Off the UI thread, waits while an open from the UI thread connects. zh-CN: 不在 UI 线程上时, 等待 UI 线程上的打开完成连接. */
    private fun waitWhileConnecting() {
        val signal = ready ?: return
        if (!signal.isCompleted && !RhinoUtils.isUiThread()) calls.call { signal.await() }
    }

    /**
     * The plugin session of a call that runs now ([waitWhileConnecting] first). A call that cannot wait in [pending] is
     * refused on the UI thread while the session connects when [refuseWhileConnecting] is true.
     * zh-CN: 立即执行的调用所用的插件会话 (先 [waitWhileConnecting]). [refuseWhileConnecting] 为 true 时, 不能在 [pending] 中等待的调用在会话连接期间于
     * UI 线程上被拒绝.
     */
    private fun awaitOpen(label: String, refuseWhileConnecting: Boolean = false): CameraSessionClient {
        if (refuseWhileConnecting && isConnecting() && RhinoUtils.isUiThread()) {
            throw CameraErrorMapper.failure(
                CameraErrorCodes.INVALID_ARGUMENT,
                "$label: the camera session opened on the UI thread is still connecting; call it there once state().open is true",
            )
        }
        waitWhileConnecting()
        return requireOpen(label)
    }

    private fun requireOpen(label: String): CameraSessionClient {
        val session = client
        if (session == null || isClosed()) throw CameraErrorMapper.failure(CameraErrorCodes.SESSION_CLOSED, "$label: the camera session is closed")
        return session
    }

    private fun requireFeature(session: CameraSessionClient, feature: String) {
        if (feature !in session.features) {
            throw CameraErrorMapper.failure(CameraErrorCodes.UNSUPPORTED, "the camera plugin does not offer \"$feature\"")
        }
    }

    private fun currentDropped(): Long {
        val running = synchronized(lock) { analysis } != null
        val session = client
        return if (running && session != null && !session.isClosed) session.dropped else lastDropped
    }

    /**
     * Runs [block] on the thread of the session's events; replaced by the end of the session, dropped once the script is
     * gone. zh-CN: 在会话事件所在线程上运行 [block]; 会被会话结束替换, 脚本已不在时丢弃.
     */
    private fun post(block: () -> Unit) = events.post(block)

    /**
     * Like [post] for an `error` event, which the end of the session still delivers before `close` (roadmap appendix D
     * Q62 (a)). zh-CN: 与 [post] 相同, 但用于 `error` 事件: 会话结束时仍在 `close` 之前派发 (路线图附录 D Q62 (a)).
     */
    private fun postError(block: () -> Unit) = events.postError(block)

    /**
     * Emits `error` for a failure no call could throw (a waiting call, the open from the UI thread), on the thread of the
     * session's events; printed to the console when no listener heard it.
     * zh-CN: 为没有调用可以抛出的失败 (等待中的调用, UI 线程上的打开) 发出 `error`, 运行在会话事件所在线程上; 没有监听器收到时打印到控制台.
     */
    private fun report(label: String, t: Throwable) {
        if (!emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, t))) {
            runCatching { scriptRuntime.console.error("$label: ${CameraJsErrors.message(CameraJsErrors.errorOf(t), CameraJsErrors.Android)}") }
        }
    }

    /** The open from the UI thread failed: `error`, then `close("error")`. zh-CN: UI 线程上的打开失败: 先 `error`, 再 `close("error")`. */
    private fun failConnect(t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException || ScriptInterruptedException.causedByInterrupt(t)) {
            ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder))
        } else {
            ended(CameraClose(CameraContract.CLOSE_REASON_ERROR, holder, CameraJsErrors.errorOf(t)), failure = t)
        }
    }

    /** The end of the connection, whatever its outcome. zh-CN: 连接的结束, 无论结果如何. */
    private fun finishConnect(waiting: CameraPendingCalls<CameraSessionClient>) {
        waiting.drop()
        // Cancelled before it could connect or fail (closed meanwhile, or the script exits).
        // zh-CN: 在连接成功或失败之前即被取消 (期间被关闭, 或脚本退出).
        if (client == null) ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder))
        ready?.complete(Unit)
    }

    /** Closes the plugin session, or ends a session still connecting and cancels its open. zh-CN: 关闭插件会话, 或结束仍在连接的会话并取消其打开. */
    private fun closeNow() {
        val session = synchronized(lock) {
            client.also { if (it == null) closedEarly = true }
        }
        if (session != null) {
            session.close()
            return
        }
        connectJob?.cancel()
        ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder))
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /**
     * The first end of the session, from any thread. The end drops the queued events except the `error` events the script
     * has not received yet, which come first ([CameraScriptEvents], roadmap appendix D Q62 (a)); [failure] (the failed open
     * from the UI thread) is reported after them, right before `close`.
     * zh-CN: 会话的首次结束, 可在任意线程上发生. 结束时丢弃已排队的事件, 但脚本尚未收到的 `error` 事件先行派发 ([CameraScriptEvents], 路线图附录 D
     * Q62 (a)); [failure] (UI 线程上失败的打开) 在它们之后, 紧接在 `close` 之前报告.
     */
    private fun ended(close: CameraClose, failure: Throwable? = null) {
        if (!ended.compareAndSet(false, true)) return
        closeInfo = close
        val run = synchronized(lock) { analysis.also { analysis = null } }
        val binding = synchronized(lock) { preview.also { preview = null } }
        client?.let { if (run != null) lastDropped = it.dropped }
        run?.end()
        binding?.let { onMain { it.detach() } }
        onEnded(this)
        val stopScript = close.reason == CameraContract.CLOSE_REASON_PLUGIN_UI && !scriptRuntime.isExiting
        val accepted = events.end {
            try {
                failure?.let { report("camera.open", it) }
                emit(EVENT_CLOSE, close.reason)
            } finally {
                if (stopScript) stopScript()
            }
        }
        if (stopScript) {
            // The script thread may be busy or asleep and never get to the close listeners: stop it a moment later anyway.
            // zh-CN: 脚本线程可能正忙或在休眠, 执行不到 close 监听器: 稍后无论如何都停止它.
            mainHandler.postDelayed({ stopScript() }, if (accepted) PLUGIN_UI_STOP_GRACE_MILLIS else 0L)
        }
    }

    /**
     * Stops the script: on a script thread `exit()` throws the interrupt that ends the current listener, on the main
     * thread it only stops the engine.
     * zh-CN: 停止脚本: 在脚本线程上 `exit()` 抛出中断以结束当前监听器, 在主线程上只停止引擎.
     */
    private fun stopScript() {
        if (!scriptRuntime.isExiting) scriptRuntime.exit()
    }

    /** One `analyze` run: its frames dispatcher keeps the script alive until [end]. zh-CN: 一次 `analyze`: 其帧分发器让脚本存活直到 [end]. */
    private inner class Analysis(private val callback: Function?, private val frames: ScriptAsyncDispatcher) {

        val pump = CameraFramePump(
            schedule = { run -> frames.dispatchValues(emptyArray()) { run() } },
            deliverOne = ::deliver,
        )

        val listener = object : CameraFrameListener {
            override fun onFrameAvailable() {
                runCatching { pump.onFrameAvailable() }
            }

            override fun onDropped(total: Long, lastSeq: Long) = post { emit(EVENT_DROPPED, total.toDouble(), lastSeq.toDouble()) }
        }

        fun end() {
            pump.stop()
            runCatching { frames.replaceQueuedWithTerminalValues() }
        }

        private fun deliver(): Boolean {
            val session = client ?: return false
            if (pump.isStopped) return false
            val frame = try {
                session.takeFrame()
            } catch (t: Throwable) {
                if (ScriptInterruptedException.causedByInterrupt(t)) throw t
                emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, t))
                return false
            } ?: return false
            val image = try {
                frame.toImage(scriptRuntime)
            } catch (t: Throwable) {
                frame.close()
                throw t
            }
            try {
                val meta = calls.js(
                    CameraScriptValues.frameMeta(
                        seq = frame.seq,
                        width = frame.width,
                        height = frame.height,
                        rotationDegrees = frame.rotationDegrees,
                        upright = frame.upright,
                        mirrored = frame.mirrored,
                        timestampNanos = frame.timestampNanos,
                        facing = frame.facing,
                        dropped = frame.dropped,
                    )
                )
                callback?.let { scriptRuntime.bridges.call(it, this@CameraSession, arrayOf(image, meta)) }
                if (listenerCount(EVENT_FRAME) > 0) emit(EVENT_FRAME, image, meta)
            } finally {
                // D11: the frame is valid only while the callback runs. zh-CN: D11: 帧只在回调执行期间有效.
                image.recycle()
                frame.close()
            }
            return true
        }
    }

    /**
     * Follows the surface of [view] (main thread only): a created or resized surface (re)starts the preview with the
     * display rotation, a destroyed one stops it before the surface goes away.
     * zh-CN: 跟随 [view] 的 surface (仅主线程): surface 创建或尺寸变化时以屏幕方向 (重新) 开始预览, 销毁时在 surface 消失之前停止预览.
     */
    private inner class PreviewBinding(private val view: SurfaceView) : SurfaceHolder.Callback {

        @Volatile
        private var attached = false

        fun attach() {
            attached = true
            view.holder.addCallback(this)
            val surface = view.holder.surface
            if (surface != null && surface.isValid && view.width > 0 && view.height > 0) start(surface, view.width, view.height)
        }

        fun detach() {
            if (!attached) return
            attached = false
            view.holder.removeCallback(this)
        }

        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (attached && width > 0 && height > 0) start(holder.surface, width, height)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            val session = client?.takeUnless { it.isClosed } ?: return
            // The plugin must stop drawing before the surface goes away; bounded, as the main thread waits.
            // zh-CN: 插件须在 surface 消失之前停止绘制; 主线程在等待, 因此设有上限.
            runCatching {
                runBlocking {
                    withTimeoutOrNull(SURFACE_DESTROY_WAIT_MILLIS) { previewCalls.withLock { session.stopPreview() } }
                }
            }
        }

        private fun start(surface: Surface, width: Int, height: Int) {
            val session = client?.takeUnless { it.isClosed } ?: return
            @Suppress("DEPRECATION")
            val rotation = view.display?.rotation ?: Surface.ROTATION_0
            scriptRuntime.coroutineScope.launch(Dispatchers.IO) {
                try {
                    previewCalls.withLock {
                        if (attached && !session.isClosed) session.startPreview(surface, width, height, rotation)
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    if (!session.isClosed) postError { emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, t)) }
                }
            }
        }
    }

    companion object {
        const val EVENT_FRAME = "frame"
        const val EVENT_DROPPED = "dropped"
        const val EVENT_ERROR = "error"
        const val EVENT_CLOSE = "close"

        private const val PLUGIN_UI_STOP_GRACE_MILLIS = 3_000L
        private const val SURFACE_DESTROY_WAIT_MILLIS = 1_500L
    }
}
