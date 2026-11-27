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
 * `audio` / `$audio` (functions; MediaStudioError as a data property) of 3-Slate Studio (roadmap P1.3, appendix B.2; Rhino
 * only, board Q22). Every member hands its arguments to `Audio`.
 *
 * zh-CN: 3-Slate Studio 的 `audio` / `$audio` (函数; MediaStudioError 为数据属性) (路线图 P1.3, 附录 B.2; 仅 Rhino, 看板 Q22). 每个成员把参数交给 `Audio`.
 */
@ScriptModule(name = "audio")
class AudioModule(private val runtime: ScriptRuntime) {

    private val impl: AudioBackend by lazy { ScriptPluginBackends.delegate.audio(runtime) }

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
    fun mix(vararg args: Any?): Any? = impl.mix(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun mixAsync(vararg args: Any?): Any? = impl.mixAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun volume(vararg args: Any?): Any? = impl.volume(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun volumeAsync(vararg args: Any?): Any? = impl.volumeAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun convert(vararg args: Any?): Any? = impl.convert(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun convertAsync(vararg args: Any?): Any? = impl.convertAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun speed(vararg args: Any?): Any? = impl.speed(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun speedAsync(vararg args: Any?): Any? = impl.speedAsync(runtime, args)
}
