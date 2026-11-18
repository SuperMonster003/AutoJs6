package org.autojs.plugin.xlsx.api

/**
 * Identity of the official spreadsheet plugin (3-Tally Sheet) as reported by its `PluginInfo` (roadmap D29, section 5.5).
 * The engine id `xlsx` is shared by every implementation of this contract; the plugin id names the official one.
 *
 * zh-CN: 官方表格插件 (3-Tally Sheet) 的身份, 与其 `PluginInfo` 返回值一致 (路线图 D29, 5.5 节). 引擎 id `xlsx` 由本契约的每个实现共用; 插件 id 指向官方实现.
 */
object XlsxIds {

    const val PLUGIN_ID = "three-tally-sheet"

    const val ENGINE = "xlsx"

    const val VARIANT_DEFAULT = "default"

    const val DEFAULT_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.three.tally.sheet"

    /**
     * Smallest host `versionCode` a plugin may declare through `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the first host
     * build with this contract and the host client. Host `VERSION_BUILD` was 6640 when the contract landed, and 6640 is also
     * the public 6.8.0 build without it, so the first build that can carry it is 6641 (the camera contract uses the same value
     * for the same reason). Roadmap P1.5 / D45 replaces it with the build that carries every host change of the plugin.
     * zh-CN: 插件经 `PluginCapabilityKeys.REQUIRES_HOST_VERSION` 可声明的最小宿主 `versionCode`: 含本契约与宿主客户端的首个宿主构建. 契约落地时宿主
     * `VERSION_BUILD` 为 6640, 而 6640 也是不含契约的公开 6.8.0 构建, 所以能携带契约的首个构建是 6641 (相机契约出于同样原因取此值).
     * 路线图 P1.5 / D45 回填为含插件全部宿主改动的构建.
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L

    /**
     * Version name of the first official plugin that speaks contract version 2 (roadmap D234, D243). The host names it in
     * the `UNSUPPORTED` message of a version 2 operation refused for a version 1 plugin ("needs 3-Tally Sheet 1.1.0 or
     * later"); a plugin that negotiated version 2 but lacks a feature gets a message naming the feature instead.
     * zh-CN: 首个支持契约版本 2 的官方插件的版本名 (路线图 D234, D243). 宿主因插件只支持版本 1 而拒绝版本 2 的操作时, 在 `UNSUPPORTED` 消息中写明它
     * ("需要 3-Tally Sheet 1.1.0 或更高版本"); 已协商为版本 2 但缺少特性的插件, 消息改为写明所缺的特性.
     */
    const val CONTRACT_2_PLUGIN_VERSION_NAME = "1.1.0"
}
