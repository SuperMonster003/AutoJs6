package org.autojs.autojs.pluginclient

import org.autojs.autojs.pluginclient.ServerNetworkFollower.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #600: server mode follows network changes while it listens.
 * zh-CN: issue #600: 服务端模式在监听期间跟随网络变化.
 */
class ServerNetworkFollowerTest {

    private class Device(var now: Snapshot) {
        val published = ArrayList<String>()
        var readvertised = 0
        val follower = ServerNetworkFollower(read = { now }, publish = { published += it }, readvertise = { readvertised++ })
    }

    private val wifiA = Snapshot("wifi-a", "192.168.3.131")
    private val wifiB = Snapshot("wifi-b", "192.168.3.212")
    private val noNetwork = Snapshot(null, "0.0.0.0", hasAddress = false)

    @Test fun startPublishesTheAddressWithoutAnnouncingAgain() {
        val device = Device(wifiA)
        device.follower.start()
        assertEquals(listOf("192.168.3.131"), device.published)
        assertEquals(0, device.readvertised)
        assertTrue(device.follower.isFollowing)
    }

    @Test fun reportsOfTheCurrentNetworkChangeNothing() {
        val device = Device(wifiA)
        device.follower.start()
        repeat(3) { device.follower.onNetworkChanged() }
        assertEquals("only the start publishes", 1, device.published.size)
        assertEquals(0, device.readvertised)
    }

    @Test fun anotherWifiPublishesTheNewAddressAndAnnouncesOnce() {
        val device = Device(wifiA)
        device.follower.start()
        device.now = wifiB
        device.follower.onNetworkChanged()
        device.follower.onNetworkChanged()
        assertEquals(listOf("192.168.3.131", "192.168.3.212"), device.published)
        assertEquals(1, device.readvertised)
        device.now = wifiA
        device.follower.onNetworkChanged()
        assertEquals("192.168.3.131", device.published.last())
        assertEquals("switching back announces again", 2, device.readvertised)
    }

    @Test fun anotherNetworkWithTheSameAddressAnnouncesWithoutPublishing() {
        val device = Device(wifiA)
        device.follower.start()
        device.now = Snapshot("wifi-c", wifiA.address)
        device.follower.onNetworkChanged()
        assertEquals(1, device.published.size)
        assertEquals(1, device.readvertised)
    }

    @Test fun losingEveryNetworkPublishesOnlyAndTheNextNetworkAnnounces() {
        val device = Device(wifiA)
        device.follower.start()
        device.now = noNetwork
        device.follower.onNetworkChanged()
        assertEquals("0.0.0.0", device.published.last())
        assertEquals("nothing to announce on", 0, device.readvertised)
        device.now = Snapshot("mobile", "10.12.0.7")
        device.follower.onNetworkChanged()
        assertEquals("10.12.0.7", device.published.last())
        assertEquals(1, device.readvertised)
    }

    @Test fun aNetworkWithoutAnAddressYetAnnouncesWhenTheAddressArrives() {
        val device = Device(wifiA)
        device.follower.start()
        device.now = Snapshot("wifi-b", "0.0.0.0", hasAddress = false)
        device.follower.onNetworkChanged()
        assertEquals(0, device.readvertised)
        device.now = wifiB
        device.follower.onNetworkChanged()
        assertEquals(1, device.readvertised)
        assertEquals("192.168.3.212", device.published.last())
    }

    @Test fun eventsAfterStopAreIgnored() {
        val device = Device(wifiA)
        device.follower.start()
        device.follower.stop()
        assertFalse(device.follower.isFollowing)
        device.now = wifiB
        device.follower.onNetworkChanged()
        assertEquals(1, device.published.size)
        assertEquals(0, device.readvertised)
        device.follower.start()
        assertEquals("a new start takes the current network as its baseline", "192.168.3.212", device.published.last())
        assertEquals(0, device.readvertised)
    }
}
