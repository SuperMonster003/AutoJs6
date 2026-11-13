package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The per-script handle registry of the XLSX host (3-Tally Sheet roadmap P1.2, D22): at most 16 workbooks and writers, viewer
 * sessions and operations tracked but not counted, slots reserved before the plugin is called, reverse release when the script
 * ends, and handles that finish opening after the script ended closed at once. Also the contract version negotiation of
 * [XlsxPeer].
 * zh-CN: XLSX 宿主的脚本级句柄注册表 (3-Tally Sheet 路线图 P1.2, D22): 至多 16 个工作簿与写入器, 查看器会话与操作被跟踪但不计数, 调用插件前预留名额,
 * 脚本结束时逆序释放, 脚本结束后才打开完成的句柄立即关闭. 另含 [XlsxPeer] 的契约版本协商.
 */
class XlsxHandleRegistryTest {

    private class FakeHandle(val name: String, private val log: MutableList<String>, private val failOnClose: Boolean = false) : XlsxTrackedHandle {
        private var listener: (() -> Unit)? = null
        var closes = 0
            private set

        override fun setOnReleased(listener: (() -> Unit)?) {
            this.listener = listener
        }

        override fun close() {
            closes++
            log += name
            listener?.invoke()
            if (failOnClose) throw IllegalStateException("$name refuses to close")
        }
    }

    private val log = ArrayList<String>()

    private fun XlsxHandleRegistry.open(kind: XlsxHandleRegistry.Kind, name: String = "${kind.name.lowercase()}${size}"): FakeHandle =
        reserve(kind).bind(FakeHandle(name, log))

