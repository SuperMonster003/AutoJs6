package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility
import org.autojs.autojs.core.image.capture.ScreenCaptureFrames
import org.autojs.autojs.core.image.capture.ScreenCaptureLease
import org.autojs.autojs.core.image.capture.ScreenCaptureLeaseTable
import org.autojs.autojs.core.image.capture.ScreenCaptureMessages
import org.autojs.autojs.core.image.capture.ScreenCaptureSessions
import org.autojs.autojs.core.image.capture.ScreenCaptureTiming
import org.autojs.autojs.core.image.capture.ScreenCapturer
import org.autojs.autojs.core.record.RecordingStopListener
import org.autojs.autojs.core.record.ScreenRecorder
import org.autojs.autojs.core.record.ScreenRecordingOptions
import org.autojs.autojs.core.record.ScreenRecordingResult
import org.autojs.autojs.core.record.VideoEncoderCatalog
import org.autojs.autojs.runtime.api.ScreenMetrics
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException
import java.util.function.Supplier

/**
 * One execution's (or one web page's) share of the process screen capture session (docs/screen-capture/ROADMAP.md P3.1, T2 / T10):
 * `media_projection.requestScreenCapture` asks [ScreenCaptureSessions] for a [ScreenCaptureLease] like a Rhino script does, so a
 * compatible active session of another script, execution or page is joined without a consent dialog, a compatible consent in progress
 * is shared, and only an incompatible request (or sharing off) shows the dialog again (D1 / D2). `requireExistingPermission` joins a
 * compatible active session and otherwise refuses, never showing the dialog. The lease is closed by [stop] and [close] (the end of the
 * execution, after the bridge resource registry closed its handle); the last lease of the process releases the session (D3). When the
 * system stops the projection the lease turns invalid and [onStopped] gets the capturer id; the next request asks again (T5).
 * Recordings take the one recording slot of the shared session (D4 / T7): while any participant records, [capture] answers the recorded
 * frame.
 *
 * zh-CN: 一次执行 (或一个网页) 在进程屏幕捕获会话中的份额 (docs/screen-capture/ROADMAP.md P3.1, T2 / T10): `media_projection.requestScreenCapture` 与
 * Rhino 脚本一样向 [ScreenCaptureSessions] 申请 [ScreenCaptureLease], 因此其他脚本, 执行或网页的兼容活动会话直接加入, 不弹授权框; 兼容的进行中授权共用;
 * 只有不兼容的申请 (或共享关闭) 才再次弹框 (D1 / D2). `requireExistingPermission` 加入兼容的活动会话, 没有时拒绝, 从不弹框. 租约由 [stop] 与 [close]
 * 关闭 (执行结束时, 在桥接资源登记表关闭其句柄之后); 进程内最后一个租约释放会话 (D3). 系统停止投影时租约失效, [onStopped] 收到采集器 id; 下一次申请重新请求 (T5).
 * 录屏占用共享会话唯一的录制槽位 (D4 / T7): 任何参与者录制期间, [capture] 返回录制画面.
 */
