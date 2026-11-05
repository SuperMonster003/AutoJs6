package org.autojs.plugin.mediastudio.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery contract of the media studio plugin family (the script modules `video` and `audio`, 3-Slate Studio roadmap
 * D6, D20). The literals are frozen: the plugin Manifest, the host `<queries>` block and the Plugin Center registration
 * all repeat them. One contract carries both script modules.
 *
 * zh-CN: 媒体工作室插件家族 (脚本模块 `video` 与 `audio`, 3-Slate Studio 路线图 D6, D20) 的发现契约. 这些字面值已冻结: 插件 Manifest,
 * 宿主 `<queries>` 与插件中心注册都重复使用它们. 一个契约同时承载两个脚本模块.
 */
object MediaStudioPluginActions {

    /** Generic plugin-discovery action answered by the plugin's `IPluginInfoProvider` service. */
    const val INFO = PluginActions.INFO

    /** Action of the [IMediaStudioPlugin] service; always paired with [SERVICE_CATEGORY]. */
    const val MEDIA_STUDIO = "org.autojs.plugin.MEDIA_STUDIO"

    /** Intent category of the [MEDIA_STUDIO] service, so unrelated `org.autojs.plugin.*` services never match. */
    const val SERVICE_CATEGORY = "media-studio"

    /** Signature permission protecting the [MEDIA_STUDIO] service. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"
}
