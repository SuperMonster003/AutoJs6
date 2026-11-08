package org.autojs.autojs.core.plugin.camera

import android.graphics.Bitmap
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.view.Surface
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.camera.api.CameraCapabilityKeys
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraFrameKeys
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraOptionKeys
import org.autojs.plugin.camera.api.CameraResultKeys
import org.autojs.plugin.camera.api.ICameraCaptureCallback
import org.autojs.plugin.camera.api.ICameraFrameCallback
import org.autojs.plugin.camera.api.ICameraSession
import org.autojs.plugin.camera.api.ICameraSessionCallback
import java.io.Closeable
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/**
 * Receives the frames of one analysis run: [onFrameAvailable] says a frame waits for [CameraSessionClient.takeFrame]
 * (called on a Binder thread; post and return), [onDropped] the total of dropped frames after a plugin report.
 * zh-CN: 接收一次分析的帧: [onFrameAvailable] 表示有帧等待 [CameraSessionClient.takeFrame] (在 Binder 线程调用; 投递后返回), [onDropped] 为插件报告后的
 * 丢帧总数.
 */
interface CameraFrameListener {

    fun onFrameAvailable()

    fun onDropped(total: Long, lastSeq: Long) = Unit
}

/**
 * One frame handed to the script (3-Prism Camera roadmap D19, D27): [bitmap] is a copy owned by the caller (upright and
 * mirrored as asked), the header fields are those of the plugin ([rotationDegrees] is the camera's rotation from
 * upright, whether the plugin or the host turned the frame; [pluginRotated] tells which, roadmap appendix D Q66 (a)),
 * [dropped] counts the frames dropped so far (plugin plus host). [close] releases the block to the plugin, once; call it
 * when the script callback returns.
 * zh-CN: 交给脚本的一帧 (3-Prism Camera 路线图 D19, D27): [bitmap] 是归调用方所有的副本 (按要求旋正与镜像), 头部字段来自插件 ([rotationDegrees] 是相机
 * 相对正向的旋转, 不论由插件还是宿主旋正; [pluginRotated] 表示是否由插件旋正, 路线图附录 D Q66 (a)), [dropped] 为迄今的丢帧数 (插件加宿主). [close]
 * 把块归还插件, 只执行一次; 在脚本回调返回时调用.
 */
class CameraFrame internal constructor(
    val bitmap: Bitmap,
    val seq: Long,
    val timestampNanos: Long,
    val rotationDegrees: Int,
    val facing: String?,
    val upright: Boolean,
    val mirrored: Boolean,
    val dropped: Long,
    val pluginRotated: Boolean = false,
    private val onClose: () -> Unit,
) : Closeable {

    private val closed = AtomicBoolean(false)

    val width: Int get() = bitmap.width

    val height: Int get() = bitmap.height

    /** [bitmap] as an image of [scriptRuntime] (the script recycles it). zh-CN: 以 [scriptRuntime] 的图像形式返回 [bitmap] (由脚本回收). */
    fun toImage(scriptRuntime: ScriptRuntime): ImageWrapper = ImageWrapper.ofBitmap(scriptRuntime, bitmap)

    override fun close() {
        if (closed.compareAndSet(false, true)) runCatching { onClose() }
    }
}

/**
 * One analysis run on the host side (roadmap D27, appendix C steps 4 - 7): the frames of the plugin pass the checks of
 * [CameraFrameGeometry] and wait in a [CameraFrameSlot]; a replaced or refused frame is released at once, a frame the
 * script takes is copied only then ([CameraFrameTransport.copy]) and released when its [CameraFrame] closes.
 * zh-CN: 宿主侧的一次分析 (路线图 D27, 附录 C 第 4 - 7 步): 插件的帧经 [CameraFrameGeometry] 检查后在 [CameraFrameSlot] 中等待; 被替换或被拒的帧立即归还,
 * 脚本取走的帧此时才拷贝 ([CameraFrameTransport.copy]), 其 [CameraFrame] 关闭时归还.
 */
