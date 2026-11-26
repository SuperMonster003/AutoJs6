package org.autojs.autojs.core.plugin.center.batch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginInstaller
import org.autojs.autojs.core.plugin.center.PluginLauncherIconController
import org.autojs.autojs.core.plugin.center.PluginLauncherIconPolicy
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.PluginPackageVerifier
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadManager
import org.autojs.autojs.core.plugin.center.download.PluginDownloadRequest
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallResult
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallSource
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallSteps
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallTarget
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardInstallAwaiter
import org.autojs.autojs.core.plugin.installer.InstallerPluginHost
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.ui.wizard.WizardUi.showAndAwait
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The batch installer of Plugin Center (plugin-center T12), taken out of the plugin install wizard and shared by the wizard,
 * companion packs and "Update all" (P5.3). Downloads and installations overlap: while one plugin installs, the next one
 * downloads, all in one progress dialog with "stop" for the rest. With the installer plugin the `auto` interaction
 * installs silently whenever a privileged authorizer is usable; with the system installer the "install unknown apps"
 * access is asked for once. A fully successful run ends with a snackbar; a summary dialog appears only for failures or
 * cancellations.
 *
 * - A package comes from a [PluginInstallSource]: an index package (a download with a SHA-256) goes through the download
 *   manager of Plugin Center (T6), so its row shows the progress and a package left by a stopped run stays "downloaded";
 *   a download without a SHA-256 goes straight through the package store; a local provider (a companion pack) writes it
 *   into the cache. Every package is checked before any installer sees it (feedback-680 T3, red line 1); local packages
 *   and targets that ask for it must carry the official certificate (companion T6, D4).
 * - [PluginBatchMode] decides the wording: install, or update (P5.3). A target is done when the device has what it asks
 *   for ([PluginInstallTarget.isSatisfiedBy]): any installed package for an installation, the target versionCode or higher
 *   for an update, also after the installer reported success (T7).
 * - One result per target, in the order of the targets (companion P3.5).
 *
 * zh-CN: 插件中心的批量安装器 (plugin-center T12), 从插件安装向导中抽出, 由向导, 伴生包与 "全部更新" (P5.3) 共用. 下载与安装交叠进行: 一个插件安装时
 * 下载下一个, 全程使用同一个进度对话框, 可停止其余部分. 使用安装器插件时以 `auto` 交互方式安装, 有可用的特权授权方式时静默安装; 使用系统安装器时只询问一次
 * "安装未知应用" 权限. 全部成功时以 Snackbar 告知, 仅在有失败或取消时显示汇总对话框. 安装包来自 [PluginInstallSource]: 索引安装包 (带 SHA-256 的下载)
 * 经插件中心的下载管理器 (T6), 因此其所在行显示进度, 运行停止后留下的安装包保持 "已下载"; 没有 SHA-256 的下载直接经安装包仓库; 本地提供方 (伴生包)
 * 把它写入缓存. 每个安装包在交给任何安装器之前都经过检查 (feedback-680 T3, 红线 1); 本地安装包及要求如此的目标必须带官方证书 (companion T6, D4).
 * [PluginBatchMode] 决定文案口径: 安装或更新 (P5.3). 设备满足目标要求时该目标完成 ([PluginInstallTarget.isSatisfiedBy]): 安装只要已装上, 更新则要求
 * versionCode 不低于目标, 安装器报告成功后同样如此判定 (T7). 每个目标一个结果, 顺序与目标一致 (companion P3.5).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026 (moved from PluginInstallWizardInstaller).
 */
object PluginBatchInstaller {

    /**
     * At most this many packages of a companion run are in the cache at once: one installs while the next is prepared,
     * which is what the cache of a companion plan counts (`CompanionPlan.cacheBytes`, R5).
     * zh-CN: 伴生包运行的安装包在缓存中最多同时有这么多个: 一个安装时准备下一个, 与伴生包计划的缓存需求一致 (`CompanionPlan.cacheBytes`, R5).
     */
    const val PACKAGES_IN_CACHE = 2

    /** Directory in the cache for packages of local sources, one subdirectory per run. zh-CN: 本地来源安装包的缓存目录, 每次运行一个子目录. */
    private const val LOCAL_PACKAGES_DIR = "plugin_install_local"

    private val activeLocalRuns = AtomicInteger(0)

    /** How long the system installer may take to cover the page before its return is no longer watched. */
    private const val SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS = 10_000L

    /** Time for the package broadcast to arrive after the user came back from the system installer. */
    private const val SYSTEM_INSTALLER_RETURN_GRACE_MILLIS = 3_000L

