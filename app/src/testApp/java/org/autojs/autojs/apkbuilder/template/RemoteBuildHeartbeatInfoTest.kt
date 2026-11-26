package org.autojs.autojs.apkbuilder.template

import org.autojs.plugin.apkbuilder.template.ApkBuildProgressExtraKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** feedback-680 P25.2 (T11): reading the heartbeat extras of a template progress. */
class RemoteBuildHeartbeatInfoTest {

    @Test
    fun heartbeatWithElapsedTimeAndBytesWritten() {
        assertEquals(
            RemoteBuildHeartbeatInfo(elapsedSeconds = 35L, bytesWritten = 80_000_000L),
            RemoteBuildHeartbeatInfo.of(heartbeat = true, elapsedMillis = 35_999L, bytesWritten = 80_000_000L),
        )
        assertEquals(
            RemoteBuildHeartbeatInfo(elapsedSeconds = 5L, bytesWritten = null),
            RemoteBuildHeartbeatInfo.of(heartbeat = true, elapsedMillis = 5_000L, bytesWritten = -1L),
        )
    }

    @Test
    fun regularProgressAndOldTemplatesHaveNoHeartbeat() {
        // Templates 1.2.x send no heartbeat key; a regular progress of a new template neither.
        assertNull(RemoteBuildHeartbeatInfo.of(heartbeat = false, elapsedMillis = -1L, bytesWritten = -1L))
        assertNull(RemoteBuildHeartbeatInfo.of(heartbeat = false, elapsedMillis = 12_000L, bytesWritten = 10L))
        // A heartbeat without its elapsed time is malformed and shows nothing extra.
        assertNull(RemoteBuildHeartbeatInfo.of(heartbeat = true, elapsedMillis = -1L, bytesWritten = 10L))
    }

    @Test
    fun extraKeysMatchTheTemplateWireNames() {
        // The host and the template keep separate copies of plugin-api; the names are the protocol.
        assertEquals("heartbeat", ApkBuildProgressExtraKeys.HEARTBEAT)
        assertEquals("elapsedMillis", ApkBuildProgressExtraKeys.ELAPSED_MILLIS)
        assertEquals("heartbeatIntervalMillis", ApkBuildProgressExtraKeys.HEARTBEAT_INTERVAL_MILLIS)
        assertEquals("bytesWritten", ApkBuildProgressExtraKeys.BYTES_WRITTEN)
    }
}
