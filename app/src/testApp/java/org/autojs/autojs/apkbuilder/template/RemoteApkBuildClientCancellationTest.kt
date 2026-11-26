package org.autojs.autojs.apkbuilder.template

import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.nio.channels.ClosedByInterruptException
import java.util.concurrent.CancellationException

class RemoteApkBuildClientCancellationTest {

    @Test
    fun outcomeForCaughtFailure_returnsCancelledForCancellationException() {
        val outcome = RemoteApkBuildClient.outcomeForCaughtFailure(
            error = CancellationException("cancelled"),
            cancelRequested = false,
        )

        assertEquals(ApkBuildResult.STATUS_CANCELLED, outcome?.status)
    }

    @Test
    fun outcomeForCaughtFailure_returnsCancelledWhenSignalWasRaised() {
        val outcome = RemoteApkBuildClient.outcomeForCaughtFailure(
            error = IllegalStateException("failure after cancellation"),
            cancelRequested = true,
        )

        assertEquals(ApkBuildResult.STATUS_CANCELLED, outcome?.status)
    }

    @Test
    fun outcomeForCaughtFailure_doesNotConsumeUnrelatedFailure() {
        val outcome = RemoteApkBuildClient.outcomeForCaughtFailure(
            error = IllegalStateException("failure"),
            cancelRequested = false,
        )

        assertNull(outcome)
    }

    /**
     * feedback-680 P25.3 (T11): cancelling interrupts the build thread, and apksig, reading the received APK through a
     * file channel, fails with `ClosedByInterruptException`; that is a cancellation, not a rejected output.
     */
    @Test
    fun outcomeForCaughtFailure_returnsCancelledForAnInterruptedFileChannel() {
        assertEquals(
            ApkBuildResult.STATUS_CANCELLED,
            RemoteApkBuildClient.outcomeForCaughtFailure(ClosedByInterruptException(), cancelRequested = false)?.status,
        )
        val wrapped = IOException("Failed to verify the received APK", ClosedByInterruptException())
        assertEquals(
            ApkBuildResult.STATUS_CANCELLED,
            RemoteApkBuildClient.outcomeForCaughtFailure(wrapped, cancelRequested = false)?.status,
        )
        assertEquals(
            ApkBuildResult.STATUS_CANCELLED,
            RemoteApkBuildClient.outcomeForCaughtFailure(RuntimeException(InterruptedException()), cancelRequested = false)?.status,
        )
    }

    @Test
    fun outcomeForCaughtFailure_keepsTimeoutsAndIoFailuresWithoutCancelAsFailures() {
        assertNull(RemoteApkBuildClient.outcomeForCaughtFailure(SocketTimeoutException("read timed out"), cancelRequested = false))
        assertNull(RemoteApkBuildClient.outcomeForCaughtFailure(IOException("No space left on device"), cancelRequested = false))
        assertEquals(
            ApkBuildResult.STATUS_CANCELLED,
            RemoteApkBuildClient.outcomeForCaughtFailure(IOException("No space left on device"), cancelRequested = true)?.status,
        )
    }

    @Test
    fun isCausedByCancellation_stopsAtACauseCycle() {
        val first = IOException("first")
        val second = IOException("second", first)
        first.initCause(second)
        assertEquals(false, RemoteApkBuildClient.isCausedByCancellation(first))
    }
}
