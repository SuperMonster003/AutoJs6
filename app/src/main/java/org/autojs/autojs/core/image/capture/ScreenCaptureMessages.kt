package org.autojs.autojs.core.image.capture

import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Reason
import org.autojs.autojs.runtime.api.modules.ScriptMessages
import org.autojs.autojs6.R

/**
 * The texts of the shared screen capture session that scripts and executions see (docs/screen-capture/ROADMAP.md P4.2, appendix F):
 * why a request gets a session of its own (D2 / T6), the notice of a replaced session (T6) and the message of a second screen recording
 * (D4 / T7). They come from the host's string resources in the app language; without an Android context (JVM unit tests) the English
 * text of the default `values/strings.xml` is used, which `ScreenCaptureMessagesTest` keeps equal to the resources. The logcat lines of
 * [ScreenCaptureSessions] stay English ([ScreenCaptureCompatibility.Notice.message]).
 *
 * zh-CN: 脚本与执行看到的共享屏幕捕获会话文字 (docs/screen-capture/ROADMAP.md P4.2, 附录 F): 申请另建会话的原因 (D2 / T6), 会话被替换的提示 (T6), 以及第二个录屏的消息
 * (D4 / T7). 取自宿主字符串资源 (应用语言); 没有 Android Context 时 (JVM 单元测试) 使用默认 `values/strings.xml` 的英文文本, 由 `ScreenCaptureMessagesTest`
 * 保证与资源一致. [ScreenCaptureSessions] 的 logcat 行保持英文 ([ScreenCaptureCompatibility.Notice.message]).
 */
object ScreenCaptureMessages {

    /**
     * "Another screen capture session is created and the current one will stop: (reason)" for the console of the requester (T6).
     * zh-CN: 写入申请者控制台的 "另建屏幕捕获会话, 当前会话将被停止: (原因)" (T6).
     */
    @JvmStatic
    fun separateSession(notice: ScreenCaptureCompatibility.Notice): String =
        resource(R.string.text_screen_capture_session_separate, "Another screen capture session is created and the current one will stop: %s", reason(notice))

    /**
     * The reason of [notice], in the order of [ScreenCaptureCompatibility.check].
     * zh-CN: [notice] 的原因, 顺序同 [ScreenCaptureCompatibility.check].
     */
    @JvmStatic
    fun reason(notice: ScreenCaptureCompatibility.Notice): String {
        val request = notice.request
        val session = notice.session
        return when (notice.reason) {
            Reason.ASYNC_REQUEST -> resource(R.string.text_screen_capture_session_reason_async_request, "an asynchronous request (isAsync) does not share a session")
            Reason.EXCLUSIVE_SESSION -> resource(R.string.text_screen_capture_session_reason_async_session, "the current session is asynchronous (isAsync) and is not shared")
            Reason.PRIVATE_SESSION -> resource(R.string.text_screen_capture_session_reason_private_session, "the current session was created while screen capture session sharing was off")
            Reason.ORIENTATION -> resource(
                R.string.text_screen_capture_session_reason_orientation, "orientation %1\$s differs from %2\$s of the current session",
                ScreenCaptureCompatibility.orientationName(request.orientation), ScreenCaptureCompatibility.orientationName(session.orientation),
            )
            Reason.SIZE -> when {
                session.hasExplicitSize -> resource(R.string.text_screen_capture_session_reason_size, "size %1\$s differs from %2\$s of the current session", size(request), size(session))
                else -> resource(R.string.text_screen_capture_session_reason_size_display, "size %s differs from the display size of the current session", size(request))
            }
            Reason.SCOPE -> resource(
                R.string.text_screen_capture_session_reason_scope, "capture scope \"%1\$s\" differs from \"%2\$s\" of the current session",
                scope(request.scope), scope(session.scope),
            )
            Reason.SHARING_DISABLED -> resource(R.string.text_screen_capture_session_reason_sharing_disabled, "screen capture session sharing is off")
        }
    }

    /**
     * The session of a participant was replaced by a newer request; its next capture requests screen capture again (T6, Q2 / Q7 (a)).
     * zh-CN: 参与者的会话被新的申请替换; 其下一次截图会重新申请 (T6, Q2 / Q7 (a)).
     */
    @JvmStatic
    fun replaced(): String =
        resource(R.string.text_screen_capture_session_replaced, "The screen capture session was replaced by a newer request, the next capture requests screen capture again")

