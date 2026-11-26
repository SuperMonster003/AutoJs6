package org.autojs.autojs.core.plugin.explorer

import android.content.Context
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRemoteFailure
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveUserMessage
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.explorer.api.ExplorerActionPluginActions
import org.autojs.plugin.explorer.api.ExplorerArchiveOpenKeys
import org.autojs.plugin.explorer.api.ExplorerArchiveOpenValues
import org.autojs.plugin.explorer.api.IExplorerActionPlugin
import org.autojs.plugin.explorer.api.IExplorerArchiveSession
import java.io.Closeable

object ExplorerActionPluginHost {

    const val ACTION_EXPLORER_ACTION = ExplorerActionPluginActions.EXPLORER_ACTION

    private val host = AidlPluginHost(
        action = ACTION_EXPLORER_ACTION,
        tag = "ExplorerActionPluginHost",
        moduleLabel = "Explorer Action plugin",
        proxyFactory = { binder -> IExplorerActionPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> proxy.getInfo() },
    )

    suspend fun discover(context: Context, packageName: String? = null) = host.discover(context, packageName)

    suspend fun probe(context: Context, packageName: String): PluginInfo = host.probe(context, packageName)

    suspend fun getActionCatalog(
        context: Context,
        target: AidlPluginHost.Discovered,
    ): Bundle = host.call(context, target) { proxy -> proxy.getActionCatalog() }

    suspend fun getHostFileInfo(
        context: Context,
        target: AidlPluginHost.Discovered,
        source: ParcelFileDescriptor,
        request: Bundle,
    ): Bundle = host.call(
        context = context,
        target = target,
        retryOnRemoteException = false,
    ) { proxy ->
        requireNotNull(proxy.getHostFileInfo(source, request)) {
            "Explorer Action plugin returned no host file information"
        }
    }

    suspend fun openArchive(
        context: Context,
        target: AidlPluginHost.Discovered,
        source: ParcelFileDescriptor,
        request: Bundle,
        protocolVersion: Int,
    ): AidlPluginHost.LeasedCall<IExplorerArchiveSession> =
        host.callWithDedicatedBindingLease(context, target, retryOnRemoteException = false) { proxy ->
            if (protocolVersion < 11) {
                requireNotNull(proxy.openArchive(source, request)) {
                    "Explorer Action plugin returned no archive session"
                }
            } else {
                val result = requireNotNull(proxy.openArchiveV11(source, request)) {
                    "Explorer Action plugin returned no archive-open result"
                }
                val errorCode = result.getInt(
                    ExplorerArchiveOpenKeys.ERROR_CODE,
                    ExplorerArchiveOpenValues.ERROR_UNRECOVERABLE,
                )
                val sessionBinder = result.getBinder(ExplorerArchiveOpenKeys.SESSION_BINDER)
                if (errorCode == ExplorerArchiveOpenValues.ERROR_NONE && sessionBinder != null) {
                    requireNotNull(IExplorerArchiveSession.Stub.asInterface(sessionBinder)) {
                        "Explorer Action plugin returned an invalid archive session"
                    }
                } else {
                    check(sessionBinder == null) {
                        "Explorer Action plugin returned both a session and an archive-open error"
                    }
                    val pluginMessage = result.getString(ExplorerArchiveOpenKeys.ERROR_MESSAGE)
                        ?.takeIf(String::isNotBlank)
                    throw ExplorerArchiveOpenRemoteFailure(
                        errorCode = errorCode,
                        message = pluginMessage ?: "Explorer Action plugin could not open the archive",
                        pluginMessage = pluginMessage,
                        userMessage = ExplorerArchiveUserMessage.sanitize(
                            result.getString(ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE),
                        ),
                    )
                }
            }
        }
}

// The boundary lives outside ExplorerActionPluginHost so that it does not initialize the object (its pooled host needs the
// main Looper) and JVM tests reach the same code.
// zh-CN: 边界放在 ExplorerActionPluginHost 之外, 不触发对象初始化 (其池化宿主需要主线程 Looper), JVM 测试走同一段代码.

/**
 * The boundary of an archive opening that runs [ExplorerActionPluginHost.openArchive] (ExplorerActionRegistry, docs/memory/ROADMAP.md appendix C Q59):
 * leaving the archive view while it opens cancels the opening job, and an archive session the plugin still opens would be
 * dropped with the plugin session open and its dedicated binding bound. Such a session is closed instead, which closes the
 * plugin session, the binding lease and the volume source.
 * zh-CN: 运行 [ExplorerActionPluginHost.openArchive] 的压缩包打开过程的边界 (ExplorerActionRegistry, docs/memory/ROADMAP.md 附录 C Q59): 打开期间离开压缩包视图会取消打开任务,
 * 插件仍然打开的压缩包会话会被丢弃, 插件会话保持打开, 专用绑定保持绑定. 这样的会话改为直接关闭, 插件会话, 绑定租约与分卷源随之关闭.
 */
internal suspend fun <S : Closeable> openingExplorerArchiveSession(open: suspend CoroutineScope.() -> S): S =
    AidlPluginHost.withContextAbandoningLate(Dispatchers.IO, { late -> late.close() }, open)
