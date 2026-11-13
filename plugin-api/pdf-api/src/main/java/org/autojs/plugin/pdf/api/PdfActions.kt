package org.autojs.plugin.pdf.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery and launch contract of the PDF plugin family (3-Paper PDF roadmap D27, D29, 5.5). The literals are
 * frozen: the plugin manifest, the host `<queries>` block, the plugin center registration and the viewer launcher all
 * repeat them.
 *
 * zh-CN: PDF 插件族的发现与启动契约 (3-Paper PDF 路线图 D27, D29, 5.5). 字面值已冻结: 插件清单, 宿主 `<queries>`, 插件中心登记与查看器
 * 启动器都重复使用它们.
 */
object PdfActions {

    /** Generic plugin-discovery action answered by the plugin's `IPluginInfoProvider` service. */
    const val INFO = PluginActions.INFO

    /** Action of the [IPdfPlugin] service; always paired with [SERVICE_CATEGORY]. */
    const val SERVICE_ACTION = "org.autojs.plugin.PDF"

    /** Intent category of the PDF service, so unrelated `org.autojs.plugin.*` services never match. */
    const val SERVICE_CATEGORY = "pdf"

    /** Signature permission every Binder entry point and the viewer entry of the plugin require. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /**
     * Action of the plugin viewer Activity that claims a session opened by [IPdfPlugin.openViewer]. The host starts it
     * with an explicit component and [EXTRA_SESSION_TOKEN] as the only extra; the plugin never starts the Activity from
     * its service (two-step launch, roadmap D29, EPUB D12).
     */
    const val VIEWER_ACTIVITY_ACTION = "org.autojs.plugin.PDF_VIEWER_OPEN"

    /** String extra of [VIEWER_ACTIVITY_ACTION]: the session token from `IPdfViewerSession.getState`. */
    const val EXTRA_SESSION_TOKEN = "org.autojs.plugin.pdf.extra.SESSION_TOKEN"

    /**
     * Action of the service for packaged apps (3-Paper PDF roadmap Q145 (b), D43); paired with [SERVICE_CATEGORY] and
     * protected by [PACKAGED_PERMISSION]. Documents, viewer sessions and operations it returns serve only the uid that
     * created them.
     *
     * zh-CN: 打包应用使用的服务 action (3-Paper PDF 路线图 Q145 (b), D43); 与 [SERVICE_CATEGORY] 成对出现, 由
     * [PACKAGED_PERMISSION] 保护. 它返回的文档, 查看器会话与操作只服务创建它们的 uid.
     */
    const val PACKAGED_SERVICE_ACTION = "org.autojs.plugin.PDF_PACKAGED"

    /**
     * Normal-level permission the plugin defines for the packaged entries; packaged apps request it in their manifest.
     *
     * zh-CN: 插件为打包入口定义的 normal 级别权限; 打包应用在清单中申请它.
     */
    const val PACKAGED_PERMISSION = "org.autojs.plugin.pdf.permission.RUNTIME"

    /**
     * Viewer action for packaged apps (an Activity alias of the viewer protected by [PACKAGED_PERMISSION]); launched like
     * [VIEWER_ACTIVITY_ACTION] with [EXTRA_SESSION_TOKEN] as the only extra.
     *
     * zh-CN: 打包应用使用的查看器 action (查看器的 Activity 别名, 由 [PACKAGED_PERMISSION] 保护); 启动方式同
     * [VIEWER_ACTIVITY_ACTION], [EXTRA_SESSION_TOKEN] 是唯一的 extra.
     */
    const val PACKAGED_VIEWER_ACTIVITY_ACTION = "org.autojs.plugin.PDF_PACKAGED_VIEWER_OPEN"
}
