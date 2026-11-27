package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptModule

/**
 * `alarms.holidays` (functions, no `$` name) of 3-Chime Alarm (roadmap P8.5, appendix A 7; feature `holidays`). Every
 * member hands its arguments to [AlarmsHolidays].
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.holidays` (函数, 无 `$` 名称) (路线图 P8.5, 附录 A 7; 功能 `holidays`). 每个成员把参数交给 [AlarmsHolidays].
 */
@ScriptModule(name = "holidays", parent = AlarmsModule::class, dollarPrefix = false)
class AlarmsHolidaysModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { AlarmsHolidays(runtime) }

    @ScriptFunction(arity = [0])
    fun regions(vararg args: Any?): Any? = impl.regions(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun isHoliday(vararg args: Any?): Any? = impl.isHoliday(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun isWorkday(vararg args: Any?): Any? = impl.isWorkday(runtime, args)

    @ScriptFunction(arity = [2])
    fun list(vararg args: Any?): Any? = impl.list(runtime, args)

    @ScriptFunction(arity = [0])
    fun info(vararg args: Any?): Any? = impl.info(runtime, args)

    @ScriptFunction(arity = [0])
    fun refresh(vararg args: Any?): Any? = impl.refresh(runtime, args)

    @ScriptFunction(arity = [0])
    fun refreshAsync(vararg args: Any?): Any? = impl.refreshAsync(runtime, args)

}
