package org.autojs.plugin.downloadkit

/**
 * Callbacks of [DownloadFetcher.fetch]; they run in the coroutine (or, for [DownloadFetcher.fetchBlocking], the thread)
 * that called it, and the download does not wait for them: events wait in the caller's mailbox, and of a run of progress
 * events only the first and the newest are kept. An exception thrown by a callback only stops the updates of that caller.
 *
 * zh-CN: [DownloadFetcher.fetch] 的回调; 在调用它的协程 (对 [DownloadFetcher.fetchBlocking] 而言为调用线程) 中运行, 下载不等待它们: 事件先进入调用方的
 * 信箱, 连续的进度事件只保留第一个与最新的一个. 回调抛出的异常只会让该调用方不再收到更新.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
interface DownloadListener {

    /** A cached file is being checked (hashing). zh-CN: 正在检查缓存的文件 (计算哈希). */
    suspend fun onVerifying(checkedBytes: Long, totalBytes: Long) {}

    /** Download progress; it starts at the bytes already in the `.part` (total is -1 when unknown). zh-CN: 下载进度; 从 `.part` 中已有的字节数起步 (未知总长为 -1). */
    suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) {}

    /** An automatic retry on the same URL after [delayMillis]. zh-CN: [delayMillis] 之后在同一个 URL 上自动重试. */
    suspend fun onRetry(retry: Int, delayMillis: Long, failure: DownloadFailure) {}

    /** The next mirror [url] (index [mirrorIndex] of the request) takes over after [failure]. zh-CN: [failure] 之后由下一个镜像 [url] (请求中的第 [mirrorIndex] 项) 接手. */
    suspend fun onMirrorChanged(mirrorIndex: Int, url: String, failure: DownloadFailure) {}

    companion object {

        @JvmField
        val NONE: DownloadListener = object : DownloadListener {}

        /** A listener of the progress only. zh-CN: 只关心进度的监听器. */
        @JvmStatic
        fun ofProgress(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit): DownloadListener = object : DownloadListener {
            override suspend fun onProgress(downloadedBytes: Long, totalBytes: Long) = onProgress(downloadedBytes, totalBytes)
        }

    }

}
