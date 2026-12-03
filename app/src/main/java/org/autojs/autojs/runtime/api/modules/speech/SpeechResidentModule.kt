package org.autojs.autojs.runtime.api.modules.speech

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptGetter
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptRuntimeFields

/**
 * `speech.resident` (functions and the `enabled` / `paused` properties, no `$` name; 3-Macaw Speech roadmap D186 - D189, D194, D277) on the
 * new script module layer, mounted like `speech.speaker` ([SpeechSpeakerModule]): every member hands its arguments
 * unchanged to [SpeechResident], so values, argument errors and the module's coded errors are the same on both layers.
 *
 * zh-CN: 新脚本模块层上的 speech.resident (函数与 enabled / paused 属性, 无 $ 名称; 3-Macaw Speech 路线图 D186 - D189, D194, D277), 挂载方式同
 * speech.speaker ([SpeechSpeakerModule]): 每个成员把参数原样交给 [SpeechResident], 因此两层的取值, 参数错误与模块带错误码的错误相同.
 */
@ScriptModule(name = "resident", parent = SpeechModule::class, dollarPrefix = false)
class SpeechResidentModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { SpeechResident(runtime, ScriptRuntimeFields.speech(runtime)) }

    @ScriptFunction(arity = [0])
    fun get(vararg args: Any?): Any? = impl.get(runtime, args)

    @ScriptFunction(arity = [1])
    fun set(vararg args: Any?): Any? = impl.set(runtime, args)

    @ScriptFunction(arity = [0])
    fun pause(vararg args: Any?): Any? = impl.pause(runtime, args)

    @ScriptFunction(arity = [0])
    fun resume(vararg args: Any?): Any? = impl.resume(runtime, args)

    @ScriptFunction(arity = [0])
    fun enable(vararg args: Any?): Any? = impl.enable(runtime, args)

    @ScriptFunction(arity = [0])
    fun disable(vararg args: Any?): Any? = impl.disable(runtime, args)

    @ScriptFunction(arity = [2])
    fun on(vararg args: Any?): Any? = impl.on(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun off(vararg args: Any?): Any? = impl.off(runtime, args)

    @ScriptGetter
    fun enabled(): Any = impl.enabled()

    @ScriptGetter
    fun paused(): Any = impl.paused()

}
