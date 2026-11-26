package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginAbiChoicePolicy.DisabledReason
import org.autojs.autojs.core.plugin.center.PluginAbiChoicePolicy.Label
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Choose ABI to download and install" (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 - Q178): the items of the selector
 * with their labels and greyed reasons on an ARM phone, on x86_64 emulators with ARM translation and in a 32-bit process,
 * the package a remembered choice installs (and the automatic one when a version lacks it), the choices a device can keep,
 * and the release the selector installs.
 *
 * zh-CN: "选择 ABI 下载安装" (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 - Q178): ARM 手机, 带 ARM 转译的 x86_64 模拟器与 32 位进程下
 * 选择器各项的标注与灰显原因, 记住的选择安装哪个包 (版本没有该包时安装自动挑选的包), 本机能保留哪些选择, 以及选择器安装哪个版本.
 */
class PluginAbiChoicePolicyTest {

    private val base = "https://github.com/example/plugin/releases/download/v1.2.0"
    private val release = PluginIndexRelease(
        versionName = "1.2.0",
        versionCode = 12L,
        apkUrl = "$base/plugin-1.2.0-arm64-v8a.apk",
        apkSha256 = "aa64",
        apkSizeBytes = 64L,
        apkSignerSha256 = listOf(SIGNER),
        assets = listOf(
            asset("arm64-v8a", "aa64", 64L),
            asset("armeabi-v7a", "aa32", 32L),
            asset("x86_64", "bb64", 66L),
            asset("x86", "bb32", 34L),
            asset("universal", "cc", 200L),
        ),
    )

    private fun asset(abi: String, sha256: String, size: Long, signers: List<String> = emptyList()) =
        PluginIndexReleaseAsset("plugin-1.2.0-$abi.apk", "$base/plugin-1.2.0-$abi.apk", size, sha256, signers)

    private fun entries(
        processAbis: List<String>,
        deviceAbis: List<String>,
        inProcess: Boolean = false,
        release: PluginIndexRelease = this.release,
    ) = PluginAbiChoicePolicy.entries(release, processAbis, deviceAbis, inProcess).associateBy { it.choice ?: AUTO }

    @Test
    fun armPhonesRecommendTheAbiTheProcessAndTheDeviceShare() {
        val items = entries(listOf(ARM64), ARM_DEVICE)
        assertEquals(listOf(AUTO) + PluginAbiChoicePolicy.CHOICES, items.keys.toList())
        assertEquals("$base/plugin-1.2.0-arm64-v8a.apk", items.getValue(AUTO).asset?.url)
        assertTrue(items.getValue(AUTO).isAuto)
        assertEquals(listOf(Label.RECOMMENDED), items.getValue(ARM64).labels)
        assertEquals(emptyList<Label>(), items.getValue(ARM32).labels)
        assertTrue(items.getValue(ARM64).isEnabled && items.getValue(ARM32).isEnabled && items.getValue(UNIVERSAL).isEnabled)
        assertEquals(DisabledReason.UNSUPPORTED, items.getValue(X86_64).disabledReason)
        assertEquals(DisabledReason.UNSUPPORTED, items.getValue(X86).disabledReason)
        assertEquals(emptyList<Label>(), items.getValue(UNIVERSAL).labels)
    }

    @Test
    fun translatedEmulatorsLabelTheProcessAbiAndTheDevicePreferredAbiApart() {
        // An x86_64 emulator with ARM translation: AutoJs6 runs as x86_64 (A), the device list starts with arm64-v8a (B).
        // zh-CN: 带 ARM 转译的 x86_64 模拟器: AutoJs6 以 x86_64 运行 (A), 设备列表以 arm64-v8a 开头 (B).
        val items = entries(listOf(X86_64), TRANSLATED_DEVICE)
        assertEquals(listOf(Label.PROCESS), items.getValue(X86_64).labels)
        assertEquals(listOf(Label.DEVICE), items.getValue(ARM64).labels)
        assertEquals(emptyList<Label>(), items.getValue(ARM32).labels)
        assertTrue(items.values.all { it.isEnabled })
        // Q161: the automatic pick takes the process ABI first. zh-CN: Q161: 自动挑选优先取进程的 ABI.
        assertEquals("$base/plugin-1.2.0-x86_64.apk", items.getValue(AUTO).asset?.url)
    }

