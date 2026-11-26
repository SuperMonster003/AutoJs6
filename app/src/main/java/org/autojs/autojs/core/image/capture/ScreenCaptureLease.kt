package org.autojs.autojs.core.image.capture

import java.io.Closeable
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A participant's share of a [ScreenCaptureSession] (docs/screen-capture/ROADMAP.md T2): it captures through the session and is
 * closed when the participant stops capturing or ends; the session is released with the last open lease (D3). The participant owns
 * its lease in its resource scope (a script runtime: `RuntimeResourceScope` stage `SCREEN_CAPTURER`), and the lease keeps only a
 * weak reference to the participant's callback, so the process-level table never keeps a script alive. After the system stopped the
 * projection the lease stays invalid ([isValid] false); the participant's next capture acquires a new lease (T5).
 *
 * zh-CN: 参与者在 [ScreenCaptureSession] 中的份额 (docs/screen-capture/ROADMAP.md T2): 经会话截图, 参与者停止截图或结束时关闭; 最后一个未关闭的租约关闭时
 * 会话随之释放 (D3). 参与者把租约 own 到自己的资源作用域 (脚本运行时: `RuntimeResourceScope` 阶段 `SCREEN_CAPTURER`), 租约对参与者的回调只持弱引用,
 * 因此进程级的表不会让脚本保持存活. 系统停止投影后租约保持失效 ([isValid] 为 false), 参与者下一次截图时重新申请租约 (T5).
 */
class ScreenCaptureLease internal constructor(
    private val table: ScreenCaptureLeaseTable,
    /** The session this lease shares. zh-CN: 本租约所共享的会话. */
    val session: ScreenCaptureSession,
    /** Who holds the lease, for the logs (for example `runtime@1234`). zh-CN: 租约持有者, 用于日志 (例如 `runtime@1234`). */
    val ownerName: String,
    callback: ScreenCaptureLeaseTable.Callback?,
    /**
     * Who holds the lease, for the screen capture notification (a script name, an MCP client or a plugin name, D23).
     * zh-CN: 租约持有者, 用于屏幕捕获通知 (脚本名, MCP 客户端名或插件名, D23).
     */
    val displayName: String = ownerName,
) : Closeable {

    private val callbackRef = WeakReference(callback)
    private val closed = AtomicBoolean(false)

    val isClosed: Boolean
        get() = closed.get()

    /** Open, and the session has neither been released nor stopped by the system. zh-CN: 未关闭, 且会话既未释放也未被系统停止. */
    val isValid: Boolean
        get() = !closed.get() && !session.isEnded

    /** Open leases of the session, this one included while open. zh-CN: 会话中未关闭的租约数, 本租约未关闭时也计入. */
    val participants: Int
        get() = table.participants(session)

    /** Whether another participant shares the session now. zh-CN: 当前是否有其他参与者共用该会话. */
    val isShared: Boolean
        get() = participants > 1

    /**
     * What `images.getScreenCaptureOptions` answers (docs/screen-capture/ROADMAP.md T10): the options of the session's capturer with the
     * sharing state of this lease at the time of the call; null when the lease is no longer valid or the session has no capturer.
     * zh-CN: `images.getScreenCaptureOptions` 的返回值 (docs/screen-capture/ROADMAP.md T10): 会话采集器的参数, 附带本租约在调用时刻的共享状态; 租约已失效或会话没有采集器时为 null.
     */
    fun options(): ScreenCapturer.Options? = session.options?.takeIf { isValid }?.let {
        ScreenCapturer.Options(it.width(), it.height(), it.orientation(), it.density(), it.isAsync, isShared, participants)
    }

    /**
     * See [ScreenCaptureSession.capture], with this lease as the participant; null when the lease is no longer valid.
     * zh-CN: 见 [ScreenCaptureSession.capture], 以本租约作为参与者; 租约已失效时返回 null.
     */
    fun <T> capture(reader: ScreenCaptureSession.FrameReader<T>): T? = if (isValid) session.capture(reader, this) else null

    /**
     * Leaves the session; the last lease releases it. Idempotent.
     * zh-CN: 退出会话; 最后一个租约关闭时释放会话. 可重复调用.
     */
    override fun close() = table.close(this)

    internal fun markClosed(): Boolean = closed.compareAndSet(false, true)

    internal fun notifyStopped(replaced: Boolean) {
        callbackRef.get()?.onSessionStopped(this, replaced)
    }

    override fun toString() = "lease of $ownerName in session ${session.id}"
}
