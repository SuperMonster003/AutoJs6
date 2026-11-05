package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmEventHub
import org.autojs.autojs.core.plugin.alarm.AlarmListenerHandle
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.core.plugin.alarm.AlarmTriggerReceiver
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.bootstrap.BootstrapCalls
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptableObject.DONTENUM
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The `alarms` global of 3-Chime Alarm (roadmap P1.4, appendix A 4 - 5; Rhino only, Q7): synchronous wrappers of
 * [AlarmPluginHost] whose options are checked on the host first ([AlarmScriptOptions]); an alarm comes back as a snapshot
 * object whose prototype carries `update` / `remove` / `enable` / `disable` / `skipNext` / `cancelSkip` / `bind` /
 * `unbind` (each calls the plugin and answers a new snapshot); `on` / `once` keep the script running until `off` or the
 * script's end, when the listener is unregistered through the runtime's resource scope; `currentEvent` reads the event a
 * bound script was started with. Every failure is an `AlarmError` ([AlarmsJsErrors]).
 *
 * zh-CN: 3-Chime Alarm 的 `alarms` 全局对象 (路线图 P1.4, 附录 A 4 - 5; 仅 Rhino, Q7): [AlarmPluginHost] 的同步包装, 选项先在宿主侧检查
 * ([AlarmScriptOptions]); 闹钟以快照对象返回, 其原型带 `update` / `remove` / `enable` / `disable` / `skipNext` / `cancelSkip` / `bind` /
 * `unbind` (各自调用插件并返回新快照); `on` / `once` 让脚本保持运行直到 `off` 或脚本结束, 届时监听经运行时资源作用域注销; `currentEvent` 读取
 * 绑定脚本被启动时携带的事件. 所有失败都是 `AlarmError` ([AlarmsJsErrors]).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Alarms internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmCalls(scriptRuntime)

    private val options get() = calls.options

    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile
    private var alarmPrototype: Scriptable? = null

    val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(AlarmsJsErrors.NAME to AlarmsJsErrors.constructor(scriptRuntime))
    }

    // ------------------------------------------------------------------ discovery

    @RhinoRuntimeFunctionInterface
    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.call { AlarmPluginHost.isAvailable(calls.context) } }
    }

    @RhinoRuntimeFunctionInterface
    fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(AlarmScriptValues.capabilities(calls.call { AlarmPluginHost.capabilities(calls.context) })) }
    }

    @RhinoRuntimeFunctionInterface
    fun openPlugin(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val page = options.page(AlarmCalls.tree(a.getOrNull(0)))
            calls.call { AlarmPluginHost.openPlugin(calls.context, page) }
            Undefined.instance
        }
    }

    // ------------------------------------------------------------------ alarms

    @RhinoRuntimeFunctionInterface
    fun add(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val normalized = options.add(AlarmCalls.tree(a[0]))
            alarmValue(calls.call { AlarmPluginHost.addAlarm(calls.context, imported(normalized).wire) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun get(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            calls.call { AlarmPluginHost.getAlarm(calls.context, id) }?.let { alarmValue(it) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val filter = options.filter(AlarmCalls.tree(a.getOrNull(0)))
            val alarms = calls.call { AlarmPluginHost.listAlarms(calls.context, filter.wire) }
            calls.js(alarms.filter { filter.matches(it[AlarmOptionKeys.LABEL]) }.map { alarmValue(it) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun update(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 2) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val normalized = options.patch(AlarmCalls.tree(a[1])) {
                calls.call { AlarmPluginHost.getAlarm(calls.context, id) } ?: throw notFound(id)
            }
            alarmValue(calls.call { AlarmPluginHost.updateAlarm(calls.context, id, imported(normalized).wire) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun remove(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            calls.call { AlarmPluginHost.removeAlarm(calls.context, id) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun setEnabled(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 2) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val enabled = options.enabled(AlarmCalls.tree(a[1]))
            alarmValue(calls.call { AlarmPluginHost.setAlarmEnabled(calls.context, id, enabled) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun skipNext(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            alarmValue(calls.call { AlarmPluginHost.skipNext(calls.context, id) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun cancelSkip(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            alarmValue(calls.call { AlarmPluginHost.cancelSkip(calls.context, id) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun upcoming(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 2) { a ->
            val count = options.count("count", AlarmCalls.tree(a.getOrNull(0)), AlarmLimits.MAX_UPCOMING_COUNT)
            val filter = options.filter(AlarmCalls.tree(a.getOrNull(1)))
            val occurrences = calls.call { AlarmPluginHost.upcoming(calls.context, count, filter.wire) }
            calls.js(occurrences.filter { filter.matches(it[AlarmOptionKeys.LABEL]) }.map { AlarmScriptValues.occurrence(it) })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun preview(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            val normalized = options.preview(AlarmCalls.tree(a[0]))
            val count = options.count("count", AlarmCalls.tree(a.getOrNull(1)), AlarmLimits.MAX_PREVIEW_COUNT)
            calls.js(calls.call { AlarmPluginHost.preview(calls.context, normalized.wire, count) }.map { it.toDouble() })
        }
    }

    @RhinoRuntimeFunctionInterface
    fun ringing(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(calls.call { AlarmPluginHost.ringing(calls.context) }.map { AlarmScriptValues.ringing(it) }) }
    }

    @RhinoRuntimeFunctionInterface
    fun dismiss(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val id = options.optionalId(AlarmCalls.tree(a.getOrNull(0)))
            calls.call { AlarmPluginHost.dismiss(calls.context, id) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun snooze(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 2) { a ->
            val id = options.optionalId(AlarmCalls.tree(a.getOrNull(0)))
            val minutes = options.snoozeMinutes(AlarmCalls.tree(a.getOrNull(1)))
            calls.call { AlarmPluginHost.snooze(calls.context, id, minutes) }
        }
    }

    // ------------------------------------------------------------------ events

    @RhinoRuntimeFunctionInterface
    fun on(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { listen(args, once = false) }

    @RhinoRuntimeFunctionInterface
    fun once(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { listen(args, once = true) }

    /**
     * `off()` removes every listener of this script, `off(event)` those of [event], `off(listener)` / `off(event, listener)`
     * those calling that function.
     *
     * zh-CN: `off()` 移除本脚本的全部监听, `off(event)` 移除该事件的, `off(listener)` / `off(event, listener)` 移除调用该函数的.
     */
    @RhinoRuntimeFunctionInterface
    fun off(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 2) { raw ->
            val a = calls.trimmed(raw)
            var event: String? = null
            var function: Function? = null
            when (val first = a.getOrNull(0)) {
                null, is Undefined -> Unit
                is Function -> function = first
                else -> event = eventName(first)
            }
            a.getOrNull(1)?.let { second ->
                if (function != null) throw invalid("off(listener) takes no second argument")
                function = second as? Function ?: throw invalid("listener must be a function, got ${AlarmRepeatRules.describe(AlarmCalls.tree(second))}")
            }
            listeners.filter { (event == null || it.event == event) && (function == null || it.function === function) }.forEach { close(it) }
            Undefined.instance
        }
    }

    /**
     * The event this script was started with by a binding (`engines.myEngine().execArgv.alarm`), or null. In 1.0.0 it is a
     * plain object; the `beforeRing` methods come with P8.
     *
     * zh-CN: 本脚本被绑定启动时携带的事件 (`engines.myEngine().execArgv.alarm`), 否则 null. 1.0.0 中为普通对象; `beforeRing` 的方法随 P8 提供.
     */
    @RhinoRuntimeFunctionInterface
    fun currentEvent(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            val config = scriptRuntime.engines.myEngine().getTag(ExecutionConfig.tag) as? ExecutionConfig
            (config?.arguments?.get(AlarmTriggerReceiver.ARGUMENT_ALARM) as? Map<*, *>)?.let { calls.js(it) }
        }
    }

    // ------------------------------------------------------------------ bindings

    @RhinoRuntimeFunctionInterface
    fun bind(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val script = options.scriptPath(AlarmCalls.tree(a[1]))
            val bind = options.bindOptions(AlarmCalls.tree(a.getOrNull(2)))
            calls.js(AlarmScriptValues.binding(calls.call { AlarmPluginHost.bind(calls.context, id, script, bind.events, bind.leadSeconds) }))
        }
    }

    @RhinoRuntimeFunctionInterface
    fun unbind(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            val id = options.id(AlarmCalls.tree(a[0]))
            val script = AlarmCalls.tree(a.getOrNull(1))?.let { options.scriptPath(it) }
            calls.call { AlarmPluginHost.unbind(calls.context, id, script) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun bindings(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val id = options.optionalId(AlarmCalls.tree(a.getOrNull(0)))
            calls.js(calls.call { AlarmPluginHost.bindings(calls.context, id) }.map { AlarmScriptValues.binding(it) })
        }
    }

    // ------------------------------------------------------------------ internals

    private suspend fun imported(normalized: AlarmScriptOptions.Normalized): AlarmScriptOptions.Normalized {
        val path = normalized.ringtoneFile ?: return normalized
        val ringtone = AlarmPluginHost.importRingtone(calls.context, File(path))
        val uri = ringtone["uri"] as? String
            ?: throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "the alarm plugin answered importRingtone without a uri")
        return normalized.withSoundSource(uri)
    }

    private fun notFound(id: String) = AlarmErrorMapper.failure(AlarmErrorCodes.NOT_FOUND, "no alarm has the id \"$id\"")

    private fun invalid(message: String) = AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, message)

    /** The snapshot object of [wire], with the shared method prototype. zh-CN: [wire] 的快照对象, 带共享的方法原型. */
    private fun alarmValue(wire: Map<String, Any?>): Scriptable = RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
        val scope = scriptRuntime.topLevelScope
        (RhinoUtils.toJsValue(scope, AlarmScriptValues.alarm(wire)) as Scriptable).also { it.prototype = alarmPrototype(cx, scope) }
    }

    private fun alarmPrototype(cx: Context, scope: VarScope): Scriptable {
        alarmPrototype?.let { return it }
        synchronized(this) {
            alarmPrototype?.let { return it }
            val proto = cx.newObject(scope)
            fun define(name: String, length: Int, forward: (id: Any?, rest: Array<out Any?>) -> Any?) {
                val method = BootstrapCalls.method(scope, name, length) { _, _, thisObj, args ->
                    val id = (thisObj as? Scriptable)?.let { ScriptableObject.getProperty(it, "id") }
                    forward(id, calls.trimmed(args))
                }
                ScriptableObject.defineProperty(proto, name, method, DONTENUM)
            }
            define("update", 1) { id, rest -> update(scriptRuntime, arrayOf(id, *rest)) }
            define("remove", 0) { id, rest -> remove(scriptRuntime, arrayOf(id, *rest)) }
            define("enable", 0) { id, rest -> setEnabled(scriptRuntime, arrayOf(id, true, *rest)) }
            define("disable", 0) { id, rest -> setEnabled(scriptRuntime, arrayOf(id, false, *rest)) }
            define("skipNext", 0) { id, rest -> skipNext(scriptRuntime, arrayOf(id, *rest)) }
            define("cancelSkip", 0) { id, rest -> cancelSkip(scriptRuntime, arrayOf(id, *rest)) }
            define("bind", 1) { id, rest -> bind(scriptRuntime, arrayOf(id, *rest)) }
            define("unbind", 0) { id, rest -> unbind(scriptRuntime, arrayOf(id, *rest)) }
            alarmPrototype = proto
            return proto
        }
    }

    private fun eventName(value: Any?): String {
        val name = AlarmCalls.tree(value) as? String
            ?: throw invalid("event must be a string, got ${AlarmRepeatRules.describe(AlarmCalls.tree(value))}")
        if (name !in AlarmContract.EVENTS) throw invalid("unknown event \"$name\" (expected one of ${AlarmContract.EVENTS.joinToString()})")
        return name
    }

    private fun listen(args: Array<out Any?>, once: Boolean): Any? = ensureArgumentsLength(args, 2) { a ->
        val event = eventName(a[0])
        val function = a[1] as? Function ?: throw invalid("listener must be a function, got ${AlarmRepeatRules.describe(AlarmCalls.tree(a[1]))}")
        val dispatcher = ScriptAsyncDispatcher(scriptRuntime, keepAlive = true)
        val listener = Listener(event, function, once, dispatcher)
        val handle = try {
            calls.call { AlarmEventHub.addListener(calls.context, listOf(event)) { e -> deliver(listener, e.toValues()) } }
        } catch (t: Throwable) {
            dispatcher.cancelSilently()
            throw t
        }
        listener.handle = handle
        listener.registration = scriptRuntime.resourceScope.own(RuntimeResourceScope.Stage.PLUGINS, "alarms.listener") { release(listener) }
        listeners.add(listener)
        if (listener.closed.get()) {
            // A `once` listener already fired between the hub registration and here.
            // zh-CN: `once` 监听在事件中心登记与此处之间已经触发.
            listener.registration?.disown()
            release(listener)
        }
        RhinoUtils.withRhinoContext(scriptRuntime) { _ ->
            val scope = scriptRuntime.topLevelScope
            BootstrapCalls.literal(
                scope,
                "event" to event,
                "off" to BootstrapCalls.method(scope, "off", 0) { _, _, _, _ ->
                    close(listener)
                    Undefined.instance
                },
            )
        }
    }

    private fun deliver(listener: Listener, values: Map<String, Any?>) {
        if (listener.closed.get()) return
        listener.dispatcher.dispatchValues(arrayOf(AlarmScriptValues.event(values))) { mapped ->
            if (listener.once) {
                if (!close(listener)) return@dispatchValues
            } else if (listener.closed.get()) {
                return@dispatchValues
            }
            RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                val scope = scriptRuntime.topLevelScope
                listener.function.call(cx, scope, scope, arrayOf(mapped[0]))
            }
        }
    }

    /** Removes [listener] by script request; false when it was already gone. zh-CN: 按脚本请求移除 [listener]; 已移除时为 false. */
    private fun close(listener: Listener): Boolean {
        if (!listener.closed.compareAndSet(false, true)) return false
        listener.registration?.disown()
        release(listener)
        return true
    }

    /** Unregisters [listener] from the hub and lets the script end. zh-CN: 从事件中心注销 [listener] 并允许脚本结束. */
    private fun release(listener: Listener) {
        listener.closed.set(true)
        listeners.remove(listener)
        listener.handle?.close()
        listener.dispatcher.cancelSilently()
    }

    private class Listener(val event: String, val function: Function, val once: Boolean, val dispatcher: ScriptAsyncDispatcher) {
        val closed = AtomicBoolean(false)

        @Volatile
        var handle: AlarmListenerHandle? = null

        @Volatile
        var registration: RuntimeResourceScope.Registration? = null
    }
}
