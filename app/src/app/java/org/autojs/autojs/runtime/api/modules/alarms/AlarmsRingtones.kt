package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime

/**
 * `alarms.ringtones` (3-Chime Alarm roadmap P1.4, appendix A 4.1): the system alarm ringtones and the ones imported into the
 * plugin, as `{ uri, title, source, default }`.
 *
 * zh-CN: `alarms.ringtones` (3-Chime Alarm 路线图 P1.4, 附录 A 4.1): 系统闹钟铃声与导入插件的铃声, 形如 `{ uri, title, source, default }`.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class AlarmsRingtones internal constructor(scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmCalls(scriptRuntime)

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(calls.call { AlarmPluginHost.listRingtones(calls.context) }.map { AlarmScriptValues.ringtone(it) }) }
    }

    /** The ringtone marked `default`, or null. zh-CN: 标为 `default` 的铃声, 否则 null. */
    @RhinoRuntimeFunctionInterface
    fun getDefault(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            calls.call { AlarmPluginHost.listRingtones(calls.context) }.firstOrNull { it["default"] == true }?.let { calls.js(AlarmScriptValues.ringtone(it)) }
        }
    }
}
