package org.autojs.autojs.engine

import android.content.Context
import org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract

/**
 * The Offline Documentation plugin as the Node bridge reaches it (`app.listDocs` / `app.readDoc` and the `docs` family of
 * the plugin family status; docs/inrt-slim/ROADMAP.md P6.22, D52). The plugin host and its state monitor are in the app
 * flavor only. The shared source set holds only [Delegate], whose defaults ([PACKAGED_APP]) report the plugin as not
 * installed and give no documents, as a packaged application has always answered once the monitor settled. The app flavor
 * registers the plugin at start-up ([register], called from `FlavorRegistrations`).
 *
 * zh-CN: Node 桥所用到的离线文档插件 (`app.listDocs` / `app.readDoc` 以及插件家族状态中的 `docs` 家族; docs/inrt-slim/ROADMAP.md
 * P6.22, D52). 插件宿主及其状态监视器只在 app 风味中. 共用源集只有 [Delegate], 其默认值 ([PACKAGED_APP]) 报告插件未安装且不提供
 * 任何文档, 与打包应用在监视器稳定后一直以来的回答相同. app 风味在启动时登记插件 ([register], 由 `FlavorRegistrations` 调用).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
object NodeBridgeOfflineDocs {

    /**
     * The state of the plugin, with the names of the statuses of `OfflineDocsPluginStateMonitor` in the app flavor (a unit
     * test of the app flavor keeps the two in step); the bridge reports them in lower case.
     * zh-CN: 插件的状态, 与 app 风味中 `OfflineDocsPluginStateMonitor` 的状态同名 (由 app 风味的单测保持两者一致); 桥以小写报告它们.
     */
    enum class Status {
        LOADING,
        AVAILABLE,
        NOT_INSTALLED,
        DISABLED,
        INELIGIBLE,
    }

    /**
     * What the bridge reports of the plugin; [errorCode] is the name of the load error (`OfflineDocsPluginLoadError`), upper
     * case, or null.
     * zh-CN: 桥所报告的插件情况; [errorCode] 为加载错误 (`OfflineDocsPluginLoadError`) 的名称 (大写), 或为 null.
     */
    data class State(
        val status: Status,
        val packageName: String = OfflineDocsPluginContract.DEFAULT_PACKAGE_NAME,
        val packageVersionCode: Long? = null,
        val contentVersion: String? = null,
        val errorCode: String? = null,
    )

    interface Delegate {

        /** The current state of the plugin. zh-CN: 插件的当前状态. */
        fun state(context: Context): State = State(Status.NOT_INSTALLED)

        /**
         * Whether an eligible plugin can be loaded right now, asked while [state] is still [Status.LOADING].
         * zh-CN: 当前能否加载到合格的插件, 在 [state] 仍为 [Status.LOADING] 时询问.
         */
        fun isAvailable(context: Context): Boolean = false

        /** The verified documents of the plugin the host trusts, or null. zh-CN: 宿主所信任的插件的已校验文档, 或为 null. */
        fun source(context: Context): NodeBridgeDocsCatalog.Source? = null

    }

    /** A packaged application: no documentation plugin. zh-CN: 打包应用: 没有文档插件. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered plugin, [PACKAGED_APP] in a packaged application. zh-CN: 已登记的插件, 打包应用中为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by the app flavor with the plugin. zh-CN: 由 app 风味以插件调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

}