    @Test
    fun pluginsLoadedInTheProcessGreyEveryAbiOfAnotherProcessAndKeepTheLabels() {
        val items = entries(listOf(X86_64), TRANSLATED_DEVICE, inProcess = true)
        assertEquals(DisabledReason.IN_PROCESS_MISMATCH, items.getValue(ARM64).disabledReason)
        assertEquals(DisabledReason.IN_PROCESS_MISMATCH, items.getValue(ARM32).disabledReason)
        assertEquals(DisabledReason.IN_PROCESS_MISMATCH, items.getValue(X86).disabledReason)
        assertTrue(items.getValue(X86_64).isEnabled && items.getValue(UNIVERSAL).isEnabled && items.getValue(AUTO).isEnabled)
        // The greyed preferred ABI of the device still says what it is. zh-CN: 灰显的设备首选 ABI 仍标明其身份.
        assertEquals(listOf(Label.DEVICE), items.getValue(ARM64).labels)
    }

    @Test
    fun translatedEmulatorsRunningAutoJs6AsArm64RecommendArm64() {
        val items = entries(listOf(ARM64), TRANSLATED_DEVICE)
        assertEquals(listOf(Label.RECOMMENDED), items.getValue(ARM64).labels)
        assertEquals(emptyList<Label>(), items.getValue(X86_64).labels)
        assertEquals("$base/plugin-1.2.0-arm64-v8a.apk", items.getValue(AUTO).asset?.url)
    }

    @Test
    fun thirtyTwoBitProcessesLabelTheirOwnAbi() {
        val items = entries(listOf(ARM32, "armeabi"), ARM_DEVICE)
        assertEquals(listOf(Label.PROCESS), items.getValue(ARM32).labels)
        assertEquals(listOf(Label.DEVICE), items.getValue(ARM64).labels)
        assertEquals("$base/plugin-1.2.0-armeabi-v7a.apk", items.getValue(AUTO).asset?.url)
        assertEquals(DisabledReason.IN_PROCESS_MISMATCH, entries(listOf(ARM32, "armeabi"), ARM_DEVICE, inProcess = true).getValue(ARM64).disabledReason)
    }

    @Test
    fun anUnknownProcessAbiOnlyLabelsTheDeviceAndGreysNothingForTheProcess() {
        val items = entries(emptyList(), TRANSLATED_DEVICE, inProcess = true)
        assertEquals(listOf(Label.DEVICE), items.getValue(ARM64).labels)
        assertTrue(items.values.all { it.isEnabled })
        // With no process ABI the automatic pick follows the device list. zh-CN: 没有进程 ABI 时自动挑选按设备列表.
        assertEquals("$base/plugin-1.2.0-arm64-v8a.apk", items.getValue(AUTO).asset?.url)
    }

    @Test
    fun reasonsApplyInTheirOrder() {
        // No package wins over an ABI the device lacks, which wins over the process ABI. zh-CN: 没有安装包优先于设备不支持, 后者优先于进程 ABI 不符.
        val noX86 = release.copy(assets = release.assets.filterNot { it.abis == listOf(X86) })
        val items = entries(listOf(ARM64), ARM_DEVICE, inProcess = true, release = noX86)
        assertEquals(DisabledReason.NOT_PROVIDED, items.getValue(X86).disabledReason)
        assertEquals(DisabledReason.UNSUPPORTED, items.getValue(X86_64).disabledReason)
        assertEquals(DisabledReason.IN_PROCESS_MISMATCH, items.getValue(ARM32).disabledReason)
    }

