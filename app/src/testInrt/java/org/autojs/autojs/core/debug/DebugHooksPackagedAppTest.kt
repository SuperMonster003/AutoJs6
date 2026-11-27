package org.autojs.autojs.core.debug

import android.app.Application
import org.autojs.autojs.FlavorRegistrations
import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.runtime.api.modules.RuntimeModulesFixture
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.StringScriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import java.util.concurrent.atomic.AtomicInteger

/**
 * The debug hooks of the packaged app template (docs/inrt-slim/ROADMAP.md P6.19, D48): the template has no debug core and
 * registers nothing, so [DebugHooks] keeps [DebugHooks.PACKAGED_APP], whose hooks are empty: an execution starts at once (a
 * request in its config is dropped), child scripts are not marked, the target hooks leave a Context as it is, the
 * `debugging` module gets no target and the UI thread is never reported paused (a packaged app is never debugged,
 * 3-Probe D14).
 *
 * zh-CN: 打包应用模板的调试钩子 (docs/inrt-slim/ROADMAP.md P6.19, D48): 模板没有调试核心, 也不注册任何东西, 所以 [DebugHooks] 保持
 * [DebugHooks.PACKAGED_APP], 其钩子都为空: 执行立即启动 (配置中的请求被丢弃), 子脚本不被标记, 目标钩子不改动 Context, `debugging` 模块得不到目标,
 * 界面线程从不被报告为暂停 (打包应用从不被调试, 3-Probe D14).
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
class DebugHooksPackagedAppTest {

    private object Request : ScriptDebugRequest

    private object Target : ScriptDebugTarget

    private class Execution(private val config: ExecutionConfig) : ScriptExecution {
        private val source = StringScriptSource("hooks.js", "1")
        override fun getEngine(): ScriptEngine<out ScriptSource>? = null
        override fun getSource() = source
        override fun getListener(): ScriptExecutionListener? = null
        override fun getConfig() = config
        override fun getId() = 1
    }

    @Test
    fun thePackagedAppTemplateRegistersNoDebugger() {
        FlavorRegistrations.install(RuntimeModulesFixture.allocate(Application::class.java))
        assertSame(DebugHooks.PACKAGED_APP, DebugHooks.delegate)
    }

    @Test
    fun anExecutionStartsAtOnceAndARequestIsDropped() {
        val config = ExecutionConfig()
        config.debugRequest = Request
        val started = AtomicInteger()
        val result = DebugHooks.startExecution(Execution(config), {
            started.incrementAndGet()
            true
        }) { fail("notStarted is not called") }
        assertTrue(result)
        assertEquals(1, started.get())
        assertNull(config.debugRequest)
        assertFalse(DebugHooks.startExecution(Execution(ExecutionConfig()), { false }) { fail("notStarted is not called") })
    }

    @Test
    fun childScriptsAreNotMarked() {
        val config = ExecutionConfig()
        assertSame(config, DebugHooks.markChild(null, config))
        assertSame(config, DebugHooks.delegate.markChild(Target, config))
        assertSame(config, DebugHooks.markExternalChild("node-exec-1", config))
        assertSame(config, DebugHooks.markExternalChild(null, config))
        assertNull(config.debugRequest)
    }

    @Test
    fun theTargetHooksLeaveTheContextAsItIs() {
        val delegate = DebugHooks.delegate
        val cx = ContextFactory().enterContext()
        try {
            delegate.install(Target, cx)
            delegate.onBindingCleared(cx)
            delegate.threadLeft(Target, Thread.currentThread())
            delegate.onUnhandledRejection(cx, "rejected")
            delegate.observeInstructions(cx)
            delegate.consoleOutput(Target, 4, "a line")
            delegate.targetEnded(Target)
            DebugHooks.observeInstructions(cx)
            assertNull(cx.debugger)
            assertNull(cx.debuggerContextData)
        } finally {
            Context.exit()
        }
        assertNull(delegate.debuggee(Target))
        assertFalse(delegate.isUiThreadPaused)
        assertFalse(DebugHooks.isUiThreadPaused)
    }

}
