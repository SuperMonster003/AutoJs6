package org.autojs.plugin.downloadkit

/**
 * The retention rules of a [DownloadStore] (plugin-center D3, T20), as a pure function of the entries and the clock, with
 * the limits and an optional [Rule] given by the caller:
 * - an entry without readable metadata is deleted (DAMAGED);
 * - then the caller's [Rule] may delete it (RULE, e.g. Plugin Center deletes installed and superseded packages);
 * - a finished file not used for [Limits.maxIdleMillis] is deleted, an unfinished `.part` older than [Limits.partMaxAgeMillis] too;
 * - above [Limits.maxTotalBytes] files are evicted, prefetched ones first, then the least recently used;
 * - entries in use are never touched; recently used ones ([Limits.recentUseMillis]) are not evicted for the limit.
 *
 * zh-CN: [DownloadStore] 的保留规则 (plugin-center D3, T20), 是条目与时钟的纯函数, 上限与可选的 [Rule] 由调用方给出: 没有可读元数据的条目删除 (DAMAGED);
 * 然后由调用方的 [Rule] 决定是否删除 (RULE, 例如插件中心删除已安装与被取代的安装包); 超过 [Limits.maxIdleMillis] 未使用的已完成文件删除, 超过
 * [Limits.partMaxAgeMillis] 的未完成 `.part` 也删除; 总量超过 [Limits.maxTotalBytes] 时驱逐文件, 先驱逐预下载的, 再按最久未使用; 正在使用的条目从不动,
 * 最近使用过的 ([Limits.recentUseMillis]) 不因超限而驱逐.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object DownloadRetention {

    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    /**
     * The limits; the defaults have no total limit (Plugin Center passes 2 GiB, D3).
     * zh-CN: 上限; 默认不限总量 (插件中心传入 2 GiB, D3).
     */
    data class Limits(
        val maxIdleMillis: Long = 7 * DAY_MILLIS,
        val partMaxAgeMillis: Long = 3 * DAY_MILLIS,
        val maxTotalBytes: Long = Long.MAX_VALUE,
        val recentUseMillis: Long = 5L * 60L * 1000L,
    )

    enum class Reason { DAMAGED, RULE, IDLE, PART_EXPIRED, OVER_LIMIT }

    /**
     * Delete the whole entry [key], or only its `.part` when [partOnly]; [rule] is the name the [Rule] gave for [Reason.RULE].
     * zh-CN: 删除整个条目 [key], [partOnly] 时只删除其 `.part`; [rule] 是 [Rule] 为 [Reason.RULE] 给出的名称.
     */
    data class Decision(val key: String, val reason: Reason, val partOnly: Boolean = false, val bytes: Long = 0L, val rule: String? = null)

    /**
     * A rule of the caller, checked for each entry with readable metadata that is not in use, before the idle and `.part`
     * rules. [recentlyUsed] tells whether the entry was used within [Limits.recentUseMillis]. Returns the name of the
     * reason to delete the entry, or null to keep checking.
     * zh-CN: 调用方的规则, 对每个有可读元数据且未在使用的条目, 在闲置与 `.part` 规则之前检查. [recentlyUsed] 表示条目是否在 [Limits.recentUseMillis] 内
     * 用过. 返回删除条目的原因名称, 返回 null 时继续检查.
     */
    fun interface Rule {
        fun check(entry: DownloadStore.EntryInfo, recentlyUsed: Boolean): String?

        companion object {
            @JvmField
            val NONE = Rule { _, _ -> null }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun plan(
        entries: List<DownloadStore.EntryInfo>,
        now: Long,
        isInUse: (String) -> Boolean,
        limits: Limits = Limits(),
        rule: Rule = Rule.NONE,
    ): List<Decision> {
        val decisions = ArrayList<Decision>()
        val remaining = ArrayList<DownloadStore.EntryInfo>()
        for (entry in entries) {
            if (isInUse(entry.key)) {
                remaining += entry
                continue
            }
            val recent = now - entry.lastUsedAt < limits.recentUseMillis
            var ruleName: String? = null
            val reason = when {
                entry.meta == null -> Reason.DAMAGED
                rule.check(entry, recent)?.also { ruleName = it } != null -> Reason.RULE
                entry.hasFile && now - entry.lastUsedAt > limits.maxIdleMillis -> Reason.IDLE
                !entry.hasFile && entry.hasPart && now - entry.partModified > limits.partMaxAgeMillis -> Reason.PART_EXPIRED
                else -> null
            }
            if (reason != null) {
                decisions += Decision(entry.key, reason, bytes = entry.totalBytes, rule = ruleName)
                continue
            }
            if (entry.hasFile && entry.hasPart && now - entry.partModified > limits.partMaxAgeMillis) {
                // A stale download of a newer copy next to a finished file (a URL file whose server changed).
                // zh-CN: 已完成的文件旁边过期的新副本下载 (服务器内容已变化的 URL 文件).
                decisions += Decision(entry.key, Reason.PART_EXPIRED, partOnly = true, bytes = entry.partBytes)
                remaining += entry.copy(partBytes = 0L)
                continue
            }
            remaining += entry
        }
        var total = remaining.sumOf { it.totalBytes }
        if (total > limits.maxTotalBytes) {
            val candidates = remaining
                .filter { !isInUse(it.key) && now - it.lastUsedAt >= limits.recentUseMillis }
                .sortedWith(compareBy<DownloadStore.EntryInfo> { if (it.meta?.origin == DownloadMeta.Origin.PREFETCH) 0 else 1 }.thenBy { it.lastUsedAt })
            for (entry in candidates) {
                if (total <= limits.maxTotalBytes) break
                decisions += Decision(entry.key, Reason.OVER_LIMIT, bytes = entry.totalBytes)
                total -= entry.totalBytes
            }
        }
        return decisions
    }

}
