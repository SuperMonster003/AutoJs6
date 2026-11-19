package org.autojs.autojs.core.plugin.xlsx

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.autojs.autojs.core.plugin.PluginDiscoveryCache
import org.autojs.autojs.external.fileprovider.AppFileProvider
import org.autojs.plugin.xlsx.api.XlsxContract
import java.util.concurrent.ConcurrentHashMap

/**
 * Whether a 3-Tally Sheet package serves ods files, for the file manager (3-Tally Sheet roadmap P7.5 / P12.3, D234). The
 * capability is `xlsxFormatsRead` of the plugin info, which needs a binding; the file manager decides on the main thread, so
 * the peer is remembered whenever the host negotiates with the package ([XlsxPluginHost] on every opener, and [refresh]
 * from the file manager's action refresh), keyed by the installed package identity so an update or downgrade forgets it.
 * Without a remembered peer the viewer declaration decides alone: a plugin that reads ods also lets its viewer accept the ods
 * MIME (plugin P7.5), plugin 1.0.0 does neither.
 * zh-CN: 供文件管理器判断 3-Tally Sheet 包是否支持 ods 文件 (3-Tally Sheet 路线图 P7.5 / P12.3, D234). 该能力是插件信息中的 `xlsxFormatsRead`, 读取需要绑定;
 * 文件管理器在主线程上判断, 所以宿主每次与该包协商时都记下对端 ([XlsxPluginHost] 的每个打开方法, 以及文件管理器动作刷新时的 [refresh]), 以已安装包的标识
 * 为键, 升级或降级后自动失效. 没有记下的对端时只看查看器声明: 读取 ods 的插件也让查看器接受 ods 的 MIME (插件 P7.5), 插件 1.0.0 两者都没有.
 */
object XlsxOdsSupport {

    const val MIME_ODS = "application/vnd.oasis.opendocument.spreadsheet"

    private class Remembered(val identity: PluginDiscoveryCache.PackageIdentity, val peer: XlsxPeer)

    private val peers = ConcurrentHashMap<String, Remembered>()

    /** Remembers [peer] negotiated with [packageName]. zh-CN: 记下与 [packageName] 协商得到的 [peer]. */
    fun remember(context: Context, packageName: String, peer: XlsxPeer) {
        val identity = PluginDiscoveryCache.installedPackageIdentity(context, packageName) ?: return
        peers[packageName] = Remembered(identity, peer)
    }

    /**
     * Reads the capabilities of [packageName] once more (a binding, so off the main thread) and remembers its peer.
     * zh-CN: 重新读取 [packageName] 的能力 (需要绑定, 不在主线程调用) 并记下其对端.
     */
    suspend fun refresh(context: Context, packageName: String) {
        val discovered = runCatching { XlsxPluginHost.discover(context, packageName) }.getOrNull().orEmpty()
        val info = discovered.firstNotNullOfOrNull { it.pluginInfo } ?: return
        remember(context, packageName, XlsxPluginHost.peerOf(info.capabilities))
    }

    /** The remembered peer of [packageName] while the package is unchanged. zh-CN: 包未变化时记下的 [packageName] 对端. */
    fun remembered(context: Context, packageName: String): XlsxPeer? {
        val entry = peers[packageName] ?: return null
        if (PluginDiscoveryCache.installedPackageIdentity(context, packageName) == entry.identity) return entry.peer
        peers.remove(packageName, entry)
        return null
    }

    /** Whether [packageName] serves ods files now (see the class). zh-CN: [packageName] 当前是否支持 ods 文件 (见类说明). */
    fun declared(context: Context, packageName: String): Boolean =
        decide(viewerAccepts(context, packageName), remembered(context, packageName))

    /**
     * The decision of [declared]: the viewer must accept the ods MIME, and a known peer must read ods with contract version 2.
     * zh-CN: [declared] 的判断: 查看器必须接受 ods 的 MIME, 已知对端还必须以契约版本 2 读取 ods.
     */
    fun decide(viewerAccepts: Boolean, peer: XlsxPeer?): Boolean =
        viewerAccepts && (peer == null || XlsxPeerGate.reads(peer, XlsxContract.FORMAT_ODS))

    /** Whether an activity of [packageName] answers `ACTION_VIEW` of the ods MIME. zh-CN: [packageName] 是否有 Activity 响应 ods MIME 的 `ACTION_VIEW`. */
    fun viewerAccepts(context: Context, packageName: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://${AppFileProvider.AUTHORITY}/probe.ods"), MIME_ODS)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setPackage(packageName)
        return runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(intent, 0)
            }
            resolved.isNotEmpty()
        }.getOrDefault(false)
    }
}
