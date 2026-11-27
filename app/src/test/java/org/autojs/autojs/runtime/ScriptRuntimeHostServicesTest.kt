package org.autojs.autojs.runtime

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.Closeable

/**
 * The service factories of a script runtime (docs/inrt-slim/ROADMAP.md D62): the flavor registers a factory per slot, the
 * runtime constructor creates the service of each registered slot with its own context and itself, a slot without a factory
 * (a packaged app) stays empty, and the close stage closes the service, which stays reachable as the field did.
 *
 * zh-CN: 脚本运行时的服务工厂 (docs/inrt-slim/ROADMAP.md D62): 风味为每个槽位登记工厂, 运行时的构造函数用自己的 context 与自身创建每个已登记槽位的服务,
 * 没有工厂的槽位 (打包应用) 保持为空, 关闭阶段关闭服务, 服务仍可取得, 与原字段一样.
 */
class ScriptRuntimeHostServicesTest {

    private class Service(val context: Context, val runtime: ScriptRuntime) : Closeable {
        var closed = 0
        override fun close() {
            closed++
        }
    }

    private val context: Context = DifferentialRhino.allocateWithoutConstructor(ContextWrapper::class.java)
    private val runtime = DifferentialRhino.allocateWithoutConstructor(ScriptRuntime::class.java)
    private val saved = mutableMapOf<ScriptRuntimeHostServices.Slot, ScriptRuntimeHostServices.Factory>()

    @Before
    fun clearFactories() {
        // Start from no factory and put back what the process had. zh-CN: 从没有工厂开始, 结束时放回进程原有的工厂.
        ScriptRuntimeHostServices.Slot.entries.forEach { slot -> ScriptRuntimeHostServices.unregister(slot)?.let { saved[slot] = it } }
    }

    @After
    fun restoreFactories() {
        ScriptRuntimeHostServices.Slot.entries.forEach { slot -> ScriptRuntimeHostServices.unregister(slot) }
        saved.forEach { (slot, factory) -> ScriptRuntimeHostServices.register(slot, factory) }
    }

    @Test
    fun aRegisteredFactoryCreatesTheServiceOfItsSlot() {
        var created = 0
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.GALLERY) { context, runtime -> created++; Service(context, runtime) }
        assertTrue(ScriptRuntimeHostServices.isRegistered(ScriptRuntimeHostServices.Slot.GALLERY))
        val services = ScriptRuntimeHostServices()
        assertNull(services.get(ScriptRuntimeHostServices.Slot.GALLERY))
        services.create(ScriptRuntimeHostServices.Slot.GALLERY, context, runtime)
        val service = services.get(ScriptRuntimeHostServices.Slot.GALLERY) as Service
        assertEquals(1, created)
        assertSame(context, service.context)
        assertSame(runtime, service.runtime)
        assertSame(service, services.get(ScriptRuntimeHostServices.Slot.GALLERY))
        // Each runtime gets its own service. zh-CN: 每个运行时得到自己的服务.
        val other = ScriptRuntimeHostServices().apply { create(ScriptRuntimeHostServices.Slot.GALLERY, context, runtime) }
        assertEquals(2, created)
        assertTrue(other.get(ScriptRuntimeHostServices.Slot.GALLERY) !== service)
        // A slot is created once per runtime. zh-CN: 每个运行时的一个槽位只创建一次.
        assertThrows(IllegalStateException::class.java) { services.create(ScriptRuntimeHostServices.Slot.GALLERY, context, runtime) }
    }

    @Test
    fun aSlotWithoutAFactoryStaysEmpty() {
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.TERMINAL) { context, runtime -> Service(context, runtime) }
        val services = ScriptRuntimeHostServices()
        ScriptRuntimeHostServices.Slot.entries.forEach { slot -> services.create(slot, context, runtime) }
        assertNull(services.get(ScriptRuntimeHostServices.Slot.INSTALLER))
        assertNull(services.get(ScriptRuntimeHostServices.Slot.GALLERY))
        assertTrue(services.get(ScriptRuntimeHostServices.Slot.TERMINAL) is Service)
        assertFalse(ScriptRuntimeHostServices.isRegistered(ScriptRuntimeHostServices.Slot.INSTALLER))
        // The close stages of the empty slots do nothing. zh-CN: 空槽位的关闭阶段什么也不做.
        services.close(ScriptRuntimeHostServices.Slot.INSTALLER)
        services.close(ScriptRuntimeHostServices.Slot.GALLERY)
    }

    @Test
    fun theCloseStageClosesTheServiceAndKeepsIt() {
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.INSTALLER) { context, runtime -> Service(context, runtime) }
        val services = ScriptRuntimeHostServices().apply { create(ScriptRuntimeHostServices.Slot.INSTALLER, context, runtime) }
        val service = services.get(ScriptRuntimeHostServices.Slot.INSTALLER) as Service
        services.close(ScriptRuntimeHostServices.Slot.INSTALLER)
        assertEquals(1, service.closed)
        assertSame("a closed service stays, as the field kept it", service, services.get(ScriptRuntimeHostServices.Slot.INSTALLER))
    }

    @Test
    fun aTestPutsAServiceIntoAnEmptySlotOnly() {
        val services = ScriptRuntimeHostServices()
        val service = Service(context, runtime)
        services.put(ScriptRuntimeHostServices.Slot.TERMINAL, service)
        assertSame(service, services.get(ScriptRuntimeHostServices.Slot.TERMINAL))
        assertThrows(IllegalStateException::class.java) { services.put(ScriptRuntimeHostServices.Slot.TERMINAL, Service(context, runtime)) }
    }

}
