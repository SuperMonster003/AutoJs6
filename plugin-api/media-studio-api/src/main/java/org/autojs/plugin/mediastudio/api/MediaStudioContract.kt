package org.autojs.plugin.mediastudio.api

/**
 * Frozen vocabulary of the media studio contract (version 2, 3-Slate Studio roadmap D20, D28, appendices C and D Q36):
 * the version, the Bundle keys every request and answer share, the closed value sets (modules, task states, stages,
 * warnings) and the host-side call timeouts. The request, result and progress keys live in [MediaStudioRequestKeys],
 * [MediaStudioResultKeys] and [MediaStudioProgressKeys], the operations in [MediaStudioOps], the ceilings in
 * [MediaStudioLimits] and the error codes in [MediaStudioErrorCodes]. Later versions may only append keys, values,
 * operations and AIDL transactions (`MediaStudioAidlOrderTest`, `MediaStudioContractTest`).
 *
 * Version 2 (2026-11-07, appendix D Q36 (b)) replaces version 1 before either side was published: `subtitlesParse`
 * answers its cues through the descriptor [MediaStudioResultKeys.CUES_FILE] instead of an inline list, so a parse is no
 * longer bound by [MediaStudioLimits.MAX_EVENT_BYTES]. Version 1 is not spoken any more (no host or plugin release
 * carries it), so both ends of the range are 2.
 *
 * zh-CN: 媒体工作室契约 (版本 2, 3-Slate Studio 路线图 D20, D28, 附录 C 与 D Q36) 的冻结词汇: 版本号, 每个请求与应答共用的 Bundle 键,
 * 闭合取值集合 (模块, 任务状态, 阶段, 警告) 与宿主侧调用超时. 请求, 结果与进度键见 [MediaStudioRequestKeys], [MediaStudioResultKeys] 与
 * [MediaStudioProgressKeys], 操作见 [MediaStudioOps], 上限见 [MediaStudioLimits], 错误码见 [MediaStudioErrorCodes]. 后续版本只能追加键,
 * 取值, 操作与 AIDL 事务. 版本 2 (2026-11-07, 附录 D Q36 (b)) 在双方发布之前取代版本 1: `subtitlesParse` 经描述符
 * [MediaStudioResultKeys.CUES_FILE] 而非内联列表返回 cue, 不再受 [MediaStudioLimits.MAX_EVENT_BYTES] 限制. 版本 1 不再使用 (没有任何宿主或插件
 * 发布版带有它), 因此范围两端都是 2.
 */
object MediaStudioContract {

    const val CONTRACT_VERSION = 2
    const val MIN_CONTRACT_VERSION = 2
    const val MAX_CONTRACT_VERSION = 2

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
