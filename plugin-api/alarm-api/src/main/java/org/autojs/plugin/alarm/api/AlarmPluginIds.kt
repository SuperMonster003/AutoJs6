package org.autojs.plugin.alarm.api

/**
 * Identity of the official alarm plugin (3-Chime Alarm) as reported by its `PluginInfo` (roadmap 4.5). The engine id
 * `alarm` is shared by every implementation of this contract; the plugin id names the official one.
 *
 * zh-CN: 官方闹钟插件 (3-Chime Alarm) 的身份, 与其 `PluginInfo` 返回值一致 (路线图 4.5). 引擎 id `alarm` 由本契约的每个实现共用; 插件 id
 * 指向官方实现.
 */
object AlarmPluginIds {

    const val OFFICIAL_PLUGIN_ID = "three-chime-alarm"

    const val OFFICIAL_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.chime.alarm"

    const val ENGINE = "alarm"

    /** Equals [AlarmPluginActions.SERVICE_CATEGORY]; kept here because roadmap 4.5 names it next to the engine. */
    const val CATEGORY = "alarm"

    const val VARIANT_DEFAULT = "default"

    /**
     * Smallest host `versionCode` a plugin may declare through `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the first
     * host build that carries this contract (roadmap 4.5, P1.3 temporary value; roadmap P6.4 replaces it with the
     * build that carries every host change of the plugin). A plugin declaring less, such as the P0 skeleton, is
     * reported as incompatible.
     *
     * zh-CN: 插件经 `PluginCapabilityKeys.REQUIRES_HOST_VERSION` 可声明的最小宿主 `versionCode`: 含本契约的首个宿主构建 (路线图 4.5, P1.3 临时值;
     * 路线图 P6.4 改为含插件全部宿主改动的构建). 声明更小值的插件 (例如 P0 骨架) 报告为不兼容.
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L
}
