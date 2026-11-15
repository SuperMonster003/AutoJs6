package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.text.format.Formatter
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManager
import org.autojs.autojs.core.plugin.center.download.PluginDownloadRequest
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import org.autojs.autojs.runtime.api.Mime
import org.autojs.autojs.ui.main.scripts.ApkInfoDialogManager
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.setProgressNumberFormatByBytes
import org.autojs.autojs.util.FileUtils
import org.autojs.autojs.util.FileUtils.toCacheFile
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.SnackExceptionHolder
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Installer:
 * - Local file: Uri installation
 * - URL: Install after downloading to cache
 *
 * zh-CN:
 *
 * 安装器:
 * - 本地文件: Uri 安装
 * - URL: 下载到缓存后安装
 */
object PluginInstaller {

    /**
     * Back-off before each automatic retry of a failed download (feedback-680 T2): two retries, 2 s then 5 s.
     * zh-CN: 下载失败后每次自动重试前的等待 (feedback-680 T2): 重试两次, 先 2 s 后 5 s.
     */
    internal val RETRY_DELAYS_MILLIS = PluginPackageFetcher.DEFAULT_RETRY_DELAYS_MILLIS

    private const val SYSTEM_DOWNLOAD_POLL_MILLIS = 500L

    /**
     * [displayName] names the copy the APK information dialog shows, e.g. the file name in the download URL; the package
     * store keeps every package as `package.apk`.
     * zh-CN: [displayName] 为 APK 信息对话框所显示副本的名称, 例如下载 URL 中的文件名; 安装包仓库中的安装包一律名为 `package.apk`.
     */
    suspend fun installFromFileUriWithPrompt(context: Context, uri: Uri, displayName: String? = null) = runCatching {
        val packageFile = uri.toCacheFile(context, preferName = displayName)
        ApkInfoDialogManager.showApkInfoDialog(context, packageFile) {
            onPositive { dialog, _ ->
                dialog.dismiss()
                if (FileUtils.isLikelyApk(packageFile)) {
                    PackageInstallRouter.install(context, packageFile)
                    return@onPositive
                }
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(context.getString(R.string.prompt_file_may_not_be_a_valid_plugin_package_with_uri, "$uri"))
                    .negativeText(R.string.dialog_button_abandon)
                    .negativeColorRes(R.color.dialog_button_default)
                    .onNegative { d, _ -> d.dismiss() }
                    .positiveText(R.string.dialog_button_continue)
                    .positiveColorRes(R.color.dialog_button_not_recommended)
                    .onPositive { d, _ ->
                        d.dismiss()
                        PackageInstallRouter.install(context, packageFile)
                    }
                    .autoDismiss(false)
                    .cancelable(false)
                    .show()
            }
        }
    }.onFailure { e ->
        // Leaving the page cancels the copy and leaves no window for a dialog.
        // zh-CN: 离开页面会取消复制, 此时也没有可显示对话框的窗口.
        if (e is CancellationException) throw e
        if ((context as? Activity)?.let { it.isFinishing || it.isDestroyed } == true) return@onFailure
        MaterialDialog.Builder(context)
            .title(R.string.text_failed_to_install)
            .content(e.message ?: e.toString())
            .positiveText(R.string.dialog_button_dismiss)
            .show()
    }

    fun installFromFileUri(context: Context, uri: Uri) {
        PackageInstallRouter.install(context, uri)
    }

    /**
     * Installs the package at [url]. An index release with [expectedSha256] (Plugin Center rows, the plugin info and update
     * dialogs) goes through the download manager (plugin-center P2.4): the modal dialog shows the progress of its state
     * flow, leaving the page or rotating the screen no longer stops the download, and the install coordinator installs the
     * package once it is ready (D5, D11). Other URLs ("Install from URL") keep the modal download and the "APK information"
     * confirmation (T10).
     *
     * zh-CN: 安装位于 [url] 的安装包. 带 [expectedSha256] 的索引发布 (插件中心列表行, 插件信息与更新对话框) 经下载管理器下载 (plugin-center P2.4):
     * 模态对话框显示其状态流中的进度, 离开页面或旋转屏幕不再中断下载, 安装包就绪后由安装协调器安装 (D5, D11). 其他 URL ("从 URL 安装")
     * 保留模态下载与 "APK 信息" 确认 (T10).
     */
    suspend fun installFromUrlWithPrompt(context: Context, url: String, expectedSha256: String? = null) {
        if (expectedSha256 != null) {
            PluginDownloads.requestFor(context, url, expectedSha256)?.let { request ->
                installThroughManager(context, request)
                return
            }
        }
        installFromUrl(context, url, expectedSha256, prompt = true)
    }

