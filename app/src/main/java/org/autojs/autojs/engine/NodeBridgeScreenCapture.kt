package org.autojs.autojs.engine

import android.graphics.Bitmap
import android.os.Build
import org.autojs.autojs.core.accessibility.A11yScreenshotter
import org.autojs.autojs.core.accessibility.AccessibilityService
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * One screen capture for bridge consumers: the accessibility screenshot API when it can serve
 * (API 30+, service operational), otherwise [fallback], the session's MediaProjection capture.
 * Shared by `accessibility.readScreenText` and `accessibility.captureScreenImage` (MCP roadmap P11 D23).
 * The accessibility path stays first (docs/screen-capture/ROADMAP.md D4); the fallback the bridge passes is
 * `NodeScreenCaptureSession.captureForFallback`, which joins an active screen capture session of the process
 * for one capture when the execution holds none, so a script already capturing spares a second consent
 * dialog (P3.3, T10).
 *
 * zh-CN: 桥接消费者的一次截图: 无障碍截图 API 可用时 (API 30+, 服务可用) 使用它, 否则使用 [fallback], 即会话的 MediaProjection 截图.
 * 由 `accessibility.readScreenText` 与 `accessibility.captureScreenImage` 共用 (MCP 路线图 P11 D23). 无障碍路径仍然优先
 * (docs/screen-capture/ROADMAP.md D4); 桥接传入的回退为 `NodeScreenCaptureSession.captureForFallback`, 本执行没有租约时它为这一次截图加入进程内的活动屏幕捕获会话,
 * 因此已有脚本在截图时不会再弹第二次授权框 (P3.3, T10).
 */
internal object NodeBridgeScreenCapture {

    const val SOURCE_ACCESSIBILITY = "accessibility"
    const val SOURCE_MEDIA_PROJECTION = "media_projection"
    const val DEFAULT_MAX_ATTEMPTS = 60

    class Captured(val bitmap: Bitmap, val source: String)

    /**
     * [maxAttempts] x 50 ms is how long the accessibility path rides out the system's minimum
     * interval between screenshots before giving up on it; the default covers 3 s, like `screen_capture`.
     */
    fun capture(timeoutMs: Long, maxAttempts: Int = DEFAULT_MAX_ATTEMPTS, fallback: () -> Bitmap): Captured {
        val service = AccessibilityService.instance
        if (Build.VERSION.SDK_INT < 30 || service == null || !AccessibilityService.registry.isOperational) {
            return Captured(fallback(), SOURCE_MEDIA_PROJECTION)
        }
        val monitor = Any()
        val ready = CountDownLatch(1)
        var accepting = true
        var bitmap: Bitmap? = null
        try {
            A11yScreenshotter(service).takeWithRetry(maxAttempts = maxAttempts) { result ->
                synchronized(monitor) {
                    if (result is A11yScreenshotter.Result.Success) {
                        if (accepting && bitmap == null) bitmap = result.bitmap else result.bitmap.recycle()
                    }
                    ready.countDown()
                }
            }
            if (!ready.await(timeoutMs, TimeUnit.MILLISECONDS)) throw TimeoutException()
            synchronized(monitor) {
                accepting = false
                bitmap?.let { bitmap = null; return Captured(it, SOURCE_ACCESSIBILITY) }
            }
            return Captured(fallback(), SOURCE_MEDIA_PROJECTION)
        } finally {
            synchronized(monitor) { accepting = false; bitmap?.recycle(); bitmap = null }
        }
    }
}
