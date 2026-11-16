package org.autojs.autojs.core.plugin.center.wizard

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginArchiveFacts
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexRelease
import org.autojs.autojs.core.plugin.center.PluginInstalledFacts
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * companion P3.5: the package of a local source is provided into the cache, checked against its SHA-256 and required to
 * carry the official certificate before any installer sees it (T6, D4, R3); a package that fails leaves no file behind.
 * The plugin install wizard keeps its download targets as before (R8).
 *
 * zh-CN: 本地来源的安装包写入缓存后, 交给任何安装器之前按 SHA-256 校验并要求官方证书 (T6, D4, R3); 未通过的不留文件. 插件安装向导的下载目标
 * 与之前一致 (R8).
 */
class PluginInstallStepsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val pkg = "io.github.supermonster003.autojs6.plugin.pinyin4j"
    private val official = PluginTrustManager.OFFICIAL_SHA_256
    private val someoneElse = setOf("ffee0000ffee0000ffee0000ffee0000ffee0000ffee0000ffee0000ffee0000")
    private val bytes = "a package".toByteArray()
    private val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun target(source: PluginInstallSource) = PluginInstallTarget(
        packageName = pkg, title = "Pinyin4j", source = source, sizeBytes = bytes.size.toLong(), versionCode = 12L, updatesInstalled = true,
    )

    /** The real check of the verifier, over facts a test chooses instead of an archive parsed by Android. */
    private fun verifier(signers: Set<String>, versionCode: Long = 12L): suspend (File, PluginPackageExpectation) -> PluginPackageProblem? = { file, expectation ->
        PluginPackageVerifier.check(PluginArchiveFacts(file.length(), pkg, versionCode, signers), expectation, null, listOf("x86_64"), 35)
    }

    private fun writing(content: ByteArray = bytes): PluginInstallSource.Local = PluginInstallSource.Local(sha256) { request ->
        request.onProgress(0L, content.size.toLong())
        request.target.writeBytes(content)
        request.onProgress(content.size.toLong(), content.size.toLong())
        request.target
    }

    private fun acquire(
        source: PluginInstallSource.Local,
        signers: Set<String> = official,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        file: File = File(temp.root, "0.apk"),
    ) = runBlocking {
        PluginInstallSteps.acquireLocal(target(source), source, file, cancelFlag, { _, _ -> }, { _, _ -> }, verifier(signers))
    }

    @Test fun anOfficialPackageWithTheExpectedHashIsReady() {
        val progress = ArrayList<Long>()
        val source = writing()
        val result = runBlocking {
            PluginInstallSteps.acquireLocal(target(source), source, File(temp.root, "0.apk"), AtomicBoolean(false), { done, _ -> progress += done }, { _, _ -> }, verifier(official))
        }
        assertTrue(result is PluginInstallSteps.Acquired.Ready)
        val file = (result as PluginInstallSteps.Acquired.Ready).file
        assertTrue(file.readBytes().contentEquals(bytes))
        assertEquals(listOf(0L, bytes.size.toLong()), progress)
        // A rotated key keeps the official certificate in the history; case does not matter.
        // zh-CN: 密钥轮换后历史中仍有官方证书; 不区分大小写.
        assertTrue(acquire(writing(), signers = someoneElse + official.single().uppercase()) is PluginInstallSteps.Acquired.Ready)
    }

    @Test fun aFailingProviderFailsThePluginWithItsMessageAndLeavesNoFile() {
        val file = File(temp.root, "0.apk")
        val source = PluginInstallSource.Local(sha256) { request ->
            request.target.writeBytes(bytes.copyOf(3))
            throw IOException("plugins/$pkg/base.apk: the pack changed")
        }
        assertEquals(PluginInstallSteps.Acquired.ProviderFailed("plugins/$pkg/base.apk: the pack changed"), acquire(source, file = file))
        assertFalse(file.exists())
        // No message, and a provider that returns no file. zh-CN: 没有消息, 以及提供方未返回文件.
        assertEquals(PluginInstallSteps.Acquired.ProviderFailed(null), acquire(PluginInstallSource.Local(null) { throw IllegalStateException() }))
        assertEquals(PluginInstallSteps.Acquired.ProviderFailed(null), acquire(PluginInstallSource.Local(null) { File(temp.root, "missing.apk") }))
    }

    @Test fun aPackageWithAnotherHashIsNotChecked() {
        val file = File(temp.root, "0.apk")
        var verified = false
        val source = writing("another package".toByteArray())
        val result = runBlocking {
            PluginInstallSteps.acquireLocal(target(source), source, file, AtomicBoolean(false), { _, _ -> }, { _, _ -> }) { _, _ -> verified = true; null }
        }
        val actual = MessageDigest.getInstance("SHA-256").digest("another package".toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(PluginInstallSteps.Acquired.HashMismatch(sha256, actual), result)
        assertFalse(verified)
        assertFalse(file.exists())
        // The expected hash may come in upper case. zh-CN: 预期哈希可以是大写.
        assertTrue(acquire(PluginInstallSource.Local(sha256.uppercase(), writing().provide)) is PluginInstallSteps.Acquired.Ready)
    }

    @Test fun aPackageWithoutTheOfficialCertificateIsRefused() {
        val file = File(temp.root, "0.apk")
        assertEquals(PluginInstallSteps.Acquired.Refused(PluginPackageProblem.UnofficialSigner(pkg)), acquire(writing(), signers = someoneElse, file = file))
        assertFalse(file.exists())
        // Signers the system cannot read are refused too: nothing else vouches for a local package (T6).
        // zh-CN: 系统读不出签名时同样拒绝: 本地安装包没有其他来源保证 (T6).
        assertEquals(PluginInstallSteps.Acquired.Refused(PluginPackageProblem.UnofficialSigner(pkg)), acquire(writing(), signers = emptySet()))
        // A local source requires the certificate even when the target does not ask for it. zh-CN: 即使目标未要求, 本地来源也要求官方证书.
        assertTrue(target(writing()).copy(requireOfficialSigner = false).expectation.requireOfficialSigner)
        // The other checks of the verifier still apply to a local package. zh-CN: 校验器的其他检查对本地安装包照常生效.
        val source = writing()
        val result = runBlocking {
            PluginInstallSteps.acquireLocal(target(source), source, File(temp.root, "1.apk"), AtomicBoolean(false), { _, _ -> }, { _, _ -> }, verifier(official, versionCode = 11L))
        }
        assertEquals(PluginInstallSteps.Acquired.Refused(PluginPackageProblem.VersionMismatch(12L, 11L)), result)
    }

    @Test fun stoppingTheRunCancelsAndLeavesNoFile() {
        val cancelFlag = AtomicBoolean(false)
        val file = File(temp.root, "0.apk")
        val source = PluginInstallSource.Local(sha256) { request ->
            request.target.writeBytes(bytes)
            cancelFlag.set(true)
            check(request.isCancelled())
            throw IOException("cancelled")
        }
        assertEquals(PluginInstallSteps.Acquired.Cancelled, acquire(source, cancelFlag = cancelFlag, file = file))
        assertFalse(file.exists())
        // Stopped after the provider returned. zh-CN: 提供方返回之后才停止.
        val late = AtomicBoolean(false)
        val returning = PluginInstallSource.Local(sha256) { request -> request.target.writeBytes(bytes); late.set(true); request.target }
        assertEquals(PluginInstallSteps.Acquired.Cancelled, acquire(returning, cancelFlag = late, file = file))
        assertFalse(file.exists())
        // A cancelled coroutine is rethrown after the file is deleted. zh-CN: 协程被取消时删除文件后重新抛出.
        val throwing = PluginInstallSource.Local(sha256) { request -> request.target.writeBytes(bytes); throw CancellationException("scope") }
        try {
            acquire(throwing, file = file)
            fail()
        } catch (_: CancellationException) {
        }
        assertFalse(file.exists())
    }

    @Test fun theCacheOfALimitedRunCountsTheLargestPackagesThatMeet() {
        val mb = 1024L * 1024L
        val sizes = listOf(30 * mb, 10 * mb, 50 * mb, 20 * mb)
        // The wizard: everything, one more copy of the largest and the reserve, as before (R8).
        // zh-CN: 插件安装向导: 全部之和, 最大者的一份副本与保留空间, 与之前一致 (R8).
        assertEquals(110 * mb + 50 * mb + PluginInstallSteps.CACHE_RESERVE_BYTES, PluginInstallSteps.requiredCacheBytes(sizes, Int.MAX_VALUE))
        // Two at a time: the two largest. zh-CN: 同时两个: 最大的两个.
        assertEquals(80 * mb + 50 * mb + PluginInstallSteps.CACHE_RESERVE_BYTES, PluginInstallSteps.requiredCacheBytes(sizes, PluginInstallWizardInstaller.PACKAGES_IN_CACHE))
        assertEquals(0L, PluginInstallSteps.requiredCacheBytes(emptyList(), 2))
    }

    @Test fun aWizardRowBecomesTheDownloadTargetItWasBefore() {
        val release = PluginIndexRelease(
            versionName = "1.4.0", versionCode = 12L, apkUrl = "https://example.org/p.apk", apkSha256 = sha256, apkSizeBytes = 9L,
            apkSignerSha256 = official.toList(),
        )
        val item = PluginInstallWizardItem(
            packageName = pkg, title = "Pinyin4j", category = PluginInstallWizardCategory.entries.first(), inStandard = false, inMinimal = false,
            isInstalled = false, apkUrl = release.apkUrl, apkSha256 = sha256, apkSizeBytes = 9L, iconUrl = null, nightIconUrl = null,
            isAbiMismatch = true, indexEntry = PluginIndexEntry(packageName = pkg, title = "Pinyin4j", releases = listOf(release)),
        )
        val target = item.toInstallTarget()
        assertEquals(PluginInstallSource.Download("https://example.org/p.apk", sha256), target.source)
        assertTrue(target.isPossiblyIncompatible)
        // The expectation the wizard built before companion P3.5. zh-CN: companion P3.5 之前向导构造的预期.
        assertEquals(PluginPackageExpectation(pkg, 12L, 9L, sha256, official), target.expectation)
        // Without an index release: no versionCode and no declared certificates. zh-CN: 没有索引发布时: 无 versionCode 与声明的证书.
        assertEquals(PluginPackageExpectation(pkg, null, 9L, sha256, emptySet()), item.copy(indexEntry = null).toInstallTarget().expectation)
    }

    @Test fun anInstalledPackageSatisfiesAWizardTargetButAnUpdateTargetOnlyFromItsVersion() {
        val wizard = target(writing()).copy(updatesInstalled = false)
        assertFalse(wizard.isSatisfiedBy(null))
        assertTrue(wizard.isSatisfiedBy(1L))
        val update = target(writing())
        assertFalse(update.isSatisfiedBy(null))
        assertFalse(update.isSatisfiedBy(11L))
        assertTrue(update.isSatisfiedBy(12L))
        assertTrue(update.isSatisfiedBy(13L))
        assertNull(update.copy(versionCode = null).versionCode)
        assertTrue(update.copy(versionCode = null).isSatisfiedBy(1L))
    }

    /** companion Q21 B: a cancelled installation that landed anyway counts as installed only from the device facts. */
    @Test fun aCancelledInstallationThatLandedAnywayCountsAsInstalledWhenOfficialAndNotLower() {
        val update = target(writing())
        assertTrue(PluginInstallSteps.installedDespiteCancel(update, PluginInstalledFacts(12L, official)))
        assertTrue(PluginInstallSteps.installedDespiteCancel(update, PluginInstalledFacts(13L, official)))
        // Not there, lower than the target, another certificate, or a target without a version: still cancelled.
        // zh-CN: 不在设备上, 低于目标版本, 其他证书, 或目标版本未知: 仍为已取消.
        assertFalse(PluginInstallSteps.installedDespiteCancel(update, null))
        assertFalse(PluginInstallSteps.installedDespiteCancel(update, PluginInstalledFacts(11L, official)))
        assertFalse(PluginInstallSteps.installedDespiteCancel(update, PluginInstalledFacts(12L, someoneElse)))
        assertFalse(PluginInstallSteps.installedDespiteCancel(update.copy(versionCode = null), PluginInstalledFacts(12L, official)))
        // A wizard target (no update) follows the same rule. zh-CN: 向导目标 (不更新) 规则相同.
        assertTrue(PluginInstallSteps.installedDespiteCancel(update.copy(updatesInstalled = false), PluginInstalledFacts(12L, official)))
    }
}
