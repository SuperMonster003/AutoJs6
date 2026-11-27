package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable

/**
 * The failures of the `video` / `audio` members of a packaged app that need the 3-Slate Studio plugin
 * (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221): `MediaStudioError` with the code `PACKAGED_APP_UNAVAILABLE` and the text
 * "only available in AutoJs6" (P6.10), whether or not the plugin is installed. [MediaStudioJsErrors] keeps the code, since
 * the error is built here as it is, not normalized by [MediaStudioErrorMapper] (which knows the plugin codes only).
 *
 * zh-CN: 打包应用中需要 3-Slate Studio 插件的 `video` / `audio` 成员的失败 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221): 错误码为
 * `PACKAGED_APP_UNAVAILABLE`, 文字为 "只在 AutoJs6 中可用" (P6.10) 的 `MediaStudioError`, 与插件是否安装无关. [MediaStudioJsErrors] 保留这个
 * 错误码, 因为错误在这里原样构造, 不经 [MediaStudioErrorMapper] 归一 (它只认插件的错误码).
 */
internal object PackagedAppMediaStudio {

    /** The failure of [member], e.g. `video.trim: only available in AutoJs6, not in packaged applications.`. zh-CN: [member] 的失败. */
    fun failure(member: String): MediaStudioPluginException = PackagedAppUnavailable.coded(member) { code, message -> MediaStudioPluginException(MediaStudioError(code, message)) }
}

/**
 * The `video` members of a packaged app (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221). `record` runs the host's screen
 * recording kernel as in AutoJs6; `isAvailable()` is false and `cancelAll()` cancels nothing (0), since no processing task
 * can start; `version`, `tasks` and the processing methods throw `MediaStudioError` with the code `PACKAGED_APP_UNAVAILABLE`,
 * and their `Async` forms return a Promise rejected with it.
 *
 * zh-CN: 打包应用的 `video` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221). `record` 与 AutoJs6 中一样运行宿主的录屏内核; `isAvailable()` 为
 * false, `cancelAll()` 什么也不取消 (0), 因为加工任务无法开始; `version`, `tasks` 与加工方法抛出错误码为 `PACKAGED_APP_UNAVAILABLE` 的
 * `MediaStudioError`, 其 `Async` 形态返回以它拒绝的 Promise.
 */
@Suppress("UNUSED_PARAMETER")
internal class PackagedAppVideo(private val scriptRuntime: ScriptRuntime) : ArgumentGuards(), VideoBackend {

    private val calls = MediaRecordingCalls(scriptRuntime)

    private val recordings = MediaRecordings(calls)

    override val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(MediaStudioJsErrors.NAME to MediaStudioJsErrors.constructor(scriptRuntime))
    }

    override fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { false } }

    override fun version(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.version")

    override fun record(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        calls.refuseUiThread(MediaRecordings.METHOD_VIDEO)
        ensureArgumentsAtMost(args, 2) { a -> recordings.video(a) }
    }

    override fun tasks(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.tasks")

    override fun cancelAll(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { 0.0 } }

    override fun probe(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.probe")

    override fun probeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.probeAsync"))

    override fun trim(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.trim")

    override fun trimAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.trimAsync"))

    override fun concat(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.concat")

    override fun concatAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.concatAsync"))

    override fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.speed")

    override fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.speedAsync"))

    override fun transform(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.transform")

    override fun transformAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.transformAsync"))

    override fun overlay(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.overlay")

    override fun overlayAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.overlayAsync"))

    override fun frames(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.frames")

    override fun framesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.framesAsync"))

    override fun frame(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.frame")

    override fun frameAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.frameAsync"))

    override fun thumbnail(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.thumbnail")

    override fun thumbnailAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.thumbnailAsync"))

    override fun toGif(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.toGif")

    override fun toGifAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.toGifAsync"))

    override fun extractAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.extractAudio")

    override fun extractAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.extractAudioAsync"))

    override fun removeAudio(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.removeAudio")

    override fun removeAudioAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.removeAudioAsync"))

    override fun transcode(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.transcode")

    override fun transcodeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.transcodeAsync"))

    override fun compose(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.compose")

    override fun composeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.composeAsync"))

    override fun burnSubtitles(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("video.burnSubtitles")

    override fun burnSubtitlesAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("video.burnSubtitlesAsync"))

    private fun unavailable(member: String): Nothing = calls.guarded { throw failure(member) }

    private fun failure(member: String) = PackagedAppMediaStudio.failure(member)
}

/**
 * The `audio` members of a packaged app (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221): as [PackagedAppVideo], with the
 * host's audio recording kernel behind `record`.
 *
 * zh-CN: 打包应用的 `audio` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q221): 与 [PackagedAppVideo] 相同, `record` 背后是宿主的录音内核.
 */
@Suppress("UNUSED_PARAMETER")
internal class PackagedAppAudio(private val scriptRuntime: ScriptRuntime) : ArgumentGuards(), AudioBackend {

    private val calls = MediaRecordingCalls(scriptRuntime)

    private val recordings = MediaRecordings(calls)

    override val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(MediaStudioJsErrors.NAME to MediaStudioJsErrors.constructor(scriptRuntime))
    }

    override fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { false } }

    override fun version(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.version")

    override fun record(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        calls.refuseUiThread(MediaRecordings.METHOD_AUDIO)
        ensureArgumentsAtMost(args, 2) { a -> recordings.audio(a) }
    }

    override fun tasks(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.tasks")

    override fun cancelAll(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { 0.0 } }

    override fun probe(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.probe")

    override fun probeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.probeAsync"))

    override fun trim(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.trim")

    override fun trimAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.trimAsync"))

    override fun concat(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.concat")

    override fun concatAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.concatAsync"))

    override fun mix(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.mix")

    override fun mixAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.mixAsync"))

    override fun volume(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.volume")

    override fun volumeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.volumeAsync"))

    override fun convert(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.convert")

    override fun convertAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.convertAsync"))

    override fun speed(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("audio.speed")

    override fun speedAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.rejected(failure("audio.speedAsync"))

    private fun unavailable(member: String): Nothing = calls.guarded { throw failure(member) }

    private fun failure(member: String) = PackagedAppMediaStudio.failure(member)
}
