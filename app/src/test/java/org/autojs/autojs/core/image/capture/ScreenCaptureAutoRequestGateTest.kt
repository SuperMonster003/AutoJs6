package org.autojs.autojs.core.image.capture

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.image.capture.ScreenCaptureAutoRequestGate.Outcome
import org.autojs.autojs.core.image.capture.ScreenCaptureAutoRequestGate.Refusal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException

/**
 * docs/issues/ROADMAP.md P23, D22: within one execution, once an automatic screen capture request of `captureScreen()` and the like was
 * denied or timed out, later automatic requests fail at once with an exception saying why (denied or timed out) and that an explicit
 * `requestScreenCapture()` asks again, without asking the user again. Explicit requests are not gated, a granted request forgets the
 * refusal, and a new execution (a new gate) asks automatically again. Withdrawn requests and other failures are not remembered.
 *
 * zh-CN: docs/issues/ROADMAP.md P23, D22: 同一次执行内, `captureScreen()` 一类调用的自动屏幕捕获申请被拒绝或超时后, 之后的自动申请立即以异常失败, 异常说明原因 (被拒绝或超时)
 * 以及显式调用 `requestScreenCapture()` 可以重新申请, 不再向用户申请. 显式申请不受限制, 申请成功会清掉拒绝记录, 新的执行 (新的门闩) 重新允许自动申请.
 * 被撤回的申请与其他失败不记录.
 */
class ScreenCaptureAutoRequestGateTest {

    /** A requester that reports [outcome] to [gate] like `Images.completeScreenCaptureRequest`, counting its calls. zh-CN: 像 `Images.completeScreenCaptureRequest` 一样向 [gate] 报告 [outcome] 的申请方, 并统计调用次数. */
    private class Requester(private val gate: ScreenCaptureAutoRequestGate) {
        var calls = 0
            private set

        fun answer(outcome: Outcome): Boolean {
            calls++
            gate.onRequestEnded(outcome)
            return outcome == Outcome.GRANTED
        }

        fun fail(outcome: Outcome, error: Throwable): Boolean {
            calls++
            gate.onRequestEnded(outcome)
            throw error
        }
    }

    private fun assertRefused(refusal: Refusal, block: () -> Unit): ScreenCaptureAutoRequestRefusedException {
        try {
            block()
        } catch (e: ScreenCaptureAutoRequestRefusedException) {
            assertEquals(refusal, e.refusal)
            assertEquals(ScreenCaptureMessages.autoRequestRefused(refusal), e.message)
            assertTrue("stays a SecurityException like the earlier missing-permission error", (e as Any) is SecurityException)
            return e
        }
        fail("expected ScreenCaptureAutoRequestRefusedException($refusal)")
        throw AssertionError()
    }

