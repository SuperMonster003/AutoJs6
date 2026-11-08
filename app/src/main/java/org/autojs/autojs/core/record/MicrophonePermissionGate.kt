package org.autojs.autojs.core.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import org.autojs.autojs.core.permission.PermissionRequestActivity
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

/**
 * The RECORD_AUDIO gate of the script recordings `audio.record` and `video.record` with sound (3-Slate Studio roadmap
 * appendix D Q123 (b), Q130 (a)), shared by Rhino and the Node / Bun bridge. [ensure] returns at once when the permission
 * is granted; otherwise it asks Android through [requester] and waits: the request UI must open within
 * [launchTimeoutMillis] (as the screen capture request, `ScreenCaptureRequester`), and the user's answer has no time
 * limit (also as the screen capture request) but ends with the caller's interrupt or [ensure]'s `cancelled`. A refused
 * request, a request that did not open (no foreground window, or Android blocks starts from the background) and a call
 * on the main thread throw [SecurityException] (scripts get `PERMISSION_DENIED`) whose message points to Android
 * settings. Requests are asked one at a time; a caller that waited for another one's request returns when that granted.
 * The recording kernel ([AudioRecorder]) still checks the permission itself and never asks.
 *
 * zh-CN: 脚本录制 `audio.record` 与带声音的 `video.record` 的 RECORD_AUDIO 权限门 (3-Slate Studio 路线图附录 D Q123 (b), Q130 (a)),
 * Rhino 与 Node / Bun 桥接共用. 已授予时 [ensure] 立即返回; 否则经 [requester] 向 Android 申请并等待: 请求界面须在
 * [launchTimeoutMillis] 内出现 (同截图授权 `ScreenCaptureRequester`), 用户作答不限时 (也同截图授权), 但调用方中断或 [ensure] 的
 * `cancelled` 会结束等待. 用户拒绝, 请求界面未出现 (没有前台窗口, 或 Android 禁止从后台启动界面) 以及在主线程调用时, 抛出
 * [SecurityException] (脚本得到 `PERMISSION_DENIED`), 消息指引到系统设置. 请求逐个进行; 等过他人请求的调用方在其授予后直接返回.
 * 录制内核 ([AudioRecorder]) 仍自行检查权限, 从不申请.
 */
