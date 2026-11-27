package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime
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
 * The answering `video` / `audio` members of a packaged app (P6.26, Q221), `isAvailable()` and `cancelAll()`, check their
 * arguments as the members of AutoJs6 do, before they answer. The members of AutoJs6 are the plugin part, so the comparison
 * runs in the app flavor; the other rules of the packaged app are in `PackagedAppMediaStudioTest`.
 *
 * zh-CN: 打包应用中作答的 `video` / `audio` 成员 (P6.26, Q221) `isAvailable()` 与 `cancelAll()` 在作答之前按 AutoJs6 成员的方式检查参数. AutoJs6
 * 的成员属于插件部分, 所以对照在 app 风味中进行; 打包应用的其他规则在 `PackagedAppMediaStudioTest` 中.
 */
class PackagedAppMediaStudioParityTest {

    private lateinit var rhino: DifferentialRhino

    private lateinit var video: PackagedAppVideo

    private lateinit var audio: PackagedAppAudio

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        video = PackagedAppVideo(rhino.ktRuntime)
        audio = PackagedAppAudio(rhino.ktRuntime)
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val runtime get() = rhino.ktRuntime

    private fun invoke(type: Class<*>, backend: Any, name: String, args: Array<Any?>): Any? =
        type.getMethod(name, ScriptRuntime::class.java, Array<Any?>::class.java).invoke(backend, runtime, args)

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
        val pairs = listOf<Pair<Any, Any>>(Video(runtime) to video, Audio(runtime) to audio)
        pairs.forEach { (host, packaged) ->
            listOf("isAvailable", "cancelAll").forEach { name ->
                val type = if (host is VideoBackend) VideoBackend::class.java else AudioBackend::class.java
                val expected = failure { invoke(type, host, name, arrayOf(1)) }
                val actual = failure { invoke(type, packaged, name, arrayOf(1)) }
                assertEquals(name, expected.prop("code"), actual.prop("code"))
                assertEquals(name, expected.prop("message"), actual.prop("message"))
                assertNotEquals(name, PackagedAppUnavailable.CODE, actual.prop("code"))
            }
        }
    }

}
