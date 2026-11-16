package org.autojs.plugin.downloadkit

import java.io.File

/** Kinds of [DownloadFailure]. zh-CN: [DownloadFailure] 的类别. */
enum class DownloadFailureKind { HTTP_STATUS, NETWORK, SIZE_MISMATCH, CHECKSUM_MISMATCH, SECURITY, OTHER }

/**
 * Facts of a failed download, for failure details (feedback-680 T2). The top-level fields describe the last URL tried:
 * [host] is its final host after redirects, [downloadedBytes] the bytes of the file on disk (the resumed part included),
 * [retries] the automatic retries on that URL. [mirrors] lists every URL tried, in order, each with its own reason (T19);
 * it has one item for a request with a single URL.
 *
 * zh-CN: 下载失败的细节, 用于失败详情 (feedback-680 T2). 顶层字段描述最后尝试的 URL: [host] 为重定向后的最终域名, [downloadedBytes] 为磁盘上文件的字节数
 * (含续传的部分), [retries] 为该 URL 上的自动重试次数. [mirrors] 按顺序列出尝试过的每个 URL 及其各自的原因 (T19); 单 URL 的请求只有一项.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
data class DownloadFailure(
    val kind: DownloadFailureKind,
    val message: String,
    val url: String,
    val host: String?,
    val httpStatus: Int? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val retries: Int = 0,
    val retryable: Boolean = false,
    val expectedSize: Long? = null,
    val actualSize: Long? = null,
    val expectedSha256: String? = null,
    val actualSha256: String? = null,
    val mirrors: List<Mirror> = emptyList(),
) {

    /** The failure of one URL of the request. zh-CN: 请求中一个 URL 的失败. */
    data class Mirror(
        val url: String,
        val host: String?,
        val kind: DownloadFailureKind,
        val message: String,
        val httpStatus: Int? = null,
        val retries: Int = 0,
    )

    fun toMirror(): Mirror = Mirror(url, host, kind, message, httpStatus, retries)

}

/** The result of a fetch. zh-CN: 获取的结果. */
sealed interface DownloadOutcome {

    /**
     * The verified file in the store; [reused] is true when no byte was downloaded for this fetch.
     * zh-CN: 仓库中已校验的文件; 本次获取没有下载任何字节时 [reused] 为真.
     */
    data class Ready(val key: String, val file: File, val sha256: String, val sizeBytes: Long, val reused: Boolean) : DownloadOutcome

    data class Failed(val failure: DownloadFailure) : DownloadOutcome

    data object Cancelled : DownloadOutcome

}
