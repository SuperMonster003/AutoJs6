package org.autojs.plugin.pdf.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the `PluginInfo.capabilities` Bundle and of [IPdfPlugin.getCapabilities] (roadmap appendix C.1). Every value
 * is readable without opening a document, so the plugin center can show compatibility up front.
 *
 * zh-CN: `PluginInfo.capabilities` 与 [IPdfPlugin.getCapabilities] 的键 (路线图附录 C.1). 每个值都无需打开文档即可读取, 插件中心据此
 * 预先显示兼容性.
 */
object PdfCapabilityKeys {

    /** Long: host `versionCode` the plugin requires (read type-agnostically by the host). */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /**
     * Int: the baseline contract version the plugin implements; a host accepts the plugin when this value lies in its
     * own supported range ([PdfContract.MIN_CONTRACT_VERSION] to [PdfContract.MAX_CONTRACT_VERSION]).
     */
    const val CONTRACT_VERSION = "pdfContractVersion"

    /**
     * Int, optional: the newest contract version the plugin implements (absent means the value of [CONTRACT_VERSION]).
     * The host negotiates the smaller of this and its own [PdfContract.MAX_CONTRACT_VERSION] and writes it into every
     * request. A plugin implementing version 2 declares [CONTRACT_VERSION] 1 ([PdfContract.CONTRACT_VERSION]) and this
     * key 2 ([PdfContract.CONTRACT_VERSION_2]), so version-1 hosts keep accepting it (roadmap D58).
     */
    const val MAX_CONTRACT_VERSION = "pdfMaxContractVersion"

    /**
     * String array: optional features the plugin supports on this device, a subset of [PdfContract.FEATURES]
     * (`render.sharedMemory`, `generate.html`, `crypto.aes256`, `viewer`).
     */
    const val FEATURES = "pdfFeatures"

    /** Int: documents the plugin keeps open for one host at a time ([PdfContract.MAX_DOCUMENTS_PER_HOST] or less). */
    const val MAX_OPEN_DOCUMENTS = "pdfMaxOpenDocuments"

    /** Long: largest rendered bitmap in pixels ([PdfContract.MAX_RENDER_PIXELS] or less). */
    const val MAX_RENDER_PIXELS = "pdfMaxRenderPixels"

    /** Int: renders the plugin runs at the same time (roadmap D10: 2). */
    const val RENDER_CONCURRENCY = "pdfRenderConcurrency"

    /** String: version of the bundled PDFBox library, for diagnostics only. */
    const val PDFBOX_VERSION = "pdfPdfboxVersion"
}