internal class CameraAnalysisRun(
    private val transport: CameraFrameTransport,
    val request: CameraAnalysisRequest,
    listener: CameraFrameListener,
    private val release: (bufferIndex: Int, seq: Long) -> Unit,
) {

    @Volatile
    private var listener: CameraFrameListener? = listener

    private val slot = CameraFrameSlot<CameraPendingFrame>({ it.header.bufferIndex }, { it.header.seq })

    @Volatile
    private var pluginDropped = 0L

    val geometry: CameraFrameGeometry get() = transport.geometry

    val sharedMemory: Boolean get() = transport.sharedMemory

    /** Frames dropped in this run: the plugin's cumulative count plus the host's replacements. zh-CN: 本次分析的丢帧数: 插件的累计数加宿主的替换数. */
    val dropped: Long get() = pluginDropped + slot.hostDropped

    val isStopped: Boolean get() = slot.isClosed

    fun offer(frame: CameraPendingFrame) {
        if (transport.geometry.checkFrame(frame.header, slot.lastAcceptedSeq) != null) {
            refuse(frame)
            return
        }
        when (val offer = slot.offer(frame)) {
            is CameraFrameSlot.Offer.Accepted -> {
                offer.replaced?.let { releaseNow(it) }
                listener?.let { runCatching { it.onFrameAvailable() } }
            }
            is CameraFrameSlot.Offer.Rejected -> refuse(frame)
        }
    }

    fun onPluginDropped(count: Long, lastSeq: Long) {
        if (slot.isClosed) return
        if (count > pluginDropped) pluginDropped = count
        listener?.let { runCatching { it.onDropped(dropped, lastSeq) } }
    }

    /**
     * The waiting frame copied for the script, or null when none waits or the script still holds one; a copy failure
     * releases the frame and leaves as [CameraPluginException].
     * zh-CN: 为脚本拷贝的等待帧; 没有等待帧或脚本仍持有一帧时为 null. 拷贝失败时归还该帧并以 [CameraPluginException] 抛出.
     */
    fun take(): CameraFrame? {
        val pending = slot.take() ?: return null
        val header = pending.header
        // Only the mirror is left for a frame the plugin turned upright (roadmap appendix D Q66 (a)).
        // zh-CN: 插件已旋正的帧只剩镜像 (路线图附录 D Q66 (a)).
        val transform = CameraPixelTransform.forFrame(header.rotationDegrees, request.upright, request.mirror, header.appliedRotationDegrees)
        val bitmap = try {
            transport.copy(pending, transform)
        } catch (t: Throwable) {
            finish(pending)
            throw CameraErrorMapper.wrap(t, CameraErrorMapper.Phase.CALL)
        }
        return CameraFrame(
            bitmap = bitmap,
            seq = header.seq,
            timestampNanos = header.timestampNanos,
            rotationDegrees = header.cameraRotationDegrees,
            facing = header.facing,
            upright = request.upright,
            mirrored = request.mirror,
            dropped = dropped,
            pluginRotated = header.appliedRotationDegrees != null,
        ) { finish(pending) }
    }

    /** Stops the run: the waiting frame is dropped without a release, the blocks are unmapped. zh-CN: 停止本次分析: 等待帧不归还即丢弃, 解除块的映射. */
    fun stop() {
        listener = null
        slot.close()?.close()
        transport.close()
    }

    private fun finish(pending: CameraPendingFrame) {
        pending.close()
        if (slot.finish(pending)) runCatching { release(pending.header.bufferIndex, pending.header.seq) }
    }

    private fun releaseNow(frame: CameraPendingFrame) {
        frame.close()
        runCatching { release(frame.header.bufferIndex, frame.header.seq) }
    }

    /** A refused frame goes back unless its block is invalid, held by the host, or the run stopped. zh-CN: 被拒的帧会被归还, 除非其块无效, 正被宿主持有或分析已停止. */
    private fun refuse(frame: CameraPendingFrame) {
        frame.close()
        val index = frame.header.bufferIndex
        if (index !in 0 until CameraLimits.FRAME_BUFFER_COUNT || slot.isClosed || slot.holds(index)) return
        runCatching { release(index, frame.header.seq) }
    }
}

/**
 * The frame callback of one analysis run, a relay: frames that arrive before the `startAnalysis` answer was read wait
 * (at most [CameraLimits.FRAME_BUFFER_COUNT], the plugin cannot send more unreleased), and after [clear] frames are only
 * closed (the plugin drops its blocks at `stopAnalysis`). A oneway Binder keeps the call order of one callback object.
 * zh-CN: 一次分析的帧回调中继: 在读取 `startAnalysis` 应答之前到达的帧先等待 (至多 [CameraLimits.FRAME_BUFFER_COUNT] 帧, 插件无法发送更多未归还的帧),
 * [clear] 之后的帧只被关闭 (插件在 `stopAnalysis` 时丢弃其块). oneway Binder 保持同一回调对象的调用顺序.
 */
