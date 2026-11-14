package org.autojs.autojs.core.plugin.center.wizard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginInstaller
import org.autojs.autojs.core.plugin.center.PluginLauncherIconController
import org.autojs.autojs.core.plugin.center.PluginLauncherIconPolicy
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.installer.InstallerPluginHost
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.ui.wizard.WizardUi.showAndAwait
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.setProgressNumberFormatByBytes
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Batch installer of the plugin install wizard. Downloads and installations overlap: while one
 * plugin installs, the next one downloads, all in one progress dialog. With the installer plugin
 * the `auto` interaction installs silently whenever a privileged authorizer is usable; with the
 * system installer the "install unknown apps" access is checked once before any download. A fully
 * successful run ends with a snackbar; a summary dialog appears only for failures or cancellations.
 *
 * zh-CN: 插件安装向导的批量安装器. 下载与安装交叠进行: 一个插件安装时下载下一个, 全程使用同一个进度对话框.
 * 使用安装器插件时以 `auto` 交互方式安装, 有可用的特权授权方式时静默安装; 使用系统安装器时,
 * 在下载前检查一次 "安装未知应用" 权限. 全部成功时以 Snackbar 告知, 仅在有失败或取消时显示汇总对话框.
 */
object PluginInstallWizardInstaller {

    private const val CACHE_RESERVE_BYTES = 128L * 1024L * 1024L

    /** How long the system installer may take to cover the wizard before its return is no longer watched. */
    private const val SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS = 10_000L

    /** Time for the package broadcast to arrive after the user came back from the system installer. */
    private const val SYSTEM_INSTALLER_RETURN_GRACE_MILLIS = 3_000L

    private enum class State { INSTALLED, FAILED, CANCELLED }

    /** [downloadUrl] is set when the download itself failed, so the summary can offer other download methods. */
    private class Outcome(
        val item: PluginInstallWizardItem,
        val state: State,
        val detail: String? = null,
        val launcherWarning: String? = null,
        val downloadUrl: String? = null,
    )

    private class Downloaded(val index: Int, val item: PluginInstallWizardItem, val uri: Uri, val key: String?)

    /** Starts the installation of the selectable [items]; [onFinished] runs once everything has ended. */
    fun start(context: Context, scope: CoroutineScope, items: List<PluginInstallWizardItem>, showLauncherIcons: Boolean = true, onFinished: () -> Unit = {}) {
        // Snapshot at the click, including packages installed since the selection list was built.
        val installedAtStart = items.filter { PackageChangeObserver.isPackageInstalled(context, it.packageName) }
            .mapTo(HashSet()) { it.packageName }
        scope.launch(Dispatchers.Main) {
            try {
                run(context, items.filter { it.isSelectable }, showLauncherIcons, installedAtStart)
            } finally {
                onFinished()
            }
        }
    }

    private suspend fun run(context: Context, targets: List<PluginInstallWizardItem>, showLauncherIcons: Boolean, installedAtStart: Set<String>) {
        if (targets.isEmpty()) {
            ViewUtils.showToast(context, R.string.text_plugin_install_wizard_no_selection)
            return
        }
        if (!confirmCompatibility(context, targets)) return
        if (!ensureCacheSpace(context, targets)) return

        val viaSystemInstaller = !InstallerPluginHost.isAvailable(context)
        if (viaSystemInstaller) ensureUnknownAppsAllowed(context)

        PluginCenterProcessLogger.i("Plugin install wizard starts: ${targets.size} plugin(s), systemInstaller=$viaSystemInstaller.")
        val outcomes = downloadAndInstall(context, targets, viaSystemInstaller, showLauncherIcons, installedAtStart)
        PluginCenterProcessLogger.i(
            "Plugin install wizard finished: " +
                    "installed=${outcomes.count { it.state == State.INSTALLED }}, " +
                    "failed=${outcomes.count { it.state == State.FAILED }}, " +
                    "cancelled=${targets.size - outcomes.count { it.state != State.CANCELLED }}.",
        )
        showResult(context, targets, outcomes)
    }

