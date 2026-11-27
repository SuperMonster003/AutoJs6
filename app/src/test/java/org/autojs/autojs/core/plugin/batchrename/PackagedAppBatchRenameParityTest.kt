package org.autojs.autojs.core.plugin.batchrename

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.api.modules.files.BatchRename
import org.autojs.autojs.runtime.api.modules.files.BatchRenameBackend
import org.autojs.autojs.runtime.api.modules.files.BatchRenameHistoryArguments
import org.autojs.autojs.runtime.api.modules.files.BatchRenameJournalLimits
import org.autojs.autojs.runtime.api.modules.files.BatchRenameScriptCodes
import org.autojs.autojs.runtime.api.modules.files.BatchRenameScriptException
import org.autojs.autojs.runtime.api.modules.files.PackagedAppBatchRename
import org.autojs.autojs.util.RhinoUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mozilla.javascript.Context
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.io.File

/**
 * The `files.batchRename` history members of a packaged app answer as those of AutoJs6 with an empty rename journal and
 * check their arguments as AutoJs6 does (docs/inrt-slim/ROADMAP.md P6.26, Q216); the copies the packaged app part keeps in
 * main ([BatchRenameJournalLimits]) equal the journal's. The comparison needs the journal and [BatchRename], so it moves to
 * the app flavor tests with them.
 *
 * zh-CN: 打包应用中 `files.batchRename` 的历史成员与 AutoJs6 中改名日志为空时的结果相同, 参数检查也与 AutoJs6 相同 (docs/inrt-slim/ROADMAP.md
 * P6.26, Q216); 打包应用部分在 main 中保留的拷贝 ([BatchRenameJournalLimits]) 与日志的一致. 对照需要日志与 [BatchRename], 因此随它们移到 app
 * 风味的测试中.
 */
class PackagedAppBatchRenameParityTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var rhino: DifferentialRhino

    private lateinit var autoJs6: BatchRenameBackend

    private lateinit var packaged: BatchRenameBackend

    private val service by lazy {
        BatchRenameScriptService(
            executor = { BatchRenameExecutor(BatchRenameJournalStore(File(folder.root, "journal")), NoEnvironment, clock = { 1L }) },
            planner = { error("no plan is made here") },
        )
    }

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        autoJs6 = BatchRename(rhino.ktRuntime)
        packaged = PackagedAppBatchRename(rhino.ktRuntime)
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val runtime get() = rhino.ktRuntime

    private fun js(value: Any?): Any? = RhinoUtils.toJsValue(runtime.topLevelScope, value)

    private fun json(value: Any?): String {
        ScriptableObject.putProperty(rhino.ktScope.globalThis, "v", value)
        return Context.toString(rhino.evalKt("JSON.stringify(v)"))
    }

    /** `code | message` of the `BatchRenameError` [block] throws. zh-CN: [block] 抛出的 `BatchRenameError` 的 `code | message`. */
    private fun failure(block: () -> Any?): String {
        try {
            block()
        } catch (e: JavaScriptException) {
            val error = e.value as Scriptable
            return "${ScriptableObject.getProperty(error, "code")} | ${ScriptableObject.getProperty(error, "message")}"
        }
        fail("expected a BatchRenameError")
        throw AssertionError()
    }

    @Test
    fun historyMembersAnswerAsAnEmptyJournal() {
        val runtime = runtime
        assertEquals(json(js(service.history(Int.MAX_VALUE))), json(packaged.history(runtime, arrayOf())))
        assertEquals(json(js(service.history(5))), json(packaged.history(runtime, arrayOf(5))))
        assertEquals(js(service.deleteHistory(BATCH_ID)), packaged.deleteHistory(runtime, arrayOf(BATCH_ID)))
        assertEquals(js(service.clearHistory(null)), packaged.clearHistory(runtime, arrayOf()))
        assertEquals(js(service.clearHistory(BatchRenameSource.SCRIPT)), packaged.clearHistory(runtime, arrayOf(rhino.evalKt("({ source: 'script' })"))))
        val notKept = try {
            service.undo(BATCH_ID)
            null
        } catch (e: BatchRenameScriptException) {
            e
        }
        assertEquals(BatchRenameScriptCodes.UNDO_UNAVAILABLE, notKept?.code)
        assertEquals("${notKept?.code} | ${notKept?.message}", failure { packaged.undo(runtime, arrayOf(BATCH_ID)) })
        assertEquals(notKept?.message, BatchRenameHistoryArguments.notKept(BATCH_ID).message)
    }

    @Test
    fun historyMembersCheckTheArgumentsAsAutoJs6() {
        val runtime = runtime
        val function = rhino.evalKt("(function () {})")
        val cases: List<Pair<String, Array<Any?>>> = listOf(
            "history" to arrayOf(-1), "history" to arrayOf(1.5), "history" to arrayOf("x"), "history" to arrayOf(1, 2),
            "history" to arrayOf(function),
            "undo" to arrayOf(), "undo" to arrayOf("not a batch"), "undo" to arrayOf(rhino.evalKt("({ batchId: 3 })")), "undo" to arrayOf(1, 2),
            "deleteHistory" to arrayOf("b_x"), "deleteHistory" to arrayOf(), "deleteHistory" to arrayOf(rhino.evalKt("({})")),
            "clearHistory" to arrayOf("explorer"), "clearHistory" to arrayOf(rhino.evalKt("({ source: 'nope' })")),
            "clearHistory" to arrayOf(rhino.evalKt("({ source: 1 })")), "clearHistory" to arrayOf(1, 2),
            "isAvailable" to arrayOf(1),
        )
        cases.forEach { (name, args) ->
            val method = BatchRenameBackend::class.java.getMethod(name, ScriptRuntime::class.java, Array<Any?>::class.java)
            val expected = failure { invokeUnwrapped { method.invoke(autoJs6, runtime, args) } }
            val actual = failure { invokeUnwrapped { method.invoke(packaged, runtime, args) } }
            assertEquals("$name(${args.joinToString { Context.toString(it) }})", expected, actual)
        }
        assertTrue(cases.size >= 17)
    }

    @Test
    fun theCopiesInMainEqualTheJournal() {
        assertEquals(BatchRenameSource.entries.map { it.value }, BatchRenameJournalLimits.SOURCES)
        assertEquals(BatchRenameJournalStore.MAX_BATCHES, BatchRenameJournalLimits.MAX_BATCHES)
        assertEquals(BatchRenameJournalStore.RETENTION_CHOICES, BatchRenameJournalLimits.RETENTION_CHOICES)
    }

    private fun invokeUnwrapped(block: () -> Any?): Any? = try {
        block()
    } catch (e: java.lang.reflect.InvocationTargetException) {
        throw e.targetException
    }

    private object NoEnvironment : BatchRenameEnvironment {
        override fun moveToTrash(file: File): String? = null
        override fun restoreFromTrash(id: String, target: File): Boolean = false
        override fun relocateHistory(from: File, to: File) = Unit
        override fun notifyChanged(directories: Collection<File>) = Unit
    }

    private companion object {
        const val BATCH_ID = "b_0123456789abcdef0123456789abcdef"
    }

}
