package org.autojs.autojs.core.plugin.center.wizard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginInstaller
import org.autojs.autojs.core.plugin.center.PluginLauncherIconController
import org.autojs.autojs.core.plugin.center.PluginLauncherIconPolicy
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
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
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Batch installer of the plugin install wizard. Downloads and installations overlap: while one
 * plugin installs, the next one downloads, all in one progress dialog. With the installer plugin
 * the `auto` interaction installs silently whenever a privileged authorizer is usable; with the
 * system installer the "install unknown apps" access is checked once before any download. A fully
 * successful run ends with a snackbar; a summary dialog appears only for failures or cancellations.
 *
 * A package comes from a [PluginInstallSource] (companion P3.5, T7): downloaded through the package store, or written into
 * the cache by a local provider such as a companion pack. Every package is checked before any installer sees it
 * (feedback-680 T3); local packages and targets that ask for it must be signed by the official certificate (T6, D4).
 * [start] is the plugin install wizard; [install] runs given targets and returns their results.
 *
 * zh-CN: 插件安装向导的批量安装器. 下载与安装交叠进行: 一个插件安装时下载下一个, 全程使用同一个进度对话框.
 * 使用安装器插件时以 `auto` 交互方式安装, 有可用的特权授权方式时静默安装; 使用系统安装器时,
 * 在下载前检查一次 "安装未知应用" 权限. 全部成功时以 Snackbar 告知, 仅在有失败或取消时显示汇总对话框.
 * 安装包来自 [PluginInstallSource] (companion P3.5, T7): 经安装包仓库下载, 或由本地提供方 (例如伴生包) 写入缓存. 每个安装包在交给任何安装器之前
 * 都经过检查 (feedback-680 T3); 本地安装包及要求如此的目标必须由官方证书签名 (T6, D4). [start] 即插件安装向导; [install] 运行给定的目标并返回结果.
 */
object PluginInstallWizardInstaller {

    /**
     * At most this many packages of [install] are in the cache at once: one installs while the next is prepared, which is
     * what the cache of a companion plan counts (`CompanionPlan.cacheBytes`, R5).
     * zh-CN: [install] 的安装包在缓存中最多同时有这么多个: 一个安装时准备下一个, 与伴生包计划的缓存需求一致 (`CompanionPlan.cacheBytes`, R5).
     */
    const val PACKAGES_IN_CACHE = 2

    /** Directory in the cache for packages of local sources, one subdirectory per run. zh-CN: 本地来源安装包的缓存目录, 每次运行一个子目录. */
    private const val LOCAL_PACKAGES_DIR = "plugin_install_local"

    private val activeLocalRuns = AtomicInteger(0)

    /** How long the system installer may take to cover the wizard before its return is no longer watched. */
    private const val SYSTEM_INSTALLER_LEAVE_TIMEOUT_MILLIS = 10_000L

    /** Time for the package broadcast to arrive after the user came back from the system installer. */
    private const val SYSTEM_INSTALLER_RETURN_GRACE_MILLIS = 3_000L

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

    /** A package that passed its checks; [localFile] is the cache file of a local source, deleted once the target is done. */
    private class Ready(val index: Int, val target: PluginInstallTarget, val uri: Uri, val key: String?, val localFile: File?)

    /** Starts the installation of the selectable [items]; [onFinished] runs once everything has ended. */
    fun start(context: Context, scope: CoroutineScope, items: List<PluginInstallWizardItem>, showLauncherIcons: Boolean = true, onFinished: () -> Unit = {}) {
        // Snapshot at the click, including packages installed since the selection list was built.
        val installedAtStart = items.filter { PackageChangeObserver.isPackageInstalled(context, it.packageName) }
            .mapTo(HashSet()) { it.packageName }
        scope.launch(Dispatchers.Main) {
            try {
                val targets = items.filter { it.isSelectable }.map { it.toInstallTarget() }
                if (targets.isEmpty()) {
                    ViewUtils.showToast(context, R.string.text_plugin_install_wizard_no_selection)
                    return@launch
                }
                run(context, targets, showLauncherIcons, installedAtStart, packagesInCache = Int.MAX_VALUE, showSummary = true, askUnknownAppsFirst = true)
            } finally {
                onFinished()
            }
        }
    }