    /**
     * The download of an index package through [PluginDownloads] with the modal dialog of before (the transitional wiring of
     * plugin-center P2.4; P3 moves the progress into the list rows). The dialog follows the state flow until the download
     * rests or the installation starts; a failure offers the retry and the other ways of feedback-680 T2, a refused package
     * shows its problem. While the dialog shows, its page is an install host (D5); the request asks for the installation,
     * so a download that goes on after the page was recreated installs as soon as a Plugin Center page shows again.
     *
     * zh-CN: 经 [PluginDownloads] 下载索引安装包, 沿用之前的模态对话框 (plugin-center P2.4 的过渡接线; P3 会把进度移到列表行中). 对话框跟随状态流,
     * 直到下载停止或安装开始; 失败时提供 feedback-680 T2 的重试与其他方式, 未通过校验的安装包显示其问题. 对话框显示期间其所在页面是安装宿主 (D5);
     * 请求要求安装, 因此页面重建后继续进行的下载在插件中心页面再次显示时即安装.
     */
    private suspend fun installThroughManager(context: Context, request: PluginDownloadRequest) {
        val manager = PluginDownloads.manager(context)
        val host = PluginDownloads.hosts(context).hold(context)
        try {
            var failure: DownloadResult.Failure? = null
            while (true) {
                if (failure == null) {
                    manager.enqueue(request.copy(installWhenReady = true))
                    val settled = awaitWithProgressDialog(context, manager, request)
                    when (val reason = (settled as? PluginDownloadState.Failed)?.failure ?: return) {
                        is PluginDownloadFailure.Fetch -> failure = toFailure(context, reason.failure)
                        is PluginDownloadFailure.Package -> {
                            showPackageProblemDialog(context, PluginPackageVerifier.describe(context, reason.problem))
                            return
                        }
                    }
                }
                failure = when (showFailureDialogAndAwaitDecision(context, failure, request.url)) {
                    FailureDecision.RETRY -> null
                    FailureDecision.SYSTEM_DOWNLOAD_MANAGER -> when (val result = downloadWithSystemManager(context, request.url, request.sha256, request.expectation)) {
                        // The imported package is checked again and installed through the manager. zh-CN: 导入的安装包经管理器重新校验并安装.
                        is DownloadResult.Success -> null
                        is DownloadResult.Failure -> result
                        DownloadResult.Cancelled -> return
                    }
                    FailureDecision.ABANDON -> return
                }
            }
        } finally {
            host.close()
        }
    }

    /**
     * Shows the download dialog over the state of [request] in [manager] until it leaves queued / verifying / downloading,
     * and returns that state. "Cancel download" cancels it in the manager; leaving the page dismisses only the dialog.
     * zh-CN: 在 [manager] 中 [request] 的状态之上显示下载对话框, 直到状态离开 排队 / 校验中 / 下载中, 并返回该状态. "取消下载" 在管理器中取消下载;
     * 离开页面只关闭对话框.
     */
    private suspend fun awaitWithProgressDialog(context: Context, manager: PluginDownloadManager, request: PluginDownloadRequest): PluginDownloadState {
        val url = request.url
        val dialog = withContext(Dispatchers.Main) {
            MaterialDialog.Builder(context)
                .title(R.string.text_downloading)
                .content(url)
                .progress(false, 100, true)
                .neutralText(R.string.dialog_button_download_with_browser)
                .neutralColorRes(R.color.dialog_button_hint)
                .onNeutral { d, _ ->
                    MaterialDialog.Builder(context)
                        .title(R.string.text_prompt)
                        .content(R.string.text_download_interruption_warning)
                        .negativeText(R.string.dialog_button_back)
                        .negativeColorRes(R.color.dialog_button_hint)
                        .positiveText(R.string.dialog_button_continue)
                        .positiveColorRes(R.color.dialog_button_caution)
                        .onPositive { _, _ ->
                            d.getActionButton(DialogAction.POSITIVE).performClick()
                            IntentUtils.browse(context, url, SnackExceptionHolder(d.view))
                        }
                        .cancelable(false)
                        .build()
                        .show()
                }
                .positiveText(R.string.dialog_button_cancel_download)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { d, _ ->
                    manager.cancel(request.packageName)
                    d.getActionButton(DialogAction.POSITIVE).isEnabled = false
                }
                .cancelable(false)
                .autoDismiss(false)
                .show()
                .also {
                    it.contentView?.setTextIsSelectable(true)
                    it.applyProgressThemeColorTintLists()
                    it.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
                    it.setProgress(0)
                }
        }
        try {
            var verifying = false
            var noted = false
            var settled: PluginDownloadState = PluginDownloadState.Idle
            withContext(Dispatchers.Main) {
                manager.stateOf(request.packageName).takeWhile { state ->
                    when (state) {
                        is PluginDownloadState.Queued -> true
                        is PluginDownloadState.Verifying -> {
                            if (!verifying) {
                                verifying = true
                                dialog.setTitle(context.getString(R.string.text_verifying))
                            }
                            showBytes(dialog, state.checkedBytes, state.totalBytes)
                            true
                        }
                        is PluginDownloadState.Downloading -> {
                            if (verifying) {
                                verifying = false
                                dialog.setTitle(context.getString(R.string.text_downloading))
                            }
                            showBytes(dialog, state.downloadedBytes, state.totalBytes)
                            val retry = state.retry
                            if (retry != null) {
                                dialog.setContent(url + "\n\n" + retryText(context, retry.retry, retry.delayMillis, toFailure(context, retry.failure).message))
                                noted = true
                            } else if (noted) {
                                noted = false
                                dialog.setContent(url)
                            }
                            true
                        }
                        else -> {
                            settled = state
                            false
                        }
                    }
                }.collect {}
            }
            return settled
        } finally {
            withContext(NonCancellable + Dispatchers.Main) { runCatching { dialog.dismiss() } }
        }
    }