internal class CameraFrameCallbackRelay : ICameraFrameCallback.Stub() {

    private var run: CameraAnalysisRun? = null
    private var cleared = false
    private val early = ArrayList<CameraPendingFrame>(CameraLimits.FRAME_BUFFER_COUNT)
    private var earlyDropped: Pair<Long, Long>? = null

    @Synchronized
    fun attach(target: CameraAnalysisRun) {
        if (cleared) return
        run = target
        early.forEach { target.offer(it) }
        early.clear()
        earlyDropped?.let { (count, lastSeq) -> target.onPluginDropped(count, lastSeq) }
        earlyDropped = null
    }

    @Synchronized
    fun clear() {
        cleared = true
        run = null
        early.forEach { it.close() }
        early.clear()
    }

    override fun onFrame(frame: Bundle?) {
        val pending = CameraPendingFrame.of(frame) ?: return
        synchronized(this) {
            val target = run
            when {
                target != null -> target.offer(pending)
                !cleared && early.size < CameraLimits.FRAME_BUFFER_COUNT -> early += pending
                else -> pending.close()
            }
        }
    }

    override fun onDropped(info: Bundle?) {
        info ?: return
        val count = CameraBundles.longOf(info, CameraFrameKeys.DROPPED_COUNT) ?: return
        val lastSeq = CameraBundles.longOf(info, CameraFrameKeys.LAST_SEQ) ?: 0L
        synchronized(this) {
            val target = run
            when {
                target != null -> target.onPluginDropped(count, lastSeq)
                !cleared -> earlyDropped = count to lastSeq
            }
        }
    }
}

/**
 * The session callback, a relay into [CameraSessionEvents] whose target is cleared at the close, so a plugin keeping a
 * stale reference reaches nothing of the script runtime (protocol "Resource ownership").
 * zh-CN: 会话回调中继, 转发到 [CameraSessionEvents], 关闭时清除目标, 保留过期引用的插件触及不到脚本运行时的任何内容 (协议 "Resource ownership" 一节).
 */
internal class CameraSessionCallbackRelay(events: CameraSessionEvents) : ICameraSessionCallback.Stub() {

    private val target = AtomicReference<CameraSessionEvents?>(events)

    fun clear() {
        target.set(null)
    }

    override fun onStateChanged(state: Bundle?) {
        target.get()?.state(CameraBundles.plain(state))
    }

    override fun onError(error: Bundle?) {
        target.get()?.error(CameraBundles.errorOf(error) ?: CameraErrorMapper.normalize(CameraErrorCodes.INTERNAL, "the camera plugin reported an error without a code"))
    }

    override fun onClosed(reason: Bundle?) {
        val events = target.getAndSet(null) ?: return
        events.close(
            CameraSessionEvents.closeOf(
                reason = reason?.getString(CameraResultKeys.REASON),
                holder = reason?.getString(CameraResultKeys.HOLDER),
                error = CameraBundles.errorOf(reason),
            ),
        )
    }
}

/**
 * The outcome of one capture (session `capture` or the viewfinder): exactly one picture or one error; a picture that
 * arrives once the waiter gave up is closed.
 * zh-CN: 一次拍照 (会话 `capture` 或取景页) 的结果: 恰好一张照片或一个错误; 等待方放弃之后到达的照片会被关闭.
 */
internal class CameraCaptureWaiter {

    class Received(val jpeg: ParcelFileDescriptor?, val meta: Bundle?)

    /** Taken or given up: later pictures are closed. zh-CN: 已取走或已放弃: 之后的照片会被关闭. */
    private object Done

    // Null while pending, then a [Received] or a [CameraError], [Done] once taken or given up.
    // zh-CN: 等待期间为 null, 之后为 [Received] 或 [CameraError], 取走或放弃后为 [Done].
    private val state = AtomicReference<Any?>(null)
    private val signal = CompletableDeferred<Unit>()

    fun deliver(jpeg: ParcelFileDescriptor?, meta: Bundle?) {
        if (state.compareAndSet(null, Received(jpeg, meta))) signal.complete(Unit) else closeQuietly(jpeg)
    }

