package org.autojs.autojs.core.plugin

/**
 * When [PluginAutoWake] may wake a plugin whose binding was refused, without Android types so JVM tests can drive it.
 * A wake that helped costs nothing; a wake after which the binding was still refused makes the package wait
 * [backoffMillis] before the next wake, so a plugin whose wake never helps is not started again on every call.
 * zh-CN: [PluginAutoWake] 何时可以唤醒绑定被拒的插件; 不含 Android 类型, 便于 JVM 测试. 有效的唤醒没有代价; 唤醒后绑定仍被拒时,
 * 该包在 [backoffMillis] 内不再唤醒, 因此唤醒无效的插件不会在每次调用时都被再次启动.
 */
class PluginWakePolicy(
    private val backoffMillis: Long = DEFAULT_BACKOFF_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val failedAt = HashMap<String, Long>()

    /** False while a recent wake of [packageName] did not help. zh-CN: 最近一次唤醒无效时为 false. */
    fun mayWake(packageName: String): Boolean = synchronized(failedAt) {
        val failed = failedAt[packageName] ?: return true
        clock() - failed >= backoffMillis
    }

    /**
     * Whether a wake of [packageName] did not help less than [windowMillis] ago.
     * zh-CN: [packageName] 是否在不到 [windowMillis] 之前有过无效的唤醒.
     */
    fun failedWithin(packageName: String, windowMillis: Long): Boolean = synchronized(failedAt) {
        val failed = failedAt[packageName] ?: return false
        clock() - failed < windowMillis
    }

    /** The binding succeeded after the wake. zh-CN: 唤醒后绑定成功. */
    fun onWakeHelped(packageName: String): Unit = synchronized(failedAt) { failedAt.remove(packageName) }

    /** The wake could not start, or the binding was still refused after it. zh-CN: 无法唤醒, 或唤醒后绑定仍被拒. */
    fun onWakeFailed(packageName: String): Unit = synchronized(failedAt) { failedAt[packageName] = clock() }

    companion object {
        const val DEFAULT_BACKOFF_MILLIS = 60_000L

        /**
         * Pauses before each binding attempt after a wake: the plugin process usually answers after 300 ms; the
         * whole schedule waits 3 s at most.
         * zh-CN: 唤醒后每次绑定前的等待: 插件进程通常在 300 ms 后可用; 整个序列最多等待 3 s.
         */
        val RETRY_DELAYS_MS = longArrayOf(300L, 400L, 800L, 1500L)

        /**
         * The pause before the one binding attempt after waking an official plugin whose binding threw a
         * SecurityException (docs/issues/ROADMAP.md D26): long enough for a cold plugin process to start.
         * zh-CN: 官方插件的绑定抛出 SecurityException 并被唤醒后, 唯一一次绑定前的等待 (docs/issues/ROADMAP.md D26): 足够冷启动插件进程.
         */
        const val DENIED_RETRY_DELAY_MS = 1_000L

        /**
         * How long after a wake that did not help the same plugin is not woken again: a denied binding (a
         * SecurityException) in any scope (docs/issues/ROADMAP.md D26), and a refused binding (`bindService` returned
         * false) in the [PluginAutoWake.UserRequest] scope, which ignores the backoff (D32). One user action may bind
         * several times (the plugin selection discovers the plugins once more after a failure), and it should wake the
         * plugin once; the first wake of a plugin whose wakes helped so far is never held back.
         * zh-CN: 唤醒无效后, 同一插件在多长时间内不再唤醒: 被拒 (SecurityException) 的绑定在任何模式下 (docs/issues/ROADMAP.md D26),
         * 被拒绝 (`bindService` 返回 false) 的绑定在不受退避限制的 [PluginAutoWake.UserRequest] 模式下 (D32). 一次用户操作可能多次绑定
         * (插件选择在失败后会重新发现一次插件), 只应唤醒一次; 此前唤醒都有效的插件, 第一次唤醒从不被拦下.
         */
        const val REPEAT_WINDOW_MS = 5_000L
    }
}
