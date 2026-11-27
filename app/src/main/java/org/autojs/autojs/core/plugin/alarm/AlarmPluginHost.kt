package org.autojs.autojs.core.plugin.alarm

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.runtime.api.modules.alarms.AlarmError
import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.autojs6.R
import org.autojs.plugin.alarm.api.AlarmBundles
import org.autojs.plugin.alarm.api.AlarmCapabilityKeys
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmLimits
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import org.autojs.plugin.alarm.api.AlarmPluginActions
import org.autojs.plugin.alarm.api.AlarmPluginIds
import org.autojs.plugin.alarm.api.AlarmResultKeys
import org.autojs.plugin.alarm.api.AlarmValues
import org.autojs.plugin.alarm.api.BindingHint
import org.autojs.plugin.alarm.api.IAlarmEventCallback
import org.autojs.plugin.alarm.api.IAlarmPlugin
import org.autojs.plugin.alarm.api.IAlarmProgressCallback
import org.autojs.plugin.common.api.PluginInfo
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the selected alarm plugin offers: the advertised capabilities merged with the live `getCapabilities` answer
 * (`docs/dev/alarm-plugin-protocol-v1.md` "Discovery and binding").
 *
 * zh-CN: 选中的闹钟插件提供的能力: 声明的能力与实时 `getCapabilities` 应答的合并.
 */
data class AlarmCapabilities(
    val contractVersion: Int,
    val features: List<String>,
    val permissions: Map<String, Boolean>,
    val holidayDataVersion: String?,
    val warnings: List<String>,
    val packageName: String,
    val pluginVersionName: String?,
    val pluginVersionCode: Long,
)

/**
 * Host client of the alarm contract (3-Chime Alarm roadmap T11 - T13, T16, `docs/dev/alarm-plugin-protocol-v1.md`):
 * any package answering the `org.autojs.plugin.ALARM` query with the `alarm` category and engine may be selected, and
 * the plugin must declare contract version 1 plus a `requiresHostVersion` not below the build that ships this module.
 * Calls use the pooled binding and the contract timeouts (15 s, 60 s for a ringtone import, 120 s for a holiday
 * refresh); a call of a feature the plugin does not advertise is refused with `PLUGIN_INCOMPATIBLE` before any
 * transaction. The host keeps the script bindings ([AlarmBindingStore]) and sends the plugin only the binding-hint
 * table: after every bind and unbind, and on the first call after the table changed or the plugin was bound anew
 * (roadmap T12). Live listeners go through [AlarmEventHub]. The script layer (P1.4) wraps these methods; every failure
 * leaves as [AlarmPluginException].
 *
 * zh-CN: 闹钟契约的宿主客户端 (3-Chime Alarm 路线图 T11 - T13, T16): 任何以 `alarm` 类别与引擎应答 `org.autojs.plugin.ALARM` 查询的包都可被
 * 选中, 插件须声明契约版本 1 以及不低于本模块所在构建的 `requiresHostVersion`. 调用使用连接池绑定与契约超时 (15 秒, 导入铃声 60 秒, 刷新节假日
 * 120 秒); 调用插件未声明的功能在任何事务之前以 `PLUGIN_INCOMPATIBLE` 拒绝. 宿主保存脚本绑定 ([AlarmBindingStore]), 只向插件发送绑定提示表:
 * 每次绑定与解绑之后, 以及表变更或插件被重新绑定后的第一次调用 (路线图 T12). 实时监听经 [AlarmEventHub]. 脚本层 (P1.4) 包装这些方法; 所有失败
 * 都以 [AlarmPluginException] 离开.
 */
object AlarmPluginHost {

    const val ACTION_ALARM = AlarmPluginActions.ALARM

    /** Module label of the selection errors (`error_missing_required_plugin_for_module_label`). zh-CN: 选择错误使用的模块标签. */
    const val LABEL = "3-Chime Alarm"

    private const val LOG_TAG = "AlarmPluginHost"

    private val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(AlarmPluginIds.ENGINE)

    private val host = AidlPluginHost(
        action = ACTION_ALARM,
        category = AlarmPluginActions.SERVICE_CATEGORY,
        tag = LOG_TAG,
        moduleLabel = LABEL,
        guidePackageName = MissingPluginGuide.official("three.chime.alarm"),
        proxyFactory = { binder -> IAlarmPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> validatePluginInfo(proxy.getInfo()) },
        defaultEnabled = defaultEnabled,
        preBindValidator = { context, service -> validateService(context, service) },
    )

