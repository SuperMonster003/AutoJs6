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

    /**
     * Every APK the release offers (docs/feedback-680/ROADMAP.md P31.1); empty for an index entry that only names [apkUrl].
     * [apkUrl], [apkSha256], [apkSizeBytes] and [apkSignerSha256] describe the package to install: the automatic pick, or the
     * package of the ABI the user chose for the plugin (P31.3).
     * zh-CN: 发行提供的全部 APK (docs/feedback-680/ROADMAP.md P31.1); 只给出 [apkUrl] 的索引条目为空. [apkUrl], [apkSha256], [apkSizeBytes]
     * 与 [apkSignerSha256] 描述要安装的包: 自动挑选的包, 或用户为该插件选择的 ABI 的包 (P31.3).
     */
    val assets: List<PluginIndexReleaseAsset> = emptyList(),

    /**
     * The ABI the user chose for the plugin when this release has no package of it, so the automatic pick is installed this
     * time (P31.3, Q176); null otherwise. Never cached.
     * zh-CN: 用户为该插件选择的 ABI 在本发行中没有安装包时为该 ABI, 本次安装自动挑选的包 (P31.3, Q176); 否则为 null. 不写入缓存.
     */
    val abiChoiceMissing: String? = null,
) {
    /**
     * The package of this release at [url] (P31.1): the `apk*` members when [apkUrl] is [url], otherwise the asset at [url]
     * (with the release's signers when the asset names none); null when the release has no package there. Lets a lookup by
     * download address find a package of another ABI as well.
     * zh-CN: 本发行位于 [url] 的安装包 (P31.1): [apkUrl] 为 [url] 时取 `apk*` 成员, 否则取地址为 [url] 的资产 (资产未列签名时用本发行的签名);
     * 本发行在该地址没有安装包时为 null. 使按下载地址的查找也能找到其他 ABI 的安装包.
     */
    fun packageAt(url: String?): PluginIndexReleaseAsset? = when {
        url.isNullOrBlank() -> null
        apkUrl == url -> PluginIndexReleaseAsset(
            name = assets.firstOrNull { it.url == url }?.name ?: url.substringBefore('?').substringAfterLast('/'),
            url = url,
            sizeBytes = apkSizeBytes,
            sha256 = apkSha256,
            signerSha256 = apkSignerSha256,
        )
        else -> assets.firstOrNull { it.url == url }?.let { it.copy(signerSha256 = it.signerSha256.ifEmpty { apkSignerSha256 }) }
    }
}
