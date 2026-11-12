package org.autojs.autojs.core.plugin.pdf

import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.Closeable
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Per-script handle ceiling and exit cleanup of [PdfBinders] (3-Paper PDF roadmap P1.2, D10, D23).
 * zh-CN: [PdfBinders] 的每脚本句柄上限与退出清理 (3-Paper PDF 路线图 P1.2, D10, D23).
 */
class PdfBindersTest {

    private class Handle(private val events: MutableList<String>, private val name: String) : Closeable {
        var closes = 0
        override fun close() {
            closes += 1
            events += "close $name"
        }
    }

    private fun expectCode(code: String, block: () -> Unit): PdfPluginException {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    @Test
    fun theNinthDocumentIsLimitExceeded() {
        val binders = PdfBinders()
        assertEquals(PdfContract.MAX_OPEN_DOCUMENTS, binders.maxDocuments)
        assertEquals(8, binders.maxDocuments)
        val events = mutableListOf<String>()
        repeat(8) { binders.reserveDocument().attach(Handle(events, "d$it")) }
        assertEquals(8, binders.openDocumentCount)
        val error = expectCode(PdfErrorCodes.LIMIT_EXCEEDED) { binders.reserveDocument() }
        assertTrue(error.message!!.contains("at most 8"))
        assertEquals(0, binders.reservedDocumentCount)
    }

    @Test
    fun reservedSlotsCountTowardsTheCeilingAndFailedOpensGiveThemBack() {
        val binders = PdfBinders(maxDocuments = 2)
        val first = binders.reserveDocument()
        val second = binders.reserveDocument()
        assertEquals(2, binders.reservedDocumentCount)
        expectCode(PdfErrorCodes.LIMIT_EXCEEDED) { binders.reserveDocument() }
        // The open behind the first slot failed. zh-CN: 第一个名额背后的打开失败了.
        first.close()
        first.close()
        assertEquals(1, binders.reservedDocumentCount)
        val third = binders.reserveDocument()
        second.attach(Handle(mutableListOf(), "b"))
        second.close() // A settled slot stays attached. zh-CN: 已挂接的名额关闭无效.
        assertEquals(1, binders.openDocumentCount)
        assertEquals(1, binders.reservedDocumentCount)
        third.close()
        assertEquals(0, binders.reservedDocumentCount)
    }

    @Test
    fun aSlotAttachesOnce() {
        val binders = PdfBinders()
        val slot = binders.reserveDocument()
        slot.attach(Handle(mutableListOf(), "a"))
        try {
            slot.attach(Handle(mutableListOf(), "b"))
            fail("second attach accepted")
        } catch (e: IllegalStateException) {
            assertEquals(1, binders.openDocumentCount)
        }
    }

    @Test
    fun closingADocumentFreesItsSlot() {
        val binders = PdfBinders(maxDocuments = 1)
        val document = binders.reserveDocument().attach(Handle(mutableListOf(), "a"))
        expectCode(PdfErrorCodes.LIMIT_EXCEEDED) { binders.reserveDocument() }
        assertTrue(binders.releaseDocument(document))
        assertFalse(binders.releaseDocument(document))
        binders.reserveDocument().attach(Handle(mutableListOf(), "b"))
        assertEquals(1, binders.openDocumentCount)
    }

    @Test
    fun concurrentOpensNeverOvershootTheCeiling() {
        val binders = PdfBinders()
        val pool = Executors.newFixedThreadPool(16)
        val start = CountDownLatch(1)
        val granted = AtomicInteger()
        val refused = AtomicInteger()
        val slots = Collections.synchronizedList(mutableListOf<PdfBinders.DocumentSlot>())
        repeat(64) {
            pool.execute {
                start.await()
                try {
                    slots += binders.reserveDocument()
                    granted.incrementAndGet()
                } catch (e: PdfPluginException) {
                    if (e.code == PdfErrorCodes.LIMIT_EXCEEDED) refused.incrementAndGet()
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS))
        assertEquals(8, granted.get())
        assertEquals(56, refused.get())
        assertEquals(8, binders.reservedDocumentCount)
    }

    @Test
    fun scriptExitCancelsOperationsEndsTheViewerAndClosesDocuments() {
        val binders = PdfBinders()
        val events = Collections.synchronizedList(mutableListOf<String>())
        val a = binders.reserveDocument().attach(Handle(events, "a"))
        val b = binders.reserveDocument().attach(Handle(events, "b"))
        binders.trackOperation(PdfCancellable { events += "cancel op" })
        val viewer = Handle(events, "viewer")
        assertNull(binders.replaceViewer(viewer))
        val pending = binders.reserveDocument()

        binders.close()
        binders.close()

        assertEquals(listOf("cancel op", "close viewer", "close a", "close b"), events.toList())
        assertEquals(1, a.closes)
        assertEquals(1, b.closes)
        assertTrue(binders.isClosed)
        assertEquals(0, binders.openDocumentCount)
        assertEquals(0, binders.operationCount)
        assertFalse(binders.hasViewer)

        // An open that was in flight at exit: its document is closed and refused. zh-CN: 退出时仍在进行的打开: 其文档被关闭并拒绝.
        val late = Handle(events, "late")
        expectCode(PdfErrorCodes.SESSION_CLOSED) { pending.attach(late) }
        assertEquals(1, late.closes)
        assertEquals(0, binders.reservedDocumentCount)
    }

    @Test
    fun aFailingHandleDoesNotStopTheCleanup() {
        val binders = PdfBinders()
        val events = mutableListOf<String>()
        binders.trackOperation(PdfCancellable { throw IllegalStateException("cancel failed") })
        binders.reserveDocument().attach(Closeable { throw IllegalStateException("close failed") })
        binders.reserveDocument().attach(Handle(events, "b"))
        binders.close()
        assertEquals(listOf("close b"), events)
    }

    @Test
    fun everythingAfterExitIsRefusedAndReleased() {
        val binders = PdfBinders()
        binders.close()
        expectCode(PdfErrorCodes.SESSION_CLOSED) { binders.reserveDocument() }
        val cancelled = AtomicInteger()
        expectCode(PdfErrorCodes.SESSION_CLOSED) { binders.trackOperation(PdfCancellable { cancelled.incrementAndGet() }) }
        assertEquals(1, cancelled.get())
        val viewer = Handle(mutableListOf(), "viewer")
        expectCode(PdfErrorCodes.SESSION_CLOSED) { binders.replaceViewer(viewer) }
        assertEquals(1, viewer.closes)
    }

    @Test
    fun operationsAndViewersAreForgottenWhenTheyEnd() {
        val binders = PdfBinders()
        val operation = PdfCancellable { fail("ended operation cancelled") }
        assertSame(operation, binders.trackOperation(operation))
        assertEquals(1, binders.operationCount)
        assertTrue(binders.releaseOperation(operation))
        assertFalse(binders.releaseOperation(operation))

        val first = Handle(mutableListOf(), "first")
        val second = Handle(mutableListOf(), "second")
        assertNull(binders.replaceViewer(first))
        assertSame(first, binders.replaceViewer(second))
        assertNull(binders.replaceViewer(second))
        assertFalse(binders.releaseViewer(first))
        assertTrue(binders.releaseViewer(second))
        assertFalse(binders.hasViewer)
        binders.close()
        assertEquals(0, first.closes)
        assertEquals(0, second.closes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun theCeilingMustBePositive() {
        PdfBinders(maxDocuments = 0)
    }
}
