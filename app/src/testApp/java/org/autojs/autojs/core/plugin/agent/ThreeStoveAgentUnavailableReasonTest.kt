package org.autojs.autojs.core.plugin.agent

import android.content.ContextWrapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Why a 3-Stove Agent connection could not be made (feedback-680 P3.2): the receiver's decision, the reply of an
 * ordered attach request, the `reason` beside PLUGIN_UNAVAILABLE in `ai.agent.status()`, and the global log line
 * of a plugin request that ended unhandled. The contract version stays 2.
 * zh-CN: 无法连接 3-Stove Agent 的原因 (feedback-680 P3.2): 接收器的判定, 有序连接请求的回复, `ai.agent.status()` 中与 PLUGIN_UNAVAILABLE
 * 并列的 `reason`, 以及插件请求未完成时的全局日志. 契约版本保持 2.
 */
class ThreeStoveAgentUnavailableReasonTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }

    @After
    fun cancelScope() = scope.cancel()

    @Test
    fun theReceiverDropsUnprovenUnauthorizedOrInvalidRequestsWithTheirReason() {
        assertEquals(ThreeStoveAgentUnavailableReason.REQUEST_DROPPED, ThreeStoveAgentUnavailableReason.ofRequest(false, false, false))
        assertEquals(ThreeStoveAgentUnavailableReason.NOT_TRUSTED, ThreeStoveAgentUnavailableReason.ofRequest(true, false, false))
        assertEquals(ThreeStoveAgentUnavailableReason.REQUEST_DROPPED, ThreeStoveAgentUnavailableReason.ofRequest(true, true, false))
        assertNull(ThreeStoveAgentUnavailableReason.ofRequest(true, true, true))
        // Script roots the host would not accept are answered before any connection work (issue #589).
        assertEquals(ThreeStoveAgentUnavailableReason.ROOTS_REJECTED, ThreeStoveAgentUnavailableReason.ofRequest(true, true, true, rootsAccepted = false))
        assertEquals(ThreeStoveAgentUnavailableReason.REQUEST_DROPPED, ThreeStoveAgentUnavailableReason.ofRequest(true, true, false, rootsAccepted = false))
        assertNull(ThreeStoveAgentUnavailableReason.ofRequest(true, true, true, rootsAccepted = true))
    }

    @Test
    fun aPublishedReasonCodeMapsBackToItsReason() {
        ThreeStoveAgentUnavailableReason.entries.forEach { assertEquals(it, ThreeStoveAgentUnavailableReason.ofCode(it.code)) }
        assertNull(ThreeStoveAgentUnavailableReason.ofCode(null))
        assertNull(ThreeStoveAgentUnavailableReason.ofCode("SOMETHING_NEW"))
    }

    @Test
    fun everyUnavailableStateHasAReasonAndUsableStatesHaveNone() {
        val expected = mapOf(
            ThreeStoveAgentUiState.NOT_INSTALLED to ThreeStoveAgentUnavailableReason.NOT_INSTALLED,
            ThreeStoveAgentUiState.APPLICATION_DISABLED to ThreeStoveAgentUnavailableReason.DISABLED,
            ThreeStoveAgentUiState.PLUGIN_DISABLED to ThreeStoveAgentUnavailableReason.DISABLED,
            ThreeStoveAgentUiState.AUTHORIZATION_REQUIRED to ThreeStoveAgentUnavailableReason.NOT_TRUSTED,
            ThreeStoveAgentUiState.TRUST_CONFIRMATION_REQUIRED to ThreeStoveAgentUnavailableReason.NOT_TRUSTED,
            ThreeStoveAgentUiState.ACTIVATION_REQUIRED to ThreeStoveAgentUnavailableReason.NOT_ACTIVATED,
            ThreeStoveAgentUiState.INCOMPATIBLE to ThreeStoveAgentUnavailableReason.INCOMPATIBLE,
            ThreeStoveAgentUiState.FAILED to ThreeStoveAgentUnavailableReason.NO_RESPONSE,
        )
        ThreeStoveAgentUiState.entries.forEach { state ->
            assertEquals(state.name, expected[state], ThreeStoveAgentUnavailableReason.of(state))
        }
        // The reasons are the contract's stable values, and each names its own next step.
        assertEquals(ThreeStoveAgentContract.UNAVAILABLE_REASONS, ThreeStoveAgentUnavailableReason.entries.map { it.code }.toSet())
        assertEquals(ThreeStoveAgentUnavailableReason.entries.size, ThreeStoveAgentUnavailableReason.entries.map { it.nextStep }.toSet().size)
        assertEquals(2, ThreeStoveAgentContract.CONTRACT_VERSION)
    }

    @Test
    fun anOrderedRequestIsAcceptedUnlessTheConnectionCannotGetPastTheState() {
        assertEquals(ThreeStoveAgentActions.ATTACH_REPLY_ACCEPTED, ThreeStoveAgentUnavailableReason.replyFor(ThreeStoveAgentUiState.AVAILABLE))
        // A stopped plugin is woken by the connection itself.
        assertEquals(ThreeStoveAgentActions.ATTACH_REPLY_ACCEPTED, ThreeStoveAgentUnavailableReason.replyFor(ThreeStoveAgentUiState.ACTIVATION_REQUIRED))
        assertEquals("DISABLED", ThreeStoveAgentUnavailableReason.replyFor(ThreeStoveAgentUiState.PLUGIN_DISABLED))
        assertEquals("NOT_TRUSTED", ThreeStoveAgentUnavailableReason.replyFor(ThreeStoveAgentUiState.AUTHORIZATION_REQUIRED))
    }

    @Test
    fun statusShowsTheReasonOnlyBesidePluginUnavailable() = runBlocking {
        val controller = controller()
        assertEquals("""{"state":"detached","queuedCount":0}""", controller.scriptRuns.status().toString())

        controller.markUnavailable(ThreeStoveAgentUnavailableReason.NOT_TRUSTED)
        assertEquals(
            """{"state":"detached","queuedCount":0,"errorCode":"PLUGIN_UNAVAILABLE","reason":"NOT_TRUSTED"}""",
            controller.scriptRuns.status().toString(),
        )

        controller.clearUnavailable()
        assertEquals("""{"state":"detached","queuedCount":0}""", controller.scriptRuns.status().toString())
    }

    @Test
    fun aFailedAttachReportsNoResponseAndALaterReasonKeepsTheFailedState() = runBlocking {
        val controller = controller(uid = { throw IllegalStateException("bind refused") })
        assertTrue(runCatching { controller.attach("{}") }.isFailure)
        assertEquals(
            """{"state":"failed","queuedCount":0,"errorCode":"PLUGIN_UNAVAILABLE","reason":"NO_RESPONSE"}""",
            controller.scriptRuns.status().toString(),
        )

        controller.markUnavailable(ThreeStoveAgentUnavailableReason.DISABLED)
        assertEquals("failed", controller.status.value.state)
        assertEquals("DISABLED", controller.status.value.reason)
        // Only a detached status is cleared; a failed attach stays visible until the next attempt.
        controller.clearUnavailable()
        assertEquals("DISABLED", controller.status.value.reason)
    }

    @Test
    fun aPluginRequestForADisabledPluginIsRecordedAndLogged() {
        val reported = Reported()
        val controller = controller()
        val owner = owner(controller, reported) { ThreeStoveAgentUiState.PLUGIN_DISABLED }

        owner.requestFromPlugin(null)

        assertEquals(listOf(ThreeStoveAgentUnavailableReason.DISABLED), reported.await(1))
        assertEquals("DISABLED", controller.status.value.reason)
        assertEquals(ThreeStoveAgentContract.ERROR_PLUGIN_UNAVAILABLE, controller.status.value.errorCode)
        assertEquals("detached", controller.status.value.state)
    }

    @Test
    fun aPluginRequestWhoseBindFailsIsLoggedAsNoResponse() {
        val reported = Reported()
        val controller = controller(uid = { throw IllegalStateException("bind refused") })
        val owner = owner(controller, reported) { ThreeStoveAgentUiState.AVAILABLE }

        owner.requestFromPlugin(null)

        assertEquals(listOf(ThreeStoveAgentUnavailableReason.NO_RESPONSE), reported.await(1))
        assertEquals("NO_RESPONSE", controller.status.value.reason)
        assertEquals("failed", controller.status.value.state)
    }

    @Test
    fun aDroppedRequestIsRecordedAndClearedOnceThePluginIsUsable() {
        val reported = Reported()
        val controller = controller()
        var state = ThreeStoveAgentUiState.AUTHORIZATION_REQUIRED
        val owner = owner(controller, reported) { state }

        owner.requestDropped(ThreeStoveAgentUnavailableReason.NOT_TRUSTED)
        assertEquals(listOf(ThreeStoveAgentUnavailableReason.NOT_TRUSTED), reported.await(1))
        assertEquals("NOT_TRUSTED", controller.status.value.reason)

        state = ThreeStoveAgentUiState.AVAILABLE
        owner.refresh()
        awaitCondition { controller.status.value.reason == null }
        assertNull(controller.status.value.errorCode)
        assertFalse(controller.scriptRuns.status().has("reason"))
    }

    private fun controller(uid: () -> Int = { 10_000 }) = ThreeStoveAgentLinkController(
        context, scope = scope, available = { true }, uid = uid,
    )

    private fun owner(controller: ThreeStoveAgentLinkController, reported: Reported, state: () -> ThreeStoveAgentUiState) =
        ThreeStoveAgentConnectionOwner(
            context, controller = controller, scope = scope,
            inspectPlugin = { ThreeStoveAgentInspection(state()) },
            observePluginChanges = false,
            readRootConfiguration = { "{}" },
            saveRootConfiguration = {},
            reportUnhandledRequest = reported::add,
        )

    private class Reported {
        private val values = CopyOnWriteArrayList<ThreeStoveAgentUnavailableReason>()
        private val latch = CountDownLatch(1)
        fun add(reason: ThreeStoveAgentUnavailableReason) {
            values.add(reason)
            latch.countDown()
        }
        fun await(count: Int): List<ThreeStoveAgentUnavailableReason> {
            assertTrue("no unhandled request was reported", latch.await(5, TimeUnit.SECONDS))
            awaitCondition { values.size >= count }
            return values.toList()
        }
    }

    private companion object {
        fun awaitCondition(condition: () -> Boolean) {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (!condition()) {
                assertTrue("condition not met in 5 s", System.nanoTime() < deadline)
                Thread.sleep(10)
            }
        }
    }
}
