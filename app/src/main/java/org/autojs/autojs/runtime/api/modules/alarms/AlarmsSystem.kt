package org.autojs.autojs.runtime.api.modules.alarms

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.alarm.api.AlarmErrorCodes

/**
 * `alarms.system` (3-Chime Alarm roadmap P1.5, D8 / D23, appendix A 9): the system clock app through `AlarmClock` Intents,
 * without the plugin. [AlarmSystemIntents] builds and checks the Intent; here the target is resolved (Q9 (a): an implicit
 * Intent left to the system without `package`, the matching activity of that package as an explicit component with it),
 * `NO_HANDLER` is raised when nothing can take the Intent, and the activity is started. `true` only means an app took the
 * Intent, not that the clock app created the alarm. No ROM-specific branches (known differences go to the documentation,
 * P6.1).
 *
 * zh-CN: `alarms.system` (3-Chime Alarm 路线图 P1.5, D8 / D23, 附录 A 9): 不经插件, 以 `AlarmClock` Intent 使用系统时钟应用. [AlarmSystemIntents]
 * 构建并检查 Intent; 这里解析目标 (Q9 (a): 无 `package` 时为交给系统的隐式 Intent, 有则以该包中匹配的活动作为显式组件), 无应用可接收时报
 * `NO_HANDLER`, 然后启动活动. `true` 只表示有应用接收了 Intent, 不表示时钟应用已建好闹钟. 不做 ROM 兼容分支 (已知差异写进文档, P6.1).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class AlarmsSystem internal constructor(scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = AlarmCalls(scriptRuntime)

    @RhinoRuntimeFunctionInterface
    fun setAlarm(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a -> start(AlarmSystemIntents.setAlarm(AlarmCalls.tree(a[0]), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun setTimer(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsLength(args, 1) { a -> start(AlarmSystemIntents.setTimer(AlarmCalls.tree(a[0]), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun showAlarms(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a -> start(AlarmSystemIntents.showAlarms(AlarmCalls.tree(a.getOrNull(0)), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun showTimers(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a -> start(AlarmSystemIntents.showTimers(AlarmCalls.tree(a.getOrNull(0)), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun dismissAlarm(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a -> start(AlarmSystemIntents.dismissAlarm(AlarmCalls.tree(a.getOrNull(0)), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun snoozeAlarm(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a -> start(AlarmSystemIntents.snoozeAlarm(AlarmCalls.tree(a.getOrNull(0)), Build.VERSION.SDK_INT)) }
    }

    @RhinoRuntimeFunctionInterface
    fun dismissTimer(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a -> start(AlarmSystemIntents.dismissTimer(AlarmCalls.tree(a.getOrNull(0)), Build.VERSION.SDK_INT)) }
    }

    /** `AlarmManager.getNextAlarmClock()` as `{ triggerTime, packageName }`, or null. zh-CN: 以 `{ triggerTime, packageName }` 表示的 `AlarmManager.getNextAlarmClock()`, 否则 null. */
    @RhinoRuntimeFunctionInterface
    fun next(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            val info = calls.context.getSystemService(AlarmManager::class.java)?.nextAlarmClock
            info?.let { calls.js(linkedMapOf("triggerTime" to it.triggerTime.toDouble(), "packageName" to it.showIntent?.creatorPackage)) }
        }
    }

    /** The packages that can take the Intent of [args] `[0]` (`setAlarm` when omitted). zh-CN: 能接收 [args] `[0]` 对应 Intent 的包 (省略时为 `setAlarm`). */
    @RhinoRuntimeFunctionInterface
    fun handlers(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val action = AlarmSystemIntents.Action.of(AlarmCalls.tree(a.getOrNull(0)))
            calls.js(query(Intent(action.action), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.distinct())
        }
    }

    private fun start(spec: AlarmSystemIntents.Spec): Boolean {
        val intent = Intent(spec.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for ((key, value) in spec.extras) {
            when (value) {
                is Int -> intent.putExtra(key, value)
                is Boolean -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
                is ArrayList<*> -> intent.putIntegerArrayListExtra(key, ArrayList(value.map { it as Int }))
                else -> throw IllegalStateException("unexpected extra $key: ${value.javaClass.name}")
            }
        }
        val packageName = spec.packageName
        if (packageName != null) {
            val activity = query(Intent(intent).setPackage(packageName), 0).firstOrNull()?.activityInfo
                ?: throw noHandler("$packageName has no activity for ${spec.action}")
            intent.setClassName(activity.packageName, activity.name)
        } else if (query(intent, PackageManager.MATCH_DEFAULT_ONLY).isEmpty()) {
            throw noHandler("no app can handle ${spec.action}")
        }
        try {
            calls.context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.NO_HANDLER, "no app can handle ${spec.action}: ${e.message}", e)
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun query(intent: Intent, flags: Int): List<ResolveInfo> = calls.context.packageManager.queryIntentActivities(intent, flags)

    private fun noHandler(message: String) = AlarmErrorMapper.failure(AlarmErrorCodes.NO_HANDLER, message)
}
