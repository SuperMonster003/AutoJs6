package org.autojs.autojs.core.image.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.Image
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Supplier

/**
 * One screen capture session of the process (docs/screen-capture/ROADMAP.md T1): a MediaProjection with its single VirtualDisplay and
 * ImageReader, kept by a [ScreenCapturer] that still does the orientation healing (250 ms early healing, 1200 ms budget), the pixel
 * format fallback and the recording surface switch, plus a HandlerThread of its own (`ScreenCaptureSession-<id>`) that runs the
 * projection callback and the ImageReader / display callbacks, so that no script's servant looper is involved, and the consent request
 * whose use of the screen capture foreground service ends with the session. Participants hold a [ScreenCaptureLease] from
 * [ScreenCaptureSessions]; [ScreenCaptureLeaseTable] releases the session with the last lease (D3) and marks it ended when the system
 * stops the projection (the notification's stop button, another projection, a second virtual display).
 *
 * zh-CN: 进程内的一个屏幕捕获会话 (docs/screen-capture/ROADMAP.md T1): 一个 MediaProjection 及其唯一的 VirtualDisplay 与 ImageReader, 由
 * [ScreenCapturer] 持有并继续负责方向自愈 (250 ms 早期自愈, 1200 ms 预算), 像素格式回退与录屏 Surface 切换; 另有会话自己的 HandlerThread
 * (`ScreenCaptureSession-<id>`) 运行投影回调与 ImageReader / 显示回调, 不再使用任何脚本的 servant Looper; 以及授权请求, 它对截屏前台服务的使用随会话结束.
 * 参与者从 [ScreenCaptureSessions] 取得 [ScreenCaptureLease]; [ScreenCaptureLeaseTable] 随最后一个租约释放会话 (D3), 系统停止投影时
 * (通知栏停止按钮, 另一个投影, 第二个虚拟显示) 把会话标记为已结束.
 */
