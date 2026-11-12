package org.autojs.plugin.xlsx.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery and launch contract of the spreadsheet plugin family (3-Tally Sheet roadmap D29, D32). The literals are frozen:
 * the plugin manifest, the host `<queries>` block, the plugin center registration and the viewer launcher all repeat them.
 * Independently signed applications carrying the AutoJs6 runtime (packaged apps) use the separate [PACKAGED_SERVICE_ACTION]
 * service and [PACKAGED_VIEWER_ACTIVITY_ACTION] viewer entry protected by the normal [PACKAGED_PERMISSION], as the EPUB contract
 * (roadmap Q20 (b), D60); the constants were appended to version 1 without changing the contract version.
 *
 * zh-CN: 表格插件族的发现与启动契约 (3-Tally Sheet 路线图 D29, D32). 字面值已冻结: 插件清单, 宿主 `<queries>`, 插件中心登记与查看器启动器都重复使用它们.
 * 携带 AutoJs6 运行时的独立签名应用 (打包应用) 使用单独的 [PACKAGED_SERVICE_ACTION] 服务与 [PACKAGED_VIEWER_ACTIVITY_ACTION] 查看器入口, 由 normal 级别的
 * [PACKAGED_PERMISSION] 保护, 同 EPUB 契约 (路线图 Q20 (b), D60); 这些常量追加到版本 1, 不改契约版本.
 */
object XlsxActions {

    /** Generic plugin-discovery action answered by the plugin's `IPluginInfoProvider` service. zh-CN: 通用插件发现 action. */
    const val INFO = PluginActions.INFO

    /** Action of the [IXlsxPlugin] service; always paired with [SERVICE_CATEGORY]. zh-CN: [IXlsxPlugin] 服务的 action, 总与 [SERVICE_CATEGORY] 成对出现. */
    const val SERVICE_ACTION = "org.autojs.plugin.XLSX"

    /** Intent category of the service, so unrelated `org.autojs.plugin.*` services never match. zh-CN: 服务的 category, 使无关的服务不会匹配. */
    const val SERVICE_CATEGORY = "xlsx"

    /** Signature permission of every Binder entry point and of the viewer entry. zh-CN: 每个 Binder 入口与查看器入口要求的签名权限. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /**
     * Action of the service for packaged apps; paired with [SERVICE_CATEGORY] and protected by [PACKAGED_PERMISSION]. Handles it
     * returns serve only the uid that created them.
     * zh-CN: 打包应用使用的服务 action; 与 [SERVICE_CATEGORY] 成对出现, 由 [PACKAGED_PERMISSION] 保护. 它返回的句柄只服务创建它们的 uid.
     */
    const val PACKAGED_SERVICE_ACTION = "org.autojs.plugin.XLSX_PACKAGED"

    /**
     * Normal-level permission the plugin defines for the packaged entries; packaged apps request it in their manifest.
     * zh-CN: 插件为打包入口定义的 normal 级别权限; 打包应用在清单中申请它.
     */
    const val PACKAGED_PERMISSION = "org.autojs.plugin.xlsx.permission.RUNTIME"

    /**
     * Viewer action for packaged apps (an Activity alias of the viewer protected by [PACKAGED_PERMISSION]); launched like
     * [VIEWER_ACTIVITY_ACTION] with [EXTRA_SESSION_TOKEN] as the only extra.
     * zh-CN: 打包应用使用的查看器 action (查看器的 Activity 别名, 由 [PACKAGED_PERMISSION] 保护); 启动方式同 [VIEWER_ACTIVITY_ACTION], [EXTRA_SESSION_TOKEN] 是唯一的 extra.
     */
    const val PACKAGED_VIEWER_ACTIVITY_ACTION = "org.autojs.plugin.XLSX_PACKAGED_VIEWER_OPEN"

    /**
     * Action of the plugin viewer Activity that claims a session opened by [IXlsxPlugin.openViewer]. The host starts it with
     * an explicit component and [EXTRA_SESSION_TOKEN] as the only extra; the plugin never starts the Activity from its
     * service (two-step launch, roadmap D32, as EPUB D12).
     * zh-CN: 插件查看器 Activity 的 action, 用于领取 [IXlsxPlugin.openViewer] 打开的会话. 宿主用显式组件启动它, [EXTRA_SESSION_TOKEN] 是唯一的 extra;
     * 插件从不在服务里自行启动该 Activity (两步启动, 路线图 D32, 同 EPUB D12).
     */
    const val VIEWER_ACTIVITY_ACTION = "org.autojs.plugin.XLSX_VIEWER_OPEN"

    /** String extra of [VIEWER_ACTIVITY_ACTION]: the session token. zh-CN: [VIEWER_ACTIVITY_ACTION] 的字符串 extra: 会话令牌. */
    const val EXTRA_SESSION_TOKEN = "org.autojs.plugin.xlsx.extra.SESSION_TOKEN"
}
