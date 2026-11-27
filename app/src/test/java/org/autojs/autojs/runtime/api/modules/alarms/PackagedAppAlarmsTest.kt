package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.lang.reflect.InvocationTargetException

/**
 * The `alarms` members of a packaged app (P6.26): the members that need the 3-Chime Alarm plugin throw `alarms.AlarmError`
 * with `PACKAGED_APP_UNAVAILABLE` and the text of P6.10, whatever the arguments; `isAvailable()` answers `false`,
 * `currentEvent()` null and `off()` undefined (Q220), after the argument checks of AutoJs6.
 *
 * zh-CN: 打包应用中的 `alarms` 成员 (P6.26): 需要 3-Chime Alarm 插件的成员不论参数如何都抛出带 `PACKAGED_APP_UNAVAILABLE` 与 P6.10 文字的
 * `alarms.AlarmError`; `isAvailable()` 答 `false`, `currentEvent()` 答 null, `off()` 答 undefined (Q220), 参数检查与 AutoJs6 相同.
 */
class PackagedAppAlarmsTest {

    private lateinit var rhino: DifferentialRhino

    private lateinit var packaged: PackagedAppAlarms

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        packaged = PackagedAppAlarms(rhino.ktRuntime)
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val runtime get() = rhino.ktRuntime

    private fun failure(block: () -> Any?): Scriptable {
        val thrown = try {
            block()
            null
        } catch (e: InvocationTargetException) {
            e.targetException
        } catch (e: Throwable) {
            e
        }
        assertTrue("expected a JavaScriptException, got $thrown", thrown is JavaScriptException)
        return (thrown as JavaScriptException).value as Scriptable
    }

    private fun Scriptable.prop(name: String): Any? = ScriptableObject.getProperty(this, name)

    @Test
    fun membersThatNeedThePluginThrowTheAlarmErrorWithTheCode() {
        val alarmError = AlarmsJsErrors.constructor(runtime)
        val members = AlarmsBackend::class.java.methods.map { it.name }.filter { it !in ANSWERING }.sorted()
        assertEquals(EXPECTED_FAILING.sorted(), members)
        members.forEach { name ->
            val method = AlarmsBackend::class.java.getMethod(name, ScriptRuntime::class.java, Array<Any?>::class.java)
            listOf(arrayOf<Any?>(), arrayOf<Any?>("x", 1, null, Undefined.instance)).forEach { args ->
                val error = failure { method.invoke(packaged, runtime, args) }
                assertTrue(name, alarmError.hasInstance(error))
                assertEquals(name, PackagedAppUnavailable.CODE, error.prop("code"))
                assertEquals(name, PackagedAppUnavailable.message("alarms.$name"), error.prop("message"))
                assertNull(name, error.prop("hint"))
            }
        }
    }

    /** The text of P6.10, without an Android context: the default English. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("alarms.add: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("alarms.add") { null })
        val failure = PackagedAppAlarms.failure("bind")
        assertEquals(PackagedAppUnavailable.CODE, failure.code)
        assertEquals(PackagedAppUnavailable.message("alarms.bind"), failure.error.message)
    }

    @Test
    fun stateQueriesAnswerWithoutFailing() {
        assertEquals(false, packaged.isAvailable(runtime, arrayOf()))
        assertNull(packaged.currentEvent(runtime, arrayOf()))
        listOf(arrayOf(), arrayOf<Any?>("ring"), arrayOf<Any?>("ring", null), arrayOf<Any?>(42, "x")).forEach {
            assertSame(Undefined.instance, packaged.off(runtime, it))
        }
    }

    /** The answering members check their arguments as the members of AutoJs6 do, before they answer. */
    @Test
    fun answeringMembersCheckTheArgumentsAsAutoJs6() {
        val host = Alarms(runtime)
        val cases = listOf<Pair<String, (AlarmsBackend) -> Any?>>(
            "isAvailable(1)" to { it.isAvailable(runtime, arrayOf(1)) },
            "currentEvent(1)" to { it.currentEvent(runtime, arrayOf(1)) },
            "off(1, 2, 3)" to { it.off(runtime, arrayOf(1, 2, 3)) },
        )
        cases.forEach { (call, invoke) ->
            val expected = failure { invoke(host) }
            val actual = failure { invoke(packaged) }
            assertEquals(call, expected.prop("code"), actual.prop("code"))
            assertEquals(call, expected.prop("message"), actual.prop("message"))
            assertNotEquals(call, PackagedAppUnavailable.CODE, actual.prop("code"))
        }
        assertFalse(ANSWERING.any { it in EXPECTED_FAILING })
    }

    private companion object {

        val ANSWERING = setOf("isAvailable", "off", "currentEvent")

        val EXPECTED_FAILING = listOf(
            "capabilities", "openPlugin", "add", "get", "list", "update", "remove", "setEnabled", "skipNext", "cancelSkip",
            "upcoming", "preview", "ringing", "dismiss", "snooze", "on", "once", "bind", "unbind", "bindings",
        )

    }

}
