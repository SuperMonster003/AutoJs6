package org.autojs.autojs.core.plugin.center

import org.json.JSONObject

/**
 * The lists of a plugin index (plugin-center P23.1, maintainer 2026-11-18): [ITEMS] are the entries Plugin Center offers,
 * [DEFERRED] the entries of `deferredItems`, whose latest release needs an AutoJs6 version newer than the one the index
 * was generated for ([PluginIndexPublishedHost]). Deferred entries only appear on the "Deferred plugins" page: the main
 * list, the update check, "Update all", the prefetch of update packages and the install wizard read [ITEMS] only.
 * The same package may be in both lists: [ITEMS] then holds an older release that the published AutoJs6 can use.
 *
 * zh-CN: 插件索引的列表 (plugin-center P23.1, 维护者 2026-11-18): [ITEMS] 是插件中心提供的条目, [DEFERRED] 是 `deferredItems` 的条目,
 * 其最新发行需要比生成索引时所依据的 AutoJs6 版本 ([PluginIndexPublishedHost]) 更新的版本. 暂缓的条目只出现在 "暂缓的插件" 页面:
 * 主列表, 更新检查, "全部更新", 更新包预下载与安装向导都只读取 [ITEMS]. 同一个包可能同时出现在两个列表中, 此时 [ITEMS] 中是已发布的 AutoJs6
 * 可以使用的旧发行.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
enum class PluginIndexList {
    ITEMS,
    DEFERRED,
}

/**
 * The `publishedHost` of an index: the AutoJs6 release the index was generated for. Entries whose latest release needs a
 * higher versionCode are in `deferredItems`. Indexes generated before 2026-11-18 and third-party indexes have none.
 *
 * zh-CN: 索引的 `publishedHost`: 生成索引时所依据的 AutoJs6 发行版. 最新发行需要更高 versionCode 的条目位于 `deferredItems`.
 * 2026-11-18 之前生成的索引与第三方索引没有该字段.
 */
data class PluginIndexPublishedHost(
    val versionName: String?,
    val versionCode: Long,
) {
    companion object {

        /**
         * Reads a `publishedHost` object of an index ([JSONObject]) or of the local cache (a plain map); null when it is
         * missing or has no positive `versionCode`. A blank or "null" `versionName` is dropped.
         * zh-CN: 读取索引 ([JSONObject]) 或本地缓存 (普通 Map) 中的 `publishedHost` 对象; 缺失或没有正数 `versionCode` 时为 null.
         * 空白或为 "null" 的 `versionName` 被丢弃.
         */
        fun parse(value: Any?): PluginIndexPublishedHost? {
            val (name, code) = when (value) {
                is JSONObject -> value.opt("versionName") to value.opt("versionCode")
                is Map<*, *> -> value["versionName"] to value["versionCode"]
                else -> return null
            }
            val versionCode = when (code) {
                is Number -> code.toLong()
                is String -> code.trim().toLongOrNull()
                else -> null
            }?.takeIf { it > 0L } ?: return null
            val versionName = (name as? String)?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            return PluginIndexPublishedHost(versionName, versionCode)
        }
    }
}

/**
 * What an index response holds (plugin-center P23.1): its [items], its [deferred] entries (empty when the index has no
 * `deferredItems`) and its [publishedHost].
 * zh-CN: 一次索引响应的内容 (plugin-center P23.1): [items], [deferred] 条目 (索引没有 `deferredItems` 时为空) 与 [publishedHost].
 */
internal data class PluginIndexDocument(
    val items: List<PluginIndexEntry>,
    val deferred: List<PluginIndexEntry> = emptyList(),
    val publishedHost: PluginIndexPublishedHost? = null,
)
