package org.autojs.autojs.core.plugin

/**
 * Text pieces for `error_no_available_enabled_plugin_variants_found` ("No available enabled %1$s plugin variants found
 * (%2$s)."): the template already says "plugin", so a module label ending with " plugin" (Pinyin, OpenCC and similar
 * hosts) drops it, and the unreachable service with its connection error follows the sentence in place of its final
 * period (docs/feedback-680/ROADMAP.md P9.5, Q52 B).
 * zh-CN: `error_no_available_enabled_plugin_variants_found` ("未找到可用且已启用的 %1$s 插件变体 (%2$s).") 的拼接: 模板已含 "插件",
 * 以 " plugin" 结尾的模块标签 (Pinyin, OpenCC 等宿主) 去掉这一段; 连不上的服务与连接错误接在句子之后, 取代句末的句号
 * (docs/feedback-680/ROADMAP.md P9.5, Q52 B).
 */
internal object PluginVariantFailureText {

    private const val PLUGIN_SUFFIX = " plugin"

    /** The label for "%1$s plugin variants": "Pinyin plugin" -> "Pinyin", "Barcode" stays. zh-CN: "%1$s 插件变体" 中的标签. */
    fun variantsLabel(label: String): String {
        val trimmed = label.trimEnd()
        if (trimmed.length <= PLUGIN_SUFFIX.length || !trimmed.endsWith(PLUGIN_SUFFIX, ignoreCase = true)) return label
        return trimmed.dropLast(PLUGIN_SUFFIX.length).trimEnd()
    }

    /** "<sentence without its final period>: <package>/<service>: <connection error>". zh-CN: 句子去掉句末句号后接服务与连接错误. */
    fun withConnectionError(message: String, packageName: String, serviceName: String, error: Throwable): String =
        "${message.trimEnd().removeSuffix(".")}: $packageName/$serviceName: ${error.message ?: error}"
}
