package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Action
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Status
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget
import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P3.2 / P3.4 (D1, D7, T9): what a row shows for each download state of its plugin and what a tap does, for a
 * plugin that is not installed and for the update of an installed one; resting states of another release never mark a row.
 * zh-CN: plugin-center P3.2 / P3.4 (D1, D7, T9): 针对未安装插件与已安装插件的更新, 行在每种下载状态下显示什么以及点按的作用; 其他发布的静止状态不会标记该行.
 */
class PluginCenterRowDownloadPolicyTest {

    private val sha = "a".repeat(64)
    private val updateSha = "b".repeat(64)

    private val notInstalled = PluginCenterItem(
        title = "Fixture", packageName = "org.example.fixture", versionName = "2.0.0", versionCode = 20L, isInstalled = false,
        installableApkUrl = "https://example.com/fixture-20.apk", installableApkSha256 = sha, installableApkSizeBytes = 1000L,
    )
    private val updatable = PluginCenterItem(
        title = "Fixture", packageName = "org.example.fixture", versionName = "1.0.0", versionCode = 10L, isInstalled = true,
        updatableVersionName = "2.0.0", updatableVersionCode = 20L,
        updatableApkUrl = "https://example.com/fixture-20.apk", updatableApkSha256 = updateSha, updatableApkSizeBytes = 1000L,
    )
    private val upToDate = updatable.copy(updatableVersionName = null, updatableVersionCode = null, updatableApkUrl = null, updatableApkSha256 = null)

    private val target = PluginDownloadTarget("org.example.fixture", sha, 20L, 1000L, "https://example.com/fixture-20.apk")
    private val otherTarget = PluginDownloadTarget("org.example.fixture", "c".repeat(64), 19L, 900L, "https://example.com/fixture-19.apk")

    @Test
    fun theReleaseOfARowIsTheInstallableOneOrTheUpdate() {
        assertEquals(sha, PluginCenterRowDownloadPolicy.releaseOf(notInstalled)?.key)
        assertEquals(updateSha, PluginCenterRowDownloadPolicy.releaseOf(updatable)?.key)
        assertEquals(20L, PluginCenterRowDownloadPolicy.releaseOf(updatable)?.versionCode)
        assertNull("An installed plugin without an update has nothing to download", PluginCenterRowDownloadPolicy.releaseOf(upToDate))
    }

    @Test
    fun eachStateHasItsButtonStatusAndAction() {
        fun check(state: PluginDownloadState, button: Button, status: Status?, progress: Int?, downloaded: Boolean, action: Action) {
            val shown = PluginCenterRowDownloadPolicy.presentationOf(notInstalled, state)
            assertEquals("$state button", button, shown.button)
            assertEquals("$state status", status, shown.status)
            assertEquals("$state progress", progress, shown.progress)
            assertEquals("$state downloaded badge", downloaded, shown.downloaded)
            assertEquals("$state action", action, PluginCenterRowDownloadPolicy.actionOf(notInstalled, state))
        }
        check(PluginDownloadState.Idle, Button.DOWNLOAD, null, null, false, Action.START)
        check(PluginDownloadState.Queued(target), Button.CANCEL, Status.Queued, null, false, Action.CANCEL)
        check(PluginDownloadState.Verifying(target, 250L, 1000L), Button.CANCEL, Status.Verifying(250L, 1000L), 25, false, Action.CANCEL)
        check(PluginDownloadState.Downloading(target, 400L, 1000L), Button.CANCEL, Status.Downloading(400L, 1000L, null), 40, false, Action.CANCEL)
        check(PluginDownloadState.Downloading(target, 400L, -1L), Button.CANCEL, Status.Downloading(400L, -1L, null), null, false, Action.CANCEL)
        check(PluginDownloadState.Partial(target, 300L, 1000L), Button.DOWNLOAD, Status.Paused(300L, 1000L), 30, false, Action.START)
        check(PluginDownloadState.Downloaded(target), Button.INSTALL, null, null, true, Action.INSTALL_DOWNLOADED)
        check(
            PluginDownloadState.Downloaded(target, "The installation was cancelled."), Button.INSTALL,
            Status.LastInstallFailure("The installation was cancelled."), null, true, Action.INSTALL_DOWNLOADED,
        )
        check(PluginDownloadState.Installing(target, waiting = true), Button.INSTALLING, Status.Installing(true), null, true, Action.NONE)
        check(PluginDownloadState.Installing(target), Button.INSTALLING, Status.Installing(false), null, true, Action.NONE)
        val failure = PluginDownloadFailure.Fetch(PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.NETWORK, "reset", target.url!!, "example.com"))
        check(PluginDownloadState.Failed(target, failure), Button.FAILURE, Status.Failed(failure), null, false, Action.SHOW_FAILURE)
    }

    @Test
    fun aRunningStateShowsAndARestingOneOfAnotherReleaseDoesNot() {
        assertEquals(Button.CANCEL, PluginCenterRowDownloadPolicy.presentationOf(notInstalled, PluginDownloadState.Downloading(otherTarget, 1L, 900L)).button)
        assertEquals(Button.INSTALLING, PluginCenterRowDownloadPolicy.presentationOf(notInstalled, PluginDownloadState.Installing(otherTarget)).button)
        for (state in listOf(
            PluginDownloadState.Downloaded(otherTarget),
            PluginDownloadState.Partial(otherTarget, 1L, 900L),
            PluginDownloadState.Failed(otherTarget, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)),
        )) {
            assertEquals("$state", PluginCenterRowDownloadPolicy.IDLE, PluginCenterRowDownloadPolicy.presentationOf(notInstalled, state))
        }
    }

    @Test
    fun anInstalledRowFollowsItsUpdateOnly() {
        val update = target.copy(key = updateSha)
        val downloaded = PluginCenterRowDownloadPolicy.presentationOf(updatable, PluginDownloadState.Downloaded(update))
        assertEquals(Button.INSTALL, downloaded.button)
        assertTrue("The update button marks a downloaded update", downloaded.downloaded)
        assertEquals(Action.INSTALL_DOWNLOADED, PluginCenterRowDownloadPolicy.actionOf(updatable, PluginDownloadState.Downloaded(update)))
        // The package of the installable release (the same version as installed) is not the update. zh-CN: 可安装发布 (与已安装同版本) 的安装包不是更新.
        assertFalse(PluginCenterRowDownloadPolicy.presentationOf(updatable, PluginDownloadState.Downloaded(target)).downloaded)
        assertEquals(PluginCenterRowDownloadPolicy.IDLE, PluginCenterRowDownloadPolicy.presentationOf(upToDate, PluginDownloadState.Downloaded(update)))
    }

    @Test
    fun percentagesAreBoundedAndUnknownTotalsHaveNone() {
        assertEquals(0, PluginCenterRowDownloadPolicy.percent(-5L, 100L))
        assertEquals(100, PluginCenterRowDownloadPolicy.percent(150L, 100L))
        assertEquals(50, PluginCenterRowDownloadPolicy.percent(1L, 2L))
        assertNull(PluginCenterRowDownloadPolicy.percent(10L, 0L))
        assertNull(PluginCenterRowDownloadPolicy.percent(10L, -1L))
    }
}
