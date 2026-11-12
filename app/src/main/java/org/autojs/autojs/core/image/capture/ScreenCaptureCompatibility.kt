package org.autojs.autojs.core.image.capture

/**
 * Whether a screen capture request may join an existing session (docs/screen-capture/ROADMAP.md T3, appendix B Q1 (a)): what the
 * requester did not specify is always compatible, what it specified must equal the session. The orientation mode auto counts as not
 * specified, an explicit none / portrait / landscape must be the mode of the session; an explicit size (width and height of the mode
 * none, the only mode that uses them) must be the frame size of the session; the capture scope setting read for the request must be
 * the one the session was created with (under "user choice" the host cannot know what the user picked, the joiner takes the frames of
 * the session); an asynchronous requester never joins, and nobody joins an asynchronous session (D4) or one created while sharing was
 * off (T9). Pure logic, no Android.
 * zh-CN: 屏幕捕获申请能否加入现有会话 (docs/screen-capture/ROADMAP.md T3, 附录 B Q1 (a)): 申请者未显式指定的项一律兼容, 显式指定的项必须与会话相同.
 * 方向模式 auto 视为未指定, 显式的 none / portrait / landscape 必须与会话的模式相同; 显式尺寸 (none 模式的宽高, 只有该模式使用它们) 必须等于会话的帧尺寸;
 * 申请时读取的捕获范围设置必须与建会话时相同 ("用户选择" 下宿主无法得知用户选了什么, 加入者接受会话的画面); 异步申请者永不加入, 也没有人加入异步会话 (D4)
 * 或共享关闭时建立的会话 (T9). 纯逻辑, 不依赖 Android.
 */
object ScreenCaptureCompatibility {

    /**
     * What a request asks for, or what a session was created with: the orientation mode ([ScreenCapturer.ORIENTATION_AUTO] and the
     * others), the explicit size (meaningful for [ScreenCapturer.ORIENTATION_NONE] only, -1 when not given), the capture scope setting
     * ("entire_screen" / "user_choice", null below Android 14 where the system offers no choice) and isAsync.
     * zh-CN: 申请要求的, 或会话建立时使用的: 方向模式 ([ScreenCapturer.ORIENTATION_AUTO] 等), 显式尺寸 (只对 [ScreenCapturer.ORIENTATION_NONE]
     * 有意义, 未给出时为 -1), 捕获范围设置 ("entire_screen" / "user_choice", Android 14 以下系统不提供选择, 为 null) 与 isAsync.
     */
    data class Spec(
        val orientation: Int,
        val width: Int,
        val height: Int,
        val scope: String?,
        val isAsync: Boolean,
    ) {
        /** The explicit size, when the orientation mode none uses one. zh-CN: none 模式使用的显式尺寸. */
        val hasExplicitSize: Boolean
            get() = orientation == ScreenCapturer.ORIENTATION_NONE && width > 0 && height > 0

        override fun toString() = buildString {
            append(orientationName(orientation))
            if (hasExplicitSize) append(' ').append(width).append('x').append(height)
            scope?.let { append(", scope ").append(it) }
            if (isAsync) append(", isAsync")
        }
    }

    /**
     * Why a request cannot join a session, in the order [check] tests them.
     * zh-CN: 申请不能加入会话的原因, 按 [check] 的检查顺序排列.
     */
    enum class Reason {
        /** The requester asks for an asynchronous frame stream (isAsync), which is exclusive (D4). zh-CN: 申请者要求异步帧流 (isAsync), 独占会话 (D4). */
        ASYNC_REQUEST,

        /** The session is an asynchronous one (D4). zh-CN: 会话是异步会话 (D4). */
        EXCLUSIVE_SESSION,

        /** The session was created while sharing was off (T9). zh-CN: 会话建立时共享已关闭 (T9). */
        PRIVATE_SESSION,

        /** The requester specified another orientation mode. zh-CN: 申请者指定了另一种方向模式. */
        ORIENTATION,

        /** The requester specified another size. zh-CN: 申请者指定了另一个尺寸. */
        SIZE,

        /** The capture scope setting changed since the session was created. zh-CN: 会话建立后捕获范围设置已改变. */
        SCOPE,

        /** Sharing is off, every requester creates its own session (T9). zh-CN: 共享已关闭, 每个申请者各建会话 (T9). */
        SHARING_DISABLED,
    }

    /**
     * Null when [request] may join a session created with [session] that is [shareable], otherwise the first reason it may not.
     * zh-CN: [request] 可以加入以 [session] 建立且 [shareable] 的会话时返回 null, 否则返回第一个不能加入的原因.
     */
    @JvmStatic
    fun check(request: Spec, session: Spec, shareable: Boolean): Reason? = when {
        request.isAsync -> Reason.ASYNC_REQUEST
        session.isAsync -> Reason.EXCLUSIVE_SESSION
        !shareable -> Reason.PRIVATE_SESSION
        request.orientation != ScreenCapturer.ORIENTATION_AUTO && request.orientation != session.orientation -> Reason.ORIENTATION
        request.hasExplicitSize && (request.width != session.width || request.height != session.height) -> Reason.SIZE
        request.scope != session.scope -> Reason.SCOPE
        else -> null
    }

    /**
     * A request that gets a session of its own while the session created with [session] is active (D2 / T6): [message] is the English
     * line of logcat, [ScreenCaptureMessages.separateSession] the localized text of the console (docs/screen-capture/ROADMAP.md P4.2).
     * zh-CN: 以 [session] 建立的会话活动期间另建会话的申请 (D2 / T6): [message] 是 logcat 的英文行, [ScreenCaptureMessages.separateSession] 是控制台的本地化文字
     * (docs/screen-capture/ROADMAP.md P4.2).
     */
    data class Notice(val reason: Reason, val request: Spec, val session: Spec) {
        val message: String
            get() = "Another screen capture session is created and the current one will stop: " + describe(reason, request, session)
    }

    /**
     * One English line for logcat saying why [request] gets a session of its own while [session] is active (T6).
     * zh-CN: 一行英文 logcat 文字, 说明 [session] 活动期间 [request] 为何另建会话 (T6).
     */
    @JvmStatic
    fun describe(reason: Reason, request: Spec, session: Spec): String = when (reason) {
        Reason.ASYNC_REQUEST -> "an asynchronous request (isAsync) does not share a session"
        Reason.EXCLUSIVE_SESSION -> "the current session is asynchronous (isAsync) and is not shared"
        Reason.PRIVATE_SESSION -> "the current session was created while screen capture session sharing was off"
        Reason.ORIENTATION -> "orientation ${orientationName(request.orientation)} differs from ${orientationName(session.orientation)} of the current session"
        Reason.SIZE -> "size ${request.width}x${request.height} differs from ${sizeName(session)} of the current session"
        Reason.SCOPE -> "capture scope ${request.scope} differs from ${session.scope} of the current session"
        Reason.SHARING_DISABLED -> "screen capture session sharing is off"
    }

    @JvmStatic
    fun orientationName(orientation: Int): String = when (orientation) {
        ScreenCapturer.ORIENTATION_AUTO -> "auto"
        ScreenCapturer.ORIENTATION_NONE -> "none"
        ScreenCapturer.ORIENTATION_PORTRAIT -> "portrait"
        ScreenCapturer.ORIENTATION_LANDSCAPE -> "landscape"
        else -> orientation.toString()
    }

    private fun sizeName(spec: Spec) = if (spec.hasExplicitSize) "${spec.width}x${spec.height}" else "the display size"
}
