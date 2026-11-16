package org.autojs.plugin.downloadkit

import org.autojs.plugin.downloadkit.DownloadRetention.DAY_MILLIS
import org.autojs.plugin.downloadkit.DownloadRetention.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P10.1 / P10.3 (T18, T20): the generic retention rules with an injected clock: damaged entries, the caller's
 * rule before the idle rules, 7 days unused, `.part` after 3 days, the total limit evicting prefetched files first and
 * then the least recently used, no total limit by default, and entries in use or used recently left alone.
 *
 * zh-CN: plugin-center P10.1 / P10.3 (T18, T20): 用注入的时钟验证通用保留规则: 损坏的条目, 调用方规则先于闲置规则, 7 天未使用, `.part` 3 天, 总量上限先驱逐
 * 预下载的文件再按最久未使用, 默认不限总量, 以及正在使用或最近用过的条目不动.
 */
class DownloadRetentionTest {

    private val now = 1_800_000_000_000L

    private fun sha(n: Int) = n.toString(16).padStart(64, '0')

    private fun entry(
        n: Int,
        lastUsedAgo: Long = 0L,
        fileBytes: Long = 100L,
        partBytes: Long = 0L,
        partAgo: Long = 0L,
        origin: DownloadMeta.Origin = DownloadMeta.Origin.USER,
        damaged: Boolean = false,
        extras: Map<String, Any?> = emptyMap(),
    ) = DownloadStore.EntryInfo(
        key = sha(n),
        meta = if (damaged) null else DownloadMeta(sha(n), sha256 = sha(n), lastUsedAt = now - lastUsedAgo, origin = origin, extras = extras),
        fileBytes = fileBytes,
        partBytes = partBytes,
        fileModified = if (fileBytes > 0) now - lastUsedAgo else 0L,
        partModified = if (partBytes > 0) now - partAgo else 0L,
    )

    private fun plan(
        vararg entries: DownloadStore.EntryInfo,
        inUse: Set<String> = emptySet(),
        limits: DownloadRetention.Limits = DownloadRetention.Limits(),
        rule: DownloadRetention.Rule = DownloadRetention.Rule.NONE,
    ) = DownloadRetention.plan(entries.toList(), now, { it in inUse }, limits, rule)
        .associate { it.key to Triple(it.reason, it.partOnly, it.rule) }

    @Test
    fun filesUnusedForSevenDaysAndPartsOlderThanThreeDaysAreDeleted() {
        val decisions = plan(
            entry(1, lastUsedAgo = 7 * DAY_MILLIS + 1),
            entry(2, lastUsedAgo = 6 * DAY_MILLIS),
            entry(3, fileBytes = 0, partBytes = 50, partAgo = 3 * DAY_MILLIS + 1, lastUsedAgo = 3 * DAY_MILLIS + 1),
            entry(4, fileBytes = 0, partBytes = 50, partAgo = 2 * DAY_MILLIS, lastUsedAgo = 2 * DAY_MILLIS),
            entry(5, fileBytes = 100, partBytes = 50, partAgo = 4 * DAY_MILLIS, lastUsedAgo = DAY_MILLIS),
            entry(6, damaged = true),
        )
        assertEquals(
            mapOf(
                sha(1) to Triple(Reason.IDLE, false, null),
                sha(3) to Triple(Reason.PART_EXPIRED, false, null),
                sha(5) to Triple(Reason.PART_EXPIRED, true, null),
                sha(6) to Triple(Reason.DAMAGED, false, null),
            ),
            decisions,
        )
    }

    @Test
    fun theRuleOfTheCallerComesAfterDamagedAndBeforeIdle() {
        // e.g. the app update package: delete it once the installed version is not lower (T20).
        // zh-CN: 例如应用更新包: 已安装的版本不低于它时删除 (T20).
        val installed = 120L
        val rule = DownloadRetention.Rule { entry, recent -> if (!recent && (entry.meta?.long("versionCode") ?: Long.MAX_VALUE) <= installed) "INSTALLED_OR_NEWER" else null }
        val decisions = plan(
            entry(1, lastUsedAgo = DAY_MILLIS, extras = mapOf("versionCode" to 120L)),
            entry(2, lastUsedAgo = DAY_MILLIS, extras = mapOf("versionCode" to 121L)),
            entry(3, lastUsedAgo = 8 * DAY_MILLIS, extras = mapOf("versionCode" to 100L)),
            entry(4, lastUsedAgo = 60_000L, extras = mapOf("versionCode" to 100L)),
            entry(5, damaged = true),
            rule = rule,
        )
        assertEquals(
            mapOf(
                sha(1) to Triple(Reason.RULE, false, "INSTALLED_OR_NEWER"),
                sha(3) to Triple(Reason.RULE, false, "INSTALLED_OR_NEWER"),
                sha(5) to Triple(Reason.DAMAGED, false, null),
            ),
            decisions,
        )
    }

    @Test
    fun theLimitEvictsPrefetchedFilesFirstThenTheLeastRecentlyUsed() {
        val decisions = plan(
            entry(1, lastUsedAgo = DAY_MILLIS, fileBytes = 400),
            entry(2, lastUsedAgo = 2 * DAY_MILLIS, fileBytes = 400),
            entry(3, lastUsedAgo = 10_000_000L, fileBytes = 400, origin = DownloadMeta.Origin.PREFETCH),
            entry(4, lastUsedAgo = 60_000L, fileBytes = 400),
            limits = DownloadRetention.Limits(maxTotalBytes = 900),
        )
        assertEquals(mapOf(sha(3) to Triple(Reason.OVER_LIMIT, false, null), sha(2) to Triple(Reason.OVER_LIMIT, false, null)), decisions)
    }

    @Test
    fun thereIsNoTotalLimitByDefault() {
        val decisions = plan(entry(1, fileBytes = 5L shl 30, lastUsedAgo = DAY_MILLIS), entry(2, partBytes = 3L shl 30, fileBytes = 0, lastUsedAgo = DAY_MILLIS, partAgo = DAY_MILLIS))
        assertTrue(decisions.isEmpty())
    }

    @Test
    fun entriesInUseAreNeverTouched() {
        val decisions = plan(
            entry(1, lastUsedAgo = 30 * DAY_MILLIS),
            entry(2, damaged = true),
            entry(3, fileBytes = 10_000),
            inUse = setOf(sha(1), sha(2), sha(3)),
            limits = DownloadRetention.Limits(maxTotalBytes = 1),
            rule = { _, _ -> "ALWAYS" },
        )
        assertTrue(decisions.isEmpty())
    }

}