    fun fail(error: CameraError) {
        if (state.compareAndSet(null, error)) signal.complete(Unit)
    }

    /** Waits [timeoutMs] (null: no limit) for the outcome; the received picture belongs to the caller. zh-CN: 等待结果 [timeoutMs] (null 表示不限); 收到的照片归调用方. */
    suspend fun await(timeoutMs: Long?, label: String): Received {
        try {
            if (timeoutMs == null) signal.await() else withTimeout(timeoutMs) { signal.await() }
        } catch (e: CancellationException) {
            abandon()
            if (e is TimeoutCancellationException) {
                throw CameraErrorMapper.failure(CameraErrorCodes.TIMEOUT, "$label delivered no picture within $timeoutMs ms", e)
            }
            throw e
        }
        return when (val outcome = state.getAndSet(Done)) {
            is Received -> outcome
            is CameraError -> throw CameraPluginException(outcome)
            else -> throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "$label was awaited twice")
        }
    }

    /** The caller gave up: a picture delivered but not taken is closed, later ones too. zh-CN: 调用方放弃: 已送达但未取走的照片被关闭, 之后的也一样. */
    fun abandon() {
        (state.getAndSet(Done) as? Received)?.let { closeQuietly(it.jpeg) }
    }

    private fun closeQuietly(jpeg: ParcelFileDescriptor?) {
        jpeg?.let { runCatching { it.close() } }
    }
}

/** The capture callback, a relay into one [CameraCaptureWaiter]. zh-CN: 拍照回调中继, 转发到一个 [CameraCaptureWaiter]. */
internal class CameraCaptureCallbackRelay(waiter: CameraCaptureWaiter) : ICameraCaptureCallback.Stub() {

    private val target = AtomicReference<CameraCaptureWaiter?>(waiter)

    fun clear() {
        target.set(null)
    }

    override fun onCaptured(jpeg: ParcelFileDescriptor?, meta: Bundle?) {
        val waiter = target.getAndSet(null)
        if (waiter == null) {
            jpeg?.let { runCatching { it.close() } }
            return
        }
        waiter.deliver(jpeg, meta)
    }

    override fun onError(error: Bundle?) {
        target.getAndSet(null)?.fail(CameraBundles.errorOf(error) ?: CameraErrorMapper.normalize(CameraErrorCodes.INTERNAL, "the capture failed without an error code"))
    }
}

/**
 * Bounded Binder calls: the blocking call runs on the IO executor while the caller waits at most `timeoutMs`; a result
 * that arrives after the caller gave up (timeout or cancellation) goes to `abandon`, so no session or block leaks.
 * zh-CN: 有界的 Binder 调用: 阻塞调用在 IO 执行器上运行, 调用方至多等待 `timeoutMs`; 调用方放弃 (超时或取消) 之后到达的结果交给 `abandon`,
 * 因此不会泄漏会话或块.
 */
internal object CameraCalls {

    private class Arrived<T>(val value: T)

    private val executor = Dispatchers.IO.asExecutor()

    suspend fun <T> bounded(label: String, timeoutMs: Long, abandon: (T) -> Unit = {}, block: () -> T): T {
        // Null until the call returns, then the result; the caller swaps in [gaveUp] when it stops waiting.
        // zh-CN: 调用返回之前为 null, 之后为结果; 调用方停止等待时换成 [gaveUp].
        val state = AtomicReference<Any?>(null)
        val gaveUp = Any()
        val outcome = CompletableDeferred<T>()
        executor.execute {
            val value = try {
                block()
            } catch (t: Throwable) {
                outcome.completeExceptionally(t)
                return@execute
            }
            if (state.compareAndSet(null, Arrived(value))) outcome.complete(value) else runCatching { abandon(value) }
        }
        try {
            return withTimeout(timeoutMs) { outcome.await() }
        } catch (e: CancellationException) {
            @Suppress("UNCHECKED_CAST")
            (state.getAndSet(gaveUp) as? Arrived<T>)?.let { runCatching { abandon(it.value) } }
            if (e is TimeoutCancellationException) {
                throw CameraErrorMapper.failure(CameraErrorCodes.TIMEOUT, "$label did not answer within $timeoutMs ms", e)
            }
            throw e
        } catch (e: CameraPluginException) {
            throw e
        } catch (t: Throwable) {
            throw CameraErrorMapper.wrap(t, CameraErrorMapper.Phase.CALL)
        }
    }

