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

    /**
     * The array of cues `{start, end, text}` (milliseconds, plain text) that `video.subtitles.parse` gives the script.
     * Since contract version 2 the plugin no longer sends it inline: the host builds it from [CUES_FILE].
     * zh-CN: `video.subtitles.parse` 交给脚本的 cue 数组 `{start, end, text}` (毫秒, 纯文本). 契约版本 2 起插件不再内联发送, 由宿主按
     * [CUES_FILE] 生成.
     */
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

    // subtitlesParse answer (contract version 2, appendix D Q36 (b)).

    /**
     * ParcelFileDescriptor (`subtitlesParse`): a read-only descriptor of a UTF-8 JSON array of cues, one object per cue
     * with [CUE_START] and [CUE_END] (integer milliseconds) and [CUE_TEXT] (the plain text, markup removed), in file
     * order, at most [MediaStudioLimits.MAX_CUES_FILE_BYTES]. The plugin may unlink the file once the descriptor is open
     * and closes its own copy after `onComplete`; the host reads the descriptor to its end, closes it and hands the
     * script [CUES]. A descriptor does not count toward [MediaStudioLimits.MAX_EVENT_BYTES] and needs no storage
     * permission on either side, so the number of cues is not bounded by the event size.
     * zh-CN: ParcelFileDescriptor (`subtitlesParse`): 只读描述符, 内容是 UTF-8 JSON 数组, 每条 cue 一个对象, 含 [CUE_START] 与 [CUE_END]
     * (整数毫秒) 和 [CUE_TEXT] (去掉标记的纯文本), 按文件顺序, 至多 [MediaStudioLimits.MAX_CUES_FILE_BYTES]. 插件打开描述符后即可删除文件,
     * 在 `onComplete` 之后关闭自己的副本; 宿主把描述符读到结尾后关闭, 再把 [CUES] 交给脚本. 描述符不计入
     * [MediaStudioLimits.MAX_EVENT_BYTES], 两侧都不需要存储权限, 因此 cue 数量不受事件大小限制.
     */
    const val CUES_FILE = "cuesFile"

    /** Long: start of a cue in milliseconds. zh-CN: cue 的开始时间 (毫秒). */
    const val CUE_START = "start"

    /** Long: end of a cue in milliseconds, exclusive, after [CUE_START]. zh-CN: cue 的结束时间 (毫秒, 不含), 晚于 [CUE_START]. */
    const val CUE_END = "end"

    /** String: text of a cue. zh-CN: cue 的文本. */
    const val CUE_TEXT = "text"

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
