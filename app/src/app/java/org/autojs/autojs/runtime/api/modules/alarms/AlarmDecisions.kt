package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmBeforeRing
import org.autojs.autojs.core.plugin.alarm.AlarmDecisionSender
import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.api.modules.bootstrap.BootstrapCalls
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.mozilla.javascript.Context
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.VarScope

/**
 * `AlarmEvent.skip(reason?)` / `ring(overrides?)` of one script runtime (3-Chime Alarm roadmap P8.4, appendix A 5.4,
 * derived decisions T207 - T209). A `beforeRing` event object, from a listener or from `alarms.currentEvent()`, gets its
 * own prototype with the two non-enumerable methods bound to that event; other events stay plain objects. Arguments are
 * checked first (`reason` at most 100 characters, the overrides as the timer options); then the first decision of this
 * script for the occurrence is sent through `decideBeforeRing` with the call timeout cut to the time left before the
 * deadline ([AlarmBeforeRing]), and answers true. A later decision of the same script, or one after the deadline,
 * answers false and is not sent, as is a call that runs into the deadline; any other failure is an `AlarmError` and
 * leaves the occurrence open for another try. The host neither stops the script at the deadline nor sends anything when
 * it fails: the alarm then rings as configured.
 *
 * zh-CN: 一个脚本运行时的 `AlarmEvent.skip(reason?)` / `ring(overrides?)` (3-Chime Alarm 路线图 P8.4, 附录 A 5.4, 派生决定 T207 - T209).
 * `beforeRing` 事件对象 (来自监听或 `alarms.currentEvent()`) 得到自己的原型, 带两个绑定到该事件的不可枚举方法; 其他事件仍是普通对象. 先检查参数
 * (`reason` 至多 100 个字符, 覆盖按计时器选项的规则); 然后本脚本对该 occurrence 的第一个决定经 `decideBeforeRing` 发出, 调用超时截到距截止时间的剩余时间
 * ([AlarmBeforeRing]), 返回 true. 同一脚本之后的决定, 或截止时间之后的决定, 返回 false 且不发送, 调用撞上截止时间时同样返回 false; 其他失败为
 * `AlarmError`, 并让该 occurrence 可以重试. 宿主不在截止时间停止脚本, 脚本失败时也不发送任何决定: 闹钟随即按原设置响铃.
 */
internal class AlarmDecisions(private val calls: AlarmPluginCalls) {

    private val sender = AlarmDecisionSender()

    /**
     * [mapped], the script object of the event [values], with `skip` / `ring` when [values] is a `beforeRing` event.
     *
     * zh-CN: 事件 [values] 的脚本对象 [mapped]; [values] 为 `beforeRing` 事件时带上 `skip` / `ring`.
     */
    fun decorate(cx: Context, scope: VarScope, mapped: Any?, values: Map<*, *>): Any? {
        val target = AlarmBeforeRing.targetOf(values) ?: return mapped
        return withMethods(cx, scope, mapped, { args -> skip(target, args) }, { args -> ring(target, args) })
    }

    /** `skip(reason?)`. zh-CN: `skip(reason?)`. */
    fun skip(target: AlarmBeforeRing.Target, args: Array<out Any?>): Boolean = calls.guarded {
        ArgumentGuards.ensureArgumentsAtMost(args, 1) { a ->
            val reason = calls.options.skipReason(AlarmCalls.tree(a.getOrNull(0)))
            send(target) { AlarmBeforeRing.skip(target, reason) }
        }
    }

    /** `ring(overrides?)`; a local sound file is imported first, within the deadline. zh-CN: `ring(overrides?)`; 本地声音文件先导入, 计入截止时间. */
    fun ring(target: AlarmBeforeRing.Target, args: Array<out Any?>): Boolean = calls.guarded {
        ArgumentGuards.ensureArgumentsAtMost(args, 1) { a ->
            val normalized = calls.options.ringOverrides(AlarmCalls.tree(a.getOrNull(0)))
            send(target) { AlarmBeforeRing.ring(target, calls.imported(normalized, AlarmFeatures.BEFORE_RING).wire) }
        }
    }

    private fun send(target: AlarmBeforeRing.Target, build: suspend () -> Map<String, Any?>): Boolean = sender.send(target) { timeoutLeft ->
        calls.call {
            val decision = build()
            val timeout = timeoutLeft()
            if (timeout <= 0) return@call false
            AlarmPluginHost.decideBeforeRing(calls.context, decision, timeout)
            true
        }
    }

    companion object {

        /**
         * [event] (when a Scriptable) with a fresh prototype holding non-enumerable `skip` / `ring` that hand their
         * trimmed arguments to [skip] / [ring]; the event's own properties, `Object.keys` and `JSON.stringify` stay as
         * they were.
         *
         * zh-CN: 为 [event] (为 Scriptable 时) 换上新的原型, 其中不可枚举的 `skip` / `ring` 把去掉尾部 undefined 的参数交给 [skip] / [ring]; 事件的自有属性,
         * `Object.keys` 与 `JSON.stringify` 保持不变.
         */
        fun withMethods(
            cx: Context,
            scope: VarScope,
            event: Any?,
            skip: (Array<out Any?>) -> Any?,
            ring: (Array<out Any?>) -> Any?,
        ): Any? {
            val target = event as? Scriptable ?: return event
            val proto = cx.newObject(scope)
            val skipMethod = BootstrapCalls.method(scope, "skip", 1) { _, _, _, args -> skip(AlarmCalls.trimmedArgs(args)) }
            val ringMethod = BootstrapCalls.method(scope, "ring", 1) { _, _, _, args -> ring(AlarmCalls.trimmedArgs(args)) }
            ScriptableObject.defineProperty(proto, "skip", skipMethod, ScriptableObject.DONTENUM)
            ScriptableObject.defineProperty(proto, "ring", ringMethod, ScriptableObject.DONTENUM)
            target.prototype = proto
            return target
        }
    }
}