    @Test
    fun aDeniedAutomaticRequestIsNotAskedAgainInTheSameExecution() = withoutApplicationContext {
        val gate = ScreenCaptureAutoRequestGate()
        val requester = Requester(gate)
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.DENIED) } }
        assertEquals(1, requester.calls)
        assertEquals(Refusal.DENIED, gate.refusal)

        // The second captureScreen() fails at once: no consent dialog. zh-CN: 第二次 captureScreen() 立即失败, 不再弹授权框.
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.GRANTED) } }
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.GRANTED) } }
        assertEquals(1, requester.calls)
    }

    @Test
    fun aTimedOutAutomaticRequestIsNotAskedAgainEither() = withoutApplicationContext {
        // ScreenCaptureRequester throws a TimeoutException (wrapped or not) when the consent activity does not come up within 5 s.
        // zh-CN: 授权界面 5 秒内没有启动时, ScreenCaptureRequester 抛出 TimeoutException (可能被包装).
        val wrapped = ScreenCaptureAutoRequestGate()
        val timeout = ExecutionException(TimeoutException("activity"))
        val e = assertRefused(Refusal.TIMED_OUT) { wrapped.requestAutomatically { throw timeout } }
        assertSame(timeout, e.cause)
        assertRefused(Refusal.TIMED_OUT) { wrapped.requestAutomatically { fail("not asked again"); true } }

        // The requester may also report the timeout and answer `false` (a merged waiter). zh-CN: 申请方也可能报告超时并应答 `false` (合并的等待者).
        val reported = ScreenCaptureAutoRequestGate()
        val requester = Requester(reported)
        assertRefused(Refusal.TIMED_OUT) { reported.requestAutomatically { requester.answer(Outcome.TIMED_OUT) } }
        assertRefused(Refusal.TIMED_OUT) { reported.requestAutomatically { requester.answer(Outcome.GRANTED) } }
        assertEquals(1, requester.calls)

        // The reported outcome counts even when the thrown error does not carry the TimeoutException. zh-CN: 即使抛出的异常不带 TimeoutException, 也以报告的结局为准.
        val thrown = ScreenCaptureAutoRequestGate()
        assertRefused(Refusal.TIMED_OUT) { thrown.requestAutomatically { Requester(thrown).fail(Outcome.TIMED_OUT, IllegalStateException("gone")) } }
    }

    @Test
    fun explicitRequestsAreNotGatedAndAGrantForgetsTheRefusal() = withoutApplicationContext {
        val gate = ScreenCaptureAutoRequestGate()
        val requester = Requester(gate)
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.DENIED) } }

        // An explicit requestScreenCapture() does not go through requestAutomatically and asks as usual; a denied one keeps the refusal.
        // zh-CN: 显式 requestScreenCapture() 不经 requestAutomatically, 照常申请; 被拒绝时拒绝记录保持不变.
        assertFalse(requester.answer(Outcome.DENIED))
        assertEquals(Refusal.DENIED, gate.refusal)
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.GRANTED) } }

        // A granted explicit request forgets the refusal: automatic requests run again. zh-CN: 显式申请成功后清掉拒绝记录, 自动申请恢复.
        assertTrue(requester.answer(Outcome.GRANTED))
        assertNull(gate.refusal)
        assertTrue(gate.requestAutomatically { requester.answer(Outcome.GRANTED) })
        assertEquals(4, requester.calls)

        // And a later denial is refused again. zh-CN: 之后再被拒绝时再次拒绝自动申请.
        assertRefused(Refusal.DENIED) { gate.requestAutomatically { requester.answer(Outcome.DENIED) } }
        assertEquals(5, requester.calls)
    }

    @Test
    fun aNewExecutionAsksAutomaticallyAgain() = withoutApplicationContext {
        val first = ScreenCaptureAutoRequestGate()
        assertRefused(Refusal.DENIED) { first.requestAutomatically { Requester(first).answer(Outcome.DENIED) } }
        val second = ScreenCaptureAutoRequestGate()
        val requester = Requester(second)
        assertNull(second.refusal)
        assertTrue(second.requestAutomatically { requester.answer(Outcome.GRANTED) })
        assertEquals(1, requester.calls)
    }

    @Test
    fun withdrawnRequestsAndOtherFailuresAreNotRemembered() = withoutApplicationContext {
        val gate = ScreenCaptureAutoRequestGate()
        val requester = Requester(gate)

        // Withdrawn (stopScreenCapture, the exit of the script): answers false as before. zh-CN: 被撤回 (stopScreenCapture, 脚本退出): 与此前一样应答 false.
        assertFalse(gate.requestAutomatically { requester.answer(Outcome.WITHDRAWN) })
        assertNull(gate.refusal)

        // Another failure is thrown as it is. zh-CN: 其他失败原样抛出.
        val error = IllegalStateException("projection failed")
        try {
            gate.requestAutomatically { requester.fail(Outcome.FAILED, error) }
            fail("expected the failure")
        } catch (e: IllegalStateException) {
            assertSame(error, e)
        }
        assertNull(gate.refusal)

        // A false answer without a reported outcome is not a denial either. zh-CN: 没有报告结局的 false 应答也不算拒绝.
        assertFalse(gate.requestAutomatically { false })
        assertNull(gate.refusal)

        // An outcome left over from an earlier request does not leak into the next one. zh-CN: 此前申请留下的结局不会带到下一次申请.
        gate.onRequestEnded(Outcome.DENIED)
        assertFalse(gate.requestAutomatically { false })
        assertNull(gate.refusal)

        assertTrue(gate.requestAutomatically { requester.answer(Outcome.GRANTED) })
        assertEquals(3, requester.calls)
    }

    @Test
    fun outcomeOfFindsATimeoutInTheCauseChain() {
        assertEquals(Outcome.TIMED_OUT, ScreenCaptureAutoRequestGate.outcomeOf(TimeoutException()))
        assertEquals(Outcome.TIMED_OUT, ScreenCaptureAutoRequestGate.outcomeOf(RuntimeException(ExecutionException(TimeoutException()))))
        assertEquals(Outcome.FAILED, ScreenCaptureAutoRequestGate.outcomeOf(RuntimeException("other")))
        assertEquals(Outcome.FAILED, ScreenCaptureAutoRequestGate.outcomeOf(null))
    }

    /** Runs [block] with the English fallbacks of [ScreenCaptureMessages]. zh-CN: 使用 [ScreenCaptureMessages] 的英文后备文本运行 [block]. */
    private fun withoutApplicationContext(block: () -> Unit) {
        val field = GlobalAppContext::class.java.getDeclaredField("sApplicationContext").apply { isAccessible = true }
        val previous = field.get(null)
        field.set(null, null)
        try {
            block()
        } finally {
            field.set(null, previous)
        }
    }
}
