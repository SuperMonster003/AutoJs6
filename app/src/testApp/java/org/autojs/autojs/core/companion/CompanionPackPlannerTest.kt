package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.CompanionPackPlanner.Choices
import org.autojs.autojs.core.companion.CompanionPackPlanner.Device
import org.autojs.autojs.core.companion.CompanionPackPlanner.Index
import org.autojs.autojs.core.companion.CompanionPackPlanner.IndexRelease
import org.autojs.autojs.core.companion.CompanionPackPlanner.InstallCapability
import org.autojs.autojs.core.companion.CompanionPackPlanner.Installed
import org.autojs.autojs.core.companion.CompanionPackPlanner.PathKind
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.HOST
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.OFFICIAL
import org.autojs.autojs.core.companion.CompanionPackTestKit.OTHER_SIGNER
import org.autojs.autojs.core.companion.CompanionPackTestKit.PINYIN
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/companion/ROADMAP.md P1.4: [CompanionPackPlanner] (T5, D4, D11, D13) over a matrix of facts: not installed /
 * installed with the same, a newer or an older version, installed with another signer, ABIs that do not fit (with and
 * without a package in the index), API level and AutoJs6 version not met, manifest-only while offline, "use the
 * latest versions" on and off, retired package names with their replacement, 3-Setup Installer first, and the skip and
 * overwrite policies for files.
 *
 * zh-CN: ROADMAP P1.4: 计划器 (T5, D4, D11, D13) 的事实矩阵: 未安装 / 已装相同, 更高, 更低版本, 已装同名但非官方签名, ABI 不符 (有 / 无索引
 * 可下), API 级别与 AutoJs6 最低版本不满足, 仅清单且离线, "改用最新版" 开关开 / 关, 已退役包名及替代包名, 3-Setup Installer 排在首位, 文件
 * 的跳过 / 覆盖策略.
 */
class CompanionPackPlannerTest {

    private val manifest = standardPack().manifest

    private val arm = Device(31, listOf("arm64-v8a", "armeabi-v7a", "armeabi"), HOST, 6641, PERMISSIONS)

    private val x86 = arm.copy(abis = listOf("x86_64", "x86"))

    private val allAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    private val index = Index(
        mapOf(
            INSTALLER to listOf(IndexRelease(149, "1.2.2", sizeBytes = 2232335)),
            ACE to listOf(
                IndexRelease(393, "2.49.0", allAbis, 24, 5352, 18130684),
                IndexRelease(400, "2.50.0", allAbis, 24, 5352, 18200000),
            ),
            PINYIN to listOf(IndexRelease(40, "1.4.0", sizeBytes = 1_000_000), IndexRelease(41, "1.4.1", sizeBytes = 1_100_000)),
        ),
    )

    private val notSilent = InstallCapability(silent = false)

    private fun plan(
        device: Device = arm,
        installed: Map<String, Installed> = emptyMap(),
        index: Index? = this.index,
        choices: Choices = Choices(),
        manifest: CompanionPackManifest = this.manifest,
        existing: Map<String, PathKind> = emptyMap(),
        retired: Map<String, String> = emptyMap(),
        capability: InstallCapability = notSilent,
    ) = CompanionPackPlanner.plan(manifest, device, installed, capability, index, choices, existing, retired)

    private fun CompanionPlan.step(packageName: String) = plugins.single { it.packageName == packageName }

    private fun installed(versionCode: Long, official: Boolean = true) = Installed(ACE, versionCode, "v$versionCode", official)

    @Test
    fun nothingInstalled() {
        val plan = plan()
        assertStep(plan.step(INSTALLER), PluginReason.PACK_VERSION, 149, entry = "plugins/$INSTALLER/base.apk")
        assertStep(plan.step(ACE), PluginReason.PACK_VERSION, 393, entry = "plugins/$ACE/base.apk")
        assertStep(plan.step(PINYIN), PluginReason.MANIFEST_ONLY, 40, entry = null)
        // The index has a newer Ace Editor and Pinyin4j than the device will have (D11).
        assertEquals(400L, plan.step(ACE).latest?.versionCode)
        assertEquals(41L, plan.step(PINYIN).latest?.versionCode)
        assertNull(plan.step(INSTALLER).latest)
        assertEquals(listOf(ACE, PINYIN), plan.updates.map { it.packageName })
        assertFalse(plan.step(ACE).isUpdate)
        // The embedded package of the pack is installed with its digest.
        assertEquals(manifest.plugins[1].apk!!.sha256, plan.step(ACE).target!!.sha256)
        assertNull(plan.step(ACE).target!!.abi)
    }

