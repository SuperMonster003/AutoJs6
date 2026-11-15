package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.download.PluginDownloadState

/**
 * Where a Plugin Center row reads the download state of its plugin (plugin-center T9): the row observes while it is bound
 * and closes the observation when it is recycled or bound to another plugin, so download progress never goes through the
 * list items or DiffUtil (red line 9). [observe] calls [onState] on the main thread, at once with the current state.
 *
 * zh-CN: 插件中心列表行读取其插件下载状态的来源 (plugin-center T9): 行在绑定期间观察, 被回收或绑定到其他插件时关闭观察, 因此下载进度从不经过列表条目或
 * DiffUtil (红线 9). [observe] 在主线程调用 [onState], 并立即以当前状态调用一次.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
fun interface PluginCenterRowDownloads {

    fun observe(packageName: String, onState: (PluginDownloadState) -> Unit): AutoCloseable

    companion object {
        /** No downloads (rows outside Plugin Center, tests). zh-CN: 没有下载 (插件中心以外的行, 测试). */
        val NONE = PluginCenterRowDownloads { _, onState ->
            onState(PluginDownloadState.Idle)
            AutoCloseable {}
        }
    }
}
