package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.lang.reflect.InvocationTargetException

/**
 * The answering `alarms` members of a packaged app (P6.26, Q220), `isAvailable()`, `currentEvent()` and `off()`, check their
 * arguments as the members of AutoJs6 do, before they answer. The members of AutoJs6 are the plugin part, so the comparison
 * runs in the app flavor; the other rules of the packaged app are in `PackagedAppAlarmsTest`.
 *
 * zh-CN: 打包应用中作答的 `alarms` 成员 (P6.26, Q220) `isAvailable()`, `currentEvent()` 与 `off()` 在作答之前按 AutoJs6 成员的方式检查参数.
 * AutoJs6 的成员属于插件部分, 所以对照在 app 风味中进行; 打包应用的其他规则在 `PackagedAppAlarmsTest` 中.
 */
class PackagedAppAlarmsParityTest {

    private lateinit var rhino: DifferentialRhino

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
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

    /** The answering members check their arguments as the members of AutoJs6 do, before they answer. */
    @Test
    fun answeringMembersCheckTheArgumentsAsAutoJs6() {
        val host = Alarms(runtime)
        val packaged = PackagedAppAlarms(runtime)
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
    }

}
