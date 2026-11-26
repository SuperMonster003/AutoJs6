package org.autojs.autojs.core.image.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.pref.keys.RunningKeys
import org.autojs.autojs.runtime.api.ScreenMetrics

/**
 * The process-level registry of screen capture sessions (docs/screen-capture/ROADMAP.md T2, D1): every consumer of the process asks
 * here for a [ScreenCaptureLease] instead of creating a projection of its own, so that concurrent consumers share one consent and one
 * MediaProjection (Android keeps one projection at a time and stops the previous one when another starts). The rules are those of
 * [ScreenCaptureLeaseTable]; this object supplies the platform: the consent request ([ScreenCaptureRequester], unchanged), the
 * session engine ([ScreenCaptureSession.Platform]), the setting "screen capture session sharing" ([RunningKeys.SCREEN_CAPTURE_SHARING],
 * read for each request) and the logcat tag [TAG].
 *
 * zh-CN: 进程级屏幕捕获会话注册表 (docs/screen-capture/ROADMAP.md T2, D1): 进程内的每个消费者都在这里申请 [ScreenCaptureLease], 而不是自己建立投影,
 * 因此并发的消费者共用一次授权与一个 MediaProjection (Android 同时只保留一个投影, 新投影启动时停掉旧的). 规则见 [ScreenCaptureLeaseTable]; 本对象提供平台部分:
 * 授权请求 ([ScreenCaptureRequester], 不变), 会话引擎 ([ScreenCaptureSession.Platform]), 设置 "屏幕捕获会话共享" ([RunningKeys.SCREEN_CAPTURE_SHARING],
 * 每次申请时读取) 与 logcat 标签 [TAG].
 */
object ScreenCaptureSessions {

    const val TAG = "ScreenCaptureSessions"

    private const val SCOPE_ENTIRE_SCREEN = "entire_screen"
    private const val SCOPE_USER_CHOICE = "user_choice"

    private val table = ScreenCaptureLeaseTable(PlatformBackend)

    /**
     * The spec of a request with the capture scope setting read now (Android 14+ only, older systems offer no choice).
     * zh-CN: 一次申请的参数, 捕获范围设置在此时读取 (仅 Android 14 起, 更早的系统不提供选择).
     */
    @JvmStatic
    fun spec(orientation: Int, width: Int, height: Int, isAsync: Boolean) = ScreenCaptureCompatibility.Spec(
        orientation, width, height,
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> null
            RunningKeys.isScreenCaptureUserChoiceEnabled() -> SCOPE_USER_CHOICE
            else -> SCOPE_ENTIRE_SCREEN
        },
        isAsync,
    )

    /**
     * See [ScreenCaptureLeaseTable.acquire]. [context] shows the consent dialog (an Activity in front, or the application context);
     * [displayName] names the requester in the screen capture notification ([capturers], docs/issues/ROADMAP.md P23, D23).
     * zh-CN: 见 [ScreenCaptureLeaseTable.acquire]. [context] 用于显示授权框 (前台 Activity 或 application context); [displayName] 是屏幕捕获通知中申请者的名称
     * ([capturers], docs/issues/ROADMAP.md P23, D23).
     */
    @JvmStatic
    @JvmOverloads
    fun acquire(
        spec: ScreenCaptureCompatibility.Spec,
        ownerName: String,
        context: Context,
        callback: ScreenCaptureLeaseTable.Callback,
        displayName: String = ownerName,
    ): ScreenCaptureLeaseTable.Ticket = table.acquire(ScreenCaptureLeaseTable.Request(spec, ownerName, context, displayName), callback)

    /**
     * See [ScreenCaptureLeaseTable.join]: a lease of a compatible active session, or null; never shows the consent dialog.
     * zh-CN: 见 [ScreenCaptureLeaseTable.join]: 兼容的活动会话的租约, 没有时为 null; 从不显示授权框.
     */
    @JvmStatic
    @JvmOverloads
    fun join(
        spec: ScreenCaptureCompatibility.Spec,
        ownerName: String,
        callback: ScreenCaptureLeaseTable.Callback,
        displayName: String = ownerName,
    ): ScreenCaptureLease? = table.join(ScreenCaptureLeaseTable.Request(spec, ownerName, null, displayName), callback)

    /** See [ScreenCaptureLeaseTable.capturers] (D23). zh-CN: 见 [ScreenCaptureLeaseTable.capturers] (D23). */
    @JvmStatic
    fun capturers(): List<String> = table.capturers()

    /**
     * See [ScreenCaptureLeaseTable.stopAll]: the "stop" of the screen capture notification (P5.5, appendix B Q15); not on the main thread.
     * zh-CN: 见 [ScreenCaptureLeaseTable.stopAll]: 截图服务通知的 "停止" (P5.5, 附录 B Q15); 不要在主线程调用.
     */
    @JvmStatic
    fun stopAll(): Int = table.stopAll()

    /** Sessions not ended yet. zh-CN: 尚未结束的会话数. */
    @JvmStatic
    fun sessionCount(): Int = table.sessionCount()

    /** Open leases of all sessions. zh-CN: 全部会话中未关闭的租约数. */
    @JvmStatic
    fun leaseCount(): Int = table.leaseCount()

    /** Consent requests in progress. zh-CN: 进行中的授权请求数. */
    @JvmStatic
    fun pendingCount(): Int = table.pendingCount()

    private object PlatformBackend : ScreenCaptureLeaseTable.Backend {

        override val isSharingEnabled: Boolean
            get() = RunningKeys.isScreenCaptureSharingEnabled()

        override fun open(
            id: Int,
            spec: ScreenCaptureCompatibility.Spec,
            context: Any?,
            isWanted: () -> Boolean,
            done: (ScreenCaptureLeaseTable.Opening) -> Unit,
        ): Runnable? {
            val requester = ScreenCaptureRequester()
            val callback = object : ScreenCaptureRequester.Callback {
                override fun onRequestResult(resultCode: Int, intent: Intent?) {
                    if (resultCode != Activity.RESULT_OK || intent == null || !isWanted()) {
                        requester.unbindService()
                        done(ScreenCaptureLeaseTable.Opening.Denied)
                        return
                    }
                    val engine = try {
                        val options = ScreenCapturer.Options(spec.width, spec.height, spec.orientation, ScreenMetrics.deviceScreenDensity, spec.isAsync)
                        val application = AutoJs.instance.application
                        ScreenCaptureSession.Platform(application, intent, options, requester, id, RunningKeys.screenCaptureRequestDelay)
                    } catch (t: Throwable) {
                        requester.unbindService()
                        done(ScreenCaptureLeaseTable.Opening.Failed(t))
                        return
                    }
                    done(ScreenCaptureLeaseTable.Opening.Opened(engine))
                }

                override fun onRequestError(t: Throwable) {
                    requester.unbindService()
                    done(ScreenCaptureLeaseTable.Opening.Failed(t))
                }
            }
            try {
                requester.request(context as Context, callback)
            } catch (t: Throwable) {
                requester.unbindService()
                done(ScreenCaptureLeaseTable.Opening.Failed(t))
                return null
            }
            // Finishes the consent activity, drops the callback and the foreground service use of this request.
            // zh-CN: 结束授权活动, 丢弃回调并结束本次请求对前台服务的使用.
            return Runnable { requester.cancel() }
        }

        override fun log(message: String) {
            Log.i(TAG, message)
        }

        override fun onCapturersChanged(capturers: List<String>) {
            ScreenCapturerForegroundService.updateCapturers(capturers)
        }
    }
}
