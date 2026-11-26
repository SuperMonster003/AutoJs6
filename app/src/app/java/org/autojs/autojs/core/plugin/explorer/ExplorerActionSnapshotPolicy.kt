package org.autojs.autojs.core.plugin.explorer

// The rules of the file manager action snapshot (ExplorerActionRegistry) that need no Android: when a refresh must
// rebuild it, and which action of a new snapshot a menu built from an older one still names (3-Paper PDF Q328 (a)).
// zh-CN: 文件管理器动作快照 (ExplorerActionRegistry) 中不依赖 Android 的规则: 何时刷新要重建快照, 以及按旧快照建立的菜单中的动作
// 在新快照中对应哪个动作 (3-Paper PDF Q328 (a)).
//
// Created by Claude (Opus 5.5) on Nov 22, 2026.

/**
 * The PackageManager fingerprint of one Explorer Action service: discovery and catalog IPC run again only when it
 * changes. zh-CN: 一个文件管理器动作服务的 PackageManager 指纹: 只有它变化时才重新发现并读取 catalog.
 */
internal data class ExplorerActionRefreshStamp(
    val packageName: String,
    val serviceName: String,
    val versionCode: Long,
    val lastUpdateTime: Long,
    val enabled: Boolean,
    val authorized: Boolean,
)

/**
 * The fingerprint of a whole snapshot: the language its titles were resolved in (a language tag, see
 * `PluginResourceResolver.currentLocale`) and the stamps of the services.
 * zh-CN: 整个快照的指纹: 解析标题所用的语言 (语言标签, 见 `PluginResourceResolver.currentLocale`) 与各服务的指纹.
 */
internal data class ExplorerActionRefreshKey(
    val language: String,
    val services: List<ExplorerActionRefreshStamp>,
)

internal object ExplorerActionSnapshotPolicy {

    /**
     * Whether a refresh must rebuild the snapshot: the key could not be read ([current] null), the last refresh left
     * none ([previous] null, a first or an unclean refresh), or the language or a service changed. Titles come from
     * the plugins' resources in the host language, so a language change alone rebuilds them (Q328 (a)).
     * zh-CN: 刷新是否要重建快照: 读不到指纹 ([current] 为 null), 上次刷新没有留下指纹 ([previous] 为 null, 首次或不完整的刷新),
     * 或者语言或某个服务变了. 标题按宿主语言从插件资源中解析, 因此单是语言变化也会重建 (Q328 (a)).
     */
    fun needsRefresh(previous: ExplorerActionRefreshKey?, current: ExplorerActionRefreshKey?): Boolean =
        current == null || current != previous

    /**
     * Whether [held] (from a menu or a button built from an earlier snapshot) still names [current]. Identity: the
     * package, the component and the action id. Behavior: every field of the descriptor except its label
     * (`labelResourceName`, `labelFallback`), so presentation, matching rules, outputs and protocol version must be
     * the same. Not compared: the display texts (`actionLabel`, `menuTitle`, `pluginTitle`, `menuGroupTitle`), which
     * follow the language, and `pluginTarget`, the binding handle of the discovery, which every refresh replaces.
     * zh-CN: [held] (按较早快照建立的菜单或按钮中的动作) 是否仍对应 [current]. 身份: 包名, 组件与动作 id. 行为: 描述符中除标签
     * (`labelResourceName`, `labelFallback`) 以外的全部字段, 即呈现方式, 匹配规则, 输出与协议版本都要相同. 不比较: 随语言变化的显示文字
     * (`actionLabel`, `menuTitle`, `pluginTitle`, `menuGroupTitle`), 以及每次刷新都会替换的发现结果绑定句柄 `pluginTarget`.
     */
    fun isSameAction(held: ResolvedExplorerAction, current: ResolvedExplorerAction): Boolean =
        held.packageName == current.packageName &&
            held.descriptor.id == current.descriptor.id &&
            (held.component === current.component || held.component == current.component) &&
            behaviorOf(held.descriptor) == behaviorOf(current.descriptor)

    /**
     * The action of [actions] (the current snapshot's matches) that [held] names, used for the launch in its place;
     * null when none does (ACTION_OUTDATED).
     * zh-CN: [actions] (当前快照中匹配的动作) 中 [held] 所对应的动作, 启动时用它代替 [held]; 没有时为 null (ACTION_OUTDATED).
     */
    fun currentOf(held: ResolvedExplorerAction, actions: List<ResolvedExplorerAction>): ResolvedExplorerAction? =
        actions.firstOrNull { isSameAction(held, it) }

    private fun behaviorOf(descriptor: ExplorerActionDescriptor) =
        descriptor.copy(labelResourceName = null, labelFallback = null)
}
