package org.autojs.autojs.core.plugin

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.mcp.McpServerUiPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * [PluginAutoWake] wakes an official plugin whose binding threw a SecurityException and binds exactly once more
 * (docs/issues/ROADMAP.md D26), under the conditions and backoff of a refused binding; a third-party plugin is not woken.
 * Every test uses its own package name, since the wake backoff of [PluginAutoWake] is shared.
 * zh-CN: 官方插件的绑定抛出 SecurityException 时, [PluginAutoWake] 唤醒它并恰好再绑定一次 (D26), 条件与退避同被拒绝的绑定;
 * 第三方插件不唤醒. 每个用例使用自己的包名, 因为 [PluginAutoWake] 的唤醒退避是共享的.
 */
class PluginAutoWakeDeniedTest {

    private class FakeWaker(
        private val official: Boolean = true,
        private val eligible: Boolean = true,
        private val wakes: Boolean = true,
        private val mainThread: Boolean = false,
    ) : PluginAutoWake.Waker {
        val woken = mutableListOf<String>()
        val logs = mutableListOf<String>()

        override fun isEligible(packageName: String, defaultEnabled: Boolean) = eligible
        override fun isOfficial(packageName: String) = official
        override fun startWake(packageName: String): Boolean {
            woken += packageName
            return wakes
        }

        override fun isMainThread() = mainThread
        override fun log(message: String, warning: Boolean) {
            logs += message
        }
    }

    private val pauses = mutableListOf<Long>()
    private val binds = AtomicInteger()

    private fun denied(packageName: String) =
        PluginBindDeniedException(packageName, "bindService SecurityException: $packageName", SecurityException("Not allowed to bind to service"))

    /** A binding that throws [failures] denied errors before it holds. zh-CN: 先抛出 [failures] 次被拒错误后才成功的绑定. */
    private fun binding(packageName: String, failures: Int): () -> String = {
        if (binds.incrementAndGet() <= failures) throw denied(packageName)
        "proxy"
    }

    private fun retry(waker: FakeWaker, packageName: String, failures: Int): String = runBlocking {
        val bind = binding(packageName, failures)
        PluginAutoWake.retryRefusedBind(waker, packageName, true, { pauses += it }) { bind() }
    }

    @Test
    fun anOfficialPluginIsWokenAndTheSecondBindingHolds() {
        val pkg = "org.autojs.plugin.denied.rebind"
        val waker = FakeWaker()
        assertEquals("proxy", retry(waker, pkg, failures = 1))
        assertEquals(listOf(pkg), waker.woken)
        assertEquals(2, binds.get())
        assertEquals(listOf(PluginWakePolicy.DENIED_RETRY_DELAY_MS), pauses)
        assertEquals(1, PluginAutoWake.wakesStartedFor(pkg))
        assertTrue(waker.logs.single().endsWith("(SecurityException)"))
    }

