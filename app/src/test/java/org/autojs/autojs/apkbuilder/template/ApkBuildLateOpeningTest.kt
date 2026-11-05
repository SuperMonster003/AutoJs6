package org.autojs.autojs.apkbuilder.template

import android.content.pm.ServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.FakeRemote
import org.autojs.autojs.core.plugin.allocate
import org.autojs.autojs.core.plugin.registeredLease
import org.autojs.plugin.apkbuilder.template.IApkBuildSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * A build session that opens after the build was aborted (docs/memory/ROADMAP.md appendix C Q59): aborting interrupts the build
 * thread that waits in `runBlocking` as RemoteApkBuildClient does, and the boundary of `ApkBuilderTemplatePluginHost.openBuildSession`
 * closes the late session (it was never started) and releases its dedicated binding. A session opened in time is handed to the
 * caller untouched.
 * zh-CN: 构建中止之后才打开的构建会话 (docs/memory/ROADMAP.md 附录 C Q59): 中止会像 RemoteApkBuildClient 那样中断在 `runBlocking` 中等待的构建线程,
 * `ApkBuilderTemplatePluginHost.openBuildSession` 的边界关闭迟到的会话 (从未启动) 并释放其专用绑定. 按时打开的会话原样交给调用方.
 */
class ApkBuildLateOpeningTest {

    @Test
    fun aBuildSessionOpenedAfterTheBuildWasAbortedIsClosedAndReleasesItsBinding() {
        val remote = FakeRemote()
        val released = CountDownLatch(1)
        val lease = registeredLease { released.countDown() }
        val calling = CountDownLatch(1)
        val answer = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()

        val buildThread = thread(name = "apk-build") {
            try {
                runBlocking(Dispatchers.IO) {
                    openingApkBuildSession {
                        calling.countDown()
                        answer.await()
                        session(remote.remote(IApkBuildSession::class.java), lease)
                    }
                }
            } catch (e: Throwable) {
                failure.set(e)
            }
        }
        assertTrue(calling.await(WAIT_S, TimeUnit.SECONDS))
        buildThread.interrupt()
        buildThread.join(TimeUnit.SECONDS.toMillis(WAIT_S))
        assertFalse(buildThread.isAlive)
        assertTrue(failure.get() is InterruptedException)

        answer.countDown()

        assertTrue(released.await(WAIT_S, TimeUnit.SECONDS))
        assertEquals(listOf("close"), remote.calls)
    }

    @Test
    fun aBuildSessionOpenedInTimeIsHandedToTheCaller() {
        val remote = FakeRemote()
        val lease = registeredLease()
        val opened = session(remote.remote(IApkBuildSession::class.java), lease)

        val returned = runBlocking(Dispatchers.IO) { openingApkBuildSession { opened } }

        assertSame(opened, returned)
        assertTrue(remote.calls.isEmpty())
        assertFalse(lease.isClosed)
    }

    private fun session(remote: IApkBuildSession, lease: java.io.Closeable) = ApkBuilderTemplatePluginHost.OpenedBuildSession(
        target = AidlPluginHost.Discovered(allocate(ServiceInfo::class.java), pluginInfo = null, error = null),
        session = remote,
        hostCompatibilityWarnings = emptyList(),
        bindingLease = lease,
    )

    private companion object {
        const val WAIT_S = 10L
    }
}