    /**
     * How a run behaves besides its targets. [packagesInCache] limits the packages in the cache at once (the wizard has
     * no limit); [askUnknownAppsFirst] asks for the "install unknown apps" access before any download (the wizard),
     * otherwise right before the first installation, so a run whose packages are all refused shows no installation screen
     * (companion R3). [installedAtStart] are the packages installed when the user started the run (launcher icons apply to
     * the others only); null reads them now.
     *
     * zh-CN: 运行在目标之外的行为. [packagesInCache] 限制缓存中同时存在的安装包数 (向导不限); [askUnknownAppsFirst] 为真时在任何下载之前询问 "安装未知应用"
     * 权限 (向导), 否则在第一次安装之前才询问, 安装包全部被拒绝时不会出现安装界面 (companion R3). [installedAtStart] 为用户开始运行时已安装的包 (启动器图标
     * 设置只作用于其余的包); 为 null 时当场读取.
     */
    class Options(
        val mode: PluginBatchMode = PluginBatchMode.INSTALL,
        val showLauncherIcons: Boolean = true,
        val packagesInCache: Int = Int.MAX_VALUE,
        val showSummary: Boolean = true,
        val askUnknownAppsFirst: Boolean = false,
        val installedAtStart: Set<String>? = null,
    )

    private enum class State { INSTALLED, FAILED, CANCELLED }

    /** [downloadUrl] is set when the download itself failed, so the summary can offer other download methods. */
    private class Outcome(
        val target: PluginInstallTarget,
        val state: State,
        val detail: String? = null,
        val launcherWarning: String? = null,
        val downloadUrl: String? = null,
        val problem: PluginPackageProblem? = null,
    ) {
        fun toResult() = PluginInstallResult(
            target = target,
            state = when (state) {
                State.INSTALLED -> PluginInstallResult.State.INSTALLED
                State.FAILED -> PluginInstallResult.State.FAILED
                State.CANCELLED -> PluginInstallResult.State.CANCELLED
            },
            detail = detail,
            problem = problem,
            launcherWarning = launcherWarning,
        )
    }

    /**
     * A package that passed its checks; [localFile] is the cache file of a local source, deleted once the target is done;
     * [managed] is the download manager's target of a managed download, whose state the run keeps in step (T6).
     */
    private class Ready(
        val index: Int,
        val target: PluginInstallTarget,
        val uri: Uri,
        val key: String?,
        val localFile: File?,
        val managed: PluginDownloadTarget? = null,
    )

    /**
     * Runs [targets] in order with the progress dialog and returns one result per target in the same order. Must be called
     * with an activity context; runs on the main thread. When the user declines a question before the start (possibly
     * incompatible plugins, cache space), every target is [PluginInstallResult.State.CANCELLED].
     *
     * zh-CN: 按顺序运行 [targets], 使用进度对话框, 按相同顺序返回每个目标的结果. 须以活动的 Context 调用; 在主线程运行. 用户在开始前的询问 (可能不兼容的插件,
     * 缓存空间) 中拒绝时, 全部目标为 [PluginInstallResult.State.CANCELLED].
     */
    suspend fun run(context: Context, targets: List<PluginInstallTarget>, options: Options): List<PluginInstallResult> {
        if (targets.isEmpty()) return emptyList()
        return withContext(Dispatchers.Main) {
            val installedAtStart = options.installedAtStart ?: targets.filter { PackageChangeObserver.isPackageInstalled(context, it.packageName) }
                .mapTo(HashSet()) { it.packageName }
            runOnMain(context, targets, options, installedAtStart)
        }
    }

    private suspend fun runOnMain(
        context: Context,
        targets: List<PluginInstallTarget>,
        options: Options,
        installedAtStart: Set<String>,
    ): List<PluginInstallResult> {
        if (!confirmCompatibility(context, targets) || !ensureCacheSpace(context, targets, options.packagesInCache)) {
            return targets.map { PluginInstallResult(it, PluginInstallResult.State.CANCELLED) }
        }

        val viaSystemInstaller = !InstallerPluginHost.isAvailable(context)
        if (viaSystemInstaller && options.askUnknownAppsFirst) ensureUnknownAppsAllowed(context)

        val mode = options.mode
        val localCount = targets.count { it.isLocal }
        PluginCenterProcessLogger.i(
            "${mode.logName} starts: ${targets.size} plugin(s), systemInstaller=$viaSystemInstaller" +
                    (if (localCount > 0) ", local=$localCount." else "."),
        )
        val outcomes = downloadAndInstall(context, targets, viaSystemInstaller, options, installedAtStart)
        PluginCenterProcessLogger.i(
            "${mode.logName} finished: " +
                    "done=${outcomes.count { it.state == State.INSTALLED }}, " +
                    "failed=${outcomes.count { it.state == State.FAILED }}, " +
                    "cancelled=${targets.size - outcomes.count { it.state != State.CANCELLED }}.",
        )
        val byPackage = outcomes.associateBy { it.target.packageName }
        val ordered = targets.map { target -> byPackage[target.packageName] ?: Outcome(target, State.CANCELLED) }
        if (options.showSummary) showResult(context, mode, ordered)
        return ordered.map { it.toResult() }
    }

