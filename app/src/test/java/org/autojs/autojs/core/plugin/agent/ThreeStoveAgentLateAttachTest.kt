package org.autojs.autojs.core.plugin.agent

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.FakeRemote
import org.autojs.autojs.core.plugin.openThroughAfterTheCallerWasCancelled
import org.autojs.autojs.core.plugin.registeredLease
import org.autojs.plugin.three.stove.agent.api.IThreeStoveAgentLink
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A 3-Stove Agent link that attaches after the host disconnected or switched to another configuration (docs/memory/ROADMAP.md
 * appendix C Q59): the boundary of `ThreeStoveAgentPluginHost.attach` detaches the late link and releases the dedicated
 * binding. The detach request needs a Bundle, which the JVM cannot build, so the release of the binding is what the first test
 * observes; no other call reaches the link. A link attached in time is handed to the caller untouched.
 * zh-CN: 宿主断开或换配置之后才建立的 3-Stove Agent 连接 (docs/memory/ROADMAP.md 附录 C Q59): `ThreeStoveAgentPluginHost.attach` 的边界断开迟到的连接,
 * 并释放专用绑定. 断开请求需要 Bundle, JVM 无法构造, 因此第一个测试观察的是绑定的释放, 且连接不会收到其他调用. 按时建立的连接原样交给调用方.
 */
class ThreeStoveAgentLateAttachTest {

    @Test
    fun aLinkAttachedAfterTheHostDisconnectedIsDetachedAndReleasesItsBinding() {
        val remote = FakeRemote()
        val lease = registeredLease()

        openThroughAfterTheCallerWasCancelled({ open -> openingThreeStoveAgentLink(open) }) {
            AidlPluginHost.LeasedCall(remote.remote(IThreeStoveAgentLink::class.java), lease)
        }

        assertTrue(lease.isClosed)
        assertTrue(remote.calls.all { it == "detach" })
    }

    @Test
    fun aLinkAttachedInTimeIsHandedToTheCaller() {
        val remote = FakeRemote()
        val lease = registeredLease()
        val attached = AidlPluginHost.LeasedCall(remote.remote(IThreeStoveAgentLink::class.java), lease)

        val returned = runBlocking { openingThreeStoveAgentLink { attached } }

        assertSame(attached, returned)
        assertTrue(remote.calls.isEmpty())
        assertFalse(lease.isClosed)
    }
}
