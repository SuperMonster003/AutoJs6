package org.autojs.autojs.core.plugin.pdf

import android.os.Bundle
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * End-once delivery and cancellation of [PdfOperation] (3-Paper PDF roadmap P1.2, protocol "Progress, Completion And
 * Cancellation"). The oneway callback Stub is not touched: the JVM android.jar cannot build a Binder.
 * zh-CN: [PdfOperation] 的只结束一次与取消 (3-Paper PDF 路线图 P1.2, 协议 "Progress, Completion And Cancellation" 一节). 不触碰 oneway 回调 Stub: JVM 上的
 * android.jar 无法构造 Binder.
 */
class PdfOperationTest {

    private class Recorder : PdfOperationListener {
        val errors = mutableListOf<PdfError>()
        override fun onComplete(result: Bundle) = fail("completed")
        override fun onError(error: PdfError) {
            errors += error
        }
    }

    @Test
    fun theEndIsDeliveredOnceAndEndActionsRunOnce() {
        val recorder = Recorder()
        val operation = PdfOperation(recorder)
        var released = 0
        operation.onEnd { released += 1 }
        assertFalse(operation.isEnded)
        operation.failLocally(PdfError(PdfErrorCodes.SESSION_CLOSED, "plugin died"))
        operation.failLocally(PdfError(PdfErrorCodes.INTERNAL, "late"))
        assertTrue(operation.isEnded)
        assertEquals(listOf(PdfError(PdfErrorCodes.SESSION_CLOSED, "plugin died")), recorder.errors)
        assertEquals(1, released)
        // An action added after the end runs at once. zh-CN: 结束后添加的动作立即运行.
        operation.onEnd { released += 10 }
        assertEquals(11, released)
    }

    @Test
    fun aFailingListenerOrActionDoesNotStopTheOthers() {
        val operation = PdfOperation(object : PdfOperationListener {
            override fun onComplete(result: Bundle) = Unit
            override fun onError(error: PdfError) {
                throw IllegalStateException("listener failed")
            }
        })
        val ran = mutableListOf<String>()
        operation.onEnd { throw IllegalStateException("action failed") }
        operation.onEnd { ran += "second" }
        operation.failLocally(PdfError(PdfErrorCodes.CANCELLED, "stop"))
        assertEquals(listOf("second"), ran)
    }

    @Test
    fun cancellationReachesThePluginWithTheAnsweredIdUntilTheEnd() {
        val operation = PdfOperation(Recorder())
        val cancelled = mutableListOf<Int>()
        assertFalse(operation.requestCancel())
        operation.started(7) { cancelled += it; true }
        assertEquals(7, operation.opId)
        assertTrue(operation.requestCancel())
        operation.cancel()
        assertEquals(listOf(7, 7), cancelled)
        operation.failLocally(PdfError(PdfErrorCodes.CANCELLED, "cancelled"))
        assertFalse(operation.requestCancel())
        assertEquals(listOf(7, 7), cancelled)
    }

    @Test
    fun aThrowingCancelIsFalse() {
        val operation = PdfOperation(Recorder())
        operation.started(3) { throw IllegalStateException("DeadObject") }
        assertFalse(operation.requestCancel())
    }

    @Test
    fun anOperationIdBelowOneIsInternal() {
        val operation = PdfOperation(Recorder())
        listOf(0, -1).forEach { id ->
            try {
                operation.started(id) { true }
                fail("accepted id $id")
            } catch (e: PdfPluginException) {
                assertEquals(PdfErrorCodes.INTERNAL, e.code)
            }
        }
        assertEquals(0, operation.opId)
    }
}