    /**
     * Installs [targets] in order with the progress dialog of the wizard and returns one result per target in the same
     * order (companion P3.5). At most [PACKAGES_IN_CACHE] packages are in the cache at once. [showSummary] shows the
     * snackbar or summary dialog of the wizard at the end. Must be called with an activity context; runs on the main
     * thread. When the user declines a question before the start (possibly incompatible plugins, cache space), every
     * target is [PluginInstallResult.State.CANCELLED]. Unlike the wizard, the "install unknown apps" access is asked
     * for only right before the first package goes to the system installer, so a run whose packages are all refused
     * or already installed shows no installation screen at all (R3).
     *
     * zh-CN: 按顺序安装 [targets], 使用向导的进度对话框, 按相同顺序返回每个目标的结果 (companion P3.5). 缓存中最多同时有 [PACKAGES_IN_CACHE] 个安装包.
     * [showSummary] 为真时最后显示向导的 Snackbar 或汇总对话框. 须以活动的 Context 调用; 在主线程运行. 用户在开始前的询问 (可能不兼容的插件,
     * 缓存空间) 中拒绝时, 全部目标为 [PluginInstallResult.State.CANCELLED]. 与向导不同, "安装未知应用" 权限只在第一个安装包交给系统安装器之前
     * 才询问, 因此安装包全部被拒绝或均已安装时不会出现任何安装界面 (R3).
     */
    suspend fun install(
        context: Context,
        targets: List<PluginInstallTarget>,
        showLauncherIcons: Boolean = true,
        showSummary: Boolean = true,
    ): List<PluginInstallResult> {
        if (targets.isEmpty()) return emptyList()
        return withContext(Dispatchers.Main) {
            val installedAtStart = targets.filter { PackageChangeObserver.isPackageInstalled(context, it.packageName) }
                .mapTo(HashSet()) { it.packageName }
            run(context, targets, showLauncherIcons, installedAtStart, PACKAGES_IN_CACHE, showSummary, askUnknownAppsFirst = false)
        }
    }

