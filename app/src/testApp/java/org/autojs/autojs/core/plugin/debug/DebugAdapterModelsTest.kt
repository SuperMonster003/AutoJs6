package org.autojs.autojs.core.plugin.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * Listener config checks, status helpers and the rebind schedule of the session controller (3-Probe P2.2, T93).
 * zh-CN: 会话控制器的监听配置检查, 状态辅助与重绑计划 (3-Probe P2.2, T93).
 */
class DebugAdapterModelsTest {

    @Test
    fun aConfigWithoutValuesUsesTheSavedSettings() {
        assertNull(DebugAdapterConfig().validate())
        assertNull(DebugAdapterConfig(C.DEFAULT_DAP_PORT, C.DEFAULT_RELAY_PORT, C.BIND_SCOPE_LAN, true, "x".repeat(C.MAX_HOST_LABEL_CHARS), C.START_REASON_DEBUG_RUN).validate())
    }

    @Test
    fun badConfigsAreInvalid() {
        val bad = listOf(
            DebugAdapterConfig(dapPort = C.MIN_PORT - 1),
            DebugAdapterConfig(relayPort = C.MAX_PORT + 1),
            DebugAdapterConfig(dapPort = 9000, relayPort = 9000),
            DebugAdapterConfig(bindScope = "everywhere"),
            DebugAdapterConfig(hostLabel = "x".repeat(C.MAX_HOST_LABEL_CHARS + 1)),
            DebugAdapterConfig(startReason = "because"),
        )
        bad.forEach { config ->
            val problem = config.validate()
            assertEquals(config.toString(), C.ERROR_INVALID_CONFIG, problem?.code)
        }
    }

    @Test
    fun statusHelpers() {
        assertFalse(DebugAdapterStatus.stopped().isActive)
        assertTrue(DebugAdapterStatus.starting().isActive)
        val failed = DebugAdapterStatus.failed(C.ERROR_PORT_IN_USE, "错".repeat(C.MAX_ERROR_MESSAGE_BYTES))
        assertEquals(C.STATE_FAILED, failed.state)
        assertTrue(DebugBrokerText.utf8Length(failed.lastError!!) <= C.MAX_ERROR_MESSAGE_BYTES)
    }

    @Test
    fun rebindingWaitsOneThreeAndNineSeconds() {
        assertEquals(3, DebugAdapterRebindPolicy.MAX_ATTEMPTS)
        assertEquals(listOf(1_000L, 3_000L, 9_000L, null), (1..4).map(DebugAdapterRebindPolicy::delayForAttempt))
        assertNull(DebugAdapterRebindPolicy.delayForAttempt(0))
    }

}