    private suspend fun confirmCompatibility(context: Context, targets: List<PluginInstallTarget>): Boolean {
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

    private suspend fun ensureCacheSpace(context: Context, targets: List<PluginInstallTarget>, packagesInCache: Int): Boolean {
        // Packages already in the package store need no space for a download (plugin-center P1.3).
        // zh-CN: 安装包仓库中已有的安装包不需要下载空间 (plugin-center P1.3).
        val store = PluginPackageStores.store(context)
        val toFetch = withContext(Dispatchers.IO) {
            targets.filterNot { target ->
                val source = target.source as? PluginInstallSource.Download ?: return@filterNot false
                source.url.isNotEmpty() && store.hasFinishedPackage(PluginPackageKey.of(source.url, source.sha256), target.sizeBytes)
            }
        }
        val knownSizes = toFetch.mapNotNull { it.sizeBytes?.takeIf { size -> size > 0 } }
        if (knownSizes.isEmpty()) return true
        // Downloads overlap installations and the package installer copies each APK once more; the wizard downloads
        // without a limit, other runs keep at most [packagesInCache] packages.
        // zh-CN: 下载与安装交叠进行, 且安装器在提交前会再复制一份 APK; 插件安装向导不限下载个数, 其他运行最多保留 [packagesInCache] 个安装包.
        val required = PluginInstallSteps.requiredCacheBytes(knownSizes, packagesInCache)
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
     * Asks once for the "install unknown apps" access, so the system installer does not interrupt an installation to send
     * the user to the settings.
     * zh-CN: 询问一次 "安装未知应用" 权限, 避免系统安装器中途把用户带到设置页.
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
        targets: List<PluginInstallTarget>,
        viaSystemInstaller: Boolean,
        options: Options,
        installedAtStart: Set<String>,
    ): List<Outcome> = coroutineScope {
        val cancelFlag = AtomicBoolean(false)
        var currentInstall: Job? = null
        // The package the download manager is fetching for this run, cancelled with the rest (T6).
        // zh-CN: 下载管理器正在为本次运行获取的安装包, 随其余部分一并取消 (T6).
        var currentManaged: String? = null
        val progress = PluginBatchProgress(context, options.mode, targets.size, viaSystemInstaller, targets.any { it.isLocal }) {
            cancelFlag.set(true)
            currentInstall?.cancel()
            currentManaged?.let { PluginDownloads.manager(context).cancel(it) }
        }
        // Both coroutines below run on the main thread, so the list needs no locking.
        // zh-CN: 下方两个协程均运行在主线程, 因此列表无需加锁.
        val outcomes = ArrayList<Outcome>(targets.size)
        val packages = Channel<Ready>(Channel.UNLIMITED)
        // A permit per package in the cache: taken before a package is fetched, given back once its target is done.
        // The wizard downloads without a limit (null).
        // zh-CN: 缓存中每个安装包占一个许可: 获取安装包前取得, 该目标结束后归还. 插件安装向导不限个数 (null).
        val packagesInCache = options.packagesInCache
        val slots = if (packagesInCache < targets.size) Semaphore(packagesInCache.coerceAtLeast(1)) else null
        val localDir = if (targets.any { it.isLocal }) openLocalDir(context) else null
        try {
            val fetcher = launch(Dispatchers.Main) {
                try {
                    for ((index, target) in targets.withIndex()) {
                        if (cancelFlag.get()) break
                        slots?.acquire()
                        var handedOver = false
                        try {
                            if (cancelFlag.get()) break
                            progress.onFetchStarted(index, target)
                            val ready = when (val source = target.source) {
                                is PluginInstallSource.Download -> when (val request = managedRequestOf(target, source)) {
                                    null -> download(context, index, target, source, cancelFlag, progress, outcomes)
                                    else -> {
                                        currentManaged = request.packageName
                                        try {
                                            downloadManaged(context, index, target, request, cancelFlag, progress, outcomes)
                                        } finally {
                                            currentManaged = null
                                        }
                                    }
                                }
                                is PluginInstallSource.Local -> provide(context, index, target, source, localDir!!, cancelFlag, progress, outcomes)
                            }
                            when (ready) {
                                FetchEnd.Cancelled -> break
                                FetchEnd.Failed -> Unit
                                is FetchEnd.Fetched -> {
                                    // A managed package waits for its turn as an installation, so a tap on its row joins it (T5).
                                    // zh-CN: 受管理的安装包以等待中的安装排队, 点按其所在行即并入 (T5).
                                    ready.ready.managed?.let { PluginDownloads.manager(context).markInstalling(it, waiting = true) }
                                    packages.send(ready.ready)
                                    handedOver = true
                                }
                            }
                        } finally {
                            if (!handedOver) slots?.release()
                        }
                    }
                } finally {
                    packages.close()
                    progress.onDownloadsFinished()
                }
            }

            for (entry in packages) {
                try {
                    // Packages not installed stay in the package store for the next attempt (plugin-center P1.3); a managed
                    // one rests as "downloaded" (P5.4).
                    // zh-CN: 未安装的安装包保留在安装包仓库中, 供下次使用 (plugin-center P1.3); 受管理的安装包停在 "已下载" (P5.4).
                    if (cancelFlag.get()) {
                        entry.managed?.let { PluginDownloads.manager(context).markDownloaded(it, null) }
                        continue
                    }
                    outcomes += installReady(context, entry, targets.size, progress, options.showLauncherIcons, installedAtStart) { job -> currentInstall = job }
                    progress.onInstallFinished(outcomes.count { it.state != State.CANCELLED })
                } finally {
                    currentInstall = null
                    // A local package is used once (R5). zh-CN: 本地安装包只用一次 (R5).
                    entry.localFile?.delete()
                    slots?.release()
                }
            }
            fetcher.join()
        } finally {
            progress.dismiss()
            localDir?.let { closeLocalDir(it) }
            // Packages left in the queue when the run ended abnormally rest as "downloaded".
            // zh-CN: 运行异常结束时仍在队列中的安装包回到 "已下载".
            while (true) {
                val left = packages.tryReceive().getOrNull() ?: break
                left.managed?.let { PluginDownloads.manager(context).markDownloaded(it, null) }
            }
        }
        outcomes
    }

    /** How fetching one package ended. zh-CN: 获取一个安装包的结果. */
    private sealed interface FetchEnd {
        class Fetched(val ready: Ready) : FetchEnd
        /** An outcome is recorded. zh-CN: 已记录结果. */
        data object Failed : FetchEnd
        data object Cancelled : FetchEnd
    }

    /**
     * The download manager's request for an index package (T6, T12): a download with a SHA-256. Null for a download
     * without one, which goes straight through the package store as before.
     * zh-CN: 索引安装包对应的下载管理器请求 (T6, T12): 带 SHA-256 的下载. 没有 SHA-256 的下载为 null, 照旧直接经安装包仓库.
     */
    private fun managedRequestOf(target: PluginInstallTarget, source: PluginInstallSource.Download): PluginDownloadRequest? {
        if (source.url.isBlank()) return null
        val sha256 = PluginPackageKey.normalizeSha256(source.sha256) ?: return null
        val expectation = target.expectation
        return PluginDownloadRequest(
            packageName = target.packageName,
            title = target.title,
            url = source.url,
            sha256 = sha256,
            sizeBytes = expectation.sizeBytes,
            versionCode = expectation.versionCode,
            signerSha256 = expectation.signerSha256,
            installWhenReady = false,
        )
    }

    /**
     * Gets an index package through the download manager (T6): the run follows the package's state in the dialog, its
     * row shows the same. A package that is ready is checked like any other (red line 1); a failure keeps the feedback-680
     * details. The run's "stop" cancels the download (a part rests for resuming); a cancel from the plugin's row only
     * leaves this plugin out.
     *
     * zh-CN: 经下载管理器获取索引安装包 (T6): 运行在对话框中跟随该安装包的状态, 其所在行显示同样的状态. 就绪的安装包与其他安装包一样经过检查 (红线 1);
     * 失败保留 feedback-680 的细节. 运行的 "停止" 会取消下载 (留下可续传的部分); 从插件所在行取消则只跳过该插件.
     */
    private suspend fun downloadManaged(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        request: PluginDownloadRequest,
        cancelFlag: AtomicBoolean,
        progress: PluginBatchProgress,
        outcomes: MutableList<Outcome>,
    ): FetchEnd {
        val manager = PluginDownloads.manager(context)
        val joined = manager.enqueue(request) == PluginDownloadManager.Enqueued.JOINED
        if (joined) PluginCenterProcessLogger.i("Plugin batch joins the download of ${target.packageName}.")
        if (cancelFlag.get()) manager.cancel(request.packageName)
        val last = manager.stateOf(request.packageName).first { state ->
            report(context, index, target, state, progress)
            PluginBatchDownloads.endOf(state, request.key) != null
        }
        return when (val end = PluginBatchDownloads.endOf(last, request.key)!!) {
            PluginBatchDownloads.End.Ready -> readyFromStore(context, index, target, request, outcomes)
            is PluginBatchDownloads.End.Failed -> {
                when (val failure = end.failure) {
                    is PluginDownloadFailure.Fetch -> {
                        val result = PluginInstaller.toFailure(context, failure.failure)
                        PluginCenterProcessLogger.i("Plugin batch download failed: ${target.packageName}: ${result.message}")
                        outcomes += Outcome(target, State.FAILED, PluginInstaller.describeFailure(context, result, multiline = false), downloadUrl = request.url)
                    }
                    is PluginDownloadFailure.Package -> {
                        outcomes += Outcome(target, State.FAILED, PluginPackageVerifier.describe(context, failure.problem), problem = failure.problem)
                    }
                }
                // The summary reports the failure; the plugin's row keeps it with its ways on (plugin-center P3.3).
                // zh-CN: 汇总报告该失败; 插件所在的行保留它及后续方式 (plugin-center P3.3).
                FetchEnd.Failed
            }
            PluginBatchDownloads.End.Stopped, PluginBatchDownloads.End.Gone -> when {
                cancelFlag.get() -> FetchEnd.Cancelled
                end == PluginBatchDownloads.End.Gone && target.isSatisfiedBy(installedVersionCode(context, target.packageName)) -> {
                    // The install coordinator installed it for a row meanwhile. zh-CN: 安装协调器期间应某一行的请求装上了它.
                    outcomes += Outcome(target, State.INSTALLED)
                    FetchEnd.Failed
                }
                else -> {
                    outcomes += Outcome(target, State.CANCELLED)
                    FetchEnd.Failed
                }
            }
        }
    }

    private fun report(context: Context, index: Int, target: PluginInstallTarget, state: PluginDownloadState, progress: PluginBatchProgress) {
        when (state) {
            is PluginDownloadState.Verifying -> progress.onVerifying(index, target, state.checkedBytes, state.totalBytes)
            is PluginDownloadState.Downloading -> when (val retry = state.retry) {
                null -> progress.onDownloadProgress(index, target, state.downloadedBytes, state.totalBytes)
                else -> progress.onDownloadRetry(PluginInstaller.retryText(context, retry.retry, retry.delayMillis, PluginInstaller.toFailure(context, retry.failure).message))
            }
            else -> Unit
        }
    }

    /** The finished package of [request] in the store, checked (red line 1). zh-CN: 仓库中 [request] 已完成的安装包, 经过检查 (红线 1). */
    private suspend fun readyFromStore(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        request: PluginDownloadRequest,
        outcomes: MutableList<Outcome>,
    ): FetchEnd {
        val store = PluginPackageStores.store(context)
        val file = store.packageFile(request.key)
        if (!withContext(Dispatchers.IO) { file.isFile }) {
            outcomes += Outcome(target, State.FAILED, context.getString(R.string.text_unavailable))
            return FetchEnd.Failed
        }
        val problem = PluginPackageVerifier.verify(context, file, target.expectation)
        if (problem != null) {
            // A package that fails the check leaves the package store. zh-CN: 未通过检查的安装包移出安装包仓库.
            withContext(Dispatchers.IO) { store.remove(request.key) }
            PluginDownloads.manager(context).settle(request.packageName)
            PluginCenterProcessLogger.i("Plugin batch package check failed: ${target.packageName}: ${problem.javaClass.simpleName}")
            outcomes += Outcome(target, State.FAILED, PluginPackageVerifier.describe(context, problem), problem = problem)
            return FetchEnd.Failed
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return FetchEnd.Fetched(Ready(index, target, uri, request.key, null, request.target))
    }

    /** A download without a SHA-256, straight through the package store (plugin-center P1.3). zh-CN: 没有 SHA-256 的下载, 直接经安装包仓库 (plugin-center P1.3). */
    private suspend fun download(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        source: PluginInstallSource.Download,
        cancelFlag: AtomicBoolean,
        progress: PluginBatchProgress,
        outcomes: MutableList<Outcome>,
    ): FetchEnd {
        val url = source.url
        if (url.isBlank()) {
            outcomes += Outcome(target, State.FAILED, context.getString(R.string.text_unavailable))
            return FetchEnd.Failed
        }
        val expectation = target.expectation
        val result = PluginInstaller.downloadToCache(
            context, url, source.sha256, cancelFlag, expectation,
            onRetry = { retry, delayMillis, reason ->
                withContext(Dispatchers.Main) { progress.onDownloadRetry(PluginInstaller.retryText(context, retry, delayMillis, reason)) }
            },
            onVerifying = { checked, size ->
                withContext(Dispatchers.Main) { progress.onVerifying(index, target, checked, size) }
            },
        ) { bytes, size ->
            withContext(Dispatchers.Main) { progress.onDownloadProgress(index, target, bytes, size) }
        }
        return when (result) {
            is PluginInstaller.DownloadResult.Success -> {
                // Checked before any installer sees it (feedback-680 T3).
                // zh-CN: 交给任何安装器之前先检查 (feedback-680 T3).
                val problem = result.file?.let { PluginPackageVerifier.verify(context, it, expectation) }
                if (problem == null) {
                    FetchEnd.Fetched(Ready(index, target, result.uri, result.key, null))
                } else {
                    // A package that fails the check leaves the package store. zh-CN: 未通过检查的安装包移出安装包仓库.
                    withContext(Dispatchers.IO) { result.key?.let { PluginPackageStores.store(context).remove(it) } ?: result.file.delete() }
                    PluginCenterProcessLogger.i("Plugin batch package check failed: ${target.packageName}: ${problem.javaClass.simpleName}")
                    outcomes += Outcome(target, State.FAILED, PluginPackageVerifier.describe(context, problem), problem = problem)
                    FetchEnd.Failed
                }
            }
            is PluginInstaller.DownloadResult.Cancelled -> FetchEnd.Cancelled
            is PluginInstaller.DownloadResult.Failure -> {
                PluginCenterProcessLogger.i("Plugin batch download failed: ${target.packageName}: ${result.message}")
                outcomes += Outcome(target, State.FAILED, PluginInstaller.describeFailure(context, result, multiline = false), downloadUrl = url)
                FetchEnd.Failed
            }
        }
    }

    /**
     * Gets the package of a local source into [localDir] and checks it (companion T6, R3): a package that fails never
     * reaches an installer, and its file is gone.
     * zh-CN: 把本地来源的安装包取到 [localDir] 并检查 (companion T6, R3): 未通过的安装包不会交给任何安装器, 其文件已删除.
     */
    private suspend fun provide(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        source: PluginInstallSource.Local,
        localDir: File,
        cancelFlag: AtomicBoolean,
        progress: PluginBatchProgress,
        outcomes: MutableList<Outcome>,
    ): FetchEnd {
        val file = File(localDir, "$index.apk")
        val acquired = PluginInstallSteps.acquireLocal(
            target, source, file, cancelFlag,
            onProgress = progress.postingLocalProgress(index, target),
            onVerifying = { checked, size -> withContext(Dispatchers.Main) { progress.onVerifying(index, target, checked, size) } },
            verify = { f, expectation -> PluginPackageVerifier.verify(context, f, expectation) },
        )
        if (acquired !is PluginInstallSteps.Acquired.Ready && acquired !is PluginInstallSteps.Acquired.Cancelled) {
            PluginCenterProcessLogger.i("Plugin batch local package failed: ${target.packageName}: ${acquired.javaClass.simpleName}")
        }
        return when (acquired) {
            is PluginInstallSteps.Acquired.Ready -> {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", acquired.file)
                FetchEnd.Fetched(Ready(index, target, uri, null, acquired.file))
            }
            is PluginInstallSteps.Acquired.ProviderFailed -> {
                outcomes += Outcome(target, State.FAILED, acquired.message ?: context.getString(R.string.text_unavailable))
                FetchEnd.Failed
            }
            is PluginInstallSteps.Acquired.HashMismatch -> {
                outcomes += Outcome(target, State.FAILED, context.getString(R.string.text_sha256_mismatch_multiline_expected_actual, acquired.expected, acquired.actual))
                FetchEnd.Failed
            }
            is PluginInstallSteps.Acquired.Refused -> {
                outcomes += Outcome(target, State.FAILED, PluginPackageVerifier.describe(context, acquired.problem), problem = acquired.problem)
                FetchEnd.Failed
            }
            PluginInstallSteps.Acquired.Cancelled -> FetchEnd.Cancelled
        }
    }

    /**
     * Installs one checked package unless the device already has what the target asks for, and keeps the package store,
     * the download manager state of a managed package and the launcher icon setting in step.
     * zh-CN: 安装一个已检查的安装包 (设备上已满足目标时不安装), 并同步安装包仓库, 受管理安装包的下载管理器状态与启动器图标设置.
     */
    private suspend fun installReady(
        context: Context,
        entry: Ready,
        total: Int,
        progress: PluginBatchProgress,
        showLauncherIcons: Boolean,
        installedAtStart: Set<String>,
        onJob: (Job) -> Unit,
    ): Outcome {
        val target = entry.target
        // 3-Setup Installer can become available during this batch.
        val currentViaSystemInstaller = !InstallerPluginHost.isAvailable(context)
        if (currentViaSystemInstaller) ensureUnknownAppsAllowed(context)
        progress.onInstallStarted(entry.index, target, currentViaSystemInstaller)
        PluginCenterProcessLogger.i("Plugin batch installs ${target.packageName} (${entry.index + 1}/$total).")
        val installedVersion = installedVersionCode(context, target.packageName)
        val installedBeforeAttempt = installedVersion != null
        // The wizard counts any installed package as done; an update target installs over a lower version (companion P3.5).
        // zh-CN: 插件安装向导把已安装的同名包视为完成; 更新目标会覆盖更低的版本 (companion P3.5).
        val satisfiedBeforeAttempt = target.isSatisfiedBy(installedVersion)
        val store = PluginPackageStores.store(context)
        val manager = entry.managed?.let { PluginDownloads.manager(context) }
        entry.key?.let { store.markInUse(it) }
        entry.managed?.let { manager?.markInstalling(it, waiting = false) }
        var outcome = try {
            if (satisfiedBeforeAttempt) Outcome(target, State.INSTALLED)
            else install(context, entry, currentViaSystemInstaller, onJob)
        } finally {
            entry.key?.let { store.releaseInUse(it) }
        }
        // The store keeps a package until it is installed; a failure is noted for the "downloaded" state (D1, D3).
        // zh-CN: 安装包在装上之前保留在仓库中; 失败原因记下供 "已下载" 状态使用 (D1, D3).
        entry.key?.let { key ->
            withContext(Dispatchers.IO) {
                when {
                    satisfiedBeforeAttempt -> Unit
                    outcome.state == State.INSTALLED -> store.remove(key)
                    else -> store.recordInstallFailure(key, outcome.detail)
                }
            }
        }
        entry.managed?.let { managed ->
            when (outcome.state) {
                State.INSTALLED -> manager?.markInstalled(managed)
                State.FAILED -> manager?.markDownloaded(managed, outcome.detail)
                State.CANCELLED -> manager?.markDownloaded(managed, null)
            }
        }
        if (PluginLauncherIconPolicy.appliesToNewInstall(
                target.packageName in installedAtStart, installedBeforeAttempt, outcome.state == State.INSTALLED,
            )) {
            val result = PluginLauncherIconController.setShown(context, target.packageName, showLauncherIcons)
            if (!result.success) outcome = Outcome(target, State.INSTALLED, launcherWarning = result.message)
        }
        return outcome
    }

    private fun installedVersionCode(context: Context, packageName: String): Long? = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        PackageInfoCompat.getLongVersionCode(info)
    }.getOrNull()

    /**
     * A fresh directory for the local packages of one run; the first run of the process clears what a killed process
     * left behind (R5).
     * zh-CN: 一次运行的本地安装包目录; 进程内第一个运行先清除被结束的进程留下的内容 (R5).
     */
    private suspend fun openLocalDir(context: Context): File = withContext(Dispatchers.IO) {
        val parent = File(context.cacheDir, LOCAL_PACKAGES_DIR)
        if (activeLocalRuns.incrementAndGet() == 1) parent.deleteRecursively()
        File(parent, UUID.randomUUID().toString()).apply { mkdirs() }
    }

    private fun closeLocalDir(dir: File) {
        dir.deleteRecursively()
        activeLocalRuns.decrementAndGet()
    }

    /**
     * Installs one package. On the system installer path the run also watches its own screen: once the user is back from
     * the installer and the package has not landed shortly after, the installation counts as not confirmed instead of
     * waiting for the broadcast timeout. A reported success counts only when the device has what the target asks for
     * (an update reaches its versionCode, T7).
     * zh-CN: 安装一个安装包. 使用系统安装器时同时观察本页面: 用户从安装器返回后不久包仍未落地, 即判为未确认, 不必等待广播超时. 安装器报告成功后,
     * 仅当设备满足目标要求时才算成功 (更新须达到其 versionCode, T7).
     */
    private suspend fun install(
        context: Context,
        entry: Ready,
        viaSystemInstaller: Boolean,
        onJob: (Job) -> Unit,
    ): Outcome = coroutineScope {
        val activity = context.findActivity() as? ComponentActivity
        val installJob = async(start = CoroutineStart.LAZY) {
            PluginInstallWizardInstallAwaiter.install(context, entry.target.packageName, entry.uri)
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
                is PluginInstallWizardInstallAwaiter.Result.Success -> succeededOnDevice(context, entry.target)
                is PluginInstallWizardInstallAwaiter.Result.Failure -> Outcome(entry.target, State.FAILED, result.detail)
            }
        } catch (e: CancellationException) {
            ensureActive()
            when {
                notConfirmed -> Outcome(entry.target, State.FAILED, context.getString(R.string.text_plugin_install_wizard_install_not_confirmed))
                // "Stop installing" while the installation was finishing: the package may be on the device anyway (companion Q21 B).
                // zh-CN: 恰在安装收尾时 "停止安装": 安装包可能已在设备上 (companion Q21 B).
                PluginInstallSteps.installedDespiteCancel(entry.target, PluginPackageVerifier.readInstalled(context, entry.target.packageName)) ->
                    Outcome(entry.target, State.INSTALLED)
                else -> Outcome(entry.target, State.CANCELLED)
            }
        } finally {
            watcher?.cancel()
        }
    }

