package org.autojs.autojs.core.plugin.center.download

import org.autojs.plugin.downloadkit.DownloadRetention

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
 * Since plugin-center P10.1 (T18, T20) the generic rules are those of [DownloadRetention] of the shared download kit; this
 * object adds the plugin rules (INSTALLED, SUPERSEDED) as a [DownloadRetention.Rule] and the limits of D3.
 * zh-CN: plugin-center P10.1 (T18, T20) 起通用规则即共用下载库的 [DownloadRetention]; 本对象以一条 [DownloadRetention.Rule] 加上插件规则 (INSTALLED,
 * SUPERSEDED) 与 D3 的上限.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) as of Nov 16, 2026.
 */
object PluginPackageRetention {

    const val DAY_MILLIS = DownloadRetention.DAY_MILLIS

    data class Limits(
        val maxIdleMillis: Long = 7 * DAY_MILLIS,
        val partMaxAgeMillis: Long = 3 * DAY_MILLIS,
        val maxTotalBytes: Long = 2L * 1024L * 1024L * 1024L,
        val recentUseMillis: Long = 5L * 60L * 1000L,
    ) {
        internal fun toCore() = DownloadRetention.Limits(maxIdleMillis, partMaxAgeMillis, maxTotalBytes, recentUseMillis)
    }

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
    ): List<Decision> = DownloadRetention.plan(entries.map { it.toCore() }, now, isInUse, limits.toCore(), rule(installedVersionCode, newestIndexVersionCode))
        .map(::decisionOf)

    /**
     * The plugin rules, checked after DAMAGED and before IDLE as in P1: a package whose exact version is installed, or (when
     * not used recently) whose plugin has a newer release in the index.
     * zh-CN: 插件规则, 与 P1 相同地在 DAMAGED 之后, IDLE 之前检查: 精确版本已安装的安装包, 或 (最近未使用时) 插件在索引中有更新版本的安装包.
     */
    internal fun rule(installedVersionCode: (String) -> Long?, newestIndexVersionCode: (String) -> Long?) = DownloadRetention.Rule { entry, recent ->
        val meta = entry.meta
        val packageName = meta?.string(PluginPackageMeta.PACKAGE_NAME)
        val versionCode = meta?.long(PluginPackageMeta.VERSION_CODE)?.takeIf { it > 0 }
        when {
            packageName == null || versionCode == null -> null
            installedVersionCode(packageName) == versionCode -> Reason.INSTALLED.name
            !recent && (newestIndexVersionCode(packageName) ?: Long.MIN_VALUE) > versionCode -> Reason.SUPERSEDED.name
            else -> null
        }
    }

    internal fun decisionOf(decision: DownloadRetention.Decision) = Decision(
        key = decision.key,
        reason = when (decision.reason) {
            DownloadRetention.Reason.DAMAGED -> Reason.DAMAGED
            DownloadRetention.Reason.RULE -> Reason.valueOf(decision.rule!!)
            DownloadRetention.Reason.IDLE -> Reason.IDLE
            DownloadRetention.Reason.PART_EXPIRED -> Reason.PART_EXPIRED
            DownloadRetention.Reason.OVER_LIMIT -> Reason.OVER_LIMIT
        },
        partOnly = decision.partOnly,
        bytes = decision.bytes,
    )

}
