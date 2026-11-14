package org.autojs.plugin.debug.adapter.fake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeDebugAdapterFixtureTest {

    @Test
    fun scenariosRoundTripThroughTheirKeys() {
        FakeDebugAdapterScenario.entries.forEach { assertEquals(it, FakeDebugAdapterScenario.of(it.key)) }
        assertNull(FakeDebugAdapterScenario.of("missing"))
        assertNull(FakeDebugAdapterScenario.of(null))
    }

    @Test
    fun onlyTheWrongScenarioDeclaresAnotherContractVersion() {
        assertEquals(1, FakeDebugAdapterFixture.contractVersion(FakeDebugAdapterScenario.RELAY, 1))
        assertEquals(1, FakeDebugAdapterFixture.contractVersion(FakeDebugAdapterScenario.DEATH, 1))
        assertEquals(2, FakeDebugAdapterFixture.contractVersion(FakeDebugAdapterScenario.WRONG_CONTRACT_VERSION, 1))
    }

    @Test
    fun theEventLogRendersJsonAndKeepsTheNewestEvents() {
        val log = FakeEventLog(capacity = 2)
        log.add(FakeLoggedEvent("output", 1, 1, "rhino:3", 0, "{\"text\":\"a\"}"))
        log.add(FakeLoggedEvent("stopped", 1, 2, "rhino:3", 0, "{\"reason\":\"breakpoint\"}"))
        log.add(FakeLoggedEvent("tab\there \"quoted\"", null, 3, null, 4, null))
        assertEquals(3, log.count())
        assertEquals(listOf(2L, 3L), log.snapshot().map { it.sequence })
        assertEquals(
            "{\"total\":3,\"events\":[" +
                "{\"type\":\"stopped\",\"session\":1,\"sequence\":2,\"target\":\"rhino:3\",\"dropped\":0,\"body\":{\"reason\":\"breakpoint\"}}," +
                "{\"type\":\"tab\\there \\\"quoted\\\"\",\"session\":null,\"sequence\":3,\"target\":null,\"dropped\":4,\"body\":null}]}",
            log.toJson(),
        )
    }

    @Test
    fun longBodiesAreCutAndQuoted() {
        val log = FakeEventLog()
        log.add(FakeLoggedEvent("output", 1, 1, null, 0, "x".repeat(FakeDebugAdapterFixture.MAX_LOGGED_BODY_CHARS + 10)))
        val json = log.toJson()
        assertTrue(json.contains("\"body\":\"" + "x".repeat(FakeDebugAdapterFixture.MAX_LOGGED_BODY_CHARS) + "\"}"))
        assertEquals("\"\\u0001\"", FakeEventLog.quote("\u0001"))
    }
}
