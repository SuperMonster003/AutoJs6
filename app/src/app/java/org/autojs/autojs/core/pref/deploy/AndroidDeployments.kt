package org.autojs.autojs.core.pref.deploy

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.editor.AceEditorPluginHost
import org.autojs.autojs.core.plugin.installer.PackageChangeObserver
import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.archive.ImportEnvironment
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFont
import org.autojs.autojs.ui.edit.editor.ace.AceEditorFontManager
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadEvent
import org.autojs.autojs.util.EnvironmentUtils
import org.autojs.autojs.util.WorkingDirectoryPathPolicy
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The device side of the deployment items (docs/settings/ROADMAP.md T18) and the environment probe of an import (T8):
 * the working directory resolved like `WorkingDirectoryUtils`, the storage access of `AllFilesAccessPermission`, the
 * Ace editor plugin of `AceEditorPluginHost`, the editor fonts of `AceEditorFontManager` (bundled ones or downloaded
 * through its catalog and downloader), and the plugins of plugin directories through the plugin center
 * ([AndroidPluginDeployer], D29 / T27). Call [environment] off the main thread.
 *
 * zh-CN: 部署项的设备部分 (ROADMAP T18) 与导入的环境探测 (T8): 工作目录按 `WorkingDirectoryUtils` 的方式解析, 存储权限取
 * `AllFilesAccessPermission`, Ace 编辑器插件取 `AceEditorPluginHost`, 编辑器字体取 `AceEditorFontManager` (内置字体, 或经其字体目录与
 * 下载器下载), 插件目录对应的插件经插件中心处理 ([AndroidPluginDeployer], D29 / T27). [environment] 在主线程之外调用.
 */
class AndroidDeployments(context: Context) : DeploymentItems.Device {

    private val context = context.applicationContext

    override fun directory(stored: String): File = File(WorkingDirectoryPathPolicy.resolveStored(stored, EnvironmentUtils.externalStoragePath))

    override fun hasStorageAccess(): Boolean = AllFilesAccessPermission(context).has()

    override fun hasAceEditorPlugin(): Boolean = AceEditorPluginHost.isAvailable(context)

    override val fonts: EditorFontInstaller = AndroidEditorFontInstaller(this.context)

    override val plugins: PluginDeployer = AndroidPluginDeployer(this.context)

    /**
     * What an import plan needs to know about this device (T8): the installed packages, the Ace editor plugin, and
     * whether a deployment is satisfied already (the directory exists, the font is bundled or downloaded, the official
     * plugin is installed and enabled).
     * zh-CN: 导入计划需要的本机情况 (T8): 已安装的包, Ace 编辑器插件, 以及某项部署是否已满足 (目录存在, 字体为内置或已下载, 官方插件已安装
     * 且已启用).
     */
    fun environment(): ImportEnvironment = ImportEnvironment(installedPackages(), hasAceEditorPlugin()) { kind, value ->
        val text = value as? String
        text != null && when (kind) {
            DeploymentKind.CREATE_DIRECTORY -> directory(text).isDirectory
            DeploymentKind.DOWNLOAD_EDITOR_FONT -> fonts.isInstalled(text)
            DeploymentKind.INSTALL_PLUGIN, DeploymentKind.ENABLE_PLUGIN -> plugins.stateOf(text) == PluginStates.State.ENABLED
        }
    }

    private fun installedPackages(): Set<String> {
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledPackages(0)
        }
        return packages.mapTo(HashSet()) { it.packageName }
    }
}

/**
 * Editor fonts through `AceEditorFontManager`: a font is installed when it is bundled ([AceEditorFont]) or downloaded;
 * [install] takes the font of the active catalog (refreshing it once when the font is missing) and downloads it.
 * zh-CN: 经 `AceEditorFontManager` 管理编辑器字体: 内置字体 ([AceEditorFont]) 或已下载即为已安装; [install] 从当前字体目录取得字体
 * (缺少时刷新一次目录) 并下载.
 */
class AndroidEditorFontInstaller(private val context: Context) : EditorFontInstaller {

    private val manager by lazy { AceEditorFontManager.get(context) }

    override fun isInstalled(fontId: String): Boolean =
        AceEditorFont.entries.any { it.preferenceValue == fontId } || manager.store.installedFont(fontId) != null

    override fun displayName(fontId: String): String = runCatching { manager.displayName(fontId, context) }.getOrDefault(fontId)

