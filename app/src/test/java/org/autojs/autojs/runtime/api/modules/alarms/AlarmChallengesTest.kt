package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPeer
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEventKeys
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId

/**
 * Host side of the dismiss challenges (3-Chime Alarm roadmap P9.4, appendix A 8): `DismissOptions` checked and sent in
 * the flat wire form, defaults left to the plugin, T29 patches merged over the stored group, the nested script form of
 * a snapshot, `Ringing.challenge`, the `dismiss` event with `by: 'challenge'`, and the `challenges` feature gate for
 * plugins 1.2.0 and older. Inputs are value trees as `AlarmCalls.tree` produces them (numbers are Double).
 *
 * zh-CN: 关闭挑战的宿主侧 (3-Chime Alarm 路线图 P9.4, 附录 A 第 8 节): `DismissOptions` 的校验与扁平线上形式, 默认值交给插件, T29 patch 与已存分组合并,
 * 快照的嵌套脚本形式, `Ringing.challenge`, 带 `by: 'challenge'` 的 `dismiss` 事件, 以及插件 1.2.0 及更早版本的 `challenges` 功能门.
 */
class AlarmChallengesTest {

    private val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> if (path.startsWith("/")) path else "/sdcard/Scripts/" + path.removePrefix("./") },
            fileSize = { null },
            deviceZone = { ZoneId.of("Asia/Shanghai") },
        )
    )

    private fun dismissWire(dismiss: Any?): Any? = options.add(mapOf("time" to "07:30", "dismiss" to dismiss)).wire[AlarmOptionKeys.DISMISS]

    // ---------------------------------------------------------------- options

    @Test
    fun everyGroupMapsToTheFlatWireForm() {
        val wire = options.add(
            mapOf(
                "time" to "06:00",
                "dismiss" to mapOf(
                    "challenge" to "script",
                    "math" to mapOf("difficulty" to 3.0, "count" to 5.0),
                    "shake" to mapOf("count" to 40.0),
                    "type" to mapOf("text" to "  I am awake  "),
                    "script" to mapOf("fallback" to "shake"),
                    "allowSnooze" to false,
                ),
                "autoSilenceMinutes" to 60.0,
            )
        ).wire
        assertEquals(
            linkedMapOf(
                AlarmOptionKeys.CHALLENGE to AlarmContract.CHALLENGE_SCRIPT,
                AlarmOptionKeys.MATH_DIFFICULTY to 3,
                AlarmOptionKeys.MATH_COUNT to 5,
                AlarmOptionKeys.SHAKE_COUNT to 40,
                AlarmOptionKeys.TYPE_TEXT to "  I am awake  ",
                AlarmOptionKeys.SCRIPT_FALLBACK to "shake",
                AlarmOptionKeys.ALLOW_SNOOZE to false,
            ),
            wire[AlarmOptionKeys.DISMISS],
        )
        assertEquals(60, wire[AlarmOptionKeys.AUTO_SILENCE_MINUTES])
        for (challenge in AlarmContract.CHALLENGES) {
            assertEquals(mapOf(AlarmOptionKeys.CHALLENGE to challenge), dismissWire(mapOf("challenge" to challenge)))
        }
    }

    @Test
    fun defaultsAreLeftToThePlugin() {
        // math 2 / 3, shake 30, a random sentence, fallback none, allowSnooze true and autoSilenceMinutes 30 are the
        // plugin's defaults (appendix A 8, T84): the host sends only what the script gave.
        assertEquals(mapOf(AlarmOptionKeys.CHALLENGE to "math"), dismissWire(mapOf("challenge" to "math", "math" to emptyMap<String, Any?>())))
        assertEquals(mapOf(AlarmOptionKeys.CHALLENGE to "type"), dismissWire(mapOf("challenge" to "type", "type" to mapOf("text" to null))))
        assertEquals(emptyMap<String, Any?>(), dismissWire(emptyMap<String, Any?>()))
        val wire = options.add(mapOf("time" to "06:00", "dismiss" to mapOf("challenge" to "shake"))).wire
        assertFalse("autoSilenceMinutes is not filled in", wire.containsKey(AlarmOptionKeys.AUTO_SILENCE_MINUTES))
        assertFalse("a null dismiss is left out of new options", options.add(mapOf("time" to "06:00", "dismiss" to null)).wire.containsKey(AlarmOptionKeys.DISMISS))
        // T310: the groups are accepted whatever the challenge, so a patch can prepare them and script.fallback can use them.
        assertEquals(
            mapOf(AlarmOptionKeys.CHALLENGE to "none", AlarmOptionKeys.SHAKE_COUNT to 10),
            dismissWire(mapOf("challenge" to "none", "shake" to mapOf("count" to 10.0))),
        )
    }

    @Test
    fun rangesChoicesAndUnknownKeys() {
        assertInvalid("dismiss.challenge must be 'none', 'math', 'shake', 'type', 'script', got \"puzzle\"") { dismissWire(mapOf("challenge" to "puzzle")) }
        assertInvalid("dismiss.math.difficulty must be 1 - 3, got 0") { dismissWire(mapOf("math" to mapOf("difficulty" to 0.0))) }
        assertInvalid("dismiss.math.difficulty must be 1 - 3, got 4") { dismissWire(mapOf("math" to mapOf("difficulty" to 4.0))) }
        assertInvalid("dismiss.math.difficulty must be an integer") { dismissWire(mapOf("math" to mapOf("difficulty" to 1.5))) }
        assertEquals(mapOf(AlarmOptionKeys.MATH_COUNT to AlarmLimits.MAX_MATH_COUNT), dismissWire(mapOf("math" to mapOf("count" to AlarmLimits.MAX_MATH_COUNT.toDouble()))))
        assertInvalid("dismiss.math.count must be 1 - ${AlarmLimits.MAX_MATH_COUNT}") { dismissWire(mapOf("math" to mapOf("count" to (AlarmLimits.MAX_MATH_COUNT + 1).toDouble()))) }
        assertInvalid("dismiss.math.count must be 1 - ${AlarmLimits.MAX_MATH_COUNT}, got 0") { dismissWire(mapOf("math" to mapOf("count" to 0.0))) }
        assertEquals(mapOf(AlarmOptionKeys.SHAKE_COUNT to AlarmLimits.MAX_SHAKE_COUNT), dismissWire(mapOf("shake" to mapOf("count" to AlarmLimits.MAX_SHAKE_COUNT.toDouble()))))
        assertInvalid("dismiss.shake.count must be 1 - ${AlarmLimits.MAX_SHAKE_COUNT}") { dismissWire(mapOf("shake" to mapOf("count" to (AlarmLimits.MAX_SHAKE_COUNT + 1).toDouble()))) }

        val longest = "a".repeat(AlarmLimits.MAX_TYPE_TEXT_CHARS)
        assertEquals(mapOf(AlarmOptionKeys.TYPE_TEXT to longest), dismissWire(mapOf("type" to mapOf("text" to longest))))
        assertCode(AlarmErrorCodes.LIMIT_EXCEEDED, "dismiss.type.text has ${AlarmLimits.MAX_TYPE_TEXT_CHARS + 1} characters") {
            dismissWire(mapOf("type" to mapOf("text" to longest + "a")))
        }
        assertInvalid("dismiss.type.text is empty") { dismissWire(mapOf("type" to mapOf("text" to " \t "))) }
        assertInvalid("dismiss.type.text must be a string") { dismissWire(mapOf("type" to mapOf("text" to 1.0))) }

        for (fallback in AlarmContract.CHALLENGE_FALLBACKS) {
            assertEquals(mapOf(AlarmOptionKeys.SCRIPT_FALLBACK to fallback), dismissWire(mapOf("script" to mapOf("fallback" to fallback))))
        }
        assertInvalid("dismiss.script.fallback must be 'none', 'math', 'shake', 'type', got \"script\"") { dismissWire(mapOf("script" to mapOf("fallback" to "script"))) }
        assertInvalid("dismiss.allowSnooze must be a boolean") { dismissWire(mapOf("allowSnooze" to "no")) }

        assertInvalid("unknown option dismiss.challange (known: challenge, math, shake, type, script, allowSnooze)") { dismissWire(mapOf("challange" to "math")) }
        assertInvalid("unknown option dismiss.math.level (known: difficulty, count)") { dismissWire(mapOf("math" to mapOf("level" to 2.0))) }
        assertInvalid("unknown option dismiss.script.onFail") { dismissWire(mapOf("script" to mapOf("onFail" to "math"))) }
        assertInvalid("dismiss must be an object") { dismissWire("math") }
        assertInvalid("dismiss.math must be an object") { dismissWire(mapOf("math" to 2.0)) }

        assertInvalid("autoSilenceMinutes must be ${AlarmLimits.MIN_AUTO_SILENCE_MINUTES} - ${AlarmLimits.MAX_AUTO_SILENCE_MINUTES}, got 61") {
            options.add(mapOf("time" to "06:00", "dismiss" to mapOf("challenge" to "math"), "autoSilenceMinutes" to 61.0))
        }
        assertInvalid("unknown option dismiss") { options.timer(60_000.0, mapOf("dismiss" to mapOf("challenge" to "math"))) }
    }

    @Test
    fun patchesMergeOverTheStoredGroup() {
        val stored = mapOf<String, Any?>(
            AlarmOptionKeys.HOUR to 6,
            AlarmOptionKeys.DISMISS to mapOf(
                AlarmOptionKeys.CHALLENGE to "math",
                AlarmOptionKeys.MATH_DIFFICULTY to 3,
                AlarmOptionKeys.MATH_COUNT to 5,
                AlarmOptionKeys.ALLOW_SNOOZE to false,
            ),
        )
        val snapshot = { stored }
        assertEquals(
            mapOf(AlarmOptionKeys.CHALLENGE to "math", AlarmOptionKeys.MATH_DIFFICULTY to 3, AlarmOptionKeys.MATH_COUNT to 8, AlarmOptionKeys.ALLOW_SNOOZE to false),
            options.patch(mapOf("dismiss" to mapOf("math" to mapOf("count" to 8.0))), snapshot).wire[AlarmOptionKeys.DISMISS],
        )
        assertEquals(
            "a switch of the challenge keeps the other groups for a later switch back",
            mapOf(
                AlarmOptionKeys.CHALLENGE to "script", AlarmOptionKeys.MATH_DIFFICULTY to 3, AlarmOptionKeys.MATH_COUNT to 5,
                AlarmOptionKeys.ALLOW_SNOOZE to false, AlarmOptionKeys.SCRIPT_FALLBACK to "math",
            ),
            options.patch(mapOf("dismiss" to mapOf("challenge" to "script", "script" to mapOf("fallback" to "math"))), snapshot).wire[AlarmOptionKeys.DISMISS],
        )
        assertEquals(
            "a null member goes back to the plugin default",
            mapOf(AlarmOptionKeys.CHALLENGE to "math", AlarmOptionKeys.MATH_COUNT to 5, AlarmOptionKeys.ALLOW_SNOOZE to false),
            options.patch(mapOf("dismiss" to mapOf("math" to mapOf("difficulty" to null))), snapshot).wire[AlarmOptionKeys.DISMISS],
        )
        val cleared = options.patch(mapOf("dismiss" to null), snapshot).wire
        assertTrue("dismiss: null clears the challenge", cleared.containsKey(AlarmOptionKeys.DISMISS) && cleared[AlarmOptionKeys.DISMISS] == null)
        assertEquals(
            mapOf(AlarmOptionKeys.CHALLENGE to "none", AlarmOptionKeys.MATH_DIFFICULTY to 3, AlarmOptionKeys.MATH_COUNT to 5, AlarmOptionKeys.ALLOW_SNOOZE to false),
            options.patch(mapOf("dismiss" to mapOf("challenge" to "none")), snapshot).wire[AlarmOptionKeys.DISMISS],
        )
        // preview takes the same options and never imports a file.
        assertEquals(mapOf(AlarmOptionKeys.CHALLENGE to "shake"), options.preview(mapOf("time" to "06:00", "dismiss" to mapOf("challenge" to "shake"))).wire[AlarmOptionKeys.DISMISS])
    }

    // ---------------------------------------------------------------- values and events

    @Test
    fun snapshotsReadTheDismissGroupInTheNestedForm() {
        val alarm = AlarmScriptValues.alarm(
            mapOf(
                AlarmOptionKeys.ID to "a1",
                AlarmOptionKeys.HOUR to 6,
                AlarmOptionKeys.MINUTE to 0,
                AlarmOptionKeys.AUTO_SILENCE_MINUTES to 30,
                AlarmOptionKeys.DISMISS to mapOf(
                    AlarmOptionKeys.CHALLENGE to "script",
                    AlarmOptionKeys.MATH_DIFFICULTY to 1,
                    AlarmOptionKeys.SHAKE_COUNT to 30,
                    AlarmOptionKeys.TYPE_TEXT to "good morning",
                    AlarmOptionKeys.SCRIPT_FALLBACK to "math",
                    AlarmOptionKeys.ALLOW_SNOOZE to true,
                ),
            )
        )
        assertEquals(
            linkedMapOf(
                "challenge" to "script",
                "math" to linkedMapOf("difficulty" to 1),
                "shake" to linkedMapOf("count" to 30),
                "type" to linkedMapOf("text" to "good morning"),
                "script" to linkedMapOf("fallback" to "math"),
                "allowSnooze" to true,
            ),
            alarm["dismiss"],
        )
        assertEquals(30, alarm["autoSilenceMinutes"])
        // The nested form goes back into update() unchanged.
        val stored = mapOf<String, Any?>(AlarmOptionKeys.DISMISS to emptyMap<String, Any?>())
        assertEquals(
            mapOf(
                AlarmOptionKeys.CHALLENGE to "script", AlarmOptionKeys.MATH_DIFFICULTY to 1, AlarmOptionKeys.SHAKE_COUNT to 30,
                AlarmOptionKeys.TYPE_TEXT to "good morning", AlarmOptionKeys.SCRIPT_FALLBACK to "math", AlarmOptionKeys.ALLOW_SNOOZE to true,
            ),
            options.patch(mapOf("dismiss" to alarm["dismiss"]), { stored }).wire[AlarmOptionKeys.DISMISS],
        )

        val plain = AlarmScriptValues.alarm(mapOf(AlarmOptionKeys.ID to "a2", AlarmOptionKeys.HOUR to 7, AlarmOptionKeys.MINUTE to 30))
        assertTrue(plain.containsKey("dismiss"))
        assertNull("an alarm without a challenge (or from plugin 1.2.0) reads dismiss: null", plain["dismiss"])
    }

    @Test
    fun ringingAndTheDismissEventCarryTheChallenge() {
        val ringing = AlarmScriptValues.ringing(
            mapOf("id" to "a1", "kind" to "alarm", "label" to null, "since" to 1L, "snoozed" to false, "snoozeCount" to 0, "challenge" to "shake")
        )
        assertEquals(listOf("id", "kind", "label", "since", "snoozed", "snoozeCount", "challenge"), ringing.keys.toList())
        assertEquals("shake", ringing["challenge"])
        val older = AlarmScriptValues.ringing(mapOf("id" to "a1", "kind" to "alarm", "since" to 1L, "snoozed" to false, "snoozeCount" to 0))
        assertTrue(older.containsKey("challenge"))
        assertNull("plugins before 1.3.0 leave challenge out: null", older["challenge"])

        val event = AlarmScriptValues.event(
            mapOf(
                AlarmEventKeys.TYPE to AlarmContract.EVENT_DISMISS,
                AlarmEventKeys.ALARM_ID to "a1",
                AlarmEventKeys.BY to AlarmContract.BY_CHALLENGE,
                AlarmEventKeys.CHALLENGE to "math",
            )
        )
        assertEquals("challenge", event["by"])
        assertEquals("math", event["challenge"])
        assertTrue(AlarmContract.BY_CHALLENGE in AlarmContract.BY_VALUES)
    }

    // ---------------------------------------------------------------- plugins before 1.3.0

    @Test
    fun pluginsWithoutChallengesRefuseTheOptionAndNameTheRelease() {
        val released = AlarmPeer.of(1, listOf(AlarmFeatures.ALARMS, AlarmFeatures.TIMERS, AlarmFeatures.STOPWATCH, AlarmFeatures.HOLIDAYS, AlarmFeatures.BEFORE_RING))
        for (dismiss in listOf<Map<String, Any?>>(mapOf("challenge" to "math"), mapOf("challenge" to "none"), emptyMap())) {
            val wire = options.add(mapOf("time" to "06:00", "dismiss" to dismiss)).wire
            val error = assertCode(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "\"challenges\"") { released.requireOptions(wire) }
            assertTrue(error.message!!.endsWith("update 3-Chime Alarm to 1.3.0 or later"))
        }
        // Alarms without dismiss, a patch clearing it and every other call keep working on 1.2.0.
        released.requireOptions(options.add(mapOf("time" to "06:00", "autoSilenceMinutes" to 45.0)).wire)
        released.requireOptions(mapOf(AlarmOptionKeys.DISMISS to null))
        released.requireEvents(AlarmContract.EVENTS)
        AlarmPeer.of(1, AlarmFeatures.ALL).requireOptions(options.add(mapOf("time" to "06:00", "dismiss" to mapOf("challenge" to "script"))).wire)
    }

    private fun assertInvalid(fragment: String, block: () -> Unit) = assertCode(AlarmErrorCodes.INVALID_OPTIONS, fragment, block)

    private fun assertCode(code: String, fragment: String, block: () -> Unit): AlarmPluginException {
        try {
            block()
        } catch (e: AlarmPluginException) {
            assertEquals(e.error.message, code, e.code)
            assertTrue("'${e.error.message}' should contain '$fragment'", e.error.message.contains(fragment))
            return e
        }
        fail("$code expected")
        throw AssertionError()
    }
}
