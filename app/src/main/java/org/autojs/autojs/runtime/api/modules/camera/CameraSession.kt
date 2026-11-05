package org.autojs.autojs.runtime.api.modules.camera

import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.eventloop.EventEmitter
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
 * moment later anyway.
 *
 * zh-CN: `camera.open()` 返回的脚本可见 `CameraSession` (3-Prism Camera 路线图 D28, 附录 A.2): 一个 `EventEmitter`, 事件为 `frame(img, meta)`,
 * `dropped(count, lastSeq)`, `error(err)` 与 `close(reason)`, 属性为 `dropped` 与 `holder`, 方法见附录 A.2. 事件在打开会话的线程上到达监听器; 进行中的
 * 分析让脚本存活, 直到 `stopAnalysis()`, `close()` 或会话结束.
 *
 * 帧 (D11, 附录 A.3): `analyze` 的回调与 `frame` 监听器在调用 `analyze` 的线程上运行, 拿到的图像只在它们执行期间有效; 它们返回时宿主回收该图像并把缓冲还给插件.
 * 它们仍在执行时到达的帧相互替换而不排队, `dropped` 计入这些帧.
 *
 * 会话只结束一次: `close()` (原因 `script`), 脚本结束, 或插件 (取景页接管相机时为 `pluginUi`, 以及 `cameraDisconnected`, `policy`, `error`). 收到 `pluginUi`
 * 时, 持有会话的脚本在其 `close` 监听器执行之后停止 (路线图附录 D Q7 = (a)); 脚本线程没能执行到监听器时, 稍后也会停止.
 */
