package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `video.subtitles` of 3-Slate Studio (roadmap P1.3, appendix B.1): subtitle files through the plugin. Every member hands
 * its arguments to [VideoSubtitles].
 *
 * zh-CN: 3-Slate Studio 的 `video.subtitles` (路线图 P1.3, 附录 B.1): 经插件读写字幕文件. 每个成员把参数交给 [VideoSubtitles].
 */
@ScriptModule(name = "subtitles", parent = VideoModule::class, dollarPrefix = false)
class VideoSubtitlesModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { VideoSubtitles(runtime) }

    @ScriptFunction(arity = [1])
    fun parse(vararg args: Any?): Any? = impl.parse(runtime, args)

    @ScriptFunction(arity = [1])
    fun parseAsync(vararg args: Any?): Any? = impl.parseAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun write(vararg args: Any?): Any? = impl.write(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun writeAsync(vararg args: Any?): Any? = impl.writeAsync(runtime, args)
}
