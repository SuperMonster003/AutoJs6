package org.autojs.plugin.mediastudio.api

/**
 * Identity of the official media studio plugin (3-Slate Studio) as reported by its `PluginInfo` (roadmap 5.5). The
 * engine id `media-studio` is shared by every implementation of this contract; the plugin id names the official one.
 *
 * zh-CN: 官方媒体工作室插件 (3-Slate Studio) 的身份, 与其 `PluginInfo` 返回值一致 (路线图 5.5). 引擎 id `media-studio` 由本契约的每个实现
 * 共用; 插件 id 指向官方实现.
 */
object MediaStudioPluginIds {

    const val OFFICIAL_PLUGIN_ID = "three-slate-studio"

    const val OFFICIAL_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.slate.studio"

    const val ENGINE = "media-studio"

    /** Equals [MediaStudioPluginActions.SERVICE_CATEGORY]; kept here because roadmap 5.5 names it next to the engine. */
    const val CATEGORY = "media-studio"

    const val VARIANT_DEFAULT = "default"

    /**
     * Smallest host `versionCode` a plugin may declare through `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the first
     * host build after `VERSION_BUILD` 6640 that carries this contract (roadmap P1.1 placeholder; roadmap P1.5 replaces
     * it with the local build that carries P1.1 - P1.4, and P5.4 with the build that carries every host change of the
     * plugin, roadmap D23). A plugin declaring less is reported as incompatible.
     *
     * zh-CN: 插件经 `PluginCapabilityKeys.REQUIRES_HOST_VERSION` 可声明的最小宿主 `versionCode`: `VERSION_BUILD` 6640 之后含本契约的首个宿主构建
     * (路线图 P1.1 占位值; P1.5 改为含 P1.1 - P1.4 的本地构建号, P5.4 改为含插件全部宿主改动的构建, 路线图 D23). 声明更小值的插件报告为不兼容.
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L
}