    @Test
    fun installedWithTheSameANewerOrAnOlderVersion() {
        val same = plan(installed = mapOf(ACE to installed(393))).step(ACE)
        assertEquals(PluginAction.SKIP, same.action)
        assertEquals(PluginReason.INSTALLED_SAME, same.reason)
        assertEquals(393L, same.installedVersionCode)
        assertEquals(400L, same.latest?.versionCode)
        val newer = plan(installed = mapOf(ACE to installed(395))).step(ACE)
        assertEquals(PluginReason.INSTALLED_NEWER, newer.reason)
        assertEquals(400L, newer.latest?.versionCode)
        assertNull(plan(installed = mapOf(ACE to installed(400))).step(ACE).latest)
        val older = plan(installed = mapOf(ACE to installed(300))).step(ACE)
        assertStep(older, PluginReason.PACK_VERSION, 393, entry = "plugins/$ACE/base.apk")
        assertTrue(older.isUpdate)
        assertEquals(300L, older.installedVersionCode)
    }

    @Test
    fun anUnofficialSignerIsRejected() {
        // Installed with another signer: neither replaced nor removed, whatever its version (D4, R7).
        listOf(300L, 393L, 500L).forEach { v ->
            val step = plan(installed = mapOf(ACE to installed(v, official = false))).step(ACE)
            assertEquals(PluginAction.REJECTED, step.action)
            assertEquals(PluginReason.INSTALLED_UNOFFICIAL, step.reason)
            assertNull(step.target)
            assertNull(step.installedVersionCode)
        }
        // Listed with signers none of which is official.
        val unofficial = manifest.copy(plugins = manifest.plugins.map { if (it.packageName == ACE) it.copy(signerSha256 = listOf(OTHER_SIGNER)) else it })
        assertEquals(PluginReason.UNOFFICIAL_SIGNER, plan(manifest = unofficial).step(ACE).reason)
        // One official signer among others is fine; no signer listed is decided on the package itself (T6).
        val mixed = manifest.copy(plugins = manifest.plugins.map { if (it.packageName == ACE) it.copy(signerSha256 = listOf(OTHER_SIGNER, OFFICIAL)) else it })
        assertEquals(PluginReason.PACK_VERSION, plan(manifest = mixed).step(ACE).reason)
        val none = manifest.copy(plugins = manifest.plugins.map { if (it.packageName == ACE) it.copy(signerSha256 = emptyList()) else it })
        assertEquals(PluginReason.PACK_VERSION, plan(manifest = none).step(ACE).reason)
    }

    @Test
    fun abisThatDoNotFit() {
        // The package of the pack is for arm64; the index has the same version for x86_64.
        val download = plan(device = x86).step(ACE)
        assertStep(download, PluginReason.ABI_MISMATCH, 393, entry = null)
        assertEquals("x86_64", download.target!!.abi)
        assertEquals(18130684L, download.target.sizeBytes)
        // A package without native code fits any device.
        assertEquals(PluginReason.PACK_VERSION, plan(device = x86).step(INSTALLER).reason)
        // The index lacks that version for x86_64 but has a newer one.
        val newerOnly = Index(index.releases + (ACE to listOf(IndexRelease(393, "2.49.0", listOf("arm64-v8a")), IndexRelease(400, "2.50.0", allAbis))))
        assertStep(plan(device = x86, index = newerOnly).step(ACE), PluginReason.ABI_MISMATCH, 400, entry = null)
        // No package for x86 in the index, or no index at all.
        val armOnly = Index(index.releases + (ACE to listOf(IndexRelease(393, "2.49.0", listOf("arm64-v8a", "armeabi-v7a")))))
        assertNotApplicable(plan(device = x86, index = armOnly).step(ACE), PluginReason.ABI)
        assertNotApplicable(plan(device = x86, index = null).step(ACE), PluginReason.ABI)
        // Installed already: skipped, nothing to download.
        assertEquals(PluginReason.INSTALLED_SAME, plan(device = x86, index = null, installed = mapOf(ACE to installed(393))).step(ACE).reason)
        // The first ABI of the device the release has.
        val x86First = plan(device = arm.copy(abis = listOf("x86", "x86_64")), index = Index(index.releases + (ACE to listOf(IndexRelease(393, "2.49.0", listOf("x86_64", "x86")))))).step(ACE)
        assertEquals("x86", x86First.target!!.abi)
    }