class ScreenCaptureSession internal constructor(
    /** Sequence number of the session in the process, also in the name of its thread. zh-CN: 会话在进程内的序号, 也出现在其线程名中. */
    val id: Int,
    /** What the session was created with (T3). zh-CN: 会话建立时使用的参数 (T3). */
    val spec: ScreenCaptureCompatibility.Spec,
    /** False for an asynchronous session (exclusive, D4) or one created while sharing was off (T9). zh-CN: 异步会话 (独占, D4) 或共享关闭时建立的会话为 false (T9). */
    val isShareable: Boolean,
    private val engine: Engine,
) {

    /**
     * The platform part of a session; [Platform] on a device, a fake in the JVM tests.
     * zh-CN: 会话的平台部分; 设备上为 [Platform], JVM 测试中为替身.
     */
    interface Engine {
        /** The capturer of the session; null in the JVM tests. zh-CN: 会话的采集器; JVM 测试中为 null. */
        val capturer: ScreenCapturer?

        /** Uptime before which frames may still show the fading consent dialog. zh-CN: 在此时刻之前的帧可能仍带着渐隐中的授权框. */
        val readyUptimeMillis: Long

        /** Whether the system stopped the projection. zh-CN: 系统是否已停止投影. */
        val isStopped: Boolean

        /**
         * Whether the capturer stopped the projection itself because its display got no content any more (P5.0, appendix B Q13);
         * [isStopped] is then true as well.
         * zh-CN: 采集器是否因其显示不再获得内容而自行停止了投影 (P5.0, 附录 B Q13); 此时 [isStopped] 同样为 true.
         */
        val isStoppedForNoFrames: Boolean
            get() = false

        /**
         * The lock under which frames are captured and read; the capturer takes it before closing its buffers (a stop of the projection
         * must not free a frame that is being copied).
         * zh-CN: 截取与读取帧时持有的锁; 采集器关闭其缓冲区之前获取它 (投影停止时不得释放正在被复制的帧).
         */
        val frameLock: Any

        /** Runs [listener] once the system stops the projection (at once if it already did). zh-CN: 系统停止投影后执行 [listener] (已停止时立即执行). */
        fun setOnStoppedListener(listener: Runnable)

        /** Releases the capturer, the consent request and the thread; idempotent. zh-CN: 释放采集器, 授权请求与线程; 可重复调用. */
        fun release()
    }

    private val ended = AtomicBoolean(false)

    // Serializes the captures of all participants: the capturer keeps the latest frame and closes it when a newer one replaces it or
    // the cache is voided (P7), so a frame is read (copied into an ImageWrapper) before another participant captures (T4), and before
    // the capturer closes its buffers on release or stop.
    // zh-CN: 串行化全部参与者的截图: 采集器保留最新一帧, 在更新的帧替换它或缓存作废时关闭它 (P7), 因此一帧要在其他参与者截图之前读完 (复制进 ImageWrapper) (T4),
    // 也要在采集器因释放或停止而关闭缓冲区之前读完.
    private val captureLock: Any
        get() = engine.frameLock

    /** Released after its last lease, or stopped by the system. zh-CN: 最后一个租约关闭后已释放, 或已被系统停止. */
    val isEnded: Boolean
        get() = ended.get() || engine.isStopped

    /** See [Engine.isStoppedForNoFrames]. zh-CN: 见 [Engine.isStoppedForNoFrames]. */
    val isStoppedForNoFrames: Boolean
        get() = engine.isStoppedForNoFrames

    /**
     * Whether the "stop" of the screen capture notification ended the session (P5.5, appendix B Q15); set by the table before its
     * participants are told.
     * zh-CN: 会话是否被截图服务通知的 "停止" 结束 (P5.5, 附录 B Q15); 由表在告知参与者之前设置.
     */
    @Volatile
    var isStoppedByUser: Boolean = false
        internal set

    /** The projection stopped (the system, or the capturer for getting no frames), handled by the table or not yet. zh-CN: 投影已停止 (系统停止, 或采集器因不再出帧而停止), 表可能尚未处理. */
    internal val isProjectionStopped: Boolean
        get() = engine.isStopped

    /** The capturer, for the recording code and the exclusive asynchronous participant. zh-CN: 采集器, 供录屏代码与独占的异步参与者使用. */
    val capturer: ScreenCapturer?
        get() = engine.capturer

    /** The options of the capturer (what `images.getScreenCaptureOptions` answers). zh-CN: 采集器的参数 (即 `images.getScreenCaptureOptions` 的返回值). */
    val options: ScreenCapturer.Options?
        get() = engine.capturer?.options

    /** See [Engine.readyUptimeMillis]: only the first captures after the consent wait for it. zh-CN: 见 [Engine.readyUptimeMillis]: 只有授权后的最初几次截图会等待它. */
    val readyUptimeMillis: Long
        get() = engine.readyUptimeMillis

    /**
     * Takes the latest frame (see [ScreenCapturer.capture]: a queued frame, else one within a short grace, else the latest one of a
     * still screen) and hands it to [reader] while no other participant can capture; [reader] copies what it needs and must neither
     * close nor keep the image (the capturer keeps it as the latest frame until a newer one replaces it). A null result of [reader]
     * refuses the frame: the capturer voids it, and the next capture waits for a new one. Null when the session has ended or no frame
     * came within the capturer's budget.
     * zh-CN: 取最新一帧 (见 [ScreenCapturer.capture]: 已排队的帧, 否则短宽限内到来的帧, 再否则静止画面的最新一帧), 在其他参与者无法截图期间交给 [reader];
     * [reader] 复制所需内容, 不得关闭也不得保留该图像 (采集器把它作为最新一帧保留, 直到被更新的帧替换). [reader] 返回 null 表示拒绝该帧: 采集器将其作废,
     * 下一次截图等待新帧. 会话已结束或在采集器的预算内没有帧时返回 null.
     */
    fun <T> capture(reader: FrameReader<T>): T? {
        // Segment timing (P6.1, off by default): the marks only read the clock, the lock covers what it covered before.
        // zh-CN: 分段计时 (P6.1, 默认关闭): 计时点只读时钟, 锁的范围与之前相同.
        val lockSince = ScreenCaptureTiming.mark()
        return synchronized(captureLock) {
            ScreenCaptureTiming.addLock(lockSince, timing)
            if (isEnded) return null
            val capturer = engine.capturer ?: return null
            // While a recording feeds the encoder the ImageReader gets no frame; participants read [recordingFrame] instead (T7). The
            // capturer switches its surface under this lock, so the state cannot change before capture() below.
            // zh-CN: 录屏向编码器供图期间 ImageReader 没有新帧; 参与者改读 [recordingFrame] (T7). 采集器在本锁内切换 Surface, 因此下面的 capture() 之前状态不会改变.
            if (capturer.isRecording) return null
            val image = capturer.capture() ?: return null
            val readSince = ScreenCaptureTiming.mark()
            var result: T? = null
            try {
                result = reader.read(image)
            } finally {
                ScreenCaptureTiming.addRead(readSince)
                capturer.afterFrameRead(result != null)
            }
            result
        }
    }

    /**
     * The segment timing log of this session (P6.1); empty unless [ScreenCaptureTiming.isEnabled] was switched on.
     * zh-CN: 本会话的分段计时日志 (P6.1); 除非打开了 [ScreenCaptureTiming.isEnabled], 否则为空.
     */
    val timing = ScreenCaptureTiming()

    private val recordingLock = Any()

    @Volatile
    private var recording: RecordingSlot? = null

    /** Whether a recording holds the slot of this session (T7). zh-CN: 是否有录制占用本会话的录制槽位 (T7). */
    val isRecording: Boolean
        get() = recording != null

    /** Who records, for the busy message; null when nobody does. zh-CN: 录制者, 用于占用提示; 无人录制时为 null. */
    val recordingOwner: String?
        get() = recording?.ownerName

    /**
     * Takes the one recording slot of the session (D4 / T7): only one recorder at a time feeds the encoder from the single surface of the
     * VirtualDisplay. Throws [ScreenCaptureRecordingBusyException] when another recorder holds it (no queue) and IllegalStateException
     * after the session ended. The recorder closes the slot when its recording ends, after the capture surface is restored.
     * zh-CN: 取得会话唯一的录制槽位 (D4 / T7): VirtualDisplay 只有一个 Surface, 同一时刻只有一个录制者向编码器供图. 已被其他录制者占用时抛出
     * [ScreenCaptureRecordingBusyException] (不排队), 会话结束后抛出 IllegalStateException. 录制结束且截图 Surface 恢复后由录制者关闭槽位.
     */
    fun beginRecording(ownerName: String): RecordingSlot = synchronized(recordingLock) {
        check(!isEnded) { "Screen capture has stopped." }
        recording?.let { throw ScreenCaptureRecordingBusyException(it.ownerName) }
        RecordingSlot(ownerName).also { recording = it }
    }

    /**
     * The current frame of the recording that holds the slot, for every participant (the recorder's own `capture()` included), or null
     * when nothing records or the recording has not given its frame source yet. The frame is rendered on the recording's own thread:
     * never call this under the frame lock of the session (the recording switches surfaces under that lock).
     * zh-CN: 占用槽位的录制的当前画面, 供每个参与者使用 (包括录制者自己的 `capture()`); 无人录制或录制尚未提供画面来源时为 null. 画面在录制自己的线程上渲染:
     * 不要在会话帧锁内调用 (录制在该锁内切换 Surface).
     */
    fun recordingFrame(): Bitmap? {
        val slot = recording ?: return null
        val frames = slot.frames ?: return null
        return try {
            frames.get()
        } catch (t: Throwable) {
            // A recording that ended meanwhile gave its surface back: capture from the ImageReader again.
            // zh-CN: 期间已结束的录制已交还 Surface: 重新从 ImageReader 截图.
            if (recording !== slot) null else throw t
        }
    }

    /**
     * The recording slot of a session, held by one recorder until its recording ends.
     * zh-CN: 会话的录制槽位, 由一个录制者持有直到其录制结束.
     */
    inner class RecordingSlot internal constructor(
        /** The recorder, for the busy message of others (for example `runtime@1234`). zh-CN: 录制者, 用于他人的占用提示 (例如 `runtime@1234`). */
        val ownerName: String,
    ) : Closeable {

        /** The current frame of the recording, set once it records. zh-CN: 录制的当前画面, 开始录制后设置. */
        @Volatile
        var frames: Supplier<Bitmap>? = null

        /** Frees the slot; idempotent. zh-CN: 释放槽位; 可重复调用. */
        override fun close() {
            synchronized(recordingLock) {
                if (recording === this) recording = null
            }
            frames = null
        }
    }

    /**
     * Reads one frame under the capture lock of the session, without closing or keeping it; null refuses the frame (see [capture]).
     * zh-CN: 在会话的截图锁内读取一帧, 不关闭也不保留它; 返回 null 表示拒绝该帧 (见 [capture]).
     */
    fun interface FrameReader<T> {
        fun read(image: Image): T
    }

    internal fun setOnStoppedListener(listener: Runnable) = engine.setOnStoppedListener(listener)

    /** Marks the session ended; true the first time. zh-CN: 把会话标记为已结束; 第一次调用时返回 true. */
    internal fun markEnded(): Boolean = ended.compareAndSet(false, true)

    internal fun release() {
        markEnded()
        engine.release()
    }

    override fun toString() = "session $id ($spec${if (isShareable) "" else ", not shared"})"

    /**
     * The engine on a device: the session thread, the capturer on it and the consent request (its foreground service use). Created on
     * the consent result, after the foreground service has started (the order of ScreenCaptureRequester is unchanged).
     * zh-CN: 设备上的引擎: 会话线程, 运行于其上的采集器, 以及授权请求 (其前台服务使用). 在授权结果到达且前台服务已启动后创建 (不改 ScreenCaptureRequester 的时序).
     */
    internal class Platform(
        context: Context,
        consent: Intent,
        options: ScreenCapturer.Options,
        private val requester: ScreenCaptureRequester,
        id: Int,
        readyDelayMillis: Int,
    ) : Engine {

        private val thread = HandlerThread("$THREAD_PREFIX$id").apply { start() }
        private val stopped = AtomicBoolean(false)
        private val released = AtomicBoolean(false)

        @Volatile
        private var onStopped: Runnable? = null

        override val frameLock = Any()

        override val capturer: ScreenCapturer = try {
            ScreenCapturer(context, consent, options, Handler(thread.looper), thread.looper, frameLock)
        } catch (t: Throwable) {
            thread.quitSafely()
            throw t
        }

        override val readyUptimeMillis: Long = SystemClock.uptimeMillis() + readyDelayMillis

        init {
            capturer.setOnMediaProjectionStopListener {
                stopped.set(true)
                onStopped?.run()
            }
            if (capturer.isReleased) stopped.set(true)
        }

        override val isStopped: Boolean
            get() = stopped.get() || capturer.isReleased

        override val isStoppedForNoFrames: Boolean
            get() = capturer.isStoppedForNoFrames

        override fun setOnStoppedListener(listener: Runnable) {
            onStopped = listener
            if (isStopped) listener.run()
        }

        override fun release() {
            if (!released.compareAndSet(false, true)) return
            runCatching { capturer.release() }
            runCatching { requester.unbindService() }
            thread.quitSafely()
        }
    }

    companion object {
        /** Name prefix of the session threads (the memory gate looks for leftovers by it). zh-CN: 会话线程的名称前缀 (内存门禁据此查残留). */
        const val THREAD_PREFIX = "ScreenCaptureSession-"
    }
}

/**
 * A second recorder asked for the recording slot of a shared screen capture session (D4 / T7); the message is the same for the
 * `video.record` of Rhino, of Node / Bun (3-Slate Studio) and for the `screen.record` of Node, in the app language
 * ([ScreenCaptureMessages.recordingBusy]).
 * zh-CN: 第二个录制者申请共享屏幕捕获会话的录制槽位 (D4 / T7); Rhino 与 Node / Bun (3-Slate Studio) 的 `video.record` 以及 Node 的 `screen.record`
 * 使用同一条消息, 语言为应用语言 ([ScreenCaptureMessages.recordingBusy]).
 */
class ScreenCaptureRecordingBusyException(
    /** Who records already. zh-CN: 已在录制的一方. */
    val ownerName: String,
) : IllegalStateException(ScreenCaptureMessages.recordingBusy(ownerName))
