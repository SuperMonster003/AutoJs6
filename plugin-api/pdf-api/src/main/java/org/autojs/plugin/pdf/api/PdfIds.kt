package org.autojs.plugin.pdf.api

/**
 * Identity of the official PDF plugin (3-Paper PDF) as reported by its `PluginInfo` (roadmap 5.5). The engine id `pdf`
 * is shared by every implementation of this contract; the plugin id names the official one.
 *
 * zh-CN: 官方 PDF 插件 (3-Paper PDF) 的身份, 与其 `PluginInfo` 返回值一致 (路线图 5.5). 引擎 id `pdf` 由本契约的每个实现共用; 插件 id
 * 指向官方实现.
 */
object PdfIds {

    const val PLUGIN_ID = "three-paper-pdf"

    const val ENGINE = "pdf"

    /** Equals [PdfActions.SERVICE_CATEGORY]; kept here because roadmap 5.5 names it next to the engine. */
    const val CATEGORY = "pdf"

    const val VARIANT_DEFAULT = "default"

    /**
     * Package of the official implementation. The host does not pin it: the plugin center authorization and enable
     * records decide which package the host binds; the name serves the install guide and the plugin center entry.
     */
    const val OFFICIAL_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.paper.pdf"

    /**
     * Smallest host `versionCode` a plugin may declare through `PluginCapabilityKeys.REQUIRES_HOST_VERSION`: the first
     * host build after `VERSION_BUILD` 6640 that carries this contract (roadmap P1.1 placeholder; roadmap P1.6 checks
     * it and P5.4 replaces it with the 6.8.1 build that carries every host change of the plugin, roadmap D41, Q8). A
     * plugin declaring less is reported as incompatible.
     *
     * zh-CN: 插件经 `PluginCapabilityKeys.REQUIRES_HOST_VERSION` 可声明的最小宿主 `versionCode`: `VERSION_BUILD` 6640 之后含本契约的首个
     * 宿主构建 (路线图 P1.1 占位值; P1.6 核对, P5.4 改为含插件全部宿主改动的 6.8.1 构建号, 路线图 D41, Q8). 声明更小值的插件报告为不兼容.
     */
    const val REQUIRED_HOST_VERSION_CODE = 6641L
}
