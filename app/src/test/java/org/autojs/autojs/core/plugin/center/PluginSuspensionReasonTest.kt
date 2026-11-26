package org.autojs.autojs.core.plugin.center

import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/issues/ROADMAP.md P25, D25 / D29: the stored reason of a suspension and the row line it gives.
 *
 * zh-CN: docs/issues/ROADMAP.md P25, D25 / D29: 存储的挂起原因及其对应的列表行.
 */
class PluginSuspensionReasonTest {

    @Test
    fun theReasonSurvivesItsText() {
        val reason = PluginSuspensionReason(PluginErrorCode.BIND_SECURITY_EXCEPTION, "java.lang.SecurityException: Not allowed\nsecond line")
        assertEquals("BIND_SECURITY_EXCEPTION\njava.lang.SecurityException: Not allowed\nsecond line", reason.encode())
        assertEquals(reason, PluginSuspensionReason.decode(reason.encode()))
        // Without a message.
        val bare = PluginSuspensionReason(PluginErrorCode.HANDSHAKE_TIMEOUT, null)
        assertEquals(bare, PluginSuspensionReason.decode(bare.encode()))
        assertEquals(PluginSuspensionReason.UNKNOWN, PluginSuspensionReason.decode(PluginSuspensionReason.UNKNOWN.encode()))
    }

    @Test
    fun anUnknownCodeKeepsTheMessage() {
        // Written by a later host with a code this one does not have.
        assertEquals(PluginSuspensionReason(null, "message"), PluginSuspensionReason.decode("SOME_LATER_CODE\nmessage"))
        // Only a code, without the line break.
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, null), PluginSuspensionReason.decode("BIND_FAILED"))
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, null), PluginSuspensionReason.decode("BIND_FAILED\n  "))
        assertNull(PluginSuspensionReason.decode(""))
        assertNull(PluginSuspensionReason.decode(null))
    }

    @Test
    fun aRefusedBindingSurvivesItsText() {
        // D29: the refusal is a flag after the code name.
        val refused = PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "bindService failed: x", bindRefused = true)
        assertEquals("BIND_FAILED refused\nbindService failed: x", refused.encode())
        assertEquals(refused, PluginSuspensionReason.decode(refused.encode()))
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, null, bindRefused = true), PluginSuspensionReason.decode("BIND_FAILED refused"))
        // Unknown flags of a later host are ignored, an unknown code keeps the flag.
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "m"), PluginSuspensionReason.decode("BIND_FAILED later\nm"))
        assertEquals(PluginSuspensionReason(null, "m", bindRefused = true), PluginSuspensionReason.decode("SOME_LATER_CODE later refused\nm"))
        // A reason stored before D29 is not refused.
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "m"), PluginSuspensionReason.decode("BIND_FAILED\nm"))
    }

    @Test
    fun theLineNamesABlockedConnection() {
        val states = PluginAuthorizedState.values().toList() + null
        // A SecurityException is a blocked connection for any plugin, as before D29.
        states.forEach { state ->
            assertEquals("$state", R.string.text_plugin_suspended_connection_blocked, PluginSuspensionReason(PluginErrorCode.BIND_SECURITY_EXCEPTION, null).lineText(state))
        }
        PluginErrorCode.values().filter { it != PluginErrorCode.BIND_SECURITY_EXCEPTION }.forEach { code ->
            assertEquals("$code", R.string.text_plugin_suspended_unreachable, PluginSuspensionReason(code, "x").lineText(PluginAuthorizedState.OFFICIAL))
        }
        assertEquals(R.string.text_plugin_suspended_unreachable, PluginSuspensionReason.UNKNOWN.lineText(PluginAuthorizedState.OFFICIAL))
    }

    @Test
    fun aRefusedBindingIsBlockedForAnOfficialPluginOnly() {
        // D29: an official plugin the system refused to bind (Flyme, ColorOS), a third-party plugin could not be connected.
        val refused = PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "bindService failed: x", bindRefused = true)
        assertTrue(refused.isBlocked(PluginAuthorizedState.OFFICIAL))
        assertEquals(R.string.text_plugin_suspended_connection_blocked, refused.lineText(PluginAuthorizedState.OFFICIAL))
        listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED, PluginAuthorizedState.REQUIRED, null).forEach { state ->
            assertFalse("$state", refused.isBlocked(state))
            assertEquals("$state", R.string.text_plugin_suspended_unreachable, refused.lineText(state))
        }
        // A binding failure that was not a refusal stays "could not connect".
        assertFalse(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "service returned null binding").isBlocked(PluginAuthorizedState.OFFICIAL))
    }

    @Test
    fun theReasonOfAnErrorIsCut() {
        assertNull(PluginSuspensionReason.of(null))
        val long = "x".repeat(PluginSuspensionReason.MAX_MESSAGE_LENGTH + 10)
        val reason = PluginSuspensionReason.of(PluginError(PluginErrorCode.BIND_FAILED, long, recoverHint = "hint"))!!
        assertEquals(PluginErrorCode.BIND_FAILED, reason.code)
        assertEquals(PluginSuspensionReason.MAX_MESSAGE_LENGTH, reason.message!!.length)
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, null), PluginSuspensionReason.of(PluginError(PluginErrorCode.BIND_FAILED, "  ")))
        assertEquals(PluginSuspensionReason(PluginErrorCode.BIND_FAILED, null), PluginSuspensionReason.of(PluginError(PluginErrorCode.BIND_FAILED)))
        // The refusal is kept (D29).
        assertEquals(
            PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "m", bindRefused = true),
            PluginSuspensionReason.of(PluginError(PluginErrorCode.BIND_FAILED, "m", bindRefused = true)),
        )
    }
}
