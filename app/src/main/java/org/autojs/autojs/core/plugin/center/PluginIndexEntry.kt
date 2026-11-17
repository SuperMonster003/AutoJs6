package org.autojs.autojs.core.plugin.center

import android.net.Uri

enum class PluginIndexSource {
    OFFICIAL,
    THIRD_PARTY,
}

data class PluginIndexEntry(
    val packageName: String,
    val iconUrl: Uri? = null,
    val nightIconUrl: Uri? = null,
    val forceIgnoreLocalIcon: Boolean = false,
    val iconBackgroundColor: String? = null,
    val nightIconBackgroundColor: String? = null,

    val title: String,
    val description: String? = null,
    val instructionHardCoded: String? = null,
    val instructionMarkdownUrl: String? = null,

    val author: String? = null,
    val collaborators: List<String> = emptyList(),

    /**
     * The `repository {owner, name}` of the entry (plugin-center T56); null when the index does not say. Use
     * [PluginGitHubRepository.resolve] for the repository inferred from the releases as well.
     * zh-CN: 条目的 `repository {owner, name}` (plugin-center T56); 索引未提供时为 null. 需要连同由发行条目推断的仓库时用
     * [PluginGitHubRepository.resolve].
     */
    val repository: PluginGitHubRepository? = null,

    /** @sample "paddle-ocr" */
    val engine: String? = null,
    /** @sample "v5" */
    val variant: String? = null,
    /** @sample "paddle-ocr-pp-ocrv5" */
    val engineId: String? = null,

    /** Whether this distribution variant belongs in the default Plugin Center list. */
    val isFeatured: Boolean = true,

    val releases: List<PluginIndexRelease> = emptyList(),
    val supportedAbis: List<String>? = null,

    val tags: List<String> = emptyList(),

    val requiresHostVersion: Long? = null,
    val nativePageAlignment: Long? = null,
    val nativePageAlignmentSource: String? = null,

    val source: PluginIndexSource = PluginIndexSource.OFFICIAL,
)
