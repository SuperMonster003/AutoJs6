package org.autojs.autojs.core.plugin.debug

import org.autojs.autojs.core.debug.DebugError
import org.autojs.autojs.core.debug.DebugException
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * The mapping from debug core errors to contract error codes (3-Probe P2.2, T89).
 * zh-CN: 调试核心错误到契约错误码的对应 (3-Probe P2.2, T89).
 */
class DebugBrokerErrorsTest {

    @Test
    fun codesAreTheContractVocabularyPlusInternal() {
        assertEquals(C.DEBUG_ERRORS + C.ERROR_INTERNAL, DebugBrokerErrors.CODES)
    }

    @Test
    fun everyCoreErrorHasAContractCode() {
        val table = DebugBrokerErrors.table()
        assertEquals(DebugError.entries.toSet(), table.keys)
        table.forEach { (error, code) ->
            assertTrue("$error -> $code", code in C.DEBUG_ERRORS)
            assertNotEquals("$error must not fall back to internal", C.ERROR_INTERNAL, code)
            if (error != DebugError.NO_EXCEPTION) assertEquals("$error keeps its code", error.code, code)
        }
        // The contract says not_stopped where the core says no_exception. zh-CN: 核心的 no_exception 在契约里是 not_stopped.
        assertEquals(C.DEBUG_ERROR_NOT_STOPPED, table[DebugError.NO_EXCEPTION])
    }

    @Test
    fun theTableMatchesTheDocumentedRows() {
        val expected = mapOf(
            DebugError.ALREADY_CONTROLLED to C.DEBUG_ERROR_ALREADY_CONTROLLED,
            DebugError.NO_SUCH_TARGET to C.DEBUG_ERROR_NO_SUCH_TARGET,
            DebugError.NO_SUCH_THREAD to C.DEBUG_ERROR_NO_SUCH_THREAD,
            DebugError.NOT_STOPPED to C.DEBUG_ERROR_NOT_STOPPED,
            DebugError.NO_EXCEPTION to C.DEBUG_ERROR_NOT_STOPPED,
            DebugError.DETACHED to C.DEBUG_ERROR_DETACHED,
            DebugError.NO_SUCH_FRAME to C.DEBUG_ERROR_NO_SUCH_FRAME,
            DebugError.NO_SUCH_REFERENCE to C.DEBUG_ERROR_NO_SUCH_REFERENCE,
            DebugError.INVALID_ARGUMENTS to C.DEBUG_ERROR_INVALID_ARGUMENTS,
            DebugError.EVALUATION_FAILED to C.DEBUG_ERROR_EVALUATION_FAILED,
            DebugError.EVALUATION_TIMEOUT to C.DEBUG_ERROR_EVALUATION_TIMEOUT,
            DebugError.EVALUATION_SIDE_EFFECT to C.DEBUG_ERROR_EVALUATION_SIDE_EFFECT,
            DebugError.NO_SUCH_SOURCE to C.DEBUG_ERROR_NO_SUCH_SOURCE,
            DebugError.LAUNCH_FAILED to C.DEBUG_ERROR_LAUNCH_FAILED,
            DebugError.ENGINE_UNAVAILABLE to C.DEBUG_ERROR_ENGINE_UNAVAILABLE,
            DebugError.NOT_ATTACHABLE to C.DEBUG_ERROR_NOT_ATTACHABLE,
        )
        assertEquals(expected, DebugBrokerErrors.table())
    }

    @Test
    fun failuresKeepOrMapTheirCodes() {
        assertEquals(
            DebugBrokerErrors.Failure(C.DEBUG_ERROR_WAIT_TIMEOUT, "late"),
            DebugBrokerErrors.failureOf(DebugBrokerException(C.DEBUG_ERROR_WAIT_TIMEOUT, "late")),
        )
        assertEquals(C.ERROR_INTERNAL, DebugBrokerErrors.failureOf(DebugBrokerException("made_up")).code)
        assertEquals(C.DEBUG_ERROR_NOT_STOPPED, DebugBrokerErrors.failureOf(DebugException(DebugError.NO_EXCEPTION)).code)
        assertEquals(C.DEBUG_ERROR_NO_SUCH_FRAME, DebugBrokerErrors.failureOf(DebugException(DebugError.NO_SUCH_FRAME, "frame 3")).code)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, DebugBrokerErrors.failureOf(JSONException("bad")).code)
        assertEquals(C.DEBUG_ERROR_INVALID_ARGUMENTS, DebugBrokerErrors.failureOf(IllegalArgumentException("bad")).code)
        val internal = DebugBrokerErrors.failureOf(IllegalStateException("broken"))
        assertEquals(C.ERROR_INTERNAL, internal.code)
        assertEquals("IllegalStateException: broken", internal.message)
    }

    @Test
    fun messagesAreClipped() {
        val long = "错".repeat(C.MAX_ERROR_MESSAGE_BYTES)
        val failure = DebugBrokerErrors.failureOf(DebugBrokerException(C.DEBUG_ERROR_LAUNCH_FAILED, long))
        assertTrue(DebugBrokerText.utf8Length(failure.message) <= C.MAX_ERROR_MESSAGE_BYTES)
        assertTrue(long.startsWith(failure.message))
    }

}