    @Test
    fun universalOnlyReleasesOfferTheUniversalPackage() {
        val universalOnly = release.copy(apkUrl = "$base/plugin-1.2.0-universal.apk", assets = listOf(asset("universal", "cc", 200L)))
        val items = entries(listOf(ARM64), ARM_DEVICE, release = universalOnly)
        assertEquals("$base/plugin-1.2.0-universal.apk", items.getValue(AUTO).asset?.url)
        assertTrue(items.getValue(UNIVERSAL).isEnabled)
        assertTrue(listOf(ARM64, ARM32, X86_64, X86).all { items.getValue(it).disabledReason == DisabledReason.NOT_PROVIDED })
    }

    @Test
    fun releasesWithoutAssetsOfferTheirSinglePackage() {
        // An index that names only `apkUrl`: a name with no ABI counts as universal, a name with one as that ABI.
        // zh-CN: 只给出 `apkUrl` 的索引: 不含 ABI 的文件名视为通用包, 含 ABI 的视为该 ABI.
        val plain = PluginIndexRelease("1.0.0", 10L, apkUrl = "$base/plugin.apk?raw=1", apkSha256 = "dd", apkSizeBytes = 5L)
        val plainAssets = PluginAbiChoicePolicy.assetsOf(plain)
        assertEquals(listOf(PluginIndexReleaseAsset("plugin.apk", "$base/plugin.apk?raw=1", 5L, "dd")), plainAssets)
        assertEquals(UNIVERSAL, PluginAbiChoicePolicy.choiceOf(plainAssets.single()))
        val plainItems = entries(listOf(ARM64), ARM_DEVICE, release = plain)
        assertTrue(plainItems.getValue(UNIVERSAL).isEnabled)
        assertEquals(DisabledReason.NOT_PROVIDED, plainItems.getValue(ARM64).disabledReason)

        val arm = PluginIndexRelease("1.0.0", 10L, apkUrl = "$base/plugin-arm64-v8a.apk")
        val armItems = entries(listOf(ARM64), ARM_DEVICE, release = arm)
        assertTrue(armItems.getValue(ARM64).isEnabled)
        assertEquals(DisabledReason.NOT_PROVIDED, armItems.getValue(UNIVERSAL).disabledReason)

        val none = entries(listOf(ARM64), ARM_DEVICE, release = PluginIndexRelease("1.0.0", 10L))
        assertTrue(none.values.all { it.disabledReason == DisabledReason.NOT_PROVIDED })
        assertNull(none.getValue(AUTO).asset)
    }

    @Test
    fun choicesNameTheirPackages() {
        assertEquals(ARM64, PluginAbiChoicePolicy.choiceOf(asset("arm64-v8a", "aa64", 64L)))
        assertEquals(X86, PluginAbiChoicePolicy.choiceOf(asset("x86", "bb32", 34L)))
        assertEquals(UNIVERSAL, PluginAbiChoicePolicy.choiceOf(asset("universal", "cc", 200L)))
        assertEquals(asset("x86", "bb32", 34L), PluginAbiChoicePolicy.assetOf(release.assets, X86))
        assertEquals(asset("universal", "cc", 200L), PluginAbiChoicePolicy.assetOf(release.assets, UNIVERSAL))
    }

