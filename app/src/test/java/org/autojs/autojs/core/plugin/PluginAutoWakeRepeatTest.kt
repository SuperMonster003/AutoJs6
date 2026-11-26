package org.autojs.autojs.core.plugin

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * A binding the system refused (`bindService` returned false) in the [PluginAutoWake.UserRequest] scope is not woken
 * again within [PluginWakePolicy.REPEAT_WINDOW_MS] of a wake that did not help (docs/issues/ROADMAP.md D32), so that
 * one tap wakes the plugin for one round; a plugin whose wakes help, such as one ColorOS refuses whenever its process
 * is not running, is woken on every refusal as before. Every test uses its own package name, since the wake backoff of
 * [PluginAutoWake] is shared.
 * zh-CN: [PluginAutoWake.UserRequest] 模式下被系统拒绝 (`bindService` 返回 false) 的绑定, 在无效唤醒后的
 * [PluginWakePolicy.REPEAT_WINDOW_MS] 内不再唤醒 (D32), 使一次点按只唤醒一轮; 唤醒有效的插件 (例如进程未运行时 ColorOS 一律拒绝绑定的插件)
 * 照旧在每次被拒时唤醒. 每个用例使用自己的包名, 因为 [PluginAutoWake] 的唤醒退避是共享的.
 */
class PluginAutoWakeRepeatTest {

    private class FakeWaker(private val wakes: Boolean = true) : PluginAutoWake.Waker {
        val woken = mutableListOf<String>()

        override fun isEligible(packageName: String, defaultEnabled: Boolean) = true
        override fun isOfficial(packageName: String) = true
        override fun startWake(packageName: String): Boolean {
            woken += packageName
            return wakes
        }

        override fun isMainThread() = false
        override fun log(message: String, warning: Boolean) = Unit
    }

    private val pauses = mutableListOf<Long>()
    private val binds = AtomicInteger()

    private fun refused(packageName: String) = PluginBindRefusedException(packageName, "bindService failed: $packageName")

    /**
     * One call in [scope] whose bindings are refused until [holdsFrom] bindings in total were made.
     * zh-CN: [scope] 中的一次调用, 累计绑定到第 [holdsFrom] 次之前都被拒绝.
     */
    private fun call(waker: FakeWaker, packageName: String, scope: CoroutineContext, holdsFrom: Int = Int.MAX_VALUE): String = runBlocking {
        withContext(scope) {
            PluginAutoWake.retryRefusedBind(waker, packageName, true, { pauses += it }) {
                if (binds.incrementAndGet() < holdsFrom) throw refused(packageName)
                "proxy"
            }
        }
    }

    private fun failingCall(waker: FakeWaker, packageName: String, scope: CoroutineContext) {
        assertThrows(PluginBindRefusedException::class.java) { call(waker, packageName, scope) }
    }

    /** Runs [block] as if [PluginWakePolicy.REPEAT_WINDOW_MS] had passed. zh-CN: 如同已过 [PluginWakePolicy.REPEAT_WINDOW_MS] 一样运行 [block]. */
    private fun <T> later(block: () -> T): T {
        PluginAutoWake.repeatWindowMs = 0L
        try {
            return block()
        } finally {
            PluginAutoWake.repeatWindowMs = PluginWakePolicy.REPEAT_WINDOW_MS
        }
    }

    @Test
    fun oneTapThatIsRefusedTwiceWakesForOneRound() {
        // The plugin selection discovers the plugins once more after a failure, so a tap on the drawer switch binds twice
        // (Q105: Flyme refused both, and each woke the plugin for about 3 s).
        // zh-CN: 插件选择在失败后会重新发现一次插件, 因此点按抽屉开关会绑定两次 (Q105: Flyme 两次都拒绝, 每次各唤醒约 3 秒).
        val pkg = "org.autojs.plugin.repeat.tap"
        val waker = FakeWaker()
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        assertEquals(listOf(pkg), waker.woken)
        // The first call: the binding, one more before the wake, one per pause; the second call: one binding.
        // zh-CN: 第一次调用: 首次绑定, 唤醒前一次, 每次等待一次; 第二次调用: 一次绑定.
        assertEquals(2 + PluginWakePolicy.RETRY_DELAYS_MS.size + 1, binds.get())
        assertEquals(PluginWakePolicy.RETRY_DELAYS_MS.toList(), pauses)
    }

