package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/issues/ROADMAP.md P25, D24: an official plugin that the system would not let the host bind shows the system's
 * message and a localized hint, a plugin of another signer keeps the host's generic permission text.
 *
 * zh-CN: docs/issues/ROADMAP.md P25, D24: 系统不允许宿主绑定的官方插件显示系统的消息与本地化提示, 其他签名者的插件保留宿主的通用权限文案.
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
}