    @Test
    fun aRememberedChoiceInstallsItsPackage() {
        val applied = PluginAbiChoicePolicy.apply(release, ARM32, listOf(ARM64), ARM_DEVICE)
        assertEquals("$base/plugin-1.2.0-armeabi-v7a.apk", applied.apkUrl)
        assertEquals("aa32", applied.apkSha256)
        assertEquals(32L, applied.apkSizeBytes)
        // An asset that names no signer keeps the signers of the release. zh-CN: 未列签名的资产沿用本发行的签名.
        assertEquals(listOf(SIGNER), applied.apkSignerSha256)
        assertNull(applied.abiChoiceMissing)
        assertEquals(release.assets, applied.assets)

        val signed = release.copy(assets = release.assets.map { if (it.abis == listOf(X86_64)) it.copy(signerSha256 = listOf(OTHER_SIGNER)) else it })
        assertEquals(listOf(OTHER_SIGNER), PluginAbiChoicePolicy.apply(signed, X86_64, listOf(X86_64), TRANSLATED_DEVICE).apkSignerSha256)

        assertSame(release, PluginAbiChoicePolicy.apply(release, null, listOf(ARM64), ARM_DEVICE))
        assertEquals(PluginAbiChoicePolicy.Resolved(release.assets[0], null), PluginAbiChoicePolicy.resolve(release, null, listOf(ARM64), ARM_DEVICE))
    }

    @Test
    fun aVersionWithoutTheChosenAbiInstallsTheAutomaticPickThisTime() {
        // Q176: the automatic package this time, and the choice stays remembered. zh-CN: Q176: 本次安装自动挑选的包, 选择仍然记住.
        val noX86 = release.copy(assets = release.assets.filterNot { it.abis == listOf(X86) })
        val resolved = PluginAbiChoicePolicy.resolve(noX86, X86, listOf(X86_64), TRANSLATED_DEVICE)
        assertEquals(X86, resolved.missingChoice)
        assertEquals("$base/plugin-1.2.0-x86_64.apk", resolved.asset?.url)
        val applied = PluginAbiChoicePolicy.apply(noX86, X86, listOf(X86_64), TRANSLATED_DEVICE)
        assertEquals(X86, applied.abiChoiceMissing)
        assertEquals(noX86.apkUrl, applied.apkUrl)
        assertEquals(noX86.apkSha256, applied.apkSha256)
    }

    @Test
    fun devicesKeepOnlyChoicesTheyCanUse() {
        assertEquals(ARM64, PluginAbiChoicePolicy.validChoice(" arm64-v8a ", ARM_DEVICE))
        assertEquals(UNIVERSAL, PluginAbiChoicePolicy.validChoice(UNIVERSAL, ARM_DEVICE))
        // Imported from an x86_64 emulator, or not a choice at all. zh-CN: 从 x86_64 模拟器导入的值, 或根本不是选项.
        assertNull(PluginAbiChoicePolicy.validChoice(X86_64, ARM_DEVICE))
        assertNull(PluginAbiChoicePolicy.validChoice("armeabi", ARM_DEVICE))
        assertNull(PluginAbiChoicePolicy.validChoice("mips", ARM_DEVICE))
        assertNull(PluginAbiChoicePolicy.validChoice(null, ARM_DEVICE))

        // Q178: a plugin loaded in the process keeps only an ABI of the process (or universal).
        // zh-CN: Q178: 在进程内加载的插件只保留进程的 ABI (或通用包).
        assertNull(PluginAbiChoicePolicy.effectiveChoice(ARM64, listOf(X86_64), TRANSLATED_DEVICE, inProcess = true))
        assertEquals(X86_64, PluginAbiChoicePolicy.effectiveChoice(X86_64, listOf(X86_64), TRANSLATED_DEVICE, inProcess = true))
        assertEquals(UNIVERSAL, PluginAbiChoicePolicy.effectiveChoice(UNIVERSAL, listOf(X86_64), TRANSLATED_DEVICE, inProcess = true))
        assertEquals(ARM64, PluginAbiChoicePolicy.effectiveChoice(ARM64, listOf(X86_64), TRANSLATED_DEVICE, inProcess = false))
        assertEquals(ARM64, PluginAbiChoicePolicy.effectiveChoice(ARM64, emptyList(), TRANSLATED_DEVICE, inProcess = true))
    }

