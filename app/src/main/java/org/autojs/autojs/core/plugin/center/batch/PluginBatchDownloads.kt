package org.autojs.autojs.core.plugin.center.batch

import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState

/**
 * How [PluginBatchInstaller] reads the [PluginDownloadState] of a package it asked [org.autojs.autojs.core.plugin.center.download.PluginDownloadManager]
 * for (plugin-center T12, T6): a pure function, so it is unit tested.
 *
 * zh-CN: [PluginBatchInstaller] 如何解读它向下载管理器请求的安装包的 [PluginDownloadState] (plugin-center T12, T6): 纯函数, 以便单元测试.
 */
internal object PluginBatchDownloads {

    /** How waiting for one package ended. zh-CN: 等待一个安装包的结果. */
    sealed interface End {
        /** The package of the key is in the store: check it and install it. zh-CN: 该键的安装包已在仓库中: 检查后安装. */
        data object Ready : End

        /** The download or the check failed (feedback-680 details). zh-CN: 下载或检查失败 (feedback-680 的细节). */
        data class Failed(val failure: PluginDownloadFailure) : End

        /**
         * Nothing runs for the package any more: the run or the plugin's row cancelled it (a part may rest), or a download
         * of another version replaced it.
         * zh-CN: 该安装包已没有进行中的任务: 运行或插件所在的行取消了它 (可能留下未完成部分), 或被另一个版本的下载替换.
         */
        data object Stopped : End

        /**
         * The state went back to idle without a package: the install coordinator installed it (a row had asked for it), or
         * its files were deleted. The device decides.
         * zh-CN: 状态回到空闲且没有安装包: 安装协调器装上了它 (某一行请求过安装), 或其文件被删除. 以设备为准.
         */
        data object Gone : End
    }

    /**
     * The end that [state] means for the package of [key], null while it still runs (queued, verifying, downloading, or
     * installed by the install coordinator because a row asked for it meanwhile).
     * zh-CN: [state] 对键为 [key] 的安装包意味着的结果; 仍在进行时 (排队, 校验, 下载, 或因某一行请求而正由安装协调器安装) 为 null.
     */
    fun endOf(state: PluginDownloadState, key: String): End? = when {
        state is PluginDownloadState.Idle -> End.Gone
        state.target?.key != key -> End.Stopped
        state is PluginDownloadState.Downloaded -> End.Ready
        state is PluginDownloadState.Failed -> End.Failed(state.failure)
        state is PluginDownloadState.Partial -> End.Stopped
        else -> null
    }
}
