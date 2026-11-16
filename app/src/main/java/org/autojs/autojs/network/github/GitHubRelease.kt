package org.autojs.autojs.network.github

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException

/**
 * The subset of a GitHub release (`GET /repos/{owner}/{repo}/releases/latest`) the host uses.
 *
 * zh-CN: 宿主用到的 GitHub release 字段子集 (`GET /repos/{owner}/{repo}/releases/latest`).
 */
data class GitHubRelease(
    val tagName: String,
    val name: String?,
    val htmlUrl: String?,
    val body: String?,
    val publishedAt: String?,
    val prerelease: Boolean,
    val assets: List<GitHubReleaseAsset>,
)

/**
 * One release asset; only the fields needed to pick, download and verify an APK. [digest] is GitHub's `digest` field
 * (`sha256:<hex>`), present on assets uploaded since mid 2025 and null on older ones (plugin-center T21).
 *
 * zh-CN: 单个 release 资产, 只保留选包, 下载与校验需要的字段. [digest] 是 GitHub 的 `digest` 字段 (`sha256:<十六进制>`),
 * 2025 年中以后上传的资产才有, 更早的资产为 null (plugin-center T21).
 */
data class GitHubReleaseAsset(
    val name: String,
    val size: Long,
    val browserDownloadUrl: String?,
    val digest: String? = null,
) {
    /**
     * The SHA-256 of [digest] in lower case, or null when there is no digest or it names another algorithm or is malformed:
     * the download then falls back to the URL as its key and the ETag for resuming (T21).
     *
     * zh-CN: [digest] 中的 SHA-256 (小写); 没有 digest, 算法不是 SHA-256 或格式不对时为 null: 此时下载以 URL 为键, 靠 ETag 续传 (T21).
     */
    val sha256: String?
        get() = digest?.trim()?.let { SHA256_DIGEST.matchEntire(it) }?.groupValues?.get(1)?.lowercase()

    private companion object {
        val SHA256_DIGEST = Regex("(?i)sha256:([0-9a-f]{64})")
    }
}

/**
 * Parses GitHub REST JSON without reflection so that the shape is explicit and testable on the JVM.
 *
 * zh-CN: 不用反射解析 GitHub REST JSON, 字段形状显式且可在 JVM 上测试.
 */
object GitHubReleaseParser {

    @Throws(GitHubResponseFormatException::class)
    fun parseRelease(json: String): GitHubRelease {
        val root = parseObject(json)
        val tagName = root.string("tag_name")?.takeIf { it.isNotBlank() }
            ?: throw GitHubResponseFormatException("Release JSON has no tag_name")
        return GitHubRelease(
            tagName = tagName,
            name = root.string("name"),
            htmlUrl = root.string("html_url"),
            body = root.string("body"),
            publishedAt = root.string("published_at"),
            prerelease = root.boolean("prerelease"),
            assets = parseAssets(root.get("assets")),
        )
    }

    /** Extracts `message` from a GitHub error body such as `{"message": "Not Found", ...}`; null if absent. */
    fun parseErrorMessage(json: String?): String? {
        if (json.isNullOrBlank()) return null
        return runCatching { parseObject(json).string("message") }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun parseAssets(element: JsonElement?): List<GitHubReleaseAsset> {
        if (element == null || !element.isJsonArray) return emptyList()
        return element.asJsonArray.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val name = obj.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            GitHubReleaseAsset(
                name = name,
                size = obj.long("size"),
                browserDownloadUrl = obj.string("browser_download_url"),
                digest = obj.string("digest")?.takeIf { it.isNotBlank() },
            )
        }
    }

    @Throws(GitHubResponseFormatException::class)
    private fun parseObject(json: String): JsonObject {
        val element = try {
            JsonParser.parseString(json)
        } catch (e: JsonSyntaxException) {
            throw GitHubResponseFormatException("Malformed GitHub JSON", e)
        } catch (e: IllegalStateException) {
            throw GitHubResponseFormatException("Malformed GitHub JSON", e)
        }
        if (!element.isJsonObject) throw GitHubResponseFormatException("GitHub JSON root is not an object")
        return element.asJsonObject
    }

    private fun JsonObject.string(key: String): String? {
        val value = get(key) ?: return null
        return if (value.isJsonPrimitive) value.asString else null
    }

    private fun JsonObject.long(key: String): Long {
        val value = get(key) ?: return -1L
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asLong else -1L
    }

    private fun JsonObject.boolean(key: String): Boolean {
        val value = get(key) ?: return false
        return value.isJsonPrimitive && value.asJsonPrimitive.isBoolean && value.asBoolean
    }
}
