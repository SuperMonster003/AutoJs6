package org.autojs.autojs.core.plugin.guide

import java.util.WeakHashMap

/**
 * Bookkeeping of [MissingPluginGuide], free of Android types so that JVM tests can drive it (docs/feedback-680/ROADMAP.md
 * P5.1). A run is any object identifying one script run (its ScriptRuntime, or its engine when the engine has no
 * runtime); runs are held weakly. Each run is guided at most once: plugins reported while its guide is pending or shown
 * are merged into it, reports after the guide ended are dropped. Plugins the user silenced ([suppress]) are dropped for
 * every run until the process ends.
 *
 * zh-CN: [MissingPluginGuide] 的账本, 不含 Android 类型, 便于 JVM 测试 (docs/feedback-680/ROADMAP.md P5.1). 一次运行是能标识一次脚本运行的
 * 任意对象 (其 ScriptRuntime, 引擎没有运行时则为引擎本身), 以弱引用持有. 每次运行最多引导一次: 引导待显示或显示中时上报的插件并入其中,
 * 引导结束后的上报丢弃. 用户屏蔽的插件 ([suppress]) 在进程结束前对所有运行都丢弃.
 */
class MissingPluginGuideLedger {

    data class Plugin(val packageName: String, val title: String)

    enum class Phase { NEW, PENDING, SHOWING, DONE }

    /** The guide state of one run; it does not reference the run object. zh-CN: 一次运行的引导状态, 不引用运行对象本身. */
    class Run internal constructor() {
        internal val plugins = LinkedHashMap<String, Plugin>()
        var phase: Phase = Phase.NEW
            internal set
    }

    enum class Offer {
        /** Nothing new for this run. zh-CN: 对该运行没有新内容. */
        NONE,

        /** The first report of this run: present the guide. zh-CN: 该运行的首次上报: 显示引导. */
        PRESENT,

        /** New plugins joined a pending or shown guide: refresh it. zh-CN: 新插件并入待显示或显示中的引导: 刷新它. */
        REFRESH,
    }

    private val lock = Any()

    private val runs = WeakHashMap<Any, Run>()

    private val suppressed = HashSet<String>()

    /** Records [plugins] for [runKey] and returns the run with what to do next. zh-CN: 为 [runKey] 记录 [plugins], 返回该运行与下一步. */
    fun offer(runKey: Any, plugins: Collection<Plugin>): Pair<Run, Offer>? = synchronized(lock) {
        val fresh = plugins.filter { it.packageName !in suppressed }
        if (fresh.isEmpty()) return null
        val run = runs.getOrPut(runKey) { Run() }
        if (run.phase == Phase.DONE) return run to Offer.NONE
        var added = false
        fresh.forEach { if (run.plugins.putIfAbsent(it.packageName, it) == null) added = true }
        when {
            !added -> run to Offer.NONE
            run.phase == Phase.NEW -> run.also { it.phase = Phase.PENDING } to Offer.PRESENT
            else -> run to Offer.REFRESH
        }
    }

    /** The plugins of [run] that are not silenced, in report order. zh-CN: [run] 中未被屏蔽的插件, 按上报顺序. */
    fun pluginsOf(run: Run): List<Plugin> = synchronized(lock) {
        run.plugins.values.filter { it.packageName !in suppressed }
    }

    fun markShowing(run: Run) = synchronized(lock) {
        if (run.phase != Phase.DONE) run.phase = Phase.SHOWING
    }

    fun finish(run: Run) = synchronized(lock) {
        run.phase = Phase.DONE
    }

    /** Silences [packageNames] for every run until the process ends. zh-CN: 在进程结束前对所有运行屏蔽 [packageNames]. */
    fun suppress(packageNames: Collection<String>) = synchronized(lock) {
        suppressed.addAll(packageNames)
    }

    fun isSuppressed(packageName: String): Boolean = synchronized(lock) { packageName in suppressed }

}
