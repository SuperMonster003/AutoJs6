package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.PluginBindRefusedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/issues/ROADMAP.md P25, D24 / D29: an official plugin that the system would not let the host bind (a SecurityException
 * or a refused binding) shows the system's message and a localized hint, a plugin of another signer keeps the host's
 * generic permission text, and its refused binding stays a plain binding failure.
 *
 * zh-CN: docs/issues/ROADMAP.md P25, D24 / D29: 系统不允许宿主绑定的官方插件 (SecurityException 或绑定被拒绝) 显示系统的消息与本地化提示,
 * 其他签名者的插件保留宿主的通用权限文案, 其绑定被拒绝仍是普通的绑定失败.
 */
class PluginBindBlockedHintTest {

    private val component = "org.autojs.plugin.mcp.server/.McpServerService"
    private val generic = "Please make sure the plugin declares <uses-permission android:name=\"org.autojs.permission.PLUGIN\"/> and the Service uses this permission."
    private val systemText = "Not allowed to bind to service Intent { cmp=$component }"
    private val hint = "Allow the plugin to be started by other apps"

    /** The exception AidlPluginHost throws for a blocked binding. zh-CN: AidlPluginHost 为被拦截的绑定抛出的异常. */
    private fun hostException(cause: Throwable? = SecurityException(systemText)) =
        IllegalStateException("bindService SecurityException: $component. $generic", cause)

    @Test
    fun anOfficialPluginGetsTheSystemMessageAndTheHint() {
        val raw = hostException()
        val mapped = PluginErrorMapper.fromThrowable(raw)
        assertEquals(PluginErrorCode.BIND_SECURITY_EXCEPTION, mapped.code)

        val shown = PluginBindBlockedHint.localize(mapped, raw, PluginAuthorizedState.OFFICIAL) { hint }
        assertEquals("java.lang.SecurityException: $systemText", shown.message)
        assertEquals(hint, shown.recoverHint)
        assertFalse(shown.message!!.contains("Please make sure"))
        assertEquals(mapped.code, shown.code)
        assertEquals(mapped.causeClass, shown.causeClass)
    }

