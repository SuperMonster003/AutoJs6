package org.autojs.autojs.core.console

import android.text.Spanned
import android.text.style.ClickableSpan
import android.view.ContextThemeWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsActivity
import org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsEntry
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * docs/feedback-680/ROADMAP.md P2.5 (T8): the unreclaimed-runtime warning cites the Memory diagnostics entry path as a link.
 * zh-CN: docs/feedback-680/ROADMAP.md P2.5 (T8): "runtime 未被回收" 警告引用的 内存诊断 入口路径是一个链接.
 */
@RunWith(AndroidJUnit4::class)
class ConsoleViewMemoryDiagnosticsLinkDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun unreclaimedRuntimeWarningLinksToMemoryDiagnostics() {
        val context = ContextThemeWrapper(instrumentation.targetContext, R.style.EditorTheme)
        val path = MemoryDiagnosticsEntry.path(context)
        val message = context.getString(R.string.text_memory_runtime_not_reclaimed, "test-async.js", path)
        assertTrue("message cites the entry path", message.contains(path))

        val consoleView = AtomicReference<ConsoleView>()
        val content = AtomicReference<CharSequence>()
        instrumentation.runOnMainSync {
            // Stack frame links stay disabled: the diagnostics link does not depend on them.
            // zh-CN: 保持栈帧链接关闭: 诊断链接不依赖它.
            val view = ConsoleView(context)
            consoleView.set(view)
            content.set(view.createClickableContent(message))
        }

        val spanned = content.get() as Spanned
        val span = spanned.getSpans(0, spanned.length, ClickableSpan::class.java).single()
        assertEquals(message.indexOf(path), spanned.getSpanStart(span))
        assertEquals(message.indexOf(path) + path.length, spanned.getSpanEnd(span))

        val monitor = instrumentation.addMonitor(MemoryDiagnosticsActivity::class.java.name, null, false)
        try {
            instrumentation.runOnMainSync { span.onClick(consoleView.get()) }
            val activity = monitor.waitForActivityWithTimeout(10_000L)
            assertNotNull("Memory diagnostics page opened", activity)
            activity.finish()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun plainLinesStayUntouched() {
        val context = ContextThemeWrapper(instrumentation.targetContext, R.style.EditorTheme)
        val content = AtomicReference<CharSequence>()
        val line = "hello world"
        instrumentation.runOnMainSync { content.set(ConsoleView(context).createClickableContent(line)) }
        assertSame(line, content.get())
    }

}