    private fun showBytes(dialog: MaterialDialog, bytes: Long, total: Long) {
        when {
            total > 0 -> {
                dialog.setProgressNumberFormatByBytes(bytes, total, true)
                dialog.setProgress(((bytes * 100f) / total).coerceIn(0f, 100f).roundToInt())
            }
            bytes > 0 -> dialog.setProgress((dialog.currentProgress + 1).coerceAtMost(99))
        }
    }

    /** The file name in [url] that the "APK information" dialog shows. zh-CN: "APK 信息" 对话框显示的 [url] 中的文件名. */
    internal fun displayNameOf(url: String?): String? = url?.let { runCatching { guessFileName(it) }.getOrNull() }

    suspend fun installFromUrl(context: Context, url: String, expectedSha256: String? = null) {
        installFromUrl(context, url, expectedSha256, prompt = false)
    }

    private suspend fun installFromUrl(context: Context, url: String, expectedSha256: String?, prompt: Boolean) {
        // Index releases carry the expected package; a URL the user typed has none.
        // zh-CN: 索引中的发布带有预期的安装包信息; 用户自己输入的 URL 没有.
        val expectation = PluginPackageExpectation.lookup(context, url)
        // With a known SHA-256 the package store reuses a verified package (D12); otherwise the server confirms it (D13).
        // zh-CN: 已知 SHA-256 时安装包仓库复用校验通过的安装包 (D12); 否则由服务器确认 (D13).
        val sha256 = expectedSha256 ?: expectation?.sha256
        var result = downloadWithProgress(context, url, sha256, expectation)
        while (true) {
            when (val current = result) {
                is DownloadResult.Success -> {
                    installDownloaded(context, current, expectation, prompt)
                    return
                }
                is DownloadResult.Cancelled -> {
                    // User cancelled, no need to prompt.
                    // zh-CN: 用户取消, 无需提示.
                    return
                }
                is DownloadResult.Failure -> {
                    // Wait for user action in the failure dialog (retry / other download methods / quit).
                    // zh-CN: 等待用户在失败对话框中的操作 (重试 / 其他下载方式 / 放弃).
                    result = when (showFailureDialogAndAwaitDecision(context, current, url)) {
                        FailureDecision.RETRY -> downloadWithProgress(context, url, sha256, expectation)
                        FailureDecision.SYSTEM_DOWNLOAD_MANAGER -> downloadWithSystemManager(context, url, sha256, expectation)
                        FailureDecision.ABANDON -> return
                    }
                }
            }
        }
    }

