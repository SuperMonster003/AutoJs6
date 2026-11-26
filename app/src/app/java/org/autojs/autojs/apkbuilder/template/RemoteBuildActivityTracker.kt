package org.autojs.autojs.apkbuilder.template

import java.util.concurrent.atomic.AtomicLong

/**
 * The last activity of a remote build session, which the stall watchdog ([RemoteBuildStallWatchdog]) and the wait
 * policy ([RemoteBuildWaitPolicy]) measure from (docs/feedback-680/ROADMAP.md P10.2 (c), P25.2, T11).
 *
 * Every progress counts, a heartbeat of the template included: a heartbeat repeats the step still running, so a long
 * signing that keeps beating is never taken for a stall, and a template that stops beating (frozen or killed) is
 * noticed 90 s after its last beat. Templates without heartbeats (1.2.x) are measured from their last progress as
 * before. zh-CN: 远程构建会话最近一次活动的时间, 停滞看门狗与等待策略都以它为准 (P10.2 (c), P25.2, T11). 所有进度都算,
 * 包括模板的心跳: 心跳重复仍在进行的步骤, 所以持续心跳的长时间签名不会被当成停滞, 而心跳停止 (被冻结或被杀) 后 90 s
 * 照常提示. 没有心跳的模板 (1.2.x) 照旧以最后一次进度为准.
 */
internal class RemoteBuildActivityTracker(
    private val elapsedRealtime: () -> Long,
) {

    private val lastActivityElapsedMillis = AtomicLong(elapsedRealtime())

    /** The last non-blank progress title (untranslated), null before any. zh-CN: 最近一次非空的进度标题 (未翻译). */
    @Volatile
    var lastStepTitle: String? = null
        private set

    fun onProgress(title: String?) {
        lastActivityElapsedMillis.set(elapsedRealtime())
        title?.takeIf { it.isNotBlank() }?.let { lastStepTitle = it }
    }

    fun onCompleted() {
        lastActivityElapsedMillis.set(elapsedRealtime())
    }

    fun lastActivityElapsedMillis(): Long = lastActivityElapsedMillis.get()
}
