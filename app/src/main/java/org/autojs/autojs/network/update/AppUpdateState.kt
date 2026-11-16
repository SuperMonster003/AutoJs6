package org.autojs.autojs.network.update

import org.autojs.plugin.downloadkit.DownloadFailure

/**
 * The state of the app update download (plugin-center T22), one per process: the progress dialog, the About page, the
 * snackbar of the home page and the update dialog all follow it.
 *
 * - [Idle]: nothing in progress (an unfinished `.part` may wait in the store for the next start).
 * - [Downloading]: bytes arrive; [Downloading.retry] is set while an automatic retry waits.
 * - [Verifying]: a cached package is hashed again, or a finished package is checked (SHA-256, package name, certificate, version).
 * - [Downloaded]: a checked package rests in the store; any entry installs it without a request.
 * - [Failed]: the download or the check failed; [Failed.hasFile] tells whether a finished package is still there (only then
 *   "Save to Download" is offered).
 *
 * zh-CN: 应用更新下载的状态 (plugin-center T22), 每个进程一份: 进度框, 关于页, 主页提示条与更新对话框都跟随它. [Idle] 没有进行中的下载 (仓库里可能留着
 * 未完成的 `.part`, 下次开始时续传); [Downloading] 正在接收字节, 自动重试等待期间 [Downloading.retry] 有值; [Verifying] 重新计算缓存安装包的哈希, 或检查下载完的
 * 安装包 (SHA-256, 包名, 证书, 版本); [Downloaded] 已检查的安装包留在仓库里, 任一入口再点即安装, 不发请求; [Failed] 下载或检查失败, [Failed.hasFile] 表示仓库里是否
 * 仍有完整的安装包 (仅此时提供 "保存到 Download").
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
sealed interface AppUpdateState {

    val target: AppUpdateTarget?

    /** Whether bytes are moving or being checked. zh-CN: 是否正在下载或校验. */
    val isActive: Boolean get() = this is Downloading || this is Verifying

    data object Idle : AppUpdateState {
        override val target: AppUpdateTarget? get() = null
    }

    data class Downloading(
        override val target: AppUpdateTarget,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val retry: Retry? = null,
    ) : AppUpdateState

    data class Verifying(
        override val target: AppUpdateTarget,
        val checkedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateState

    data class Downloaded(
        override val target: AppUpdateTarget,
        val key: String,
        val sizeBytes: Long,
    ) : AppUpdateState

    data class Failed(
        override val target: AppUpdateTarget,
        val failure: AppUpdateFailure,
        val hasFile: Boolean,
    ) : AppUpdateState

    /** An automatic retry waiting [delayMillis] before its [count]-th attempt of [of]. zh-CN: 第 [count] / [of] 次自动重试前等待 [delayMillis]. */
    data class Retry(val count: Int, val of: Int, val delayMillis: Long, val failure: DownloadFailure)
}

/**
 * Why an app update failed. zh-CN: 应用更新失败的原因.
 */
sealed interface AppUpdateFailure {

    /** The download failed (feedback-680 failure details: host, HTTP status, bytes, retries). zh-CN: 下载失败 (feedback-680 的失败详情). */
    data class Fetch(val failure: DownloadFailure) : AppUpdateFailure

    /** The finished package failed the check of red line 13 and was deleted. zh-CN: 下载完的安装包未通过红线 13 的检查, 已删除. */
    data class Package(val problem: AppUpdatePackageProblem) : AppUpdateFailure
}
