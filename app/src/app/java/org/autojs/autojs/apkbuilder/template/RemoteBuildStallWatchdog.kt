package org.autojs.autojs.apkbuilder.template

/**
 * Tells the build page how long the current remote build step has gone without progress, once that passes
 * [STALL_NOTICE_AFTER_MILLIS] (docs/feedback-680/ROADMAP.md P10.2 (c)). The page then shows the step and the waited
 * seconds with suggestions; the build itself keeps waiting until [RemoteBuildWaitPolicy.NO_PROGRESS_TIMEOUT_MILLIS].
 * zh-CN: 当前远程打包步骤无进度超过 [STALL_NOTICE_AFTER_MILLIS] 后, 告诉打包页已等待多久 (docs/feedback-680/ROADMAP.md
 * P10.2 (c)). 打包页据此显示当前步骤, 已等待的秒数与建议; 打包本身仍等待到 [RemoteBuildWaitPolicy.NO_PROGRESS_TIMEOUT_MILLIS].
 */
internal class RemoteBuildStallWatchdog(
    private val thresholdMillis: Long = STALL_NOTICE_AFTER_MILLIS,
) {

    init {
        require(thresholdMillis > 0L) { "Stall notice threshold must be positive." }
        require(thresholdMillis < RemoteBuildWaitPolicy.NO_PROGRESS_TIMEOUT_MILLIS) {
            "Stall notice threshold must be shorter than the no-progress timeout."
        }
    }

    private var reportedSeconds = 0L

    /**
     * The seconds to report now, in steps of [REPORT_STEP_SECONDS] (the page does not redraw every second, which keeps
     * accessibility services and UI automation from seeing a page that never settles), 0 to clear a shown notice after
     * progress resumed, or null when nothing changed.
     * zh-CN: 现在要报告的秒数, 以 [REPORT_STEP_SECONDS] 为步长 (页面不必每秒重绘, 无障碍服务与界面自动化不会看到一直在变的页面);
     * 进度恢复后返回 0 以清除已显示的提示; 没有变化时返回 null.
     */
    fun poll(nowElapsedMillis: Long, lastActivityElapsedMillis: Long): Long? {
        val stalled = stalledSeconds(nowElapsedMillis, lastActivityElapsedMillis, thresholdMillis)
        val next = stalled?.let { it - it % REPORT_STEP_SECONDS } ?: 0L
        if (next == reportedSeconds) {
            return null
        }
        reportedSeconds = next
        return next
    }

    companion object {

        const val STALL_NOTICE_AFTER_MILLIS = 90_000L

        const val REPORT_STEP_SECONDS = 5L

        /**
         * Whole seconds since [lastActivityElapsedMillis] once at least [thresholdMillis] have passed, else null.
         * zh-CN: 距 [lastActivityElapsedMillis] 至少 [thresholdMillis] 后返回已经过的整秒数, 否则返回 null.
         */
        fun stalledSeconds(
            nowElapsedMillis: Long,
            lastActivityElapsedMillis: Long,
            thresholdMillis: Long = STALL_NOTICE_AFTER_MILLIS,
        ): Long? {
            val waited = (nowElapsedMillis - lastActivityElapsedMillis).coerceAtLeast(0L)
            return if (waited >= thresholdMillis) waited / 1_000L else null
        }
    }
}
