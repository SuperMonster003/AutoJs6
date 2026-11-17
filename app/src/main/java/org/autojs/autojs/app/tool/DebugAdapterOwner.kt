package org.autojs.autojs.app.tool

import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.PluginStopRecovery
import org.autojs.autojs.core.plugin.RemoteDebugEntry
import org.autojs.autojs.core.plugin.center.PluginStateChangeRegistry
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.pluginclient.DebugTunnelFrame
import org.autojs.autojs.pluginclient.DevDebugTunnels
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.debug.adapter.api.DebugAdapterCapabilityKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.EmptyCoroutineContext
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * What the debug service entry shows: the [state], and the ports and last error of the listener. [stoppedBySystem] marks
 * an [DebugAdapterUiState.ACTIVATION_REQUIRED] plugin that was force-stopped while the switch was on and could not be
 * recovered automatically, as MCP Server does (docs/feedback-680/ROADMAP.md D20); [warnings] are the lasting warnings the
 * running listener reported (3-Probe Q148 A).
 * zh-CN: 调试服务入口显示的内容: [state], 以及监听的端口与最近的错误. [stoppedBySystem] 标记开关为开时被强行停止且未能自动恢复的
 * [DebugAdapterUiState.ACTIVATION_REQUIRED] 插件, 与 MCP Server 相同 (docs/feedback-680/ROADMAP.md D20); [warnings] 是运行中的监听报告的
 * 持续警告 (3-Probe Q148 A).
 */
data class DebugAdapterToolState(
    val state: DebugAdapterUiState,
    val dapPort: Int = 0,
    val relayPort: Int = 0,
    val lastErrorCode: String? = null,
    val lastError: String? = null,
    val stoppedBySystem: Boolean = false,
    val warnings: List<DebugAdapterWarning> = emptyList(),
)

/**
 * The process-level owner of the 3-Probe Debugger session (3-Probe P2.3, T20, T100), after `McpServerOwner`: the only
 * production code that creates the controller, through the same-name `RemoteDebugEntry` of each flavor (Q78), so packaged
 * apps never create one. It makes the controller the debugging service of "debug run" when it is created, owns the user
 * intent of the drawer switch, and mirrors the listener whoever opened it.
 *
 * The drawer switch opens the listener with `user` and closes it with `user_request`, which the plugin records as the
 * user's stop (T97); a restored switch and a dev connection then skip a plugin the user stopped. A user open adopts a
 * listener a debug run or a dev connection opened (T102).
 *
 * zh-CN: 3-Probe Debugger 会话的进程级所有者 (3-Probe P2.3, T20, T100), 仿 `McpServerOwner`: 生产代码中唯一创建控制器的地方, 经各风味同名的
 * `RemoteDebugEntry` 创建 (Q78), 因此打包应用不会创建. 创建时让控制器成为 "调试运行" 的调试服务, 持有抽屉开关的用户意图, 并且无论监听由谁
 * 打开都同步显示.
 *
 * 抽屉开关以 `user` 打开监听, 以 `user_request` 关闭, 插件把后者记为用户的停止 (T97); 之后恢复的开关与开发连接都会跳过用户停止的插件.
 * 用户打开时接管由调试运行或开发连接打开的监听 (T102).
 */
class DebugAdapterOwner private constructor(context: Context) {

    private val context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(DebugAdapterToolState(DebugAdapterUiState.STOPPED))
    val state: StateFlow<DebugAdapterToolState> = mutableState.asStateFlow()
    private val operation = Mutex()
    private val statusSequence = AtomicLong()
    @Volatile private var expectedClose = false
    // The drawer switch is on in this process. zh-CN: 本进程中抽屉开关为开.
    @Volatile private var wanted = false
    private var startJob: Job? = null

    /** Recovery of a plugin force-stopped while the switch was on (D20 of MCP Server). zh-CN: 开关为开时被强行停止的插件的恢复 (MCP Server 的 D20). */
    private val stopRecovery = PluginStopRecovery(SystemClock::elapsedRealtime)

    /** A [connect] started by [recoverStopped] is running and settles its own failure. zh-CN: 由 [recoverStopped] 发起的 [connect] 正在进行, 其失败由它自己处理. */
    private var recovering = false

    /** Which warnings got a toast (Q148 A). zh-CN: 哪些警告已经提示过 (Q148 A). */
    private val warningAnnouncer = DebugAdapterWarningAnnouncer()

