package org.autojs.autojs.runtime.api.modules.files

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.lang.reflect.InvocationTargetException

/**
 * The `files.batchRename` members of a packaged app (P6.26, Q216): the members that need the Batch Rename plugin throw
 * `BatchRenameError` with `PACKAGED_APP_UNAVAILABLE` and the text of P6.10 whatever the arguments, and their `Async` forms
 * return a Promise rejected with it; the history members answer as AutoJs6 does with an empty journal (`[]`,
 * `UNDO_UNAVAILABLE`, false, 0) and `isAvailable()` is false. `PackagedAppBatchRenameParityTest` holds the answers and the
 * argument checks against those of AutoJs6.
 *
 * zh-CN: 打包应用中的 `files.batchRename` 成员 (P6.26, Q216): 需要 Batch Rename 插件的成员不论参数如何都抛出带 `PACKAGED_APP_UNAVAILABLE` 与 P6.10
 * 文字的 `BatchRenameError`, 其 `Async` 形态返回以它拒绝的 Promise; 历史成员按 AutoJs6 中日志为空时的结果应答 (`[]`, `UNDO_UNAVAILABLE`, false, 0),
 * `isAvailable()` 为 false. 应答与参数检查同 AutoJs6 的对照见 `PackagedAppBatchRenameParityTest`.
 */
class PackagedAppBatchRenameTest {

    private lateinit var rhino: DifferentialRhino

    private lateinit var backend: PackagedAppBatchRename

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        backend = PackagedAppBatchRename(rhino.ktRuntime)
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val runtime get() = rhino.ktRuntime

    private val global get() = rhino.ktScope.globalThis

    private fun members(): List<String> = BatchRenameBackend::class.java.methods.map { it.name }.sorted()

    private fun call(name: String, vararg args: Any?): Any? = if (name == "invoke") {
        BatchRenameBackend::class.java.getMethod(name, Array<Any?>::class.java).invoke(backend, args)
    } else {
        BatchRenameBackend::class.java.getMethod(name, ScriptRuntime::class.java, Array<Any?>::class.java).invoke(backend, runtime, args)
    }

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

    private fun title(member: String) = when (member) {
        "invoke" -> "files.batchRename"
        "applyPlan" -> "files.batchRename.apply"
        else -> "files.batchRename.$member"
    }

    @Test
    fun theBackendHasTheMembersOfTheModule() {
        assertEquals(MEMBERS.sorted(), members())
    }

    @Test
    fun membersThatNeedThePluginThrowTheBatchRenameErrorWithTheCode() {
        val errorClass = BatchRenameJsErrors.constructor(runtime)
        NEEDS_PLUGIN.forEach { name ->
            listOf(arrayOf<Any?>(), arrayOf<Any?>("x", 1, null, Undefined.instance)).forEach { args ->
                val error = failure { call(name, *args) }
                assertTrue(name, errorClass.hasInstance(error))
                assertEquals(name, PackagedAppUnavailable.CODE, error.prop("code"))
                assertEquals(name, PackagedAppUnavailable.message(title(name)), error.prop("message"))
            }
        }
    }

    @Test
    fun asyncFormsThatNeedThePluginReturnAPromiseRejectedWithTheError() {
        ScriptableObject.putProperty(global, "BatchRenameError", BatchRenameJsErrors.constructor(runtime))
        rhino.evalKt("var out = [];")
        val names = members().filter { it.endsWith("Async") && it != "undoAsync" }
        names.forEach { name ->
            ScriptableObject.putProperty(global, "p", call(name, "x", 1))
            rhino.evalKt("p.then(function () { out.push('resolved'); }, function (e) { out.push([e instanceof BatchRenameError, e.code, e.message].join(' | ')); });")
        }
        assertEquals(5, names.size)
        val expected = names.joinToString("\n") { "true | ${PackagedAppUnavailable.CODE} | ${PackagedAppUnavailable.message(title(it))}" }
        assertEquals(expected, Context.toString(rhino.evalKt("out.join('\\n')")))
    }

    @Test
    fun historyMembersAnswerAsAnEmptyJournal() {
        assertEquals(false, call("isAvailable"))
        listOf(arrayOf<Any?>(), arrayOf<Any?>(null), arrayOf<Any?>(5)).forEach { args ->
            val history = call("history", *args)
            assertTrue(history is NativeArray)
            assertEquals(0L, (history as NativeArray).length)
        }
        assertEquals(false, call("deleteHistory", BATCH_ID))
        assertEquals(0, call("clearHistory"))
        assertEquals(0, call("clearHistory", rhino.evalKt("({ source: 'explorer' })")))
        val error = failure { call("undo", BATCH_ID) }
        assertEquals(BatchRenameScriptCodes.UNDO_UNAVAILABLE, error.prop("code"))
        assertEquals(BatchRenameHistoryArguments.notKept(BATCH_ID).message, error.prop("message"))
    }

    @Test
    fun undoAsyncRejectsWithTheUndoFailure() {
        rhino.evalKt("var out = [];")
        listOf<Any?>(BATCH_ID, "not a batch").forEach { target ->
            ScriptableObject.putProperty(global, "p", call("undoAsync", target))
            rhino.evalKt("p.then(function () { out.push('resolved'); }, function (e) { out.push(e.code + ' | ' + e.message); });")
        }
        val expected = listOf(
            "${BatchRenameScriptCodes.UNDO_UNAVAILABLE} | ${BatchRenameHistoryArguments.notKept(BATCH_ID).message}",
            "${BatchRenameScriptCodes.UNDO_UNAVAILABLE} | undo needs a batch ID or the result of apply, got \"not a batch\"",
        )
        assertEquals(expected.joinToString("\n"), Context.toString(rhino.evalKt("out.join('\\n')")))
    }

    /** The text of P6.10, without an Android context: the default English. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("files.batchRename.plan: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("files.batchRename.plan") { null })
        val failure = PackagedAppBatchRename.failure(null)
        assertEquals(PackagedAppUnavailable.CODE, failure.code)
        assertEquals(PackagedAppUnavailable.message("files.batchRename"), failure.message)
    }

    private companion object {

        const val BATCH_ID = "b_0123456789abcdef0123456789abcdef"

        val NEEDS_PLUGIN = listOf("invoke", "plan", "applyPlan", "preview", "presets", "importPresets")

        val MEMBERS = listOf(
            "invoke", "plan", "planAsync", "applyPlan", "applyAsync", "undo", "undoAsync", "history", "preview", "previewAsync",
            "presets", "presetsAsync", "importPresets", "importPresetsAsync", "deleteHistory", "clearHistory", "isAvailable",
        )

    }

}
