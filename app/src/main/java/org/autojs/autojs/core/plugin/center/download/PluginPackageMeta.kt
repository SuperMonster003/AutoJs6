package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.pref.SettingsJson

/**
 * The `meta.json` of one entry of the plugin package store (plugin-center P1.1). It indexes the entry and drives the
 * retention rules; it never stands for a verified package: a package with a known SHA-256 is hashed again on every
 * reuse (D12, T2). [etag] and [lastModified] are the validators of the bytes on disk, the finished package or the `.part`
 * being downloaded; [sizeBytes] is the expected size from the index, or the size the server reported for a URL package.
 *
 * zh-CN: 安装包仓库中一个条目的 `meta.json` (plugin-center P1.1). 它只用于索引条目与执行保留策略, 不作为 "已校验" 的凭据: 已知 SHA-256 的安装包
 * 每次复用都重新计算哈希 (D12, T2). [etag] 与 [lastModified] 是磁盘上字节 (已完成的安装包或正在下载的 `.part`) 的验证头; [sizeBytes] 是索引中的预期大小,
 * URL 安装包则为服务器报告的大小.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
data class PluginPackageMeta(
    val key: String,
    val url: String? = null,
    val packageName: String? = null,
    val versionCode: Long? = null,
    val sizeBytes: Long? = null,
    /** The expected SHA-256 of an index package, or the SHA-256 of a finished URL package. zh-CN: 索引安装包的预期 SHA-256, 或已完成的 URL 安装包的 SHA-256. */
    val sha256: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val completedAt: Long? = null,
    val lastUsedAt: Long = 0L,
    val origin: Origin = Origin.USER,
    /** Why the last installation of this package did not finish, for the "downloaded" state (D1). zh-CN: 上次安装未完成的原因, 用于 "已下载" 状态 (D1). */
    val lastInstallFailure: String? = null,
) {

    /** Who asked for the package; prefetched ones are evicted first (T13). zh-CN: 下载的发起方; 预下载的包优先被驱逐 (T13). */
    enum class Origin { USER, PREFETCH }

    /** A strong ETag, the only kind `If-Range` may carry. zh-CN: 强 ETag, `If-Range` 只能携带这种. */
    val strongEtag: String? get() = etag?.takeUnless { it.startsWith("W/") }

    /** The validator for `If-Range`: a strong ETag, otherwise Last-Modified (T3). zh-CN: `If-Range` 使用的验证头: 强 ETag, 否则 Last-Modified (T3). */
    val rangeValidator: String? get() = strongEtag ?: lastModified

    val hasValidator: Boolean get() = etag != null || lastModified != null

    fun encode(): String = SettingsJson.stringify(
        LinkedHashMap<String, Any?>().apply {
            put("version", FORMAT_VERSION)
            put("key", key)
            url?.let { put("url", it) }
            packageName?.let { put("packageName", it) }
            versionCode?.let { put("versionCode", it) }
            sizeBytes?.let { put("sizeBytes", it) }
            sha256?.let { put("sha256", it) }
            etag?.let { put("etag", it) }
            lastModified?.let { put("lastModified", it) }
            completedAt?.let { put("completedAt", it) }
            put("lastUsedAt", lastUsedAt)
            put("origin", origin.name)
            lastInstallFailure?.let { put("lastInstallFailure", it) }
        },
        indent = 2,
    )

    companion object {

        const val FORMAT_VERSION = 1

        /**
         * Reads [text] written by [encode]; throws [IllegalArgumentException] for anything else, which the store treats as
         * a damaged entry (a miss, P1.1).
         * zh-CN: 读取 [encode] 写出的 [text]; 其他内容抛出 [IllegalArgumentException], 仓库将其视为损坏的条目 (未命中, P1.1).
         */
        fun decode(text: String): PluginPackageMeta {
            val map = runCatching { SettingsJson.parseMap(text) }.getOrElse { throw IllegalArgumentException("meta.json is not a JSON object", it) }
            val version = SettingsJson.toLong(map["version"])
            require(version == FORMAT_VERSION.toLong()) { "Unsupported meta.json version: ${map["version"]}" }
            val key = string(map, "key")
            require(key != null && PluginPackageKey.isValid(key)) { "meta.json has no valid key" }
            return PluginPackageMeta(
                key = key,
                url = string(map, "url"),
                packageName = string(map, "packageName"),
                versionCode = long(map, "versionCode"),
                sizeBytes = long(map, "sizeBytes")?.takeIf { it > 0 },
                sha256 = PluginPackageKey.normalizeSha256(string(map, "sha256")),
                etag = string(map, "etag"),
                lastModified = string(map, "lastModified"),
                completedAt = long(map, "completedAt"),
                lastUsedAt = long(map, "lastUsedAt") ?: 0L,
                origin = string(map, "origin")?.let { name -> Origin.entries.firstOrNull { it.name == name } } ?: Origin.USER,
                lastInstallFailure = string(map, "lastInstallFailure"),
            )
        }

        private fun string(map: Map<String, Any?>, name: String): String? = when (val value = map[name]) {
            null -> null
            is String -> value.takeIf { it.isNotEmpty() }
            else -> if (SettingsJson.isNull(value)) null else throw IllegalArgumentException("meta.json member $name is not a string")
        }

        private fun long(map: Map<String, Any?>, name: String): Long? = when (val value = map[name]) {
            null -> null
            else -> if (SettingsJson.isNull(value)) null else SettingsJson.toLong(value) ?: throw IllegalArgumentException("meta.json member $name is not an integer")
        }

    }

}
