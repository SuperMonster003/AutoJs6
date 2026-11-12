package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmResultKeys
import org.autojs.plugin.alarm.api.AlarmValues
import org.mozilla.javascript.Context
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.VarScope

/**
 * `alarms.timers` of 3-Chime Alarm (roadmap P7.3, appendix A 6; feature `timers`, plugin 1.1.0): synchronous wrappers of
 * the timer calls of [AlarmPluginHost]. The duration and the `TimerOptions` are checked on the host first
 * ([AlarmScriptOptions.timer], derived decision T130); a timer comes back as a snapshot object (T134) whose prototype
 * carries `pause` / `resume` / `addTime` / `reset` / `cancel` / `bind`. `cancel` answers whether the plugin removed the
 * timer; its bindings then wait for the closing event as a removed alarm's do (T132). A plugin without the feature fails
 * with `PLUGIN_INCOMPATIBLE` naming the release to update to (T133). Every failure is an `AlarmError`.
 *
 * zh-CN: 3-Chime Alarm 的 `alarms.timers` (路线图 P7.3, 附录 A 6; 功能 `timers`, 插件 1.1.0): [AlarmPluginHost] 计时器调用的同步包装. 时长与
 * `TimerOptions` 先在宿主侧检查 ([AlarmScriptOptions.timer], 派生决定 T130); 计时器以快照对象返回 (T134), 其原型带 `pause` / `resume` /
 * `addTime` / `reset` / `cancel` / `bind`. `cancel` 返回插件是否删除了该计时器; 其绑定随后像被删除闹钟的绑定一样等待关闭事件 (T132).
 * 缺少该功能的插件以 `PLUGIN_INCOMPATIBLE` 失败, 信息写明应升级到的版本 (T133). 所有失败都是 `AlarmError`.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class AlarmsTimers internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmCalls(scriptRuntime)

    private val options get() = calls.options

    @Volatile
    private var timerPrototype: Scriptable? = null

    @RhinoRuntimeFunctionInterface
    fun start(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            val normalized = options.timer(AlarmCalls.tree(a[0]), AlarmCalls.tree(a.getOrNull(1)))
            timerValue(calls.call { AlarmPluginHost.startTimer(calls.context, calls.imported(normalized, AlarmFeatures.TIMERS).wire) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun get(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            calls.call { AlarmPluginHost.getTimer(calls.context, id) }?.let { timerValue(it) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(calls.call { AlarmPluginHost.listTimers(calls.context) }.map { timerValue(it) }) }
    }

    @RhinoRuntimeFunctionInterface
    fun pause(runtime: ScriptRuntime, args: Array<out Any?>): Any? = control(args, AlarmContract.TIMER_ACTION_PAUSE)

    @RhinoRuntimeFunctionInterface
    fun resume(runtime: ScriptRuntime, args: Array<out Any?>): Any? = control(args, AlarmContract.TIMER_ACTION_RESUME)

    @RhinoRuntimeFunctionInterface
    fun addTime(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 2) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val millis = options.addMillis(AlarmCalls.tree(a[1]))
            timerOf(calls.call { AlarmPluginHost.controlTimer(calls.context, id, AlarmContract.TIMER_ACTION_ADD_TIME, millis) }, "addTime")
        }
    }

    @RhinoRuntimeFunctionInterface
    fun reset(runtime: ScriptRuntime, args: Array<out Any?>): Any? = control(args, AlarmContract.TIMER_ACTION_RESET)

    @RhinoRuntimeFunctionInterface
    fun cancel(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            calls.call { AlarmPluginHost.cancelTimer(calls.context, id) }
        }
    }

    // ------------------------------------------------------------------ internals

    private fun control(args: Array<out Any?>, action: String): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            timerOf(calls.call { AlarmPluginHost.controlTimer(calls.context, id, action) }, action)
        }
    }

    /** `Timer.bind(script, options?)`: [args] are the timer id, the script and the options. zh-CN: [args] 为计时器 id, 脚本与选项. */
    private fun bind(args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val script = options.scriptPath(AlarmCalls.tree(a[1]))
            val bind = options.bindOptions(AlarmCalls.tree(a.getOrNull(2)))
            calls.js(AlarmScriptValues.binding(calls.call { AlarmPluginHost.bind(calls.context, id, script, bind.events, bind.leadSeconds) }))
        }
    }

    private fun timerOf(answer: Map<String, Any?>, action: String): Scriptable = timerValue(
        AlarmValues.map(answer, AlarmResultKeys.TIMER)
            ?: throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "the alarm plugin answered controlTimer ($action) without a timer"),
    )

    /** The snapshot object of [wire], with the shared method prototype. zh-CN: [wire] 的快照对象, 带共享的方法原型. */
    private fun timerValue(wire: Map<String, Any?>): Scriptable = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        val scope = scriptRuntime.topLevelScope
        (RhinoUtils.toJsValue(scope, AlarmScriptValues.timer(wire)) as Scriptable).also { it.prototype = timerPrototype(cx, scope) }
    }

    private fun timerPrototype(cx: Context, scope: VarScope): Scriptable {
        timerPrototype?.let { return it }
        synchronized(this) {
            timerPrototype?.let { return it }
            val proto = AlarmCalls.snapshotPrototype(cx, scope, TIMER_METHODS) { name, id, rest ->
                when (name) {
                    "pause" -> pause(scriptRuntime, arrayOf(id, *rest))
                    "resume" -> resume(scriptRuntime, arrayOf(id, *rest))
                    "addTime" -> addTime(scriptRuntime, arrayOf(id, *rest))
                    "reset" -> reset(scriptRuntime, arrayOf(id, *rest))
                    "cancel" -> cancel(scriptRuntime, arrayOf(id, *rest))
                    else -> bind(arrayOf(id, *rest))
                }
            }
            timerPrototype = proto
            return proto
        }
    }

    companion object {

        /** The methods of a `Timer` snapshot, name to `length`. zh-CN: `Timer` 快照的方法, 名称到 `length`. */
        val TIMER_METHODS = listOf("pause" to 0, "resume" to 0, "addTime" to 1, "reset" to 0, "cancel" to 0, "bind" to 1)
    }
}