    @Test
    fun apiLevelAndAutoJs6VersionNotMet() {
        assertNotApplicable(plan(device = arm.copy(sdk = 23)).step(ACE), PluginReason.MIN_SDK)
        assertNotApplicable(plan(device = arm.copy(hostVersionCode = 5000)).step(ACE), PluginReason.HOST_VERSION)
        // The ABI is checked first, then the API level.
        assertNotApplicable(plan(device = x86.copy(sdk = 23), index = null).step(ACE), PluginReason.ABI)
        // A manifest-only plugin whose releases need a newer AutoJs6.
        val newHost = Index(index.releases + (PINYIN to listOf(IndexRelease(40, "1.4.0", requiresHostVersion = 7000))))
        assertNotApplicable(plan(index = newHost).step(PINYIN), PluginReason.HOST_VERSION)
        val newSdk = Index(index.releases + (PINYIN to listOf(IndexRelease(40, "1.4.0", minSdk = 33))))
        assertNotApplicable(plan(index = newSdk).step(PINYIN), PluginReason.MIN_SDK)
        // Unknown requirements do not hold a plugin back.
        val unknown = manifest.copy(plugins = manifest.plugins.map { if (it.packageName == ACE) it.copy(minSdk = null, requiresHostVersion = null) else it })
        assertEquals(PluginReason.PACK_VERSION, plan(manifest = unknown, device = arm.copy(sdk = 21, hostVersionCode = 1)).step(ACE).reason)
    }

    @Test
    fun manifestOnlyPlugins() {
        // Offline.
        val offline = plan(index = null).step(PINYIN)
        assertEquals(PluginAction.UNAVAILABLE, offline.action)
        assertEquals(PluginReason.OFFLINE, offline.reason)
        // Installed already, offline or not.
        assertEquals(PluginReason.INSTALLED_SAME, plan(index = null, installed = mapOf(PINYIN to Installed(PINYIN, 40, "1.4.0", true))).step(PINYIN).reason)
        // Not in the index.
        assertEquals(PluginReason.NOT_IN_INDEX, plan(index = Index(index.releases - PINYIN)).step(PINYIN).reason)
        // The pinned version is gone from the index: the newest that fits.
        assertStep(plan(index = Index(index.releases + (PINYIN to listOf(IndexRelease(41, "1.4.1"))))).step(PINYIN), PluginReason.MANIFEST_ONLY, 41, entry = null)
        // A stale index with an older version only: downloaded, but never below what is installed (R7).
        val stale = Index(index.releases + (PINYIN to listOf(IndexRelease(39, "1.3.9"))))
        assertStep(plan(index = stale).step(PINYIN), PluginReason.MANIFEST_ONLY, 39, entry = null)
        assertEquals(PluginReason.INSTALLED_SAME, plan(index = stale, installed = mapOf(PINYIN to Installed(PINYIN, 39, "1.3.9", true))).step(PINYIN).reason)
        assertStep(plan(index = stale, installed = mapOf(PINYIN to Installed(PINYIN, 38, "1.3.8", true))).step(PINYIN), PluginReason.MANIFEST_ONLY, 39, entry = null)
    }

