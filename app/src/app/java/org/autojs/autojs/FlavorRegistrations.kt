package org.autojs.autojs

import android.app.Application
import android.content.Context
import android.util.Log
import org.autojs.autojs.apkbuilder.ApkBuilder
import org.autojs.autojs.apkbuilder.template.RemoteApkBuildBackend
import org.autojs.autojs.core.debug.DebugCoreHooks
import org.autojs.autojs.core.debug.DebugHooks
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.agent.ThreeStoveAgentConnectionOwner
import org.autojs.autojs.core.plugin.center.PluginCenterServiceHosts
import org.autojs.autojs.core.plugin.center.PluginLauncherIconController
import org.autojs.autojs.core.plugin.compile.HostCompileSupport
import org.autojs.autojs.core.plugin.docs.OfflineDocsNodeBridgeProvider
import org.autojs.autojs.core.plugin.explorer.ExplorerActionPluginHost
import org.autojs.autojs.core.plugin.explorer.output.ExplorerActionOutputCoordinator
import org.autojs.autojs.core.plugin.terminal.TerminalLegacyCleanup
import org.autojs.autojs.core.pref.archive.AndroidSettingsAutoBackup
import org.autojs.autojs.core.pref.data.SettingsDataCapture
import org.autojs.autojs.engine.NodeBridgeOfflineDocs
import org.autojs.autojs.engine.compile.CompileSupport
import org.autojs.autojs.engine.AppHostEngines
import org.autojs.autojs.engine.HostEngines
import org.autojs.autojs.engine.HostNodeBridgePluginModules
import org.autojs.autojs.engine.NodeBridgePluginModules
import org.autojs.autojs.external.shortcut.ShortcutBackupRepository
import org.autojs.autojs.model.explorer.ExplorerRefreshNotifier
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.runtime.ScriptRuntimeHostServices
import org.autojs.autojs.runtime.api.ActivityShortForms
import org.autojs.autojs.runtime.api.HostActivityShortForms
import org.autojs.autojs.runtime.api.gallery.GalleryService
import org.autojs.autojs.runtime.api.installer.InstallerService
import org.autojs.autojs.runtime.api.modules.HostScriptPluginBackends
import org.autojs.autojs.runtime.api.modules.ScriptPluginBackends
import org.autojs.autojs.runtime.api.terminal.TerminalService
import org.autojs.plugin.common.api.PluginInfo

/**
 * Start-up registrations of the app flavor (docs/inrt-slim/ROADMAP.md S2): the shared source set defines the registration
 * points and keeps the packaged application's behavior as their default, the app flavor puts the host implementations in.
 * [App] calls [install] in every process before anything else, so scripts never see the defaults in the host. The inrt
 * copy of this object does nothing; the signatures of the two copies match.
 * zh-CN: app 风味的启动注册 (docs/inrt-slim/ROADMAP.md S2): 共用源集定义注册点并以打包应用的行为为默认值, app 风味放入宿主实现.
 * [App] 在每个进程中最先调用 [install], 因此宿主中的脚本不会看到默认值. 本对象的 inrt 副本什么也不做; 两个副本的签名一致.
 */
object FlavorRegistrations {