    override suspend fun install(fontId: String, progress: (Float?) -> Unit) {
        val font = manager.catalog()?.find(fontId) ?: refreshedCatalogFont(fontId)
            ?: throw DeploymentException(DeploymentException.Reason.UNAVAILABLE, "The font catalog has no $fontId")
        suspendCancellableCoroutine { continuation ->
            val subscription = try {
                manager.download(fontId, font.artifact.sha256) { event ->
                    when (event) {
                        is FontDownloadEvent.Queued -> progress(null)
                        is FontDownloadEvent.Progress -> progress(if (event.totalBytes > 0) event.bytesDownloaded.toFloat() / event.totalBytes else null)
                        is FontDownloadEvent.Success -> if (continuation.isActive) continuation.resume(Unit)
                        is FontDownloadEvent.Cancelled -> if (continuation.isActive) {
                            continuation.resumeWithException(DeploymentException(DeploymentException.Reason.CANCELLED, "The download of $fontId was cancelled"))
                        }
                        is FontDownloadEvent.Failure -> if (continuation.isActive) {
                            val error = event.error
                            continuation.resumeWithException(DeploymentException(DeploymentException.Reason.NETWORK, error.message ?: error.javaClass.simpleName, error))
                        }
                    }
                }
            } catch (e: Exception) {
                continuation.resumeWithException(DeploymentException(DeploymentException.Reason.UNAVAILABLE, e.message ?: e.javaClass.simpleName, e))
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation { subscription.cancel() }
        }
    }

    private suspend fun refreshedCatalogFont(fontId: String) = suspendCancellableCoroutine { continuation ->
        val subscription = manager.refreshAsync { result -> if (continuation.isActive) continuation.resume(result.getOrNull()?.find(fontId)) }
        continuation.invokeOnCancellation { subscription.cancel() }
    }
}

/**
 * The plugins of plugin directories through the plugin center (D29 / T27, P16.5): the state reuses the plugin center's
 * checks (the package through `PackageChangeObserver`, the official signature of `PluginTrustManager`, the enable switch
 * of `PluginEnableStore` with the default of `PluginDefaultEnabledPolicy`); [deploy] opens `PluginCenterActivity`
 * searching the package name, where the user installs or enables the plugin through the existing flow (download, system
 * installer, authorization), and polls `PackageManager` and the switch until the plugin is enabled; the user leaving the
 * plugin center before that (every instance it opened destroyed, or none opened within [OPEN_TIMEOUT_MILLIS]) gives the
 * item up. [label] is the installed app label, else the title of the cached official index, else the package name;
 * call it off the main thread.
 *
 * zh-CN: 经插件中心处理插件目录对应的插件 (D29 / T27, P16.5): 状态复用插件中心的判定 (包经 `PackageChangeObserver`, 官方签名取
 * `PluginTrustManager`, 启用开关取 `PluginEnableStore`, 缺省值取 `PluginDefaultEnabledPolicy`); [deploy] 以包名为搜索词打开
 * `PluginCenterActivity`, 由用户按现有流程 (下载, 系统安装器, 授权) 安装或启用插件, 并轮询 `PackageManager` 与开关直到插件已启用;
 * 在此之前用户离开插件中心 (打开的实例全部销毁, 或 [OPEN_TIMEOUT_MILLIS] 内未打开) 即放弃该项. [label] 依次取已安装应用的名称,
 * 官方索引缓存中的标题, 包名; 在主线程之外调用.
 */
class AndroidPluginDeployer(context: Context) : PluginDeployer {

    private val context = context.applicationContext

    private val indexTitles: Map<String, String> by lazy {
        runCatching {
            runBlocking { PluginIndexRepository().getCachedIndex(context, setOf(PluginIndexSource.OFFICIAL)) }
                .filter { it.title.isNotBlank() }
                .associate { it.packageName to it.title }
        }.getOrDefault(emptyMap())
    }

    override fun stateOf(packageName: String): PluginStates.State {
        if (!PackageChangeObserver.isPackageInstalled(context, packageName)) return PluginStates.State.NOT_INSTALLED
        val trust = runCatching { PluginTrustManager.resolveTrustInfo(context, packageName) }.getOrNull()
        if (trust == null || !trust.isOfficial) return PluginStates.State.UNOFFICIAL
        // With the official signature every engine is enabled by default; a saved switch wins, as in the plugin center.
        val enabledByDefault = PluginDefaultEnabledPolicy.isEnabledByDefault(null, trust.authorizedState)
        return if (PluginEnableStore.isEnabled(context, packageName, enabledByDefault)) PluginStates.State.ENABLED else PluginStates.State.DISABLED
    }

    override fun label(packageName: String): String = installedLabel(packageName) ?: indexTitles[packageName] ?: packageName

    override suspend fun deploy(packageName: String, progress: (Float?) -> Unit) {
        progress(null)
        val application = context as? Application
            ?: throw DeploymentException(DeploymentException.Reason.UNAVAILABLE, "No application to open the plugin center from")
        val watch = PluginCenterWatch()
        application.registerActivityLifecycleCallbacks(watch)
        try {
            withContext(Dispatchers.Main) { PluginCenterActivity.launch(context, PluginIndexSource.OFFICIAL, packageName) }
            val launched = SystemClock.elapsedRealtime()
            while (true) {
                if (withContext(Dispatchers.IO) { stateOf(packageName) } == PluginStates.State.ENABLED) return
                if (watch.left) return
                if (!watch.opened && SystemClock.elapsedRealtime() - launched > OPEN_TIMEOUT_MILLIS) return
                delay(POLL_INTERVAL_MILLIS)
            }
        } finally {
            application.unregisterActivityLifecycleCallbacks(watch)
        }
    }

    private fun installedLabel(packageName: String): String? = runCatching {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            manager.getApplicationInfo(packageName, 0)
        }
        manager.getApplicationLabel(info).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * The plugin center instances created while a deployment waits: [left] once all of them are destroyed (a
     * configuration change does not count). Lifecycle callbacks run on the main thread.
     * zh-CN: 部署等待期间创建的插件中心实例: 全部销毁 (配置变更不算) 后 [left] 为 true. 生命周期回调在主线程运行.
     */
    private class PluginCenterWatch : Application.ActivityLifecycleCallbacks {

        private val open = HashSet<Activity>()

        @Volatile
        var opened = false
            private set

        @Volatile
        var left = false
            private set

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity !is PluginCenterActivity) return
            open.add(activity)
            opened = true
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (activity !is PluginCenterActivity || !open.remove(activity)) return
            if (open.isEmpty() && !activity.isChangingConfigurations) left = true
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }

    private companion object {

        const val POLL_INTERVAL_MILLIS = 500L

        /** No plugin center within this time: it could not be opened, the item is given up. */
        const val OPEN_TIMEOUT_MILLIS = 10_000L
    }
}
