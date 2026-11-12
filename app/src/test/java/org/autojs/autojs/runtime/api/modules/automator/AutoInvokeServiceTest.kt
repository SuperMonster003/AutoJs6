package org.autojs.autojs.runtime.api.modules.automator

import android.content.Context
import org.autojs.autojs.core.accessibility.AccessibilityBridge
import org.autojs.autojs.core.accessibility.AccessibilityNotificationObserver
import org.autojs.autojs.core.accessibility.AccessibilityService
import org.autojs.autojs.core.accessibility.window.WindowRootPolicy
import org.autojs.autojs.core.activity.ActivityInfoProvider
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.accessibility.AccessibilityConfig
import org.autojs.autojs.runtime.api.modules.RuntimeModulesFixture
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.tool.UiHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Every form of `auto(...)` makes sure the accessibility service runs (feedback-680 P16.7, Q103): `auto()`,
 * `auto(forceRestart)`, `auto(mode)` and `auto(mode, forceRestart)`. Before 6.8.1 `auto(mode)` only set the mode, so a
 * first line `auto("fast")` neither waited for the service nor stopped the script. The bridge of the runtime records the
 * calls with the mode in effect at the time: the mode is set first, and an unknown mode fails before the service is asked.
 *
 * zh-CN: auto(...) 的每种形式都确保无障碍服务运行 (feedback-680 P16.7, Q103): auto(), auto(forceRestart), auto(mode), auto(mode, forceRestart).
 * 6.8.1 之前 auto(mode) 只设置模式, 首行 auto("fast") 既不等待服务也不停止脚本. 运行时的 bridge 记录调用及当时的模式: 先设模式, 未知模式在询问服务之前报错.
 */
class AutoInvokeServiceTest {

    private lateinit var rhino: DifferentialRhino
    private lateinit var bridge: RecordingBridge

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        val runtime = rhino.ktRuntime
        RuntimeModulesFixture.prepareHost(runtime)
        bridge = RuntimeModulesFixture.allocate(RecordingBridge::class.java)
        RuntimeModulesFixture.setField(runtime, ScriptRuntime::class.java, "accessibilityBridge", bridge)
        RuntimeModulesFixture.mount(rhino, listOf("auto"))
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private fun callsOf(expression: String): List<String> {
        RuntimeModulesFixture.setField(bridge, AccessibilityBridge::class.java, "windowRootPolicy", WindowRootPolicy<Any>())
        calls.clear()
        val outcome = rhino.evalKt("(function () { try { $expression; return 'returned'; } catch (e) { return 'throws ' + e.name; } })()")
        return calls + outcome.toString()
    }

    @Test
    fun autoWithoutAModeEnsuresTheService() {
        assertEquals(listOf("ensure(false) NORMAL", "returned"), callsOf("auto()"))
        assertEquals(listOf("ensure(false) NORMAL", "returned"), callsOf("auto(null)"))
        assertEquals(listOf("ensure(false) NORMAL", "returned"), callsOf("auto(undefined)"))
        assertEquals(listOf("ensure(false) NORMAL", "returned"), callsOf("auto(false)"))
        assertEquals(listOf("ensure(true) NORMAL", "returned"), callsOf("auto(true)"))
    }

    @Test
    fun autoWithAModeAloneEnsuresTheServiceAfterSettingTheMode() {
        assertEquals(listOf("ensure(false) FAST", "returned"), callsOf("auto('fast')"))
        assertEquals(listOf("ensure(false) FAST", "returned"), callsOf("auto('FAST')"))
        assertEquals(listOf("ensure(false) NORMAL", "returned"), callsOf("auto('normal')"))
    }

    @Test
    fun autoWithAModeAndForceRestartIsUnchanged() {
        assertEquals(listOf("ensure(true) FAST", "returned"), callsOf("auto('fast', true)"))
        assertEquals(listOf("ensure(false) FAST", "returned"), callsOf("auto('fast', false)"))
    }

    @Test
    fun invalidArgumentsFailBeforeTheServiceIsAsked() {
        assertEquals(listOf("throws RangeError"), callsOf("auto('x')"))
        assertEquals(listOf("throws RangeError"), callsOf("auto('x', true)"))
        assertEquals(listOf("throws TypeError"), callsOf("auto(1)"))
        assertEquals(listOf("throws TypeError"), callsOf("auto('fast', 1)"))
    }

    /** The obsolete `Auto.invoke` (no longer mounted) behaves the same. zh-CN: 已不挂载的旧 Auto.invoke 行为相同. */
    @Test
    fun theObsoleteInvokeEnsuresTheServiceForAModeAlone() {
        RuntimeModulesFixture.setField(bridge, AccessibilityBridge::class.java, "windowRootPolicy", WindowRootPolicy<Any>())
        calls.clear()
        Auto(rhino.ktRuntime).invoke("fast")
        assertEquals(listOf("ensure(false) FAST"), calls.toList())
    }

    /**
     * A bridge made without its constructor (no context, config or UI handler on the JVM) that records the service calls.
     * zh-CN: 不经构造器创建的 bridge (JVM 上没有 context, config 与 UI handler), 记录服务调用.
     */
    class RecordingBridge private constructor(context: Context, config: AccessibilityConfig, uiHandler: UiHandler) : AccessibilityBridge(context, config, uiHandler) {

        override fun ensureServiceStarted(isForcibleRestart: Boolean) {
            calls += "ensure($isForcibleRestart) ${windowRootPolicy.mode}"
        }

        override fun awaitServiceAvailable(timeoutMillis: Long) = throw UnsupportedOperationException()

        override val service: AccessibilityService? get() = throw UnsupportedOperationException()

        override val infoProvider: ActivityInfoProvider get() = throw UnsupportedOperationException()

        override val notificationObserver: AccessibilityNotificationObserver get() = throw UnsupportedOperationException()

    }

    private companion object {
        val calls = mutableListOf<String>()
    }

}
