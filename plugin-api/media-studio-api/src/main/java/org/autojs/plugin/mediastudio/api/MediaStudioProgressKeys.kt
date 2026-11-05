package org.autojs.plugin.mediastudio.api

/**
 * Keys of the `onProgress` bundle; the script's `options.onProgress(progress)` receives `{percent, stage, etaMillis,
 * taskId}` (roadmap appendix B.1). The plugin reports at most one progress per
 * [MediaStudioLimits.MIN_PROGRESS_INTERVAL_MILLIS] and task.
 *
 * zh-CN: `onProgress` Bundle 的键; 脚本的 `options.onProgress(progress)` 收到 `{percent, stage, etaMillis, taskId}` (路线图附录 B.1). 插件每个
 * 任务最多每 [MediaStudioLimits.MIN_PROGRESS_INTERVAL_MILLIS] 报告一次进度.
 */
object MediaStudioProgressKeys {

    /** Double: 0 - 100, never decreasing within one task. */
    const val PERCENT = "percent"

    /** String: one of [MediaStudioContract.STAGES]. */
    const val STAGE = "stage"

    /** Long: estimated remaining milliseconds; -1 when unknown. */
    const val ETA_MILLIS = "etaMillis"

    /** Int: the task id, repeated so the script callback needs no closure. */
    const val TASK_ID = "taskId"

    val ALL: List<String> = listOf(PERCENT, STAGE, ETA_MILLIS, TASK_ID)
}