    @Test
    fun useTheLatestVersionsOnAndOff() {
        val latest = Choices(useLatest = true)
        val ace = plan(choices = latest).step(ACE)
        assertStep(ace, PluginReason.LATEST, 400, entry = null)
        assertEquals("arm64-v8a", ace.target!!.abi)
        assertNull(ace.latest)
        assertStep(plan(choices = latest).step(PINYIN), PluginReason.LATEST, 41, entry = null)
        // The index has nothing newer: the package of the pack.
        assertStep(plan(choices = latest).step(INSTALLER), PluginReason.PACK_VERSION, 149, entry = "plugins/$INSTALLER/base.apk")
        // Off: the version of the pack, with the newer one as a hint.
        assertStep(plan(choices = Choices(useLatest = false)).step(ACE), PluginReason.PACK_VERSION, 393, entry = "plugins/$ACE/base.apk")
        // On, installed between the pack's and the newest version: updated to the newest.
        val update = plan(choices = latest, installed = mapOf(ACE to installed(395))).step(ACE)
        assertStep(update, PluginReason.LATEST, 400, entry = null)
        assertTrue(update.isUpdate)
        assertEquals(PluginReason.INSTALLED_SAME, plan(choices = latest, installed = mapOf(ACE to installed(400))).step(ACE).reason)
        // On while offline: the version of the pack.
        assertEquals(PluginReason.PACK_VERSION, plan(choices = latest, index = null).step(ACE).reason)
        // On, the newest release does not fit this device: the version of the pack.
        val newestNeedsMore = Index(index.releases + (ACE to listOf(IndexRelease(393, "2.49.0", allAbis), IndexRelease(400, "2.50.0", allAbis, requiresHostVersion = 9000))))
        assertEquals(PluginReason.PACK_VERSION, plan(choices = latest, index = newestNeedsMore).step(ACE).reason)
    }

    @Test
    fun retiredPackageNamesCarryTheirReplacement() {
        val old = "io.github.supermonster003.autojs6.plugin.opencc"
        val new = "io.github.supermonster003.autojs6.plugin.three.hanzi.cc"
        val retired = mapOf(old to new)
        val apk = manifest.plugins[1].apk!!.copy(file = "plugins/$old/base.apk")
        val embedded = manifest.copy(plugins = manifest.plugins + CompanionPackManifest.Plugin(old, "OpenCC", 12, "1.0.0", apk = apk))
        val step = plan(manifest = embedded, retired = retired).step(old)
        assertEquals(PluginReason.PACK_VERSION, step.reason)
        assertEquals(new, step.replacement)
        // Manifest-only: the index no longer has it.
        val listed = manifest.copy(plugins = manifest.plugins + CompanionPackManifest.Plugin(old, "OpenCC", 12, "1.0.0"))
        val gone = plan(manifest = listed, retired = retired).step(old)
        assertEquals(PluginReason.NOT_IN_INDEX, gone.reason)
        assertEquals(new, gone.replacement)
        assertNull(plan().step(ACE).replacement)
    }

    @Test
    fun theInstallerComesFirstAndTheRestKeepTheirOrder() {
        val reordered = manifest.copy(plugins = listOf(manifest.plugins[1], manifest.plugins[2], manifest.plugins[0]))
        assertEquals(listOf(INSTALLER, ACE, PINYIN), plan(manifest = reordered).plugins.map { it.packageName })
        assertEquals(listOf(INSTALLER, ACE, PINYIN), plan(manifest = reordered).installs.map { it.packageName })
        // Also when it is skipped.
        assertEquals(INSTALLER, plan(manifest = reordered, installed = mapOf(INSTALLER to Installed(INSTALLER, 149, "1.2.2", true))).plugins.first().packageName)
        val withoutInstaller = manifest.copy(plugins = listOf(manifest.plugins[2], manifest.plugins[1]))
        assertEquals(listOf(PINYIN, ACE), plan(manifest = withoutInstaller).plugins.map { it.packageName })
    }

    @Test
    fun excludedPluginsAndSections() {
        val plan = plan(choices = Choices(excludedPlugins = setOf(ACE), settings = false, permissions = false, files = false))
        assertEquals(PluginAction.EXCLUDED, plan.step(ACE).action)
        assertEquals(PluginReason.DESELECTED, plan.step(ACE).reason)
        assertEquals(SettingsStep.Action.EXCLUDED, plan.settings.action)
        assertFalse(plan.permissions.included)
        assertTrue(plan.files.all { it.action == FileAction.EXCLUDED })
        assertEquals(listOf(INSTALLER, PINYIN), plan.installs.map { it.packageName })
        assertEquals(SettingsStep.Action.NOT_IN_PACK, plan(manifest = manifest.copy(settings = null)).settings.action)
        assertEquals(SettingsStep.Action.IMPORT, plan().settings.action)
    }