    /**
     * The background restriction of the plugin as AutoJs6 reads it agreed with a warning of the plugin, so a later reading
     * that finds no restriction clears that warning. zh-CN: AutoJs6 读到的插件后台限制与插件的警告一致, 之后读到不再受限时可清除该警告.
     */
    private var backgroundReadingAgrees = false

    /** Toasts shown for warnings, for device tests. zh-CN: 为警告显示的 toast 数, 供设备测试读取. */
    @VisibleForTesting
    internal var warningToastCount = 0
        private set

    var isNormallyClosed: Boolean
        get() = MiscStateKeys.DEBUG_ADAPTER_NORMALLY_CLOSED.get()
        set(value) { MiscStateKeys.DEBUG_ADAPTER_NORMALLY_CLOSED.set(value) }

    // Tunnel frames reach the plugin one at a time in order: sendTunnelFrame is a synchronous Binder call (P2.4).
    // zh-CN: 隧道帧逐个按序发给插件: sendTunnelFrame 是同步 Binder 调用 (P2.4).
    private val tunnelSender = Executors.newSingleThreadExecutor { Thread(it, "DebugTunnelSender").apply { isDaemon = true } }
    private val tunnelBacklog = AtomicLong()

    /** The development connection tunnels (P2.4, T105). zh-CN: 开发连接隧道 (P2.4, T105). */
    val tunnels = DevDebugTunnels(object : DevDebugTunnels.PluginSide {
        override fun send(frame: DebugTunnelFrame) = sendTunnelFrame(frame)
    })

    private val controller: RemoteDebugEntry.Controller? = RemoteDebugEntry.newController(this.context, object : RemoteDebugEntry.Listener {
        override fun onStatus(status: Bundle) {
            val view = StatusView.of(status)
            tunnels.onListenerState(view.state == C.STATE_RUNNING, listOfNotNull(view.lastErrorCode, view.lastError).joinToString(": ").ifEmpty { null })
            onControllerStatus(view)
        }

        override fun onEvent(event: Bundle) = onAdapterEvent(event)

        override fun onTunnelFrame(frame: Bundle) {
            tunnelFrameOf(frame)?.let { tunnels.onPluginFrame(it) }
        }
    })

    /** Whether this build has the debug service at all (not a packaged app). zh-CN: 本构建是否有调试服务 (不是打包应用). */
    val isSupported: Boolean get() = controller != null