    /** Runs [block] on the IO executor and waits at most [timeoutMs] for it; failures are ignored. zh-CN: 在 IO 执行器上运行 [block] 并至多等待 [timeoutMs]; 忽略失败. */
    fun quietly(timeoutMs: Long, block: () -> Unit) {
        val task = FutureTask { block() }
        executor.execute(task)
        try {
            task.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
            // Timed out or failed; the session is released locally anyway. zh-CN: 超时或失败; 会话无论如何都会在本地释放.
        }
    }
}

/**
 * One open camera session (3-Prism Camera roadmap D24, D30, appendix D Q7): it holds the dedicated binding lease of the
 * plugin service for its whole life, links to the death of the plugin process, checks every argument and the features
 * of the plugin before a transaction, and bounds every call. The session ends exactly once: [close] (reason `script`),
 * [closeByHost] (`host`), the plugin's `onClosed` (`pluginUi` when the viewfinder took the camera, `cameraDisconnected`,
 * `policy`, `error`) or the death of the plugin process (`error`, `SESSION_CLOSED`); then the analysis stops, pending
 * captures fail with `SESSION_CLOSED`, the relays are cleared and the binding is released, and the listener hears
 * `onClosed` last with reason and holder unchanged. Stopping the script on `pluginUi` is up to the script layer (P1.4).
 * zh-CN: 一个打开的相机会话 (3-Prism Camera 路线图 D24, D30, 附录 D Q7): 在整个生命周期内持有插件服务的专用绑定租约, 监听插件进程死亡, 在事务之前检查
 * 全部参数与插件的功能, 并为每个调用设上限. 会话只结束一次: [close] (原因 `script`), [closeByHost] (`host`), 插件的 `onClosed` (取景页接管相机时为
 * `pluginUi`, 以及 `cameraDisconnected`, `policy`, `error`) 或插件进程死亡 (`error`, `SESSION_CLOSED`); 随后停止分析, 未完成的拍照以 `SESSION_CLOSED`
 * 失败, 清除中继并释放绑定, 监听器最后收到原样携带原因与持有者的 `onClosed`. 收到 `pluginUi` 后停止脚本由脚本层负责 (P1.4).
 */