class CameraSession internal constructor(
    private val calls: CameraScriptCalls,
    private val defaults: CameraSessionDefaults,
    /** The `holderLabel` of the session (the script path). zh-CN: 会话的 `holderLabel` (脚本路径). */
    val holder: String?,
    private val onEnded: (CameraSession) -> Unit,
) : EventEmitter(calls.scriptRuntime.bridges) {

    private val scriptRuntime: ScriptRuntime get() = calls.scriptRuntime
    private val events = ScriptAsyncDispatcher(scriptRuntime, keepAlive = false)
    private val lock = Any()
    private val ended = AtomicBoolean(false)
    private val previewCalls = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var client: CameraSessionClient? = null

    @Volatile
    private var closeInfo: CameraClose? = null

    @Volatile
    private var lastDropped = 0L

    private var analysis: Analysis? = null
    private var preview: PreviewBinding? = null

    /** The listener of the plugin session, on Binder threads. zh-CN: 插件会话的监听器, 运行在 Binder 线程上. */
    internal val listener = object : CameraSessionListener {
        override fun onStateChanged(state: Map<String, Any?>) = Unit

        override fun onError(error: CameraError) = post { emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, error)) }

        override fun onClosed(close: CameraClose) = ended(close)
    }

    internal fun attach(client: CameraSessionClient) {
        this.client = client
        if (client.isClosed) client.closeInfo?.let { ended(it) }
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

    fun isClosed(): Boolean = ended.get() || client?.isClosed != false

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
        val session = requireOpen("preview")
        requireFeature(session, CameraContract.FEATURE_PREVIEW)
        val binding = PreviewBinding(surfaceView)
        val previous = synchronized(lock) {
            preview.also { preview = binding }
        }
        onMain {
            previous?.detach()
            binding.attach()
        }
        this
    }

    fun stopPreview(): CameraSession = calls.guarded {
        val binding = synchronized(lock) { preview.also { preview = null } }
        binding?.let { onMain { it.detach() } }
        client?.takeUnless { it.isClosed }?.let { session -> calls.call { previewCalls.withLock { session.stopPreview() } } }
        this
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
        val session = requireOpen("analyze")
        val run = Analysis(callback, ScriptAsyncDispatcher(scriptRuntime, keepAlive = true))
        val previous = synchronized(lock) {
            analysis.also { analysis = run }
        }
        previous?.end()
        try {
            calls.call { session.startAnalysis(request, run.listener) }
        } catch (t: Throwable) {
            synchronized(lock) { if (analysis === run) analysis = null }
            run.end()
            throw t
        }
        if (session.isClosed) run.end()
        this
    }

    fun stopAnalysis(): CameraSession = calls.guarded {
        val run = synchronized(lock) { analysis.also { analysis = null } }
        val session = client
        if (run != null && session != null) lastDropped = session.dropped
        run?.end()
        session?.takeUnless { it.isClosed }?.let { calls.call { it.stopAnalysis() } }
        this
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
    internal suspend fun captureWith(request: CameraCaptureRequest, label: String = "camera.capture"): Any? =
        requireOpen(label).capture(request, decode = true).toImage(scriptRuntime)

    // ------------------------------------------------------------------ controls

    fun torch(vararg args: Any?): CameraSession = control("torch", args) { session, value ->
        session.setTorch(calls.options.booleanValue(value, "torch"))
    }

    fun flashMode(vararg args: Any?): CameraSession = control("flashMode", args) { session, value ->
        session.setFlashMode(calls.options.flashModeValue(value, "flashMode"))
    }

    fun zoom(vararg args: Any?): CameraSession = control("zoom", args) { session, value ->
        session.setZoom(ratio = calls.options.numberValue(value, "zoom").toFloat())
    }

    fun zoomLinear(vararg args: Any?): CameraSession = control("zoomLinear", args) { session, value ->
        session.setZoom(linear = calls.options.numberValue(value, "zoomLinear").toFloat())
    }

    fun exposure(vararg args: Any?): CameraSession = control("exposure", args) { session, value ->
        session.setExposure(calls.options.intValue(value, "exposure"))
    }

    /** `{ratio, min, max, linear}`. zh-CN: `{ratio, min, max, linear}`. */
    fun zoomState(): Any? = calls.guarded {
        val session = requireOpen("zoomState")
        calls.js(CameraScriptValues.zoomState(calls.call { session.getState() }))
    }

    /** `{index, min, max, step}`. zh-CN: `{index, min, max, step}`. */
    fun exposureState(): Any? = calls.guarded {
        val session = requireOpen("exposureState")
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
        val session = requireOpen("focusAt")
        calls.call { session.focusAt(request) }
    }

    /** `state()` (appendix A.2); after the end of the session the last known state with `open` false. zh-CN: `state()` (附录 A.2); 会话结束后为最近已知状态, `open` 为 false. */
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
        calls.js(CameraScriptValues.state(raw, isClosed(), currentDropped(), holder))
    }

    /** Ends the session (reason `script`); idempotent. zh-CN: 结束会话 (原因 `script`); 幂等. */
    fun close() {
        calls.guarded {
            val session = client
            if (session == null) {
                ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder))
            } else {
                session.close()
            }
        }
    }

    /** The close of the script exit ([CameraService.closeAll]): no event reaches the script any more. zh-CN: 脚本退出时的关闭 ([CameraService.closeAll]): 不再有事件到达脚本. */
    internal fun closeForExit() {
        runCatching { events.cancelSilently() }
        client?.close() ?: ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder))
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

    private fun control(label: String, args: Array<out Any?>, block: suspend (CameraSessionClient, Any?) -> Unit): CameraSession = calls.guarded {
        if (args.size != 1) throw CameraScriptOptions.invalid("$label takes one argument, got ${args.size}")
        val value = CameraScriptCalls.optionArg(args[0])
        val session = requireOpen(label)
        calls.call { block(session, value) }
        this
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

    /** Runs [block] on the thread of the session's events; dropped once the script is gone. zh-CN: 在会话事件所在线程上运行 [block]; 脚本已不在时丢弃. */
    private fun post(block: () -> Unit) {
        runCatching { events.dispatchValues(emptyArray()) { block() } }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /** The first end of the session, from any thread. zh-CN: 会话的首次结束, 可在任意线程上发生. */
    private fun ended(close: CameraClose) {
        if (!ended.compareAndSet(false, true)) return
        closeInfo = close
        val run = synchronized(lock) { analysis.also { analysis = null } }
        val binding = synchronized(lock) { preview.also { preview = null } }
        client?.let { if (run != null) lastDropped = it.dropped }
        run?.end()
        binding?.let { onMain { it.detach() } }
        onEnded(this)
        val stopScript = close.reason == CameraContract.CLOSE_REASON_PLUGIN_UI && !scriptRuntime.isExiting
        val accepted = runCatching {
            events.replaceQueuedWithTerminalValues(emptyArray()) {
                try {
                    emit(EVENT_CLOSE, close.reason)
                } finally {
                    if (stopScript) stopScript()
                }
            }
        }.getOrDefault(false)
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
                    if (!session.isClosed) post { emit(EVENT_ERROR, CameraJsErrors.toJs(scriptRuntime, t)) }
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