    @Test
    fun otherSignersKeepTheGenericText() {
        val raw = hostException()
        val mapped = PluginErrorMapper.fromThrowable(raw)
        listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED, PluginAuthorizedState.REQUIRED, null).forEach { state ->
            var asked = false
            val shown = PluginBindBlockedHint.localize(mapped, raw, state) { asked = true; hint }
            assertSame("$state", mapped, shown)
            assertFalse("$state: the hint is not even built", asked)
            assertFalse("$state", PluginBindBlockedHint.applies(state, mapped))
        }
        assertTrue(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, mapped))
        assertTrue(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, PluginErrorCode.BIND_SECURITY_EXCEPTION))
    }

    @Test
    fun otherFailuresOfAnOfficialPluginAreUnchanged() {
        val raw = IllegalStateException("bindService timed out: $component")
        val mapped = PluginErrorMapper.fromThrowable(raw)
        assertEquals(PluginErrorCode.HANDSHAKE_TIMEOUT, mapped.code)
        assertSame(mapped, PluginBindBlockedHint.localize(mapped, raw, PluginAuthorizedState.OFFICIAL) { hint })
        assertFalse(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, null as PluginError?))
        assertFalse(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, null as PluginErrorCode?))
    }

    @Test
    fun theSecurityExceptionIsFoundInTheCauseChain() {
        val security = SecurityException(systemText)
        // As a wrapper of the host exception, for example the wake retry of the drawer (issues-meizu, D26).
        val nested = IllegalStateException("Unable to enable plugin", IllegalStateException("retry failed", hostException(security)))
        assertSame(security, PluginBindBlockedHint.systemCause(nested))
        assertEquals(PluginErrorCode.BIND_SECURITY_EXCEPTION, PluginErrorMapper.fromThrowable(nested).code)
        val shown = PluginBindBlockedHint.localize(PluginErrorMapper.fromThrowable(nested), nested, PluginAuthorizedState.OFFICIAL) { hint }
        assertEquals("java.lang.SecurityException: $systemText", shown.message)
        // The exception itself.
        assertSame(security, PluginBindBlockedHint.systemCause(security))
        assertNull(PluginBindBlockedHint.systemCause(null))
        assertNull(PluginBindBlockedHint.systemCause(IllegalStateException("x", RuntimeException("y"))))
    }

    @Test
    fun aSecurityExceptionWithoutMessageIsShownByItsName() {
        val raw = hostException(SecurityException())
        assertEquals("java.lang.SecurityException", PluginBindBlockedHint.systemMessage(raw))
    }

    @Test
    fun aTextOnlyErrorLosesTheGenericAdvice() {
        // An error passed on as text, without the SecurityException.
        val raw = hostException(cause = null)
        val mapped = PluginErrorMapper.fromThrowable(raw)
        assertEquals(PluginErrorCode.BIND_SECURITY_EXCEPTION, mapped.code)
        assertEquals("bindService SecurityException: $component.", PluginBindBlockedHint.systemMessage(raw))
        val shown = PluginBindBlockedHint.localize(mapped, raw, PluginAuthorizedState.OFFICIAL) { hint }
        assertEquals("bindService SecurityException: $component.", shown.message)
        assertEquals(hint, shown.recoverHint)
        // Without the raw exception the mapped message stays.
        val withoutRaw = PluginBindBlockedHint.localize(mapped, null, PluginAuthorizedState.OFFICIAL) { hint }
        assertEquals(mapped.message, withoutRaw.message)
        assertEquals(hint, withoutRaw.recoverHint)
    }

    @Test
    fun theHintIsToldASecurityExceptionIsNotARefusal() {
        val raw = hostException()
        var told: Boolean? = null
        PluginBindBlockedHint.localize(PluginErrorMapper.fromThrowable(raw), raw, PluginAuthorizedState.OFFICIAL) { refused -> told = refused; hint }
        assertEquals(false, told)
    }

    /** The exception AidlPluginHost throws when bindService returns false. zh-CN: bindService 返回 false 时 AidlPluginHost 抛出的异常. */
    private fun refusedException() = PluginBindRefusedException("org.autojs.plugin.mcp.server", "bindService failed: $component. exported=true, permission=null")

    @Test
    fun aRefusedBindingOfAnOfficialPluginIsBlockedBySystem() {
        // D29: Flyme, and ColorOS for a plugin that is not running, refuse the binding without an exception.
        listOf(refusedException(), IllegalStateException("Unable to enable plugin", refusedException())).forEach { raw ->
            val mapped = PluginErrorMapper.fromThrowable(raw)
            assertEquals(PluginErrorCode.BIND_FAILED, mapped.code)
            assertTrue(mapped.bindRefused)
            assertTrue(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, mapped))

            var told: Boolean? = null
            val shown = PluginBindBlockedHint.localize(mapped, raw, PluginAuthorizedState.OFFICIAL) { refused -> told = refused; hint }
            assertEquals(true, told)
            assertEquals(hint, shown.recoverHint)
            // The host's own line stays, there is no system message to show.
            assertEquals(mapped.message, shown.message)
            assertEquals(PluginErrorCode.BIND_FAILED, shown.code)
            assertTrue(shown.bindRefused)
        }
    }

    @Test
    fun aRefusalPluginCenterRecommendsActivatingStillApplies() {
        // Plugin Center records a refused binding it recommends activating as ROM_FIRST_RUN_RESTRICTED_SUSPECTED.
        val raw = refusedException()
        val recommended = PluginErrorMapper.fromThrowable(raw).copy(code = PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED)
        assertTrue(recommended.bindRefused)
        assertTrue(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, recommended))
        assertTrue(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED, bindRefused = true))
        assertEquals(hint, PluginBindBlockedHint.localize(recommended, raw, PluginAuthorizedState.OFFICIAL) { hint }.recoverHint)
    }

    @Test
    fun aRefusedBindingOfAnotherSignerIsAPlainBindingFailure() {
        val raw = refusedException()
        val mapped = PluginErrorMapper.fromThrowable(raw)
        listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED, PluginAuthorizedState.REQUIRED, null).forEach { state ->
            var asked = false
            assertSame("$state", mapped, PluginBindBlockedHint.localize(mapped, raw, state) { asked = true; hint })
            assertFalse("$state", asked)
            assertFalse("$state", PluginBindBlockedHint.applies(state, mapped))
        }
    }

    @Test
    fun aBindingFailureThatWasNotRefusedIsUnchanged() {
        // The service returned a null binding: the plugin answered, the system did not refuse.
        val raw = IllegalStateException("service returned null binding: $component")
        val mapped = PluginErrorMapper.fromThrowable(raw)
        assertEquals(PluginErrorCode.BIND_FAILED, mapped.code)
        assertFalse(mapped.bindRefused)
        assertFalse(PluginBindBlockedHint.applies(PluginAuthorizedState.OFFICIAL, mapped))
        assertSame(mapped, PluginBindBlockedHint.localize(mapped, raw, PluginAuthorizedState.OFFICIAL) { hint })
    }
}
