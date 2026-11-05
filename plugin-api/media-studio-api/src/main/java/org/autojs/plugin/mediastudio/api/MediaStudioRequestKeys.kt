package org.autojs.plugin.mediastudio.api

/**
 * Keys of the request bundles of `IMediaStudioPlugin.submit`, `probe` and `listTasks` (roadmap D28, appendix C.1).
 * [OPTIONS] holds the script options serialized like `JSON.stringify` would (functions such as `onProgress` dropped;
 * nested objects as Bundles, arrays as typed arrays or `ArrayList<Bundle>`); its keys are the option names of roadmap
 * appendix B, so they are not repeated here.
 *
 * zh-CN: `IMediaStudioPlugin.submit`, `probe` 与 `listTasks` 请求 Bundle 的键 (路线图 D28, 附录 C.1). [OPTIONS] 存放按 `JSON.stringify`
 * 规则序列化的脚本选项 (忽略 `onProgress` 等函数; 嵌套对象为 Bundle, 数组为类型化数组或 `ArrayList<Bundle>`), 其键就是附录 B 的选项名,
 * 这里不再重复.
 */
object MediaStudioRequestKeys {

    /** String: a [MediaStudioOps] name. */
    const val OP = "op"

    /** String[]: absolute input paths in order (one for single-input operations, several for `concat` and `audioMix`). */
    const val INPUTS = "inputs"

    /**
     * String: absolute output path, or absolute output directory for `frames`. The host fills the default of roadmap D14
     * when the script omits it; the plugin rejects an existing file with `IO_ERROR`.
     */
    const val OUTPUT = "output"

    /** Bundle: operation options (roadmap appendix B). */
    const val OPTIONS = "options"

    /**
     * Bundle (`compose` only): the timeline of roadmap appendix B.4, serialized like [OPTIONS]. Inputs referenced by the
     * timeline are also listed in [INPUTS] so the plugin can check access before decoding.
     */
    const val TIMELINE = "timeline"

    /**
     * String: opaque id of the caller (the host uses one per script execution), at most
     * [MediaStudioLimits.MAX_HOST_TOKEN_CHARS] characters. Tasks are counted and listed per token (roadmap D28).
     */
    const val HOST_TOKEN = "hostToken"

    /** String: one of [MediaStudioContract.ORIGINS]; absent means [MediaStudioContract.ORIGIN_SCRIPT]. */
    const val ORIGIN = "origin"

    /** String (`probe`): absolute path of the file to inspect. */
    const val PATH = "path"

    /** Boolean: register the output in MediaStore after success (default true, roadmap D14). */
    const val REGISTER_MEDIA = "registerMedia"
}
