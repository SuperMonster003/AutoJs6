package org.autojs.autojs.core.plugin.center

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

/**
 * feedback-680 P1.3: a downloaded package is checked in the order size, package name and versionCode, signature and
 * installed version, then ABI, API level and storage, and the first problem found is reported.
 *
 * zh-CN: 下载的安装包按 大小, 包名与 versionCode, 签名与已安装版本, ABI, API 级别与存储空间 的顺序检查, 报告首个问题.
 */
class PluginPackageVerifierTest {

    private val pkg = "org.autojs.plugin.ocr"
    private val ours = setOf("a1b2")
    private val theirs = setOf("ffee")
    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    private fun archive(
        size: Long = 1_000L,
        packageName: String? = pkg,
        versionCode: Long? = 20L,
        signers: Set<String> = ours,
        abis: Set<String> = emptySet(),
        minSdk: Int? = 24,
    ) = PluginArchiveFacts(size, packageName, versionCode, signers, abis, minSdk)

    private fun check(
        archive: PluginArchiveFacts,
        expectation: PluginPackageExpectation? = PluginPackageExpectation(pkg, 20L, 1_000L),
        installed: PluginInstalledFacts? = null,
        dataUsable: Long? = null,
    ) = PluginPackageVerifier.check(archive, expectation, installed, arm64, 33, dataUsable)

    @Test fun aMatchingPackagePasses() {
        assertNull(check(archive()))
        assertNull(check(archive(), installed = PluginInstalledFacts(19L, ours)))
        assertNull(check(archive(abis = setOf("arm64-v8a", "x86_64")), dataUsable = 10_000L))
    }

    @Test fun aTruncatedDownloadIsReportedBySizeBeforeAnythingElse() {
        // A cut download is not a parsable APK either; the size is the more useful explanation.
        // zh-CN: 不完整的下载也无法解析; 大小不符的说明更有用.
        assertEquals(PluginPackageProblem.SizeMismatch(1_000L, 400L), check(archive(size = 400L, packageName = null, versionCode = null)))
    }

    @Test fun anUnparsableFileWithoutAnExpectedSizeIsNotAnApk() {
        assertEquals(PluginPackageProblem.NotAnApk, check(archive(size = 400L, packageName = null), expectation = null))
    }

    @Test fun packageNameThenVersionCodeAreComparedWithTheIndex() {
        assertEquals(PluginPackageProblem.PackageMismatch(pkg, "com.other"), check(archive(packageName = "com.other", versionCode = 3L)))
        assertEquals(PluginPackageProblem.VersionMismatch(20L, 18L), check(archive(versionCode = 18L)))
        // Unknown index values do not block. zh-CN: 索引缺少的字段不阻止安装.
        assertNull(check(archive(versionCode = 18L), expectation = PluginPackageExpectation(pkg, versionCode = 0L, sizeBytes = null)))
    }

    @Test fun aDifferentSignatureFromTheInstalledPackageIsReportedBeforeADowngrade() {
        val installed = PluginInstalledFacts(30L, theirs)
        assertEquals(PluginPackageProblem.SignatureMismatch(pkg), check(archive(), installed = installed))
        assertEquals(PluginPackageProblem.VersionDowngrade(30L, 20L), check(archive(), installed = installed.copy(signerSha256 = ours)))
        // A rotated key keeps the old certificate in the history. zh-CN: 密钥轮换后历史中仍有旧证书.
        assertNull(check(archive(signers = ours + "c3d4"), installed = PluginInstalledFacts(19L, setOf("c3d4"))))
        // Unknown signers leave the decision to the installer. zh-CN: 签名未知时交给安装器判断.
        assertNull(check(archive(signers = emptySet()), installed = PluginInstalledFacts(19L, theirs)))
    }

    @Test fun theSignerMustBeOneTheIndexDeclares() {
        // plugin-center P1.6 (T11): matching, not matching, and an index without the field.
        // zh-CN: plugin-center P1.6 (T11): 相符, 不符, 以及索引未提供该字段.
        val declared = PluginPackageExpectation(pkg, 20L, 1_000L, signerSha256 = ours)
        assertNull(check(archive(), expectation = declared))
        assertEquals(PluginPackageProblem.UndeclaredSigner(pkg), check(archive(signers = theirs), expectation = declared))
        assertNull(check(archive(signers = theirs), expectation = declared.copy(signerSha256 = emptySet())))
        // A rotated key keeps the declared certificate in the history; case does not matter.
        // zh-CN: 密钥轮换后历史中仍有声明的证书; 不区分大小写.
        assertNull(check(archive(signers = theirs + ours), expectation = declared))
        assertNull(check(archive(signers = setOf("A1B2")), expectation = declared))
        // Signers the system could not read leave the decision to the size and SHA-256 checks and the installer.
        // zh-CN: 系统未能读出签名时交给大小, SHA-256 检查与安装器判断.
        assertNull(check(archive(signers = emptySet()), expectation = declared))
        // The declared certificate comes before the installed package. zh-CN: 先核对声明的证书, 再与已安装的包比较.
        assertEquals(PluginPackageProblem.UndeclaredSigner(pkg), check(archive(signers = theirs), expectation = declared, installed = PluginInstalledFacts(30L, ours)))
    }

