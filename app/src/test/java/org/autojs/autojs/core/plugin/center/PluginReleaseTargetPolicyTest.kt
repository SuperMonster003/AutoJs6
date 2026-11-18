package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginReleaseTargetPolicyTest {

    @Test
    fun selectsHighestNonIgnoredUpgrade() {
        val target = PluginReleaseTargetPolicy.resolve(
            releases = listOf(release(11), release(13), release(12)),
            installedVersionCode = 10,
            allowUpdateCheck = true,
            isIgnored = { it == 13L },
        )

        requireNotNull(target)
        assertEquals(12L, target.release.versionCode)
        assertFalse(target.requiresDowngradeReinstall)
    }

    @Test
    fun exposesLowerMatrixMatchAsDowngradeReinstall() {
        val target = PluginReleaseTargetPolicy.resolve(
            releases = listOf(release(680101, matrixMatched = true)),
            installedVersionCode = 681101,
            allowUpdateCheck = true,
            isIgnored = { false },
        )

        requireNotNull(target)
        assertEquals(680101L, target.release.versionCode)
        assertTrue(target.requiresDowngradeReinstall)
    }

    @Test
    fun neverTreatsOrdinaryLowerReleaseAsActionTarget() {
        assertNull(
            PluginReleaseTargetPolicy.resolve(
                releases = listOf(release(9)),
                installedVersionCode = 10,
                allowUpdateCheck = true,
                isIgnored = { false },
            ),
        )
    }

    @Test
    fun equalMatrixMatchRequiresNoAction() {
        assertNull(
            PluginReleaseTargetPolicy.resolve(
                releases = listOf(release(10, matrixMatched = true)),
                installedVersionCode = 10,
                allowUpdateCheck = true,
                isIgnored = { false },
            ),
        )
    }

    @Test
    fun disabledUpdateChecksSuppressMatrixDowngradeAction() {
        assertNull(
            PluginReleaseTargetPolicy.resolve(
                releases = listOf(release(9, matrixMatched = true)),
                installedVersionCode = 10,
                allowUpdateCheck = false,
                isIgnored = { false },
            ),
        )
    }

    // The official index lists the latest release only, with the AutoJs6 version it needs on the entry: on an older AutoJs6
    // the update is not offered, on a new enough one it is (maintainer 2026-11-18).
    // zh-CN: 官方索引只列最新发行, 其所需的 AutoJs6 版本记在条目上: 较旧的 AutoJs6 上不提供该更新, 版本足够时提供.
    @Test
    fun updateThatNeedsAHigherHostVersionIsNotOffered() {
        fun resolve(hostVersionCode: Long) = PluginReleaseTargetPolicy.resolve(
            releases = listOf(release(90)),
            installedVersionCode = 75,
            allowUpdateCheck = true,
            isIgnored = { false },
            isSupportedByHost = { PluginHostRequirementPolicy.isSupported(hostVersionCode, 6641L, it) },
        )

        assertNull(resolve(hostVersionCode = 6640L))
        assertEquals(90L, requireNotNull(resolve(hostVersionCode = 6641L)).release.versionCode)
        assertEquals(90L, requireNotNull(resolve(hostVersionCode = 6642L)).release.versionCode)
    }

    @Test
    fun highestSupportedUpgradeIsOfferedWhenANewerOneIsNot() {
        val target = PluginReleaseTargetPolicy.resolve(
            releases = listOf(release(11), release(13), release(12)),
            installedVersionCode = 10,
            allowUpdateCheck = true,
            isIgnored = { false },
            isSupportedByHost = { it.versionCode < 13L },
        )

        requireNotNull(target)
        assertEquals(12L, target.release.versionCode)
        assertFalse(target.requiresDowngradeReinstall)
    }

    // A release the compatibility matrix matched to this AutoJs6 is not held to the requirement of the entry, which
    // describes the latest release of the index: both the matched upgrade and the matched downgrade stay.
    // zh-CN: 兼容矩阵为当前 AutoJs6 选中的发行不受条目要求的约束 (条目的要求描述的是索引中的最新发行): 配套的升级与降级都保留.
    @Test
    fun matrixMatchedReleasesAreNotHeldToTheEntryRequirement() {
        fun resolve(installedVersionCode: Long) = PluginReleaseTargetPolicy.resolve(
            releases = listOf(release(680101, matrixMatched = true)),
            installedVersionCode = installedVersionCode,
            allowUpdateCheck = true,
            isIgnored = { false },
            isSupportedByHost = { PluginHostRequirementPolicy.isSupported(6640L, 6641L, it) },
        )

        val upgrade = requireNotNull(resolve(installedVersionCode = 670101))
        assertEquals(680101L, upgrade.release.versionCode)
        assertFalse(upgrade.requiresDowngradeReinstall)

        val downgrade = requireNotNull(resolve(installedVersionCode = 681101))
        assertEquals(680101L, downgrade.release.versionCode)
        assertTrue(downgrade.requiresDowngradeReinstall)
    }

    private fun release(code: Long, matrixMatched: Boolean = false) = PluginIndexRelease(
        versionName = "1.0.0",
        versionCode = code,
        compatibilityMatrixMatched = matrixMatched,
    )
}
