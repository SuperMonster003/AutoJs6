package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Environment
import android.text.format.Formatter
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs6.R
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * What the index says a download should be. Every field is optional: an APK from a URL the user typed has none.
 * [signerSha256] are the certificates the index declares for the package (plugin-center T11); empty when it declares none.
 * zh-CN: 索引对下载内容的预期. 各字段均可缺省: 用户自己输入的 URL 没有预期. [signerSha256] 是索引为该安装包声明的证书 (plugin-center T11), 未声明时为空.
 */
data class PluginPackageExpectation(
    val packageName: String? = null,
    val versionCode: Long? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val signerSha256: Set<String> = emptySet(),
    /**
     * The package must be signed by the official certificate ([PluginTrustManager.OFFICIAL_SHA_256]); a package whose
     * signers the system cannot read fails too (companion T6, D4). Packages without an index behind them, such as those of
     * a companion pack, set it.
     * zh-CN: 安装包必须由官方证书 ([PluginTrustManager.OFFICIAL_SHA_256]) 签名; 系统读不出签名时同样不通过 (companion T6, D4).
     * 没有索引作保证的安装包 (例如伴生包里的) 设置此项.
     */
    val requireOfficialSigner: Boolean = false,
) {
    companion object {

        /**
         * The release of the cached index whose APK URL is [url], or null. Plugin Center and the plugin info dialog
         * download index releases, so their expectation comes from the same cache they were built from.
         *
         * zh-CN: 缓存索引中 APK URL 为 [url] 的发布, 找不到时为 null. 插件中心与插件信息对话框下载的都是索引中的发布, 预期取自构建它们的同一份缓存.
         */
        suspend fun lookup(context: Context, url: String): PluginPackageExpectation? = withContext(Dispatchers.IO) {
            runCatching {
                PluginIndexRepository().getCachedIndex(context, PluginIndexSource.entries.toSet())
                    .firstNotNullOfOrNull { entry ->
                        entry.releases.firstNotNullOfOrNull { release ->
                            // Also a package of another ABI (feedback-680 P31.1). zh-CN: 也包括其他 ABI 的安装包 (feedback-680 P31.1).
                            release.packageAt(url)?.let { apk ->
                                PluginPackageExpectation(
                                    packageName = entry.packageName,
                                    versionCode = release.versionCode.takeIf { it > 0 },
                                    sizeBytes = apk.sizeBytes,
                                    sha256 = apk.sha256,
                                    signerSha256 = apk.signerSha256.toSet(),
                                )
                            }
                        }
                    }
            }.getOrNull()
        }
    }
}

/** Facts read from a downloaded archive. [packageName] is null when the system cannot parse it. zh-CN: 从下载的安装包读出的信息. 系统无法解析时 [packageName] 为 null. */
data class PluginArchiveFacts(
    val sizeBytes: Long,
    val packageName: String?,
    val versionCode: Long?,
    /** SHA-256 of the signing certificates, rotation history included. zh-CN: 签名证书的 SHA-256, 含轮换历史. */
    val signerSha256: Set<String> = emptySet(),
    /** ABIs with native libraries under lib/. zh-CN: lib/ 下有原生库的 ABI. */
    val nativeAbis: Set<String> = emptySet(),
    val minSdk: Int? = null,
)

/** The installed package of the same name. zh-CN: 已安装的同名包. */
data class PluginInstalledFacts(
    val versionCode: Long,
    val signerSha256: Set<String>,
)

/**
 * Why a downloaded package must not go to an installer (feedback-680 P1.3).
 * zh-CN: 下载的安装包不应交给安装器的原因 (feedback-680 P1.3).
 */
sealed interface PluginPackageProblem {
    data class SizeMismatch(val expected: Long, val actual: Long) : PluginPackageProblem
    data object NotAnApk : PluginPackageProblem
    data class PackageMismatch(val expected: String, val actual: String) : PluginPackageProblem
    data class VersionMismatch(val expected: Long, val actual: Long) : PluginPackageProblem
    /** The package is not signed by a certificate the index declares (plugin-center T11). zh-CN: 安装包的签名证书不在索引声明之内 (plugin-center T11). */
    data class UndeclaredSigner(val packageName: String) : PluginPackageProblem
    /** The package must be official but is not signed by the official certificate (companion T6, D4). zh-CN: 要求官方安装包, 但未由官方证书签名 (companion T6, D4). */
    data class UnofficialSigner(val packageName: String) : PluginPackageProblem
    data class SignatureMismatch(val packageName: String) : PluginPackageProblem
    data class VersionDowngrade(val installed: Long, val archive: Long) : PluginPackageProblem
    data class AbiMismatch(val archiveAbis: Set<String>, val deviceAbis: List<String>) : PluginPackageProblem
    data class SdkTooLow(val minSdk: Int, val deviceSdk: Int) : PluginPackageProblem
    data class InsufficientStorage(val required: Long, val usable: Long) : PluginPackageProblem
}