    private suspend fun confirmCompatibility(context: Context, targets: List<PluginInstallWizardItem>): Boolean {
        val flagged = targets.filter { it.isPossiblyIncompatible }
        if (flagged.isEmpty()) return true
        val action = MaterialDialog.Builder(context)
            .title(R.string.text_prompt)
            .content(
                context.getString(
                    R.string.text_plugin_install_wizard_incompatible_confirm,
                    flagged.joinToString("\n") { "- ${it.title}" },
                ),
            )
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_continue)
            .positiveColorRes(R.color.dialog_button_not_recommended)
            .cancelable(false)
            .showAndAwait()
        return action == DialogAction.POSITIVE
    }

    private suspend fun ensureCacheSpace(context: Context, targets: List<PluginInstallWizardItem>): Boolean {
        // Packages already in the package store need no space for a download (plugin-center P1.3).
        // zh-CN: 安装包仓库中已有的安装包不需要下载空间 (plugin-center P1.3).
        val store = PluginPackageStores.store(context)
        val toDownload = withContext(Dispatchers.IO) {
            targets.filterNot { item ->
                val url = item.apkUrl ?: return@filterNot false
                store.hasFinishedPackage(PluginPackageKey.of(url, item.apkSha256), item.apkSizeBytes)
            }
        }
        val knownSizes = toDownload.mapNotNull { it.apkSizeBytes?.takeIf { size -> size > 0 } }
        if (knownSizes.isEmpty()) return true
        // Downloads overlap installations and the package installer copies each APK once more.
        // zh-CN: 下载与安装交叠进行, 且安装器在提交前会再复制一份 APK.
        val required = knownSizes.sum() + knownSizes.max() + CACHE_RESERVE_BYTES
        val usable = context.cacheDir.usableSpace
        if (usable >= required) return true
        MaterialDialog.Builder(context)
            .title(R.string.text_prompt)
            .content(
                context.getString(
                    R.string.text_plugin_install_wizard_insufficient_space,
                    Formatter.formatFileSize(context, required),
                    Formatter.formatFileSize(context, usable),
                ),
            )
            .positiveText(R.string.dialog_button_dismiss)
            .showAndAwait()
        return false
    }

    /**
     * Asks once for the "install unknown apps" access before downloading, so the system installer
     * does not interrupt the first installation to send the user to the settings.
     */
    private suspend fun ensureUnknownAppsAllowed(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (context.packageManager.canRequestPackageInstalls()) return
        val activity = context.findActivity() as? ComponentActivity ?: return
        ViewUtils.showToast(context, R.string.text_plugin_install_wizard_allow_unknown_apps, true)
        WizardUi.launchAndAwaitReturn(activity) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                .startSafely(activity)
        }
    }

    private suspend fun downloadAndInstall(
        context: Context,
        targets: List<PluginInstallWizardItem>,
        viaSystemInstaller: Boolean,
        showLauncherIcons: Boolean,
        installedAtStart: Set<String>,
    ): List<Outcome> = coroutineScope {
        val cancelFlag = AtomicBoolean(false)
        var currentInstall: Job? = null
        val progress = Progress(context, targets.size, viaSystemInstaller) {
            cancelFlag.set(true)
            currentInstall?.cancel()
        }
        // Both coroutines below run on the main thread, so the list needs no locking.
        // zh-CN: 下方两个协程均运行在主线程, 因此列表无需加锁.
        val outcomes = ArrayList<Outcome>(targets.size)
        val downloads = Channel<Downloaded>(Channel.UNLIMITED)
        try {
            val downloader = launch(Dispatchers.Main) {
                try {
                    for ((index, item) in targets.withIndex()) {
                        if (cancelFlag.get()) break
                        progress.onDownloadStarted(index, item)
                        val url = item.apkUrl
                        if (url.isNullOrBlank()) {
                            outcomes += Outcome(item, State.FAILED, context.getString(R.string.text_unavailable))
                            continue
                        }
                        val expectation = item.expectation()
                        val result = PluginInstaller.downloadToCache(
                            context, url, item.apkSha256, cancelFlag, expectation,
                            onRetry = { retry, delayMillis, reason ->
                                withContext(Dispatchers.Main) { progress.onDownloadRetry(PluginInstaller.retryText(context, retry, delayMillis, reason)) }
                            },
                            onVerifying = { checked, size ->
                                withContext(Dispatchers.Main) { progress.onVerifying(index, item, checked, size) }
                            },
                        ) { bytes, size ->
                            withContext(Dispatchers.Main) { progress.onDownloadProgress(index, item, bytes, size) }
                        }
                        when (result) {
                            is PluginInstaller.DownloadResult.Success -> {
                                // Checked before any installer sees it (feedback-680 T3).
                                // zh-CN: 交给任何安装器之前先检查 (feedback-680 T3).
                                val problem = result.file?.let { PluginPackageVerifier.verify(context, it, expectation) }
                                if (problem == null) {
                                    downloads.send(Downloaded(index, item, result.uri, result.key))
                                } else {
                                    // A package that fails the check leaves the package store. zh-CN: 未通过检查的安装包移出安装包仓库.
                                    withContext(Dispatchers.IO) { result.key?.let { PluginPackageStores.store(context).remove(it) } ?: result.file.delete() }
                                    PluginCenterProcessLogger.i("Plugin install wizard package check failed: ${item.packageName}: ${problem.javaClass.simpleName}")
                                    outcomes += Outcome(item, State.FAILED, PluginPackageVerifier.describe(context, problem))
                                }
                            }
                            is PluginInstaller.DownloadResult.Cancelled -> break
                            is PluginInstaller.DownloadResult.Failure -> {
                                PluginCenterProcessLogger.i("Plugin install wizard download failed: ${item.packageName}: ${result.message}")
                                outcomes += Outcome(item, State.FAILED, PluginInstaller.describeFailure(context, result, multiline = false), downloadUrl = url)
                            }
                        }
                    }
                } finally {
                    downloads.close()
                    progress.onDownloadsFinished()
                }
            }

            for (entry in downloads) {
                // Packages not installed stay in the package store for the next attempt (plugin-center P1.3).
                // zh-CN: 未安装的安装包保留在安装包仓库中, 供下次使用 (plugin-center P1.3).
                if (cancelFlag.get()) continue
                // 3-Setup Installer can become available during this batch.
                val currentViaSystemInstaller = !InstallerPluginHost.isAvailable(context)
                if (currentViaSystemInstaller) ensureUnknownAppsAllowed(context)
                progress.onInstallStarted(entry.index, entry.item, currentViaSystemInstaller)
                PluginCenterProcessLogger.i("Plugin install wizard installs ${entry.item.packageName} (${entry.index + 1}/${targets.size}).")
                val installedBeforeAttempt = PackageChangeObserver.isPackageInstalled(context, entry.item.packageName)
                val store = PluginPackageStores.store(context)
                entry.key?.let { store.markInUse(it) }
                var outcome = try {
                    if (installedBeforeAttempt) Outcome(entry.item, State.INSTALLED)
                    else install(context, entry, currentViaSystemInstaller) { job -> currentInstall = job }
                } finally {
                    currentInstall = null
                    entry.key?.let { store.releaseInUse(it) }
                }
                // The store keeps a package until it is installed; a failure is noted for the "downloaded" state (D1, D3).
                // zh-CN: 安装包在装上之前保留在仓库中; 失败原因记下供 "已下载" 状态使用 (D1, D3).
                entry.key?.let { key ->
                    withContext(Dispatchers.IO) {
                        when {
                            installedBeforeAttempt -> Unit
                            outcome.state == State.INSTALLED -> store.remove(key)
                            else -> store.recordInstallFailure(key, outcome.detail)
                        }
                    }
                }
                if (PluginLauncherIconPolicy.appliesToNewInstall(
                        entry.item.packageName in installedAtStart, installedBeforeAttempt, outcome.state == State.INSTALLED,
                    )) {
                    val result = PluginLauncherIconController.setShown(context, entry.item.packageName, showLauncherIcons)
                    if (!result.success) outcome = Outcome(entry.item, State.INSTALLED, launcherWarning = result.message)
                }
                outcomes += outcome
                progress.onInstallFinished(outcomes.count { it.state != State.CANCELLED })
            }
            downloader.join()
        } finally {
            progress.dismiss()
        }
        outcomes
    }

    /**
     * Installs one download. On the system installer path the wizard also watches its own screen:
     * once the user is back from the installer and the package has not landed shortly after, the
     * installation counts as not confirmed instead of waiting for the broadcast timeout.
     */
    private suspend fun install(
        context: Context,
        entry: Downloaded,
        viaSystemInstaller: Boolean,
        onJob: (Job) -> Unit,
    ): Outcome = coroutineScope {
        val activity = context.findActivity() as? ComponentActivity
        val installJob = async(start = CoroutineStart.LAZY) {
            PluginInstallWizardInstallAwaiter.install(context, entry.item.packageName, entry.uri)
        }
        onJob(installJob)
        var notConfirmed = false
        val watcher = if (viaSystemInstaller && activity != null) {
            // Undispatched, so the lifecycle observer is in place before the installer appears.
            // zh-CN: 不经调度立即执行, 确保在安装器出现前完成生命周期观察者的注册.
            launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val result = WizardUi.launchAndAwaitReturn(activity, SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS) { installJob.start(); true }
                    if (result == WizardUi.ReturnResult.RETURNED && !installJob.isCompleted) {
                        delay(SYSTEM_INSTALLER_RETURN_GRACE_MILLIS)
                        if (!installJob.isCompleted) {
                            notConfirmed = true
                            installJob.cancel()
                        }
                    }
                } finally {
                    installJob.start()
                }
            }
        } else {
            installJob.start()
            null
        }
        try {
            val result = installJob.await()
            // A successful broadcast can precede the installer result screen's dismissal.
            // Wait for that screen to close before starting another system installation.
            // zh-CN: 成功广播可能早于安装结果页面的关闭, 需等待返回后再启动下一次系统安装.
            if (result is PluginInstallWizardInstallAwaiter.Result.Success) watcher?.join()
            when (result) {
                is PluginInstallWizardInstallAwaiter.Result.Success -> Outcome(entry.item, State.INSTALLED)
                is PluginInstallWizardInstallAwaiter.Result.Failure -> Outcome(entry.item, State.FAILED, result.detail)
            }
        } catch (e: CancellationException) {
            ensureActive()
            when {
                notConfirmed -> Outcome(entry.item, State.FAILED, context.getString(R.string.text_plugin_install_wizard_install_not_confirmed))
                else -> Outcome(entry.item, State.CANCELLED)
            }
        } finally {
            watcher?.cancel()
        }
    }

    private suspend fun showResult(context: Context, targets: List<PluginInstallWizardItem>, outcomes: List<Outcome>) {
        val byPackage = outcomes.associateBy { it.item.packageName }
        val ordered = targets.map { item -> byPackage[item.packageName] ?: Outcome(item, State.CANCELLED) }
        val installed = ordered.filter { it.state == State.INSTALLED }
        val failed = ordered.filter { it.state == State.FAILED }
        val cancelled = ordered.filter { it.state == State.CANCELLED }
        val launcherWarnings = ordered.filter { it.launcherWarning != null }

        if (failed.isEmpty() && cancelled.isEmpty() && launcherWarnings.isEmpty()) {
            WizardUi.showSnack(context, context.getString(R.string.text_plugin_install_wizard_all_installed, installed.size))
            return
        }

        val content = buildString {
            appendLine(context.getString(R.string.text_plugin_install_wizard_summary_installed, installed.size))
            installed.forEach { appendLine("- ${it.item.title}") }
            if (launcherWarnings.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_launcher_icons_not_applied))
                launcherWarnings.forEach { appendLine("- ${it.item.title}: ${it.launcherWarning}") }
            }
            if (failed.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_summary_failed, failed.size))
                failed.forEach { outcome ->
                    val detail = outcome.detail?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                    appendLine("- ${outcome.item.title}$detail")
                }
            }
            if (cancelled.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_summary_cancelled, cancelled.size))
                cancelled.forEach { appendLine("- ${it.item.title}") }
            }
        }.trimEnd()

        val failedDownloads = failed.filter { it.downloadUrl != null }
        val action = MaterialDialog.Builder(context)
            .title(R.string.text_plugin_install_wizard_summary_title)
            .content(content)
            .apply {
                if (failedDownloads.isNotEmpty()) {
                    neutralText(R.string.text_other_download_methods)
                    neutralColorRes(R.color.dialog_button_hint)
                }
            }
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .showAndAwait()
        if (action == DialogAction.NEUTRAL) offerAlternativeDownloads(context, failedDownloads)
    }

    /**
     * Other ways to get a plugin whose download failed (feedback-680 T2): copy the link, download it with the
     * browser, or let the system download manager fetch it and continue with the installation afterwards.
     *
     * zh-CN: 为下载失败的插件提供其他下载方式 (feedback-680 T2): 复制链接, 用浏览器下载, 或由系统下载管理器下载后继续安装.
     */
    private suspend fun offerAlternativeDownloads(context: Context, failed: List<Outcome>) {
        val target = failed.singleOrNull() ?: chooseIndex(
            context,
            context.getString(R.string.text_plugin_install_wizard_choose_failed_download),
            failed.map { it.item.title },
        )?.let { failed[it] } ?: return
        val url = target.downloadUrl ?: return
        val method = chooseIndex(context, target.item.title, PluginInstaller.alternativeDownloadLabels(context))
            ?.let { PluginInstaller.AlternativeDownload.entries[it] } ?: return
        PluginCenterProcessLogger.i("Plugin install wizard alternative download: ${target.item.packageName}: $method.")
        when (method) {
            PluginInstaller.AlternativeDownload.COPY_LINK -> PluginInstaller.copyDownloadLink(context, url)
            PluginInstaller.AlternativeDownload.BROWSER -> IntentUtils.browse(context, url)
            PluginInstaller.AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> {
                when (val result = PluginInstaller.downloadWithSystemManager(context, url, target.item.apkSha256, target.item.expectation())) {
                    is PluginInstaller.DownloadResult.Success -> PluginInstaller.installDownloaded(context, result, target.item.expectation(), prompt = true)
                    is PluginInstaller.DownloadResult.Failure -> MaterialDialog.Builder(context)
                        .title(result.titleRes)
                        .content(PluginInstaller.describeFailure(context, result, multiline = true))
                        .positiveText(R.string.dialog_button_dismiss)
                        .positiveColorRes(R.color.dialog_button_default)
                        .showAndAwait()
                    is PluginInstaller.DownloadResult.Cancelled -> Unit
                }
            }
        }
    }

    /** A list dialog; null when it is dismissed without a choice. zh-CN: 列表对话框; 未选择即关闭时为 null. */
    private suspend fun chooseIndex(context: Context, title: String, labels: List<String>): Int? = suspendCancellableCoroutine { continuation ->
        var chosen: Int? = null
        val dialog = MaterialDialog.Builder(context)
            .title(title)
            .items(labels)
            .itemsCallback { d, _, which, _ ->
                chosen = which
                d.dismiss()
            }
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .dismissListener { if (continuation.isActive) continuation.resume(chosen) { _, _, _ -> } }
            .show()
        continuation.invokeOnCancellation { runCatching { dialog.dismiss() } }
    }

    /** What the index says this download is (feedback-680 T3). zh-CN: 索引对这个下载的预期 (feedback-680 T3). */
    private fun PluginInstallWizardItem.expectation(): PluginPackageExpectation {
        val release = indexEntry?.releases?.firstOrNull { it.apkUrl == apkUrl }
        return PluginPackageExpectation(
            packageName = packageName,
            versionCode = release?.versionCode?.takeIf { it > 0 },
            sizeBytes = apkSizeBytes?.takeIf { it > 0 },
            sha256 = apkSha256,
            signerSha256 = release?.apkSignerSha256.orEmpty().toSet(),
        )
    }

    /**
     * The single progress dialog of a run: one line for the download, one for the installation and,
     * on the system installer path, a hint to confirm there. The bar follows the current download,
     * then the number of finished installations once every download is done.
     */
    private class Progress(
        private val context: Context,
        private val total: Int,
        private var viaSystemInstaller: Boolean,
        onCancel: () -> Unit,
    ) {

        private var downloadLine = context.getString(R.string.text_plugin_install_wizard_waiting_for_download)
        private var retryLine: String? = null
        private var installLine: String? = null
        private var downloadsFinished = false
        private var installing = false

        private val dialog: MaterialDialog = MaterialDialog.Builder(context)
            .title(R.string.text_plugin_install_wizard_installing_plugins)
            .content(downloadLine)
            .progress(false, 100, true)
            .negativeText(R.string.text_plugin_install_wizard_cancel_remaining)
            .negativeColorRes(R.color.dialog_button_caution)
            .onNegative { d, _ ->
                onCancel()
                d.getActionButton(DialogAction.NEGATIVE).isEnabled = false
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
            .also { it.applyProgressThemeColorTintLists() }

        private var verifying = false

        fun onDownloadStarted(index: Int, item: PluginInstallWizardItem) {
            downloadLine = "${context.getString(R.string.text_plugin_install_wizard_downloading_with_progress, index + 1, total)}: ${item.title}"
            retryLine = null
            verifying = false
            render()
            dialog.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
            dialog.setProgress(0)
        }

        /** A package found in the package store is being checked (D12). zh-CN: 正在检查安装包仓库中找到的安装包 (D12). */
        fun onVerifying(index: Int, item: PluginInstallWizardItem, checked: Long, size: Long) {
            if (downloadsFinished) return
            if (!verifying) {
                verifying = true
                downloadLine = "${context.getString(R.string.text_plugin_install_wizard_verifying_with_progress, index + 1, total)}: ${item.title}"
                render()
            }
            if (size > 0) {
                dialog.setProgressNumberFormatByBytes(checked, size, true)
                dialog.setProgress(((checked * 100f) / size).coerceIn(0f, 100f).roundToInt())
            }
        }

        /** Shown until the retried connection is established. zh-CN: 显示到重试的连接建立为止. */
        fun onDownloadRetry(text: String) {
            if (downloadsFinished) return
            retryLine = text
            render()
            dialog.setProgress(0)
        }

        /** The first progress after a retry or a check starts at the bytes already on disk (T3). zh-CN: 重试或检查之后的第一次进度从磁盘上已有的字节数起步 (T3). */
        fun onDownloadProgress(index: Int, item: PluginInstallWizardItem, bytes: Long, size: Long) {
            if (downloadsFinished) return
            if (verifying) {
                verifying = false
                downloadLine = "${context.getString(R.string.text_plugin_install_wizard_downloading_with_progress, index + 1, total)}: ${item.title}"
                render()
            }
            if (retryLine != null) {
                retryLine = null
                render()
            }
            when {
                size > 0 -> {
                    dialog.setProgressNumberFormatByBytes(bytes, size, true)
                    dialog.setProgress(((bytes * 100f) / size).coerceIn(0f, 100f).roundToInt())
                }
                bytes == 0L -> dialog.setProgressNumberFormatByBytes(0, size, true)
                else -> dialog.setProgress((dialog.currentProgress + 1).coerceAtMost(99))
            }
        }

        fun onDownloadsFinished() {
            downloadsFinished = true
            retryLine = null
            downloadLine = context.getString(R.string.text_plugin_install_wizard_downloads_finished)
            render()
        }

        fun onInstallStarted(index: Int, item: PluginInstallWizardItem, usesSystemInstaller: Boolean) {
            viaSystemInstaller = usesSystemInstaller
            installing = true
            installLine = "${context.getString(R.string.text_plugin_install_wizard_installing_with_progress, index + 1, total)}: ${item.title}"
            render()
        }

        fun onInstallFinished(finishedCount: Int) {
            installing = false
            render()
            if (downloadsFinished) {
                dialog.setProgressNumberFormat("$finishedCount/$total")
                dialog.setProgress(finishedCount * 100 / total.coerceAtLeast(1))
            }
        }

        private fun render() {
            val lines = listOfNotNull(
                downloadLine,
                retryLine,
                installLine,
                context.getString(R.string.text_plugin_install_wizard_confirm_in_system_installer).takeIf { viaSystemInstaller && installing },
            )
            dialog.setContent(lines.joinToString("\n"))
        }

        fun dismiss() {
            runCatching { dialog.dismiss() }
        }

    }

}
