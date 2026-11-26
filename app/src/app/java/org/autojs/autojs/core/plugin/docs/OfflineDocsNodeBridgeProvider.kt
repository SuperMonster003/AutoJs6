package org.autojs.autojs.core.plugin.docs

import android.content.Context
import android.content.res.AssetManager
import org.autojs.autojs.engine.NodeBridgeDocsCatalog
import org.autojs.autojs.engine.NodeBridgeOfflineDocs
import java.io.InputStream

/**
 * The Offline Documentation plugin for the Node bridge of the host ([NodeBridgeOfflineDocs], docs/inrt-slim/ROADMAP.md
 * P6.22, D52): the state the documentation UI sees and the verified assets of the trusted plugin. Registered by
 * `FlavorRegistrations`.
 * zh-CN: 宿主 Node 桥所用的离线文档插件 ([NodeBridgeOfflineDocs], docs/inrt-slim/ROADMAP.md P6.22, D52): 文档界面所见的状态,
 * 以及受信任插件的已校验资产. 由 `FlavorRegistrations` 登记.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object OfflineDocsNodeBridgeProvider : NodeBridgeOfflineDocs.Delegate {

    override fun state(context: Context): NodeBridgeOfflineDocs.State {
        val state = OfflineDocsPluginStateMonitor.current(context.applicationContext)
        return NodeBridgeOfflineDocs.State(
            status = status(state.status),
            packageName = state.packageName,
            packageVersionCode = state.packageVersionCode,
            contentVersion = state.contentVersion,
            errorCode = state.errorCode?.name,
        )
    }

    override fun isAvailable(context: Context): Boolean = OfflineDocsPluginHost.isAvailable(context.applicationContext)

    /**
     * The plugin the host trusts right now, as seen by the same monitor the documentation UI uses.
     * While the monitor's first inspection is still running, the plugin is loaded (and verified)
     * synchronously on the bridge thread instead of answering `available: false` too early.
     * zh-CN: 宿主当前信任的插件, 与文档界面使用同一个监视器. 监视器的首次检查仍在进行时, 在桥线程上同步加载 (并校验) 插件,
     * 而不是过早回答 `available: false`.
     */
    override fun source(context: Context): NodeBridgeDocsCatalog.Source? {
        val appContext = context.applicationContext
        val plugin = OfflineDocsPluginStateMonitor.loadedPlugin(appContext)
            ?: OfflineDocsPluginStateMonitor.current(appContext)
                .takeIf { it.status == OfflineDocsPluginStateMonitor.Status.LOADING }
                ?.let { runCatching { OfflineDocsPluginHost.load(appContext) }.getOrNull() }
            ?: return null
        return DocsSource(plugin)
    }

    /** The status of the bridge for [status] of the monitor. zh-CN: 监视器状态 [status] 对应的桥状态. */
    fun status(status: OfflineDocsPluginStateMonitor.Status): NodeBridgeOfflineDocs.Status = when (status) {
        OfflineDocsPluginStateMonitor.Status.LOADING -> NodeBridgeOfflineDocs.Status.LOADING
        OfflineDocsPluginStateMonitor.Status.AVAILABLE -> NodeBridgeOfflineDocs.Status.AVAILABLE
        OfflineDocsPluginStateMonitor.Status.NOT_INSTALLED -> NodeBridgeOfflineDocs.Status.NOT_INSTALLED
        OfflineDocsPluginStateMonitor.Status.DISABLED -> NodeBridgeOfflineDocs.Status.DISABLED
        OfflineDocsPluginStateMonitor.Status.INELIGIBLE -> NodeBridgeOfflineDocs.Status.INELIGIBLE
    }

    private class DocsSource(private val plugin: OfflineDocsPluginHost.LoadedPlugin) : NodeBridgeDocsCatalog.Source {

        override val packageName: String
            get() = plugin.candidate.serviceInfo.packageName

        override val contentVersion: String
            get() = plugin.candidate.contentVersion

        override val contractVersion: Int
            get() = plugin.candidate.contractVersion

        override val entryPoint: String
            get() = plugin.candidate.entryPoint

        override val fileCount: Long
            get() = plugin.candidate.fileCount

        override val totalBytes: Long
            get() = plugin.candidate.totalBytes

        override val assetPaths: Set<String>
            get() = plugin.verifiedAssetPaths

        override fun open(relativePath: String): InputStream? = runCatching {
            plugin.assetManager.open("${plugin.candidate.assetRoot}/$relativePath", AssetManager.ACCESS_STREAMING)
        }.getOrNull()
    }

}
