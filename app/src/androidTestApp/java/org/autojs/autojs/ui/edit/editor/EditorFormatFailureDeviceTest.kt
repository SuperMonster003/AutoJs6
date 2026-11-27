package org.autojs.autojs.ui.edit.editor

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineType
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * "Format code" in the built-in editor (feedback-680 P33.2 / P33.3): it works on the device under Rhino 2.0, keeps modern
 * syntax intact, and when it has to refuse, the text and the cursor stay as they were, the toast carries a reason and the
 * app log (the "Log" page) gets the full error.
 * zh-CN: 内置编辑器的 "格式化代码": 在设备上的 Rhino 2.0 下可用, 保持现代语法完整; 需要拒绝时文本与光标保持原样,
 * toast 带原因, 应用日志 ("日志" 页面) 记录完整错误.
 */
class EditorFormatFailureDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val originalPreferences = PREFERENCE_KEYS.associateWith { key ->
        Pref.get().let { if (it.contains(key)) it.getString(key, null) ?: "" else null }
    }
    private var activity: Activity? = null

    @After
    fun tearDown() {
        activity?.let { launched ->
            instrumentation.runOnMainSync { if (!launched.isDestroyed) launched.finishAndRemoveTask() }
            instrumentation.waitForIdleSync()
            SystemClock.sleep(ACTIVITY_FINISH_DELAY_MS)
        }
        activity = null
        val editor: SharedPreferences.Editor = Pref.get().edit()
        originalPreferences.forEach { (key, value) -> if (value != null) editor.putString(key, value) else editor.remove(key) }
        editor.commit()
        EditorFormatFailures.resetLastReportedText()
    }

    @Test
    fun formatsModernSyntaxOnTheDevice() {
        val input = "const n=1_000_000,big=10n;\nclass C{#x=1;get x(){return this.#x}}\n"
        val expected = listOf(
            "const n = 1_000_000,",
            "    big = 10n;",
            "class C {",
            "    #x = 1;",
            "    get x() {",
            "        return this.#x",
            "    }",
            "}",
        ).joinToString("\n")
        val file = createTempScriptFile("p33-format-ok", input)
        try {
            val editorView = launchReadyNativeEditor(file, input)
            EditorFormatFailures.resetLastReportedText()
            runOnMainSync { editorView.beautifyCode() }
            waitUntil("formatting should replace the text", FORMAT_TIMEOUT_MS) {
                runOnMainSync { editorView.editor.textSnapshot } == expected
            }
            assertEquals(null, EditorFormatFailures.lastReportedText)
        } finally {
            file.delete()
        }
    }

    @Test
    fun keepsTextAndCursorAndReportsTheReasonWhenFormattingFails() {
        // The bundled tokenizer splits an ES6 code point escape in an identifier, so the result would not parse.
        // zh-CN: 内置分词器会拆开标识符里的 ES6 码点转义, 格式化结果无法解析.
        val input = "var ${BACKSLASH}u{62}c = 1;\nlog(bc);\n"
        val file = createTempScriptFile("p33-format-fail", input)
        try {
            val editorView = launchReadyNativeEditor(file, input)
            runOnMainSync { editorView.editor.jumpTo(1, 3) }
            val selectionBefore = runOnMainSync { editorView.editor.selection }
            val logCountBefore = AutoJs.instance.globalConsole.snapshotLogEntries().size
            EditorFormatFailures.resetLastReportedText()

            runOnMainSync { editorView.beautifyCode() }
            waitUntil("a formatting failure should be reported", FORMAT_TIMEOUT_MS) {
                EditorFormatFailures.lastReportedText != null
            }

            val expectedToast = context.getString(
                R.string.text_failed_to_format_with_reason,
                context.getString(R.string.text_format_failure_output_invalid, 1),
            )
            assertEquals(expectedToast, EditorFormatFailures.lastReportedText)
            assertEquals(input, runOnMainSync { editorView.editor.textSnapshot })
            assertEquals(selectionBefore, runOnMainSync { editorView.editor.selection })
            assertFalse(runOnMainSync { editorView.isTextChanged })

            val newEntries = AutoJs.instance.globalConsole.snapshotLogEntries().drop(logCountBefore)
            assertTrue(
                "the app log should get the full error, got ${newEntries.map { it.content.toString().take(80) }}",
                newEntries.any { it.content.toString().startsWith(expectedToast) && it.content.contains("FormatException") },
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun reportsAceFormatterErrorsWithTheReason() {
        // The Ace editor plugin sends "Beautify failed: <error>" through EditorPluginCallback.onError
        // (autojs6_ace_bridge.js); other plugin errors are not formatting failures.
        // zh-CN: Ace 编辑器插件经 EditorPluginCallback.onError 发送 "Beautify failed: <错误>"; 其他插件错误不属于格式化失败.
        EditorFormatFailures.resetLastReportedText()
        assertFalse(runOnMainSync { EditorFormatFailures.reportAceError(context, "Editor load failed: timeout", null) })
        assertEquals(null, EditorFormatFailures.lastReportedText)

        val logCountBefore = AutoJs.instance.globalConsole.snapshotLogEntries().size
        val message = EditorFormatFailures.ACE_BEAUTIFY_ERROR_PREFIX + " TypeError: p33 is undefined"
        assertTrue(runOnMainSync { EditorFormatFailures.reportAceError(context, message, "at beautify (ext-beautify.js:1)") })

        val expectedToast = context.getString(R.string.text_failed_to_format_with_reason, "TypeError: p33 is undefined")
        assertEquals(expectedToast, EditorFormatFailures.lastReportedText)
        val newEntries = AutoJs.instance.globalConsole.snapshotLogEntries().drop(logCountBefore)
        assertTrue(
            "the app log should get the plugin's message and detail",
            newEntries.any { it.content.toString().startsWith(expectedToast) && it.content.contains("ext-beautify.js:1") },
        )
    }

    private fun launchReadyNativeEditor(file: File, expectedText: String): EditorView {
        EditorEnginePreferences.set(EditorEngineType.NATIVE)
        val intent = Intent(context, EditActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EditorView.EXTRA_PATH, file.absolutePath)
            .putExtra(EditorView.EXTRA_NAME, file.nameWithoutExtension)
        val monitor = instrumentation.addMonitor(EditActivity::class.java.name, null, false)
        try {
            context.startActivity(intent)
            activity = instrumentation.waitForMonitorWithTimeout(monitor, ACTIVITY_LAUNCH_TIMEOUT_MS)
            assertNotNull("EditActivity should launch for ${file.name}", activity)
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        instrumentation.waitForIdleSync()
        val editorView = runOnMainSync { activity!!.findViewById<EditorView>(R.id.editor_view) }
        assertNotNull(editorView)
        waitUntil("the Native editor should load the test file", DEFAULT_TIMEOUT_MS) {
            runOnMainSync {
                editorView.editor.engineType == EditorEngineType.NATIVE &&
                    editorView.editor.isReady &&
                    editorView.editor.textSnapshot == expectedText &&
                    !editorView.isTextChanged
            }
        }
        return editorView
    }

    private fun createTempScriptFile(prefix: String, text: String): File =
        File(context.cacheDir, "$prefix-${SystemClock.uptimeMillis()}.js").also { it.writeText(text) }

    private fun waitUntil(message: String, timeoutMillis: Long, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val result = try {
                condition()
            } catch (throwable: Throwable) {
                lastError = throwable
                false
            }
            if (result) {
                return
            }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        lastError?.let { throw AssertionError("$message: ${it.message}", it) }
        fail(message)
    }

    private fun <T> runOnMainSync(block: () -> T): T {
        val value = AtomicReference<T>()
        val error = AtomicReference<Throwable>()
        instrumentation.runOnMainSync {
            try {
                value.set(block())
            } catch (throwable: Throwable) {
                error.set(throwable)
            }
        }
        error.get()?.let { throw it }
        return value.get()
    }

    private companion object {
        val BACKSLASH = Char(92)
        val PREFERENCE_KEYS = listOf(
            EditorEnginePreferences.KEY_EDITOR_ENGINE,
            EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE,
        )
        const val DEFAULT_TIMEOUT_MS = 15_000L
        const val FORMAT_TIMEOUT_MS = 30_000L
        const val ACTIVITY_LAUNCH_TIMEOUT_MS = 45_000L
        const val ACTIVITY_FINISH_DELAY_MS = 500L
        const val POLL_INTERVAL_MS = 50L
    }
}
