package org.autojs.autojs.core.image.capture

import java.util.concurrent.TimeoutException

/**
 * The automatic screen capture requests of one execution (docs/issues/ROADMAP.md P23, D22): a capture such as `captureScreen()` that
 * runs without a screen capture session asks consent on behalf of the script; once such an automatic request was denied or timed out,
 * the execution does not ask again automatically and every later automatic request fails at once with
 * [ScreenCaptureAutoRequestRefusedException], which says why and that an explicit `requestScreenCapture()` asks again. Explicit requests
 * are not gated: they ask every time, and when one is granted the refusal is forgotten (as is any other granted request). One gate
 * belongs to one execution (the [org.autojs.autojs.runtime.api.Images] of a script runtime), so a new execution asks automatically again.
 *
 * The requester reports how each request ended with [onRequestEnded] before its waiters get the answer, so that [requestAutomatically]
 * can tell a denial from a withdrawn request (both answer `false`) and a timeout from another failure (both throw).
 *
 * zh-CN: 一次执行内的屏幕捕获自动申请 (docs/issues/ROADMAP.md P23, D22): 没有屏幕捕获会话时, `captureScreen()` 一类截图会代脚本申请授权; 这样的自动申请被拒绝或超时后,
 * 本次执行不再自动申请, 之后每次自动申请都立即以 [ScreenCaptureAutoRequestRefusedException] 失败, 异常说明原因, 以及显式调用 `requestScreenCapture()` 可以重新申请.
 * 显式申请不受限制: 每次照常申请, 任何一次申请成功都会清掉拒绝记录. 一个门闩属于一次执行 (脚本运行时的 [org.autojs.autojs.runtime.api.Images]), 所以新的执行重新允许自动申请.
 *
 * 申请方在等待者得到应答之前用 [onRequestEnded] 报告每次申请的结局, 以便 [requestAutomatically] 区分拒绝与被撤回 (两者都应答 `false`), 以及超时与其他失败 (两者都抛出异常).
 */
class ScreenCaptureAutoRequestGate {

    /** How a screen capture request ended. zh-CN: 一次屏幕捕获申请的结局. */
    enum class Outcome {
        /** A session was joined or created. zh-CN: 加入或建立了会话. */
        GRANTED,

        /** The user denied consent. zh-CN: 用户拒绝授权. */
        DENIED,

        /** The consent dialog or its foreground service did not come up in time. zh-CN: 授权界面或其前台服务没有按时启动. */
        TIMED_OUT,

        /** Another failure, thrown to the caller as it is. zh-CN: 其他失败, 原样抛给调用方. */
        FAILED,

        /** The request was withdrawn (stopScreenCapture, the exit of the script) or its lease could not be kept. zh-CN: 申请被撤回 (stopScreenCapture, 脚本退出) 或其租约无法保留. */
        WITHDRAWN,
    }

    /** Why automatic requests are refused. zh-CN: 拒绝自动申请的原因. */
    enum class Refusal { DENIED, TIMED_OUT }

    /**
     * Why automatic requests of this execution are refused, or `null` while they are allowed.
     * zh-CN: 本次执行拒绝自动申请的原因, 允许时为 `null`.
     */
    @Volatile
    var refusal: Refusal? = null
        private set

    @Volatile
    private var lastOutcome: Outcome? = null

    /**
     * Records how a request (explicit or automatic) ended; a granted request forgets the refusal.
     * zh-CN: 记录一次申请 (显式或自动) 的结局; 申请成功时清掉拒绝记录.
     */
    fun onRequestEnded(outcome: Outcome) {
        lastOutcome = outcome
        if (outcome == Outcome.GRANTED) refusal = null
    }

    /**
     * Runs the automatic request [request] (answering whether a session was obtained) unless an earlier automatic request of this
     * execution was denied or timed out. A denial or timeout of [request] is turned into [ScreenCaptureAutoRequestRefusedException]
     * and remembered; a withdrawn request answers `false` and other failures are thrown as they are, neither is remembered.
     * zh-CN: 运行自动申请 [request] (应答是否得到会话), 除非本次执行此前的自动申请已被拒绝或超时. [request] 被拒绝或超时时转为 [ScreenCaptureAutoRequestRefusedException]
     * 并记住; 被撤回时应答 `false`, 其他失败原样抛出, 两者都不记录.
     */
    fun requestAutomatically(request: () -> Boolean): Boolean {
        refusal?.let { throw ScreenCaptureAutoRequestRefusedException(it) }
        lastOutcome = null
        val granted = try {
            request()
        } catch (t: Throwable) {
            if (lastOutcome == Outcome.TIMED_OUT || outcomeOf(t) == Outcome.TIMED_OUT) {
                throw refuse(Refusal.TIMED_OUT, t)
            }
            throw t
        }
        if (granted) return true
        return when (lastOutcome) {
            Outcome.DENIED -> throw refuse(Refusal.DENIED, null)
            Outcome.TIMED_OUT -> throw refuse(Refusal.TIMED_OUT, null)
            else -> false
        }
    }

    private fun refuse(refusal: Refusal, cause: Throwable?): ScreenCaptureAutoRequestRefusedException {
        this.refusal = refusal
        return ScreenCaptureAutoRequestRefusedException(refusal, cause)
    }

    companion object {

        /**
         * The outcome of a request that failed with [error]: [Outcome.TIMED_OUT] when a [TimeoutException] is in its cause chain
         * ([ScreenCaptureRequester] waits 5 s for the consent activity and its foreground service), [Outcome.FAILED] otherwise.
         * zh-CN: 以 [error] 失败的申请的结局: 原因链中有 [TimeoutException] 时为 [Outcome.TIMED_OUT] ([ScreenCaptureRequester] 为授权界面与其前台服务各等待 5 秒),
         * 否则为 [Outcome.FAILED].
         */
        @JvmStatic
        fun outcomeOf(error: Throwable?): Outcome {
            var current = error
            var depth = 0
            while (current != null && depth++ < 16) {
                if (current is TimeoutException) return Outcome.TIMED_OUT
                current = current.cause?.takeIf { it !== current }
            }
            return Outcome.FAILED
        }
    }
}

/**
 * An automatic screen capture request was refused because an earlier automatic request of the same execution was denied or timed out,
 * or was itself denied or timed out (D22). It stays a [SecurityException] like the earlier "No screen capture permission".
 * zh-CN: 自动屏幕捕获申请被拒绝, 因为同一次执行此前的自动申请已被拒绝或超时, 或本次申请本身被拒绝或超时 (D22). 与此前的 "缺少屏幕捕获权限" 一样仍是 [SecurityException].
 */
class ScreenCaptureAutoRequestRefusedException @JvmOverloads constructor(
    val refusal: ScreenCaptureAutoRequestGate.Refusal,
    cause: Throwable? = null,
) : SecurityException(ScreenCaptureMessages.autoRequestRefused(refusal), cause)
