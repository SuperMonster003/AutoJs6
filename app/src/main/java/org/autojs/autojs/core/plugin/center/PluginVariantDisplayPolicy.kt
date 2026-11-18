package org.autojs.autojs.core.plugin.center

enum class PluginVariantDisplayMode {
    STANDARD,
    ADDITIONAL_ONLY,

    /**
     * The "Deferred plugins" page (plugin-center P23.2): every deferred entry of the official index, variants included.
     * zh-CN: "暂缓的插件" 页面 (plugin-center P23.2): 官方索引的全部暂缓条目, 包括变体.
     */
    DEFERRED,
}

object PluginVariantDisplayPolicy {

    fun apply(
        items: List<PluginCenterItem>,
        mode: PluginVariantDisplayMode,
    ): List<PluginCenterItem> = items.filter { item ->
        shouldDisplay(
            isFeatured = item.isFeatured,
            isInstalled = item.isInstalled,
            mode = mode,
        )
    }

    fun shouldDisplay(
        isFeatured: Boolean,
        isInstalled: Boolean,
        mode: PluginVariantDisplayMode,
    ): Boolean = when (mode) {
        PluginVariantDisplayMode.STANDARD -> isFeatured || isInstalled
        PluginVariantDisplayMode.ADDITIONAL_ONLY -> !isFeatured
        PluginVariantDisplayMode.DEFERRED -> true
    }
}
