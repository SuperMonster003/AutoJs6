package org.autojs.plugin.mediastudio.api

/**
 * Frozen vocabulary of the media studio contract (version 1, 3-Slate Studio roadmap D20, D28, appendix C): the version,
 * the Bundle keys every request and answer share, the closed value sets (modules, task states, stages, warnings) and the
 * host-side call timeouts. The request, result and progress keys live in [MediaStudioRequestKeys],
 * [MediaStudioResultKeys] and [MediaStudioProgressKeys], the operations in [MediaStudioOps], the ceilings in
 * [MediaStudioLimits] and the error codes in [MediaStudioErrorCodes]. Later versions may only append keys, values,
 * operations and AIDL transactions (`MediaStudioAidlOrderTest`, `MediaStudioContractTest`).
 *
 * zh-CN: 媒体工作室契约 (版本 1, 3-Slate Studio 路线图 D20, D28, 附录 C) 的冻结词汇: 版本号, 每个请求与应答共用的 Bundle 键, 闭合取值集合
 * (模块, 任务状态, 阶段, 警告) 与宿主侧调用超时. 请求, 结果与进度键见 [MediaStudioRequestKeys], [MediaStudioResultKeys] 与
 * [MediaStudioProgressKeys], 操作见 [MediaStudioOps], 上限见 [MediaStudioLimits], 错误码见 [MediaStudioErrorCodes]. 后续版本只能追加键,
 * 取值, 操作与 AIDL 事务.
 */
object MediaStudioContract {

    const val CONTRACT_VERSION = 1
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = 1

    fun supportsContractVersion(version: Int): Boolean = version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    // Bundle keys every request and answer share.

    /** Int: contract version of the writer (every request, answer, progress and error bundle). */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    /** String: a [MediaStudioErrorCodes] code; present in a Bundle answer or an `onError` bundle only on failure. */
    const val KEY_ERROR_CODE = "errorCode"

    /** String: human-readable detail of [KEY_ERROR_CODE] (at most [MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS]). */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    // Script modules (roadmap D6).

    const val MODULE_VIDEO = "video"
    const val MODULE_AUDIO = "audio"
    val MODULES: Set<String> = linkedSetOf(MODULE_VIDEO, MODULE_AUDIO)

    // Task states: MediaStudioResultKeys.TASK_STATE.

    const val TASK_QUEUED = "queued"
    const val TASK_RUNNING = "running"
    const val TASK_COMPLETED = "completed"
    const val TASK_FAILED = "failed"
    const val TASK_CANCELLED = "cancelled"
    val TASK_STATES: Set<String> = linkedSetOf(TASK_QUEUED, TASK_RUNNING, TASK_COMPLETED, TASK_FAILED, TASK_CANCELLED)

    /** States after which a task reports nothing more. */
    val FINAL_TASK_STATES: Set<String> = linkedSetOf(TASK_COMPLETED, TASK_FAILED, TASK_CANCELLED)

    // Stages: MediaStudioProgressKeys.STAGE. A plugin reports the stages its operation passes through, in this order.

    const val STAGE_QUEUED = "queued"
    const val STAGE_PROBING = "probing"
    const val STAGE_DECODING = "decoding"
    const val STAGE_ENCODING = "encoding"
    const val STAGE_MUXING = "muxing"
    const val STAGE_WRITING = "writing"
    val STAGES: Set<String> = linkedSetOf(STAGE_QUEUED, STAGE_PROBING, STAGE_DECODING, STAGE_ENCODING, STAGE_MUXING, STAGE_WRITING)

    // Who submitted a task: MediaStudioRequestKeys.ORIGIN, so the plugin's own studio screen and scripts share the queue.

    const val ORIGIN_SCRIPT = "script"
    const val ORIGIN_STUDIO = "studio"
    val ORIGINS: Set<String> = linkedSetOf(ORIGIN_SCRIPT, ORIGIN_STUDIO)

    // Warnings: MediaStudioResultKeys.WARNINGS (roadmap D29, appendix D Q6). They never interrupt a task.

    /** An input or the output exceeds [MediaStudioLimits.OUTPUT_SIZE_WARNING_BYTES]. */
    const val WARNING_OUTPUT_LARGE = "OUTPUT_LARGE"

    /** An input or the output lasts longer than [MediaStudioLimits.DURATION_WARNING_MILLIS]. */
    const val WARNING_DURATION_LONG = "DURATION_LONG"

    val WARNINGS: Set<String> = linkedSetOf(WARNING_OUTPUT_LARGE, WARNING_DURATION_LONG)

    // Host-side call timeouts.

    /** Synchronous calls (`getInfo`, `getCapabilities`, `submit`, `cancel`, `listTasks`). */
    const val CALL_TIMEOUT_MS = 10_000L

    /** `probe` may parse a large container. */
    const val PROBE_TIMEOUT_MS = 30_000L
}
