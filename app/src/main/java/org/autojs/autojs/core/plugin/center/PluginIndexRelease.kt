package org.autojs.autojs.core.plugin.center

data class PluginIndexRelease(
    val versionName: String,
    val versionCode: Long = 0L,
    val versionDate: String? = null,

    val apkUrl: String? = null,
    val apkSha256: String? = null,
    val apkSizeBytes: Long? = null,
    /**
     * SHA-256 of the signing certificates the index declares for the APK (`signerSha256` of the release asset, plugin-center
     * T11); empty when the index does not say.
     * zh-CN: 索引为该 APK 声明的签名证书 SHA-256 (发布资产的 `signerSha256`, plugin-center T11); 索引未提供时为空.
     */
    val apkSignerSha256: List<String> = emptyList(),

    val changelogUrl: String? = null,
    val changelogText: String? = null,

    /** True when this release was selected from the APK Builder compatibility matrix. */
    val compatibilityMatrixMatched: Boolean = false,
    val nativePageAlignment: Long? = null,
    val nativePageAlignmentSource: String? = null,
)
