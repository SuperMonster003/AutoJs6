package org.autojs.autojs.core.plugin.explorer

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.FakeRemote
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.autojs.core.plugin.openThroughAfterTheCallerWasCancelled
import org.autojs.autojs.core.plugin.registeredLease
import org.autojs.plugin.explorer.api.IExplorerArchiveSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable

/**
 * An archive session that opens after the archive view was left (docs/memory/ROADMAP.md appendix C Q59): the boundary that
 * ExplorerActionRegistry opens archives through closes the late connection. `ExplorerArchiveSessionConnection.create` reads
 * the session info Bundle, which the JVM cannot build, so a stand-in closes the plugin session and the binding lease the way
 * the connection does. A connection opened in time is handed to the caller untouched.
 * zh-CN: 离开压缩包视图之后才打开的压缩包会话 (docs/memory/ROADMAP.md 附录 C Q59): ExplorerActionRegistry 打开压缩包所经的边界关闭迟到的连接.
 * `ExplorerArchiveSessionConnection.create` 要读取会话信息 Bundle, JVM 无法构造, 因此由替身按连接的方式关闭插件会话与绑定租约. 按时打开的连接原样交给调用方.
 */
class ExplorerArchiveLateOpeningTest {

    @Test
    fun anArchiveOpenedAfterTheViewWasLeftIsClosedAndReleasesItsBinding() {
        val remote = FakeRemote()
        val lease = registeredLease()

        openThroughAfterTheCallerWasCancelled({ open -> openingExplorerArchiveSession(open) }) {
            ArchiveConnection(remote.remote(IExplorerArchiveSession::class.java), lease)
        }

        assertEquals(listOf("close"), remote.calls)
        assertTrue(lease.isClosed)
    }

    @Test
    fun anArchiveOpenedInTimeIsHandedToTheCaller() {
        val remote = FakeRemote()
        val lease = registeredLease()
        val opened = ArchiveConnection(remote.remote(IExplorerArchiveSession::class.java), lease)

        val returned = runBlocking { openingExplorerArchiveSession { opened } }

        assertSame(opened, returned)
        assertTrue(remote.calls.isEmpty())
        assertFalse(lease.isClosed)
    }

    private class ArchiveConnection(
        private val remote: IExplorerArchiveSession,
        private val bindingLease: ServiceBindingLease,
    ) : Closeable {
        override fun close() {
            try {
                remote.close()
            } finally {
                bindingLease.close()
            }
        }
    }
}
