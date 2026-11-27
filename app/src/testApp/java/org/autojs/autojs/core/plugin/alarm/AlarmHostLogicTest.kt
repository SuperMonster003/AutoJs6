package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEvent
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class AlarmHostLogicTest {

    private fun assertCode(code: String, block: () -> Unit): AlarmPluginException {
        try {
            block()
        } catch (e: AlarmPluginException) {
            assertEquals(code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    // ---------------------------------------------------------------- the three degraded codes

    @Test
    fun nothingAnsweringIsUnavailable() {
        val error = AlarmDegradation.classify(emptyList(), "no alarm plugin")
        assertEquals(AlarmErrorCodes.PLUGIN_UNAVAILABLE, error.code)
        assertEquals("no alarm plugin", error.message)
    }

    @Test
    fun nothingAuthorizedAndEnabledIsDisabled() {
        val candidates = listOf(
            AlarmDegradation.Candidate("p.one", usable = false, readable = true),
            AlarmDegradation.Candidate("p.two", usable = false, readable = false, detail = "boom"),
            AlarmDegradation.Candidate("p.one", usable = false, readable = true),
        )
        val error = AlarmDegradation.classify(candidates, "not selected")
        assertEquals(AlarmErrorCodes.PLUGIN_DISABLED, error.code)
        assertEquals("not selected (p.one, p.two)", error.message)
    }

    @Test
    fun anEnabledPluginOfAnotherContractOrHostIsIncompatible() {
        val unreadable = AlarmDegradation.classify(
            listOf(
                AlarmDegradation.Candidate("p.off", usable = false, readable = true),
                AlarmDegradation.Candidate("p.old", usable = true, readable = false, detail = "Unsupported alarm contract version: 0"),
            ),
            "not selected",
        )
        assertEquals(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, unreadable.code)
        assertTrue(unreadable.message, unreadable.message.startsWith("p.old does not answer alarm contract version 1"))
        assertTrue(unreadable.message.endsWith("Unsupported alarm contract version: 0"))

        val readable = AlarmDegradation.classify(listOf(AlarmDegradation.Candidate("p.new", usable = true, readable = true)), "variant mismatch")
        assertEquals(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, readable.code)
        assertEquals("variant mismatch", readable.message)
    }

    // ---------------------------------------------------------------- features

    @Test
    fun aMissingFeatureIsRefusedBeforeAnyTransaction() {
        val peer = AlarmPeer.of(1, listOf(AlarmFeatures.ALARMS, "teleport"))
        assertEquals(setOf(AlarmFeatures.ALARMS), peer.features)
        peer.requireFeature(AlarmFeatures.ALARMS)
        val error = assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { peer.requireFeature(AlarmFeatures.TIMERS) }
        assertTrue(error.message!!.contains("\"timers\""))
        assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { peer.requireOptions(mapOf(AlarmOptionKeys.HOLIDAYS to mapOf("region" to "CN"))) }
        assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { peer.requireOptions(mapOf(AlarmOptionKeys.DISMISS to mapOf("type" to "math"))) }
        // A patch clearing the option needs no feature.
        peer.requireOptions(mapOf(AlarmOptionKeys.HOLIDAYS to null, AlarmOptionKeys.DISMISS to null))
        peer.requireEvents(listOf("ring", "change"))
        assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { peer.requireEvents(listOf("beforeRing")) }

        val full = AlarmPeer.of(1, AlarmFeatures.ALL)
        full.requireOptions(mapOf(AlarmOptionKeys.HOLIDAYS to mapOf("region" to "CN"), AlarmOptionKeys.DISMISS to mapOf("type" to "math")))
        full.requireEvents(AlarmContract.EVENTS)
        assertTrue(AlarmPeer.of(0, null).features.isEmpty())
    }

    // ---------------------------------------------------------------- errors

    @Test
    fun answersAreCheckedForErrorsAndContractVersion() {
        assertCode(AlarmErrorCodes.INTERNAL) { AlarmAnswers.checkAnswer(null, "listAlarms") }
        val notFound = assertCode(AlarmErrorCodes.NOT_FOUND) {
            AlarmAnswers.checkAnswer(
                mapOf(AlarmContract.KEY_CONTRACT_VERSION to 1, AlarmContract.KEY_ERROR_CODE to "NOT_FOUND", AlarmContract.KEY_ERROR_MESSAGE to "no alarm a9"),
                "getAlarm",
            )
        }
        assertEquals("no alarm a9", notFound.error.message)
        assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { AlarmAnswers.checkAnswer(mapOf("alarms" to emptyList<Any>()), "listAlarms") }
        assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE) { AlarmAnswers.checkAnswer(mapOf(AlarmContract.KEY_CONTRACT_VERSION to 2), "listAlarms") }
        val ok = mapOf(AlarmContract.KEY_CONTRACT_VERSION to 1, "alarms" to emptyList<Any>())
        assertEquals(ok, AlarmAnswers.checkAnswer(ok, "listAlarms"))
    }

    @Test
    fun unknownCodesCollapseAndMessagesAreBounded() {
        val unknown = AlarmErrorMapper.normalize("WAT", "odd")
        assertEquals(AlarmErrorCodes.INTERNAL, unknown.code)
        assertEquals("unknown error code WAT: odd", unknown.message)
        assertEquals(AlarmErrorMapper.defaultMessage(AlarmErrorCodes.TIMEOUT), AlarmErrorMapper.normalize("TIMEOUT", " ").message)
        val long = AlarmErrorMapper.normalize(AlarmErrorCodes.IO_FAILED, "é".repeat(AlarmLimits.MAX_ERROR_MESSAGE_BYTES))
        assertTrue(long.message.toByteArray(Charsets.UTF_8).size <= AlarmLimits.MAX_ERROR_MESSAGE_BYTES)
        assertNull(AlarmAnswers.fromValues(mapOf("alarm" to null)))
        assertNull(AlarmAnswers.fromValues(null))
    }

    @Test
    fun throwablesMapByTypeAndEncodedCode() {
        fun code(t: Throwable, phase: AlarmErrorMapper.Phase = AlarmErrorMapper.Phase.CALL) = AlarmErrorMapper.fromThrowable(t, phase).code
        assertEquals(AlarmErrorCodes.SESSION_CLOSED, code(CancellationException("x")))
        assertEquals(AlarmErrorCodes.SESSION_CLOSED, code(InterruptedException()))
        assertEquals(AlarmErrorCodes.INVALID_OPTIONS, code(IllegalArgumentException("bad")))
        assertEquals(AlarmErrorCodes.LIMIT_EXCEEDED, code(IllegalArgumentException(AlarmErrorCodes.encode(AlarmErrorCodes.LIMIT_EXCEEDED, "too many"))))
        assertEquals(AlarmErrorCodes.PLUGIN_UNAVAILABLE, code(IllegalStateException("none"), AlarmErrorMapper.Phase.DISCOVERY))
        assertEquals(AlarmErrorCodes.INTERNAL, code(IllegalStateException("none")))
        assertEquals(AlarmErrorCodes.UNSUPPORTED, code(UnsupportedOperationException()))
        assertEquals(AlarmErrorCodes.IO_FAILED, code(FileNotFoundException("f")))
        assertEquals(AlarmErrorCodes.IO_FAILED, code(IOException("io")))
        assertEquals(AlarmErrorCodes.INTERNAL, code(RuntimeException("rt")))
        val kept = AlarmErrorMapper.failure(AlarmErrorCodes.NOT_FOUND, "gone")
        assertTrue(AlarmErrorMapper.wrap(kept, AlarmErrorMapper.Phase.LISTEN) === kept)
    }

    // ---------------------------------------------------------------- hint sync (T12)

    @Test
    fun hintsAreResentWhenTheTableOrTheBinderChanges() {
        val state = AlarmHintSyncState()
        val binder = Any()
        assertTrue(state.needsSync(binder, 0))
        state.synced(binder, 0)
        assertFalse(state.needsSync(binder, 0))
        assertTrue(state.needsSync(binder, 1))
        assertTrue(state.needsSync(Any(), 0))
        state.synced(binder, 1)
        assertFalse(state.needsSync(binder, 1))
        state.reset()
        assertTrue(state.needsSync(binder, 1))
    }

    // ---------------------------------------------------------------- live listeners (T13)

    private fun event(type: String) = AlarmEvent(type = type, kind = AlarmContract.KIND_ALARM, alarmId = "a1", occurrence = "a1@1", firedAt = 1L)

    @Test
    fun theRegistrationFollowsTheUnionAndEndsWithTheLastListener() {
        val registry = AlarmListenerRegistry()
        val received = ArrayList<String>()
        val (first, firstChange) = registry.add(linkedSetOf("ring")) { received += "first:${it.type}" }
        assertEquals(AlarmListenerRegistry.Change.REGISTER, firstChange)
        val (second, secondChange) = registry.add(linkedSetOf("dismiss", "ring")) { received += "second:${it.type}" }
        assertEquals(AlarmListenerRegistry.Change.UPDATE, secondChange)
        assertEquals(listOf("ring", "dismiss"), registry.events().toList())
        val (third, thirdChange) = registry.add(linkedSetOf("ring")) { throw IllegalStateException("sink failure") }
        assertEquals(AlarmListenerRegistry.Change.NONE, thirdChange)
        assertEquals(3, registry.size)

        assertEquals(3, registry.dispatch(event("ring")))
        assertEquals(1, registry.dispatch(event("dismiss")))
        assertEquals(0, registry.dispatch(event("snooze")))
        assertEquals(listOf("first:ring", "second:ring", "second:dismiss"), received)

        assertEquals(AlarmListenerRegistry.Change.NONE, registry.remove(third))
        assertEquals(AlarmListenerRegistry.Change.UPDATE, registry.remove(second))
        assertEquals(listOf("ring"), registry.events().toList())
        assertEquals(AlarmListenerRegistry.Change.NONE, registry.remove(second))
        assertEquals(AlarmListenerRegistry.Change.UNREGISTER, registry.remove(first))
        assertTrue(registry.events().isEmpty())
        assertEquals(0, registry.size)
    }

    // ---------------------------------------------------------------- script values

    @Test
    fun valuesBecomePlainScriptValues() {
        val plain = AlarmPlainValues.toPlain(
            linkedMapOf(
                "small" to 5L,
                "large" to 5_000_000_000L,
                "float" to 1.5f,
                "times" to longArrayOf(1L, 6_000_000_000L),
                "nested" to linkedMapOf("b" to 1L, "a" to listOf(2L, "x", null)),
                "flag" to true,
            ),
        )
        assertEquals(5, plain["small"])
        assertEquals(5.0e9, plain["large"])
        assertEquals(1.5, plain["float"])
        assertEquals(listOf(1, 6.0e9), plain["times"])
        @Suppress("UNCHECKED_CAST")
        val nested = plain["nested"] as Map<String, Any?>
        assertEquals(listOf("b", "a"), nested.keys.toList())
        assertEquals(listOf(2, "x", null), nested["a"])
        assertEquals(true, plain["flag"])
    }
}
