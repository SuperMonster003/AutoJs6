package org.autojs.autojs.core.plugin.alarm

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.Log
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.external.ScriptIntents
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.util.ViewUtils
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmEvent
import org.autojs.plugin.alarm.api.AlarmEventKeys
import org.autojs.plugin.alarm.api.AlarmPluginActions
import java.io.File

/**
 * Receives the `org.autojs.autojs6.action.ALARM_TRIGGER` ordered broadcast of the alarm plugin (3-Chime Alarm roadmap T11,
 * `docs/dev/alarm-plugin-protocol-v1.md` "`ALARM_TRIGGER`") and starts the scripts bound to the alarm. The manifest entry
 * is exported behind the host's signature permission `org.autojs.permission.PLUGIN`, so only a package signed like the
 * host can start a script this way; nothing registers this action dynamically. The event becomes the started script's
 * `execArgv.alarm` and the broadcast its `intent` argument. Request `unbind` deletes the bindings the user removed on the
 * plugin's screen. The result extras (`launched`, `duplicates`, `missing`, `removed`, `scriptSkipped`) answer the
 * plugin (T28); the log lines carry the event type, alarm id and occurrence only, never the label.
 *
 * zh-CN: 接收闹钟插件的 `org.autojs.autojs6.action.ALARM_TRIGGER` 有序广播 (3-Chime Alarm 路线图 T11), 启动绑定到该闹钟的脚本. 清单项以宿主的签名
 * 权限 `org.autojs.permission.PLUGIN` 导出, 只有与宿主同签名的包才能这样启动脚本; 没有任何地方动态注册此动作. 事件成为被启动脚本的
 * `execArgv.alarm`, 广播成为其 `intent` 参数. 请求 `unbind` 删除用户在插件界面解除的绑定. 结果 extras (`launched`, `duplicates`, `missing`,
 * `removed`, `scriptSkipped`) 应答插件 (T28); 日志只含事件类型, 闹钟 id 与 occurrence, 不含标签.
 */