    private val hintSync = AlarmHintSyncState()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val removals = AlarmRemovalGrace { delayMs, task ->
        scope.launch {
            delay(delayMs)
            try {
                task()
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "alarm bindings not dropped after the remove grace: ${t.message}")
            }
        }
    }

    // ------------------------------------------------------------------ discovery

    suspend fun discover(context: Context, packageName: String? = null) = withContext(Dispatchers.IO) {
        host.discover(context, packageName)
    }

    suspend fun probe(context: Context, packageName: String): PluginInfo = withContext(Dispatchers.IO) {
        host.probe(context, packageName)
    }

    fun queryServiceCount(context: Context): Int = host.queryServiceCount(context)

    /** Whether a compatible, enabled and authorized alarm plugin answers right now; never throws. zh-CN: 当前是否有兼容, 已启用且已授权的闹钟插件应答; 从不抛出. */
    suspend fun isAvailable(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            selectOrThrow(context)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun capabilities(context: Context): AlarmCapabilities = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val info = target.pluginInfo
        val advertised = info?.capabilities ?: Bundle()
        val live = try {
            call(context, target, AlarmContract.CALL_TIMEOUT_MS, "getCapabilities") { proxy -> proxy.capabilities } ?: Bundle()
        } catch (e: CancellationException) {
            throw e
        } catch (_: AlarmPluginException) {
            Bundle()
        }
        fun strings(key: String): List<String>? = (live.getStringArray(key) ?: advertised.getStringArray(key))?.filterNotNull()
        val permissions = live.getBundle(AlarmCapabilityKeys.PERMISSIONS) ?: advertised.getBundle(AlarmCapabilityKeys.PERMISSIONS)
        AlarmCapabilities(
            contractVersion = intOf(advertised, AlarmCapabilityKeys.CONTRACT_VERSION) ?: 0,
            features = strings(AlarmCapabilityKeys.FEATURES).orEmpty().filter { AlarmFeatures.isKnown(it) }.distinct(),
            permissions = AlarmContract.PERMISSIONS.associateWith { permissions?.getBoolean(it, false) ?: false },
            holidayDataVersion = (live.getString(AlarmCapabilityKeys.HOLIDAY_DATA_VERSION) ?: advertised.getString(AlarmCapabilityKeys.HOLIDAY_DATA_VERSION))
                ?.takeIf { it.isNotBlank() },
            warnings = strings(AlarmCapabilityKeys.WARNINGS).orEmpty(),
            packageName = target.serviceInfo.packageName,
            pluginVersionName = info?.versionName,
            pluginVersionCode = info?.versionCode ?: 0L,
        )
    }

    /**
     * Opens a screen of the selected plugin (`alarms.openPlugin`); [page] is one of [AlarmPluginActions.PAGES], null opens
     * the alarm list.
     *
     * zh-CN: 打开选中插件的界面 (`alarms.openPlugin`); [page] 取 [AlarmPluginActions.PAGES] 之一, null 打开闹钟列表.
     */
    suspend fun openPlugin(context: Context, page: String? = null) {
        if (page != null && page !in AlarmPluginActions.PAGES) {
            throw AlarmErrorMapper.failure(
                AlarmErrorCodes.INVALID_OPTIONS,
                "unknown plugin page \"$page\" (expected one of ${AlarmPluginActions.PAGES.joinToString()})",
            )
        }
        val target = withContext(Dispatchers.IO) { selectForCall(context) }
        val intent = Intent(AlarmPluginActions.OPEN)
            .setPackage(target.serviceInfo.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        page?.let { intent.putExtra(AlarmPluginActions.EXTRA_PAGE, it) }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.UNSUPPORTED, "the alarm plugin has no screen for ${AlarmPluginActions.OPEN}", e)
        }
    }

    // ------------------------------------------------------------------ alarms (feature alarms)

    suspend fun addAlarm(context: Context, options: Map<String, Any?>): Map<String, Any?> {
        val answer = request(context, "addAlarm", precheck = { it.requireOptions(options) }, values = options) { proxy, bundle -> proxy.addAlarm(bundle) }
        return withBindings(context, requireMap(answer, AlarmResultKeys.ALARM, "addAlarm"))
    }

    suspend fun getAlarm(context: Context, id: String): Map<String, Any?>? {
        val answer = request(context, "getAlarm", values = mapOf(AlarmOptionKeys.ID to id)) { proxy, bundle -> proxy.getAlarm(bundle) }
        return AlarmValues.map(answer, AlarmResultKeys.ALARM)?.let { withBindings(context, it) }
    }

    suspend fun listAlarms(context: Context, filter: Map<String, Any?>? = null): List<Map<String, Any?>> {
        val answer = request(context, "listAlarms", values = optional(AlarmOptionKeys.FILTER, filter)) { proxy, bundle -> proxy.listAlarms(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.ALARMS).orEmpty().map { withBindings(context, it) }
    }

    suspend fun updateAlarm(context: Context, id: String, patch: Map<String, Any?>): Map<String, Any?> {
        val values = mapOf(AlarmOptionKeys.ID to id, AlarmOptionKeys.PATCH to patch)
        val answer = request(context, "updateAlarm", precheck = { it.requireOptions(patch) }, values = values) { proxy, bundle -> proxy.updateAlarm(bundle) }
        return withBindings(context, requireMap(answer, AlarmResultKeys.ALARM, "updateAlarm"))
    }

    /**
     * Removes an alarm. Its bindings stay until [AlarmTriggerReceiver] handles the plugin's `change` / `remove` trigger,
     * so the scripts bound to `change` start for this removal too, and leave at the latest [AlarmRemovalGrace.GRACE_MS]
     * later (Q14 (b)); [bindings] no longer lists them meanwhile.
     *
     * zh-CN: 删除闹钟. 其绑定保留到 [AlarmTriggerReceiver] 处理插件的 `change` / `remove` 触发广播, 使绑定在 `change` 上的脚本也为这次删除启动,
     * 最迟在 [AlarmRemovalGrace.GRACE_MS] 之后删除 (Q14 (b)); 在此期间 [bindings] 不再列出它们.
     */
    suspend fun removeAlarm(context: Context, id: String): Boolean {
        val answer = request(context, "removeAlarm", values = mapOf(AlarmOptionKeys.ID to id)) { proxy, bundle -> proxy.removeAlarm(bundle) }
        val removed = truthy(answer, AlarmResultKeys.REMOVED)
        if (removed) withContext(Dispatchers.IO) { awaitRemoveEvent(context.applicationContext, id) }
        return removed
    }

    /** Keeps the bindings of [id] for its remove event, with the fallback (Q14 (b)). zh-CN: 为 [id] 的删除事件保留其绑定, 并安排兜底. */
    private fun awaitRemoveEvent(appContext: Context, id: String) {
        val store = AlarmBindingStore.of(appContext)
        removals.removedByHost(id, store.bindingsOf(id).size, drop = { store.unbind(it) }) { dropped ->
            Log.d(LOG_TAG, "alarm $id: no remove event within ${AlarmRemovalGrace.GRACE_MS} ms, $dropped binding(s) dropped")
            syncHintsLater(appContext)
        }
    }

    /** [AlarmTriggerReceiver] deleted the bindings of [alarmId] for its remove event. zh-CN: [AlarmTriggerReceiver] 已为删除事件删除 [alarmId] 的绑定. */
    internal fun removeEventHandled(alarmId: String) = removals.removeEventHandled(alarmId)

    suspend fun setAlarmEnabled(context: Context, id: String, enabled: Boolean): Map<String, Any?> {
        val values = mapOf(AlarmOptionKeys.ID to id, AlarmOptionKeys.ENABLED to enabled)
        val answer = request(context, "setAlarmEnabled", values = values) { proxy, bundle -> proxy.setAlarmEnabled(bundle) }
        return withBindings(context, requireMap(answer, AlarmResultKeys.ALARM, "setAlarmEnabled"))
    }

    suspend fun skipNext(context: Context, id: String): Map<String, Any?> {
        val answer = request(context, "skipNext", values = mapOf(AlarmOptionKeys.ID to id)) { proxy, bundle -> proxy.skipNext(bundle) }
        return withBindings(context, requireMap(answer, AlarmResultKeys.ALARM, "skipNext"))
    }

    suspend fun cancelSkip(context: Context, id: String): Map<String, Any?> {
        val answer = request(context, "cancelSkip", values = mapOf(AlarmOptionKeys.ID to id)) { proxy, bundle -> proxy.cancelSkip(bundle) }
        return withBindings(context, requireMap(answer, AlarmResultKeys.ALARM, "cancelSkip"))
    }

    suspend fun upcoming(context: Context, count: Int? = null, filter: Map<String, Any?>? = null): List<Map<String, Any?>> {
        val values = optional(AlarmOptionKeys.COUNT, count) + optional(AlarmOptionKeys.FILTER, filter)
        val answer = request(context, "upcoming", values = values) { proxy, bundle -> proxy.upcoming(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.OCCURRENCES).orEmpty()
    }

    suspend fun preview(context: Context, options: Map<String, Any?>, count: Int? = null): List<Long> {
        val values = mapOf(AlarmOptionKeys.OPTIONS to options) + optional(AlarmOptionKeys.COUNT, count)
        val answer = request(context, "preview", precheck = { it.requireOptions(options) }, values = values) { proxy, bundle -> proxy.preview(bundle) }
        return AlarmValues.longList(answer, AlarmResultKeys.TIMES).orEmpty()
    }

    suspend fun ringing(context: Context): List<Map<String, Any?>> {
        val answer = request(context, "ringing") { proxy, bundle -> proxy.ringing(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.RINGING).orEmpty()
    }

    /** Dismisses the ringing alarm or timer [id], or every ringing one; whether anything was handled. zh-CN: 关闭正在响的 [id] 或全部; 返回是否有被处理的. */
    suspend fun dismiss(context: Context, id: String? = null): Boolean {
        val answer = request(context, "dismiss", values = optional(AlarmOptionKeys.ID, id)) { proxy, bundle -> proxy.dismiss(bundle) }
        return truthy(answer, AlarmResultKeys.HANDLED)
    }

    suspend fun snooze(context: Context, id: String? = null, minutes: Int? = null): Boolean {
        val values = optional(AlarmOptionKeys.ID, id) + optional(AlarmOptionKeys.MINUTES, minutes)
        val answer = request(context, "snooze", values = values) { proxy, bundle -> proxy.snooze(bundle) }
        return truthy(answer, AlarmResultKeys.HANDLED)
    }

    suspend fun listRingtones(context: Context): List<Map<String, Any?>> {
        val answer = request(context, "listRingtones") { proxy, bundle -> proxy.listRingtones(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.RINGTONES).orEmpty()
    }

    /**
     * Hands a ringtone file to the plugin as a read-only descriptor (roadmap T15); the plugin copies it, so the file may be
     * deleted afterwards. [alsoRequire] is a feature the ringtone is for (`timers`), checked before anything is copied.
     *
     * zh-CN: 以只读描述符把铃声文件交给插件 (路线图 T15); 插件会复制它, 因此之后可以删除该文件. [alsoRequire] 为铃声所服务的功能 (`timers`),
     * 在复制任何内容之前检查.
     */
    suspend fun importRingtone(
        context: Context,
        file: File,
        displayName: String? = null,
        mimeType: String? = null,
        alsoRequire: String? = null,
    ): Map<String, Any?> {
        val size = withContext(Dispatchers.IO) { if (file.isFile) file.length() else -1L }
        if (size < 0) throw AlarmErrorMapper.failure(AlarmErrorCodes.IO_FAILED, "file not found: ${file.path}")
        if (size > AlarmLimits.MAX_RINGTONE_BYTES) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.LIMIT_EXCEEDED, "ringtone file has $size bytes, more than ${AlarmLimits.MAX_RINGTONE_BYTES}")
        }
        val values = mapOf(AlarmOptionKeys.DISPLAY_NAME to (displayName?.takeIf { it.isNotBlank() } ?: file.name)) + optional(AlarmOptionKeys.MIME_TYPE, mimeType)
        val descriptor = withContext(Dispatchers.IO) {
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } catch (t: Throwable) {
                throw AlarmErrorMapper.failure(AlarmErrorCodes.IO_FAILED, "cannot open ${file.path}: ${t.message}", t)
            }
        }
        return descriptor.use { pfd ->
            val answer = request(
                context, "importRingtone", timeoutMs = AlarmContract.IMPORT_TIMEOUT_MS, precheck = { peer -> alsoRequire?.let(peer::requireFeature) }, values = values,
            ) { proxy, bundle ->
                proxy.importRingtone(pfd, bundle)
            }
            requireMap(answer, AlarmResultKeys.RINGTONE, "importRingtone")
        }
    }

    // ------------------------------------------------------------------ beforeRing (feature beforeRing)

    /**
     * Sends a `beforeRing` decision ([AlarmBeforeRing.skip] / [AlarmBeforeRing.ring]); [timeoutMs] is cut to the time left
     * before the event's deadline by the caller (derived decision T208).
     *
     * zh-CN: 发送 `beforeRing` 决定 ([AlarmBeforeRing.skip] / [AlarmBeforeRing.ring]); [timeoutMs] 由调用方截到距事件截止时间的剩余时间 (派生决定 T208).
     */
    suspend fun decideBeforeRing(context: Context, decision: Map<String, Any?>, timeoutMs: Long = AlarmContract.CALL_TIMEOUT_MS) {
        request(context, "decideBeforeRing", feature = AlarmFeatures.BEFORE_RING, timeoutMs = timeoutMs, values = decision) { proxy, bundle -> proxy.decideBeforeRing(bundle) }
    }

    // ------------------------------------------------------------------ timers (feature timers) and stopwatch

    suspend fun startTimer(context: Context, options: Map<String, Any?>): Map<String, Any?> {
        val answer = request(context, "startTimer", feature = AlarmFeatures.TIMERS, values = options) { proxy, bundle -> proxy.startTimer(bundle) }
        return requireMap(answer, AlarmResultKeys.TIMER, "startTimer")
    }

    suspend fun getTimer(context: Context, id: String): Map<String, Any?>? {
        val answer = request(context, "getTimer", feature = AlarmFeatures.TIMERS, values = mapOf(AlarmOptionKeys.ID to id)) { proxy, bundle -> proxy.getTimer(bundle) }
        return AlarmValues.map(answer, AlarmResultKeys.TIMER)
    }

    suspend fun listTimers(context: Context): List<Map<String, Any?>> {
        val answer = request(context, "listTimers", feature = AlarmFeatures.TIMERS) { proxy, bundle -> proxy.listTimers(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.TIMERS).orEmpty()
    }

    /** The whole answer: `timer`, or `removed` for `cancel`. zh-CN: 完整应答: `timer`, `cancel` 时为 `removed`. */
    suspend fun controlTimer(context: Context, id: String, action: String, millis: Long? = null): Map<String, Any?> {
        val values = mapOf(AlarmOptionKeys.ID to id, AlarmOptionKeys.ACTION to action) + optional(AlarmOptionKeys.MILLIS, millis)
        return request(context, "controlTimer", feature = AlarmFeatures.TIMERS, values = values) { proxy, bundle -> proxy.controlTimer(bundle) }
    }

    /**
     * Cancels timer [id]; true when the plugin removed it. Its bindings then wait for the timer's closing event and are
     * dropped after the fallback otherwise, as for a removed alarm (Q14 (b), derived decision T132).
     *
     * zh-CN: 取消计时器 [id]; 插件删除了它时为 true. 其绑定随后等待计时器的关闭事件, 否则在兜底时限后删除, 与删除闹钟相同 (Q14 (b), 派生决定 T132).
     */
    suspend fun cancelTimer(context: Context, id: String): Boolean {
        val removed = truthy(controlTimer(context, id, AlarmContract.TIMER_ACTION_CANCEL), AlarmResultKeys.REMOVED)
        if (removed) withContext(Dispatchers.IO) { awaitRemoveEvent(context.applicationContext, id) }
        return removed
    }

    /** The whole answer: `stopwatch`, plus `lap` for `lap`. zh-CN: 完整应答: `stopwatch`, `lap` 时另带 `lap`. */
    suspend fun stopwatch(context: Context, action: String): Map<String, Any?> =
        request(context, "stopwatch", feature = AlarmFeatures.STOPWATCH, values = mapOf(AlarmOptionKeys.ACTION to action)) { proxy, bundle -> proxy.stopwatch(bundle) }

    // ------------------------------------------------------------------ holidays (feature holidays)

    suspend fun holidayRegions(context: Context): List<Map<String, Any?>> {
        val answer = request(context, "holidayRegions", feature = AlarmFeatures.HOLIDAYS) { proxy, bundle -> proxy.holidayRegions(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.REGIONS).orEmpty()
    }

    /** The whole answer: `isHoliday`, `isWorkday`, optional `name`. zh-CN: 完整应答: `isHoliday`, `isWorkday`, 可选 `name`. */
    suspend fun checkDate(context: Context, date: String, region: String? = null): Map<String, Any?> {
        val values = mapOf(AlarmOptionKeys.DATE to date) + optional(AlarmOptionKeys.REGION, region)
        return request(context, "checkDate", feature = AlarmFeatures.HOLIDAYS, values = values) { proxy, bundle -> proxy.checkDate(bundle) }
    }

    suspend fun listHolidays(context: Context, year: Int, region: String? = null): List<Map<String, Any?>> {
        val values = mapOf(AlarmOptionKeys.YEAR to year) + optional(AlarmOptionKeys.REGION, region)
        val answer = request(context, "listHolidays", feature = AlarmFeatures.HOLIDAYS, values = values) { proxy, bundle -> proxy.listHolidays(bundle) }
        return AlarmValues.mapList(answer, AlarmResultKeys.HOLIDAY_ENTRIES).orEmpty()
    }

    suspend fun holidayInfo(context: Context): Map<String, Any?>? {
        val answer = request(context, "holidayInfo", feature = AlarmFeatures.HOLIDAYS) { proxy, bundle -> proxy.holidayInfo(bundle) }
        return AlarmValues.map(answer, AlarmResultKeys.HOLIDAY_INFO)
    }

    /**
     * Refreshes the holiday data on a dedicated binding; cancellation of the caller cancels the operation in the plugin,
     * and the death of the plugin process fails it with `SESSION_CLOSED`. Returns the new holiday info.
     *
     * zh-CN: 在专用绑定上刷新节假日数据; 调用方取消会取消插件中的操作, 插件进程死亡以 `SESSION_CLOSED` 使其失败. 返回新的节假日信息.
     */
    suspend fun refreshHolidays(context: Context, region: String? = null, onProgress: ((Long, Long) -> Unit)? = null): Map<String, Any?>? =
        withContext(Dispatchers.IO) {
            val target = selectForCall(context)
            peerOf(target).requireFeature(AlarmFeatures.HOLIDAYS)
            val request = bundleOf(optional(AlarmOptionKeys.REGION, region))
            val answer = operation(context, target, "refreshHolidays", AlarmContract.REFRESH_TIMEOUT_MS, onProgress) { proxy, callback ->
                proxy.refreshHolidays(request, callback)
            }
            AlarmEventHub.onPluginReachable(context)
            AlarmValues.map(answer, AlarmResultKeys.HOLIDAY_INFO)
        }

    // ------------------------------------------------------------------ bindings (roadmap T11, T12)

    /**
     * Binds [script] (an absolute path) to the [events] of alarm [alarmId] (null or empty: `ring`); `leadSeconds` applies to
     * `beforeRing`. The binding is stored, then the hint table is sent; an alarm the plugin does not know answers
     * `NOT_FOUND` and keeps no binding, any other failure restores the previous row. Binding the same script again
     * replaces its row; a sixth script is refused with `LIMIT_EXCEEDED`. A timer id (`t_...`) needs the feature `timers`
     * and binds only the events timers send (derived decision T131).
     *
     * zh-CN: 把 [script] (绝对路径) 绑定到闹钟 [alarmId] 的 [events] (null 或空: `ring`); `leadSeconds` 作用于 `beforeRing`. 先保存绑定再发送
     * 提示表; 插件不认识的闹钟应答 `NOT_FOUND` 且不保留绑定, 其他失败恢复原来的行. 再次绑定同一脚本替换其行; 第六个脚本以 `LIMIT_EXCEEDED` 拒绝.
     * 计时器 id (`t_...`) 需要功能 `timers`, 且只能绑定计时器会发送的事件 (派生决定 T131).
     */
    suspend fun bind(context: Context, alarmId: String, script: String, events: Collection<String>? = null, leadSeconds: Int? = null): AlarmBinding =
        withContext(Dispatchers.IO) {
            val binding = AlarmBinding.of(alarmId, script, events, leadSeconds)
            val target = selectForCall(context)
            val peer = peerOf(target)
            val timer = AlarmBinding.isTimer(binding.alarmId)
            peer.requireFeature(if (timer) AlarmFeatures.TIMERS else AlarmFeatures.ALARMS)
            peer.requireEvents(binding.events)
            val store = AlarmBindingStore.of(context)
            val previous = store.bind(binding)
            val unknown = try {
                call(context, target, AlarmContract.CALL_TIMEOUT_MS, "setBindingHints") { proxy -> pushHints(proxy, store) }
            } catch (e: CancellationException) {
                store.restore(binding, previous)
                throw e
            } catch (t: Throwable) {
                store.restore(binding, previous)
                throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.CALL)
            }
            AlarmEventHub.onPluginReachable(context)
            if (binding.alarmId in unknown) {
                // An alarm waiting for its remove event keeps its rows through the hint send, so this row goes here.
                // zh-CN: 等待删除事件的闹钟在提示表发送中保留其行, 所以本行在这里撤回.
                if (removals.isWaiting(binding.alarmId)) store.restore(binding, previous)
                throw AlarmErrorMapper.failure(AlarmErrorCodes.NOT_FOUND, "no ${if (timer) "timer" else "alarm"} has the id \"${binding.alarmId}\"")
            }
            binding
        }

    /**
     * Removes the bindings of [alarmId] ([script] null: all of them); returns how many were removed. Needs no plugin; the
     * hint table follows in the background.
     *
     * zh-CN: 删除 [alarmId] 的绑定 ([script] 为 null 时删除全部); 返回删除数. 不需要插件; 提示表在后台随后发送.
     */
    suspend fun unbind(context: Context, alarmId: String, script: String? = null): Int = withContext(Dispatchers.IO) {
        val removed = AlarmBindingStore.of(context).unbind(alarmId.trim(), script)
        if (removed > 0) syncHintsLater(context)
        removed
    }

    /** The bindings of [alarmId] (null: all), without those of alarms waiting for their remove event. zh-CN: [alarmId] 的绑定 (null: 全部), 不含等待删除事件的闹钟的绑定. */
    suspend fun bindings(context: Context, alarmId: String? = null): List<AlarmBinding> = withContext(Dispatchers.IO) {
        val store = AlarmBindingStore.of(context)
        val rows = if (alarmId == null) store.all() else store.bindingsOf(alarmId.trim())
        rows.filterNot { removals.isWaiting(it.alarmId) }
    }

    /**
     * Sends the hint table in the background when a plugin is selectable; failures only log, the next call retries.
     *
     * zh-CN: 有可选插件时在后台发送提示表; 失败只记日志, 下一次调用重试.
     */
    internal fun syncHintsLater(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                val target = selectOrThrow(appContext)
                if (peerOf(target).supports(AlarmFeatures.ALARMS)) {
                    call(appContext, target, AlarmContract.CALL_TIMEOUT_MS, "setBindingHints") { proxy -> pushHints(proxy, AlarmBindingStore.of(appContext)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "binding hints not sent: ${t.message}")
            }
        }
    }

    /**
     * Sends the whole hint table; rows the plugin does not know come back in `unknownIds`, their bindings are dropped and
     * the shorter table is sent once more. An alarm this host removed keeps its bindings until its remove event or the
     * fallback ([AlarmRemovalGrace]). Returns the unknown ids.
     *
     * zh-CN: 发送完整提示表; 插件不认识的行经 `unknownIds` 返回, 其绑定被删除, 再发送一次缩短后的表. 本宿主删除的闹钟保留其绑定, 直到其删除事件
     * 或兜底 ([AlarmRemovalGrace]). 返回未知 id.
     */
    private fun pushHints(proxy: IAlarmPlugin, store: AlarmBindingStore): List<String> {
        var (hints, revision) = store.hintsWithRevision()
        val unknown = AlarmValues.stringList(sendHints(proxy, hints), AlarmResultKeys.UNKNOWN_IDS).orEmpty()
        if (unknown.isNotEmpty() && store.removeAlarms(removals.droppable(unknown)) > 0) {
            store.hintsWithRevision().let { (shorter, latest) ->
                hints = shorter
                revision = latest
            }
            sendHints(proxy, hints)
        }
        hintSync.synced(proxy.asBinder(), revision)
        return unknown
    }

    private fun sendHints(proxy: IAlarmPlugin, hints: List<BindingHint>): Map<String, Any?> =
        AlarmAnswers.checkAnswer(decode(proxy.setBindingHints(AlarmBundles.of(BindingHint.tableToValues(hints))), "setBindingHints"), "setBindingHints")

    /** Runs inside every call: sends the table when it changed or the plugin was bound anew; never fails the call. zh-CN: 在每次调用中运行: 表变更或插件被重新绑定时发送; 从不使调用失败. */
    private fun syncHintsIfNeeded(proxy: IAlarmPlugin, store: AlarmBindingStore) {
        val binder = proxy.asBinder()
        if (!hintSync.needsSync(binder, store.revision)) return
        try {
            pushHints(proxy, store)
        } catch (t: Throwable) {
            Log.w(LOG_TAG, "binding hints not sent: ${t.message}")
        }
    }

    // ------------------------------------------------------------------ live listeners (roadmap T13)

    /** Registers [relay] for [events] on a dedicated binding ([AlarmEventHub]). zh-CN: 在专用绑定上为 [events] 注册 [relay] ([AlarmEventHub]). */
    internal suspend fun leaseForEvents(context: Context, relay: IAlarmEventCallback, events: Set<String>): AidlPluginHost.LeasedCall<IAlarmPlugin> =
        withContext(Dispatchers.IO) {
            val target = selectForCall(context)
            peerOf(target).let { peer ->
                peer.requireFeature(AlarmFeatures.ALARMS)
                peer.requireEvents(events)
            }
            val request = eventsBundle(events)
            val store = AlarmBindingStore.of(context)
            val leased = try {
                AidlPluginHost.withTimeoutAbandoningLate(AlarmContract.CALL_TIMEOUT_MS, { proxy: IAlarmPlugin -> runCatching { proxy.unregisterEventCallback(relay) } }) {
                    host.callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false) { proxy ->
                        syncHintsIfNeeded(proxy, store)
                        AlarmAnswers.checkAnswer(decode(proxy.registerEventCallback(relay, request), "registerEventCallback"), "registerEventCallback")
                        proxy
                    }
                }
            } catch (e: TimeoutCancellationException) {
                throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "registerEventCallback did not answer within ${AlarmContract.CALL_TIMEOUT_MS} ms", e)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.LISTEN)
            }
            leased
        }

    /** Replaces the event set of [relay] on its existing binding (the plugin replaces a repeated registration). zh-CN: 在已有绑定上替换 [relay] 的事件集合 (插件替换重复的注册). */
    internal suspend fun registerEvents(context: Context, proxy: IAlarmPlugin, relay: IAlarmEventCallback, events: Set<String>) = withContext(Dispatchers.IO) {
        if (AlarmContract.EVENT_BEFORE_RING in events) {
            peerOf(selectForCall(context)).requireEvents(events)
        }
        val request = eventsBundle(events)
        try {
            withTimeout(AlarmContract.CALL_TIMEOUT_MS) {
                AlarmAnswers.checkAnswer(decode(proxy.registerEventCallback(relay, request), "registerEventCallback"), "registerEventCallback")
            }
        } catch (e: TimeoutCancellationException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "registerEventCallback did not answer within ${AlarmContract.CALL_TIMEOUT_MS} ms", e)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.LISTEN)
        }
    }

    private fun eventsBundle(events: Set<String>): Bundle = bundleOf(mapOf(AlarmOptionKeys.EVENTS to AlarmContract.EVENTS.filter { it in events }))

    // ------------------------------------------------------------------ selection

    /**
     * `PLUGIN_UNAVAILABLE` with the host's localized missing-plugin message.
     *
     * zh-CN: 带宿主本地化缺插件文案的 `PLUGIN_UNAVAILABLE`.
     */
    fun missingPlugin(context: Context): AlarmPluginException = AlarmErrorMapper.failure(
        AlarmErrorCodes.PLUGIN_UNAVAILABLE,
        context.getString(R.string.error_missing_required_plugin_for_module_label, LABEL),
    )

    private suspend fun selectForCall(context: Context): AidlPluginHost.Discovered = try {
        selectOrThrow(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: AlarmPluginException) {
        throw e
    } catch (t: Throwable) {
        throw AlarmPluginException(discoveryError(context, t), t)
    }

    /**
     * Why no plugin was selected: the three degraded codes ([AlarmDegradation]); a package that is not installed at all
     * reports the host's localized missing-plugin message.
     *
     * zh-CN: 未选中插件的原因: 退化三码 ([AlarmDegradation]); 完全未安装时报告宿主本地化的缺插件文案.
     */
    private suspend fun discoveryError(context: Context, cause: Throwable): AlarmError {
        val mapped = AlarmErrorMapper.fromThrowable(cause, AlarmErrorMapper.Phase.DISCOVERY)
        if (mapped.code != AlarmErrorCodes.PLUGIN_UNAVAILABLE) return mapped
        val discovered = try {
            host.discover(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (discovered.isEmpty()) return missingPlugin(context).error
        val candidates = discovered.map { item ->
            val packageName = item.serviceInfo.packageName
            AlarmDegradation.Candidate(
                packageName = packageName,
                usable = PluginTrustManager.isAuthorized(context, packageName) && PluginEnableStore.isEnabled(context, packageName, defaultEnabled),
                readable = item.pluginInfo != null,
                detail = item.error?.message,
            )
        }
        return AlarmDegradation.classify(candidates, cause.message?.takeIf { it.isNotBlank() } ?: mapped.message)
    }

    internal suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = host.selectOrThrow(
        context = context,
        engineId = null,
        engine = AlarmPluginIds.ENGINE,
        variant = AlarmPluginIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    internal fun validatePluginInfo(info: PluginInfo): PluginInfo = info.also {
        require(it.engine == AlarmPluginIds.ENGINE) { "Unexpected alarm plugin engine: ${it.engine}" }
        require(it.variant == AlarmPluginIds.VARIANT_DEFAULT) { "Unexpected alarm plugin variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "alarm plugin capabilities are missing" }
        val contractVersion = intOf(capabilities, AlarmCapabilityKeys.CONTRACT_VERSION) ?: 0
        require(AlarmContract.supportsContractVersion(contractVersion)) { "Unsupported alarm contract version: $contractVersion" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= AlarmPluginIds.REQUIRED_HOST_VERSION_CODE) {
            "alarm plugin required host version $requiredHostVersion is below ${AlarmPluginIds.REQUIRED_HOST_VERSION_CODE}"
        }
    }

    /** The contract version and features the selected plugin advertises. zh-CN: 选中插件声明的契约版本与功能. */
    internal fun peerOf(target: AidlPluginHost.Discovered): AlarmPeer {
        val capabilities = target.pluginInfo?.capabilities ?: return AlarmPeer.of(0, null)
        return AlarmPeer.of(
            intOf(capabilities, AlarmCapabilityKeys.CONTRACT_VERSION) ?: 0,
            capabilities.getStringArray(AlarmCapabilityKeys.FEATURES)?.filterNotNull(),
        )
    }

    private fun intOf(bundle: Bundle, key: String): Int? = PluginCapabilityResolver.coerceLong(
        @Suppress("DEPRECATION") bundle.get(key),
    )?.toInt()

    private fun validateService(context: Context, serviceInfo: ServiceInfo) {
        require(serviceInfo.exported && serviceInfo.enabled) { "alarm plugin service is not exported and enabled" }
        require(serviceInfo.permission == AlarmPluginActions.PLUGIN_PERMISSION) {
            "alarm plugin service must require ${AlarmPluginActions.PLUGIN_PERMISSION}"
        }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context, serviceInfo.packageName)) {
            "alarm plugin service does not declare the required action and category"
        }
    }

    private fun queryContractServices(context: Context, packageName: String): Set<ComponentName> {
        val intent = Intent(ACTION_ALARM).apply {
            addCategory(AlarmPluginActions.SERVICE_CATEGORY)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            setPackage(packageName)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentServices(intent, 0)
        }
        return resolved.mapNotNull { item -> item.serviceInfo?.let { ComponentName(it.packageName, it.name) } }.toSet()
    }

    // ------------------------------------------------------------------ Binder plumbing

    /**
     * One call of [feature] on the pooled binding: refuses a missing feature (and through [precheck] a missing option feature)
     * before any transaction, sends the hint table first when needed, then checks the answer.
     *
     * zh-CN: 在连接池绑定上调用 [feature] 的一个方法: 在任何事务之前拒绝缺失的功能 (以及经 [precheck] 拒绝缺失的选项功能), 需要时先发送提示表,
     * 再检查应答.
     */
    private suspend fun request(
        context: Context,
        label: String,
        feature: String = AlarmFeatures.ALARMS,
        timeoutMs: Long = AlarmContract.CALL_TIMEOUT_MS,
        precheck: (AlarmPeer) -> Unit = {},
        values: Map<String, Any?> = emptyMap(),
        block: (IAlarmPlugin, Bundle) -> Bundle?,
    ): Map<String, Any?> = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val peer = peerOf(target)
        peer.requireFeature(feature)
        precheck(peer)
        val request = bundleOf(values)
        val store = AlarmBindingStore.of(context)
        val answer = call(context, target, timeoutMs, label) { proxy ->
            if (peer.supports(AlarmFeatures.ALARMS)) syncHintsIfNeeded(proxy, store)
            block(proxy, request)
        }
        AlarmEventHub.onPluginReachable(context)
        AlarmAnswers.checkAnswer(decode(answer, label), label)
    }

    /** A short call on the pooled binding, bounded by [timeoutMs]. zh-CN: 连接池绑定上的短调用, 受 [timeoutMs] 限制. */
    private suspend fun <T> call(context: Context, target: AidlPluginHost.Discovered, timeoutMs: Long, label: String, block: (IAlarmPlugin) -> T): T = try {
        withTimeout(timeoutMs) { host.call(context.applicationContext, target, retryOnRemoteException = false, block = block) }
    } catch (e: TimeoutCancellationException) {
        throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "$label did not answer within $timeoutMs ms", e)
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.CALL)
    }

    private class Started(val proxy: IAlarmPlugin, val opId: Int)

    /**
     * One operation of the progress callback family on a dedicated binding (`refreshHolidays`): the plugin answers an
     * operation id at once and completes later; [timeoutMs] bounds the whole operation.
     *
     * zh-CN: 在专用绑定上运行一个进度回调类操作 (`refreshHolidays`): 插件立即应答操作 id, 之后完成; [timeoutMs] 限制整个操作.
     */
    private suspend fun operation(
        context: Context,
        target: AidlPluginHost.Discovered,
        label: String,
        timeoutMs: Long,
        onProgress: ((Long, Long) -> Unit)?,
        start: (IAlarmPlugin, IAlarmProgressCallback) -> Int,
    ): Map<String, Any?> {
        val callback = AlarmProgressBinder(onProgress)
        val leased = try {
            AidlPluginHost.withTimeoutAbandoningLate(AlarmContract.CALL_TIMEOUT_MS, { started: Started -> started.proxy.cancelOperation(started.opId) }) {
                host.callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false) { proxy -> Started(proxy, start(proxy, callback)) }
            }
        } catch (e: TimeoutCancellationException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "$label did not start within ${AlarmContract.CALL_TIMEOUT_MS} ms", e)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.CALL)
        }
        val binder = leased.value.proxy.asBinder()
        val death = IBinder.DeathRecipient { callback.fail(AlarmErrorMapper.normalize(AlarmErrorCodes.SESSION_CLOSED, "alarm plugin process died")) }
        try {
            binder.linkToDeath(death, 0)
        } catch (_: Exception) {
            callback.fail(AlarmErrorMapper.normalize(AlarmErrorCodes.SESSION_CLOSED, "alarm plugin process died"))
        }
        try {
            val result = withTimeout(timeoutMs) { callback.await() }
            return AlarmAnswers.checkAnswer(decode(result, label), label)
        } catch (e: CancellationException) {
            runCatching { leased.value.proxy.cancelOperation(leased.value.opId) }
            if (e is TimeoutCancellationException) throw AlarmErrorMapper.failure(AlarmErrorCodes.TIMEOUT, "$label did not finish within $timeoutMs ms", e)
            throw e
        } finally {
            runCatching { binder.unlinkToDeath(death, 0) }
            runCatching { leased.bindingLease.close() }
        }
    }

    // ------------------------------------------------------------------ values

    private fun decode(answer: Bundle?, label: String): Map<String, Any?>? = answer?.let {
        try {
            AlarmBundles.fromBundle(it)
        } catch (t: Throwable) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "$label returned a malformed answer: ${t.message}", t)
        }
    }

    private fun bundleOf(values: Map<String, Any?>): Bundle {
        if (!AlarmValues.isWireMap(values)) {
            val key = values.entries.firstOrNull { !AlarmValues.isWireValue(it.value) }?.key
            throw AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, "option \"$key\" has a value that cannot be sent to the alarm plugin")
        }
        return try {
            AlarmBundles.of(values)
        } catch (e: IllegalArgumentException) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, e.message ?: "options cannot be sent to the alarm plugin", e)
        }
    }

    private fun optional(key: String, value: Any?): Map<String, Any?> = if (value == null) emptyMap() else mapOf(key to value)

    private fun requireMap(answer: Map<String, Any?>, key: String, label: String): Map<String, Any?> =
        AlarmValues.map(answer, key) ?: throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "$label answered without \"$key\"")

    private fun truthy(answer: Map<String, Any?>, key: String): Boolean = when (val value = answer[key]) {
        is Boolean -> value
        is Number -> value.toLong() > 0
        else -> false
    }

    /** The plugin knows bindings only through the hints; the host's own table is authoritative. zh-CN: 插件只经提示表了解绑定; 以宿主自己的表为准. */
    private fun withBindings(context: Context, alarm: Map<String, Any?>): Map<String, Any?> {
        val id = AlarmValues.string(alarm, AlarmResultKeys.ID) ?: return alarm
        return LinkedHashMap(alarm).apply { put(AlarmResultKeys.HAS_BINDINGS, AlarmBindingStore.of(context).bindingsOf(id).isNotEmpty()) }
    }
}

