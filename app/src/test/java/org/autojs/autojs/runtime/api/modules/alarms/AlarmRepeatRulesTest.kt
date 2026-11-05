package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The `repeat` option of the `alarms` module (3-Chime Alarm roadmap P1.4, appendix A 4.3): RRULE strings, the weekday
 * shorthand and structured rules all become one canonical RRULE; unsupported parts fail with `INVALID_RULE` naming the part.
 */
class AlarmRepeatRulesTest {

    @Test
    fun weekdayShorthandUsesZeroForSundayAndBecomesAMondayFirstWeeklyRule() {
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", AlarmRepeatRules.normalize(listOf(1.0, 2.0, 3.0, 4.0, 5.0)))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,SU", AlarmRepeatRules.normalize(listOf(0.0, 1.0, 1.0)))
        assertEquals("FREQ=WEEKLY;BYDAY=SA,SU", AlarmRepeatRules.normalize(listOf(6, 0)))
        assertRule("weekday numbers are 0 (Sunday) to 6 (Saturday), got 7") { AlarmRepeatRules.normalize(listOf(1.0, 7.0)) }
        assertRule("got 1.5") { AlarmRepeatRules.normalize(listOf(1.5)) }
        assertRule("the weekday array is empty") { AlarmRepeatRules.normalize(emptyList<Any>()) }
    }

    @Test
    fun rruleStringsAreCanonicalized() {
        assertEquals("FREQ=MONTHLY;BYDAY=-1FR", AlarmRepeatRules.normalize("FREQ=MONTHLY;BYDAY=-1FR"))
        assertEquals("FREQ=MONTHLY;BYDAY=-1FR", AlarmRepeatRules.normalize("RRULE:byday=-1fr;freq=monthly"))
        assertEquals("FREQ=DAILY", AlarmRepeatRules.normalize("FREQ=DAILY;INTERVAL=1;WKST=MO"))
        assertEquals("FREQ=DAILY;INTERVAL=3", AlarmRepeatRules.normalize("FREQ=DAILY;INTERVAL=3"))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,WE,SU;WKST=SU", AlarmRepeatRules.normalize("FREQ=WEEKLY;BYDAY=SU,WE,MO,WE;WKST=SU"))
        assertEquals("FREQ=YEARLY;COUNT=5;BYMONTH=2,12;BYMONTHDAY=-1", AlarmRepeatRules.normalize("FREQ=YEARLY;BYMONTHDAY=-1;BYMONTH=12,2;COUNT=5"))
        assertEquals("FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1", AlarmRepeatRules.normalize("FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1"))
    }

    @Test
    fun unsupportedPartsAreNamed() {
        assertRule("BYHOUR is not supported") { AlarmRepeatRules.normalize("FREQ=DAILY;BYHOUR=7") }
        assertRule("FREQ=HOURLY is not supported") { AlarmRepeatRules.normalize("FREQ=HOURLY") }
        assertRule("only one RRULE line is supported") { AlarmRepeatRules.normalize("FREQ=DAILY\nEXDATE:20261104") }
        assertRule("EXDATE is not supported in the rule (use exclude)") { AlarmRepeatRules.normalize("EXDATE:20261104") }
        assertRule("RDATE is not supported") { AlarmRepeatRules.normalize("FREQ=DAILY;RDATE=20261104") }
        assertRule("DTSTART is not supported in the rule (use date for the first day)") { AlarmRepeatRules.normalize("DTSTART:20261104T061000") }
        assertRule("COUNT and UNTIL are exclusive") { AlarmRepeatRules.normalize("FREQ=DAILY;COUNT=3;UNTIL=20261231") }
        assertRule("BYDAY with an ordinal (\"2TU\") needs FREQ=MONTHLY or FREQ=YEARLY") { AlarmRepeatRules.normalize("FREQ=WEEKLY;BYDAY=2TU") }
        assertRule("BYMONTHDAY is not allowed with FREQ=WEEKLY") { AlarmRepeatRules.normalize("FREQ=WEEKLY;BYMONTHDAY=1") }
        assertRule("FREQ is required") { AlarmRepeatRules.normalize("BYDAY=MO") }
        assertRule("unknown part FOO") { AlarmRepeatRules.normalize("FREQ=DAILY;FOO=1") }
        assertRule("the rule is empty") { AlarmRepeatRules.normalize("  ") }
    }

    @Test
    fun structuredRulesBecomeTheSameStrings() {
        assertEquals("FREQ=DAILY;INTERVAL=3", AlarmRepeatRules.normalize(mapOf("freq" to "daily", "interval" to 3.0)))
        assertEquals("FREQ=MONTHLY;BYDAY=-1FR", AlarmRepeatRules.normalize(mapOf("freq" to "monthly", "byDay" to "-1FR")))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,FR", AlarmRepeatRules.normalize(mapOf("freq" to "weekly", "byDay" to listOf(5.0, 1.0))))
        assertEquals("FREQ=WEEKLY;BYDAY=TU;WKST=SU", AlarmRepeatRules.normalize(mapOf("freq" to "weekly", "byDay" to listOf("TU"), "weekStart" to 0.0)))
        assertEquals("FREQ=DAILY;UNTIL=20261231", AlarmRepeatRules.normalize(mapOf("freq" to "daily", "until" to "2026-12-31")))
        assertEquals("FREQ=YEARLY;BYMONTH=11;BYMONTHDAY=4", AlarmRepeatRules.normalize(mapOf("freq" to "yearly", "byMonth" to 11.0, "byMonthDay" to listOf(4.0))))
    }

    @Test
    fun structuredRulesRejectUnknownAndUnsupportedKeys() {
        assertCode(AlarmErrorCodes.INVALID_OPTIONS, "repeat: unknown key every") { AlarmRepeatRules.normalize(mapOf("freq" to "daily", "every" to 2.0)) }
        assertRule("BYHOUR is not supported") { AlarmRepeatRules.normalize(mapOf("freq" to "daily", "byHour" to 7.0)) }
        assertRule("repeat.interval must be an integer, got 1.5") { AlarmRepeatRules.normalize(mapOf("freq" to "daily", "interval" to 1.5)) }
        assertRule("repeat.byDay numbers are 0 (Sunday) to 6 (Saturday), got 9") { AlarmRepeatRules.normalize(mapOf("freq" to "weekly", "byDay" to 9.0)) }
        assertRule("repeat.weekStart must be 0 (Sunday) or 1 (Monday), got 3") { AlarmRepeatRules.normalize(mapOf("freq" to "weekly", "weekStart" to 3.0)) }
        assertCode(AlarmErrorCodes.INVALID_OPTIONS, "repeat must be an RRULE string") { AlarmRepeatRules.normalize(true) }
    }

    @Test
    fun partsSplitACanonicalRule() {
        assertEquals(mapOf("FREQ" to "MONTHLY", "BYDAY" to "-1FR"), AlarmRepeatRules.parts("FREQ=MONTHLY;BYDAY=-1FR"))
    }

    private fun assertRule(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.INVALID_RULE, fragment, block)

    private fun assertCode(code: String, fragment: String, block: () -> Unit) {
        try {
            block()
            fail("$code expected")
        } catch (e: AlarmPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$fragment'", e.error.message.contains(fragment))
        }
    }
}