internal class NodeScreenCaptureSession(
    private val context: Context,
    /** Who holds the lease, for the logs and the busy message of recordings (for example `nodejs:<execution id>`). zh-CN: 租约持有者, 用于日志与录制占用提示 (例如 `nodejs:<执行 id>`). */
    private val ownerName: String,
    /**
     * The name of the holder in the screen capture notification (docs/issues/ROADMAP.md P23, D23): a script name, an MCP client or a
     * plugin name; read when a lease is requested or joined.
     * zh-CN: 屏幕捕获通知中持有者的名称 (docs/issues/ROADMAP.md P23, D23): 脚本名, MCP 客户端名或插件名; 在申请或加入租约时读取.
     */
    private val displayName: () -> String = { ownerName },
    /**
     * Receives the localized notices of the session table for the console of the execution (docs/screen-capture/ROADMAP.md appendix B Q9
     * (a)): why a request of this execution gets a session of its own (D2 / T6) and that its session was replaced by a newer request.
     * Web pages leave them in logcat (the table writes them there in English).
     * zh-CN: 接收会话表的本地化提示, 用于执行的控制台 (docs/screen-capture/ROADMAP.md 附录 B Q9 (a)): 本执行的申请为何另建会话 (D2 / T6), 以及其会话被新的申请替换.
     * 网页只把它们留在 logcat (会话表以英文写入).
     */
    private val onNotice: (String) -> Unit = {},
    private val onStopped: (String) -> Unit,
) : AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var closed = false
    private var lease: ScreenCaptureLease? = null

    // The table keeps its callbacks weakly: this holds the answer of the pending request, then the callback of the lease it gave.
    // zh-CN: 会话表只弱引用回调: 这里持有进行中申请的应答对象, 之后是其所得租约的回调.
    private var answer: Answer? = null
    private var ticket: ScreenCaptureLeaseTable.Ticket? = null
    private var id: String? = null
    private var pending: ((Result<JSONObject>) -> Unit)? = null
    private var timeout: Runnable? = null
    private var recording: ScreenRecorder? = null

    fun request(options: JSONObject, timeoutMs: Long, callback: (Result<JSONObject>) -> Unit) {
        main.post {
            synchronized(lock) {
                if (closed) return@synchronized callback(Result.failure(CancellationException("Screen capture session is closed.")))
                lease?.let { held ->
                    if (held.isValid) return@synchronized callback(Result.success(info(held)))
                    val previousId = id
                    stop()
                    previousId?.let(onStopped)
                }
                val orientation = when (options.optString("orientation", "auto")) {
                    "portrait" -> ScreenCapturer.ORIENTATION_PORTRAIT
                    "landscape" -> ScreenCapturer.ORIENTATION_LANDSCAPE
                    else -> ScreenCapturer.ORIENTATION_AUTO
                }
                val width = options.optInt("width", 0)
                val height = options.optInt("height", 0)
                if (width < 0 || height < 0 || width > 8192 || height > 8192 || ((width == 0) != (height == 0))) {
                    return@synchronized callback(Result.failure(IllegalArgumentException("Capture dimensions must both be omitted or in 1..8192.")))
                }
                val spec = ScreenCaptureSessions.spec(if (width > 0) ScreenCapturer.ORIENTATION_NONE else orientation, width, height, false)
                if (options.optBoolean("requireExistingPermission", false)) {
                    // No dialog: join a compatible active session of the process, or refuse as before (T10); a request of this
                    // execution in progress keeps its own answer.
                    // zh-CN: 不弹框: 加入进程内兼容的活动会话, 没有时照旧拒绝 (T10); 本执行进行中的申请保留它自己的应答.
                    val joining = Answer()
                    val joined = (if (pending == null) ScreenCaptureSessions.join(spec, ownerName, joining, displayName()) else null)
                        ?: return@synchronized callback(Result.failure(SecurityException("Screen capture permission has not been granted for this execution.")))
                    install(joined, joining)
                    return@synchronized callback(Result.success(info(joined)))
                }
                if (pending != null) return@synchronized callback(Result.failure(IllegalStateException("A screen capture permission request is already pending.")))
                pending = callback
                val asking = Answer()
                answer = asking
                val deadline = Runnable {
                    synchronized(lock) {
                        if (answer === asking && pending != null) {
                            finish(Result.failure(TimeoutException("Screen capture consent timed out.")))
                            withdraw()
                        }
                    }
                }
                timeout = deadline
                main.postDelayed(deadline, timeoutMs.coerceAtLeast(1))
                val issued = try {
                    ScreenCaptureSessions.acquire(spec, ownerName, context, asking, displayName())
                } catch (error: Exception) {
                    if (answer === asking && pending != null) {
                        finish(Result.failure(error))
                        answer = null
                    }
                    return@synchronized
                }
                // A compatible active session answered inside acquire(): keep the ticket only while the request still waits.
                // zh-CN: 兼容的活动会话已在 acquire() 内应答: 只在申请仍在等待时保留票据.
                if (answer === asking && pending != null) ticket = issued
            }
        }
    }

    /**
     * The answers of the session table to one request of this execution, then the notices of the lease it gave.
     * zh-CN: 会话表对本执行一次申请的应答, 之后是其所得租约的通知.
     */
    private inner class Answer : ScreenCaptureLeaseTable.Callback {
        override fun onGranted(lease: ScreenCaptureLease) {
            val accepted = synchronized(lock) {
                if (closed || answer !== this || pending == null) {
                    false
                } else {
                    install(lease, this)
                    finish(Result.success(info(lease)))
                    true
                }
            }
            if (!accepted) lease.close()
        }

        override fun onDenied() = fail(SecurityException("Screen capture permission was denied."))

        override fun onFailed(error: Throwable) = fail(error)

        private fun fail(error: Throwable) = synchronized(lock) {
            if (answer === this && pending != null) {
                finish(Result.failure(error))
                answer = null
                ticket = null
            }
        }

        override fun onNotice(notice: ScreenCaptureCompatibility.Notice) = this@NodeScreenCaptureSession.onNotice(ScreenCaptureMessages.separateSession(notice))

        override fun onSessionStopped(lease: ScreenCaptureLease, replaced: Boolean) {
            // Called on the session thread, while a capture of this execution may hold the lock for seconds: continue on the main thread.
            // zh-CN: 在会话线程上调用, 此时本执行的截图可能持有锁达数秒: 转到主线程继续.
            main.post {
                synchronized(lock) {
                    // The notice reaches the execution even when it has requested again meanwhile (its capture was refused at once,
                    // P5.2); only the state of this lease is cleared below.
                    // zh-CN: 即使执行在此期间已重新申请 (其截图随即被拒绝, P5.2), 提示也送达执行; 下面只清理本租约的状态.
                    if (!this@NodeScreenCaptureSession.closed) when {
                        replaced -> this@NodeScreenCaptureSession.onNotice(ScreenCaptureMessages.replaced())
                        lease.session.isStoppedByUser -> this@NodeScreenCaptureSession.onNotice(ScreenCaptureMessages.stoppedByUser())
                        lease.session.isStoppedForNoFrames -> this@NodeScreenCaptureSession.onNotice(ScreenCaptureMessages.noFrames())
                    }
                    if (this@NodeScreenCaptureSession.lease !== lease) return@synchronized
                    cancelRecording()
                    val stoppedId = id
                    this@NodeScreenCaptureSession.lease = null
                    id = null
                    answer = null
                    lease.close()
                    stoppedId?.let(onStopped)
                }
            }
        }
    }

    // Called off the UI thread. The frame is copied under the frame lock of the session before another participant captures.
    // zh-CN: 不在 UI 线程调用. 帧在会话帧锁内复制完毕, 之后其他参与者才能截图.
    fun capture(expectedId: String? = null): Bitmap = synchronized(lock) {
        val held = lease?.takeUnless { closed || !it.isValid || (expectedId != null && expectedId != id) }
            ?: throw SecurityException("Request screen capture permission before capturing an image.")
        captureFrom(held)
    }

    /**
     * The MediaProjection fallback of the accessibility screenshot (MCP Server / 3-Stove Agent, `accessibility.captureScreenImage`,
     * `readScreenText`, plugin tools; docs/screen-capture/ROADMAP.md P3.3, T10 / D4): with a lease of this execution it captures as
     * [capture]; without one it joins a compatible active session of the process (another script, execution or page) for this one
     * capture and leaves it at once, so no second consent dialog shows and the session keeps its own lifetime (D3). Without such a
     * session it fails as [capture] does.
     * zh-CN: 无障碍截图的 MediaProjection 回退 (MCP Server / 3-Stove Agent, `accessibility.captureScreenImage`, `readScreenText`, 插件工具;
     * docs/screen-capture/ROADMAP.md P3.3, T10 / D4): 本执行有租约时与 [capture] 相同; 没有时为这一次截图加入进程内兼容的活动会话 (其他脚本, 执行或网页) 并立即退出,
     * 因此不会弹出第二次授权框, 会话的生命周期也不变 (D3). 没有这样的会话时与 [capture] 一样失败.
     */
    fun captureForFallback(): Bitmap {
        synchronized(lock) {
            if (closed) throw SecurityException("Request screen capture permission before capturing an image.")
            lease?.takeIf { it.isValid }?.let { return captureFrom(it) }
        }
        // Held strongly for the duration of this capture (the table keeps callbacks weakly). zh-CN: 在本次截图期间强引用 (会话表只弱引用回调).
        val unanswered = object : ScreenCaptureLeaseTable.Callback {
            override fun onGranted(lease: ScreenCaptureLease) = lease.close()
            override fun onDenied() = Unit
            override fun onFailed(error: Throwable) = Unit
        }
        // An empty display name: a lease for one capture is not named in the notification (D23), which would change twice per capture.
        // zh-CN: 显示名称为空: 只用于一次截图的租约不在通知中列出 (D23), 否则每次截图通知都要变化两次.
        val temporary = ScreenCaptureSessions.join(ScreenCaptureSessions.spec(ScreenCapturer.ORIENTATION_AUTO, 0, 0, false), "$ownerName (fallback)", unanswered, "")
            ?: throw SecurityException("Request screen capture permission before capturing an image.")
        try {
            return synchronized(lock) {
                if (closed) throw SecurityException("Request screen capture permission before capturing an image.")
                captureFrom(temporary)
            }
        } finally {
            temporary.close()
        }
    }

    private fun captureFrom(held: ScreenCaptureLease): Bitmap {
        // Segment timing (docs/screen-capture/ROADMAP.md P6.1, off by default): one shot per capture, named after this session's owner.
        // zh-CN: 分段计时 (docs/screen-capture/ROADMAP.md P6.1, 默认关闭): 每次截图一条记录, 以本会话的持有者命名.
        if (!ScreenCaptureTiming.isEnabled()) return captureFromUntimed(held)
        val shot = ScreenCaptureTiming.begin(ownerName)
        try {
            return captureFromUntimed(held)
        } finally {
            ScreenCaptureTiming.end(shot)
        }
    }

    private fun captureFromUntimed(held: ScreenCaptureLease): Bitmap {
        val delay = held.session.readyUptimeMillis - SystemClock.uptimeMillis()
        if (delay > 0) {
            val sleepSince = ScreenCaptureTiming.mark()
            Thread.sleep(delay)
            ScreenCaptureTiming.addSleep(sleepSince)
        }
        recording?.let { return it.capture() }
        val pause = {
            val sleepSince = ScreenCaptureTiming.mark()
            try {
                Thread.sleep(ScreenCaptureFrames.RETRY_PAUSE_MS)
            } finally {
                ScreenCaptureTiming.addSleep(sleepSince)
            }
        }
        return captureFreshFrame(pause) {
            // The session stopped during this capture (the system, a newer session or no frames, P5.0 / P5.2): refused like a capture
            // without a lease, so that the execution requests again, instead of running out of attempts.
            // zh-CN: 本次截图期间会话已停止 (系统, 更新的会话或不再出帧, P5.0 / P5.2): 与没有租约的截图一样被拒绝, 以便执行重新申请, 而不是耗尽重试次数.
            if (!held.isValid) throw SecurityException("Request screen capture permission before capturing an image.")
            // A recording of another participant feeds the encoder: read its frame, outside the frame lock (T7).
            // zh-CN: 其他参与者的录制正在向编码器供图: 在帧锁之外读取其画面 (T7).
            held.session.recordingFrame()?.let { return@captureFreshFrame it }
            // The session hands a copy of the frame this capture owns, outside its locks (P8, T21); a refused frame (null) is voided
            // and its copy recycled by the session, so that the next attempt waits for a new one.
            // zh-CN: 会话在其锁之外交来本次截图所有的帧副本 (P8, T21); 被拒绝的帧 (null) 会作废, 副本由会话回收, 下一次尝试等待新帧.
            held.capture { frame ->
                if (isTransparentProjectionBuffer(frame)) {
                    // Some display producers deliver a cleared RGBA buffer immediately after resize.
                    // Black (opaque) content and partially transparent content remain valid frames.
                    android.util.Log.d("NodeScreenCapture", "Waiting for a composed frame after a transparent projection buffer.")
                    null
                } else frame
            }
        }
    }

    fun stop(expectedId: String? = null) = synchronized(lock) {
        if (expectedId != null && expectedId != id) return@synchronized
        cancelRecording()
        pending?.let { finish(Result.failure(CancellationException("Screen capture was stopped."))) }
        withdraw()
        val held = lease
        lease = null
        id = null
        answer = null
        held?.close()
    }

    /**
     * The lease behind capturer [id], for the weak check of the bridge resource registry after the execution (AGENTS.md).
     * zh-CN: 采集器 [id] 背后的租约, 供桥接资源登记表在执行结束后做弱引用复查 (AGENTS.md).
     */
    fun leaseOf(id: String): Any? = synchronized(lock) { lease?.takeIf { this.id == id } }

    fun startRecording(output: File, options: JSONObject): JSONObject = synchronized(lock) {
        val held = lease?.takeUnless { closed || !it.isValid }
            ?: throw SecurityException("Request Android screen capture consent before recording.")
        val capture = held.session.capturer?.takeUnless { it.isReleased }
            ?: throw SecurityException("Request Android screen capture consent before recording.")
        check(recording == null) { "Screen recording is already active." }
        val size = info(held)
        val recordingOptions = NodeRecordingJson.screenOptions(options, size.getInt("width"), size.getInt("height"), VideoEncoderCatalog)
        // The one recording slot of the shared session (T7): a recording of another participant gives ScreenCaptureRecordingBusyException.
        // zh-CN: 共享会话唯一的录制槽位 (T7): 其他参与者正在录制时抛出 ScreenCaptureRecordingBusyException.
        val slot = held.session.beginRecording(ownerName)
        try {
            lateinit var next: ScreenRecorder
            next = ScreenRecorder(context, capture, output, recordingOptions, NodeAudioRecordingService.Lease, onNotificationStop = {
                // The service stop action must not wait for a session lock on the Android main thread.
                Thread({ synchronized(lock) { if (recording === next) cancelRecording() } }, "ScreenRecording-notification-stop").start()
            }, onStop = RecordingStopListener { _, _, _ -> slot.close() })
            NodeRecordingJson.screenStatus(next.start()).also {
                recording = next
                slot.frames = Supplier { next.capture() }
            }
        } catch (error: Throwable) {
            slot.close()
            throw error
        }
    }

    /**
     * The capturer of `video.record` / `audio.record` (3-Slate Studio roadmap P1.6), null without an active capture session.
     * zh-CN: `video.record` / `audio.record` 使用的截图器 (3-Slate Studio 路线图 P1.6), 没有活动的截图会话时为 null.
     */
    fun activeCapturer(): ScreenCapturer? = synchronized(lock) { activeCapturerLocked() }

    private fun activeCapturerLocked(): ScreenCapturer? =
        lease?.takeUnless { closed || !it.isValid }?.session?.capturer?.takeUnless { it.isReleased }

    /**
     * Starts the screen recording of `video.record` (3-Slate Studio roadmap P1.6) in the one recording slot of `screen.record`,
     * so the two never feed the encoder of the same capture session at once and [capture] answers the recorded frame. Null
     * when the slot of this execution is taken; [ScreenCaptureRecordingBusyException][org.autojs.autojs.core.image.capture.ScreenCaptureRecordingBusyException]
     * when another participant of the shared session records (docs/screen-capture/ROADMAP.md T7); a SecurityException without a capture
     * session. [onStop] gets the recording id and the stop of the kernel; the slots are free before it runs. The notification's stop
     * button stops and saves, as in Rhino.
     * zh-CN: 在 `screen.record` 的唯一录制槽位中启动 `video.record` 的录屏 (3-Slate Studio 路线图 P1.6), 使二者不会同时向同一截图会话的编码器供图,
     * [capture] 返回录制中的画面. 本执行的槽位已占用时为 null; 共享会话的其他参与者正在录制时抛出 ScreenCaptureRecordingBusyException (docs/screen-capture/ROADMAP.md T7);
     * 没有截图会话时抛出 SecurityException. [onStop] 收到录制 id 与内核的停止信息; 它运行前槽位已释放. 通知栏的停止按钮停止并保存, 同 Rhino.
     */
    fun startStudioRecording(
        output: File,
        options: ScreenRecordingOptions,
        onStop: (String, String, ScreenRecordingResult?, Throwable?) -> Unit,
    ): ScreenRecorder? = synchronized(lock) {
        val held = lease?.takeUnless { closed || !it.isValid }
            ?: throw SecurityException("video.record needs a screen capture session: call images.requestScreenCapture first")
        val capture = held.session.capturer?.takeUnless { it.isReleased }
            ?: throw SecurityException("video.record needs a screen capture session: call images.requestScreenCapture first")
        if (recording != null) return@synchronized null
        val slot = held.session.beginRecording(ownerName)
        lateinit var next: ScreenRecorder
        try {
            next = ScreenRecorder(context, capture, output, options, NodeAudioRecordingService.Lease, onNotificationStop = null, onStop = RecordingStopListener { reason, result, error ->
                // The kernel calls this after releasing its own lock (and restoring the capture surface): taking the session lock here cannot deadlock.
                // zh-CN: 内核在释放自身锁 (并恢复截图 Surface) 之后调用这里: 在此获取会话锁不会死锁.
                slot.close()
                synchronized(lock) { if (recording === next) recording = null }
                onStop(next.id, reason, result, error)
            })
        } catch (error: Throwable) {
            slot.close()
            throw error
        }
        recording = next
        try {
            next.start()
        } catch (error: Throwable) {
            if (recording === next) recording = null
            slot.close()
            throw error
        }
        slot.frames = Supplier { next.capture() }
        next
    }

    fun stopRecording(expectedId: String? = null): JSONObject? = synchronized(lock) {
        val active = recording?.takeIf { expectedId == null || it.id == expectedId } ?: return@synchronized null
        try { NodeRecordingJson.screenResult(active.stop()) } finally { recording = null }
    }

    fun cancelRecording(expectedId: String? = null): Boolean = synchronized(lock) {
        val active = recording?.takeIf { expectedId == null || it.id == expectedId } ?: return@synchronized false
        recording = null
        // True for an active ID even when the recording already ended as failed, as before the kernel move.
        active.cancel()
        true
    }

    /**
     * `images.getScreenCaptureOptions` of Node / Bun: the frame size and orientation of the session, with the sharing state at the time of
     * the call (docs/screen-capture/ROADMAP.md T10): `shared` when another script, execution or page uses the session too, `participants`
     * the number of its participants. Null without a valid lease of this execution.
     * zh-CN: Node / Bun 的 `images.getScreenCaptureOptions`: 会话的帧尺寸与方向, 附带调用时刻的共享状态 (docs/screen-capture/ROADMAP.md T10):
     * 有其他脚本, 执行或网页也在使用该会话时 `shared` 为 true, `participants` 为会话的参与者数. 本执行没有有效租约时为 null.
     */
    fun captureOptions(): JSONObject? = synchronized(lock) {
        val held = lease?.takeUnless { closed || !it.isValid } ?: return@synchronized null
        val capture = activeCapturerLocked() ?: return@synchronized null
        val size = capture.captureDimensions
        JSONObject().put("width", size.x).put("height", size.y).put("orientation", when (capture.options.orientation()) {
            ScreenCapturer.ORIENTATION_PORTRAIT -> "portrait"; ScreenCapturer.ORIENTATION_LANDSCAPE -> "landscape"; else -> "auto"
        }).put("shared", held.isShared).put("participants", held.participants)
    }

    fun recordingStatus(): JSONObject = synchronized(lock) {
        recording?.let { NodeRecordingJson.screenStatus(it.status()) } ?: JSONObject().put("state", "idle")
    }

    override fun close() = synchronized(lock) {
        closed = true
        stop()
    }

    private fun install(held: ScreenCaptureLease, callback: Answer) {
        lease = held
        answer = callback
        ticket = null
        id = "screen-${UUID.randomUUID()}"
    }

    /**
     * Withdraws the request in progress and dismisses its consent dialog unless another requester waits for it.
     * zh-CN: 撤回进行中的申请, 没有其他申请者在等待时关闭其授权框.
     */
    private fun withdraw() {
        ticket?.cancel(true)
        ticket = null
        if (lease == null) answer = null
    }

    private fun finish(result: Result<JSONObject>) {
        timeout?.let(main::removeCallbacks)
        timeout = null
        val callback = pending
        pending = null
        callback?.invoke(result)
    }

    private fun info(held: ScreenCaptureLease): JSONObject {
        val options = held.session.options
        val explicit = options?.orientation() ?: ScreenCapturer.ORIENTATION_AUTO
        val orientation = if (explicit == ScreenCapturer.ORIENTATION_AUTO) context.resources.configuration.orientation else explicit
        return JSONObject().put("id", id).put("__autojs6ScreenCapturerHandle", id)
            .put("width", options?.width()?.takeIf { it > 0 } ?: ScreenMetrics.getOrientationAwareScreenWidth(orientation))
            .put("height", options?.height()?.takeIf { it > 0 } ?: ScreenMetrics.getOrientationAwareScreenHeight(orientation))
    }

    companion object {
        internal fun isTransparentProjectionBuffer(bitmap: Bitmap): Boolean {
            if (bitmap.getPixel(bitmap.width / 2, bitmap.height / 2) ushr 24 != 0) return false
            val row = IntArray(bitmap.width)
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
                if (row.any { it ushr 24 != 0 }) return false
            }
            return true
        }
        /**
         * Retries [capture] as Images.captureScreen does, within the budget of the session (P7.4, [ScreenCaptureFrames.retryCapture]):
         * a native capture waits at most 1.2 s and refreshes its display on timeout, so a capture that waited the whole budget is
         * retried once more, a quick null up to 8 attempts [pause] apart; a cached frame returns at once. Well within the 15 s
         * budget of the bridge.
         * zh-CN: 与 Images.captureScreen 一样重试 [capture], 并受会话预算约束 (P7.4, [ScreenCaptureFrames.retryCapture]): 一次原生截图最多等 1.2 s,
         * 超时即刷新显示, 因此等满预算的截图只再试一次, 很快返回 null 的最多试 8 次, 间隔为 [pause]; 缓存帧立即返回. 远在桥接的 15 s 预算之内.
         */
        internal fun <T : Any> captureFreshFrame(
            pause: () -> Unit = { Thread.sleep(ScreenCaptureFrames.RETRY_PAUSE_MS) },
            now: () -> Long = { SystemClock.uptimeMillis() },
            capture: () -> T?,
        ): T {
            var attempts = 0
            return ScreenCaptureFrames.retryCapture({ now() }, { pause(); true }, { attempts++; capture() })
                ?: throw IllegalStateException("No screen frame is available after $attempts bounded attempts.")
        }
    }
}
