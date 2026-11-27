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
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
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
 * plugin's screen; request `scriptStatus` answers the plugin's poll of a `script` dismiss challenge with the counts of
 * [AlarmScriptChallengeTracker] (P9.2). The result extras (`launched`, `duplicates`, `missing`, `removed`,
 * `scriptSkipped`) answer the plugin (T28); the log lines carry the event type, alarm id and occurrence only, never the
 * label.
 *
 * zh-CN: 接收闹钟插件的 `org.autojs.autojs6.action.ALARM_TRIGGER` 有序广播 (3-Chime Alarm 路线图 T11), 启动绑定到该闹钟的脚本. 清单项以宿主的签名
 * 权限 `org.autojs.permission.PLUGIN` 导出, 只有与宿主同签名的包才能这样启动脚本; 没有任何地方动态注册此动作. 事件成为被启动脚本的
 * `execArgv.alarm`, 广播成为其 `intent` 参数. 请求 `unbind` 删除用户在插件界面解除的绑定; 请求 `scriptStatus` 以
 * [AlarmScriptChallengeTracker] 的计数应答插件对 `script` 关闭挑战的轮询 (P9.2). 结果 extras (`launched`, `duplicates`, `missing`,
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
            AlarmScriptChallengeTracker.REQUEST_SCRIPT_STATUS -> onScriptStatus(intent, ordered)
            else -> Log.w(LOG_TAG, "alarm trigger with unknown request \"$request\" ignored")
        }
    }

    /**
     * Answers the plugin's poll of a `script` dismiss challenge (P9.2): how many scripts the round's `ring` started are
     * still running, have started, have failed. Reads memory only, so it answers at once on the main thread.
     *
     * zh-CN: 应答插件对 `script` 关闭挑战的轮询 (P9.2): 该轮 `ring` 启动的脚本有多少仍在运行, 已启动, 已失败. 只读内存, 因此在主线程立即应答.
     */
    private fun onScriptStatus(intent: Intent, ordered: Boolean) {
        val occurrence = intent.getStringExtra(AlarmEventKeys.EXTRA_OCCURRENCE)
        val alarmId = intent.getStringExtra(AlarmEventKeys.EXTRA_ALARM_ID)
        val answer = challengeTracker?.answer(occurrence, alarmId)
            ?: AlarmScriptChallengeTracker.Answer(AlarmScriptChallengeTracker.Status.UNTRACKED, changed = false)
        if (answer.changed) Log.d(LOG_TAG, "alarm script status: alarm=$alarmId occurrence=$occurrence ${answer.status}")
        if (ordered) setResult(Activity.RESULT_OK, null, statusExtras(answer.status))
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
                val tracker = if (AlarmScriptChallengeTracker.tracks(event)) challenges()?.takeIf { it.open(event) } else null
                outcome = dispatcher.dispatch(
                    event = event,
                    bindings = store.bindingsOf(event.alarmId),
                    unlocked = true,
                    exists = { File(it).isFile },
                    launch = { binding ->
                        tracker?.expect(event.occurrence)
                        mainHandler.post {
                            val execution = launch(context, argument, binding, event)
                            tracker?.launched(event.occurrence, execution?.id, execution?.isFinished == true)
                        }
                    },
                    removeBindings = { alarmId -> store.unbind(alarmId).also { AlarmPluginHost.removeEventHandled(alarmId) } },
                    onMissing = { binding -> Log.w(LOG_TAG, "alarm trigger: bound script is gone: ${binding.script}") },
                )
                tracker?.missing(event.occurrence, outcome.missing)
                Log.d(LOG_TAG, "alarm trigger: $outcome${if (tracker != null) " (script challenge)" else ""}")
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

        /** Rounds of `script` dismiss challenges; created with the first such `ring` (P9.2). zh-CN: `script` 关闭挑战的轮次; 随第一个这样的 `ring` 创建 (P9.2). */
        @Volatile
        private var challengeTracker: AlarmScriptChallengeTracker? = null

        /**
         * The process-wide tracker of `script` dismiss challenges; the first call registers the one global execution
         * listener that reports endings to it. Null when the script engine service is not ready (nothing is tracked then,
         * and the plugin's poll answers `tracked` false).
         *
         * zh-CN: 进程级的 `script` 关闭挑战跟踪器; 首次调用时注册唯一一个向它报告结束的全局执行监听器. 脚本引擎服务未就绪时为 null
         * (此时不跟踪, 插件的轮询应答 `tracked` false).
         */
        private fun challenges(): AlarmScriptChallengeTracker? = challengeTracker ?: synchronized(this) {
            challengeTracker ?: runCatching {
                AlarmScriptChallengeTracker().also { tracker ->
                    val service = checkNotNull(ScriptEngineService.getInstance()) { "script engine service not ready" }
                    service.registerGlobalScriptExecutionListener(object : SimpleScriptExecutionListener() {
                        override fun onSuccess(execution: ScriptExecution, result: Any?) = tracker.ended(execution.id)
                        override fun onException(execution: ScriptExecution, e: Throwable) = tracker.ended(execution.id)
                    })
                    challengeTracker = tracker
                }
            }.onFailure { Log.w(LOG_TAG, "alarm script challenge tracking unavailable: ${it.message}") }.getOrNull()
        }

        /** The answer of one `scriptStatus` poll as the ordered broadcast's result extras (P9.2). zh-CN: 一次 `scriptStatus` 轮询的应答, 作为有序广播的结果 extras (P9.2). */
        fun statusExtras(status: AlarmScriptChallengeTracker.Status): Bundle = Bundle().apply {
            putBoolean(AlarmScriptChallengeTracker.RESULT_TRACKED, status.tracked)
            putInt(AlarmScriptChallengeTracker.RESULT_RUNNING, status.running)
            putInt(AlarmScriptChallengeTracker.RESULT_STARTED, status.started)
            putInt(AlarmScriptChallengeTracker.RESULT_FAILED, status.failed)
        }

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
         * argument of the execution config. Returns the execution, or null when the script did not start.
         *
         * zh-CN: 像定时任务接收器那样启动 [binding] 的脚本, 事件值树作为执行配置的 `alarm` 参数. 返回该执行, 脚本未能启动时返回 null.
         */
        fun launch(context: Context, argument: Intent, binding: AlarmBinding, event: AlarmEvent): ScriptExecution? = try {
            val launchIntent = Intent().putExtra(ScriptIntents.EXTRA_KEY_PATH, binding.script)
            ScriptIntents.prepareLaunch(context, launchIntent, argument)?.let { prepared ->
                prepared.config.setArgument(ARGUMENT_ALARM, AlarmPlainValues.toPlain(event.toValues()))
                Scripts.executeLaunch(context, prepared.launch, prepared.config)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            ViewUtils.showToast(context, e.message, true)
            null
        }
    }
}