    /**
     * The session got no frame any more and its capturer stopped it (a screen mirroring or recording display was created or removed
     * after it on some systems); its next capture requests screen capture again (P5.0, appendix B Q13).
     * zh-CN: 会话不再获得画面, 由其采集器停止 (部分系统在其后有投屏或录屏显示建立或销毁时如此); 其下一次截图会重新申请 (P5.0, 附录 B Q13).
     */
    @JvmStatic
    fun noFrames(): String = resource(
        R.string.text_screen_capture_session_no_frames,
        "The screen capture session gets no frames any more (a screen mirroring or recording such as scrcpy may have started, stopped or restarted after it), the next capture requests screen capture again",
    )

    /**
     * Screen capture was stopped with the "stop" of its notification; the next capture requests screen capture again (P5.5, appendix B Q15).
     * zh-CN: 屏幕捕获被其通知的 "停止" 停止; 下一次截图会重新申请 (P5.5, 附录 B Q15).
     */
    @JvmStatic
    fun stoppedByUser(): String = resource(
        R.string.text_screen_capture_session_stopped_by_user,
        "Screen capture was stopped from its notification, the next capture requests screen capture again",
    )

    /**
     * A second recorder asked for the recording slot that [ownerName] holds (D4 / T7).
     * zh-CN: 第二个录制者申请 [ownerName] 占用着的录制槽位 (D4 / T7).
     */
    @JvmStatic
    fun recordingBusy(ownerName: String): String = resource(
        R.string.text_screen_capture_session_recording_busy,
        "The shared screen capture session is already being recorded by %s: one screen recording at a time, stop that recording first or turn off screen capture session sharing",
        ownerName,
    )

    /**
     * An automatic request of `captureScreen()` and the like was denied or timed out: this execution does not request screen capture
     * automatically again, an explicit `requestScreenCapture()` requests it again (docs/issues/ROADMAP.md P23, D22).
     * zh-CN: `captureScreen()` 一类调用的自动申请被拒绝或超时: 本次执行不再自动申请屏幕捕获, 显式调用 `requestScreenCapture()` 可以重新申请 (docs/issues/ROADMAP.md P23, D22).
     */
    @JvmStatic
    fun autoRequestRefused(refusal: ScreenCaptureAutoRequestGate.Refusal): String = when (refusal) {
        ScreenCaptureAutoRequestGate.Refusal.DENIED -> resource(
            R.string.text_screen_capture_session_auto_request_denied,
            "Screen capture was denied, so this execution does not request it automatically again: call requestScreenCapture() to request it again",
        )
        ScreenCaptureAutoRequestGate.Refusal.TIMED_OUT -> resource(
            R.string.text_screen_capture_session_auto_request_timed_out,
            "The screen capture request timed out, so this execution does not request it automatically again: call requestScreenCapture() to request it again",
        )
    }

    /**
     * The text of the screen capture notification naming who captures (docs/issues/ROADMAP.md P23, D23): the only capturer, or the first
     * one and how many there are in all; `null` without capturers (the notification keeps its general text).
     * zh-CN: 屏幕捕获通知中写明捕获者的正文 (docs/issues/ROADMAP.md P23, D23): 唯一的捕获者, 或第一个捕获者与捕获者总数; 没有捕获者时为 `null` (通知保留通用正文).
     */
    @JvmStatic
    fun capturers(names: List<String>): String? = when (names.size) {
        0 -> null
        1 -> resource(R.string.text_screen_capture_session_capturer, "Capturing for: %s", names[0])
        else -> resource(R.string.text_screen_capture_session_capturers, "Capturing for: %1\$s and others (%2\$d in total)", names[0], names.size)
    }

    private fun size(spec: ScreenCaptureCompatibility.Spec) = "${spec.width}x${spec.height}"

    /** The entry of the setting "screen capture scope" for a scope of [ScreenCaptureSessions.spec]. zh-CN: [ScreenCaptureSessions.spec] 的捕获范围对应的设置项名称. */
    private fun scope(scope: String?): String = when (scope) {
        "entire_screen" -> resource(R.string.entry_screen_capture_scope_entire_screen, "Entire screen")
        "user_choice" -> resource(R.string.entry_screen_capture_scope_user_choice, "Choose when requesting (single app or entire screen)")
        else -> scope.toString()
    }

    private fun resource(id: Int, fallback: String, vararg args: Any?): String = ScriptMessages.resource(id, fallback, *args)
}
