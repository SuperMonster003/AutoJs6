package org.autojs.autojs.core.plugin.center.download

/**
 * The retention rules of the plugin package store (plugin-center D3, P1.5), as a pure function of the entries, the clock,
 * the installed versions and the newest versions in the index:
 * - a package whose exact version is installed, or whose plugin has a newer release in the index, is deleted;
 * - a package not used for [Limits.maxIdleMillis] (7 days) is deleted, an unfinished `.part` older than [Limits.partMaxAgeMillis] (3 days) too;
 * - above [Limits.maxTotalBytes] (2 GiB) packages are evicted, prefetched ones first, then the least recently used;
 * - entries in use (downloading, verifying, installing) are never touched; recently used ones ([Limits.recentUseMillis]) are
 *   not evicted for the limit or as superseded, as an installer may still read them.
 * Damaged entries and files of the old flat layout are deleted when not in use.
 *
 * zh-CN: 安装包仓库的保留规则 (plugin-center D3, P1.5), 是条目, 时钟, 已安装版本与索引最新版本的纯函数:
 * 精确版本已安装, 或插件在索引中有更新版本的安装包删除; 超过 [Limits.maxIdleMillis] (7 天) 未使用的安装包删除, 超过 [Limits.partMaxAgeMillis] (3 天) 的未完成
 * `.part` 也删除; 总量超过 [Limits.maxTotalBytes] (2 GiB) 时驱逐安装包, 先驱逐预下载的, 再按最久未使用; 正在使用 (下载, 校验, 安装) 的条目从不动,
 * 最近使用过的 ([Limits.recentUseMillis]) 不因超限或被取代而删除, 安装器可能仍在读取. 损坏的条目与旧平铺布局的文件在未使用时删除.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginPackageRetention {

    const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    data class Limits(
        val maxIdleMillis: Long = 7 * DAY_MILLIS,
        val partMaxAgeMillis: Long = 3 * DAY_MILLIS,
        val maxTotalBytes: Long = 2L * 1024L * 1024L * 1024L,
        val recentUseMillis: Long = 5L * 60L * 1000L,
    )

    enum class Reason { DAMAGED, INSTALLED, SUPERSEDED, IDLE, PART_EXPIRED, OVER_LIMIT }

    /** Delete the whole entry [key], or only its `.part` when [partOnly]. zh-CN: 删除整个条目 [key], [partOnly] 时只删除其 `.part`. */
    data class Decision(val key: String, val reason: Reason, val partOnly: Boolean = false, val bytes: Long = 0L)

    fun plan(
        entries: List<PluginPackageStore.EntryInfo>,
        now: Long,
        isInUse: (String) -> Boolean,
        installedVersionCode: (String) -> Long?,
        newestIndexVersionCode: (String) -> Long?,
        limits: Limits = Limits(),
    ): List<Decision> {
        val decisions = ArrayList<Decision>()
        val remaining = ArrayList<PluginPackageStore.EntryInfo>()
        for (entry in entries) {
            if (isInUse(entry.key)) {
                remaining += entry
                continue
            }
            val meta = entry.meta
            val recent = now - entry.lastUsedAt < limits.recentUseMillis
            val packageName = meta?.packageName
            val versionCode = meta?.versionCode?.takeIf { it > 0 }
            val reason = when {
                meta == null -> Reason.DAMAGED
                packageName != null && versionCode != null && installedVersionCode(packageName) == versionCode -> Reason.INSTALLED
                !recent && packageName != null && versionCode != null && (newestIndexVersionCode(packageName) ?: Long.MIN_VALUE) > versionCode -> Reason.SUPERSEDED
                entry.hasPackage && now - entry.lastUsedAt > limits.maxIdleMillis -> Reason.IDLE
                !entry.hasPackage && entry.hasPart && now - entry.partModified > limits.partMaxAgeMillis -> Reason.PART_EXPIRED
                else -> null
            }
            if (reason != null) {
                decisions += Decision(entry.key, reason, bytes = entry.totalBytes)
                continue
            }
            if (entry.hasPackage && entry.hasPart && now - entry.partModified > limits.partMaxAgeMillis) {
                // A stale download of a newer copy next to a finished package (a URL package whose server changed).
                // zh-CN: 已完成的安装包旁边过期的新副本下载 (服务器内容已变化的 URL 安装包).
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
                .sortedWith(compareBy<PluginPackageStore.EntryInfo> { if (it.meta?.origin == PluginPackageMeta.Origin.PREFETCH) 0 else 1 }.thenBy { it.lastUsedAt })
            for (entry in candidates) {
                if (total <= limits.maxTotalBytes) break
                decisions += Decision(entry.key, Reason.OVER_LIMIT, bytes = entry.totalBytes)
                total -= entry.totalBytes
            }
        }
        return decisions
    }

}