    @Test
    fun aBindingStillDeniedAfterTheWakeReachesTheCallerAsBindBlocked() {
        val pkg = "org.autojs.plugin.denied.still"
        val waker = FakeWaker()
        val error = assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = Int.MAX_VALUE) }
        assertTrue(error.cause is SecurityException)
        // The drawer and the Plugin Center then show "connection blocked by the system". zh-CN: 抽屉与插件中心随后提示 "连接被系统拦截".
        assertTrue(McpServerUiPolicy.bindBlocked(IllegalStateException("start failed", error)))
        assertEquals("binding $pkg was still refused after the wake", waker.logs.last())
    }

    @Test
    fun aDeniedBindingIsRetriedExactlyOnce() {
        val pkg = "org.autojs.plugin.denied.once"
        val waker = FakeWaker()
        assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = Int.MAX_VALUE) }
        assertEquals(2, binds.get())
        assertEquals(1, waker.woken.size)
        assertEquals(1, pauses.size)
    }

    @Test
    fun aThirdPartyPluginIsNotWoken() {
        val pkg = "com.example.thirdparty.denied"
        val waker = FakeWaker(official = false)
        val error = assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = 1) }
        assertTrue(error.cause is SecurityException)
        assertEquals(1, binds.get())
        assertTrue(waker.woken.isEmpty())
        assertTrue(pauses.isEmpty())
    }

    @Test
    fun aRefusedBindingStillFollowsTheWholeSchedule() {
        val pkg = "com.example.thirdparty.refused"
        val waker = FakeWaker(official = false)
        val error = assertThrows(PluginBindRefusedException::class.java) {
            runBlocking {
                PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) {
                    binds.incrementAndGet()
                    throw PluginBindRefusedException(pkg, "bindService failed: $pkg")
                }
            }
        }
        assertEquals(pkg, error.packageName)
        assertEquals(listOf(pkg), waker.woken)
        // The first binding, the one before the wake, then one per pause. zh-CN: 首次绑定, 唤醒前一次, 之后每次等待一次.
        assertEquals(2 + PluginWakePolicy.RETRY_DELAYS_MS.size, binds.get())
        assertEquals(PluginWakePolicy.RETRY_DELAYS_MS.toList(), pauses)
    }

    @Test
    fun aWakeThatDidNotHelpBacksOffTheNextOnDemandCall() {
        val pkg = "org.autojs.plugin.denied.backoff"
        val waker = FakeWaker()
        assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = Int.MAX_VALUE) }
        binds.set(0)
        assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = Int.MAX_VALUE) }
        assertEquals(1, binds.get())
        assertEquals(1, waker.woken.size)
        // A later call the user asked for is not backed off. zh-CN: 之后用户主动发起的调用不受退避限制.
        binds.set(0)
        val bind = binding(pkg, failures = 1)
        val result = laterUserAction {
            runBlocking {
                withContext(PluginAutoWake.UserRequest) {
                    PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) { bind() }
                }
            }
        }
        assertEquals("proxy", result)
        assertEquals(2, waker.woken.size)
    }

    @Test
    fun oneUserActionThatBindsTwiceWakesOnce() {
        // The plugin selection discovers the plugins once more after a failure, so a tap on the drawer switch binds twice.
        // zh-CN: 插件选择在失败后会重新发现一次插件, 因此点按抽屉开关会绑定两次.
        val pkg = "org.autojs.plugin.denied.action"
        val waker = FakeWaker()
        repeat(2) {
            assertThrows(PluginBindDeniedException::class.java) {
                runBlocking {
                    withContext(PluginAutoWake.UserRequest) {
                        PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) { binding(pkg, Int.MAX_VALUE)() }
                    }
                }
            }
        }
        assertEquals(listOf(pkg), waker.woken)
        // Two bindings in the first call (before and after the wake), one in the second. zh-CN: 第一次调用两次绑定 (唤醒前后), 第二次一次.
        assertEquals(3, binds.get())
        assertEquals(listOf(PluginWakePolicy.DENIED_RETRY_DELAY_MS), pauses)
    }

    /** Runs [block] as if [PluginWakePolicy.DENIED_REPEAT_WINDOW_MS] had passed. zh-CN: 如同已过 [PluginWakePolicy.DENIED_REPEAT_WINDOW_MS] 一样运行 [block]. */
    private fun <T> laterUserAction(block: () -> T): T {
        PluginAutoWake.deniedRepeatWindowMs = 0L
        try {
            return block()
        } finally {
            PluginAutoWake.deniedRepeatWindowMs = PluginWakePolicy.DENIED_REPEAT_WINDOW_MS
        }
    }

    @Test
    fun theUserRequestScopeWakesAPluginThatIsNotEnabledYet() {
        val pkg = "org.autojs.plugin.denied.user"
        val waker = FakeWaker(eligible = false)
        assertThrows(PluginBindDeniedException::class.java) { retry(waker, pkg, failures = 1) }
        assertTrue(waker.woken.isEmpty())
        binds.set(0)
        val bind = binding(pkg, failures = 1)
        val result = runBlocking {
            withContext(PluginAutoWake.UserRequest) {
                PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) { bind() }
            }
        }
        assertEquals("proxy", result)
        assertEquals(listOf(pkg), waker.woken)
    }

    @Test
    fun theOffScopeNeverWakes() {
        val pkg = "org.autojs.plugin.denied.off"
        val waker = FakeWaker()
        val bind = binding(pkg, failures = 1)
        assertThrows(PluginBindDeniedException::class.java) {
            runBlocking {
                withContext(PluginAutoWake.Off) {
                    PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) { bind() }
                }
            }
        }
        assertTrue(waker.woken.isEmpty())
    }

    @Test
    fun otherErrorsPassUnchanged() {
        val pkg = "org.autojs.plugin.denied.other"
        val waker = FakeWaker()
        val timeout = IllegalStateException("bindService timed out")
        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { PluginAutoWake.retryRefusedBind(waker, pkg, true, { pauses += it }) { throw timeout } }
        }
        assertSame(timeout, error)
        assertTrue(waker.woken.isEmpty())
    }

    @Test
    fun theBlockingVariantWakesAnOfficialPluginOnce() {
        val pkg = "org.autojs.plugin.denied.blocking"
        val waker = FakeWaker()
        val bind = binding(pkg, failures = 1)
        assertEquals("proxy", PluginAutoWake.retryRefusedBindBlocking(waker, pkg, true, { pauses += it }) { bind() })
        assertEquals(2, binds.get())
        assertEquals(listOf(pkg), waker.woken)
        assertEquals(listOf(PluginWakePolicy.DENIED_RETRY_DELAY_MS), pauses)
    }

    @Test
    fun theBlockingVariantNeverWakesOnTheMainThreadOrForAThirdPartyPlugin() {
        for ((pkg, waker) in listOf(
            "org.autojs.plugin.denied.main" to FakeWaker(mainThread = true),
            "com.example.thirdparty.blocking" to FakeWaker(official = false),
        )) {
            binds.set(0)
            val bind = binding(pkg, failures = 1)
            assertThrows(PluginBindDeniedException::class.java) {
                PluginAutoWake.retryRefusedBindBlocking(waker, pkg, true, { pauses += it }) { bind() }
            }
            assertEquals(1, binds.get())
            assertTrue(waker.woken.isEmpty())
        }
    }
}