    /**
     * The outcome of an installation the installer reported as successful: the device decides (T7, P5.3).
     * zh-CN: 安装器报告成功的安装的结果: 以设备为准 (T7, P5.3).
     */
    private fun succeededOnDevice(context: Context, target: PluginInstallTarget): Outcome {
        val installed = installedVersionCode(context, target.packageName)
        if (installed == null || target.isSatisfiedBy(installed)) return Outcome(target, State.INSTALLED)
        val detail = context.getString(R.string.text_plugin_update_all_version_not_reached, installed, target.versionCode ?: 0L)
        PluginCenterProcessLogger.i("Plugin batch: ${target.packageName} reported installed at $installed, below ${target.versionCode}.")
        return Outcome(target, State.FAILED, detail)
    }

    /** [ordered] has one outcome per target, in the order of the targets. zh-CN: [ordered] 按目标顺序, 每个目标一个结果. */
    private suspend fun showResult(context: Context, mode: PluginBatchMode, ordered: List<Outcome>) {
        val installed = ordered.filter { it.state == State.INSTALLED }
        val failed = ordered.filter { it.state == State.FAILED }
        val cancelled = ordered.filter { it.state == State.CANCELLED }
        val launcherWarnings = ordered.filter { it.launcherWarning != null }

        if (failed.isEmpty() && cancelled.isEmpty() && launcherWarnings.isEmpty()) {
            WizardUi.showSnack(context, context.getString(mode.allDoneRes, installed.size))
            return
        }

        val content = buildString {
            appendLine(context.getString(mode.summaryDoneRes, installed.size))
            installed.forEach { appendLine("- ${it.target.title}") }
            if (launcherWarnings.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_launcher_icons_not_applied))
                launcherWarnings.forEach { appendLine("- ${it.target.title}: ${it.launcherWarning}") }
            }
            if (failed.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_summary_failed, failed.size))
                failed.forEach { outcome ->
                    val detail = outcome.detail?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                    appendLine("- ${outcome.target.title}$detail")
                }
            }
            if (cancelled.isNotEmpty()) {
                appendLine()
                appendLine(context.getString(R.string.text_plugin_install_wizard_summary_cancelled, cancelled.size))
                cancelled.forEach { appendLine("- ${it.target.title}") }
            }
        }.trimEnd()

        val failedDownloads = failed.filter { it.downloadUrl != null }
        val action = MaterialDialog.Builder(context)
            .title(mode.summaryTitleRes)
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
            failed.map { it.target.title },
        )?.let { failed[it] } ?: return
        val url = target.downloadUrl ?: return
        val method = chooseIndex(context, target.target.title, PluginInstaller.alternativeDownloadLabels(context))
            ?.let { PluginInstaller.AlternativeDownload.entries[it] } ?: return
        PluginCenterProcessLogger.i("Plugin batch alternative download: ${target.target.packageName}: $method.")
        when (method) {
            PluginInstaller.AlternativeDownload.COPY_LINK -> PluginInstaller.copyDownloadLink(context, url)
            PluginInstaller.AlternativeDownload.BROWSER -> IntentUtils.browse(context, url)
            PluginInstaller.AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> {
                val sha256 = (target.target.source as? PluginInstallSource.Download)?.sha256
                when (val result = PluginInstaller.downloadWithSystemManager(context, url, sha256, target.target.expectation)) {
                    is PluginInstaller.DownloadResult.Success -> PluginInstaller.installDownloaded(context, result, target.target.expectation, prompt = true)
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
}
