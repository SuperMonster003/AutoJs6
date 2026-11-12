package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `alarms.stopwatch` (functions, no `$` name) of 3-Chime Alarm (roadmap P7.3; feature `stopwatch`). Every member hands
 * its arguments to [AlarmsStopwatch].
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.stopwatch` (函数, 无 `$` 名称) (路线图 P7.3; 功能 `stopwatch`). 每个成员把参数交给 [AlarmsStopwatch].
 */
@ScriptModule(name = "stopwatch", parent = AlarmsModule::class, dollarPrefix = false)
class AlarmsStopwatchModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { AlarmsStopwatch(runtime) }

    @ScriptFunction(arity = [0])
    fun state(vararg args: Any?): Any? = impl.state(runtime, args)

    @ScriptFunction(arity = [0])
    fun start(vararg args: Any?): Any? = impl.start(runtime, args)

    @ScriptFunction(arity = [0])
    fun pause(vararg args: Any?): Any? = impl.pause(runtime, args)

    @ScriptFunction(arity = [0])
    fun resume(vararg args: Any?): Any? = impl.resume(runtime, args)

    @ScriptFunction(arity = [0])
    fun lap(vararg args: Any?): Any? = impl.lap(runtime, args)

    @ScriptFunction(arity = [0])
    fun reset(vararg args: Any?): Any? = impl.reset(runtime, args)

}
