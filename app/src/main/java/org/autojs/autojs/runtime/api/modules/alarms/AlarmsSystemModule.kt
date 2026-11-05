package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `alarms.system` (functions, no `$` name) of 3-Chime Alarm (roadmap P1.5): the system clock app through `AlarmClock`
 * Intents, usable without the plugin. Every member hands its arguments to [AlarmsSystem].
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.system` (函数, 无 `$` 名称) (路线图 P1.5): 以 `AlarmClock` Intent 使用系统时钟应用, 不需要插件.
 * 每个成员把参数交给 [AlarmsSystem].
 */
@ScriptModule(name = "system", parent = AlarmsModule::class, dollarPrefix = false)
class AlarmsSystemModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { AlarmsSystem(runtime) }

    @ScriptFunction(arity = [1])
    fun setAlarm(vararg args: Any?): Any? = impl.setAlarm(runtime, args)

    @ScriptFunction(arity = [1])
    fun setTimer(vararg args: Any?): Any? = impl.setTimer(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun showAlarms(vararg args: Any?): Any? = impl.showAlarms(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun showTimers(vararg args: Any?): Any? = impl.showTimers(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun dismissAlarm(vararg args: Any?): Any? = impl.dismissAlarm(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun snoozeAlarm(vararg args: Any?): Any? = impl.snoozeAlarm(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun dismissTimer(vararg args: Any?): Any? = impl.dismissTimer(runtime, args)

    @ScriptFunction(arity = [0])
    fun next(vararg args: Any?): Any? = impl.next(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun handlers(vararg args: Any?): Any? = impl.handlers(runtime, args)

}
