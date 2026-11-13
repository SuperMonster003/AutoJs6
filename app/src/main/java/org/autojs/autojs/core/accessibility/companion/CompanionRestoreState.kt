package org.autojs.autojs.core.accessibility.companion

/**
 * What the host remembers between companion passes (Q107): the companions found by the last discovery, so that the
 * frequent restore-only passes need not bind every INFO service, and the recent restores of each companion, so that a
 * companion the system keeps dropping (a crash loop, another app removing it) is not rewritten without end.
 * Android-free so that it is unit tested.
 * zh-CN: 宿主在伴生轮次之间记住的内容 (Q107): 上次发现的伴生插件, 使频繁的只恢复轮次无需逐个绑定 INFO 服务; 以及每个伴生插件
 * 最近的恢复记录, 使系统反复移除的伴生插件 (崩溃循环, 其他应用移除) 不会被无休止地改写. 不依赖 Android, 便于单元测试.
 *
 * Created by SuperMonster003 on Nov 12, 2026.
 */
class CompanionRestoreState(
    private val maxRestores: Int = MAX_RESTORES,
    private val windowMillis: Long = RESTORE_WINDOW_MILLIS,
) {

    private val known = LinkedHashMap<String, AccessibilityCompanionPolicy.Companion>()
    private val seen = HashSet<String>()
    private val restores = HashMap<String, ArrayDeque<Long>>()
    private var discovered = false

    /** The companions of the last discovery, or null before the first one. zh-CN: 上次发现的伴生插件, 首次发现前为 null. */
    @Synchronized
    fun known(): List<AccessibilityCompanionPolicy.Companion>? = if (discovered) known.values.toList() else null

    /**
     * Whether what [packageName] describes is known: its plugin info was read (as a companion or not), or it could not
     * be bound but an earlier read is kept. A package never read stays unseen, so that a later pass discovers it again.
     * zh-CN: [packageName] 的描述是否已知: 读到过其插件信息 (无论是否为伴生插件), 或无法绑定但沿用了此前的读取结果.
     * 从未读到的包保持未知, 以便之后的轮次重新发现.
     */
    @Synchronized
    fun isSeen(packageName: String): Boolean = packageName in seen

    /**
     * Replaces the known companions with the result of one discovery: [found] maps every package whose plugin info was
     * read to its companion (null when the info describes none); the packages in [unreachable] are installed but their
     * INFO service could not be bound (a stopped package on some systems) and keep what an earlier discovery found.
     * An unreachable package without an earlier companion stays unseen: when AutoJs6 starts while a companion is
     * stopped, the companion is found once it runs again. Returns the companions now known.
     * zh-CN: 用一次发现的结果替换已知伴生插件: [found] 把每个读到插件信息的包映射到其伴生描述 (信息不描述伴生时为 null);
     * [unreachable] 中的包已安装, 但其 INFO 服务无法绑定 (部分系统上处于停止状态的包), 沿用此前发现的结果.
     * 此前没有伴生描述的无法绑定的包保持未知: AutoJs6 启动时伴生插件处于停止状态的, 待其再次运行后即可被发现. 返回当前已知的伴生插件.
     */
    @Synchronized
    fun update(found: Map<String, AccessibilityCompanionPolicy.Companion?>, unreachable: Collection<String>): List<AccessibilityCompanionPolicy.Companion> {
        val next = LinkedHashMap<String, AccessibilityCompanionPolicy.Companion>()
        found.forEach { (packageName, companion) -> if (companion != null) next[packageName] = companion }
        unreachable.forEach { packageName -> known[packageName]?.let { next[packageName] = it } }
        known.clear()
        known.putAll(next)
        seen.clear()
        seen.addAll(found.keys)
        seen.addAll(unreachable.filter { it in next })
        restores.keys.retainAll(seen)
        discovered = true
        return next.values.toList()
    }

    /** Records a fresh read of one package; null when it no longer describes a companion. zh-CN: 记录对单个包的重新读取; 不再描述伴生插件时为 null. */
    @Synchronized
    fun refresh(packageName: String, companion: AccessibilityCompanionPolicy.Companion?) {
        if (companion == null) known.remove(packageName) else known[packageName] = companion
        seen.add(packageName)
    }

    /**
     * Takes one restore of [packageName] at [nowMillis] (a monotonic clock) unless [maxRestores] were already taken
     * within [windowMillis].
     * zh-CN: 在 [nowMillis] (单调时钟) 为 [packageName] 占用一次恢复, 除非 [windowMillis] 内已占用 [maxRestores] 次.
     */
    @Synchronized
    fun tryAcquireRestore(packageName: String, nowMillis: Long): Boolean {
        val history = restores.getOrPut(packageName) { ArrayDeque() }
        while (history.isNotEmpty() && nowMillis - history.first() >= windowMillis) history.removeFirst()
        if (history.size >= maxRestores) return false
        history.addLast(nowMillis)
        return true
    }

    /**
     * The companions whose stop notice was shown for the current stop (Q128). Kept across discoveries: a companion
     * whose INFO service cannot be bound while it is stopped still has its notice cleared once it runs again.
     * zh-CN: 当前这次停止已显示过停止通知的伴生插件 (Q128). 不随发现结果修剪: 停止期间无法绑定 INFO 服务的伴生插件, 恢复运行后
     * 仍会撤掉其通知.
     */
    private val noticed = LinkedHashSet<String>()

    /** The pending notice check of each companion; a newer stop replaces an older check. zh-CN: 每个伴生插件待执行的通知检查; 新的停止会替换旧的检查. */
    private val noticeChecks = HashMap<String, Long>()
    private var nextNoticeCheck = 0L

    @Synchronized
    fun isNoticed(packageName: String): Boolean = packageName in noticed

    @Synchronized
    fun noticed(): List<String> = noticed.toList()

    @Synchronized
    fun markNoticed(packageName: String) {
        noticed.add(packageName)
    }

    @Synchronized
    fun clearNoticed(packageName: String) {
        noticed.remove(packageName)
    }

    /**
     * Arms a notice check of [packageName] and returns its token; an earlier check of the same package that has not run
     * yet is superseded, so that a burst of passes leads to one check.
     * zh-CN: 为 [packageName] 安排一次通知检查并返回其令牌; 同一个包尚未执行的较早检查随之作废, 使一阵轮次只产生一次检查.
     */
    @Synchronized
    fun armNoticeCheck(packageName: String): Long {
        val token = ++nextNoticeCheck
        noticeChecks[packageName] = token
        return token
    }

    /** Whether the check with [token] is still the latest one of [packageName]; it is consumed when it is. zh-CN: [token] 对应的检查是否仍是 [packageName] 最新的一次; 是则将其消耗. */
    @Synchronized
    fun takeNoticeCheck(packageName: String, token: Long): Boolean {
        if (noticeChecks[packageName] != token) return false
        noticeChecks.remove(packageName)
        return true
    }

    /**
     * Drops the pending notice check of [packageName]: its service was seen running, so the stop the check belongs to is
     * over; a later stop arms a new check.
     * zh-CN: 撤销 [packageName] 待执行的通知检查: 已看到其服务在运行, 该检查所属的那次停止已经结束; 之后的停止会重新安排检查.
     */
    @Synchronized
    fun cancelNoticeCheck(packageName: String) {
        noticeChecks.remove(packageName)
    }

    companion object {
        const val MAX_RESTORES = 5
        const val RESTORE_WINDOW_MILLIS = 10 * 60_000L
    }

}
