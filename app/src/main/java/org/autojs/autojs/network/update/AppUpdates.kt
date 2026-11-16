package org.autojs.autojs.network.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.autojs.plugin.downloadkit.DownloadStore
import java.io.File
import java.security.MessageDigest

/**
 * The process-level app update download (plugin-center P11, D20, D21, T20 - T23): the [AppUpdateDownloader] on its own root
 * `cacheDir/app_update/` (file `update.apk`, apart from the plugin packages and their 2 GiB), with the Android pieces of its
 * host: the installed version and certificates, the package reader of the plugin check, the process lifecycle as the
 * foreground (T22) and [PackageInstallRouter] as the installer. The progress dialog, the About page, the snackbar of the home
 * page and the update dialog follow [state]; closing the dialog leaves the download running in this process, without a
 * foreground service or a notification (D20).
 *
 * zh-CN: 进程级的应用更新下载 (plugin-center P11, D20, D21, T20 - T23): [AppUpdateDownloader] 使用独立的根目录 `cacheDir/app_update/` (文件 `update.apk`,
 * 与插件安装包及其 2 GiB 上限分开), 由这里提供其 Android 部分: 已安装的版本与证书, 插件检查所用的安装包读取, 以进程生命周期判定前台 (T22), 以
 * [PackageInstallRouter] 安装. 进度框, 关于页, 主页提示条与更新对话框都跟随 [state]; 关闭进度框后下载在本进程内继续, 不用前台服务, 不发通知 (D20).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object AppUpdates {

    private const val TAG = "AppUpdate"

    const val DIRECTORY_NAME = "app_update"
    const val FILE_NAME = "update.apk"

    @Volatile
    private var downloader: AppUpdateDownloader? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun directory(context: Context): File = File(context.applicationContext.cacheDir, DIRECTORY_NAME)

    @JvmStatic
    fun downloader(context: Context): AppUpdateDownloader = downloader ?: synchronized(this) {
        downloader ?: run {
            val app = context.applicationContext
            val store = DownloadStore(directory(app), fileName = FILE_NAME, log = ::log, logName = "App update store")
            val fetcher = DownloadFetcher(store, log = ::log, logName = AppUpdateDownloader.LOG_NAME)
            AppUpdateDownloader(store, fetcher, scope, AndroidHost(app), log = ::log)
        }.also { downloader = it }
    }

    @JvmStatic
    fun state(context: Context): StateFlow<AppUpdateState> = downloader(context).state

    /** Starts or joins the download of [target]. zh-CN: 开始或并入 [target] 的下载. */
    @JvmStatic
    fun start(context: Context, target: AppUpdateTarget): Boolean = downloader(context).start(target)

    @JvmStatic
    fun cancel(context: Context) = downloader(context).cancel()

    /**
     * The downloaded package of [versionName] (looked up in the store after a process start), or null.
     * zh-CN: [versionName] 的已下载安装包 (进程启动后从仓库查找), 没有时为 null.
     */
    @JvmStatic
    fun downloadedOf(context: Context, versionName: String): AppUpdateState.Downloaded? = downloader(context).downloadedOf(versionName)

    /** [AppUpdateDownloader.restore] on an IO thread. zh-CN: 在 IO 线程上执行 [AppUpdateDownloader.restore]. */
    @JvmStatic
    fun restoreInBackground(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { downloader(app).restore() }.onFailure { log("$TAG restore failed: $it") } }
    }

    /**
     * The retention rules of T20 in the background; [newestVersionName] / [newestVersionCode] come from an update check.
     * zh-CN: 在后台执行 T20 的保留规则; [newestVersionName] / [newestVersionCode] 来自更新检查.
     */
    @JvmStatic
    @JvmOverloads
    fun cleanupInBackground(context: Context, newestVersionName: String? = null, newestVersionCode: Long? = null) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                if (directory(app).exists()) downloader(app).cleanup(newestVersionName, newestVersionCode)
            }.onFailure { log("App update store cleanup failed: $it") }
        }
    }

    fun log(message: String) {
        Log.i(TAG, message)
    }

    private class AndroidHost(private val app: Context) : AppUpdateDownloader.Host {

        private val mainHandler = Handler(Looper.getMainLooper())

        override val packageName: String get() = app.packageName

        override fun installedVersionCode(): Long =
            runCatching { PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName, 0)) }.getOrDefault(Long.MAX_VALUE)

        override fun installedSignerSha256(): Set<String> = PluginPackageVerifier.readInstalled(app, app.packageName)?.signerSha256.orEmpty()

        override fun readArchive(file: File): AppUpdateArchive =
            PluginPackageVerifier.readArchive(app, file).let { AppUpdateArchive(it.packageName, it.versionCode, it.signerSha256.ifEmpty { archiveSignatures(file) }) }

        /**
         * Android 9 gives no `signingInfo` for an archive read with `GET_SIGNING_CERTIFICATES` (seen on an API 28 AVD with the host's
         * own package), while `GET_SIGNATURES` still names the signer; without this fallback every update would fail the signer
         * check there (T36).
         * zh-CN: Android 9 用 `GET_SIGNING_CERTIFICATES` 读安装包时没有 `signingInfo` (在 API 28 AVD 上用宿主自己的安装包验证), 而 `GET_SIGNATURES`
         * 仍能读出签名者; 没有这个回退时, 那里的每次更新都会在证书检查上失败 (T36).
         */
        @Suppress("DEPRECATION")
        private fun archiveSignatures(file: File): Set<String> = runCatching {
            app.packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)?.signatures.orEmpty()
                .mapTo(linkedSetOf()) { signature -> MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } }
        }.getOrDefault(emptySet())

        /**
         * An activity of the host is resumed, by the host's own tracker (set on resume, cleared on pause). Process importance is not
         * used: on Android 7.x a foreground service reports the same importance as a visible activity.
         * zh-CN: 宿主有活动处于 resumed 状态, 依据宿主自己的跟踪 (resume 时设置, pause 时清空). 不用进程重要性: Android 7.x 上前台服务与可见活动的重要性相同.
         */
        override suspend fun isForeground(): Boolean = withContext(Dispatchers.Main) {
            runCatching { AutoJs.instance.appUtils.currentActivity }.getOrNull()?.let { !it.isFinishing } == true
        }

        override fun install(file: File) {
            mainHandler.post { PackageInstallRouter.install(app, file) }
        }
    }
}