class CameraSessionClient internal constructor(
    private val leased: AidlPluginHost.LeasedCall<ICameraSession>,
    private val events: CameraSessionEvents,
    private val callback: CameraSessionCallbackRelay,
    /** The contract version agreed with the plugin. zh-CN: 与插件商定的契约版本. */
    val contractVersion: Int,
    /** The features the plugin offers (`CameraContract.FEATURES`). zh-CN: 插件提供的功能. */
    val features: Set<String>,
    /** The `holderLabel` sent at `openSession` (the script path). zh-CN: `openSession` 时发送的 `holderLabel` (脚本路径). */
    val holderLabel: String?,
) : Closeable {

    private val session: ICameraSession get() = leased.value
    private val released = AtomicBoolean(false)
    private val died = AtomicBoolean(false)
    private val deathRecipient = IBinder.DeathRecipient { onDied() }
    private val lock = Any()
    private var analysis: CameraAnalysisRun? = null
    private var frameRelay: CameraFrameCallbackRelay? = null
    private val captures = ArrayList<CameraCaptureWaiter>()

    init {
        try {
            session.asBinder().linkToDeath(deathRecipient, 0)
        } catch (e: RemoteException) {
            onDied()
        }
        events.attach { releaseLocally() }
    }

    /** Whether the session ended. zh-CN: 会话是否已结束. */
    val isClosed: Boolean get() = released.get() || events.isClosed

    /** How the session ended, null while open. zh-CN: 会话的结束方式, 打开期间为 null. */
    val closeInfo: CameraClose? get() = events.closeInfo

    /** The state keys last reported. zh-CN: 最近报告的状态键. */
    val lastState: Map<String, Any?> get() = events.lastState

    /** Frames dropped in the current analysis run, 0 without one. zh-CN: 当前分析中的丢帧数, 没有分析时为 0. */
    val dropped: Long get() = synchronized(lock) { analysis }?.dropped ?: 0L

    // ------------------------------------------------------------------ preview

    suspend fun startPreview(surface: Surface, surfaceWidth: Int, surfaceHeight: Int, surfaceRotation: Int): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_PREVIEW)
        if (surfaceWidth <= 0 || surfaceHeight <= 0) throw CameraRequestChecks.invalid("surface size ${surfaceWidth}x$surfaceHeight is not positive")
        if (surfaceRotation !in Surface.ROTATION_0..Surface.ROTATION_270) throw CameraRequestChecks.invalid("surface rotation $surfaceRotation is not one of Surface.ROTATION_0 - ROTATION_270")
        if (!surface.isValid) throw CameraRequestChecks.invalid("the surface is not valid")
        val options = CameraBundles.request(contractVersion) {
            putInt(CameraOptionKeys.SURFACE_WIDTH, surfaceWidth)
            putInt(CameraOptionKeys.SURFACE_HEIGHT, surfaceHeight)
            putInt(CameraOptionKeys.SURFACE_ROTATION, surfaceRotation)
        }
        return state("startPreview") { it.startPreview(surface, options) }
    }

    suspend fun stopPreview(): Map<String, Any?> = state("stopPreview") { it.stopPreview() }

    // ------------------------------------------------------------------ analysis

    /**
     * Starts an analysis run whose frames reach [listener] (a run in progress stops first); answers the plain values of
     * the `startAnalysis` answer (`width`, `height`, `actualFps`, ...). A malformed answer is `INTERNAL` and stops the
     * analysis in the plugin.
     * zh-CN: 开始一次分析, 其帧到达 [listener] (进行中的分析先停止); 返回 `startAnalysis` 应答的普通值 (`width`, `height`, `actualFps` 等). 格式错误的应答为
     * `INTERNAL`, 并停止插件中的分析.
     */
    suspend fun startAnalysis(request: CameraAnalysisRequest, listener: CameraFrameListener): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_ANALYSIS)
        val checked = request.validated()
        stopAnalysisLocally()
        val relay = CameraFrameCallbackRelay()
        synchronized(lock) {
            if (released.get()) throw closed("startAnalysis")
            frameRelay = relay
        }
        var values: Map<String, Any?> = emptyMap()
        val transport = try {
            val answer = call("startAnalysis", CameraFrameTransport::discard) { it.startAnalysis(checked.toBundle(contractVersion), relay) }
            values = CameraBundles.plain(answer) - CameraResultKeys.BUFFERS
            try {
                CameraFrameTransport.open(answer)
            } catch (t: Throwable) {
                stopRemoteAnalysisQuietly()
                throw t
            }
        } catch (t: Throwable) {
            detach(relay)
            if (t is CameraPluginException && t.code == CameraErrorCodes.TIMEOUT) stopRemoteAnalysisQuietly()
            throw t
        }
        val run = CameraAnalysisRun(transport, checked, listener) { index, seq -> releaseFrame(index, seq) }
        val attached = synchronized(lock) {
            (!released.get() && frameRelay === relay).also { if (it) analysis = run }
        }
        if (!attached) {
            run.stop()
            relay.clear()
            throw closed("startAnalysis")
        }
        relay.attach(run)
        return values + (CameraCapabilityKeys.SHARED_MEMORY to run.sharedMemory)
    }

    /** Stops the analysis run here first, then in the plugin. zh-CN: 先在宿主停止分析, 再在插件中停止. */
    suspend fun stopAnalysis(): Map<String, Any?> {
        stopAnalysisLocally()
        return state("stopAnalysis") { it.stopAnalysis() }
    }

    /**
     * The waiting frame for the script, or null when none waits, the script still holds the previous one, or no analysis
     * runs. The caller closes the frame when it is done with it.
     * zh-CN: 交给脚本的等待帧; 没有等待帧, 脚本仍持有上一帧或没有在分析时为 null. 调用方用完后关闭该帧.
     */
    fun takeFrame(): CameraFrame? {
        if (isClosed) return null
        return synchronized(lock) { analysis }?.take()
    }

    // ------------------------------------------------------------------ capture

    /**
     * Takes a picture (roadmap D13, D45, appendix A.5): writes it to `path` when given and decodes it upright when
     * [decode] is true. Waits [CameraLimits.CAPTURE_TIMEOUT_MILLIS] for the picture.
     * zh-CN: 拍一张照片 (路线图 D13, D45, 附录 A.5): 给出 `path` 时写入该文件, [decode] 为 true 时解码旋正. 等待照片 [CameraLimits.CAPTURE_TIMEOUT_MILLIS].
     */
    suspend fun capture(request: CameraCaptureRequest, decode: Boolean = true): CameraCapture {
        requireFeature(CameraContract.FEATURE_CAPTURE)
        val checked = request.validated()
        if (checked.facing != null || checked.cameraId != null) throw CameraRequestChecks.invalid("a session capture uses the camera of the session; facing and id apply to the viewfinder")
        if (checked.flashMode != null) requireFeature(CameraContract.FEATURE_FLASH)
        val waiter = CameraCaptureWaiter()
        val relay = CameraCaptureCallbackRelay(waiter)
        synchronized(lock) {
            if (released.get()) throw closed("capture")
            captures += waiter
        }
        var received: CameraCaptureWaiter.Received? = null
        try {
            call("capture") { it.capture(checked.toBundle(contractVersion, viewfinder = false), relay) }
            val picture = waiter.await(CameraLimits.CAPTURE_TIMEOUT_MILLIS, "capture").also { received = it }
            return withContext(Dispatchers.IO) { CameraCaptureReceiver.receive(picture.jpeg, picture.meta, checked.path, decode) }
        } catch (t: Throwable) {
            waiter.abandon()
            // Cancelled before the receiver ran: close the picture here (closing twice is harmless).
            // zh-CN: 接收方运行之前被取消: 在这里关闭照片 (重复关闭无害).
            received?.jpeg?.let { runCatching { it.close() } }
            throw t
        } finally {
            relay.clear()
            synchronized(lock) { captures -= waiter }
        }
    }

    // ------------------------------------------------------------------ controls

    suspend fun setTorch(enabled: Boolean): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_TORCH)
        return state("setTorch") { it.setTorch(enabled) }
    }

    suspend fun setFlashMode(mode: String): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_FLASH)
        CameraRequestChecks.flashMode(mode)
        return state("setFlashMode") { it.setFlashMode(mode) }
    }

    /** Exactly one of [ratio] (clamped by the plugin) or [linear] (0 - 1). zh-CN: [ratio] (由插件钳制) 与 [linear] (0 - 1) 二选一. */
    suspend fun setZoom(ratio: Float? = null, linear: Float? = null): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_ZOOM)
        if ((ratio == null) == (linear == null)) throw CameraRequestChecks.invalid("setZoom takes exactly one of zoomRatio or zoomLinear")
        if (ratio != null && !(ratio > 0f && ratio.isFinite())) throw CameraRequestChecks.invalid("zoomRatio $ratio is not a positive number")
        if (linear != null && linear !in 0f..1f) throw CameraRequestChecks.invalid("zoomLinear $linear is outside 0 - 1")
        val request = CameraBundles.request(contractVersion) {
            ratio?.let { putFloat(CameraOptionKeys.ZOOM_RATIO, it) }
            linear?.let { putFloat(CameraOptionKeys.ZOOM_LINEAR, it) }
        }
        return CameraBundles.plain(call("setZoom") { it.setZoom(request) })
    }

    suspend fun setExposure(index: Int): Map<String, Any?> {
        requireFeature(CameraContract.FEATURE_EXPOSURE)
        return CameraBundles.plain(call("setExposure") { it.setExposure(index) })
    }

    /** Whether focus locked within [CameraLimits.FOCUS_TIMEOUT_MILLIS]. zh-CN: 对焦是否在 [CameraLimits.FOCUS_TIMEOUT_MILLIS] 内锁定. */
    suspend fun focusAt(request: CameraFocusRequest): Boolean {
        requireFeature(CameraContract.FEATURE_FOCUS)
        val checked = request.validated()
        val answer = call("focusAt") { it.focusAt(checked.toBundle(contractVersion)) }
        return answer.getBoolean(CameraResultKeys.FOCUSED, false)
    }

    suspend fun getState(): Map<String, Any?> = state("getState") { it.getState() }

    // ------------------------------------------------------------------ close

    /** The script closes the session (reason `script`); idempotent. zh-CN: 脚本关闭会话 (原因 `script`); 幂等. */
    override fun close() = closeWith(CameraContract.CLOSE_REASON_SCRIPT)

    /** The host closes the session (reason `host`: plugin disabled, host shutting down). zh-CN: 宿主关闭会话 (原因 `host`: 插件被停用, 宿主退出). */
    fun closeByHost() = closeWith(CameraContract.CLOSE_REASON_HOST)

    /**
     * The opener failed after the session opened (the script stopped meanwhile): the plugin session is closed and the
     * binding released; the listener was discarded already.
     * zh-CN: 会话打开之后打开方失败 (其间脚本已停止): 关闭插件会话并释放绑定; 监听器已被丢弃.
     */
    internal fun abandon() {
        callback.clear()
        if (!died.get()) CameraCalls.quietly(CameraLimits.CALL_TIMEOUT_MILLIS) { session.close() }
        releaseLocally()
    }

    private fun closeWith(reason: String) {
        if (events.isClosed) {
            releaseLocally()
            return
        }
        // The local close is authoritative: the `onClosed(script)` the plugin answers is not needed.
        // zh-CN: 以本地关闭为准: 不需要插件应答的 `onClosed(script)`.
        callback.clear()
        if (!died.get() && !released.get()) CameraCalls.quietly(CameraLimits.CALL_TIMEOUT_MILLIS) { session.close() }
        events.close(CameraClose(reason, holderLabel))
    }

    private fun onDied() {
        died.set(true)
        callback.clear()
        events.close(CameraClose(CameraContract.CLOSE_REASON_ERROR, holderLabel, CameraErrorMapper.normalize(CameraErrorCodes.SESSION_CLOSED, "camera plugin process died")))
    }

    /** The clean-up of the first close (the hook of [CameraSessionEvents]). zh-CN: 首次关闭的清理 ([CameraSessionEvents] 的钩子). */
    private fun releaseLocally() {
        if (!released.compareAndSet(false, true)) return
        callback.clear()
        val run: CameraAnalysisRun?
        val relay: CameraFrameCallbackRelay?
        val pending: List<CameraCaptureWaiter>
        synchronized(lock) {
            run = analysis
            relay = frameRelay
            pending = captures.toList()
            analysis = null
            frameRelay = null
            captures.clear()
        }
        relay?.clear()
        run?.stop()
        pending.forEach { it.fail(CameraErrorMapper.normalize(CameraErrorCodes.SESSION_CLOSED, "the camera session closed")) }
        runCatching { session.asBinder().unlinkToDeath(deathRecipient, 0) }
        runCatching { leased.bindingLease.close() }
    }

    // ------------------------------------------------------------------ plumbing

    private fun stopAnalysisLocally() {
        val run: CameraAnalysisRun?
        val relay: CameraFrameCallbackRelay?
        synchronized(lock) {
            run = analysis
            relay = frameRelay
            analysis = null
            frameRelay = null
        }
        relay?.clear()
        run?.stop()
    }

    private fun detach(relay: CameraFrameCallbackRelay) {
        relay.clear()
        synchronized(lock) { if (frameRelay === relay) frameRelay = null }
    }

    private fun stopRemoteAnalysisQuietly() {
        if (died.get() || released.get()) return
        CameraCalls.quietly(CameraLimits.CALL_TIMEOUT_MILLIS) { session.stopAnalysis() }
    }

    private fun releaseFrame(bufferIndex: Int, seq: Long) {
        if (released.get() || died.get()) return
        runCatching { session.releaseFrame(bufferIndex, seq) }
    }

    private fun requireFeature(feature: String) {
        if (feature !in features) {
            throw CameraErrorMapper.failure(
                CameraErrorCodes.UNSUPPORTED,
                "the camera plugin does not offer \"$feature\" (it offers: ${features.sorted().joinToString().ifEmpty { "nothing" }})",
            )
        }
    }

    private fun closed(label: String) = CameraErrorMapper.failure(CameraErrorCodes.SESSION_CLOSED, "$label: the camera session is closed")

    private suspend fun state(label: String, block: (ICameraSession) -> Bundle?): Map<String, Any?> =
        CameraBundles.plain(call(label, block = block))

    private suspend fun call(label: String, abandon: (Bundle?) -> Unit = {}, block: (ICameraSession) -> Bundle?): Bundle {
        if (isClosed) throw closed(label)
        val answer = CameraCalls.bounded(label, CameraLimits.CALL_TIMEOUT_MILLIS, abandon) { block(session) }
        return CameraBundles.answer(answer, label)
    }
}
