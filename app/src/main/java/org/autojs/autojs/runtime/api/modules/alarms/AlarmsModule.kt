package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptInstall
import org.autojs.autojs.runtime.api.modules.ScriptInstallNames
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptModuleInstallation
import org.autojs.autojs.runtime.api.modules.ScriptPluginBackends

/**
 * `alarms` / `$alarms` (functions; AlarmError as a data property; sub-modules `ringtones`, `AlarmsRingtonesModule`,
 * `system`, [AlarmsSystemModule], P1.5, `timers`, `AlarmsTimersModule`, and `stopwatch`, `AlarmsStopwatchModule`, P7.3,
 * and `holidays`, `AlarmsHolidaysModule`, P8.5) of 3-Chime Alarm (roadmap P1.4; Rhino only, Q7). Every member hands its
 * arguments to an [AlarmsBackend]: `Alarms` in AutoJs6, [PackagedAppAlarms] in packaged apps (docs/inrt-slim/ROADMAP.md
 * P6.26).
 *
 * zh-CN: 3-Chime Alarm 的 `alarms` / `$alarms` (函数; AlarmError 为数据属性; 子模块 `ringtones`, 见 `AlarmsRingtonesModule`, `system`, 见
 * [AlarmsSystemModule], P1.5, `timers`, 见 `AlarmsTimersModule`, 与 `stopwatch`, 见 `AlarmsStopwatchModule`, P7.3, 以及 `holidays`, 见
 * `AlarmsHolidaysModule`, P8.5) (路线图 P1.4; 仅 Rhino, Q7). 每个成员把参数交给 [AlarmsBackend]: AutoJs6 中为 `Alarms`, 打包应用中为
 * [PackagedAppAlarms] (docs/inrt-slim/ROADMAP.md P6.26).
 */
@ScriptModule(name = "alarms")
class AlarmsModule(private val runtime: ScriptRuntime) {

    private val impl: AlarmsBackend by lazy { ScriptPluginBackends.delegate.alarms(runtime) }

    @ScriptInstall(names = [ScriptInstallNames(["AlarmError"])])
    fun install(installation: ScriptModuleInstallation) = installation.onBuilt {
        AugmentMembers.defineProperties(listOf<Pair<Any, Any?>>(AlarmsJsErrors.NAME to AlarmsJsErrors.constructor(runtime)), it)
    }

    @ScriptFunction(arity = [0])
    fun isAvailable(vararg args: Any?): Any? = impl.isAvailable(runtime, args)

    @ScriptFunction(arity = [0])
    fun capabilities(vararg args: Any?): Any? = impl.capabilities(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun openPlugin(vararg args: Any?): Any? = impl.openPlugin(runtime, args)

    @ScriptFunction(arity = [1])
    fun add(vararg args: Any?): Any? = impl.add(runtime, args)

    @ScriptFunction(arity = [1])
    fun get(vararg args: Any?): Any? = impl.get(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun list(vararg args: Any?): Any? = impl.list(runtime, args)

    @ScriptFunction(arity = [2])
    fun update(vararg args: Any?): Any? = impl.update(runtime, args)

    @ScriptFunction(arity = [1])
    fun remove(vararg args: Any?): Any? = impl.remove(runtime, args)

    @ScriptFunction(arity = [2])
    fun setEnabled(vararg args: Any?): Any? = impl.setEnabled(runtime, args)

    @ScriptFunction(arity = [1])
    fun skipNext(vararg args: Any?): Any? = impl.skipNext(runtime, args)

    @ScriptFunction(arity = [1])
    fun cancelSkip(vararg args: Any?): Any? = impl.cancelSkip(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun upcoming(vararg args: Any?): Any? = impl.upcoming(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun preview(vararg args: Any?): Any? = impl.preview(runtime, args)

    @ScriptFunction(arity = [0])
    fun ringing(vararg args: Any?): Any? = impl.ringing(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun dismiss(vararg args: Any?): Any? = impl.dismiss(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun snooze(vararg args: Any?): Any? = impl.snooze(runtime, args)

    @ScriptFunction(arity = [2])
    fun on(vararg args: Any?): Any? = impl.on(runtime, args)

    @ScriptFunction(arity = [2])
    fun once(vararg args: Any?): Any? = impl.once(runtime, args)

    @ScriptFunction(arity = [0, 2])
    fun off(vararg args: Any?): Any? = impl.off(runtime, args)

    @ScriptFunction(arity = [0])
    fun currentEvent(vararg args: Any?): Any? = impl.currentEvent(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun bind(vararg args: Any?): Any? = impl.bind(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun unbind(vararg args: Any?): Any? = impl.unbind(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun bindings(vararg args: Any?): Any? = impl.bindings(runtime, args)

}
