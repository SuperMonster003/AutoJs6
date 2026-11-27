package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `alarms.ringtones` (functions, no `$` name) of 3-Chime Alarm (roadmap P1.4). Every member hands its arguments to
 * [AlarmsRingtones].
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.ringtones` (函数, 无 `$` 名称) (路线图 P1.4). 每个成员把参数交给 [AlarmsRingtones].
 */
@ScriptModule(name = "ringtones", parent = AlarmsModule::class, dollarPrefix = false)
class AlarmsRingtonesModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { AlarmsRingtones(runtime) }

    @ScriptFunction(arity = [0])
    fun list(vararg args: Any?): Any? = impl.list(runtime, args)

    @ScriptFunction(arity = [0])
    fun getDefault(vararg args: Any?): Any? = impl.getDefault(runtime, args)

}
