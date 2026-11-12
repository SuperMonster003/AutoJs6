package org.autojs.plugin.xlsx.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the `PluginInfo.capabilities` Bundle and of [IXlsxPlugin.getCapabilities]. Every value is readable without
 * opening a workbook, so the plugin center can show compatibility up front.
 *
 * zh-CN: `PluginInfo.capabilities` 与 [IXlsxPlugin.getCapabilities] 的键. 每个值都无需打开工作簿即可读取, 插件中心可以预先显示兼容性.
 */
object XlsxCapabilityKeys {

    /** Long: host `versionCode` the plugin requires (read type-agnostically by the host). zh-CN: 插件要求的宿主 `versionCode`. */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /**
     * Int: the baseline contract version the plugin implements; a host accepts the plugin when this value lies in its own
     * supported range. Newer versions are advertised through [MAX_CONTRACT_VERSION].
     * zh-CN: 插件实现的基线契约版本; 该值落在宿主支持范围内时宿主接受插件. 更新的版本经 [MAX_CONTRACT_VERSION] 声明.
     */
    const val CONTRACT_VERSION = "xlsxContractVersion"

    /**
     * Int, optional: the newest contract version the plugin implements (absent means the value of [CONTRACT_VERSION]). The
     * host negotiates the smaller of this and its own [XlsxContract.MAX_CONTRACT_VERSION] and writes it into every request.
     * zh-CN: 可选, 插件实现的最新契约版本 (缺省即 [CONTRACT_VERSION] 的值). 宿主取它与自身 [XlsxContract.MAX_CONTRACT_VERSION] 的较小值, 写进每个请求.
     */
    const val MAX_CONTRACT_VERSION = "xlsxMaxContractVersion"

    /** String array: optional features, a subset of [XlsxContract.FEATURES]. zh-CN: 可选特性, [XlsxContract.FEATURES] 的子集. */
    const val FEATURES = "xlsxFeatures"

    /** String array: formats the plugin reads, a subset of [XlsxContract.FORMATS]. zh-CN: 插件可读的格式, [XlsxContract.FORMATS] 的子集. */
    const val FORMATS_READ = "xlsxFormatsRead"

    /** String array: formats the plugin writes, a subset of [XlsxContract.FORMATS]. zh-CN: 插件可写的格式, [XlsxContract.FORMATS] 的子集. */
    const val FORMATS_WRITE = "xlsxFormatsWrite"

    /**
     * Boolean: whether the plugin answers row chunks through shared memory (API 27+) when the request allows it; false or
     * absent means every chunk goes through the fallback descriptor (roadmap D31).
     * zh-CN: 请求允许时插件是否经共享内存 (API 27+) 应答行块; false 或缺省表示每个行块都走回落描述符 (路线图 D31).
     */
    const val SHARED_MEMORY = "xlsxSharedMemory"

    /** Long, optional: the plugin's own full-load ceiling in cells, never above [XlsxContract.MAX_CELLS_FULL_LOAD]. zh-CN: 可选, 插件自己的整载单元格上限, 不超过 [XlsxContract.MAX_CELLS_FULL_LOAD]. */
    const val MAX_CELLS_FULL_LOAD = "xlsxMaxCellsFullLoad"

    /** String: version of the bundled Apache POI, for diagnostics only. zh-CN: 内置 Apache POI 的版本, 仅用于诊断. */
    const val POI_VERSION = "xlsxPoiVersion"
}
