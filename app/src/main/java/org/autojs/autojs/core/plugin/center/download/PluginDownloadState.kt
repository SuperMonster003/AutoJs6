package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageProblem

/**
 * One index package for [PluginDownloadManager] (plugin-center T6): what to fetch and what the package must be. [sha256]
 * keys it in the package store, so only index releases with a SHA-256 come here; a URL the user typed keeps its modal
 * download (T10). [installWhenReady] asks for the installation once the package is ready (D5): the install coordinator
 * starts it when Plugin Center is in the foreground, otherwise the package stays "downloaded". [confirmBeforeInstall]
 * keeps the "APK information" confirmation for a package that does not meet D11 (see [PluginDirectInstallPolicy]).
 *
 * zh-CN: [PluginDownloadManager] 处理的一个索引安装包 (plugin-center T6): 要获取什么, 安装包应当满足什么. [sha256] 是它在安装包仓库中的键,
 * 因此只有带 SHA-256 的索引发布会来到这里; 用户输入的 URL 保留模态下载 (T10). [installWhenReady] 表示安装包就绪后安装 (D5): 插件中心在前台时
 * 由安装协调器开始安装, 否则停在 "已下载". [confirmBeforeInstall] 为不满足 D11 的安装包保留 "APK 信息" 确认 (见 [PluginDirectInstallPolicy]).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
data class PluginDownloadRequest(
    val packageName: String,
    val title: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long? = null,
    val versionCode: Long? = null,
    val signerSha256: Set<String> = emptySet(),
    val origin: PluginPackageMeta.Origin = PluginPackageMeta.Origin.USER,
    val installWhenReady: Boolean = false,
    val confirmBeforeInstall: Boolean = true,
) {
    val key: String = PluginPackageKey.of(url, sha256)

    val target: PluginDownloadTarget
        get() = PluginDownloadTarget(packageName, key, versionCode?.takeIf { it > 0 }, sizeBytes?.takeIf { it > 0 }, url)

    /** What the package must be before an installer sees it (red line 1). zh-CN: 交给安装器之前安装包应当满足的预期 (红线 1). */
    val expectation: PluginPackageExpectation
        get() = PluginPackageExpectation(
            packageName = packageName,
            versionCode = versionCode?.takeIf { it > 0 },
            sizeBytes = sizeBytes?.takeIf { it > 0 },
            sha256 = sha256,
            signerSha256 = signerSha256,
        )

    internal fun toFetchRequest() = PluginPackageFetcher.Request(
        url = url,
        expectedSha256 = sha256,
        expectedSizeBytes = sizeBytes,
        packageName = packageName,
        versionCode = versionCode,
        origin = origin,
    )
}

/**
 * The package a state is about: its store [key] and target [versionCode], so a row can tell whether the state belongs to
 * the release it shows. [url] is null for a state restored from the store without one.
 * zh-CN: 状态所对应的安装包: 仓库中的 [key] 与目标 [versionCode], 列表行据此判断状态是否属于其显示的发布. 从仓库恢复且没有 URL 的状态 [url] 为 null.
 */
data class PluginDownloadTarget(
    val packageName: String,
    val key: String,
    val versionCode: Long? = null,
    val sizeBytes: Long? = null,
    val url: String? = null,
)

/** Why a download did not give an installable package. zh-CN: 下载未能得到可安装的安装包的原因. */
sealed interface PluginDownloadFailure {
    /** The fetch failed after its automatic retries (feedback-680 T2 details). zh-CN: 自动重试之后获取仍失败 (feedback-680 T2 的细节). */
    data class Fetch(val failure: PluginPackageFetcher.Failure) : PluginDownloadFailure

    /** The package failed a check of [org.autojs.autojs.core.plugin.center.PluginPackageVerifier] and left the store. zh-CN: 安装包未通过校验, 已移出仓库. */
    data class Package(val problem: PluginPackageProblem) : PluginDownloadFailure
}

/**
 * The state of one plugin package in [PluginDownloadManager] (plugin-center T6). Every state but [Idle] names its
 * [target]. [Queued], [Verifying], [Downloading] and [Installing] are active; [Partial] (an unfinished download kept for
 * resuming), [Downloaded] (a finished package, with the reason the last installation did not finish) and [Failed] rest.
 *
 * zh-CN: 一个插件安装包在 [PluginDownloadManager] 中的状态 (plugin-center T6). 除 [Idle] 外每个状态都带有 [target]. [Queued], [Verifying],
 * [Downloading] 与 [Installing] 为进行中; [Partial] (为续传保留的未完成下载), [Downloaded] (已完成的安装包, 带上次安装未完成的原因) 与 [Failed] 为静止状态.
 */
sealed interface PluginDownloadState {

    val target: PluginDownloadTarget?

    val isActive: Boolean get() = false

    data object Idle : PluginDownloadState {
        override val target: PluginDownloadTarget? get() = null
    }

    /** Waiting for one of the parallel downloads (T6: two at a time). zh-CN: 等待并行下载的名额 (T6: 同时两个). */
    data class Queued(override val target: PluginDownloadTarget) : PluginDownloadState {
        override val isActive get() = true
    }

    /** A cached package is hashed again before it is used (D12). zh-CN: 使用缓存的安装包之前重新计算哈希 (D12). */
    data class Verifying(override val target: PluginDownloadTarget, val checkedBytes: Long, val totalBytes: Long) : PluginDownloadState {
        override val isActive get() = true
    }

    /**
     * [downloadedBytes] counts the bytes on disk, a resumed part included; [totalBytes] is -1 when unknown. [retry] is set
     * while an automatic retry waits (feedback-680 T2).
     * zh-CN: [downloadedBytes] 为磁盘上的字节数 (含续传的部分); 未知总长时 [totalBytes] 为 -1. 自动重试等待期间 [retry] 不为 null (feedback-680 T2).
     */
    data class Downloading(
        override val target: PluginDownloadTarget,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val retry: Retry? = null,
    ) : PluginDownloadState {
        override val isActive get() = true
    }

    /** An unfinished download (cancelled, failed or left by an ended process) that the next download resumes. zh-CN: 下一次下载会续传的未完成下载 (已取消, 失败或进程结束时留下). */
    data class Partial(override val target: PluginDownloadTarget, val downloadedBytes: Long, val totalBytes: Long) : PluginDownloadState

    /** A finished package waiting for its installation (D1, D5). zh-CN: 等待安装的已完成安装包 (D1, D5). */
    data class Downloaded(override val target: PluginDownloadTarget, val lastInstallFailure: String? = null) : PluginDownloadState

    /** [waiting] while another installation runs (one at a time, T7). zh-CN: 其他安装正在进行时 [waiting] 为真 (一次只装一个, T7). */
    data class Installing(override val target: PluginDownloadTarget, val waiting: Boolean = false) : PluginDownloadState {
        override val isActive get() = true
    }

    /** [downloadedBytes] are kept in the `.part` for the next attempt. zh-CN: [downloadedBytes] 保留在 `.part` 中供下一次尝试续传. */
    data class Failed(
        override val target: PluginDownloadTarget,
        val failure: PluginDownloadFailure,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
    ) : PluginDownloadState

    /** An automatic retry: the [retry]-th of [of], after [delayMillis]. zh-CN: 一次自动重试: 共 [of] 次中的第 [retry] 次, 等待 [delayMillis] 后开始. */
    data class Retry(val retry: Int, val of: Int, val delayMillis: Long, val failure: PluginPackageFetcher.Failure)
}
