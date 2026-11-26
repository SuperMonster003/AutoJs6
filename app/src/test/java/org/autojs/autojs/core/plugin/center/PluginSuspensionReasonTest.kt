package org.autojs.autojs.core.plugin.center

import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * docs/issues/ROADMAP.md P25, D25: the stored reason of a suspension and the row line it gives.
 *
 * zh-CN: docs/issues/ROADMAP.md P25, D25: 存储的挂起原因及其对应的列表行.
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
    fun theLineNamesABlockedConnection() {
        assertEquals(R.string.text_plugin_suspended_connection_blocked, PluginSuspensionReason(PluginErrorCode.BIND_SECURITY_EXCEPTION, null).lineText)
        PluginErrorCode.values().filter { it != PluginErrorCode.BIND_SECURITY_EXCEPTION }.forEach { code ->
            assertEquals("$code", R.string.text_plugin_suspended_unreachable, PluginSuspensionReason(code, "x").lineText)
        }
        assertEquals(R.string.text_plugin_suspended_unreachable, PluginSuspensionReason.UNKNOWN.lineText)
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
    }
}
