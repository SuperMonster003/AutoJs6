package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.OFFICIAL
import org.autojs.autojs.core.companion.CompanionPackTestKit.OTHER_SIGNER
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.CompanionPluginCollector.Block
import org.autojs.autojs.core.companion.CompanionPluginCollector.Exclusion
import org.autojs.autojs.core.companion.CompanionPluginCollector.Installed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The plugins the export of a companion pack offers (ROADMAP P2.1, D3 / D4 / T7): only installed plugins signed by the
 * official certificate, never AutoJs6 itself; a split installation or an unreadable APK is manifest-only; 3-Setup
 * Installer first, the others by title; the manifest item of each.
 * zh-CN: 伴生包导出提供的插件 (ROADMAP P2.1, D3 / D4 / T7): 只取官方证书签名的已安装插件, 不含 AutoJs6 自身; 分包安装或 APK 不可读的只能仅清单;
 * 3-Setup Installer 在首位, 其余按标题排序; 以及各插件的清单项.
 */
class CompanionPluginCollectorTest {

    private val official = setOf(OFFICIAL)

    private fun installed(
        packageName: String,
        title: String = packageName.substringAfterLast('.'),
        signer: String = OFFICIAL,
        isPlugin: Boolean = true,
        splits: Int = 0,
        size: Long = 1000,
        path: String? = "/data/app/$packageName/base.apk",
        versionCode: Long = 10,
    ) = Installed(
        packageName = packageName,
        title = title,
        versionCode = versionCode,
        versionName = "1.0.$versionCode",
        signerSha256 = listOf(signer),
        isPlugin = isPlugin,
        apkPath = path,
        apkSizeBytes = size,
        splitCount = splits,
        abis = listOf("arm64-v8a"),
        minSdk = 24,
        requiresHostVersion = 5352,
    )

    @Test
    fun keepsOnlyOfficialPluginsAndNeverTheHost() {
        val result = CompanionPluginCollector.collect(
            listOf(
                installed(ACE, "Ace Editor"),
                installed("com.example.third.party.plugin", signer = OTHER_SIGNER),
                installed(HOST, "AutoJs6"),
                installed("com.example.app", isPlugin = false),
                installed(PINYIN, "Pinyin4j"),
            ),
            HOST,
            official,
        )
        assertEquals(listOf(ACE, PINYIN), result.plugins.map { it.packageName })
        assertEquals(
            mapOf(
                "com.example.third.party.plugin" to Exclusion.UNOFFICIAL,
                HOST to Exclusion.HOST,
                "com.example.app" to Exclusion.NOT_A_PLUGIN,
            ),
            result.excluded,
        )
        assertFalse(result.hasInstaller)
    }

    @Test
    fun signersAreComparedIgnoringCaseAndAnyOfficialSignerCounts() {
        val upper = installed(ACE).copy(signerSha256 = listOf(OTHER_SIGNER, OFFICIAL.uppercase()))
        assertEquals(listOf(ACE), CompanionPluginCollector.collect(listOf(upper), HOST, official).plugins.map { it.packageName })
        val none = installed(ACE).copy(signerSha256 = emptyList())
        assertEquals(mapOf(ACE to Exclusion.UNOFFICIAL), CompanionPluginCollector.collect(listOf(none), HOST, official).excluded)
    }

    @Test
    fun splitInstallationsAndUnreadablePackagesAreManifestOnly() {
        val result = CompanionPluginCollector.collect(
            listOf(installed(ACE, splits = 2), installed(PINYIN, size = 0), installed(INSTALLER, path = null), installed("$ACE.extra")),
            HOST,
            official,
        )
        val blocks = result.plugins.associate { it.packageName to it.block }
        assertEquals(Block.SPLIT, blocks[ACE])
        assertEquals(Block.UNREADABLE, blocks[PINYIN])
        assertEquals(Block.UNREADABLE, blocks[INSTALLER])
        assertNull(blocks["$ACE.extra"])
        assertTrue(result.plugins.single { it.packageName == "$ACE.extra" }.embeddable)
        assertFalse(result.plugins.single { it.packageName == ACE }.embeddable)
    }

    @Test
    fun theInstallerComesFirstAndTheOthersByTitle() {
        val result = CompanionPluginCollector.collect(
            listOf(installed(PINYIN, "pinyin4j"), installed(ACE, "Ace Editor"), installed("$ACE.b", "ace editor"), installed(INSTALLER, "3-Setup Installer")),
            HOST,
            official,
        )
        assertEquals(listOf(INSTALLER, ACE, "$ACE.b", PINYIN), result.plugins.map { it.packageName })
        assertTrue(result.hasInstaller)
        assertTrue(result.plugins.first().isInstaller)
    }

    @Test
    fun aPackageListedTwiceKeepsItsFirstFactsAndInvalidFactsAreLeftOut() {
        val result = CompanionPluginCollector.collect(
            listOf(installed(ACE, "First"), installed(ACE, "Second"), installed(PINYIN, versionCode = 0), installed("single", isPlugin = true)),
            HOST,
            official,
        )
        assertEquals(listOf("First"), result.plugins.map { it.installed.title })
        assertEquals(mapOf(PINYIN to Exclusion.INVALID, "single" to Exclusion.INVALID), result.excluded)
    }

    @Test
    fun thePluginOfTheManifestKeepsWhatFitsTheFormat() {
        val plugin = CompanionPluginCollector.collect(listOf(installed(ACE, "Ace Editor")), HOST, official).plugins.single()
        val item = CompanionPluginCollector.manifestPlugin(plugin)
        assertEquals(
            CompanionPackManifest.Plugin(ACE, "Ace Editor", 10, "1.0.10", listOf("arm64-v8a"), 24, 5352, listOf(OFFICIAL)),
            item,
        )
        val odd = plugin.copy(
            installed = plugin.installed.copy(
                title = " ",
                abis = listOf("arm64-v8a", "bad abi", "arm64-v8a"),
                minSdk = 0,
                requiresHostVersion = -1,
                signerSha256 = listOf(OFFICIAL.uppercase(), "not a digest"),
            ),
        )
        val oddItem = CompanionPluginCollector.manifestPlugin(odd)
        assertEquals(ACE, oddItem.title)
        assertEquals(listOf("arm64-v8a"), oddItem.abis)
        assertNull(oddItem.minSdk)
        assertNull(oddItem.requiresHostVersion)
        assertEquals(listOf(OFFICIAL), oddItem.signerSha256)
        assertEquals(emptyList<String>(), CompanionPluginCollector.manifestPlugin(plugin.copy(installed = plugin.installed.copy(abis = null))).abis)
        // The item is valid in a manifest (pack-format-v1.md 3.3).
        CompanionPackManifest(CompanionPackTestKit.TIME, "", CompanionPackManifest.Host(HOST, 6641, "6.8.1"), CompanionPackManifest.Device("m", 35, listOf("x86_64")), listOf(item, oddItem.copy(packageName = PINYIN)))
            .validate()
    }

    @Test
    fun aPluginIsOneWithAServiceInTheCatalogOrUnderTheOfficialPrefix() {
        assertTrue(CompanionPluginCollector.isPlugin("com.example.x", declaresPluginService = true, inCatalog = false))
        assertTrue(CompanionPluginCollector.isPlugin("org.autojs.plugin.apkbuilder.template", declaresPluginService = false, inCatalog = true))
        assertTrue(CompanionPluginCollector.isPlugin(PINYIN, declaresPluginService = false, inCatalog = false))
        assertFalse(CompanionPluginCollector.isPlugin("com.example.x", declaresPluginService = false, inCatalog = false))
    }
}
