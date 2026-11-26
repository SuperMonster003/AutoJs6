package org.autojs.autojs.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable

/**
 * The service slots of a script runtime (docs/inrt-slim/ROADMAP.md P6.24, Q176): a module creates its service on first
 * use and gets the same one afterwards, the runtime's stage close closes it, and a slot closed before any use closes the
 * service a late call creates, so nothing outlives the runtime.
 *
 * zh-CN: 脚本运行时的服务槽位 (docs/inrt-slim/ROADMAP.md P6.24, Q176): 模块首次使用时创建服务, 之后得到同一个; 运行时在关闭阶段关闭它; 未使用就已关闭的槽位
 * 会关闭迟到调用创建的服务, 因此没有服务比运行时活得更久.
 */
class ScriptRuntimeHostServicesTest {

    private class Service : Closeable {
        var closed = 0
        override fun close() {
            closed++
        }
    }

    @Test
    fun aServiceIsCreatedOnFirstUseAndKept() {
        val services = ScriptRuntimeHostServices()
        var created = 0
        assertNull(services.peek(ScriptRuntimeHostServices.Slot.GALLERY))
        val first = services.obtain(ScriptRuntimeHostServices.Slot.GALLERY) { created++; Service() }
        val second = services.obtain(ScriptRuntimeHostServices.Slot.GALLERY) { created++; Service() }
        assertSame(first, second)
        assertSame(first, services.peek(ScriptRuntimeHostServices.Slot.GALLERY))
        assertEquals(1, created)
        // The slots are independent.
        assertNull(services.peek(ScriptRuntimeHostServices.Slot.TERMINAL))
        assertTrue(services.obtain(ScriptRuntimeHostServices.Slot.TERMINAL) { Service() } !== first)
    }

    @Test
    fun closingASlotClosesItsServiceOnce() {
        val services = ScriptRuntimeHostServices()
        val service = services.obtain(ScriptRuntimeHostServices.Slot.INSTALLER) { Service() }
        services.close(ScriptRuntimeHostServices.Slot.INSTALLER)
        assertEquals(1, service.closed)
        // A slot that was never used closes nothing.
        services.close(ScriptRuntimeHostServices.Slot.TERMINAL)
        assertNull(services.peek(ScriptRuntimeHostServices.Slot.TERMINAL))
        // A later call gets the closed service, as the runtime field did before P6.24.
        assertSame(service, services.obtain(ScriptRuntimeHostServices.Slot.INSTALLER) { Service() })
        assertEquals(1, service.closed)
    }

    @Test
    fun aServiceCreatedAfterItsSlotClosedIsClosedAtOnce() {
        val services = ScriptRuntimeHostServices()
        services.close(ScriptRuntimeHostServices.Slot.GALLERY)
        val late = services.obtain(ScriptRuntimeHostServices.Slot.GALLERY) { Service() }
        assertEquals(1, late.closed)
        assertSame(late, services.obtain(ScriptRuntimeHostServices.Slot.GALLERY) { Service() })
        assertEquals(1, late.closed)
    }

}
