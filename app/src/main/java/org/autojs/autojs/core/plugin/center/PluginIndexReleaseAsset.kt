package org.autojs.autojs.core.plugin.center

/**
 * An APK asset of a release in the plugin index (docs/feedback-680/ROADMAP.md P31.1): every package a release offers, so
 * that the user can choose an ABI other than the one AutoJs6 picks (P31.2).
 *
 * [abis] are the ABIs the file name names; a package whose name says "universal" or names no ABI at all counts as
 * universal ([isUniversal]), like the automatic pick treats it.
 *
 * zh-CN: 插件索引中某个发行的 APK 资产 (docs/feedback-680/ROADMAP.md P31.1): 发行提供的每个安装包, 供用户选择与 AutoJs6 自动挑选不同的 ABI (P31.2).
 * [abis] 是文件名中写明的 ABI; 文件名含 "universal" 或不含任何 ABI 的安装包视为通用包 ([isUniversal]), 与自动挑选的处理一致.
 */
data class PluginIndexReleaseAsset(
    val name: String,
    val url: String,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val signerSha256: List<String> = emptyList(),
) {
    val abis: List<String>
        get() = PluginAbiUtils.parseSupportedAbisFromText(name).filterNot { it == PluginAbiUtils.ABI_UNIVERSAL }

    val isUniversal: Boolean
        get() = name.contains(PluginAbiUtils.ABI_UNIVERSAL, ignoreCase = true) || abis.isEmpty()
}