    @Test
    fun aLaterTapWakesAgain() {
        val pkg = "org.autojs.plugin.repeat.later"
        val waker = FakeWaker()
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        later { failingCall(waker, pkg, PluginAutoWake.UserRequest) }
        assertEquals(listOf(pkg, pkg), waker.woken)
    }

    @Test
    fun aPluginWhoseWakeHelpedIsWokenAgainOnTheNextRefusal() {
        // ColorOS refuses to bind a plugin whenever its process is not running; a wake that started it never holds back
        // the next one, also right after it. zh-CN: ColorOS 在插件进程未运行时一律拒绝绑定; 有效的唤醒从不拦下下一次唤醒, 紧接其后也一样.
        val pkg = "org.autojs.plugin.repeat.coloros"
        val waker = FakeWaker()
        assertEquals("proxy", call(waker, pkg, PluginAutoWake.UserRequest, holdsFrom = 3))
        // The process ended again; the next binding is refused once more. zh-CN: 进程又结束了; 下一次绑定再次被拒绝.
        binds.set(0)
        assertEquals("proxy", call(waker, pkg, PluginAutoWake.UserRequest, holdsFrom = 3))
        assertEquals(listOf(pkg, pkg), waker.woken)
    }

    @Test
    fun aWakeThatCouldNotStartHoldsBackTheNextTap() {
        val pkg = "org.autojs.plugin.repeat.nostart"
        val waker = FakeWaker(wakes = false)
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        assertEquals(listOf(pkg), waker.woken)
        // Neither call waited for a binding after a wake that never started. zh-CN: 唤醒未能启动, 两次调用都没有等待再绑定.
        assertEquals(emptyList<Long>(), pauses)
    }

    @Test
    fun aWakeThatDidNotHelpInAnyScopeHoldsBackATapRightAfterIt() {
        // Like the denied bindings of D26: the window counts the last wake that did not help, whoever asked for it.
        // zh-CN: 与 D26 被拒 (SecurityException) 的绑定相同: 窗口从最近一次无效唤醒算起, 不论是谁发起的.
        val pkg = "org.autojs.plugin.repeat.ondemand"
        val waker = FakeWaker()
        failingCall(waker, pkg, EmptyCoroutineContext)
        failingCall(waker, pkg, PluginAutoWake.UserRequest)
        assertEquals(listOf(pkg), waker.woken)
    }

    @Test
    fun theRebindScopeStillWakesOnEveryRefusal() {
        // A session the user keeps open is rebound a bounded number of times, each with a wake.
        // zh-CN: 用户保持开启的会话的重绑次数有限, 每次都唤醒.
        val pkg = "org.autojs.plugin.repeat.rebind"
        val waker = FakeWaker()
        failingCall(waker, pkg, PluginAutoWake.Rebind)
        failingCall(waker, pkg, PluginAutoWake.Rebind)
        assertEquals(listOf(pkg, pkg), waker.woken)
    }

    @Test
    fun theOnDemandBackoffIsUnchanged() {
        val pkg = "org.autojs.plugin.repeat.backoff"
        val waker = FakeWaker()
        failingCall(waker, pkg, EmptyCoroutineContext)
        // Past the repeat window, still within the 60 s backoff. zh-CN: 已过重复窗口, 仍在 60 秒退避期内.
        later { failingCall(waker, pkg, EmptyCoroutineContext) }
        assertEquals(listOf(pkg), waker.woken)
    }
}
