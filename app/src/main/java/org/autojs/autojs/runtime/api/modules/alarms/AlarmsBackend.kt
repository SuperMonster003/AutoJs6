package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.runtime.ScriptRuntime

/**
 * The members of the `alarms` module object that [AlarmsModule] hands its arguments to (docs/inrt-slim/ROADMAP.md P6.26,
 * D55): [Alarms] in AutoJs6, which calls the 3-Chime Alarm plugin, and [PackagedAppAlarms] in packaged apps, whose members
 * that need the plugin throw `AlarmError` with the code `PACKAGED_APP_UNAVAILABLE`. `alarms.system` and the `AlarmError`
 * class do not go through it.
 *
 * zh-CN: [AlarmsModule] 把参数交给的 `alarms` 模块对象成员 (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为调用 3-Chime Alarm
 * 插件的 [Alarms], 打包应用中为 [PackagedAppAlarms], 其需要插件的成员抛出错误码为 `PACKAGED_APP_UNAVAILABLE` 的 `AlarmError`.
 * `alarms.system` 与 `AlarmError` 类不经过它.
 */
interface AlarmsBackend {

    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun openPlugin(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun add(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun get(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun update(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun remove(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun setEnabled(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun skipNext(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun cancelSkip(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun upcoming(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun preview(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun ringing(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun dismiss(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun snooze(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun on(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun once(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun off(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun currentEvent(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun bind(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun unbind(runtime: ScriptRuntime, args: Array<out Any?>): Any?

    fun bindings(runtime: ScriptRuntime, args: Array<out Any?>): Any?

}
