package org.autojs.autojs.runtime

import android.content.Context
import androidx.annotation.VisibleForTesting
import java.io.Closeable
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap

/**
 * The services of the AutoJs6-only plugin modules (`installer`, `gallery`, `terminal`) that a script runtime holds and closes
 * on exit (docs/inrt-slim/ROADMAP.md D54, D62). The runtime does not reference the service classes: each flavor registers
 * the factories it has ([register], from `FlavorRegistrations.install`; AutoJs6 registers all three, a packaged app none),
 * and the runtime constructor calls [create] for each slot where it created the service before P6.24, so a service is
 * created on the same thread, in the same order and closed at the same stage as when it was a field.
 *
 * zh-CN: 脚本运行时持有并在退出时关闭的 AutoJs6 专用插件模块服务 (`installer`, `gallery`, `terminal`; docs/inrt-slim/ROADMAP.md D54, D62).
 * 运行时不引用这些服务类: 每个风味登记自己有的工厂 ([register], 在 `FlavorRegistrations.install` 中; AutoJs6 登记全部三个, 打包应用一个也不登记),
 * 运行时的构造函数在 P6.24 之前创建该服务的位置对每个槽位调用 [create], 因此服务的创建线程, 次序与关闭阶段都与它还是字段时一样.
 */
internal class ScriptRuntimeHostServices {

    /** The slots, one per service. zh-CN: 槽位, 每个服务一个. */
    enum class Slot { INSTALLER, GALLERY, TERMINAL }

    /** Creates the service of a slot for a runtime. zh-CN: 为一个运行时创建某个槽位的服务. */
    fun interface Factory {
        fun create(context: Context, runtime: ScriptRuntime): Closeable
    }

    private val lock = Any()
    private val services = EnumMap<Slot, Closeable>(Slot::class.java)

    /**
     * Creates the service of [slot] for [runtime] with the factory the flavor registered, and does nothing in a flavor
     * that registered none; called once per slot by the runtime constructor.
     *
     * zh-CN: 用风味登记的工厂为 [runtime] 创建 [slot] 的服务, 风味没有登记时什么也不做; 由运行时的构造函数对每个槽位调用一次.
     */
    fun create(slot: Slot, context: Context, runtime: ScriptRuntime) {
        val factory = factories[slot] ?: return
        put(slot, factory.create(context, runtime))
    }

    /**
     * The service of [slot], or null in a flavor without it. A closed service stays here, as the field kept it.
     *
     * zh-CN: [slot] 的服务, 风味没有它时为 null. 已关闭的服务仍留在这里, 与原字段一样.
     */
    fun get(slot: Slot): Closeable? = synchronized(lock) { services[slot] }

    /**
     * Puts [service] into the empty slot [slot]: used by [create], and by tests that build a runtime without its constructor.
     *
     * zh-CN: 把 [service] 放入空槽位 [slot]: 供 [create] 使用, 也供不经构造函数创建运行时的测试使用.
     */
    fun put(slot: Slot, service: Closeable) {
        synchronized(lock) {
            val held = services[slot]
            check(held == null) { "the slot $slot already holds $held" }
            services[slot] = service
        }
    }

    /**
     * Closes the service of [slot] if there is one (the runtime's close stage of that service).
     *
     * zh-CN: 关闭 [slot] 的服务 (若有; 运行时关闭该服务的阶段).
     */
    fun close(slot: Slot) {
        get(slot)?.close()
    }

    companion object {

        private val factories = ConcurrentHashMap<Slot, Factory>()

        /**
         * Registers the factory of [slot] for the runtimes created afterwards; called by the flavor's `FlavorRegistrations.install`.
         *
         * zh-CN: 为之后创建的运行时登记 [slot] 的工厂; 由风味的 `FlavorRegistrations.install` 调用.
         */
        @JvmStatic
        fun register(slot: Slot, factory: Factory) {
            factories[slot] = factory
        }

        /** Whether the flavor registered a factory for [slot]. zh-CN: 风味是否登记了 [slot] 的工厂. */
        @JvmStatic
        fun isRegistered(slot: Slot): Boolean = factories.containsKey(slot)

        /** Removes and returns the factory of [slot], for tests. zh-CN: 移除并返回 [slot] 的工厂, 供测试使用. */
        @VisibleForTesting
        @JvmStatic
        fun unregister(slot: Slot): Factory? = factories.remove(slot)

    }

}
