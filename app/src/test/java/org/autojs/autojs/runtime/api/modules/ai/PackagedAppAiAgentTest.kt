package org.autojs.autojs.runtime.api.modules.ai

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined

/**
 * The `ai.agent` members of a packaged app (docs/inrt-slim/ROADMAP.md P6.26, Q217): `run`, `create` and `get` throw
 * `{ code: "PACKAGED_APP_UNAVAILABLE", message }` with the text of P6.10 whatever the arguments, `list`, `catalog` and
 * `presets` return a Promise rejected with it, and `status()` is the snapshot of a detached link with that code. Through
 * the `ai.agent` object the script sees the error object itself, not an error of the old augment layer.
 *
 * zh-CN: 打包应用中的 `ai.agent` 成员 (docs/inrt-slim/ROADMAP.md P6.26, Q217): `run`, `create` 与 `get` 不论参数如何都抛出带 P6.10 文字的
 * `{ code: "PACKAGED_APP_UNAVAILABLE", message }`, `list`, `catalog` 与 `presets` 返回以它拒绝的 Promise, `status()` 是带该错误码的未连接链路快照.
 * 经 `ai.agent` 对象调用时脚本拿到的就是错误对象本身, 而不是旧 augment 层的错误.
 */
class PackagedAppAiAgentTest {

    private lateinit var rhino: DifferentialRhino

    private lateinit var backend: PackagedAppAiAgent

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        backend = PackagedAppAiAgent(rhino.ktRuntime)
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val runtime get() = rhino.ktRuntime

    private val global get() = rhino.ktScope.globalThis

    private fun call(name: String, vararg args: Any?): Any? = try {
        AiAgentBackend::class.java.getMethod(name, ScriptRuntime::class.java, Array<Any?>::class.java).invoke(backend, runtime, args)
    } catch (e: java.lang.reflect.InvocationTargetException) {
        throw e.targetException
    }

    private fun Scriptable.prop(name: String): Any? = ScriptableObject.getProperty(this, name)

    @Test
    fun theBackendHasTheMembersThatNeedThePlugin() {
        val members = AiAgentBackend::class.java.declaredMethods.map { it.name }.sorted()
        assertEquals(listOf("catalog", "create", "get", "list", "presets", "run", "status"), members)
    }

    @Test
    fun membersThatStartOrFindRunsThrowTheErrorObjectWithTheCode() {
        listOf("run", "create", "get").forEach { name ->
            listOf(arrayOf<Any?>(), arrayOf<Any?>("x", 1, null, Undefined.instance)).forEach { args ->
                val error = try {
                    call(name, *args)
                    fail("$name should throw")
                    throw AssertionError()
                } catch (e: JavaScriptException) {
                    e.value as Scriptable
                }
                assertEquals(name, PackagedAppUnavailable.CODE, error.prop("code"))
                assertEquals(name, PackagedAppUnavailable.message("ai.agent.$name"), error.prop("message"))
                assertEquals(name, false, ScriptableObject.hasProperty(error, "hint"))
            }
        }
    }

    @Test
    fun promiseMembersReturnAPromiseRejectedWithTheErrorObject() {
        rhino.evalKt("var out = [];")
        val names = listOf("list", "catalog", "presets")
        names.forEach { name ->
            ScriptableObject.putProperty(global, "p", call(name, "x", 1))
            rhino.evalKt("p.then(function () { out.push('resolved'); }, function (e) { out.push(e.code + ' | ' + e.message); });")
        }
        val expected = names.joinToString("\n") { "${PackagedAppUnavailable.CODE} | ${PackagedAppUnavailable.message("ai.agent.$it")}" }
        assertEquals(expected, Context.toString(rhino.evalKt("out.join('\\n')")))
    }

    @Test
    fun statusIsADetachedLinkWithTheCode() {
        ScriptableObject.putProperty(global, "s", call("status"))
        val expected = """{"state":"detached","queuedCount":0,"errorCode":"PACKAGED_APP_UNAVAILABLE","reason":"${PackagedAppUnavailable.message("ai.agent")}"}"""
        assertEquals(expected, Context.toString(rhino.evalKt("JSON.stringify(s)")))
        var thrown: Throwable? = null
        try {
            call("status", 1)
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue("status(1) should fail as in AutoJs6", thrown != null)
    }

    @Test
    fun theAgentObjectPassesTheErrorObjectToTheScript() {
        val agent = AiAgent(runtime) { backend }.createObject()
        ScriptableObject.putProperty(global, "agent", agent)
        val names = listOf("run", "create", "get")
        val out = names.joinToString("\n") { name ->
            Context.toString(rhino.evalKt("(function () { try { agent.$name('x'); return 'no error'; } catch (e) { return e.code + ' | ' + e.message; } })()"))
        }
        assertEquals(names.joinToString("\n") { "${PackagedAppUnavailable.CODE} | ${PackagedAppUnavailable.message("ai.agent.$it")}" }, out)
        assertEquals("detached | PACKAGED_APP_UNAVAILABLE", Context.toString(rhino.evalKt("var st = agent.status(); st.state + ' | ' + st.errorCode")))
        assertEquals("run,create,get,list,catalog,presets,status,result,context", Context.toString(rhino.evalKt("Object.keys(agent).join(',')")))
    }

    /** The text of P6.10, without an Android context: the default English. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("ai.agent.run: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("ai.agent.run") { null })
        assertEquals(PackagedAppUnavailable.message("ai.agent.run"), PackagedAppAiAgent.message("run"))
        assertEquals(PackagedAppUnavailable.message("ai.agent"), PackagedAppAiAgent.message(null))
    }

}
