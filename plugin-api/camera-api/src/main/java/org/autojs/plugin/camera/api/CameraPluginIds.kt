package org.autojs.plugin.camera.api

/**
 * Identity of the official camera plugin (3-Prism Camera) as reported by its `PluginInfo` (roadmap D23, D42). The
 * engine id `camera` is shared by every implementation of this contract; the plugin id names the official one.
 *
 * zh-CN: 官方相机插件 (3-Prism Camera) 的身份, 与其 `PluginInfo` 返回值一致 (路线图 D23, D42). 引擎 id `camera` 由本契约的每个实现共用;
 * 插件 id 指向官方实现.
 */
object CameraPluginIds {

    const val OFFICIAL_PLUGIN_ID = "three-prism-camera"

    const val OFFICIAL_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.prism.camera"

    const val ENGINE = "camera"

    /** Equals [CameraPluginActions.SERVICE_CATEGORY]; kept here because roadmap appendix B.1 names it next to the engine. */
    const val CATEGORY = "camera"

    const val VARIANT_DEFAULT = "default"

    /**
     * Smallest host `versionCode` a plugin may declare through `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the first
     * host build with the camera contract and the host client (roadmap D39, P1.3 temporary value). Host
     * `VERSION_BUILD` was 6640 when the contract landed, and 6640 is also the public 6.8.0 build without it, so the first
     * build that can carry it is 6641 (the value 3-Chime Alarm and Java Libraries use for the same reason). Roadmap P5.4
     * replaces it with the build that carries every host change of the plugin.
     * zh-CN: 插件经 `PluginCapabilityKeys.REQUIRES_HOST_VERSION` 可声明的最小宿主 `versionCode`: 含相机契约与宿主客户端的首个宿主构建
     * (路线图 D39, P1.3 临时值). 契约落地时宿主 `VERSION_BUILD` 为 6640, 而 6640 也是不含契约的公开 6.8.0 构建, 所以能携带契约的首个构建是
     * 6641 (3-Chime Alarm 与 Java Libraries 出于同样原因取此值). 路线图 P5.4 回填为含插件全部宿主改动的构建.
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L
}