    /**
     * Checks a finished download (feedback-680 T3) and hands it to the installer only when nothing is wrong. A package
     * that fails the check leaves the package store; one that passes stays there until the retention rules remove it (D3).
     * zh-CN: 检查已完成的下载 (feedback-680 T3), 没有问题时才交给安装器. 未通过检查的安装包移出安装包仓库; 通过的保留在仓库中, 直到保留规则将其删除 (D3).
     */
    internal suspend fun installDownloaded(context: Context, download: DownloadResult.Success, expectation: PluginPackageExpectation?, prompt: Boolean) {
        val file = download.file
        val problem = file?.let { PluginPackageVerifier.verify(context, it, expectation) }
        if (problem != null) {
            PluginPackageStores.log("Plugin package check failed: key=${download.key?.take(12)}, problem=${problem.javaClass.simpleName}.")
            withContext(Dispatchers.IO) { download.key?.let { PluginPackageStores.store(context).remove(it) } ?: file.delete() }
            showPackageProblemDialog(context, PluginPackageVerifier.describe(context, problem))
            return
        }
        if (file != null && download.key != null && expectation?.packageName == null) {
            withContext(Dispatchers.IO) {
                runCatching { PluginPackageVerifier.readArchive(context, file) }.getOrNull()?.let { facts ->
                    PluginPackageStores.annotate(context, download.key, facts.packageName, facts.versionCode)
                }
            }
        }
        if (prompt) installFromFileUriWithPrompt(context, download.uri, download.displayName) else installFromFileUri(context, download.uri)
    }

