package org.autojs.plugin.xlsx.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery and launch contract of the spreadsheet plugin family (3-Tally Sheet roadmap D29, D32). The literals are frozen:
 * the plugin manifest, the host `<queries>` block, the plugin center registration and the viewer launcher all repeat them.
 * Version 1 has no packaged (in-APK) entry, like the camera contract.
 *
 * zh-CN: 表格插件族的发现与启动契约 (3-Tally Sheet 路线图 D29, D32). 字面值已冻结: 插件清单, 宿主 `<queries>`, 插件中心登记与查看器启动器都重复使用它们.
 * 版本 1 没有打包应用 (APK 内) 入口, 与相机契约相同.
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
