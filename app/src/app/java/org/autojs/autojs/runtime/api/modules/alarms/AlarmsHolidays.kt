package org.autojs.autojs.runtime.api.modules.alarms

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ScriptPromiseAdapter
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.alarm.api.AlarmResultKeys
import org.mozilla.javascript.Scriptable

/**
 * `alarms.holidays` of 3-Chime Alarm (roadmap P8.5, appendix A 7; feature `holidays`, plugin 1.2.0): synchronous
 * wrappers of the holiday calls of [AlarmPluginHost]. A region is an ISO 3166-1 alpha-2 code with an optional
 * subdivision code of the holiday data, kept as written (derived decision T200; omitted or null uses the plugin's default
 * region); a date is `"YYYY-MM-DD"`, a Date or a timestamp, and today in the device zone when omitted (T201). `list`
 * takes the region and the year (T202), `regions` answers the data range as `years` (T203), `isHoliday` / `isWorkday`
 * answer booleans (T204), `info` the data version or null (T205), `refresh` blocks for up to 120 s and `refreshAsync`
 * answers a Promise (T206). The answers are only as accurate as the upstream data, makeup workdays included (D17). A
 * plugin without the feature fails with `PLUGIN_INCOMPATIBLE` naming 1.2.0 (T133). Every failure is an `AlarmError`.
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.holidays` (路线图 P8.5, 附录 A 7; 功能 `holidays`, 插件 1.2.0): [AlarmPluginHost] 节假日调用的同步包装. 地区为
 * ISO 3166-1 两位字母代码, 可带节假日数据中的下级地区代码 (保持原样, 派生决定 T200; 省略或 null 用插件的默认地区); 日期为 `"YYYY-MM-DD"`, Date 或时间戳,
 * 省略时为设备时区的今天 (T201). `list` 接收地区与年份 (T202), `regions` 以 `years` 给出数据范围 (T203), `isHoliday` / `isWorkday` 返回布尔值 (T204),
 * `info` 返回数据版本或 null (T205), `refresh` 至多阻塞 120 s, `refreshAsync` 返回 Promise (T206). 结果 (含补班日) 的准确性完全取决于上游数据 (D17).
 * 缺少该功能的插件以 `PLUGIN_INCOMPATIBLE` 失败并写明 1.2.0 (T133). 所有失败都是 `AlarmError`.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class AlarmsHolidays internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmPluginCalls(scriptRuntime)

    private val options get() = calls.options

    @RhinoRuntimeFunctionInterface
    fun regions(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            calls.js(calls.call { AlarmPluginHost.holidayRegions(calls.context) }.map { AlarmScriptValues.holidayRegion(it) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun isHoliday(runtime: ScriptRuntime, args: Array<out Any?>): Any? = check(args, AlarmResultKeys.IS_HOLIDAY)

    @RhinoRuntimeFunctionInterface
    fun isWorkday(runtime: ScriptRuntime, args: Array<out Any?>): Any? = check(args, AlarmResultKeys.IS_WORKDAY)

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 2) { a ->
            val region = options.optionalRegion(AlarmCalls.tree(a[0]))
            val year = options.holidayYear(AlarmCalls.tree(a[1]))
            calls.js(calls.call { AlarmPluginHost.listHolidays(calls.context, year, region) }.map { AlarmScriptValues.holidayEntry(it) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun info(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            calls.call { AlarmPluginHost.holidayInfo(calls.context) }?.let { calls.js(AlarmScriptValues.holidayInfo(it)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun refresh(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            calls.call { AlarmPluginHost.refreshHolidays(calls.context) }?.let { calls.js(AlarmScriptValues.holidayInfo(it)) }
        }
    }

    /**
     * The Promise form of [refresh]; an argument error rejects it as well. Stopping the script cancels the refresh.
     *
     * zh-CN: [refresh] 的 Promise 形式; 参数错误同样以拒绝落定. 停止脚本即取消刷新.
     */
    @RhinoRuntimeFunctionInterface
    fun refreshAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? {
        val adapter = ScriptPromiseAdapter()
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime)
        val argumentError = runCatching { ensureArgumentsIsEmpty(args) {} }.exceptionOrNull()
        if (argumentError != null) {
            settle(dispatcher, adapter, Result.failure(argumentError))
        } else {
            scriptRuntime.coroutineScope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.IO) { AlarmPluginHost.refreshHolidays(calls.context) }?.let { AlarmScriptValues.holidayInfo(it) }
                }
                settle(dispatcher, adapter, outcome)
            }
        }
        return adapter.toJsPromise(scriptRuntime) as Scriptable
    }

    // ------------------------------------------------------------------ internals

    private fun check(args: Array<out Any?>, key: String): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 2) { a ->
            val date = options.holidayDate(AlarmCalls.tree(a.getOrNull(0)))
            val region = options.optionalRegion(AlarmCalls.tree(a.getOrNull(1)))
            calls.call { AlarmPluginHost.checkDate(calls.context, date, region) }[key] == true
        }
    }

    private fun settle(dispatcher: ScriptAsyncDispatcher, adapter: ScriptPromiseAdapter, outcome: Result<Map<String, Any?>?>) {
        try {
            val error = outcome.exceptionOrNull()
            if (error == null) {
                dispatcher.resolve(adapter, outcome.getOrNull())
            } else {
                dispatcher.terminalValues(emptyArray()) {
                    RhinoUtils.withRhinoContext(scriptRuntime) { cx -> adapter.reject(AlarmsJsErrors.toJs(cx, scriptRuntime.topLevelScope, error)) }
                }
            }
        } catch (_: Throwable) {
            // The script is gone (its looper no longer accepts work): nothing is left to settle.
            // zh-CN: 脚本已不在 (其 looper 不再接受工作): 没有可落定的对象了.
            runCatching { dispatcher.cancelSilently() }
        }
    }
}
