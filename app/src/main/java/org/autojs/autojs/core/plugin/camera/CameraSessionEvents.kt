package org.autojs.autojs.core.plugin.camera

import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits

/**
 * How a camera session ended (`docs/dev/camera-plugin-protocol-v1.md`, "Callbacks"): [reason] is one of
 * `CameraContract.CLOSE_REASONS`, [holder] the `holder` the plugin named (with `pluginUi` the viewfinder took the camera,
 * roadmap appendix D Q7), [error] the failure of reason `error`.
 * zh-CN: 相机会话的结束方式 (协议文档 "Callbacks" 一节): [reason] 为 `CameraContract.CLOSE_REASONS` 之一, [holder] 为插件给出的 `holder`
 * (`pluginUi` 表示取景页接管了相机, 路线图附录 D Q7), [error] 为 `error` 原因的失败.
 */
data class CameraClose(
    val reason: String,
    val holder: String? = null,
    val error: CameraError? = null,
)

/**
 * Receives the events of one session, on Binder threads or on the thread that closed the session; implementations post
 * the event to the script and return at once. [onClosed] comes exactly once and last.
 * zh-CN: 接收一个会话的事件, 在 Binder 线程或关闭会话的线程上调用; 实现方把事件投递给脚本后立即返回. [onClosed] 恰好一次且最后到达.
 */
interface CameraSessionListener {

    /** The state keys after a change (`state`, `previewing`, `analyzing`, `torch`, `zoomRatio`, ...). zh-CN: 变化后的状态键. */
    fun onStateChanged(state: Map<String, Any?>)

    /** A failure that does not end the session. zh-CN: 不结束会话的失败. */
    fun onError(error: CameraError)

    fun onClosed(close: CameraClose)
}

/**
 * The life cycle of the event channel of one session (roadmap D30, Q7): events after the close are dropped, the first
 * close wins (the plugin's `onClosed`, the death of its process, or the host closing the session), runs the local clean-up
 * hook of the client first and then reaches the listener, after which the listener is dropped: the plugin process keeps
 * the callback Binder as long as it likes, and the listener leads to the script runtime (docs/memory/ROADMAP.md H23).
 * Deliveries are serialized, so [CameraSessionListener.onClosed] is always the last call. Pure Kotlin for the JVM tests.
 * zh-CN: 一个会话事件通道的生命周期 (路线图 D30, Q7): 关闭之后的事件被丢弃; 首次关闭生效 (插件的 `onClosed`, 插件进程死亡或宿主关闭会话), 先运行客户端的
 * 本地清理钩子再到达监听器, 之后丢弃监听器: 插件进程持有回调 Binder 的时间由它自己决定, 而监听器通向脚本运行时 (docs/memory/ROADMAP.md H23).
 * 投递是串行的, 因此 [CameraSessionListener.onClosed] 总是最后一次调用. 纯 Kotlin 实现, 供 JVM 测试使用.
 */
class CameraSessionEvents(listener: CameraSessionListener) {

    private val delivery = Any()

    @Volatile
    private var listener: CameraSessionListener? = listener

    private var closed: CameraClose? = null
    private var onClose: ((CameraClose) -> Unit)? = null

    /** The state keys of the latest `onStateChanged` (or of the `openSession` answer). zh-CN: 最近一次 `onStateChanged` (或 `openSession` 应答) 的状态键. */
    @Volatile
    var lastState: Map<String, Any?> = emptyMap()
        private set

    val isClosed: Boolean
        @Synchronized get() = closed != null

    /** How the session ended, null while it is open. zh-CN: 会话的结束方式, 会话打开期间为 null. */
    val closeInfo: CameraClose?
        @Synchronized get() = closed

    /** Whether the channel still leads to its listener (JVM tests). zh-CN: 通道是否仍通向其监听器 (JVM 测试用). */
    internal val holdsListener: Boolean get() = listener != null

    /**
     * Sets the clean-up [hook] the first close runs; a channel that closed already runs it at once (the plugin answered
     * `onClosed` before the client existed).
     * zh-CN: 设置首次关闭时运行的清理 [hook]; 通道已关闭时立即运行 (插件在客户端建立之前已应答 `onClosed`).
     */
    fun attach(hook: (CameraClose) -> Unit) {
        val early = synchronized(this) {
            closed ?: run {
                onClose = hook
                null
            }
        }
        early?.let { runCatching { hook(it) } }
    }

    fun state(state: Map<String, Any?>) {
        synchronized(delivery) {
            if (isClosed) return
            lastState = state
            listener?.let { runCatching { it.onStateChanged(state) } }
        }
    }

    fun error(error: CameraError) {
        synchronized(delivery) {
            if (isClosed) return
            listener?.let { runCatching { it.onError(error) } }
        }
    }

    /** Ends the channel with [close]; false when it ended already. zh-CN: 以 [close] 结束通道; 已结束时为 false. */
    fun close(close: CameraClose): Boolean {
        val hook = synchronized(this) {
            if (closed != null) return false
            closed = close
            onClose.also { onClose = null }
        }
        hook?.let { runCatching { it(close) } }
        synchronized(delivery) {
            listener?.let { runCatching { it.onClosed(close) } }
            listener = null
        }
        return true
    }

    /**
     * Ends the channel without telling the listener: the session did not open, so the caller gets the failure as an
     * exception (docs/memory/ROADMAP.md H30). The hook still runs.
     * zh-CN: 不通知监听器地结束通道: 会话没有打开, 调用方以异常得到失败 (docs/memory/ROADMAP.md H30). 钩子仍会运行.
     */
    fun discard() {
        listener = null
        close(CameraClose(CameraContract.CLOSE_REASON_HOST))
    }

    companion object {

        /**
         * The [CameraClose] of an `onClosed` Bundle (as plain values): an unknown reason, and `host`, which the plugin
         * never sends, become `error`; reason `error` without an error code is `INTERNAL`.
         * zh-CN: `onClosed` Bundle (普通值形式) 对应的 [CameraClose]: 未知原因以及插件从不发送的 `host` 变为 `error`; 不带错误码的 `error` 原因为 `INTERNAL`.
         */
        fun closeOf(reason: String?, holder: String?, error: CameraError?): CameraClose {
            val known = reason?.takeIf { it in CameraContract.CLOSE_REASONS && it != CameraContract.CLOSE_REASON_HOST }
            val label = holder?.takeIf { it.isNotBlank() }?.let { CameraErrorMapper.truncateChars(it, CameraLimits.MAX_HOLDER_LABEL_CHARS) }
            if (known != null && known != CameraContract.CLOSE_REASON_ERROR) return CameraClose(known, label)
            val failure = error ?: CameraErrorMapper.normalize(
                CameraErrorCodes.INTERNAL,
                if (reason == null || known != null) "the camera plugin closed the session" else "the camera plugin closed the session with reason \"$reason\"",
            )
            return CameraClose(CameraContract.CLOSE_REASON_ERROR, label, failure)
        }
    }
}
