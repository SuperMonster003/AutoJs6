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
}
