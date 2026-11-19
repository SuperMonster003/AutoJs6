package org.autojs.autojs.ui.project

import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The option lists the build page and the project edit page share (maintainer, 2026-11-19).
 * zh-CN: 打包页与项目编辑页共用的选项列表 (维护者, 2026-11-19).
 */
class ProjectConfigOptionsTest {

    @Test
    fun abiAliasesNameTheStandardAbis() {
        assertEquals("arm64-v8a", ProjectConfigOptions.standardAbi("v8a"))
        assertEquals("arm64-v8a", ProjectConfigOptions.standardAbi(" ARM64-V8A "))
        assertEquals("arm64-v8a", ProjectConfigOptions.standardAbi("arm64"))
        assertEquals("arm64-v8a", ProjectConfigOptions.standardAbi("ARM64"))
        assertEquals("armeabi-v7a", ProjectConfigOptions.standardAbi("7"))
        assertEquals("x86_64", ProjectConfigOptions.standardAbi("x86_64"))
        assertNull(ProjectConfigOptions.standardAbi("mips"))
        assertEquals(ProjectConfigOptions.SUPPORTED_ABIS.toSet(), ProjectConfigOptions.ABI_ALIASES.keys)
    }

    @Test
    fun permissionsMatchByNameLastSegmentOrAlias() {
        assertTrue(ProjectConfigOptions.names("android.permission.INTERNET", "android.permission.INTERNET"))
        assertTrue(ProjectConfigOptions.names("internet", "android.permission.INTERNET"))
        assertTrue(ProjectConfigOptions.names("shizuku", "moe.shizuku.manager.permission.API_V23"))
        assertFalse(ProjectConfigOptions.names("android.permission.CAMERA", "android.permission.INTERNET"))
        // Every permission a packaged app needs is listed, so that the pages can keep it checked.
        // zh-CN: 打包应用必需的权限都在列表中, 页面才能保持勾选.
        assertTrue(ProjectConfigOptions.SUPPORTED_PERMISSIONS.keys.containsAll(RuntimeRequiredPermissions.PERMISSIONS))
        assertEquals(ProjectConfigOptions.SUPPORTED_PERMISSIONS.keys.sorted(), ProjectConfigOptions.SUPPORTED_PERMISSIONS.keys.toList())
    }

    @Test
    fun librariesMatchByLabelOrAlias() {
        assertSame(ApkBuildLibrary.RUNTIME_DEX_COMPILATION, ProjectConfigOptions.library("dex-compiler"))
        assertNull(ProjectConfigOptions.library("no such library"))
        assertEquals(ApkBuildLibrary.entries.filter { it.enumerable }.map { it.label }, ProjectConfigOptions.SUPPORTED_LIBS)
        assertFalse(ApkBuildLibrary.RUNTIME_DEX_COMPILATION.label in ProjectConfigOptions.SUPPORTED_LIBS)
    }

    @Test
    fun signatureSchemesAreNormalized() {
        ProjectConfigOptions.SIGNATURE_SCHEMES.forEach { scheme ->
            assertEquals(scheme.first, org.autojs.autojs.project.ProjectConfig.normalizeSignatureScheme(scheme.first))
        }
    }

}
