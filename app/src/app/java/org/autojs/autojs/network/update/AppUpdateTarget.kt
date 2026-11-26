package org.autojs.autojs.network.update

import org.autojs.plugin.downloadkit.DownloadKey
import org.autojs.plugin.downloadkit.DownloadMeta
import org.autojs.plugin.downloadkit.DownloadRequest

/**
 * The release asset an app update downloads (plugin-center P11, T21): the version from `version.properties`, the asset the
 * picker chose for the device ABI, and the expected size and SHA-256 from the asset's `digest`. [sha256] is null for assets
 * uploaded before GitHub added the digest; the download then uses the URL as its key and resumes with the ETag.
 *
 * [versionCode] starts as the value of `version.properties` and becomes the package's own versionCode once the downloaded
 * package passed the check (the retention rules compare it with the installed version).
 *
 * zh-CN: 应用更新要下载的发布资产 (plugin-center P11, T21): `version.properties` 中的版本, 按设备 ABI 选出的资产, 以及来自资产 `digest` 的预期大小与 SHA-256.
 * GitHub 增加 digest 之前上传的资产 [sha256] 为 null, 此时以 URL 为键, 靠 ETag 续传. [versionCode] 起初是 `version.properties` 的值, 下载的安装包通过检查后
 * 改为安装包自己的 versionCode (保留规则拿它与已安装的版本比较).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
data class AppUpdateTarget(
    val versionName: String,
    val versionCode: Long,
    val abi: String?,
    val assetName: String,
    val url: String,
    val sha256: String?,
    val sizeBytes: Long,
) {

    /** The store key: the SHA-256 when known, otherwise derived from the URL. zh-CN: 仓库键: 已知时为 SHA-256, 否则由 URL 推出. */
    val key: String get() = DownloadKey.of(url, sha256)

    val hasSha256: Boolean get() = DownloadKey.isSha256Key(key)

    fun toRequest(): DownloadRequest = DownloadRequest(
        url = url,
        expectedSha256 = sha256,
        expectedSizeBytes = sizeBytes.takeIf { it > 0 },
        extras = mapOf(
            EXTRA_VERSION_NAME to versionName,
            EXTRA_VERSION_CODE to versionCode,
            EXTRA_ABI to abi,
            EXTRA_ASSET_NAME to assetName,
        ),
    )

    /** Whether [other] downloads the same file. zh-CN: [other] 是否下载同一个文件. */
    fun sameFileAs(other: AppUpdateTarget?): Boolean = other != null && other.key == key

    companion object {

        const val EXTRA_VERSION_NAME = "versionName"
        const val EXTRA_VERSION_CODE = "versionCode"
        const val EXTRA_ABI = "abi"
        const val EXTRA_ASSET_NAME = "assetName"

        /**
         * The target recorded in [meta] (written by [toRequest]), or null when the entry was not written by an app update.
         * zh-CN: [meta] 中记录的下载目标 (由 [toRequest] 写入); 不是应用更新写入的条目时为 null.
         */
        @JvmStatic
        fun fromMeta(meta: DownloadMeta): AppUpdateTarget? {
            val url = meta.url ?: return null
            val versionName = meta.string(EXTRA_VERSION_NAME)?.takeIf { it.isNotBlank() } ?: return null
            return AppUpdateTarget(
                versionName = versionName,
                versionCode = meta.long(EXTRA_VERSION_CODE) ?: 0L,
                abi = meta.string(EXTRA_ABI),
                assetName = meta.string(EXTRA_ASSET_NAME)?.takeIf { it.isNotBlank() } ?: url.substringAfterLast('/'),
                url = url,
                sha256 = meta.key.takeIf { DownloadKey.isSha256Key(it) },
                sizeBytes = meta.sizeBytes ?: -1L,
            )
        }
    }
}
