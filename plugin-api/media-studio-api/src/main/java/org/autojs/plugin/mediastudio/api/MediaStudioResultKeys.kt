package org.autojs.plugin.mediastudio.api

/**
 * Keys of `onComplete` results, `probe` answers and `listTasks` answers (roadmap appendix B.3). The script receives a
 * result with the same field names.
 *
 * zh-CN: `onComplete` 结果, `probe` 应答与 `listTasks` 应答的键 (路线图附录 B.3). 脚本拿到的结果字段名相同.
 */
object MediaStudioResultKeys {

    // Processing result (appendix B.3): {path, durationMillis, width?, height?, sizeBytes, mime, codec?, warnings}.

    /** String: absolute path of the output file. */
    const val PATH = "path"

    /** String[]: output paths of `frames`, in frame order. */
    const val PATHS = "paths"

    const val DURATION_MILLIS = "durationMillis"

    /** Int: present for video and image outputs. */
    const val WIDTH = "width"

    /** Int: present for video and image outputs. */
    const val HEIGHT = "height"

    const val SIZE_BYTES = "sizeBytes"

    /** String: MIME type of the output container (`video/mp4`, `audio/mp4`, `image/gif`, ...). */
    const val MIME = "mime"

    /** String: main codec of the output (`h264`, `h265`, `aac`, ...); absent for GIF and images. */
    const val CODEC = "codec"

    /** String[]: codes of [MediaStudioContract.WARNINGS] plus free-text notes (ignored ASS tags, roadmap D31); empty when none. */
    const val WARNINGS = "warnings"

    /** Bundle[] (`subtitlesParse`): cues `{start, end, text}` in milliseconds. */
    const val CUES = "cues"

    // Probe answer: the processing keys above plus the stream details.

    const val ROTATION = "rotation"
    const val FRAME_RATE = "frameRate"
    const val BIT_RATE = "bitRate"
    const val VIDEO_CODEC = "videoCodec"
    const val AUDIO_CODEC = "audioCodec"
    const val SAMPLE_RATE = "sampleRate"
    const val CHANNELS = "channels"
    const val HAS_VIDEO = "hasVideo"
    const val HAS_AUDIO = "hasAudio"

    /** Bundle[]: one bundle per track, keyed by [MIME], [CODEC], [WIDTH], [HEIGHT], [SAMPLE_RATE], [CHANNELS], [BIT_RATE], [LANGUAGE]. */
    const val TRACKS = "tracks"

    const val LANGUAGE = "language"

    // listTasks answer.

    /** Bundle[]: one bundle per task, keyed by the TASK_* keys below, in submit order. */
    const val TASKS = "tasks"

    const val TASK_ID = "taskId"

    /** String: the [MediaStudioOps] name. */
    const val TASK_OP = "op"

    /** String: one of [MediaStudioContract.TASK_STATES]. */
    const val TASK_STATE = "state"

    /** Double: 0 - 100. */
    const val TASK_PERCENT = "percent"

    /** String: one of [MediaStudioContract.STAGES]. */
    const val TASK_STAGE = "stage"

    /** String: the request's [MediaStudioRequestKeys.OUTPUT]. */
    const val TASK_OUTPUT = "output"

    /** String: the request's [MediaStudioRequestKeys.ORIGIN]. */
    const val TASK_ORIGIN = "origin"

    /** Long: wall-clock milliseconds when the task was queued. */
    const val TASK_SUBMITTED_AT = "submittedAt"
}
