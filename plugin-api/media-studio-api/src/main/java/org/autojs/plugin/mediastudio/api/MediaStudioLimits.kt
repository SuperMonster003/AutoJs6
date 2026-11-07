package org.autojs.plugin.mediastudio.api

/**
 * Ceilings, warning thresholds and defaults shared by the host and the plugin (roadmap D28 - D33, appendix D Q6). Both
 * sides check the ceilings; the warning thresholds never reject a task, they add a code of
 * [MediaStudioContract.WARNINGS] to the result.
 *
 * zh-CN: 宿主与插件共用的上限, 警告阈值与默认值 (路线图 D28 - D33, 附录 D Q6). 两侧都检查上限; 警告阈值从不拒绝任务, 只在结果中追加
 * [MediaStudioContract.WARNINGS] 的代码.
 */
object MediaStudioLimits {

    /** Encodes running at once across the whole plugin; further tasks wait in the queue (roadmap D28). */
    const val MAX_CONCURRENT_ENCODES = 2

    /** Unfinished tasks of one host token; one more is rejected with `TASK_LIMIT` (roadmap D28). */
    const val MAX_TASKS_PER_TOKEN = 4

    /** 2 GiB: an input or output above it yields [MediaStudioContract.WARNING_OUTPUT_LARGE] (appendix D Q6). */
    const val OUTPUT_SIZE_WARNING_BYTES = 2L * 1024 * 1024 * 1024

    /** 60 minutes: an input or output longer than it yields [MediaStudioContract.WARNING_DURATION_LONG] (appendix D Q6). */
    const val DURATION_WARNING_MILLIS = 60L * 60 * 1000

    // GIF (roadmap D32).

    /** Frames of one GIF; more are rejected with `LIMIT_EXCEEDED`. */
    const val MAX_GIF_FRAMES = 600
    const val DEFAULT_GIF_FPS = 10
    const val DEFAULT_GIF_WIDTH = 480

    // Speed factor (roadmap appendix B.1).

    const val MIN_SPEED_FACTOR = 0.25
    const val MAX_SPEED_FACTOR = 8.0

    // Transitions (roadmap D30).

    const val MIN_TRANSITION_MILLIS = 100L
    const val MAX_TRANSITION_MILLIS = 3_000L
    const val DEFAULT_TRANSITION_MILLIS = 500L

    // Request size.

    /** Inputs of one request (`concat`, `audio.mix`, the clips of one `compose` timeline). */
    const val MAX_INPUTS = 256

    /** Characters of [MediaStudioRequestKeys.HOST_TOKEN]. */
    const val MAX_HOST_TOKEN_CHARS = 128

    /** Characters of [MediaStudioContract.KEY_ERROR_MESSAGE]; longer details are cut. */
    const val MAX_ERROR_MESSAGE_CHARS = 4_096

    /**
     * Serialized size of one progress, result or error bundle, well below the Binder transaction buffer. File descriptors
     * in a bundle ([MediaStudioResultKeys.CUES_FILE]) cross Binder as handles and do not count.
     */
    const val MAX_EVENT_BYTES = 256 * 1024

    /**
     * 64 MiB: content of one [MediaStudioResultKeys.CUES_FILE]. The plugin reads subtitle files of at most 16 MiB, whose
     * cues stay far below it; the host refuses a larger file with `LIMIT_EXCEEDED` (contract version 2).
     */
    const val MAX_CUES_FILE_BYTES = 64L * 1024 * 1024

    /** Minimum interval between two `onProgress` calls of one task. */
    const val MIN_PROGRESS_INTERVAL_MILLIS = 200L
}
