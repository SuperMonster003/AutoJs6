package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `alarms.timers` (functions, no `$` name) of 3-Chime Alarm (roadmap P7.3; feature `timers`). Every member hands its
 * arguments to [AlarmsTimers].
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.timers` (函数, 无 `$` 名称) (路线图 P7.3; 功能 `timers`). 每个成员把参数交给 [AlarmsTimers].
 */
@ScriptModule(name = "timers", parent = AlarmsModule::class, dollarPrefix = false)
class AlarmsTimersModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { AlarmsTimers(runtime) }

    @ScriptFunction(arity = [1, 2])
    fun start(vararg args: Any?): Any? = impl.start(runtime, args)

    @ScriptFunction(arity = [1])
    fun get(vararg args: Any?): Any? = impl.get(runtime, args)

    @ScriptFunction(arity = [0])
    fun list(vararg args: Any?): Any? = impl.list(runtime, args)

    @ScriptFunction(arity = [1])
    fun pause(vararg args: Any?): Any? = impl.pause(runtime, args)

    @ScriptFunction(arity = [1])
    fun resume(vararg args: Any?): Any? = impl.resume(runtime, args)

    @ScriptFunction(arity = [2])
    fun addTime(vararg args: Any?): Any? = impl.addTime(runtime, args)

    @ScriptFunction(arity = [1])
    fun reset(vararg args: Any?): Any? = impl.reset(runtime, args)

    @ScriptFunction(arity = [1])
    fun cancel(vararg args: Any?): Any? = impl.cancel(runtime, args)

}
