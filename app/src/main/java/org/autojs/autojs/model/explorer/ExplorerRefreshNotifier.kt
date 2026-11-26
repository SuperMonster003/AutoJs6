package org.autojs.autojs.model.explorer

/**
 * The "files changed" notice that code shared with packaged applications (the Node files bridge, the development plugin,
 * the layout floating window and the batch rename environment) sends to the host file manager
 * (docs/inrt-slim/ROADMAP.md S2, D36). The file manager is an app flavor feature since inrt-slim P6.14, so the shared code
 * only calls [refreshWorkspace]; the app flavor registers the refresh of the workspace explorer at start-up ([register],
 * called from `FlavorRegistrations`). A packaged application has no file manager and registers nothing, so the notice
 * does nothing there.
 *
 * zh-CN: 与打包应用共用的代码 (Node 文件桥, 开发插件, 布局悬浮窗, 批量重命名环境) 发给宿主文件管理器的 "文件已变" 通知
 * (docs/inrt-slim/ROADMAP.md S2, D36). 文件管理器自 inrt-slim P6.14 起属于 app 风味, 所以共用代码只调用 [refreshWorkspace];
 * app 风味在启动时登记工作区浏览器的刷新 ([register], 由 `FlavorRegistrations` 调用). 打包应用没有文件管理器, 不登记任何内容,
 * 通知在其中不起作用.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
object ExplorerRefreshNotifier {

    /** zh-CN: 收到 "文件已变" 通知时刷新文件管理器的回调. */
    fun interface Listener {
        fun refreshWorkspace()
    }

    @Volatile
    private var listener: Listener? = null

    /** Called once at start-up by the app flavor. zh-CN: 由 app 风味在启动时调用一次. */
    @JvmStatic
    fun register(listener: Listener) {
        this.listener = listener
    }

    /**
     * Asks the host file manager to reload the workspace; does nothing in a packaged application.
     * zh-CN: 请宿主文件管理器重新载入工作区; 在打包应用中不起作用.
     */
    @JvmStatic
    fun refreshWorkspace() {
        listener?.refreshWorkspace()
    }

}
