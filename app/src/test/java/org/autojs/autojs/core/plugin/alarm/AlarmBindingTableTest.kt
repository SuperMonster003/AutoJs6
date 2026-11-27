package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.BindingHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AlarmBindingTableTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private fun binding(alarmId: String, script: String, vararg events: String, lead: Int? = null) =
        AlarmBinding.of(alarmId, script, events.toList().ifEmpty { null }, lead)

    private fun assertCode(code: String, block: () -> Unit) {
        try {
            block()
            fail("expected $code")
        } catch (e: AlarmPluginException) {
            assertEquals(code, e.code)
        }
    }

    @Test
    fun bindingValidationNormalizesEventsAndLead() {
        val plain = AlarmBinding.of(" a1 ", "/sdcard/s.js", null, null)
        assertEquals("a1", plain.alarmId)
        assertEquals(AlarmContract.DEFAULT_BINDING_EVENTS, plain.events)
        assertNull(plain.leadSeconds)

        val ordered = AlarmBinding.of("a1", "/s.js", listOf("change", "beforeRing", "ring"), null)
        assertEquals(listOf("beforeRing", "ring", "change"), ordered.events.toList())
        assertEquals(AlarmLimits.DEFAULT_LEAD_SECONDS, ordered.leadSeconds)

        assertEquals(15, AlarmBinding.of("a1", "/s.js", listOf("beforeRing"), 15).leadSeconds)
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("a1", "/s.js", listOf("beforeRing"), 14) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("a1", "/s.js", listOf("beforeRing"), 301) }
        // T32: a lead without the beforeRing event is refused instead of being ignored.
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("a1", "/s.js", listOf("ring"), 60) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("a1", "relative.js", null, null) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of(" ", "/s.js", null, null) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("a1", "/s.js", listOf("rang"), null) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS) { AlarmBinding.of("x".repeat(AlarmBinding.MAX_ID_CHARS + 1), "/s.js", null, null) }
    }

    @Test
    fun anAlarmTakesAtMostFiveScriptsAndARepeatedBindReplacesItsRow() {
        val table = AlarmBindingTable()
        repeat(AlarmLimits.MAX_BINDINGS_PER_ALARM) { assertNull(table.bind(binding("a1", "/s$it.js"))) }
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED) { table.bind(binding("a1", "/s9.js")) }
        val replaced = table.bind(binding("a1", "/s0.js", "ring", "dismiss"))
        assertEquals(binding("a1", "/s0.js"), replaced)
        assertEquals(AlarmLimits.MAX_BINDINGS_PER_ALARM, table.bindingsOf("a1").size)
        assertEquals(setOf("ring", "dismiss"), table.bindingsOf("a1").first().events)
        // Another alarm has its own limit.
        assertNull(table.bind(binding("a2", "/s9.js")))
        assertEquals(AlarmLimits.MAX_BINDINGS_PER_ALARM + 1, table.size)
    }

    @Test
    fun unbindAndRemoveAlarmsCleanTheTable() {
        val table = AlarmBindingTable()
        table.bind(binding("a1", "/x.js"))
        table.bind(binding("a1", "/y.js"))
        table.bind(binding("a2", "/x.js"))
        table.bind(binding("a3", "/z.js"))
        assertEquals(1, table.unbind("a1", "/x.js"))
        assertEquals(0, table.unbind("a1", "/x.js"))
        assertEquals(listOf("/y.js"), table.bindingsOf("a1").map { it.script })
        assertEquals(1, table.unbind("a1"))
        assertFalse("a1" in table.alarmIds())
        assertEquals(2, table.removeAlarms(listOf("a2", "a3", "a3", "unknown")))
        assertEquals(0, table.size)
        assertTrue(table.hints().isEmpty())
    }

    @Test
    fun hintsCarryTheEventUnionAndTheSmallestLead() {
        val table = AlarmBindingTable()
        table.bind(binding("a1", "/x.js", "ring"))
        table.bind(binding("a1", "/y.js", "beforeRing", "dismiss", lead = 120))
        table.bind(binding("a1", "/z.js", "beforeRing", lead = 30))
        table.bind(binding("a2", "/x.js", "change"))
        assertEquals(
            listOf(
                BindingHint("a1", linkedSetOf("beforeRing", "ring", "dismiss"), 30),
                BindingHint("a2", linkedSetOf("change"), null),
            ),
            table.hints(),
        )
    }

    @Test
    fun jsonRoundTripKeepsRowsAndDropsInvalidOnes() {
        val table = AlarmBindingTable()
        table.bind(binding("a1", "/x.js", "beforeRing", "ring", lead = 45))
        table.bind(binding("t1", "/y.js", "dismiss"))
        val restored = AlarmBindingTable.fromJson(table.toJson())
        assertEquals(table.all(), restored.all())

        val damaged = table.toJson().replace("/y.js", "y.js")
        assertEquals(listOf("a1"), AlarmBindingTable.fromJson(damaged).alarmIds().toList())
        assertEquals(0, AlarmBindingTable.fromJson("{").size)
        assertEquals(0, AlarmBindingTable.fromJson(null).size)
        assertEquals(0, AlarmBindingTable.fromJson("""{"version":2,"bindings":[]}""").size)
    }

    @Test
    fun theStorePersistsRaisesItsRevisionAndRestoresAFailedBind() {
        val file = File(temporary.root, "alarm/bindings.json")
        val store = AlarmBindingStore(file)
        assertEquals(0L, store.revision)
        val first = binding("a1", "/x.js")
        assertNull(store.bind(first))
        assertEquals(1L, store.revision)
        assertTrue(file.isFile)
        // An unchanged table neither writes nor raises the revision.
        assertEquals(first, store.bind(first))
        assertEquals(1L, store.revision)

        val reopened = AlarmBindingStore(file)
        assertEquals(listOf(first), reopened.all())

        val second = binding("a1", "/x.js", "dismiss")
        val previous = store.bind(second)
        store.restore(second, previous)
        assertEquals(listOf(first), store.bindingsOf("a1"))
        val fresh = binding("a2", "/y.js")
        store.restore(fresh, store.bind(fresh))
        assertTrue(store.bindingsOf("a2").isEmpty())

        val (hints, revision) = store.hintsWithRevision()
        assertEquals(listOf(BindingHint("a1", linkedSetOf("ring"), null)), hints)
        assertEquals(store.revision, revision)
        assertEquals(1, store.removeAlarms(listOf("a1")))
        assertEquals(0, store.removeAlarms(emptyList()))
        assertTrue(AlarmBindingStore(file).all().isEmpty())
    }

    @Test
    fun aFailedWriteKeepsMemoryAndFileTheSame() {
        val blocker = temporary.newFile("not-a-directory")
        val store = AlarmBindingStore(File(blocker, "bindings.json"))
        assertCode(AlarmErrorCodes.IO_FAILED) { store.bind(binding("a1", "/x.js")) }
        assertTrue(store.all().isEmpty())
        assertEquals(0L, store.revision)
    }
}
