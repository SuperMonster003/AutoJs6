package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P2.3 (D11): only official index releases that name their size, SHA-256, package name, version code and
 * signer certificates skip the "APK information" confirmation; everything else keeps it.
 * zh-CN: plugin-center P2.3 (D11): 只有给出大小, SHA-256, 包名, 版本号与签名证书的官方索引发布跳过 "APK 信息" 确认, 其余保留确认.
 */
class PluginDirectInstallPolicyTest {

    private val full = PluginPackageExpectation(
        packageName = "io.github.supermonster003.autojs6.plugin.opencv",
        versionCode = 12L,
        sizeBytes = 31_465_879L,
        sha256 = "AB".repeat(32),
        signerSha256 = setOf("31a681fc" + "0".repeat(56)),
    )

    @Test
    fun anOfficialReleaseWithEveryFactInstallsDirectly() {
        assertTrue(PluginDirectInstallPolicy.isDirect(PluginIndexSource.OFFICIAL, full))
    }

    @Test
    fun otherIndexesAndUnknownSourcesKeepTheConfirmation() {
        assertFalse(PluginDirectInstallPolicy.isDirect(PluginIndexSource.THIRD_PARTY, full))
        assertFalse(PluginDirectInstallPolicy.isDirect(null, full))
        assertFalse("A URL the user typed has no expectation", PluginDirectInstallPolicy.isDirect(PluginIndexSource.OFFICIAL, null))
    }

    @Test
    fun aMissingFactKeepsTheConfirmation() {
        listOf(
            full.copy(sha256 = null),
            full.copy(sha256 = "not a hash"),
            full.copy(sizeBytes = null),
            full.copy(sizeBytes = 0L),
            full.copy(packageName = null),
            full.copy(packageName = " "),
            full.copy(versionCode = null),
            full.copy(signerSha256 = emptySet()),
            full.copy(signerSha256 = setOf("")),
        ).forEach { expectation ->
            assertFalse(expectation.toString(), PluginDirectInstallPolicy.isDirect(PluginIndexSource.OFFICIAL, expectation))
        }
    }
}