    private suspend fun run(
        context: Context,
        targets: List<PluginInstallTarget>,
        showLauncherIcons: Boolean,
        installedAtStart: Set<String>,
        packagesInCache: Int,
        showSummary: Boolean,
        askUnknownAppsFirst: Boolean,
    ): List<PluginInstallResult> {
        if (!confirmCompatibility(context, targets) || !ensureCacheSpace(context, targets, packagesInCache)) {
            return targets.map { PluginInstallResult(it, PluginInstallResult.State.CANCELLED) }
        }

        val viaSystemInstaller = !InstallerPluginHost.isAvailable(context)
        // The wizard asks before any download; other runs ask right before the first installation (see [install]).
        // zh-CN: 插件安装向导在任何下载之前询问; 其他运行在第一次安装之前才询问 (见 [install]).
        if (viaSystemInstaller && askUnknownAppsFirst) ensureUnknownAppsAllowed(context)

        val localCount = targets.count { it.isLocal }
        PluginCenterProcessLogger.i(
            "Plugin install wizard starts: ${targets.size} plugin(s), systemInstaller=$viaSystemInstaller" +
                    (if (localCount > 0) ", local=$localCount." else "."),
        )
        val outcomes = downloadAndInstall(context, targets, viaSystemInstaller, showLauncherIcons, installedAtStart, packagesInCache)
        PluginCenterProcessLogger.i(
            "Plugin install wizard finished: " +
                    "installed=${outcomes.count { it.state == State.INSTALLED }}, " +
                    "failed=${outcomes.count { it.state == State.FAILED }}, " +
                    "cancelled=${targets.size - outcomes.count { it.state != State.CANCELLED }}.",
        )
        val byPackage = outcomes.associateBy { it.target.packageName }
        val ordered = targets.map { target -> byPackage[target.packageName] ?: Outcome(target, State.CANCELLED) }
        if (showSummary) showResult(context, ordered)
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
        targets: List<PluginInstallTarget>,
        viaSystemInstaller: Boolean,
        showLauncherIcons: Boolean,
        installedAtStart: Set<String>,
        packagesInCache: Int,
    ): List<Outcome> = coroutineScope {
        val cancelFlag = AtomicBoolean(false)
        var currentInstall: Job? = null
        val progress = Progress(context, targets.size, viaSystemInstaller, targets.any { it.isLocal }) {
            cancelFlag.set(true)
            currentInstall?.cancel()
        }
        // Both coroutines below run on the main thread, so the list needs no locking.
        // zh-CN: 下方两个协程均运行在主线程, 因此列表无需加锁.
        val outcomes = ArrayList<Outcome>(targets.size)
        val packages = Channel<Ready>(Channel.UNLIMITED)
        // A permit per package in the cache: taken before a package is fetched, given back once its target is done.
        // The wizard downloads without a limit (null).
        // zh-CN: 缓存中每个安装包占一个许可: 获取安装包前取得, 该目标结束后归还. 插件安装向导不限个数 (null).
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
                                is PluginInstallSource.Download -> download(context, index, target, source, cancelFlag, progress, outcomes)
                                is PluginInstallSource.Local -> provide(context, index, target, source, localDir!!, cancelFlag, progress, outcomes)
                            }
                            when (ready) {
                                FetchEnd.Cancelled -> break
                                FetchEnd.Failed -> Unit
                                is FetchEnd.Fetched -> {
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
                    // Packages not installed stay in the package store for the next attempt (plugin-center P1.3).
                    // zh-CN: 未安装的安装包保留在安装包仓库中, 供下次使用 (plugin-center P1.3).
                    if (cancelFlag.get()) continue
                    outcomes += installReady(context, entry, targets.size, progress, showLauncherIcons, installedAtStart) { job -> currentInstall = job }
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

    private suspend fun download(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        source: PluginInstallSource.Download,
        cancelFlag: AtomicBoolean,
        progress: Progress,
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
                    PluginCenterProcessLogger.i("Plugin install wizard package check failed: ${target.packageName}: ${problem.javaClass.simpleName}")
                    outcomes += Outcome(target, State.FAILED, PluginPackageVerifier.describe(context, problem), problem = problem)
                    FetchEnd.Failed
                }
            }
            is PluginInstaller.DownloadResult.Cancelled -> FetchEnd.Cancelled
            is PluginInstaller.DownloadResult.Failure -> {
                PluginCenterProcessLogger.i("Plugin install wizard download failed: ${target.packageName}: ${result.message}")
                outcomes += Outcome(target, State.FAILED, PluginInstaller.describeFailure(context, result, multiline = false), downloadUrl = url)
                FetchEnd.Failed
            }
        }
    }

    /**
     * Gets the package of a local source into [localDir] and checks it (T6, R3): a package that fails never reaches an
     * installer, and its file is gone.
     * zh-CN: 把本地来源的安装包取到 [localDir] 并检查 (T6, R3): 未通过的安装包不会交给任何安装器, 其文件已删除.
     */
    private suspend fun provide(
        context: Context,
        index: Int,
        target: PluginInstallTarget,
        source: PluginInstallSource.Local,
        localDir: File,
        cancelFlag: AtomicBoolean,
        progress: Progress,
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
            PluginCenterProcessLogger.i("Plugin install wizard local package failed: ${target.packageName}: ${acquired.javaClass.simpleName}")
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
     * Installs one checked package unless the device already has what the target asks for, and keeps the package store
     * and the launcher icon setting in step.
     * zh-CN: 安装一个已检查的安装包 (设备上已满足目标时不安装), 并同步安装包仓库与启动器图标设置.
     */
    private suspend fun installReady(
        context: Context,
        entry: Ready,
        total: Int,
        progress: Progress,
        showLauncherIcons: Boolean,
        installedAtStart: Set<String>,
        onJob: (Job) -> Unit,
    ): Outcome {
        val target = entry.target
        // 3-Setup Installer can become available during this batch.
        val currentViaSystemInstaller = !InstallerPluginHost.isAvailable(context)
        if (currentViaSystemInstaller) ensureUnknownAppsAllowed(context)
        progress.onInstallStarted(entry.index, target, currentViaSystemInstaller)
        PluginCenterProcessLogger.i("Plugin install wizard installs ${target.packageName} (${entry.index + 1}/$total).")
        val installedVersion = installedVersionCode(context, target.packageName)
        val installedBeforeAttempt = installedVersion != null
        // The wizard counts any installed package as done; an update target installs over a lower version (companion P3.5).
        // zh-CN: 插件安装向导把已安装的同名包视为完成; 更新目标会覆盖更低的版本 (companion P3.5).
        val satisfiedBeforeAttempt = target.isSatisfiedBy(installedVersion)
        val store = PluginPackageStores.store(context)
        entry.key?.let { store.markInUse(it) }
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
     * Installs one download. On the system installer path the wizard also watches its own screen:
     * once the user is back from the installer and the package has not landed shortly after, the
     * installation counts as not confirmed instead of waiting for the broadcast timeout.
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
                is PluginInstallWizardInstallAwaiter.Result.Success -> Outcome(entry.target, State.INSTALLED)
                is PluginInstallWizardInstallAwaiter.Result.Failure -> Outcome(entry.target, State.FAILED, result.detail)
            }
        } catch (e: CancellationException) {
            ensureActive()
            when {
                notConfirmed -> Outcome(entry.target, State.FAILED, context.getString(R.string.text_plugin_install_wizard_install_not_confirmed))
                else -> Outcome(entry.target, State.CANCELLED)
            }
        } finally {
            watcher?.cancel()
        }
    }

    /** [ordered] has one outcome per target, in the order of the targets. zh-CN: [ordered] 按目标顺序, 每个目标一个结果. */
    private suspend fun showResult(context: Context, ordered: List<Outcome>) {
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
            failed.map { it.target.title },
        )?.let { failed[it] } ?: return
        val url = target.downloadUrl ?: return
        val method = chooseIndex(context, target.target.title, PluginInstaller.alternativeDownloadLabels(context))
            ?.let { PluginInstaller.AlternativeDownload.entries[it] } ?: return
        PluginCenterProcessLogger.i("Plugin install wizard alternative download: ${target.target.packageName}: $method.")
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

    /**
     * The single progress dialog of a run: one line for the download, one for the installation and,
     * on the system installer path, a hint to confirm there. The bar follows the current download,
     * then the number of finished installations once every download is done.
     */
    private class Progress(
        private val context: Context,
        private val total: Int,
        private var viaSystemInstaller: Boolean,
        /** Some packages come from a local source, so the end of fetching is not only about downloads. */
        private val hasLocalPackages: Boolean,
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

        /** "Downloading" or, for a local source, "Reading". zh-CN: "正在下载", 本地来源为 "正在读取". */
        private var fetchLabelRes = R.string.text_plugin_install_wizard_downloading_with_progress
        private var fetchIndex = -1

        fun onFetchStarted(index: Int, target: PluginInstallTarget) {
            fetchIndex = index
            fetchLabelRes = if (target.isLocal) R.string.text_plugin_install_wizard_reading_with_progress else R.string.text_plugin_install_wizard_downloading_with_progress
            downloadLine = "${context.getString(fetchLabelRes, index + 1, total)}: ${target.title}"
            retryLine = null
            verifying = false
            render()
            dialog.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
            dialog.setProgress(0)
        }

        /**
         * Progress of a local provider, which may report from any thread: the latest value is posted to the main thread,
         * at most one post pending at a time.
         * zh-CN: 本地提供方的进度, 可能来自任意线程: 把最新值投递到主线程, 同一时间至多一个待处理的投递.
         */
        fun postingLocalProgress(index: Int, target: PluginInstallTarget): (Long, Long) -> Unit {
            val handler = Handler(Looper.getMainLooper())
            val done = AtomicLong()
            val size = AtomicLong(-1L)
            val pending = AtomicBoolean(false)
            return { bytes, all ->
                done.set(bytes)
                size.set(all)
                if (pending.compareAndSet(false, true)) {
                    handler.post {
                        pending.set(false)
                        if (fetchIndex == index) onDownloadProgress(index, target, done.get(), size.get())
                    }
                }
            }
        }

        /** A package found in the package store is being checked (D12). zh-CN: 正在检查安装包仓库中找到的安装包 (D12). */
        fun onVerifying(index: Int, target: PluginInstallTarget, checked: Long, size: Long) {
            if (downloadsFinished) return
            if (!verifying) {
                verifying = true
                downloadLine = "${context.getString(R.string.text_plugin_install_wizard_verifying_with_progress, index + 1, total)}: ${target.title}"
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
        fun onDownloadProgress(index: Int, target: PluginInstallTarget, bytes: Long, size: Long) {
            if (downloadsFinished) return
            if (verifying) {
                verifying = false
                downloadLine = "${context.getString(fetchLabelRes, index + 1, total)}: ${target.title}"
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
            downloadLine = context.getString(
                if (hasLocalPackages) R.string.text_plugin_install_wizard_packages_ready else R.string.text_plugin_install_wizard_downloads_finished,
            )
            render()
        }

        fun onInstallStarted(index: Int, target: PluginInstallTarget, usesSystemInstaller: Boolean) {
            viaSystemInstaller = usesSystemInstaller
            installing = true
            installLine = "${context.getString(R.string.text_plugin_install_wizard_installing_with_progress, index + 1, total)}: ${target.title}"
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