    // Probe URL size (HEAD).
    // zh-CN: 探测 URL 大小 (HEAD).
    suspend fun probeContentLength(url: String): Long? = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
        }
        runCatching {
            conn.connect()
            val code = conn.responseCode
            if (code in 200..299) {
                val len = conn.getHeaderFieldLong("Content-Length", -1L)
                if (len > 0) len else null
            } else null
        }.onFailure { conn.disconnect() }
            .also { conn.disconnect() }
            .getOrNull()
    }

    private suspend fun downloadWithProgress(
        context: Context,
        url: String,
        expectedSha256: String?,
        expectation: PluginPackageExpectation?,
    ): DownloadResult {
        val cancelFlag = AtomicBoolean(false)
        val dialog = MaterialDialog.Builder(context)
            .title(R.string.text_downloading)
            .content(url)
            .progress(false, 100, true)
            .neutralText(R.string.dialog_button_download_with_browser)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(R.string.text_download_interruption_warning)
                    .negativeText(R.string.dialog_button_back)
                    .negativeColorRes(R.color.dialog_button_hint)
                    .positiveText(R.string.dialog_button_continue)
                    .positiveColorRes(R.color.dialog_button_caution)
                    .onPositive { _, _ ->
                        d.getActionButton(DialogAction.POSITIVE).performClick()
                        IntentUtils.browse(context, url, SnackExceptionHolder(d.view))
                    }
                    .cancelable(false)
                    .build()
                    .show()
            }
            .positiveText(R.string.dialog_button_cancel_download)
            .positiveColorRes(R.color.dialog_button_caution)
            .onPositive { d, _ ->
                cancelFlag.set(true)
                d.getActionButton(DialogAction.POSITIVE).isEnabled = false
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()

        dialog.contentView?.setTextIsSelectable(true)
        dialog.applyProgressThemeColorTintLists()
        dialog.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
        dialog.setProgress(0)

        // The title says "verifying" while a cached package is checked (D12) and goes back to "downloading" with the first
        // download progress; a retry note stays until then.
        // zh-CN: 检查缓存的安装包时标题显示 "校验中" (D12), 收到第一次下载进度时恢复为 "下载中"; 重试说明也保留到那时.
        var verifying = false
        var noted = false
        try {
            return downloadToCache(
                context, url, expectedSha256, cancelFlag, expectation,
                onRetry = { retry, delayMillis, reason ->
                    withContext(Dispatchers.Main) {
                        dialog.setContent("$url\n\n${retryText(context, retry, delayMillis, reason)}")
                        noted = true
                    }
                },
                onVerifying = { checked, total ->
                    withContext(Dispatchers.Main) {
                        if (!verifying) {
                            verifying = true
                            dialog.setTitle(context.getString(R.string.text_verifying))
                        }
                        if (total > 0) {
                            dialog.setProgressNumberFormatByBytes(checked, total, true)
                            dialog.setProgress(((checked * 100f) / total).coerceIn(0f, 100f).roundToInt())
                        }
                    }
                },
            ) { downloaded, total ->
                withContext(Dispatchers.Main) {
                    if (verifying) {
                        verifying = false
                        dialog.setTitle(context.getString(R.string.text_downloading))
                    }
                    when {
                        total > 0 -> {
                            val pct = ((downloaded * 100f) / total).coerceIn(0f, 100f)
                            dialog.setProgressNumberFormatByBytes(downloaded, total, true)
                            dialog.setProgress(pct.roundToInt())
                        }
                        downloaded == 0L -> dialog.setProgressNumberFormatByBytes(0, total, true)
                        else -> dialog.setProgress((dialog.currentProgress + 1).coerceAtMost(99))
                    }
                    if (noted) {
                        noted = false
                        dialog.setContent(url)
                    }
                }
            }
        } finally {
            dialog.dismiss()
        }
    }

    /** "Download failed, retrying in 2 s (1/2)" plus the reason. zh-CN: "下载失败, 2 秒后重试 (1/2)" 及原因. */
    internal fun retryText(context: Context, retry: Int, delayMillis: Long, reason: String): String =
        context.getString(R.string.text_download_retrying, (delayMillis / 1000L).toInt(), retry, RETRY_DELAYS_MILLIS.size) + "\n" + reason

    /**
     * Fetches [url] into the plugin package store (plugin-center P1): a package whose SHA-256 is [expectedSha256] is reused
     * after its hash is checked again, otherwise downloaded and resumed from what an earlier attempt left (T3). A network
     * failure, HTTP 408 / 429 or 5xx is retried automatically with the back-off of [RETRY_DELAYS_MILLIS], each retry
     * continuing the download; [onRetry] runs before each wait. [onVerifying] reports the check of a cached package;
     * [onProgress] runs on the IO dispatcher: once right after the connection is established (the bytes already on disk,
     * total may be -1 when unknown), then at most every 80 ms for a known size and every 300 ms for an unknown size.
     * Setting [cancelFlag] aborts with [DownloadResult.Cancelled]; a download that other callers share goes on for them.
     *
     * zh-CN: 把 [url] 获取到插件安装包仓库 (plugin-center P1): SHA-256 为 [expectedSha256] 的安装包重新核对哈希后复用, 否则下载, 并从之前尝试留下的部分续传
     * (T3). 网络故障, HTTP 408 / 429 或 5xx 按 [RETRY_DELAYS_MILLIS] 的退避自动重试, 每次重试都续传; 每次等待前回调 [onRetry]. [onVerifying] 报告缓存安装包的
     * 检查进度; [onProgress] 在 IO 调度器上回调: 连接建立后立即回调一次 (磁盘上已有的字节数, 未知大小时 total 为 -1), 之后已知大小最多每 80 ms,
     * 未知大小最多每 300 ms 回调一次. 置位 [cancelFlag] 以 [DownloadResult.Cancelled] 中止; 与其他调用方共享的下载会为它们继续进行.
     */
    internal suspend fun downloadToCache(
        context: Context,
        url: String,
        expectedSha256: String?,
        cancelFlag: AtomicBoolean,
        expectation: PluginPackageExpectation? = null,
        onRetry: suspend (retry: Int, delayMillis: Long, reason: String) -> Unit = { _, _, _ -> },
        onVerifying: suspend (checked: Long, total: Long) -> Unit = { _, _ -> },
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): DownloadResult {
        val fetcher = PluginPackageStores.fetcher(context)
        val request = PluginPackageFetcher.Request(
            url = url,
            expectedSha256 = expectedSha256,
            expectedSizeBytes = expectation?.sizeBytes,
            packageName = expectation?.packageName,
            versionCode = expectation?.versionCode,
        )
        val retryCallback = onRetry
        val verifyingCallback = onVerifying
        val progressCallback = onProgress
        val listener = object : PluginPackageFetcher.Listener {
            override suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) = verifyingCallback(checkedBytes, totalBytes)
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) = progressCallback(downloadedBytes, totalBytes)
            override suspend fun onRetry(retry: Int, delayMillis: Long, failure: PluginPackageFetcher.Failure) =
                retryCallback(retry, delayMillis, toFailure(context, failure).message)
        }
        return toDownloadResult(context, url, fetcher.fetch(request, cancelFlag, listener))
    }

    private fun toDownloadResult(context: Context, url: String, outcome: PluginPackageFetcher.Outcome): DownloadResult = when (outcome) {
        is PluginPackageFetcher.Outcome.Ready -> {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outcome.file)
            val displayName = runCatching { guessFileName(url) }.getOrNull()
            DownloadResult.Success(uri, outcome.sizeBytes, outcome.sha256, outcome.file, outcome.key, outcome.reused, displayName)
        }
        is PluginPackageFetcher.Outcome.Failed -> toFailure(context, outcome.failure)
        PluginPackageFetcher.Outcome.Cancelled -> DownloadResult.Cancelled
    }

    /**
     * The failure dialog text of feedback-680 T2 / T3 for a failure of the package fetcher.
     * zh-CN: 安装包下载器的失败对应 feedback-680 T2 / T3 的失败对话框文本.
     */
    internal fun toFailure(context: Context, failure: PluginPackageFetcher.Failure): DownloadResult.Failure {
        val (titleRes, message) = when (failure.kind) {
            PluginPackageFetcher.FailureKind.HTTP_STATUS,
            PluginPackageFetcher.FailureKind.NETWORK,
            PluginPackageFetcher.FailureKind.OTHER -> R.string.text_failed_to_retrieve to failure.message
            PluginPackageFetcher.FailureKind.SECURITY -> R.string.text_failed_to_install to failure.message
            PluginPackageFetcher.FailureKind.SIZE_MISMATCH -> R.string.text_integrity_verification_failed to PluginPackageVerifier.describe(
                context, PluginPackageProblem.SizeMismatch(failure.expectedSize ?: -1L, failure.actualSize ?: -1L),
            )
            PluginPackageFetcher.FailureKind.CHECKSUM_MISMATCH -> R.string.text_integrity_verification_failed to context.getString(
                R.string.text_sha256_mismatch_multiline_expected_actual, failure.expectedSha256, failure.actualSha256,
            )
        }
        return DownloadResult.Failure(
            titleRes, message,
            DownloadFailureDetails(failure.url, failure.host, failure.httpStatus, failure.downloadedBytes, failure.totalBytes, failure.retries),
            failure.retryable,
        )
    }

    /**
     * Downloads [url] through the system download manager, which survives flaky connections better than a single
     * HTTP request, then continues like a normal download: the file is imported into the plugin package store (T4) and
     * checked against the size of [expectation] and [expectedSha256]. A progress dialog polls the download until it ends.
     *
     * zh-CN: 用系统下载管理器下载 [url] (对不稳定的连接更耐受), 之后按普通下载继续: 导入插件安装包仓库 (T4), 校验 [expectation] 的大小与
     * [expectedSha256]. 进度对话框轮询下载状态直到结束.
     */
    internal suspend fun downloadWithSystemManager(
        context: Context,
        url: String,
        expectedSha256: String?,
        expectation: PluginPackageExpectation?,
    ): DownloadResult {
        val facts = AttemptFacts(url, hostOf(url))
        val manager = context.getSystemService(DownloadManager::class.java)
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (manager == null || directory == null) {
            return facts.failure(
                R.string.text_failed_to_retrieve,
                context.getString(R.string.text_system_download_manager_unavailable, if (manager == null) "DownloadManager" else "external files"),
                retryable = false,
            )
        }
        val name = guessFileName(url)
        val target = File(directory, name)
        withContext(Dispatchers.IO) { target.delete() }
        val id = runCatching {
            val request = DownloadManager.Request(url.toUri())
                .setTitle(name)
                .setDescription(facts.host ?: url)
                .setMimeType(Mime.APPLICATION_VND_ANDROID_PACKAGE_ARCHIVE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
            manager.enqueue(request)
        }.getOrElse { e ->
            // A disabled download manager throws IllegalArgumentException here, so does a URL that is not HTTP(S).
            // zh-CN: 系统下载管理器被停用或 URL 不是 HTTP(S) 时这里抛出 IllegalArgumentException.
            return facts.failure(R.string.text_failed_to_retrieve, context.getString(R.string.text_system_download_manager_unavailable, describe(e)), retryable = false)
        }
        PluginCenterProcessLogger.i("Plugin download handed to the system download manager: id=$id, host=${facts.host}.")

        val cancelFlag = AtomicBoolean(false)
        val dialog = withContext(Dispatchers.Main) {
            MaterialDialog.Builder(context)
                .title(R.string.text_downloading)
                .content(context.getString(R.string.text_system_download_manager_downloading) + "\n\n" + url)
                .progress(false, 100, true)
                .positiveText(R.string.dialog_button_cancel_download)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { d, _ ->
                    cancelFlag.set(true)
                    d.getActionButton(DialogAction.POSITIVE).isEnabled = false
                }
                .cancelable(false)
                .autoDismiss(false)
                .show()
                .also {
                    it.contentView?.setTextIsSelectable(true)
                    it.applyProgressThemeColorTintLists()
                    it.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
                }
        }
        var finished = false
        try {
            while (true) {
                if (cancelFlag.get()) return DownloadResult.Cancelled
                val state = withContext(Dispatchers.IO) { querySystemDownload(manager, id) } ?: return DownloadResult.Cancelled
                facts.downloaded = state.downloaded
                facts.total = state.total
                when (state.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> break
                    DownloadManager.STATUS_FAILED -> {
                        // Reasons in the HTTP range are status codes, the rest are DownloadManager.ERROR_* values.
                        // zh-CN: 位于 HTTP 范围的原因是状态码, 其余为 DownloadManager.ERROR_* 常量.
                        val reason = if (state.reason in 100..599) {
                            facts.httpStatus = state.reason
                            "HTTP ${state.reason}"
                        } else "DownloadManager error ${state.reason}"
                        return facts.failure(R.string.text_failed_to_retrieve, context.getString(R.string.text_system_download_manager_failed, reason), retryable = false)
                    }
                }
                withContext(Dispatchers.Main) {
                    if (state.total > 0) {
                        dialog.setProgressNumberFormatByBytes(state.downloaded, state.total, true)
                        dialog.setProgress(((state.downloaded * 100f) / state.total).coerceIn(0f, 100f).roundToInt())
                    }
                }
                delay(SYSTEM_DOWNLOAD_POLL_MILLIS)
            }
            val request = PluginPackageFetcher.Request(
                url = url,
                expectedSha256 = expectedSha256,
                expectedSizeBytes = expectation?.sizeBytes,
                packageName = expectation?.packageName,
                versionCode = expectation?.versionCode,
            )
            val outcome = withContext(Dispatchers.IO) { PluginPackageStores.fetcher(context).importFile(request, target, facts.host) }
            finished = outcome is PluginPackageFetcher.Outcome.Ready
            return toDownloadResult(context, url, outcome)
        } finally {
            // The copy in the plugin cache is what gets installed; the system download entry and its file go away.
            // zh-CN: 安装用的是插件缓存中的副本; 系统下载记录及其文件随即移除.
            if (!finished) PluginCenterProcessLogger.i("Plugin download through the system download manager ended without a package: id=$id.")
            runCatching { manager.remove(id) }
            withContext(NonCancellable + Dispatchers.Main) { runCatching { dialog.dismiss() } }
        }
    }

    private class SystemDownloadState(val status: Int, val reason: Int, val downloaded: Long, val total: Long)

    private fun querySystemDownload(manager: DownloadManager, id: Long): SystemDownloadState? =
        manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            SystemDownloadState(
                status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
            )
        }

    private fun guessFileName(url: String): String {
        val last = url.substringAfterLast('/').substringBefore('?')
        require(last.isNotBlank()) { "Invalid url: $url" }
        return if (last.endsWith(".apk", ignoreCase = true)) last else "$last.apk"
    }

    private fun hostOf(url: String): String? = runCatching { url.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun describe(e: Throwable): String = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    /**
     * The failure text with the details of feedback-680 T2: domain, HTTP status, bytes downloaded and automatic retries.
     * [multiline] puts each fact on its own line for a dialog; otherwise they join into one line for a summary.
     *
     * zh-CN: 带有 feedback-680 T2 细节的失败说明: 域名, HTTP 状态码, 已下载字节与自动重试次数. [multiline] 为对话框逐行排列, 否则连成一行用于汇总.
     */
    fun describeFailure(context: Context, failure: DownloadResult.Failure, multiline: Boolean): String {
        val details = failure.details ?: return failure.message
        val facts = buildList {
            details.host?.let { add(context.getString(R.string.text_download_failure_host, it)) }
            // A cut transfer still has the status of its response; an HTTP error already names it in the message.
            // zh-CN: 传输中断时仍有响应的状态码; HTTP 错误的说明里已经写明, 不再重复.
            details.httpStatus?.takeUnless { failure.message.contains("HTTP $it") }?.let {
                add(context.getString(R.string.text_download_failure_http_status, it))
            }
            if (details.downloadedBytes > 0 || details.totalBytes > 0) {
                val total = details.totalBytes.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) } ?: context.getString(R.string.text_unknown)
                add(context.getString(R.string.text_download_failure_downloaded, Formatter.formatFileSize(context, details.downloadedBytes), total))
            }
            if (details.retries > 0) add(context.getString(R.string.text_download_failure_retries, details.retries))
        }
        return if (multiline) (listOf(failure.message, "") + facts).joinToString("\n").trimEnd()
        else (listOf(failure.message) + facts).joinToString(", ")
    }

    private enum class FailureDecision { RETRY, SYSTEM_DOWNLOAD_MANAGER, ABANDON }

    private suspend fun showFailureDialogAndAwaitDecision(
        context: Context,
        result: DownloadResult.Failure,
        url: String,
    ): FailureDecision = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var resumed = false

            fun tryResume(value: FailureDecision) {
                if (resumed) return
                resumed = true
                if (cont.isActive) {
                    cont.resume(value) { _, _, _ -> }
                }
            }

            val message = describeFailure(context, result, multiline = true)
            MaterialDialog.Builder(context)
                .title(result.titleRes)
                .content(message)
                .items(alternativeDownloadLabels(context))
                .itemsCallback { d, _, which, _ ->
                    when (AlternativeDownload.entries.getOrNull(which)) {
                        AlternativeDownload.COPY_LINK -> copyDownloadLink(context, url, d)
                        AlternativeDownload.BROWSER -> {
                            d.dismiss()
                            IntentUtils.browse(context, url)
                            tryResume(FailureDecision.ABANDON)
                        }
                        AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> {
                            d.dismiss()
                            tryResume(FailureDecision.SYSTEM_DOWNLOAD_MANAGER)
                        }
                        null -> Unit
                    }
                }
                .neutralText(R.string.text_copy_all)
                .neutralColorRes(R.color.dialog_button_hint)
                .onNeutral { d, _ ->
                    ClipboardUtils.setClip(context, "$message\n\n$url")
                    ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
                }
                .negativeText(R.string.dialog_button_abandon)
                .negativeColorRes(R.color.dialog_button_default)
                .onNegative { d, _ ->
                    d.dismiss()
                    tryResume(FailureDecision.ABANDON)
                }
                .positiveText(R.string.dialog_button_retry)
                .positiveColorRes(R.color.dialog_button_attraction)
                .onPositive { d, _ ->
                    d.dismiss()
                    tryResume(FailureDecision.RETRY)
                }
                .cancelable(false)
                .autoDismiss(false)
                .show()
        }
    }

    /**
     * The other ways to get a package when the built-in download failed (feedback-680 T2), in list order.
     * zh-CN: 内置下载失败后获取安装包的其他方式 (feedback-680 T2), 按列表顺序.
     */
    internal enum class AlternativeDownload { COPY_LINK, BROWSER, SYSTEM_DOWNLOAD_MANAGER }

    internal fun alternativeDownloadLabels(context: Context): List<String> = AlternativeDownload.entries.map {
        when (it) {
            AlternativeDownload.COPY_LINK -> context.getString(R.string.text_copy_download_link)
            AlternativeDownload.BROWSER -> context.getString(R.string.text_download_with_browser)
            AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> context.getString(R.string.text_download_with_system_download_manager)
        }
    }

    internal fun copyDownloadLink(context: Context, url: String, dialog: MaterialDialog? = null) {
        ClipboardUtils.setClip(context, url)
        dialog?.let { ViewUtils.showSnack(it.view, R.string.text_already_copied_to_clip, false) }
            ?: ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
    }

    internal suspend fun showPackageProblemDialog(context: Context, reason: String) = withContext(Dispatchers.Main) {
        val message = reason + "\n\n" + context.getString(R.string.text_plugin_package_check_install_not_started)
        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_package_check_failed)
            .content(message)
            .neutralText(R.string.text_copy_all)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                ClipboardUtils.setClip(context, message)
                ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
            }
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .onPositive { d, _ -> d.dismiss() }
            .autoDismiss(false)
            .show()
    }

    /** What one download attempt observed, for the failure details. zh-CN: 一次下载尝试观察到的情况, 用于失败详情. */
    private class AttemptFacts(val url: String, var host: String?) {
        var httpStatus: Int? = null
        var downloaded = 0L
        var total = -1L

        fun failure(titleRes: Int, message: String, retryable: Boolean) = DownloadResult.Failure(
            titleRes, message,
            DownloadFailureDetails(url, host, httpStatus, downloaded, total),
            retryable,
        )
    }

    /**
     * Facts of a failed download for the failure dialog (feedback-680 T2). [host] is the final host after redirects.
     * zh-CN: 下载失败的细节, 用于失败对话框 (feedback-680 T2). [host] 为重定向后的最终域名.
     */
    data class DownloadFailureDetails(
        val url: String,
        val host: String?,
        val httpStatus: Int? = null,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val retries: Int = 0,
    )

    sealed interface DownloadResult {
        /**
         * [key] is the package store key of [file]; [reused] is true when the package came from the store without a download;
         * [displayName] is the file name in the download URL, which the APK information dialog shows as before.
         * zh-CN: [key] 为 [file] 在安装包仓库中的键; 安装包直接取自仓库而未下载时 [reused] 为真; [displayName] 为下载 URL 中的文件名, APK 信息对话框照旧显示它.
         */
        data class Success(
            val uri: Uri,
            val length: Long,
            val sha256: String,
            val file: File? = null,
            val key: String? = null,
            val reused: Boolean = false,
            val displayName: String? = null,
        ) : DownloadResult
        data class Failure(
            val titleRes: Int,
            val message: String,
            val details: DownloadFailureDetails? = null,
            val retryable: Boolean = false,
        ) : DownloadResult
        data object Cancelled : DownloadResult
    }

}