    @Test
    fun theSelectorInstallsTheUpdateOrTheInstalledVersionOrTheLatest() {
        val releases = listOf(10L, 11L, 12L).map { PluginIndexRelease("1.0.$it", it) }
        val update = releases[2]
        assertEquals(update, PluginAbiChoicePolicy.targetRelease(releases, 11L, update, requiresDowngradeReinstall = false))
        // A matched lower version that needs an uninstallation goes through its own action. zh-CN: 需先卸载的较低配套版本走自己的操作.
        assertEquals(releases[1], PluginAbiChoicePolicy.targetRelease(releases, 11L, releases[0], requiresDowngradeReinstall = true))
        assertEquals(releases[1], PluginAbiChoicePolicy.targetRelease(releases, 11L, null, requiresDowngradeReinstall = false))
        assertNull(PluginAbiChoicePolicy.targetRelease(releases, 9L, null, requiresDowngradeReinstall = false))
        assertEquals(update, PluginAbiChoicePolicy.targetRelease(releases, null, null, requiresDowngradeReinstall = false))
    }

    @Test
    fun rememberedChoicesApplyToEveryReleaseOfTheirPlugin() {
        val older = release.copy(versionName = "1.1.0", versionCode = 11L, assets = release.assets.filterNot { it.abis == listOf(ARM64) })
        val plain = PluginIndexEntry(packageName = "org.example.plain", title = "Plain", releases = listOf(release, older))
        val loaded = PluginIndexEntry(packageName = ImageQuantPluginContract.DEFAULT_PACKAGE_NAME, title = "ImageQuant", releases = listOf(release))
        val thirdParty = plain.copy(packageName = "org.example.sdk", source = PluginIndexSource.THIRD_PARTY)
        val result = PluginAbiChoicePolicy.applyChoices(listOf(plain, loaded, thirdParty), listOf(X86_64), TRANSLATED_DEVICE) { ARM64 }
        assertEquals("$base/plugin-1.2.0-arm64-v8a.apk", result[0].releases[0].apkUrl)
        assertNull(result[0].releases[0].abiChoiceMissing)
        assertEquals(ARM64, result[0].releases[1].abiChoiceMissing)
        // Plugins loaded in the process (official ones and the third-party SDK plugins) fall back to "Automatic" (Q178).
        // zh-CN: 在进程内加载的插件 (官方的与第三方 SDK 插件) 回到 "自动" (Q178).
        assertSame(loaded, result[1])
        assertSame(thirdParty, result[2])
        assertFalse(PluginInProcessCatalog.isInProcess(plain.packageName, plain.source))
    }

    @Test
    fun releasesFindTheirPackageAtAnyOfTheirAddresses() {
        val auto = release.packageAt(release.apkUrl)
        assertEquals(PluginIndexReleaseAsset("plugin-1.2.0-arm64-v8a.apk", release.apkUrl!!, 64L, "aa64", listOf(SIGNER)), auto)
        // Another ABI found by its address takes the signers of the release when it names none.
        // zh-CN: 按地址找到的其他 ABI 的包未列签名时取本发行的签名.
        assertEquals(asset("x86_64", "bb64", 66L, listOf(SIGNER)), release.packageAt("$base/plugin-1.2.0-x86_64.apk"))
        assertNull(release.packageAt("$base/other.apk"))
        assertNull(release.packageAt(null))
        assertNull(release.packageAt(" "))
    }

    private companion object {
        const val AUTO = "auto"
        const val ARM64 = "arm64-v8a"
        const val ARM32 = "armeabi-v7a"
        const val X86_64 = "x86_64"
        const val X86 = "x86"
        const val UNIVERSAL = PluginAbiUtils.ABI_UNIVERSAL
        const val SIGNER = "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
        const val OTHER_SIGNER = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val ARM_DEVICE = listOf(ARM64, ARM32, "armeabi")
        val TRANSLATED_DEVICE = listOf(ARM64, ARM32, X86_64, X86)
    }
}
