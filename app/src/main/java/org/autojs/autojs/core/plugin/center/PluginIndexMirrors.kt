package org.autojs.autojs.core.plugin.center

import org.json.JSONException
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException

/**
 * A file on a branch of a GitHub repository. raw.githubusercontent.com serves it first, and the jsDelivr mirror of
 * GitHub (two of its hosts) is the fallback for networks that block or poison raw.githubusercontent.com
 * (feedback-680 T1). jsDelivr may serve a branch file up to about 12 hours old, which is acceptable for a fallback.
 *
 * zh-CN: GitHub 仓库某分支上的一个文件. 先从 raw.githubusercontent.com 获取, 屏蔽或污染该域名的网络回退到 jsDelivr 的 GitHub 镜像 (两个域名) (feedback-680 T1).
 * jsDelivr 提供的分支文件最多可能晚约 12 小时, 作为回退可以接受.
 */
internal data class GitHubFileLocation(
    val owner: String,
    val repo: String,
    val branch: String,
    val path: String,
) {
    val candidateUrls: List<String>
        get() {
            val safePath = path.trimStart('/')
            return listOf(
                "https://raw.githubusercontent.com/$owner/$repo/refs/heads/$branch/$safePath",
                "https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$safePath",
                "https://fastly.jsdelivr.net/gh/$owner/$repo@$branch/$safePath",
            )
        }
}

/**
 * A non-2xx response. zh-CN: 非 2xx 响应.
 */
internal class PluginIndexHttpStatusException(
    val code: Int,
    val url: String,
    message: String,
) : IllegalStateException(message)

/**
 * What kind of failure an index request met, for the hint shown next to the exception type.
 * zh-CN: 索引请求遇到的失败类别, 用于在异常类型旁显示的提示.
 */
enum class NetworkFailureKind(
    /** A failure of the host itself, so later files of the same refresh try the other hosts first. zh-CN: 域名本身的失败, 同一次刷新的后续文件先试其他域名. */
    val isHostWide: Boolean,
) {
    DNS(true),
    TIMEOUT(true),
    TLS(true),
    CONNECTION(true),
    HTTP(false),
    CONTENT(false),
    OTHER(false);

    companion object {
        fun of(error: Throwable): NetworkFailureKind = when (error) {
            is PluginIndexHttpStatusException -> HTTP
            is UnknownHostException -> DNS
            is SocketTimeoutException -> TIMEOUT
            is SSLException -> TLS
            is ConnectException, is NoRouteToHostException, is SocketException, is EOFException -> CONNECTION
            is JSONException -> CONTENT
            else -> OTHER
        }
    }
}

/**
 * One failed request: the host, the exception type or HTTP status, and the failure kind. No URL query, header or
 * token is kept, so it is safe for logs and dialogs.
 *
 * zh-CN: 一次失败的请求: 域名, 异常类型或 HTTP 状态, 失败类别. 不保留 URL 查询串, 请求头或令牌, 可以写进日志与对话框.
 */
data class PluginIndexFetchAttempt(
    val host: String,
    val kind: NetworkFailureKind,
    /** Simple name of the exception, for example "UnknownHostException". zh-CN: 异常的简单类名. */
    val type: String,
    val httpStatus: Int? = null,
) {
    /** "HTTP 404" or the exception type. zh-CN: "HTTP 404" 或异常类型. */
    val reason: String get() = httpStatus?.let { "HTTP $it" } ?: type

    companion object {
        fun of(url: String, error: Throwable) = PluginIndexFetchAttempt(
            host = hostOf(url),
            kind = NetworkFailureKind.of(error),
            type = error.javaClass.simpleName.ifBlank { error.javaClass.name },
            httpStatus = (error as? PluginIndexHttpStatusException)?.code,
        )

        fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url.substringBefore('/')

        /**
         * Groups hosts that failed the same way: "UnknownHostException: raw.githubusercontent.com, cdn.jsdelivr.net".
         * zh-CN: 把失败方式相同的域名合并显示.
         */
        fun summarize(attempts: List<PluginIndexFetchAttempt>): String = attempts
            .groupBy { it.reason }
            .entries.joinToString("; ") { (reason, group) -> "$reason: " + group.map { it.host }.distinct().joinToString(", ") }
    }
}

/**
 * Every candidate host of a file failed. [message] is the grouped summary of [attempts].
 * zh-CN: 文件的全部候选域名都失败了. [message] 是 [attempts] 的合并摘要.
 */
internal class PluginIndexSourcesFailedException(
    val attempts: List<PluginIndexFetchAttempt>,
    cause: Throwable? = null,
) : IOException(PluginIndexFetchAttempt.summarize(attempts), cause)

/**
 * Fetches the files of one index refresh from their candidate hosts in order. A host that failed as a host (DNS,
 * timeout, TLS, connection) moves behind the others for the rest of the refresh, so a blocked primary costs its
 * timeout once instead of once per file.
 *
 * zh-CN: 按顺序从候选域名获取一次索引刷新涉及的文件. 以域名方式失败 (DNS, 超时, TLS, 连接) 的域名在本次刷新的其余请求中排到最后,
 * 被屏蔽的主源只耗一次超时, 不会每个文件耗一次.
 */
internal class PluginIndexMirrorSession(
    private val onFallback: (failed: PluginIndexFetchAttempt, nextUrl: String) -> Unit = { _, _ -> },
) {
    private val failedHosts = linkedSetOf<String>()

    data class Fetched<T>(val value: T, val url: String, val failedAttempts: List<PluginIndexFetchAttempt>) {
        val usedFallback: Boolean get() = failedAttempts.isNotEmpty()
    }

    fun orderedUrls(location: GitHubFileLocation): List<String> =
        location.candidateUrls.sortedBy { PluginIndexFetchAttempt.hostOf(it) in failedHosts }

    fun <T> fetch(location: GitHubFileLocation, fetch: (url: String) -> T): Fetched<T> {
        val urls = orderedUrls(location)
        val attempts = mutableListOf<PluginIndexFetchAttempt>()
        var lastError: Throwable? = null
        urls.forEachIndexed { index, url ->
            try {
                return Fetched(fetch(url), url, attempts.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val attempt = PluginIndexFetchAttempt.of(url, e)
                attempts += attempt
                lastError = e
                if (attempt.kind.isHostWide) failedHosts += attempt.host
                urls.getOrNull(index + 1)?.let { onFallback(attempt, it) }
            }
        }
        throw PluginIndexSourcesFailedException(attempts, lastError)
    }
}