    init {
        if (controller != null) {
            controller.installAsDebugServerHost()
            PluginStateChangeRegistry.addListener { packageName ->
                if (packageName == DebugAdapterIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(this.context, object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.data?.schemeSpecificPart == DebugAdapterIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
                }
            }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            // A plugin installed before AutoJs6 started but never activated gets its hint without a switch attempt.
            // zh-CN: AutoJs6 启动前已安装但从未激活的插件, 不必尝试开启就显示提示.
            scope.launch { refreshGuidance() }
        }
    }

    /** The listener status the controller reports, read out of its Bundle. zh-CN: 控制器报告的监听状态, 从其 Bundle 读出. */
    private data class StatusView(
        val state: String?,
        val hostAvailable: Boolean,
        val dapPort: Int,
        val relayPort: Int,
        val lastErrorCode: String?,
        val lastError: String?,
    ) {
        fun toToolState(ui: DebugAdapterUiState) = DebugAdapterToolState(ui, dapPort, relayPort, lastErrorCode, lastError)

        companion object {
            fun of(bundle: Bundle) = StatusView(
                state = bundle.getString(C.KEY_STATUS_STATE),
                hostAvailable = bundle.getBoolean(C.KEY_STATUS_HOST_AVAILABLE, true),
                dapPort = bundle.getInt(C.KEY_STATUS_DAP_PORT, 0),
                relayPort = bundle.getInt(C.KEY_STATUS_RELAY_PORT, 0),
                lastErrorCode = bundle.getString(C.KEY_STATUS_LAST_ERROR_CODE),
                lastError = bundle.getString(C.KEY_STATUS_LAST_ERROR),
            )
        }
    }

    private fun onControllerStatus(status: StatusView) {
        if (expectedClose) return
        val sequence = statusSequence.incrementAndGet()
        scope.launch {
            if (expectedClose || sequence != statusSequence.get()) return@launch
            applyStatus(status)
        }
    }

    private suspend fun applyStatus(status: StatusView) {
        if (status.state == C.STATE_STOPPED && status.lastErrorCode == C.REASON_CONFIG_CHANGED) {
            mutableState.value = status.toToolState(DebugAdapterUiState.STARTING)
            return
        }
        val ui = DebugAdapterUiPolicy.state(status.state, status.hostAvailable)
        // A running listener keeps the warnings it reported; a listener that starts again reports them anew (Q148 A).
        // zh-CN: 运行中的监听保留其报告的警告; 重新启动的监听会重新报告 (Q148 A).
        val warnings = mutableState.value.warnings.takeIf { DebugAdapterWarnings.keptIn(ui) }.orEmpty()
        mutableState.value = status.toToolState(ui).copy(warnings = warnings)
        if (ui == DebugAdapterUiState.RUNNING && wanted) isNormallyClosed = false
        // A failed recovery attempt is settled by the connect that started it. zh-CN: 恢复尝试的失败由发起它的 connect 处理.
        if (ui !in setOf(DebugAdapterUiState.STOPPED, DebugAdapterUiState.FAILED) || !wanted || recovering) return
        // The stop button of the plugin notification and exhausted rebinds turn the switch off.
        // zh-CN: 插件通知上的停止按钮与重绑用尽都会关闭开关.
        wanted = false
        isNormallyClosed = true
        when (status.lastErrorCode) {
            // The user stopped it on the plugin notification: release the session as the switch would.
            // zh-CN: 用户在插件通知上停止了它: 与开关一样释放会话.
            C.REASON_USER_REQUEST -> closeSessionPreservingState(C.REASON_USER_REQUEST)
            // A plugin that died and is no longer available is recovered when it was force-stopped while the switch was
            // on (D20 of MCP Server); otherwise it shows what the user has to do next.
            // zh-CN: 死亡后不再可用的插件, 若是开关为开时被强行停止则自动恢复 (MCP Server 的 D20); 否则显示用户下一步要做什么.
            C.REASON_PLUGIN_DIED -> {
                val inspected = inspect()?.state
                if (inspected != null && !recoverStopped(inspected) && inspected != DebugAdapterUiState.AVAILABLE) showAvailability(inspected)
            }
        }
    }

    /**
     * An event of the listener: a warning shows on the debug service entry while the listener runs and gets a toast once
     * (Q148 A); other events are for the debug clients and not shown here.
     * zh-CN: 监听的事件: 警告在监听运行期间显示在调试服务入口上, 并提示一次 (Q148 A); 其他事件属于调试客户端, 此处不显示.
     */
    @VisibleForTesting
    internal fun onAdapterEvent(event: Bundle) {
        if (event.getString(C.KEY_EVENT_TYPE) != C.EVENT_WARNING) return
        val warnings = DebugAdapterWarnings.parse(event.getString(C.KEY_EVENT_TEXT)).takeIf { it.isNotEmpty() } ?: return
        scope.launch { onWarnings(warnings) }
    }

    private suspend fun onWarnings(warnings: List<DebugAdapterWarning>) {
        val current = mutableState.value
        if (current.state !in LISTENER_UP) return
        if (warnings.any { it.kind == DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED }) {
            backgroundReadingAgrees = withContext(Dispatchers.IO) { readBackgroundRestriction() } == true
        }
        val latest = mutableState.value
        if (latest.state in LISTENER_UP) mutableState.value = latest.copy(warnings = DebugAdapterWarnings.merge(latest.warnings, warnings))
        warningAnnouncer.announce(warnings).forEach { warning ->
            Log.i(TAG, "warning of 3-Probe Debugger: ${warning.kind}")
            warningToastCount++
            ViewUtils.showToast(context, context.getString(R.string.debug_adapter_warning_toast, DebugAdapterTool.warningLine(context, warning)), true)
        }
    }

    /**
     * Reads the background restriction of the plugin again while its listener runs (Q148 A), when the drawer is shown and
     * when AutoJs6 adopts a running listener. The plugin reports the restriction only when its listener starts, so a
     * restriction applied later (HyperOS restricts a new app about a minute after it leaves the screen) or a listener
     * adopted after AutoJs6 restarted gets the warning here. A warning is cleared once the user lifted the restriction;
     * only a reading that agreed with the warning before is trusted for that, as a reading that cannot see the restriction
     * would always report none.
     * zh-CN: 监听运行期间重新读取插件的后台限制 (Q148 A), 时机为抽屉显示时与 AutoJs6 接管运行中的监听时. 插件只在监听启动时报告限制, 因此之后
     * 才生效的限制 (HyperOS 在新应用离开屏幕约一分钟后限制它) 或 AutoJs6 重启后接管的监听在这里得到警告. 用户解除限制后清除警告; 清除只信任
     * 先前与警告一致的读取, 因为看不到限制的读取总是报告不受限.
     */
    fun refreshWarnings() {
        val current = mutableState.value
        if (!DebugAdapterWarnings.keptIn(current.state)) return
        val restricted = current.warnings.firstOrNull { it.kind == DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED }
        if (restricted != null && !backgroundReadingAgrees) return
        scope.launch {
            val reading = withContext(Dispatchers.IO) { readBackgroundRestriction() } ?: return@launch
            if (restricted == null) {
                if (reading) onWarnings(listOf(DebugAdapterWarning(DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED)))
                return@launch
            }
            if (reading) return@launch
            Log.i(TAG, "the background restriction of 3-Probe Debugger was lifted")
            warningAnnouncer.forget(restricted)
            backgroundReadingAgrees = false
            val latest = mutableState.value
            mutableState.value = latest.copy(warnings = latest.warnings.filter { it.kind != DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED })
        }
    }

    /**
     * Whether Android restricts the background activity of the plugin, as `ActivityManager.isBackgroundRestricted` reads it
     * inside the plugin (the `RUN_ANY_IN_BACKGROUND` app op); null when AutoJs6 cannot read it.
     * zh-CN: Android 是否限制插件的后台活动, 与插件内 `ActivityManager.isBackgroundRestricted` 的读取相同 (`RUN_ANY_IN_BACKGROUND` 应用操作);
     * AutoJs6 无法读取时为 null.
     */
    @WorkerThread
    private fun readBackgroundRestriction(): Boolean? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@runCatching false
        val uid = context.packageManager.getApplicationInfo(DebugAdapterIds.DEFAULT_PACKAGE_NAME, 0).uid
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching null
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(OPSTR_RUN_ANY_IN_BACKGROUND, uid, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        } else {
            appOps.checkOpNoThrow(OPSTR_RUN_ANY_IN_BACKGROUND, uid, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        }
        mode != AppOpsManager.MODE_ALLOWED
    }.onFailure { Log.w(TAG, "the background restriction of 3-Probe Debugger could not be read: ${it.message}") }.getOrNull()

    private suspend fun onPluginChanged() = if (wanted) validateActivePlugin() else refreshGuidance()

    private suspend fun validateActivePlugin() {
        if (!wanted) return
        if (inspect()?.state != DebugAdapterUiState.AVAILABLE) disconnect()
    }

    /**
     * A plugin installed, enabled or updated after a refused attempt clears the drawer guidance without a restart; an
     * installed plugin that still needs activation shows that while the switch is off.
     * zh-CN: 被拒绝的尝试之后安装, 启用或更新插件, 无需重启即可清除抽屉上的引导; 仍需激活的已安装插件在开关关闭时显示这一点.
     */
    private suspend fun refreshGuidance() {
        val current = mutableState.value.state
        if (!DebugAdapterUiPolicy.guidance(current) && current != DebugAdapterUiState.STOPPED) return
        val inspection = inspect() ?: return
        if (wanted) return
        DebugAdapterUiPolicy.refreshedGuidance(mutableState.value.state, inspection.state)?.let { mutableState.value = DebugAdapterToolState(it) }
    }

    /** Shows the availability of an inspection while the switch is off. zh-CN: 开关关闭时显示检查得到的可用性. */
    fun showAvailability(state: DebugAdapterUiState) {
        if (wanted || controller?.isOpen == true) return
        // A repeated inspection keeps the reason of a plugin stopped by the system. zh-CN: 再次检查时保留插件被系统停止的原因.
        val current = mutableState.value
        val stoppedBySystem = state == DebugAdapterUiState.ACTIVATION_REQUIRED &&
                current.state == DebugAdapterUiState.ACTIVATION_REQUIRED && current.stoppedBySystem
        mutableState.value = DebugAdapterToolState(state, stoppedBySystem = stoppedBySystem)
    }

    suspend fun inspect(): DebugAdapterInspection? =
        withContext(Dispatchers.IO) { runCatching { DebugAdapterInspector.inspect(context) }.getOrNull() }

    /**
     * Handles a plugin found in state [inspected] while the switch is on and was not turned off in AutoJs6, as MCP Server
     * does (docs/feedback-680/ROADMAP.md D20, through the shared [PluginStopRecovery]): a force-stopped plugin is woken
     * and reconnected once; while the attempts back off, or while AutoJs6 could not start the wake activity (in the
     * background without the overlay permission), it is shown as stopped by the system with the switch intent kept, so
     * that a later check (the drawer resuming, the next start) recovers it. Returns false for any other state.
     * zh-CN: 处理开关为开且未在 AutoJs6 中关闭时处于 [inspected] 状态的插件, 与 MCP Server 相同 (docs/feedback-680/ROADMAP.md D20,
     * 经共用的 [PluginStopRecovery]): 被强行停止的插件会被唤醒并重新连接一次; 退避期间, 或 AutoJs6 无法启动唤醒 Activity 时 (位于后台且
     * 没有悬浮窗权限), 显示为被系统停止并保留开关意图, 以便之后的检查 (抽屉恢复显示, 下次启动) 恢复它. 其他状态返回 false.
     */
    suspend fun recoverStopped(inspected: DebugAdapterUiState): Boolean {
        if (wanted) return true
        if (controller == null) return false
        val action = stopRecovery.decide(stopped = inspected == DebugAdapterUiState.ACTIVATION_REQUIRED, switchOn = true)
        if (action == PluginStopRecovery.Action.NONE) return false
        isNormallyClosed = false
        if (action == PluginStopRecovery.Action.RECOVER && PluginStopRecovery.canStartWake(context)) {
            stopRecovery.onAttempt()
            Log.i(TAG, "3-Probe Debugger was force-stopped while switched on; recovering (attempt ${stopRecovery.attemptCount})")
            connect(automatic = true, recovery = true)
        } else {
            mutableState.value = DebugAdapterToolState(DebugAdapterUiState.ACTIVATION_REQUIRED, stoppedBySystem = true)
        }
        return true
    }

    /**
     * Turns the switch on. An [automatic] start (the switch restored when the drawer opens) wakes the plugin only on demand
     * and skips a plugin the user stopped (T97).
     * zh-CN: 打开开关. [automatic] 的开启 (打开抽屉时恢复开关) 只按需唤醒插件, 并跳过用户停止的插件 (T97).
     */
    fun connect(automatic: Boolean) = connect(automatic, recovery = false)

    private fun connect(automatic: Boolean, recovery: Boolean) {
        val controller = controller ?: return
        if (wanted || startJob?.isActive == true) return
        if (!automatic) stopRecovery.reset()
        wanted = true
        recovering = recovery
        mutableState.value = DebugAdapterToolState(DebugAdapterUiState.CHECKING)
        // Switching the service on wakes the plugin even while an earlier wake that did not help backs it off (ColorOS);
        // restoring it on start only wakes on demand, and recovering a force-stopped plugin wakes it as a rebind does.
        // zh-CN: 手动打开开关时即使先前的唤醒无效处于退避期也会唤醒插件 (ColorOS); 启动时的自动恢复只按需唤醒, 恢复被强行停止的插件时按重绑方式唤醒.
        val wake = when {
            recovery -> PluginAutoWake.Rebind
            automatic -> EmptyCoroutineContext
            else -> PluginAutoWake.UserRequest
        }
        startJob = scope.launch(wake) {
            try {
                if (automatic && withContext(Dispatchers.IO) { controller.capabilities() }.getBoolean(DebugAdapterCapabilityKeys.USER_STOPPED, true)) {
                    wanted = false
                    isNormallyClosed = true
                    mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPED)
                    return@launch
                }
                isNormallyClosed = false
                val opened = operation.withLock { withContext(Dispatchers.IO) { controller.open(userConfig()) } }
                // An adopted listener publishes no new status (T102). zh-CN: 被接管的监听不会发布新状态 (T102).
                if (mutableState.value.state == DebugAdapterUiState.CHECKING) {
                    statusSequence.incrementAndGet()
                    applyStatus(StatusView.of(opened))
                    // Its warnings went to an earlier AutoJs6; the background restriction can be read again (Q148 A).
                    // zh-CN: 它的警告发给了先前的 AutoJs6; 后台限制可以重新读取 (Q148 A).
                    refreshWarnings()
                }
                if (recovery) Log.i(TAG, "3-Probe Debugger recovered after it was force-stopped")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "the debug service could not be started: ${error.message}")
                wanted = false
                statusSequence.incrementAndGet()
                if (recovery && inspect()?.state == DebugAdapterUiState.ACTIVATION_REQUIRED) {
                    // Still stopped: explain it and keep the switch intent for the next check.
                    // zh-CN: 仍处于停止状态: 说明原因并保留开关意图, 留待下一次检查.
                    mutableState.value = DebugAdapterToolState(DebugAdapterUiState.ACTIVATION_REQUIRED, stoppedBySystem = true)
                    return@launch
                }
                isNormallyClosed = true
                mutableState.value = DebugAdapterToolState(
                    DebugAdapterUiState.FAILED,
                    lastErrorCode = error.message?.substringBefore(':')?.takeIf { it in C.ERRORS },
                    lastError = error.message,
                )
            } finally {
                recovering = false
            }
        }
    }

    /** Turns the switch off: the plugin records the user's stop (T97). zh-CN: 关闭开关: 插件记录用户的停止 (T97). */
    fun disconnect() {
        stopRecovery.reset()
        wanted = false
        statusSequence.incrementAndGet()
        isNormallyClosed = true
        startJob?.cancel()
        if (controller == null) return
        mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPING)
        scope.launch {
            closeSessionPreservingState(C.REASON_USER_REQUEST)
            mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPED)
        }
    }

    private suspend fun closeSessionPreservingState(reasonCode: String): Unit = operation.withLock {
        val controller = controller ?: return@withLock
        expectedClose = true
        try {
            withContext(Dispatchers.IO) { runCatching { controller.close(reasonCode) }.onFailure { Log.w(TAG, "closing the debug service failed: ${it.message}") } }
        } finally {
            expectedClose = false
        }
    }

    private fun userConfig() = Bundle().apply { putString(C.KEY_SERVER_CONFIG_START_REASON, C.START_REASON_USER) }

    /** The current listener status Bundle, or null in packaged apps. zh-CN: 当前的监听状态 Bundle, 打包应用中为 null. */
    fun status(): Bundle? = controller?.status()

    /**
     * The automatic start of a development connection (T19, T106): holds the listener for the connection when the plugin is
     * available and the user has not stopped it (T97); null when nothing was started. Blocking, off the main thread.
     * zh-CN: 开发连接的自动开启 (T19, T106): 插件可用且用户未停止它 (T97) 时为该连接持有监听; 未开启时为 null. 阻塞调用, 不在主线程.
     */
    @WorkerThread
    fun acquireForDevConnection(): AutoCloseable? {
        val controller = controller ?: return null
        val inspection = runCatching { DebugAdapterInspector.inspect(context) }.getOrNull() ?: return null
        if (inspection.state != DebugAdapterUiState.AVAILABLE) return null
        val userStopped = runCatching { runBlocking { controller.capabilities() }.getBoolean(DebugAdapterCapabilityKeys.USER_STOPPED, true) }
            .onFailure { Log.w(TAG, "the debug service capabilities could not be read: ${it.message}") }
            .getOrNull() ?: return null
        if (userStopped) return null
        return controller.acquire(C.START_REASON_DEV_CONNECTION)
    }

    /**
     * `debug.start` of a development connection (T106): a start as the user's own (the drawer switch turns on and stays on
     * after the connection; a user stop recorded by the plugin does not block it), waiting up to [timeoutMillis] for the
     * listener. Returns the state it reached; blocking, off the main thread.
     * zh-CN: 开发连接的 `debug.start` (T106): 按用户本人的开启处理 (抽屉开关打开, 连接结束后保持; 插件记录的用户停止不阻止它), 至多等待
     * [timeoutMillis] 直到监听就绪. 返回达到的状态; 阻塞调用, 不在主线程.
     */
    @WorkerThread
    fun startForRequest(timeoutMillis: Long): DebugAdapterToolState = runBlocking {
        // A listener a hold opened is adopted (T102). zh-CN: 由持有打开的监听被接管 (T102).
        withContext(Dispatchers.Main) { connect(automatic = false) }
        withTimeoutOrNull(timeoutMillis) {
            state.first { it.state !in setOf(DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING, DebugAdapterUiState.STOPPING) }
        } ?: mutableState.value
    }

    private fun sendTunnelFrame(frame: DebugTunnelFrame) {
        val controller = controller ?: return tunnels.onPluginSendFailed(frame.tunnelId, DevDebugTunnels.ERROR_NOT_SUPPORTED, RemoteDebugEntry.UNSUPPORTED_MESSAGE)
        val size = frame.payload?.length?.toLong() ?: 0L
        if (tunnelBacklog.addAndGet(size) > MAX_TUNNEL_BACKLOG_CHARS) {
            tunnelBacklog.addAndGet(-size)
            return tunnels.onPluginSendFailed(frame.tunnelId, C.ERROR_INTERNAL, "too much DAP data is waiting for 3-Probe Debugger")
        }
        tunnelSender.execute {
            try {
                runBlocking { controller.sendTunnelFrame(tunnelBundleOf(frame)) }
            } catch (e: Exception) {
                Log.w(TAG, "a tunnel frame could not be sent: ${e.message}")
                val code = if (controller.isOpen) C.ERROR_INTERNAL else DevDebugTunnels.ERROR_NOT_RUNNING
                tunnels.onPluginSendFailed(frame.tunnelId, code, e.message ?: e.javaClass.name)
            } finally {
                tunnelBacklog.addAndGet(-size)
            }
        }
    }

    companion object {
        private const val TAG = "DebugAdapterOwner"

        /** `AppOpsManager.OPSTR_RUN_ANY_IN_BACKGROUND`, hidden from apps. zh-CN: `AppOpsManager.OPSTR_RUN_ANY_IN_BACKGROUND`, 对应用隐藏. */
        private const val OPSTR_RUN_ANY_IN_BACKGROUND = "android:run_any_in_background"

        /** States in which the listener is up and its warnings count. zh-CN: 监听已启动, 其警告有效的状态. */
        private val LISTENER_UP = setOf(DebugAdapterUiState.STARTING, DebugAdapterUiState.RUNNING, DebugAdapterUiState.HOST_UNAVAILABLE)

        // Characters of tunnel payloads waiting for the plugin, as the plugin's 24 MiB backlog (T113).
        // zh-CN: 等待发给插件的隧道负载字符数, 对应插件的 24 MiB 积压上限 (T113).
        private const val MAX_TUNNEL_BACKLOG_CHARS = 24L * 1024 * 1024

        // Internal for the conformance test of the open frame (Q137 A). zh-CN: internal 供 open 帧的 conformance 测试使用 (Q137 A).
        internal fun tunnelBundleOf(frame: DebugTunnelFrame) = Bundle().apply {
            putLong(C.KEY_TUNNEL_ID, frame.tunnelId)
            putString(C.KEY_TUNNEL_FRAME_KIND, frame.kind)
            frame.payload?.let { putString(C.KEY_TUNNEL_PAYLOAD, it) }
            if (frame.kind == C.TUNNEL_FRAME_MESSAGE) putBoolean(C.KEY_TUNNEL_MORE, frame.more)
            frame.clientName?.let { putString(C.KEY_TUNNEL_CLIENT_NAME, it) }
            frame.peerAddress?.let { putString(C.KEY_TUNNEL_PEER_ADDRESS, it) }
        }

        private fun tunnelFrameOf(bundle: Bundle): DebugTunnelFrame? {
            if (!bundle.containsKey(C.KEY_TUNNEL_ID)) return null
            val kind = bundle.getString(C.KEY_TUNNEL_FRAME_KIND) ?: return null
            return DebugTunnelFrame(
                tunnelId = bundle.getLong(C.KEY_TUNNEL_ID),
                kind = kind,
                payload = bundle.getString(C.KEY_TUNNEL_PAYLOAD),
                more = bundle.getBoolean(C.KEY_TUNNEL_MORE, false),
                errorCode = bundle.getString(C.KEY_ERROR_CODE),
                errorMessage = bundle.getString(C.KEY_ERROR_MESSAGE),
            )
        }

        @Volatile private var instance: DebugAdapterOwner? = null

        fun get(context: Context): DebugAdapterOwner = instance ?: synchronized(this) {
            instance ?: DebugAdapterOwner(context).also { instance = it }
        }

        /**
         * Creates the owner at start-up, so "debug run" finds the debugging service before the drawer is shown; a packaged
         * app creates none.
         * zh-CN: 启动时创建所有者, 使 "调试运行" 在抽屉显示之前就能找到调试服务; 打包应用不创建.
         */
        @JvmStatic
        fun install(context: Context) {
            if (RemoteDebugEntry.isSupported) get(context)
        }
    }
}
