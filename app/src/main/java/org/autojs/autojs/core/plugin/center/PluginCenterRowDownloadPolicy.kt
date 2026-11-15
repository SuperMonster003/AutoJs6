package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import kotlin.math.roundToInt

/**
 * What a Plugin Center row shows for the download of its plugin, and what a tap does (plugin-center P3, D1, D7, T9). A
 * pure function of the row item and the [PluginDownloadState] of its package, shared by the row view (presentation) and
 * the page (the action of a tap, read again at tap time).
 *
 * - The row's release is the installable one of a plugin that is not installed, or the update of an installed one
 *   ([releaseOf]). Running states (queued, verifying, downloading, installing) always show; resting ones (partial,
 *   downloaded, failed) only when they are about that release, so a package of another version never marks the row.
 * - The button of a plugin that is not installed (the update button of an installed one) offers: download, cancel (with
 *   a ring), install the downloaded package, nothing while installing, or the reason of a failure.
 *
 * zh-CN: 插件中心列表行针对其插件的下载显示什么, 以及点按的作用 (plugin-center P3, D1, D7, T9). 是行条目与其安装包 [PluginDownloadState] 的纯函数,
 * 行视图 (显示) 与页面 (点按的作用, 点按时重新读取) 共用.
 * 行的发布是未安装插件的可安装发布, 或已安装插件的更新 ([releaseOf]). 进行中的状态 (排队, 校验中, 下载中, 安装中) 总是显示; 静止状态 (未下完, 已下载, 失败)
 * 只在属于该发布时显示, 其他版本的安装包不会标记该行. 未安装插件的按钮 (已安装插件的 "更新" 按钮) 提供: 下载, 取消 (带进度环), 安装已下载的安装包,
 * 安装期间无操作, 或查看失败原因.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginCenterRowDownloadPolicy {

    /** The release a row downloads. zh-CN: 行所下载的发布. */
    data class Release(val url: String, val sha256: String?, val sizeBytes: Long?, val versionCode: Long?) {
        val key: String get() = PluginPackageKey.of(url, sha256)
    }

    enum class Button {
        /** Nothing downloaded yet, or a part to resume: a tap downloads (and then installs). zh-CN: 尚未下载或有待续传的部分: 点按即下载 (之后安装). */
        DOWNLOAD,

        /** Queued, verifying or downloading, with a ring: a tap cancels. zh-CN: 排队, 校验中或下载中, 带进度环: 点按即取消. */
        CANCEL,

        /** A finished package: a tap installs it from the store without a download (D1). zh-CN: 已完成的安装包: 点按即从仓库安装, 无需下载 (D1). */
        INSTALL,

        /** The installation runs or waits, with a ring: nothing to tap. zh-CN: 安装进行中或等待中, 带进度环: 不可点按. */
        INSTALLING,

        /** The download or the package check failed: a tap shows the reason and the ways on. zh-CN: 下载或安装包检查失败: 点按显示原因与后续方式. */
        FAILURE,
    }

    enum class Action { START, CANCEL, INSTALL_DOWNLOADED, SHOW_FAILURE, NONE }

    /** The line under the description. zh-CN: 描述下方的一行. */
    sealed interface Status {
        data object Queued : Status

        /** [checkedBytes] of [totalBytes] hashed again (D12). zh-CN: 已重新计算哈希 [checkedBytes] / [totalBytes] (D12). */
        data class Verifying(val checkedBytes: Long, val totalBytes: Long) : Status

        /** [retry] is set while an automatic retry waits. zh-CN: 自动重试等待期间 [retry] 不为 null. */
        data class Downloading(val downloadedBytes: Long, val totalBytes: Long, val retry: PluginDownloadState.Retry?) : Status

        /** A part kept for resuming. zh-CN: 为续传保留的部分. */
        data class Paused(val downloadedBytes: Long, val totalBytes: Long) : Status

        data class Installing(val waiting: Boolean) : Status

        /** A downloaded package whose last installation did not finish (D1). zh-CN: 上次安装未完成的已下载安装包 (D1). */
        data class LastInstallFailure(val reason: String) : Status

        data class Failed(val failure: PluginDownloadFailure) : Status
    }

    /**
     * [progress] is the percentage of the ring and the bar, null when unknown (an indeterminate ring, no bar value).
     * [downloaded] marks the row with the "Downloaded" badge.
     * zh-CN: [progress] 为进度环与进度条的百分比, 未知时为 null (不确定的进度环, 进度条无值). [downloaded] 表示行显示 "已下载" 徽标.
     */
    data class Presentation(
        val state: PluginDownloadState,
        val button: Button,
        val status: Status?,
        val progress: Int?,
        val downloaded: Boolean,
    ) {
        val showsRing: Boolean get() = button == Button.CANCEL || button == Button.INSTALLING
        val showsBar: Boolean get() = status is Status.Downloading || status is Status.Verifying || status is Status.Paused
    }

    val IDLE = Presentation(PluginDownloadState.Idle, Button.DOWNLOAD, null, null, downloaded = false)

    fun releaseOf(item: PluginCenterItem): Release? = when {
        !item.isInstalled -> item.installableApkUrl?.takeIf { it.isNotBlank() }?.let {
            Release(it, item.installableApkSha256, item.installableApkSizeBytes, item.versionCode)
        }
        item.isUpdatable -> item.updatableApkUrl?.takeIf { it.isNotBlank() }?.let {
            Release(it, item.updatableApkSha256, item.updatableApkSizeBytes, item.updatableVersionCode)
        }
        else -> null
    }

    /** [state] when the row shows it, otherwise [PluginDownloadState.Idle]. zh-CN: 行显示 [state] 时返回它, 否则返回 [PluginDownloadState.Idle]. */
    fun relevantState(item: PluginCenterItem, state: PluginDownloadState): PluginDownloadState = when {
        state is PluginDownloadState.Idle -> state
        state.isActive -> state
        state.target?.key == releaseOf(item)?.key -> state
        else -> PluginDownloadState.Idle
    }

    fun presentationOf(item: PluginCenterItem, state: PluginDownloadState): Presentation {
        return when (val shown = relevantState(item, state)) {
            PluginDownloadState.Idle -> IDLE
            is PluginDownloadState.Queued -> Presentation(shown, Button.CANCEL, Status.Queued, null, downloaded = false)
            is PluginDownloadState.Verifying -> Presentation(
                shown, Button.CANCEL, Status.Verifying(shown.checkedBytes, shown.totalBytes), percent(shown.checkedBytes, shown.totalBytes), downloaded = false,
            )
            is PluginDownloadState.Downloading -> Presentation(
                shown, Button.CANCEL, Status.Downloading(shown.downloadedBytes, shown.totalBytes, shown.retry),
                percent(shown.downloadedBytes, shown.totalBytes), downloaded = false,
            )
            is PluginDownloadState.Partial -> Presentation(
                shown, Button.DOWNLOAD, Status.Paused(shown.downloadedBytes, shown.totalBytes), percent(shown.downloadedBytes, shown.totalBytes), downloaded = false,
            )
            is PluginDownloadState.Downloaded -> Presentation(
                shown, Button.INSTALL, shown.lastInstallFailure?.takeIf { it.isNotBlank() }?.let(Status::LastInstallFailure), null, downloaded = true,
            )
            is PluginDownloadState.Installing -> Presentation(shown, Button.INSTALLING, Status.Installing(shown.waiting), null, downloaded = true)
            is PluginDownloadState.Failed -> Presentation(shown, Button.FAILURE, Status.Failed(shown.failure), null, downloaded = false)
        }
    }

    /** What a tap on the row's button does in [state]. zh-CN: 在 [state] 下点按行按钮的作用. */
    fun actionOf(item: PluginCenterItem, state: PluginDownloadState): Action = when (presentationOf(item, state).button) {
        Button.DOWNLOAD -> Action.START
        Button.CANCEL -> Action.CANCEL
        Button.INSTALL -> Action.INSTALL_DOWNLOADED
        Button.INSTALLING -> Action.NONE
        Button.FAILURE -> Action.SHOW_FAILURE
    }

    internal fun percent(bytes: Long, total: Long): Int? =
        if (total > 0) ((bytes.coerceAtLeast(0L) * 100.0) / total).roundToInt().coerceIn(0, 100) else null
}