class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmPluginActions.HOST_TRIGGER) return
        val version = intent.getIntExtra(AlarmEventKeys.EXTRA_CONTRACT_VERSION, 0)
        if (!AlarmContract.supportsContractVersion(version)) {
            Log.w(LOG_TAG, "alarm trigger with contract version $version ignored")
            return
        }
        val appContext = context.applicationContext
        val ordered = isOrderedBroadcast
        when (val request = intent.getStringExtra(AlarmEventKeys.EXTRA_REQUEST) ?: AlarmContract.REQUEST_EVENT) {
            AlarmContract.REQUEST_EVENT -> onEvent(appContext, intent, ordered)
            AlarmContract.REQUEST_UNBIND -> onUnbind(appContext, intent, ordered)
            else -> Log.w(LOG_TAG, "alarm trigger with unknown request \"$request\" ignored")
        }
    }

    private fun onEvent(context: Context, intent: Intent, ordered: Boolean) {
        val event = AlarmEvent.fromJson(intent.getStringExtra(AlarmEventKeys.EXTRA_EVENT_JSON))
        if (event == null) {
            Log.w(LOG_TAG, "alarm trigger without a usable event ignored")
            return
        }
        Log.d(LOG_TAG, "alarm trigger: ${event.type} alarm=${event.alarmId} occurrence=${event.occurrence}")
        if (!isUserUnlocked(context)) {
            if (ordered) setResult(Activity.RESULT_OK, null, resultExtras(AlarmTriggerDispatcher.Outcome(scriptSkipped = AlarmContract.SCRIPT_SKIPPED_LOCKED)))
            return
        }
        val argument = Intent(intent)
        val pending = goAsync()
        Schedulers.io().scheduleDirect {
            var outcome = AlarmTriggerDispatcher.Outcome()
            try {
                val store = AlarmBindingStore.of(context)
                outcome = dispatcher.dispatch(
                    event = event,
                    bindings = store.bindingsOf(event.alarmId),
                    unlocked = true,
                    exists = { File(it).isFile },
                    launch = { binding -> mainHandler.post { launch(context, argument, binding, event) } },
                    removeBindings = { alarmId -> store.unbind(alarmId).also { AlarmPluginHost.removeEventHandled(alarmId) } },
                    onMissing = { binding -> Log.w(LOG_TAG, "alarm trigger: bound script is gone: ${binding.script}") },
                )
                Log.d(LOG_TAG, "alarm trigger: $outcome")
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "alarm trigger failed: ${t.message}")
            } finally {
                if (ordered) pending.setResult(Activity.RESULT_OK, null, resultExtras(outcome))
                pending.finish()
            }
            if (outcome.removed > 0) AlarmPluginHost.syncHintsLater(context)
        }
    }

    private fun onUnbind(context: Context, intent: Intent, ordered: Boolean) {
        val alarmId = intent.getStringExtra(AlarmEventKeys.EXTRA_ALARM_ID)?.trim()?.takeIf { it.isNotEmpty() }
        if (alarmId == null) {
            Log.w(LOG_TAG, "alarm unbind request without an alarm id ignored")
            return
        }
        val pending = goAsync()
        Schedulers.io().scheduleDirect {
            var removed = 0
            try {
                removed = AlarmBindingStore.of(context).unbind(alarmId)
                Log.d(LOG_TAG, "alarm unbind: alarm=$alarmId removed=$removed")
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "alarm unbind failed: ${t.message}")
            } finally {
                if (ordered) pending.setResult(Activity.RESULT_OK, null, Bundle().apply { putInt(AlarmEventKeys.RESULT_REMOVED, removed) })
                pending.finish()
            }
            if (removed > 0) AlarmPluginHost.syncHintsLater(context)
        }
    }

    companion object {

        private const val LOG_TAG = "AlarmTriggerReceiver"

        /** The name of the script argument that carries the event: `engines.myEngine().execArgv.alarm`. zh-CN: 携带事件的脚本参数名: `engines.myEngine().execArgv.alarm`. */
        const val ARGUMENT_ALARM = "alarm"

        private val mainHandler = Handler(Looper.getMainLooper())

        /** The process-wide repeat check (protocol "Occurrence and dedup"). zh-CN: 进程级的重复检查. */
        val dispatcher: AlarmTriggerDispatcher by lazy { AlarmTriggerDispatcher() }

        /** The answer of one event as the ordered broadcast's result extras (T28). zh-CN: 一个事件的应答, 作为有序广播的结果 extras (T28). */
        fun resultExtras(outcome: AlarmTriggerDispatcher.Outcome): Bundle = Bundle().apply {
            putInt(AlarmEventKeys.RESULT_LAUNCHED, outcome.launched)
            putInt(AlarmEventKeys.RESULT_DUPLICATES, outcome.duplicates)
            putInt(AlarmEventKeys.RESULT_MISSING, outcome.missing)
            putInt(AlarmEventKeys.RESULT_REMOVED, outcome.removed)
            outcome.scriptSkipped?.let { putString(AlarmEventKeys.RESULT_SCRIPT_SKIPPED, it) }
        }

        private fun isUserUnlocked(context: Context): Boolean =
            context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

        /**
         * Starts the script of [binding] the way the timed-task receivers do, with the event's value tree as the `alarm`
         * argument of the execution config.
         *
         * zh-CN: 像定时任务接收器那样启动 [binding] 的脚本, 事件值树作为执行配置的 `alarm` 参数.
         */
        fun launch(context: Context, argument: Intent, binding: AlarmBinding, event: AlarmEvent) {
            try {
                val launchIntent = Intent().putExtra(ScriptIntents.EXTRA_KEY_PATH, binding.script)
                val prepared = ScriptIntents.prepareLaunch(context, launchIntent, argument) ?: return
                prepared.config.setArgument(ARGUMENT_ALARM, AlarmPlainValues.toPlain(event.toValues()))
                Scripts.executeLaunch(context, prepared.launch, prepared.config)
            } catch (e: Exception) {
                e.printStackTrace()
                ViewUtils.showToast(context, e.message, true)
            }
        }
    }
}