internal class MicrophonePermissionGate(
    private val isGranted: () -> Boolean,
    private val isMainThread: () -> Boolean,
    private val requester: Requester,
    private val launchTimeoutMillis: Long = LAUNCH_TIMEOUT_MILLIS,
    private val pollMillis: Long = POLL_MILLIS,
) {

    /** Opens the Android permission request. zh-CN: 打开 Android 权限请求. */
    fun interface Requester {
        /**
         * Starts the request UI and returns its handle; throws when Android refuses to start it. [listener] may be
         * called on any thread, and [Listener.onEnded] at most once.
         *
         * zh-CN: 启动请求界面并返回其句柄; Android 拒绝启动时抛出. [listener] 可在任意线程调用, [Listener.onEnded] 至多一次.
         */
        fun launch(listener: Listener): Request
    }

    /** Progress of one request. zh-CN: 一次请求的进展. */
    interface Listener {
        /** The request UI opened. zh-CN: 请求界面已出现. */
        fun onShown()

        /** The request ended: answered, dismissed or closed. zh-CN: 请求已结束: 已作答, 被关闭或被销毁. */
        fun onEnded()
    }

    /** A started request. zh-CN: 已启动的请求. */
    fun interface Request {
        /** Withdraws the request and closes its UI; no listener call follows. zh-CN: 撤回请求并关闭其界面; 之后不再回调. */
        fun cancel()
    }

    private val serial = ReentrantLock()

    /**
     * Returns once RECORD_AUDIO is granted, asking for it when needed; throws [SecurityException] otherwise,
     * [InterruptedException] when the calling thread is interrupted and [CancellationException] when [cancelled] turns true.
     *
     * zh-CN: RECORD_AUDIO 已授予后返回, 需要时先申请; 否则抛出 [SecurityException]; 调用线程被中断时抛出 [InterruptedException],
     * [cancelled] 变为 true 时抛出 [CancellationException].
     */
    fun ensure(cancelled: () -> Boolean = { false }) {
        if (isGranted()) return
        if (isMainThread()) throw SecurityException(message(MAIN_THREAD_REASON))
        while (!serial.tryLock(pollMillis, TimeUnit.MILLISECONDS)) checkCancelled(cancelled)
        try {
            // Another caller's request may have granted it while this one waited. zh-CN: 等待期间他人的请求可能已授予.
            if (isGranted()) return
            ask(cancelled)
            if (!isGranted()) throw SecurityException(message(DENIED_REASON))
        } finally {
            serial.unlock()
        }
    }

    private fun ask(cancelled: () -> Boolean) {
        val shown = CountDownLatch(1)
        val ended = CountDownLatch(1)
        val request = try {
            requester.launch(object : Listener {
                override fun onShown() = shown.countDown()
                override fun onEnded() {
                    shown.countDown()
                    ended.countDown()
                }
            })
        } catch (error: RuntimeException) {
            throw SecurityException(message(noWindowReason(launchTimeoutMillis)), error)
        }
        var answered = false
        try {
            if (!await(shown, launchTimeoutMillis, cancelled)) throw SecurityException(message(noWindowReason(launchTimeoutMillis)))
            await(ended, null, cancelled)
            answered = true
        } finally {
            if (!answered) runCatching { request.cancel() }
        }
    }

    /** Waits for [latch] up to [timeoutMillis] (null: no limit); false on timeout. zh-CN: 等待 [latch] 至多 [timeoutMillis] (null 为不限); 超时返回 false. */
    private fun await(latch: CountDownLatch, timeoutMillis: Long?, cancelled: () -> Boolean): Boolean {
        val deadline = timeoutMillis?.let { System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it) }
        while (true) {
            val waitNanos = if (deadline == null) TimeUnit.MILLISECONDS.toNanos(pollMillis)
            else minOf(TimeUnit.MILLISECONDS.toNanos(pollMillis), deadline - System.nanoTime())
            if (waitNanos <= 0) return latch.count == 0L
            if (latch.await(waitNanos, TimeUnit.NANOSECONDS)) return true
            checkCancelled(cancelled)
        }
    }

    private fun checkCancelled(cancelled: () -> Boolean) {
        if (cancelled()) throw CancellationException(CANCELLED_MESSAGE)
    }

    companion object {
        /** As `ScreenCaptureRequester.ACTIVITY_CREATE_TIMEOUT`. zh-CN: 同 `ScreenCaptureRequester.ACTIVITY_CREATE_TIMEOUT`. */
        const val LAUNCH_TIMEOUT_MILLIS = 5000L
        const val POLL_MILLIS = 100L

        const val DENIED_REASON = "the permission request was denied"
        const val MAIN_THREAD_REASON = "the permission request cannot be awaited on the main thread"
        const val CANCELLED_MESSAGE = "The microphone permission request was cancelled because the recording call ended."

        /** The part of every refusal that tells what to do. zh-CN: 每条拒绝消息中说明怎么做的部分. */
        const val SETTINGS_HINT = "Grant AutoJs6 the microphone (RECORD_AUDIO) permission in Android settings, then record again."

        fun noWindowReason(timeoutMillis: Long) =
            "Android did not open the permission request within $timeoutMillis ms: AutoJs6 has no foreground window, or starts from the background are blocked"

        fun message(reason: String) = "AutoJs6 has no microphone permission ($reason). $SETTINGS_HINT"
    }
}

/**
 * The app-wide [MicrophonePermissionGate], asking through the transparent [PermissionRequestActivity].
 *
 * zh-CN: 全局的 [MicrophonePermissionGate], 经透明的 [PermissionRequestActivity] 申请.
 */
internal object MicrophonePermission {

    @Volatile private var gate: MicrophonePermissionGate? = null

    /** See [MicrophonePermissionGate.ensure]. zh-CN: 见 [MicrophonePermissionGate.ensure]. */
    fun ensure(context: Context, cancelled: () -> Boolean = { false }) = gateOf(context).ensure(cancelled)

    private fun gateOf(context: Context): MicrophonePermissionGate = gate ?: synchronized(this) {
        gate ?: context.applicationContext.let { app ->
            MicrophonePermissionGate(
                isGranted = { app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
                isMainThread = { Looper.myLooper() == Looper.getMainLooper() },
                requester = { listener ->
                    val withdraw = PermissionRequestActivity.request(app, arrayOf(Manifest.permission.RECORD_AUDIO), object : PermissionRequestActivity.Listener {
                        override fun onShown() = listener.onShown()
                        override fun onEnded() = listener.onEnded()
                    })
                    MicrophonePermissionGate.Request { withdraw.run() }
                },
            ).also { gate = it }
        }
    }
}