    @Test
    fun filesSkipOrOverwrite() {
        val main = "projects/demo/main.js"
        val project = "projects/demo/project.json"
        val existing = mapOf(main to PathKind.FILE, "projects" to PathKind.DIRECTORY, "projects/demo" to PathKind.DIRECTORY)
        val skip = plan(existing = existing).files.associate { it.path to it.action }
        assertEquals(mapOf(main to FileAction.SKIP_EXISTING, project to FileAction.WRITE), skip)
        val overwrite = plan(existing = existing, choices = Choices(filePolicy = FilePolicy.OVERWRITE)).files.associate { it.path to it.action }
        assertEquals(mapOf(main to FileAction.OVERWRITE, project to FileAction.WRITE), overwrite)
        // A directory where the file goes, or a file where a directory of the path goes.
        assertEquals(FileAction.CONFLICT, plan(existing = mapOf(main to PathKind.DIRECTORY)).files.first().action)
        assertTrue(plan(existing = mapOf("projects/demo" to PathKind.FILE)).files.all { it.action == FileAction.CONFLICT })
        assertTrue(plan(existing = mapOf("projects" to PathKind.FILE), choices = Choices(filePolicy = FilePolicy.OVERWRITE)).files.all { it.action == FileAction.CONFLICT })
        assertEquals(listOf(FileAction.WRITE, FileAction.WRITE), plan().files.map { it.action })
        assertEquals(emptyList<FileStep>(), plan(manifest = manifest.copy(files = null)).files)
    }

    @Test
    fun permissionsHostAndSummary() {
        val plan = plan(device = arm.copy(permissionIds = setOf("all_files_access")))
        assertTrue(plan.permissions.included)
        assertEquals(listOf("all_files_access"), plan.permissions.preselect)
        assertEquals(listOf("post_notifications"), plan.permissions.unsupported)
        assertTrue(plan.permissions.accessibilityService)
        // AutoJs6: the pack's is newer than the running one, of the same package.
        val host = plan(device = arm.copy(hostVersionCode = 6640)).host
        assertTrue(host.packIsNewer)
        assertTrue(host.embedded)
        assertFalse(host.otherPackage)
        val other = plan(device = arm.copy(hostPackageName = "org.autojs.autojs6.inrt"))
        assertTrue(other.host.otherPackage)
        assertEquals(setOf(CompanionPackManifest.Warning.OTHER_HOST_PACKAGE), other.warnings)
        // Confirmations (D10) and cache (two largest packages: Pinyin4j 1 000 000 and Ace Editor 900 bytes of the pack).
        val summary = plan()
        assertEquals(3, summary.systemConfirmations)
        assertEquals(0, plan(capability = InstallCapability(silent = true)).systemConfirmations)
        assertEquals(1_000_000L + 900, summary.cacheBytes)
    }

    @Test
    fun everyReasonBelongsToItsAction() {
        val plans = listOf(plan(), plan(device = x86, index = null), plan(index = null), plan(choices = Choices(useLatest = true)))
        plans.flatMap { it.plugins }.forEach { assertEquals(it.reason.action, it.action) }
        plans.flatMap { it.plugins }.forEach { assertEquals(it.packageName, it.action.installs, it.target != null) }
    }

    private fun assertStep(step: PluginStep, reason: PluginReason, versionCode: Long, entry: String?) {
        assertEquals(step.packageName, reason, step.reason)
        assertEquals(step.packageName, reason.action, step.action)
        assertEquals(step.packageName, versionCode, step.target!!.versionCode)
        assertEquals(step.packageName, entry, step.target.entry)
    }

    private fun assertNotApplicable(step: PluginStep, reason: PluginReason) {
        assertEquals(step.packageName, PluginAction.NOT_APPLICABLE, step.action)
        assertEquals(step.packageName, reason, step.reason)
        assertNull(step.target)
    }

    private companion object {
        val PERMISSIONS = setOf(
            "post_notifications", "notification_access", "local_network", "all_files_access", "usage_stats", "ignore_battery_optimizations",
            "display_over_other_apps", "write_system_settings", "write_secure_settings", "project_media", "shizuku",
        )
    }
}