/**
 * Completion channel of one operation: progress reaches [onProgress] on a Binder thread until the operation completes or
 * fails; the outcome settles [await].
 *
 * zh-CN: 一个操作的完成通道: 操作完成或失败前, 进度在 Binder 线程上到达 [onProgress]; 结果使 [await] 落定.
 */
internal class AlarmProgressBinder(private val onProgress: ((Long, Long) -> Unit)?) : IAlarmProgressCallback.Stub() {

    private val outcome = CompletableDeferred<Bundle>()

    override fun onProgress(opId: Int, done: Long, total: Long) {
        if (!outcome.isCompleted) runCatching { onProgress?.invoke(done, total) }
    }

    override fun onCompleted(opId: Int, result: Bundle?) {
        outcome.complete(result ?: AlarmBundles.of())
    }

    override fun onFailed(opId: Int, error: Bundle?) {
        val decoded = runCatching { AlarmBundles.fromBundle(error) }.getOrNull()
        fail(AlarmAnswers.fromValues(decoded) ?: AlarmErrorMapper.normalize(AlarmErrorCodes.INTERNAL, "the operation failed"))
    }

    fun fail(error: AlarmError) {
        outcome.completeExceptionally(AlarmPluginException(error))
    }

    suspend fun await(): Bundle = outcome.await()
}