/**
 * Checks a downloaded package before any installer sees it, in the order of feedback-680 T3: size, then package name
 * and versionCode, then the certificates the index declares (plugin-center T11) and the official certificate when it is
 * required (companion T6), then the signature and version against the installed package, then ABI and API level.
 *
 * zh-CN: 在交给任何安装器之前检查下载的安装包, 顺序按 feedback-680 T3: 大小, 包名与 versionCode, 索引声明的证书 (plugin-center T11)
 * 与要求时的官方证书 (companion T6), 与已安装版本比较签名与版本, 最后是 ABI 与 API 级别.
 */
object PluginPackageVerifier {

    private const val TAG = "PluginPackageVerifier"

    fun check(
        archive: PluginArchiveFacts,
        expectation: PluginPackageExpectation?,
        installed: PluginInstalledFacts?,
        deviceAbis: List<String>,
        deviceSdk: Int,
        dataUsableBytes: Long? = null,
        officialSignerSha256: Set<String> = PluginTrustManager.OFFICIAL_SHA_256,
    ): PluginPackageProblem? {
        expectation?.sizeBytes?.takeIf { it > 0 }?.let { expected ->
            if (archive.sizeBytes != expected) return PluginPackageProblem.SizeMismatch(expected, archive.sizeBytes)
        }
        val packageName = archive.packageName ?: return PluginPackageProblem.NotAnApk
        expectation?.packageName?.takeIf { it.isNotBlank() }?.let { expected ->
            if (expected != packageName) return PluginPackageProblem.PackageMismatch(expected, packageName)
        }
        val versionCode = archive.versionCode ?: 0L
        expectation?.versionCode?.takeIf { it > 0 }?.let { expected ->
            if (expected != versionCode) return PluginPackageProblem.VersionMismatch(expected, versionCode)
        }
        // A rotated key keeps the declared certificate in the history. An index without the field (third-party releases) or
        // signers the system could not read skip the check.
        // zh-CN: 密钥轮换后历史中仍有声明的证书. 索引未提供该字段 (第三方发布) 或系统未能读出签名时跳过.
        val declared = expectation?.signerSha256.orEmpty().mapTo(HashSet()) { it.lowercase() }
        if (declared.isNotEmpty() && archive.signerSha256.isNotEmpty() && archive.signerSha256.none { it.lowercase() in declared }) {
            return PluginPackageProblem.UndeclaredSigner(packageName)
        }
        // Unlike the declared certificates, signers that cannot be read fail: nothing else vouches for such a package (companion T6).
        // zh-CN: 与索引声明的证书不同, 读不出签名时不通过: 这类安装包没有其他来源保证 (companion T6).
        if (expectation?.requireOfficialSigner == true && archive.signerSha256.none { it.lowercase() in officialSignerSha256 }) {
            return PluginPackageProblem.UnofficialSigner(packageName)
        }
        if (installed != null) {
            // Unknown signers on either side skip the check and leave it to the installer.
            // zh-CN: 任何一方签名未知时跳过, 交给安装器判断.
            if (archive.signerSha256.isNotEmpty() && installed.signerSha256.isNotEmpty() &&
                archive.signerSha256.none { it in installed.signerSha256 }
            ) return PluginPackageProblem.SignatureMismatch(packageName)
            if (versionCode < installed.versionCode) return PluginPackageProblem.VersionDowngrade(installed.versionCode, versionCode)
        }
        if (archive.nativeAbis.isNotEmpty() && deviceAbis.isNotEmpty() && deviceAbis.none { it in archive.nativeAbis }) {
            return PluginPackageProblem.AbiMismatch(archive.nativeAbis, deviceAbis)
        }
        archive.minSdk?.let { minSdk ->
            if (minSdk > deviceSdk) return PluginPackageProblem.SdkTooLow(minSdk, deviceSdk)
        }
        // The installer stages a copy of the package and usually extracts its native libraries, so less than twice
        // the package size cannot work. The system installer path reports no status, so this is said up front.
        // zh-CN: 安装器会暂存一份安装包, 通常还会解压原生库, 可用空间不足安装包两倍时必然失败. 系统安装器路径不回报状态, 因此提前说明.
        dataUsableBytes?.let { usable ->
            val required = archive.sizeBytes * 2
            if (usable in 0 until required) return PluginPackageProblem.InsufficientStorage(required, usable)
        }
        return null
    }