    @Test fun theOfficialCertificateIsRequiredWhenAsked() {
        // companion T6 / D4: a package of a companion pack must be official; unreadable signers fail too.
        // zh-CN: companion T6 / D4: 伴生包里的安装包必须是官方的; 读不出签名同样不通过.
        val official = PluginTrustManager.OFFICIAL_SHA_256
        val required = PluginPackageExpectation(pkg, 20L, 1_000L, requireOfficialSigner = true)
        assertNull(check(archive(signers = official), expectation = required))
        assertNull(check(archive(signers = theirs + official.single().uppercase()), expectation = required))
        assertEquals(PluginPackageProblem.UnofficialSigner(pkg), check(archive(signers = theirs), expectation = required))
        assertEquals(PluginPackageProblem.UnofficialSigner(pkg), check(archive(signers = emptySet()), expectation = required))
        // Not asked: as before. zh-CN: 未要求时与之前一致.
        assertNull(check(archive(signers = theirs), expectation = required.copy(requireOfficialSigner = false)))
        // After the declared certificates, before the installed package. zh-CN: 在声明的证书之后, 已安装的包之前.
        assertEquals(PluginPackageProblem.UndeclaredSigner(pkg), check(archive(signers = theirs), expectation = required.copy(signerSha256 = ours)))
        assertEquals(PluginPackageProblem.UnofficialSigner(pkg), check(archive(signers = theirs), expectation = required, installed = PluginInstalledFacts(30L, ours)))
        // The official set can be given. zh-CN: 官方证书集合可以传入.
        assertNull(PluginPackageVerifier.check(archive(signers = theirs), required, null, arm64, 33, officialSignerSha256 = theirs))
    }

    @Test fun anArchiveWithoutSigningInfoIsReadAgainWithGetSignatures() {
        // Q65: Android 9 and 10 (API 28, 29) give no signingInfo for an archive; from API 28 on GET_SIGNATURES is read once more.
        // zh-CN: Q65: Android 9 与 10 (API 28, 29) 读安装包时不给 signingInfo; API 28 起再用 GET_SIGNATURES 读一次.
        var reads = 0
        val legacy = { reads++; ours }
        val levels = listOf(28, 29, 30, 31, 32, 33, 36)
        for (sdk in levels) assertEquals("API $sdk", ours, PluginPackageVerifier.archiveSignerSha256(sdk, emptySet(), legacy))
        assertEquals(levels.size, reads)
    }

    @Test fun signersOfTheFirstReadNeedNoSecondRead() {
        val legacy = { fail("GET_SIGNATURES must not be read again"); emptySet<String>() }
        assertEquals(theirs, PluginPackageVerifier.archiveSignerSha256(28, theirs, legacy))
        assertEquals(theirs, PluginPackageVerifier.archiveSignerSha256(33, theirs, legacy))
        // Below API 28 the first read already was GET_SIGNATURES. zh-CN: API 28 以下第一次读取已经是 GET_SIGNATURES.
        assertEquals(theirs, PluginPackageVerifier.archiveSignerSha256(27, theirs, legacy))
        assertEquals(emptySet<String>(), PluginPackageVerifier.archiveSignerSha256(24, emptySet(), legacy))
    }

    @Test fun signersOfTheFallbackRunTheChecksThatUsedToBeSkipped() {
        // Q65: with the signer read by GET_SIGNATURES, the declared certificates and the installed package are compared again,
        // and the official certificate of a companion pack passes.
        // zh-CN: Q65: 用 GET_SIGNATURES 读出签名者后, 索引声明的证书与已安装的包重新参与比较, 伴生包的官方证书检查通过.
        val fallback = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { theirs }
        val declared = PluginPackageExpectation(pkg, 20L, 1_000L, signerSha256 = ours)
        assertEquals(PluginPackageProblem.UndeclaredSigner(pkg), check(archive(signers = fallback), expectation = declared))
        assertEquals(PluginPackageProblem.SignatureMismatch(pkg), check(archive(signers = fallback), installed = PluginInstalledFacts(19L, ours)))
        assertNull(check(archive(signers = fallback), expectation = declared.copy(signerSha256 = theirs), installed = PluginInstalledFacts(19L, theirs)))
        val official = PluginTrustManager.OFFICIAL_SHA_256
        val companion = PluginPackageExpectation(pkg, 20L, 1_000L, signerSha256 = official, requireOfficialSigner = true)
        assertNull(check(archive(signers = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { official }), expectation = companion))
        assertEquals(PluginPackageProblem.UndeclaredSigner(pkg), check(archive(signers = fallback), expectation = companion))
    }

    @Test fun signersUnreadableEitherWayKeepTheirMeaning() {
        // Q65 does not loosen anything: the checks that skip unknown signers still skip, the official one still refuses.
        // zh-CN: Q65 不放宽检查: 对未知签名跳过的检查仍然跳过, 官方证书检查仍然拒绝.
        val none = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { emptySet() }
        assertEquals(emptySet<String>(), none)
        val declared = PluginPackageExpectation(pkg, 20L, 1_000L, signerSha256 = ours)
        assertNull(check(archive(signers = none), expectation = declared))
        assertNull(check(archive(signers = none), installed = PluginInstalledFacts(19L, theirs)))
        assertEquals(PluginPackageProblem.UnofficialSigner(pkg), check(archive(signers = none), expectation = declared.copy(requireOfficialSigner = true)))
    }

    @Test fun deviceLimitsComeLast() {
        assertEquals(PluginPackageProblem.AbiMismatch(setOf("x86_64"), arm64), check(archive(abis = setOf("x86_64"))))
        assertEquals(PluginPackageProblem.SdkTooLow(34, 33), check(archive(minSdk = 34)))
        assertEquals(PluginPackageProblem.InsufficientStorage(2_000L, 1_500L), check(archive(), dataUsable = 1_500L))
    }

    @Test fun aUserTypedUrlHasNoExpectation() {
        assertNull(check(archive(size = 1L, versionCode = 1L), expectation = null))
    }
}
