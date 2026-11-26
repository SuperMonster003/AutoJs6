package org.autojs.autojs.runtime

import java.io.Closeable
import java.util.EnumMap
import java.util.EnumSet

/**
 * The services of the AutoJs6-only plugin modules (`installer`, `gallery`, `terminal`) that a script runtime holds and closes
 * on exit (docs/inrt-slim/ROADMAP.md D54, P6.24). The runtime no longer creates them: the module that needs one hands its
 * factory to [obtain] on first use, so a packaged app, whose template has no such module, never creates or references them.
 * A slot closed by [close] stays closed: a later [obtain] creates the service and closes it at once, as the old field was a
 * closed service after the script exited.
 *
 * zh-CN: 脚本运行时持有并在退出时关闭的 AutoJs6 专用插件模块服务 (`installer`, `gallery`, `terminal`; docs/inrt-slim/ROADMAP.md D54, P6.24).
 * 运行时不再创建它们: 需要服务的模块在首次使用时把自己的工厂交给 [obtain], 因此模板里没有这些模块的打包应用既不创建也不引用它们.
 * 被 [close] 关闭的槽位保持关闭: 之后的 [obtain] 会创建服务并立即关闭, 与原字段在脚本退出后是已关闭的服务一致.
 */
internal class ScriptRuntimeHostServices {

    /** The slots, one per service. zh-CN: 槽位, 每个服务一个. */
    enum class Slot { INSTALLER, GALLERY, TERMINAL }

    private val lock = Any()
    private val services = EnumMap<Slot, Closeable>(Slot::class.java)
    private val closed = EnumSet.noneOf(Slot::class.java)

    /**
     * The service of [slot], created by [factory] on first use.
     *
     * zh-CN: [slot] 的服务, 首次使用时由 [factory] 创建.
     */
    fun <T : Closeable> obtain(slot: Slot, factory: () -> T): T {
        val created: T
        synchronized(lock) {
            @Suppress("UNCHECKED_CAST")
            (services[slot] as T?)?.let { return it }
            created = factory()
            services[slot] = created
            if (slot !in closed) return created
        }
        created.close()
        return created
    }

    /**
     * The service of [slot] if one was created, for tests and diagnostics.
     *
     * zh-CN: [slot] 已创建的服务, 供测试与诊断使用.
     */
    fun peek(slot: Slot): Closeable? = synchronized(lock) { services[slot] }

    /**
     * Closes the service of [slot] if one was created, and keeps the slot closed.
     *
     * zh-CN: 关闭 [slot] 已创建的服务, 并让该槽位保持关闭.
     */
    fun close(slot: Slot) {
        val service = synchronized(lock) {
            closed += slot
            services[slot]
        }
        service?.close()
    }

}
