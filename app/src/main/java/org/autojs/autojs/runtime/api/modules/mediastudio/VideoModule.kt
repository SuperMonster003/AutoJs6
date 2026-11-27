package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptInstall
import org.autojs.autojs.runtime.api.modules.ScriptInstallNames
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptModuleInstallation
import org.autojs.autojs.runtime.api.modules.ScriptPluginBackends

/**
 * `video` / `$video` (functions; MediaStudioError as a data property; sub-module `subtitles`, `VideoSubtitlesModule`) of
 * 3-Slate Studio (roadmap P1.3, appendix B.1; Rhino only, board Q22). Every member hands its arguments to `Video`.
 *
 * zh-CN: 3-Slate Studio 的 `video` / `$video` (函数; MediaStudioError 为数据属性; 子模块 `subtitles`, 见 `VideoSubtitlesModule`) (路线图 P1.3,
 * 附录 B.1; 仅 Rhino, 看板 Q22). 每个成员把参数交给 `Video`.
 */
@ScriptModule(name = "video")
class VideoModule(private val runtime: ScriptRuntime) {

    private val impl: VideoBackend by lazy { ScriptPluginBackends.delegate.video(runtime) }

    @ScriptInstall(names = [ScriptInstallNames(["MediaStudioError"])])
    fun install(installation: ScriptModuleInstallation) = installation.onBuilt { AugmentMembers.defineProperties(impl.scriptProperties, it) }

    @ScriptFunction(arity = [0])
    fun isAvailable(vararg args: Any?): Any? = impl.isAvailable(runtime, args)

    @ScriptFunction(arity = [0])
    fun version(vararg args: Any?): Any? = impl.version(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun record(vararg args: Any?): Any? = impl.record(runtime, args)

    @ScriptFunction(arity = [0])
    fun tasks(vararg args: Any?): Any? = impl.tasks(runtime, args)

    @ScriptFunction(arity = [0])
    fun cancelAll(vararg args: Any?): Any? = impl.cancelAll(runtime, args)

    @ScriptFunction(arity = [1])
    fun probe(vararg args: Any?): Any? = impl.probe(runtime, args)

    @ScriptFunction(arity = [1])
    fun probeAsync(vararg args: Any?): Any? = impl.probeAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun trim(vararg args: Any?): Any? = impl.trim(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun trimAsync(vararg args: Any?): Any? = impl.trimAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun concat(vararg args: Any?): Any? = impl.concat(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun concatAsync(vararg args: Any?): Any? = impl.concatAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun speed(vararg args: Any?): Any? = impl.speed(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun speedAsync(vararg args: Any?): Any? = impl.speedAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun transform(vararg args: Any?): Any? = impl.transform(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun transformAsync(vararg args: Any?): Any? = impl.transformAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun overlay(vararg args: Any?): Any? = impl.overlay(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun overlayAsync(vararg args: Any?): Any? = impl.overlayAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun frames(vararg args: Any?): Any? = impl.frames(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun framesAsync(vararg args: Any?): Any? = impl.framesAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun frame(vararg args: Any?): Any? = impl.frame(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun frameAsync(vararg args: Any?): Any? = impl.frameAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun thumbnail(vararg args: Any?): Any? = impl.thumbnail(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun thumbnailAsync(vararg args: Any?): Any? = impl.thumbnailAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun toGif(vararg args: Any?): Any? = impl.toGif(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun toGifAsync(vararg args: Any?): Any? = impl.toGifAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun extractAudio(vararg args: Any?): Any? = impl.extractAudio(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun extractAudioAsync(vararg args: Any?): Any? = impl.extractAudioAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun removeAudio(vararg args: Any?): Any? = impl.removeAudio(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun removeAudioAsync(vararg args: Any?): Any? = impl.removeAudioAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun transcode(vararg args: Any?): Any? = impl.transcode(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun transcodeAsync(vararg args: Any?): Any? = impl.transcodeAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun compose(vararg args: Any?): Any? = impl.compose(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun composeAsync(vararg args: Any?): Any? = impl.composeAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun burnSubtitles(vararg args: Any?): Any? = impl.burnSubtitles(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun burnSubtitlesAsync(vararg args: Any?): Any? = impl.burnSubtitlesAsync(runtime, args)
}
