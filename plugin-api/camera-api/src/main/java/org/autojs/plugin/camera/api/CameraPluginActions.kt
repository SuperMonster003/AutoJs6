package org.autojs.plugin.camera.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery contract of the camera plugin family (the script object `camera`, 3-Prism Camera roadmap D23). The
 * literals are frozen: the plugin Manifest, the host `<queries>` block and the Plugin Center registration all repeat
 * them.
 *
 * zh-CN: 相机插件家族 (脚本对象 `camera`, 3-Prism Camera 路线图 D23) 的发现契约. 这些字面值已冻结: 插件 Manifest, 宿主 `<queries>` 与
 * 插件中心注册都重复使用它们.
 */
object CameraPluginActions {

    /** Generic plugin-discovery action answered by the plugin's `IPluginInfoProvider` service. */
    const val INFO = PluginActions.INFO

    /** Action of the [ICameraPlugin] service; always paired with [SERVICE_CATEGORY]. */
    const val CAMERA = "org.autojs.plugin.CAMERA"

    /** Intent category of the [CAMERA] service, so unrelated `org.autojs.plugin.*` services never match. */
    const val SERVICE_CATEGORY = "camera"

    /** Signature permission guarding the [CAMERA] service. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"
}
