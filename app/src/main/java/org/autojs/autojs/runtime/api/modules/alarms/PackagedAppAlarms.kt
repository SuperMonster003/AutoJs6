package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.mozilla.javascript.Undefined

/**
 * The `alarms` members of a packaged app (docs/inrt-slim/ROADMAP.md P6.26, D55, Q220): the 3-Chime Alarm plugin client is
 * in the app flavor only, so every member that needs the plugin throws `AlarmError` with the code `PACKAGED_APP_UNAVAILABLE`
 * and the text "only available in AutoJs6" (P6.10), whether or not the plugin is installed. The members that only report
 * a state answer it: `isAvailable()` is false, `currentEvent()` is null (no binding can start the script) and `off()`
 * removes nothing (no listener can be added). `alarms.system` and `alarms.AlarmError` work as in AutoJs6.
 *
 * zh-CN: 打包应用的 `alarms` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q220): 3-Chime Alarm 插件客户端只在 app 风味中, 因此每个需要插件的
 * 成员都抛出错误码为 `PACKAGED_APP_UNAVAILABLE`, 文字为 "只在 AutoJs6 中可用" (P6.10) 的 `AlarmError`, 与插件是否安装无关. 只报告状态的成员
 * 照常应答: `isAvailable()` 为 false, `currentEvent()` 为 null (没有绑定能启动脚本), `off()` 什么也不移除 (加不了监听). `alarms.system` 与
 * `alarms.AlarmError` 与 AutoJs6 中相同.
 */
@Suppress("UNUSED_PARAMETER")
internal class PackagedAppAlarms(scriptRuntime: ScriptRuntime) : ArgumentGuards(), AlarmsBackend {

    private val calls = AlarmCalls(scriptRuntime)

    override fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { false } }

    override fun off(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsAtMost(args, 2) { Undefined.instance } }

    override fun currentEvent(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded { ensureArgumentsIsEmpty(args) { null } }

    override fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("capabilities")

    override fun openPlugin(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("openPlugin")

    override fun add(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("add")

    override fun get(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("get")

    override fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("list")

    override fun update(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("update")

    override fun remove(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("remove")

    override fun setEnabled(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("setEnabled")

    override fun skipNext(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("skipNext")

    override fun cancelSkip(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("cancelSkip")

    override fun upcoming(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("upcoming")

    override fun preview(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("preview")

    override fun ringing(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("ringing")

    override fun dismiss(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("dismiss")

    override fun snooze(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("snooze")

    override fun on(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("on")

    override fun once(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("once")

    override fun bind(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("bind")

    override fun unbind(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("unbind")

    override fun bindings(runtime: ScriptRuntime, args: Array<out Any?>): Any? = unavailable("bindings")

    private fun unavailable(member: String): Nothing = calls.guarded { throw failure(member) }

    companion object {

        /**
         * The failure of the member [member] of `alarms`, e.g. `alarms.add: only available in AutoJs6, not in packaged
         * applications.` with the code `PACKAGED_APP_UNAVAILABLE`; [AlarmsJsErrors] keeps the code (it is no plugin code).
         *
         * zh-CN: `alarms` 的成员 [member] 的失败, 例如错误码为 `PACKAGED_APP_UNAVAILABLE` 的 `alarms.add: 只在 AutoJs6 中可用, 打包应用不支持.`;
         * [AlarmsJsErrors] 保留这个错误码 (它不是插件的错误码).
         */
        fun failure(member: String): AlarmPluginException =
            PackagedAppUnavailable.coded("alarms.$member") { code, message -> AlarmPluginException(AlarmError(code, message)) }

    }

}
