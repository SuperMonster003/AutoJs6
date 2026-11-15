package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation

/**
 * D11: which index packages go to the installer without the "APK information" confirmation and without a copy into
 * `cacheDir/from_uri/`. A release of the official index qualifies when the index names everything the checks need: the
 * size, the SHA-256, the package name, the version code and the signer certificates (T11), so the package that passed
 * them is exactly the declared one. Releases of other indexes, releases without one of those facts, "Install from URL"
 * and local files keep the confirmation.
 *
 * zh-CN: D11: 哪些索引安装包无需 "APK 信息" 确认, 也不复制到 `cacheDir/from_uri/`, 直接交给安装器. 官方索引中的发布满足条件的前提是索引给出了
 * 校验所需的全部信息: 大小, SHA-256, 包名, 版本号与签名证书 (T11), 这样通过校验的安装包就正是索引声明的那一个. 其他索引的发布, 缺少其中任一信息的发布,
 * "从 URL 安装" 与本地文件保留确认框.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginDirectInstallPolicy {

    fun isDirect(source: PluginIndexSource?, expectation: PluginPackageExpectation?): Boolean {
        if (source != PluginIndexSource.OFFICIAL || expectation == null) return false
        return PluginPackageKey.normalizeSha256(expectation.sha256) != null &&
                (expectation.sizeBytes ?: 0L) > 0L &&
                !expectation.packageName.isNullOrBlank() &&
                (expectation.versionCode ?: 0L) > 0L &&
                expectation.signerSha256.any { it.isNotBlank() }
    }
}
