package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PluginHostRequirementPolicy] (maintainer 2026-11-18): the AutoJs6 version the index states for an entry describes the
 * releases the entry lists, so it holds for a listed release and for the installed version only when the entry lists that
 * very version, never for a release the compatibility matrix matched; a plugin that is not installed asks before an
 * installation it could not be enabled after.
 *
 * zh-CN: [PluginHostRequirementPolicy] (维护者 2026-11-18): 索引为条目给出的 AutoJs6 版本描述的是条目列出的发行, 因此适用于列出的发行,
 * 对已安装的版本只在条目列出该版本时适用, 对兼容矩阵选中的发行不适用; 未安装的插件在安装后无法启用时, 安装前先询问.
 */
class PluginHostRequirementPolicyTest {

    @Test
    fun entryRequirementDescribesTheListedRelease() {
        assertEquals(6641L, PluginHostRequirementPolicy.ofRelease(6641L, release(90)))
        assertNull(PluginHostRequirementPolicy.ofRelease(null, release(90)))
        assertNull(PluginHostRequirementPolicy.ofRelease(0L, release(90)))
        assertNull(PluginHostRequirementPolicy.ofRelease(-1L, release(90)))
        assertNull(PluginHostRequirementPolicy.ofRelease(6641L, null))
        assertNull(PluginHostRequirementPolicy.ofRelease(6641L, release(680101, matrixMatched = true)))
    }

    @Test
    fun releaseIsSupportedFromTheRequiredHostVersionOn() {
        assertFalse(PluginHostRequirementPolicy.isSupported(6640L, 6641L, release(90)))
        assertTrue(PluginHostRequirementPolicy.isSupported(6641L, 6641L, release(90)))
        assertTrue(PluginHostRequirementPolicy.isSupported(6642L, 6641L, release(90)))
        assertTrue(PluginHostRequirementPolicy.isSupported(6640L, null, release(90)))
        assertTrue(PluginHostRequirementPolicy.isSupported(6640L, 6641L, release(680101, matrixMatched = true)))
    }

    @Test
    fun installedPluginIsHeldToItsOwnDeclarationFirst() {
        val releases = listOf(release(90))
        assertEquals(5935L, PluginHostRequirementPolicy.ofInstalled(5935L, 6641L, releases, 90L))
        assertEquals(5935L, PluginHostRequirementPolicy.ofInstalled(5935L, 6641L, releases, 75L))
        assertEquals(5935L, PluginHostRequirementPolicy.ofInstalled(5935L, null, emptyList(), null))
        // A declaration that is not a positive versionCode is no declaration. zh-CN: 不是正数的声明不算声明.
        assertEquals(6641L, PluginHostRequirementPolicy.ofInstalled(0L, 6641L, releases, 90L))
    }

    // The requirement of a newer release must not switch off an installed older version that does not state its own
    // (a plugin that could not be bound, or one that declares nothing).
    // zh-CN: 更新发行的要求不得关闭未给出自身要求的已安装旧版本 (无法绑定的插件, 或没有声明的插件).
    @Test
    fun indexRequirementHoldsOnlyForTheInstalledVersionItLists() {
        val releases = listOf(release(90))
        assertEquals(6641L, PluginHostRequirementPolicy.ofInstalled(null, 6641L, releases, 90L))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, 6641L, releases, 75L))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, 6641L, releases, 91L))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, 6641L, releases, null))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, 6641L, emptyList(), 90L))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, null, releases, 90L))
        assertNull(PluginHostRequirementPolicy.ofInstalled(null, 6641L, listOf(release(680101, matrixMatched = true)), 680101L))
    }

    @Test
    fun installationAsksFirstOnlyForPluginsNotInstalledThatNeedAHigherHostVersion() {
        assertTrue(PluginHostRequirementPolicy.asksBeforeInstall(isInstalled = false, hostVersionCode = 6640L, requiresHostVersion = 6641L))
        assertFalse(PluginHostRequirementPolicy.asksBeforeInstall(isInstalled = false, hostVersionCode = 6641L, requiresHostVersion = 6641L))
        assertFalse(PluginHostRequirementPolicy.asksBeforeInstall(isInstalled = false, hostVersionCode = 6640L, requiresHostVersion = null))
        assertFalse(PluginHostRequirementPolicy.asksBeforeInstall(isInstalled = false, hostVersionCode = 6640L, requiresHostVersion = 0L))
        assertFalse(PluginHostRequirementPolicy.asksBeforeInstall(isInstalled = true, hostVersionCode = 6640L, requiresHostVersion = 6641L))
    }

    private fun release(code: Long, matrixMatched: Boolean = false) = PluginIndexRelease(
        versionName = "1.0.0",
        versionCode = code,
        compatibilityMatrixMatched = matrixMatched,
    )
}
