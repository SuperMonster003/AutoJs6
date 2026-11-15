package org.autojs.autojs.core.plugin.center.batch

import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.batch.PluginBatchDownloads.End
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget
import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * plugin-center P5.1 (T12, T6): how the batch core reads the download manager state of a package it asked for. Running
 * states (and an installation the coordinator runs for a row) keep it waiting; a finished package of its key is ready;
 * a failure keeps its details; a rested part, a replacing version or an idle state end it without a package.
 * zh-CN: plugin-center P5.1 (T12, T6): 批量核心如何解读它所请求安装包的下载管理器状态. 进行中的状态 (以及协调器为某一行进行的安装) 让它继续等待;
 * 该键的已完成安装包即就绪; 失败保留细节; 停下的未完成部分, 替换它的其他版本或空闲状态结束等待且没有安装包.
 */
class PluginBatchDownloadsTest {

    private val key = "a".repeat(64)
    private val target = PluginDownloadTarget("org.example.batch", key, 20L, 1000L, "https://example.com/batch-20.apk")
    private val other = PluginDownloadTarget("org.example.batch", "b".repeat(64), 21L, 1000L, "https://example.com/batch-21.apk")

    @Test
    fun runningStatesKeepWaiting() {
        assertNull(PluginBatchDownloads.endOf(PluginDownloadState.Queued(target), key))
        assertNull(PluginBatchDownloads.endOf(PluginDownloadState.Verifying(target, 10L, 1000L), key))
        assertNull(PluginBatchDownloads.endOf(PluginDownloadState.Downloading(target, 10L, 1000L), key))
        assertNull("An installation the coordinator runs for a row is awaited", PluginBatchDownloads.endOf(PluginDownloadState.Installing(target, waiting = false), key))
    }

    @Test
    fun aFinishedPackageOfTheKeyIsReadyAndAFailureKeepsItsDetails() {
        assertEquals(End.Ready, PluginBatchDownloads.endOf(PluginDownloadState.Downloaded(target), key))
        assertEquals(End.Ready, PluginBatchDownloads.endOf(PluginDownloadState.Downloaded(target, "The installation was not confirmed"), key))
        val fetch = PluginDownloadFailure.Fetch(
            PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.HTTP_STATUS, "HTTP 503", target.url!!, "example.com", httpStatus = 503, retries = 2),
        )
        assertEquals(End.Failed(fetch), PluginBatchDownloads.endOf(PluginDownloadState.Failed(target, fetch, 300L, 1000L), key))
        val refused = PluginDownloadFailure.Package(PluginPackageProblem.UnofficialSigner("org.example.batch"))
        assertEquals(End.Failed(refused), PluginBatchDownloads.endOf(PluginDownloadState.Failed(target, refused), key))
    }

    @Test
    fun aRestedPartAnotherVersionOrIdleEndWithoutAPackage() {
        assertEquals(End.Stopped, PluginBatchDownloads.endOf(PluginDownloadState.Partial(target, 300L, 1000L), key))
        assertEquals("A download of another version replaced it", End.Stopped, PluginBatchDownloads.endOf(PluginDownloadState.Downloading(other, 10L, 1000L), key))
        assertEquals(End.Stopped, PluginBatchDownloads.endOf(PluginDownloadState.Downloaded(other), key))
        assertEquals(End.Gone, PluginBatchDownloads.endOf(PluginDownloadState.Idle, key))
    }
}