    private inline fun expectError(code: String, block: () -> Unit): XlsxPluginException {
        try {
            block()
        } catch (e: XlsxPluginException) {
            assertEquals(e.error.message, code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    @Test
    fun theDefaultLimitIsSixteenWorkbooksAndWriters() {
        assertEquals(16, XlsxContract.MAX_OPEN_WORKBOOKS)
        val registry = XlsxHandleRegistry()
        repeat(10) { registry.open(XlsxHandleRegistry.Kind.WORKBOOK) }
        repeat(6) { registry.open(XlsxHandleRegistry.Kind.WRITER) }
        assertEquals(16, registry.countedHandles)
        val workbook = expectError(XlsxErrorCodes.TOO_MANY_HANDLES) { registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK) }
        assertEquals("a script may keep at most 16 workbooks and writers open; close one before opening another workbook", workbook.error.message)
        val writer = expectError(XlsxErrorCodes.TOO_MANY_HANDLES) { registry.reserve(XlsxHandleRegistry.Kind.WRITER) }
        assertTrue(writer.error.message.endsWith("another writer"))
        assertEquals(16, registry.size)
    }

    @Test
    fun viewerSessionsAndOperationsAreTrackedButNotCounted() {
        val registry = XlsxHandleRegistry(limit = 2)
        registry.open(XlsxHandleRegistry.Kind.WORKBOOK)
        registry.open(XlsxHandleRegistry.Kind.WRITER)
        repeat(5) {
            registry.open(XlsxHandleRegistry.Kind.VIEWER)
            registry.open(XlsxHandleRegistry.Kind.OPERATION)
        }
        assertEquals(2, registry.countedHandles)
        assertEquals(12, registry.size)
        expectError(XlsxErrorCodes.TOO_MANY_HANDLES) { registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK) }
    }

    @Test
    fun aReservationHoldsItsSlotUntilReleased() {
        val registry = XlsxHandleRegistry(limit = 2)
        val first = registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK)
        registry.reserve(XlsxHandleRegistry.Kind.WRITER)
        expectError(XlsxErrorCodes.TOO_MANY_HANDLES) { registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK) }
        first.release()
        first.release()
        assertEquals(1, registry.countedHandles)
        registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK)
        assertEquals(2, registry.countedHandles)
    }

    @Test
    fun closingAHandleFreesItsSlot() {
        val registry = XlsxHandleRegistry(limit = 2)
        val a = registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "a")
        registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "b")
        expectError(XlsxErrorCodes.TOO_MANY_HANDLES) { registry.reserve(XlsxHandleRegistry.Kind.WRITER) }
        a.close()
        assertEquals(1, registry.countedHandles)
        registry.open(XlsxHandleRegistry.Kind.WRITER, "c")
        assertEquals(2, registry.countedHandles)
    }

    @Test
    fun aBoundReservationCannotBeReusedOrReleased() {
        val registry = XlsxHandleRegistry()
        val reservation = registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK)
        val handle = FakeHandle("a", log)
        assertSame(handle, reservation.bind(handle))
        try {
            reservation.bind(FakeHandle("b", log))
            fail("a reservation binds one handle")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("already used"))
        }
        reservation.release()
        assertEquals(1, registry.size)
    }

    @Test
    fun closeAllReleasesInReverseOrderOnceAndRefusesLaterReservations() {
        val registry = XlsxHandleRegistry()
        val handles = listOf(
            registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "workbook"),
            registry.open(XlsxHandleRegistry.Kind.VIEWER, "viewer"),
            registry.open(XlsxHandleRegistry.Kind.WRITER, "writer"),
            registry.open(XlsxHandleRegistry.Kind.OPERATION, "operation"),
        )
        val pending = registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK)
        assertFalse(registry.isClosed)
        registry.closeAll()
        assertEquals(listOf("operation", "writer", "viewer", "workbook"), log)
        assertTrue(registry.isClosed)
        assertEquals(0, registry.size)
        registry.closeAll()
        handles.forEach { assertEquals(it.name, 1, it.closes) }
        val ended = expectError(XlsxErrorCodes.SESSION_CLOSED) { registry.reserve(XlsxHandleRegistry.Kind.VIEWER) }
        assertEquals("the script has ended", ended.error.message)
        pending.release()
    }

    @Test
    fun aHandleThatFinishesOpeningAfterTheScriptEndedIsClosedAtOnce() {
        val registry = XlsxHandleRegistry()
        val reservation = registry.reserve(XlsxHandleRegistry.Kind.WRITER)
        registry.closeAll()
        val late = FakeHandle("late", log)
        val error = expectError(XlsxErrorCodes.SESSION_CLOSED) { reservation.bind(late) }
        assertEquals("the script ended while the writer was opening", error.error.message)
        assertEquals(1, late.closes)
    }

    @Test
    fun aFailingCloseDoesNotStopTheOthers() {
        val registry = XlsxHandleRegistry()
        val first = registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "first")
        registry.reserve(XlsxHandleRegistry.Kind.WORKBOOK).bind(FakeHandle("stubborn", log, failOnClose = true))
        val last = registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "last")
        registry.closeAll()
        assertEquals(listOf("last", "stubborn", "first"), log)
        assertEquals(1, first.closes)
        assertEquals(1, last.closes)
    }

    @Test
    fun latestIsTheLastBoundHandleOfAKindNotYetReleased() {
        val registry = XlsxHandleRegistry()
        assertNull(registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        val first = registry.open(XlsxHandleRegistry.Kind.VIEWER, "first")
        registry.open(XlsxHandleRegistry.Kind.WORKBOOK, "workbook")
        assertSame(first, registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        val second = registry.open(XlsxHandleRegistry.Kind.VIEWER, "second")
        val pending = registry.reserve(XlsxHandleRegistry.Kind.VIEWER)
        assertSame(second, registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        second.close()
        assertSame(first, registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        val third = pending.bind(FakeHandle("third", log))
        assertSame(third, registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        third.close()
        first.close()
        assertNull(registry.latest(XlsxHandleRegistry.Kind.VIEWER))
        assertEquals("workbook", (registry.latest(XlsxHandleRegistry.Kind.WORKBOOK) as FakeHandle).name)
        registry.closeAll()
        assertNull(registry.latest(XlsxHandleRegistry.Kind.WORKBOOK))
    }

    @Test
    fun thePeerNegotiatesTheNewestVersionBothSidesSpeak() {
        val min = XlsxContract.MIN_CONTRACT_VERSION
        val max = XlsxContract.MAX_CONTRACT_VERSION
        assertEquals(min, XlsxPeer.BASELINE.contractVersion)
        assertEquals(min, XlsxPeer.negotiate(min, null))
        assertEquals(max, XlsxPeer.negotiate(min, max + 5))
        assertEquals(min, XlsxPeer.negotiate(min, min - 1))
        assertEquals(max, XlsxPeer.negotiate(max, null))
        assertTrue(XlsxContract.supportsContractVersion(XlsxPeer.negotiate(min, Int.MAX_VALUE)))
        val peer = XlsxPeer(min, features = setOf("streaming"), sharedMemory = true)
        assertTrue(peer.supports("streaming"))
        assertFalse(peer.supports("charts"))
        assertFalse(XlsxPeer.BASELINE.sharedMemory)
        assertEquals(XlsxContract.MAX_CELLS_FULL_LOAD, XlsxPeer.BASELINE.maxCellsFullLoad)
    }
}