    @JvmStatic
    fun install(@Suppress("UNUSED_PARAMETER") application: Application) {
        HostUi.register(AppHostUi)
        HostEngines.register(AppHostEngines)
        ActivityShortForms.register(HostActivityShortForms)
        ApkBuilder.registerRemoteBuildBackend(RemoteApkBuildBackend)
        CompileSupport.register(HostCompileSupport)
        // The debug core of 3-Probe Debugger and the editor (inrt-slim P6.19, D48). zh-CN: 3-Probe Debugger 与编辑器的调试核心 (inrt-slim P6.19, D48).
        DebugHooks.register(DebugCoreHooks)
        SettingsDataCapture.registerShortcutReader { context ->
            val repository = ShortcutBackupRepository.get(context)
            // The page reconciles with the pinned shortcuts first, which needs the device unlocked.
            // zh-CN: 页面先与已固定的快捷方式核对, 这需要设备已解锁.
            runCatching { repository.reconcile() }.getOrElse { repository.read() }
        }
        // The file manager (inrt-slim P6.14, D36). zh-CN: 文件管理器 (inrt-slim P6.14, D36).
        ExplorerRefreshNotifier.register { Explorers.workspace().refreshAll() }
        PluginCenterServiceHosts.register(ExplorerActionPluginHost.ACTION_EXPLORER_ACTION, ExplorerActionServiceHost)
        // The services of installer / gallery / terminal that each script runtime creates and closes (inrt-slim D62).
        // zh-CN: 每个脚本运行时创建并关闭的 installer / gallery / terminal 服务 (inrt-slim D62).
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.INSTALLER) { context, runtime -> InstallerService(context, runtime) }
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.GALLERY) { context, runtime -> GalleryService(context, runtime) }
        ScriptRuntimeHostServices.register(ScriptRuntimeHostServices.Slot.TERMINAL) { context, runtime -> TerminalService(context, runtime) }
        // The Node / Bun bridge modules of the AutoJs6-only plugins (inrt-slim P6.24, D56).
        // zh-CN: AutoJs6 专用插件的 Node / Bun 桥模块 (inrt-slim P6.24, D56).
        NodeBridgePluginModules.register(HostNodeBridgePluginModules)
        // The plugin parts of the Rhino modules that packaged apps can partly use (inrt-slim P6.26, D55).
        // zh-CN: 打包应用中也能部分使用的 Rhino 模块的插件部分 (inrt-slim P6.26, D55).
        ScriptPluginBackends.register(HostScriptPluginBackends)
        // The Offline Documentation plugin of the Node bridge (inrt-slim P6.22, D52). zh-CN: Node 桥所用的离线文档插件 (inrt-slim P6.22, D52).
        NodeBridgeOfflineDocs.register(OfflineDocsNodeBridgeProvider)
    }

    /**
     * The main process start-up of the host pages, run by [App] before any activity draws: the launcher icons of the
     * plugins (inrt-slim P6.15, D35) and the connection of the 3-Stove Agent plugin (P6.26, D55).
     * zh-CN: 宿主页面在主进程中的启动工作, 由 [App] 在任何 Activity 绘制之前运行: 插件的启动器图标 (inrt-slim P6.15, D35) 与 3-Stove Agent 插件的连接
     * (P6.26, D55).
     */
    @JvmStatic
    fun initializeMainProcess(application: Application) {
        PluginLauncherIconController.initialize(application)
        // The connection of the 3-Stove Agent plugin (inrt-slim P6.26, D55). zh-CN: 3-Stove Agent 插件的连接 (inrt-slim P6.26, D55).
        ThreeStoveAgentConnectionOwner.get(application).refresh()
    }

    /**
     * The start-up maintenance of the host, run by [App] in the main process once the application is set up.
     * zh-CN: 宿主的启动维护, 由 [App] 在应用初始化完成后于主进程中运行.
     */
    @JvmStatic
    fun scheduleMaintenance(application: Application) {
        runCatching { ExplorerActionOutputCoordinator.recover(application) }
            .onFailure { Log.w(TAG, "Failed to recover Explorer Action output transactions.", it) }
        // The automatic settings backups (inrt-slim P6.17, D46). zh-CN: 设置自动备份 (inrt-slim P6.17, D46).
        runCatching { AndroidSettingsAutoBackup.start(application) }
            .onFailure { Log.w(TAG, "Failed to start the automatic settings backups.", it) }
        // The cleanup of the terminal files left by AutoJs6 versions with the built-in terminal (inrt-slim P6.25, D63).
        // zh-CN: 清理内置终端时期的 AutoJs6 版本留下的终端文件 (inrt-slim P6.25, D63).
        runCatching { TerminalLegacyCleanup.schedule(application) }
            .onFailure { Log.w(TAG, "Failed to schedule the legacy terminal cleanup.", it) }
    }

    private const val TAG = "FlavorRegistrations"

    private object ExplorerActionServiceHost : PluginCenterServiceHosts.Host {

        override suspend fun discover(context: Context, packageName: String?): List<AidlPluginHost.Discovered> =
            ExplorerActionPluginHost.discover(context, packageName)

        override suspend fun probe(context: Context, packageName: String): PluginInfo =
            ExplorerActionPluginHost.probe(context, packageName)

    }

}
