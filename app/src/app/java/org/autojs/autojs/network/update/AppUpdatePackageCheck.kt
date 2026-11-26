package org.autojs.autojs.network.update

import org.autojs.autojs.core.plugin.center.PluginArchiveFacts

/**
 * What a downloaded update package says about itself. [packageName] is null when the system cannot parse the file;
 * [signerSha256] holds the SHA-256 of its signing certificates, rotation history included.
 *
 * zh-CN: 下载的更新安装包自身的信息. 系统无法解析文件时 [packageName] 为 null; [signerSha256] 为签名证书的 SHA-256, 含轮换历史.
 */
data class AppUpdateArchive(
    val packageName: String?,
    val versionCode: Long?,
    val signerSha256: Set<String>,
) {
    companion object {

        /**
         * What the plugin check read from the package ([org.autojs.autojs.core.plugin.center.PluginPackageVerifier.readArchive]): one reader,
         * with the `GET_SIGNATURES` fallback for Android 9 and 10 archives (Q65). Empty signers stay empty and fail [AppUpdatePackageCheck].
         * zh-CN: 插件检查从安装包读到的信息 ([org.autojs.autojs.core.plugin.center.PluginPackageVerifier.readArchive]): 只有一处读取, 含 Android 9 与 10 安装包的
         * `GET_SIGNATURES` 回退 (Q65). 签名者为空时仍为空, [AppUpdatePackageCheck] 不通过.
         */
        @JvmStatic
        fun of(facts: PluginArchiveFacts) = AppUpdateArchive(facts.packageName, facts.versionCode, facts.signerSha256)
    }
}

/**
 * Why a downloaded update package must not be installed (red line 13, T21).
 * zh-CN: 下载的更新安装包不能安装的原因 (红线 13, T21).
 */
sealed interface AppUpdatePackageProblem {

    data object NotAnApk : AppUpdatePackageProblem

    data class PackageMismatch(val expected: String, val actual: String) : AppUpdatePackageProblem

    /** Signed by no certificate of the installed app, or the certificates could not be read. zh-CN: 签名证书与已安装的应用无一相同, 或读不出证书. */
    data object SignerMismatch : AppUpdatePackageProblem

    /** The package is not newer than the installed app. zh-CN: 安装包不比已安装的应用新. */
    data class NotNewer(val installed: Long, val archive: Long) : AppUpdatePackageProblem
}

/**
 * The self check of a downloaded update package (plugin-center T21, red line 13), in this order: it is an APK, its package
 * name is the app's, it is signed by a certificate of the installed app (a rotated key keeps the old certificate in the
 * history), and its versionCode is higher than the installed one. Unlike the plugin check, certificates that cannot be read
 * on either side fail: nothing else vouches for the package that replaces the app.
 *
 * zh-CN: 下载的更新安装包的自检 (plugin-center T21, 红线 13), 依次为: 是 APK, 包名是本应用的, 由已安装应用的某个证书签名 (密钥轮换后历史中仍有旧证书),
 * versionCode 高于已安装的版本. 与插件检查不同, 任何一方读不出证书都不通过: 替换本应用的安装包没有其他来源能够担保.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object AppUpdatePackageCheck {

    @JvmStatic
    fun check(
        archive: AppUpdateArchive,
        hostPackageName: String,
        hostSignerSha256: Set<String>,
        installedVersionCode: Long,
    ): AppUpdatePackageProblem? {
        val packageName = archive.packageName ?: return AppUpdatePackageProblem.NotAnApk
        if (packageName != hostPackageName) return AppUpdatePackageProblem.PackageMismatch(hostPackageName, packageName)
        val host = hostSignerSha256.mapTo(HashSet()) { it.lowercase() }
        if (host.isEmpty() || archive.signerSha256.none { it.lowercase() in host }) return AppUpdatePackageProblem.SignerMismatch
        val versionCode = archive.versionCode ?: 0L
        if (versionCode <= installedVersionCode) return AppUpdatePackageProblem.NotNewer(installedVersionCode, versionCode)
        return null
    }
}
