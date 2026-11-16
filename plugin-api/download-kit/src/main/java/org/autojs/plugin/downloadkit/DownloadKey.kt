package org.autojs.plugin.downloadkit

import java.security.MessageDigest

/**
 * Keys of a [DownloadStore] (plugin-center T1, T18). A file with a known SHA-256 is keyed by it, so the same file is
 * found again whichever entry point or mirror downloads it; a file without a known SHA-256 is keyed by `url-` and the
 * first 32 hexadecimal digits of the SHA-256 of its (first) URL.
 *
 * zh-CN: [DownloadStore] 的键 (plugin-center T1, T18). 已知 SHA-256 的文件以其 SHA-256 为键, 无论从哪个入口或镜像下载都能找回同一个文件; 没有已知
 * SHA-256 的文件以 `url-` 加其 (第一个) URL 的 SHA-256 前 32 位十六进制为键.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object DownloadKey {

    const val URL_PREFIX = "url-"

    private val SHA256_HEX = Regex("[0-9a-f]{64}")
    private val URL_KEY = Regex("url-[0-9a-f]{32}")
    private const val HEX = "0123456789abcdef"

    /** The normalized SHA-256 (lowercase hexadecimal), or null when [sha256] is not one. zh-CN: 规范化的 SHA-256 (小写十六进制), 不是 SHA-256 时为 null. */
    @JvmStatic
    fun normalizeSha256(sha256: String?): String? = sha256?.trim()?.lowercase()?.takeIf { SHA256_HEX.matches(it) }

    @JvmStatic
    fun forUrl(url: String): String = URL_PREFIX + sha256Hex(url.trim().toByteArray(Charsets.UTF_8)).substring(0, 32)

    /** The key of a download of [url] whose SHA-256 is [expectedSha256] when known. zh-CN: 下载 [url] 的键, [expectedSha256] 为已知的 SHA-256. */
    @JvmStatic
    fun of(url: String, expectedSha256: String?): String = normalizeSha256(expectedSha256) ?: forUrl(url)

    /** Whether [key] belongs to a file with a known SHA-256 (verified by hash). zh-CN: [key] 是否属于已知 SHA-256 的文件 (按哈希校验). */
    @JvmStatic
    fun isSha256Key(key: String): Boolean = SHA256_HEX.matches(key)

    @JvmStatic
    fun isValid(key: String): Boolean = isSha256Key(key) || URL_KEY.matches(key)

    @JvmStatic
    fun sha256Hex(bytes: ByteArray): String = toHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    @JvmStatic
    fun toHex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xff
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return out.toString()
    }

}
