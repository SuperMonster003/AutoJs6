package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmResultKeys
import org.autojs.plugin.alarm.api.AlarmValues

/**
 * `alarms.stopwatch` of 3-Chime Alarm (roadmap P7.3, appendix A 6; feature `stopwatch`, plugin 1.1.0): the single
 * stopwatch of the plugin. Every method but `lap` answers a `StopwatchState` (`{ state, elapsedMillis, laps }`), `lap`
 * answers the new `Lap` (`{ index, lapMillis, totalMillis }`); both are plain objects. A plugin without the feature fails
 * with `PLUGIN_INCOMPATIBLE` naming the release to update to (derived decision T133).
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.stopwatch` (路线图 P7.3, 附录 A 6; 功能 `stopwatch`, 插件 1.1.0): 插件唯一的秒表. 除 `lap` 外的方法都返回
 * `StopwatchState` (`{ state, elapsedMillis, laps }`), `lap` 返回新的 `Lap` (`{ index, lapMillis, totalMillis }`); 两者都是普通对象.
 * 缺少该功能的插件以 `PLUGIN_INCOMPATIBLE` 失败, 信息写明应升级到的版本 (派生决定 T133).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class AlarmsStopwatch internal constructor(scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmCalls(scriptRuntime)

    @RhinoRuntimeFunctionInterface
    fun state(runtime: ScriptRuntime, args: Array<out Any?>): Any? = stateOf(args, AlarmContract.STOPWATCH_ACTION_STATE)

    @RhinoRuntimeFunctionInterface
    fun start(runtime: ScriptRuntime, args: Array<out Any?>): Any? = stateOf(args, AlarmContract.STOPWATCH_ACTION_START)

    @RhinoRuntimeFunctionInterface
    fun pause(runtime: ScriptRuntime, args: Array<out Any?>): Any? = stateOf(args, AlarmContract.STOPWATCH_ACTION_PAUSE)

    @RhinoRuntimeFunctionInterface
    fun resume(runtime: ScriptRuntime, args: Array<out Any?>): Any? = stateOf(args, AlarmContract.STOPWATCH_ACTION_RESUME)

    @RhinoRuntimeFunctionInterface
    fun lap(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            val answer = calls.call { AlarmPluginHost.stopwatch(calls.context, AlarmContract.STOPWATCH_ACTION_LAP) }
            calls.js(AlarmScriptValues.lap(required(answer, AlarmResultKeys.LAP, AlarmContract.STOPWATCH_ACTION_LAP)))
        }
    }

    @RhinoRuntimeFunctionInterface
    fun reset(runtime: ScriptRuntime, args: Array<out Any?>): Any? = stateOf(args, AlarmContract.STOPWATCH_ACTION_RESET)

    private fun stateOf(args: Array<out Any?>, action: String): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            val answer = calls.call { AlarmPluginHost.stopwatch(calls.context, action) }
            calls.js(AlarmScriptValues.stopwatch(required(answer, AlarmResultKeys.STOPWATCH, action)))
        }
    }

    private fun required(answer: Map<String, Any?>, key: String, action: String): Map<String, Any?> = AlarmValues.map(answer, key)
        ?: throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "the alarm plugin answered stopwatch ($action) without \"$key\"")
}