    /** Reads [file] and the installed package, then runs [check]. zh-CN: 读取 [file] 与已安装的包, 然后执行 [check]. */
    suspend fun verify(context: Context, file: File, expectation: PluginPackageExpectation?): PluginPackageProblem? = withContext(Dispatchers.IO) {
        val archive = readArchive(context, file)
        val installed = archive.packageName?.let { readInstalled(context, it) }
        val dataUsable = runCatching { Environment.getDataDirectory().usableSpace }.getOrNull()
        check(archive, expectation, installed, Build.SUPPORTED_ABIS.toList(), Build.VERSION.SDK_INT, dataUsable).also { problem ->
            PluginCenterProcessLogger.i(
                "Downloaded package check: package=${archive.packageName}, versionCode=${archive.versionCode}, " +
                        "size=${archive.sizeBytes}, expected=${expectation?.packageName}/${expectation?.versionCode}/${expectation?.sizeBytes}, " +
                        "signers=${archive.signerSha256.size}/${expectation?.signerSha256?.size ?: 0} declared, " +
                        "officialRequired=${expectation?.requireOfficialSigner == true}, " +
                        "installed=${installed?.versionCode}, problem=${problem?.javaClass?.simpleName ?: "none"}.",
            )
        }
    }

    /**
     * Reads [file] as an archive. The signers come from `signingInfo` from API 28 on; when it is empty, `GET_SIGNATURES` is read
     * once more ([archiveSignerSha256], Q65). The plugin checks, the companion packs and the app update ([AppUpdates][org.autojs.autojs.network.update.AppUpdates])
     * all read archives here.
     * zh-CN: 读取安装包 [file]. API 28 起签名者取自 `signingInfo`; 为空时再用 `GET_SIGNATURES` 读一次 ([archiveSignerSha256], Q65). 插件检查, 伴生包与应用更新
     * ([AppUpdates][org.autojs.autojs.network.update.AppUpdates]) 都在这里读取安装包.
     */
    @Suppress("DEPRECATION")
    fun readArchive(context: Context, file: File): PluginArchiveFacts {
        val sdkInt = Build.VERSION.SDK_INT
        val flags = if (sdkInt >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val manager = context.packageManager
        val info = runCatching { manager.getPackageArchiveInfo(file.path, flags) }.getOrNull()
        val nativeAbis = if (info == null) emptySet() else runCatching {
            ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("lib/") && it.endsWith(".so") }
                    .mapNotNull { it.split('/').getOrNull(1)?.takeIf { abi -> abi.isNotBlank() } }
                    .toSet()
            }
        }.getOrDefault(emptySet())
        return PluginArchiveFacts(
            sizeBytes = file.length(),
            packageName = info?.packageName,
            versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it) },
            signerSha256 = info?.let { read ->
                archiveSignerSha256(sdkInt, signerSha256(read)) {
                    val legacy = runCatching { manager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES) }.getOrNull()
                        ?.takeIf { it.packageName == read.packageName }?.let(::signerSha256).orEmpty()
                    runCatching { Log.i(TAG, "Archive ${read.packageName}: no signingInfo on API $sdkInt, ${legacy.size} signer(s) read with GET_SIGNATURES.") }
                    legacy
                }
            }.orEmpty(),
            nativeAbis = nativeAbis,
            minSdk = info?.applicationInfo?.minSdkVersion,
        )
    }

    /**
     * The signers of an archive (Q65). [read] holds what the first read gave: `signingInfo` (`GET_SIGNING_CERTIFICATES`) from API 28
     * on, `signatures` below. Android 9 and 10 give no `signingInfo` for an archive at all (AVDs of API 28 and 29; API 30 - 33 give
     * it), while `GET_SIGNATURES` still names its signers; so from API 28 on an empty [read] is followed by one read of [legacy].
     * Below API 28 the first read already was `GET_SIGNATURES`. When both are empty nothing is assumed:
     * the checks that skip unknown signers still skip, and those that require them ([PluginPackageExpectation.requireOfficialSigner],
     * the app update) still fail. With a rotated key `GET_SIGNATURES` names only the oldest certificate (T42).
     *
     * zh-CN: 安装包的签名者 (Q65). [read] 是第一次读取得到的: API 28 起为 `signingInfo` (`GET_SIGNING_CERTIFICATES`), 以下为 `signatures`.
     * Android 9 与 10 读安装包时完全不给 `signingInfo` (API 28 与 29 的 AVD; API 30 - 33 会给), 而 `GET_SIGNATURES` 仍能读出签名者;
     * 因此 API 28 起 [read] 为空时再读一次 [legacy]. API 28 以下第一次读取已经是 `GET_SIGNATURES`. 两者都为空时不作任何假定: 对未知签名跳过的检查仍然跳过,
     * 要求签名的检查 ([PluginPackageExpectation.requireOfficialSigner], 应用更新) 仍然不通过. 密钥轮换过的安装包, `GET_SIGNATURES` 只给出最早的证书 (T42).
     */
    internal fun archiveSignerSha256(sdkInt: Int, read: Set<String>, legacy: () -> Set<String>): Set<String> = when {
        read.isNotEmpty() -> read
        sdkInt >= Build.VERSION_CODES.P -> legacy()
        else -> emptySet()
    }

    /** The installed version and signers of [packageName], null when it is not installed. zh-CN: [packageName] 的已装版本与签名者, 未安装时为 null. */
    @Suppress("DEPRECATION")
    internal fun readInstalled(context: Context, packageName: String): PluginInstalledFacts? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = runCatching { context.packageManager.getPackageInfo(packageName, flags) }.getOrNull() ?: return null
        return PluginInstalledFacts(PackageInfoCompat.getLongVersionCode(info), signerSha256(info))
    }

    @Suppress("DEPRECATION")
    private fun signerSha256(info: PackageInfo): Set<String> {
        val signatures: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo
            when {
                signing == null -> info.signatures?.toList().orEmpty()
                signing.hasMultipleSigners() -> signing.apkContentsSigners?.toList().orEmpty()
                else -> signing.signingCertificateHistory?.toList().orEmpty() + signing.apkContentsSigners?.toList().orEmpty()
            }
        } else {
            info.signatures?.toList().orEmpty()
        }
        return signatures.mapNotNullTo(linkedSetOf()) { signature ->
            runCatching { MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } }.getOrNull()
        }
    }

    /** A sentence for the failure dialog. zh-CN: 失败对话框中的说明. */
    fun describe(context: Context, problem: PluginPackageProblem): String = when (problem) {
        is PluginPackageProblem.SizeMismatch -> context.getString(
            R.string.text_plugin_package_problem_size_mismatch,
            sizeText(context, problem.expected), sizeText(context, problem.actual),
        )
        PluginPackageProblem.NotAnApk -> context.getString(R.string.text_plugin_package_problem_not_an_apk)
        is PluginPackageProblem.PackageMismatch -> context.getString(R.string.text_plugin_package_problem_package_mismatch, problem.expected, problem.actual)
        is PluginPackageProblem.VersionMismatch -> context.getString(R.string.text_plugin_package_problem_version_mismatch, problem.expected, problem.actual)
        is PluginPackageProblem.UndeclaredSigner -> context.getString(R.string.text_plugin_package_problem_undeclared_signer, problem.packageName)
        is PluginPackageProblem.UnofficialSigner -> context.getString(R.string.text_plugin_package_problem_unofficial_signer, problem.packageName)
        is PluginPackageProblem.SignatureMismatch -> context.getString(R.string.text_plugin_package_problem_signature_mismatch, problem.packageName)
        is PluginPackageProblem.VersionDowngrade -> context.getString(R.string.text_plugin_package_problem_version_downgrade, problem.archive, problem.installed)
        is PluginPackageProblem.AbiMismatch -> context.getString(
            R.string.text_plugin_package_problem_abi_mismatch,
            problem.archiveAbis.sorted().joinToString(", "), problem.deviceAbis.joinToString(", "),
        )
        is PluginPackageProblem.SdkTooLow -> context.getString(R.string.text_plugin_package_problem_sdk_too_low, problem.minSdk, problem.deviceSdk)
        is PluginPackageProblem.InsufficientStorage -> context.getString(
            R.string.text_plugin_package_problem_insufficient_storage,
            Formatter.formatFileSize(context, problem.required), Formatter.formatFileSize(context, problem.usable),
        )
    }

    private fun sizeText(context: Context, bytes: Long) = "${Formatter.formatFileSize(context, bytes)} ($bytes B)"
}
