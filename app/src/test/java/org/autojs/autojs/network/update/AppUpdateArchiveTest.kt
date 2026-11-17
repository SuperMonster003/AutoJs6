package org.autojs.autojs.network.update

import org.autojs.autojs.core.plugin.center.PluginArchiveFacts
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * plugin-center Q65: the app update reads its package with the reader of the plugin check
 * ([PluginPackageVerifier.readArchive]) and its `GET_SIGNATURES` fallback for Android 9 and 10, instead of a fallback of its own (T36);
 * the self check behaves as before: a signer read by the fallback passes when it is the app's, another one fails, and
 * signers unreadable either way still fail.
 *
 * zh-CN: plugin-center Q65: 应用更新用插件检查的读取方法 ([PluginPackageVerifier.readArchive]) 及其针对 Android 9 与 10 的 `GET_SIGNATURES` 回退读取安装包,
 * 不再自带回退 (T36); 自检的行为不变: 回退读出的签名者是本应用的则通过, 其他证书不通过, 两种方式都读不出仍然不通过.
 *
 * Created by Claude (Opus 5.5) on Nov 17, 2026.
 */
class AppUpdateArchiveTest {

    private val host = "org.autojs.autojs6"
    private val ours = setOf("31a681fc")
    private val theirs = setOf("ffee")

    private val src = sequenceOf(File("src"), File("app/src")).first { File(it, "main/java").isDirectory }

    private fun archive(signers: Set<String>, packageName: String? = host, versionCode: Long? = 6641L) =
        AppUpdateArchive.of(PluginArchiveFacts(52_000_000L, packageName, versionCode, signers, setOf("x86_64"), 24))

    @Test
    fun theFactsOfThePluginCheckBecomeTheArchive() {
        assertEquals(AppUpdateArchive(host, 6641L, ours), archive(ours))
        assertEquals(AppUpdateArchive(null, null, emptySet()), archive(emptySet(), packageName = null, versionCode = null))
    }

    @Test
    fun aSignerReadByTheFallbackIsCheckedAsBefore() {
        val fallback = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { ours }
        assertNull(AppUpdatePackageCheck.check(archive(fallback), host, ours, 6640L))
        val other = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { theirs }
        assertEquals(AppUpdatePackageProblem.SignerMismatch, AppUpdatePackageCheck.check(archive(other), host, ours, 6640L))
        // The other checks keep their order. zh-CN: 其他检查的顺序不变.
        assertEquals(AppUpdatePackageProblem.NotNewer(6641L, 6641L), AppUpdatePackageCheck.check(archive(fallback), host, ours, 6641L))
        assertEquals(AppUpdatePackageProblem.NotAnApk, AppUpdatePackageCheck.check(archive(fallback, packageName = null), host, ours, 6640L))
    }

    @Test
    fun signersUnreadableEitherWayStillFail() {
        val none = PluginPackageVerifier.archiveSignerSha256(28, emptySet()) { emptySet() }
        assertEquals(AppUpdatePackageProblem.SignerMismatch, AppUpdatePackageCheck.check(archive(none), host, ours, 6640L))
        assertEquals(AppUpdatePackageProblem.SignerMismatch, AppUpdatePackageCheck.check(archive(ours), host, emptySet(), 6640L))
    }

    @Test
    fun theUpdateHasNoArchiveReaderOfItsOwn() {
        val dir = File(src, "main/java/org/autojs/autojs/network/update")
        val sources = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(sources.isNotEmpty())
        for (file in sources) {
            val text = file.readText()
            for (word in listOf("getPackageArchiveInfo", "PackageManager.GET_", ".signingInfo", ".signatures", "MessageDigest")) {
                assertFalse("${file.name} must not contain $word", text.contains(word))
            }
        }
        assertTrue(File(dir, "AppUpdates.kt").readText().contains("AppUpdateArchive.of(PluginPackageVerifier.readArchive(app, file))"))
    }
}
