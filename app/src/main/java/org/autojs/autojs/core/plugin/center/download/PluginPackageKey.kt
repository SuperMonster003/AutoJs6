package org.autojs.autojs.core.plugin.center.download

import java.security.MessageDigest

/**
 * Keys of the plugin package store (plugin-center T1). A package of an index release is keyed by its SHA-256, so the
 * same file is found again whichever entry point downloads it; a package from a URL without a known SHA-256 (install
 * from URL, third-party releases without a digest) is keyed by `url-` and the first 32 hexadecimal digits of the
 * SHA-256 of the URL.
 *
 * zh-CN: 安装包仓库的键 (plugin-center T1). 索引发布的安装包以其 SHA-256 为键, 无论从哪个入口下载都能找回同一个文件; 没有已知 SHA-256 的
 * URL 安装包 (从 URL 安装, 未提供摘要的第三方发布) 以 `url-` 加 URL 的 SHA-256 前 32 位十六进制为键.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
object PluginPackageKey {

    const val URL_PREFIX = "url-"

    private val SHA256_HEX = Regex("[0-9a-f]{64}")
    private val URL_KEY = Regex("url-[0-9a-f]{32}")

    /** The normalized SHA-256 (lowercase hexadecimal), or null when [sha256] is not one. zh-CN: 规范化的 SHA-256 (小写十六进制), 不是 SHA-256 时为 null. */
    fun normalizeSha256(sha256: String?): String? = sha256?.trim()?.lowercase()?.takeIf { SHA256_HEX.matches(it) }

    fun forUrl(url: String): String = URL_PREFIX + sha256Hex(url.trim().toByteArray(Charsets.UTF_8)).substring(0, 32)

    /** The key of a download of [url] whose SHA-256 is [expectedSha256] when known. zh-CN: 下载 [url] 的键, [expectedSha256] 为已知的 SHA-256. */
    fun of(url: String, expectedSha256: String?): String = normalizeSha256(expectedSha256) ?: forUrl(url)

    /** Whether [key] belongs to a package with a known SHA-256 (verified by hash, D12). zh-CN: [key] 是否属于已知 SHA-256 的安装包 (按哈希校验, D12). */
    fun isSha256Key(key: String): Boolean = SHA256_HEX.matches(key)

    fun isValid(key: String): Boolean = isSha256Key(key) || URL_KEY.matches(key)

    internal fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    internal fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xff
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"

}
