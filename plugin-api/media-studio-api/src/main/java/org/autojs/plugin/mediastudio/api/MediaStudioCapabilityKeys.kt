package org.autojs.plugin.mediastudio.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the capability bundle: the static part travels in `PluginInfo.capabilities`, the live part is the answer of
 * `IMediaStudioPlugin.getCapabilities` (it adds the storage permission and the library state). The host merges both,
 * the live answer winning. Keys carry the `mediaStudio` prefix because they share `PluginInfo.capabilities` with the
 * common plugin keys.
 *
 * zh-CN: 能力 Bundle 的键: 静态部分随 `PluginInfo.capabilities` 返回, 实时部分是 `IMediaStudioPlugin.getCapabilities` 的应答 (另含存储
 * 权限与大库状态). 宿主合并两者, 以实时应答为准.
 */
object MediaStudioCapabilityKeys {

    /** Long: smallest host `versionCode` (see [MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE]). */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /** Int: [MediaStudioContract.CONTRACT_VERSION] the plugin implements. */
    const val CONTRACT_VERSION = "mediaStudioContractVersion"

    /** String[]: [MediaStudioOps] names the plugin implements; the host rejects other operations before any call. */
    const val OPS = "mediaStudioOps"

    /** String[]: video encoders the device offers (`h264`, `h265`). */
    const val VIDEO_ENCODERS = "mediaStudioVideoEncoders"

    /** String[]: audio encoders the device offers (`aac`, `flac`, `opus`, `pcm`). */
    const val AUDIO_ENCODERS = "mediaStudioAudioEncoders"

    /** String[]: video output containers (`mp4`, from 1.1.0 `webm`, `mkv`). */
    const val VIDEO_OUTPUT_FORMATS = "mediaStudioVideoOutputFormats"

    /** String[]: audio output formats (`m4a`, `wav`, `flac`, `ogg`, from 1.1.0 `mp3`). */
    const val AUDIO_OUTPUT_FORMATS = "mediaStudioAudioOutputFormats"

    /** String[]: image formats of extracted frames (`png`, `jpg`, `webp`). */
    const val FRAME_FORMATS = "mediaStudioFrameFormats"

    /** String[]: subtitle formats `subtitlesParse` reads (`srt`, `ass`). */
    const val SUBTITLE_FORMATS = "mediaStudioSubtitleFormats"

    /** String[]: transition types of `compose` (roadmap D30). */
    const val TRANSITIONS = "mediaStudioTransitions"

    /** Int: [MediaStudioLimits.MAX_CONCURRENT_ENCODES] as configured on the plugin's settings screen. */
    const val MAX_CONCURRENT_ENCODES = "mediaStudioMaxConcurrentEncodes"

    /** Int: [MediaStudioLimits.MAX_TASKS_PER_TOKEN]. */
    const val MAX_TASKS_PER_TOKEN = "mediaStudioMaxTasksPerToken"

    /** Boolean (live only): the plugin holds the "all files access" permission (roadmap D9). */
    const val STORAGE_PERMISSION = "mediaStudioStoragePermission"

    /** String (live only, plugin 1.1.0): one of [LIBRARY_STATES]. */
    const val LIBRARY_STATE = "mediaStudioLibraryState"

    /** String (live only, plugin 1.1.0): version of the installed FFmpeg library. */
    const val LIBRARY_VERSION = "mediaStudioLibraryVersion"

    /** String[] (live only): warnings about the plugin state (missing encoders, low storage). */
    const val WARNINGS = "mediaStudioWarnings"

    const val LIBRARY_NOT_INSTALLED = "notInstalled"
    const val LIBRARY_INSTALLING = "installing"
    const val LIBRARY_INSTALLED = "installed"
    val LIBRARY_STATES: Set<String> = linkedSetOf(LIBRARY_NOT_INSTALLED, LIBRARY_INSTALLING, LIBRARY_INSTALLED)
}
