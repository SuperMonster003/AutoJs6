package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.lang.reflect.InvocationTargetException

/**
 * The `video` / `audio` members of a packaged app (P6.26, Q221): `version`, `tasks` and the processing methods, which need
 * the 3-Slate Studio plugin, throw `MediaStudioError` with `PACKAGED_APP_UNAVAILABLE` and the text of P6.10 whatever the
 * arguments, and their `Async` forms return a Promise rejected with it; `isAvailable()` answers `false` and `cancelAll()` 0,
 * after the argument checks of AutoJs6. `record` needs no plugin and is the one of AutoJs6 (device tests cover it).
 *
 * zh-CN: 打包应用中的 `video` / `audio` 成员 (P6.26, Q221): 需要 3-Slate Studio 插件的 `version`, `tasks` 与加工方法不论参数如何都抛出带
 * `PACKAGED_APP_UNAVAILABLE` 与 P6.10 文字的 `MediaStudioError`, 其 `Async` 形态返回以它拒绝的 Promise; `isAvailable()` 答 `false`,
 * `cancelAll()` 答 0, 参数检查与 AutoJs6 相同. `record` 不需要插件, 与 AutoJs6 相同 (由设备测试覆盖).
 */
class PackagedAppMediaStudioTest {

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

    private val global get() = rhino.ktScope.globalThis

    private fun backends() = listOf(Triple("video", VideoBackend::class.java, video as Any), Triple("audio", AudioBackend::class.java, audio as Any))

    private fun members(type: Class<*>): List<String> = type.methods.map { it.name }.filter { it != "getScriptProperties" }.sorted()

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

    @Test
    fun theBackendsHaveTheMembersOfTheModules() {
        assertEquals(VIDEO_MEMBERS.sorted(), members(VideoBackend::class.java))
        assertEquals(AUDIO_MEMBERS.sorted(), members(AudioBackend::class.java))
    }

    @Test
    fun membersThatNeedThePluginThrowTheMediaStudioErrorWithTheCode() {
        val errorClass = MediaStudioJsErrors.constructor(runtime)
        backends().forEach { (module, type, backend) ->
            members(type).filter { it !in ANSWERING && !it.endsWith("Async") }.forEach { name ->
                listOf(arrayOf<Any?>(), arrayOf<Any?>("x", 1, null, Undefined.instance)).forEach { args ->
                    val error = failure { invoke(type, backend, name, args) }
                    assertTrue("$module.$name", errorClass.hasInstance(error))
                    assertEquals("$module.$name", PackagedAppUnavailable.CODE, error.prop("code"))
                    assertEquals("$module.$name", PackagedAppUnavailable.message("$module.$name"), error.prop("message"))
                    assertEquals("$module.$name", null, error.prop("taskId"))
                }
            }
        }
    }

    @Test
    fun asyncFormsReturnAPromiseRejectedWithTheError() {
        ScriptableObject.putProperty(global, "MediaStudioError", MediaStudioJsErrors.constructor(runtime))
        rhino.evalKt("var out = [];")
        val expected = mutableListOf<String>()
        backends().forEach { (module, type, backend) ->
            members(type).filter { it.endsWith("Async") }.forEach { name ->
                ScriptableObject.putProperty(global, "p", invoke(type, backend, name, arrayOf("x", 1)))
                rhino.evalKt("p.then(function () { out.push('resolved'); }, function (e) { out.push([e instanceof MediaStudioError, e.code, e.message].join(' | ')); });")
                expected += "true | ${PackagedAppUnavailable.CODE} | ${PackagedAppUnavailable.message("$module.$name")}"
            }
        }
        assertEquals(15 + 7, expected.size)
        assertEquals(expected.joinToString("\n"), Context.toString(rhino.evalKt("out.join('\\n')")))
    }

    @Test
    fun stateQueriesAnswerWithoutFailing() {
        assertEquals(false, video.isAvailable(runtime, arrayOf()))
        assertEquals(false, audio.isAvailable(runtime, arrayOf()))
        assertEquals(0.0, video.cancelAll(runtime, arrayOf()))
        assertEquals(0.0, audio.cancelAll(runtime, arrayOf()))
    }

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

    @Test
    fun theModuleObjectsKeepTheirErrorClass() {
        listOf(video.scriptProperties, audio.scriptProperties).forEach { properties ->
            assertEquals(listOf("MediaStudioError"), properties.map { it.first })
            assertSame(MediaStudioJsErrors.constructor(runtime), properties.single().second)
        }
    }

    /** The text of P6.10, without an Android context: the default English; the code survives the way to the script. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("video.trim: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("video.trim") { null })
        val failure = PackagedAppMediaStudio.failure("audio.mix")
        assertEquals(PackagedAppUnavailable.CODE, failure.code)
        assertEquals(PackagedAppUnavailable.message("audio.mix"), failure.error.message)
        val error = MediaStudioJsErrors.toJs(runtime, failure) as Scriptable
        assertEquals(PackagedAppUnavailable.CODE, error.prop("code"))
    }

    private companion object {

        val ANSWERING = setOf("isAvailable", "cancelAll", "record")

        val PROCESSING_VIDEO = listOf(
            "probe", "trim", "concat", "speed", "transform", "overlay", "frames", "frame", "thumbnail", "toGif", "extractAudio",
            "removeAudio", "transcode", "compose", "burnSubtitles",
        )

        val PROCESSING_AUDIO = listOf("probe", "trim", "concat", "mix", "volume", "convert", "speed")

        val VIDEO_MEMBERS = listOf("isAvailable", "version", "record", "tasks", "cancelAll") + PROCESSING_VIDEO.flatMap { listOf(it, "${it}Async") }

        val AUDIO_MEMBERS = listOf("isAvailable", "version", "record", "tasks", "cancelAll") + PROCESSING_AUDIO.flatMap { listOf(it, "${it}Async") }

    }

}
